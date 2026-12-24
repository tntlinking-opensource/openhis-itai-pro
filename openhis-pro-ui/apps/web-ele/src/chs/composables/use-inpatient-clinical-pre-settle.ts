/**
 * 住院医护站「完整预结算」：3101(trig=9) 不阻断 → 2301 → 2303，仅展示金额不落账。
 * 有事前提醒时并入预结算弹窗页签，不等待 3103 处置。
 * 不读卡：人员编号与险种由后端按入院资料回填，2303 不传就诊凭证号。
 * 未护士出院传 MID_SETTLE（跳过 2402、放宽就诊态）；平台 mid_setl_flag 由后端写死为 0。
 * 待结费用主键与弹窗行：复用护士站费用明细查询（父行口径、嘱托排除、客户可见日轴），
 * 禁止再走结算页「待结勾选」旁路，避免与费用明细总合计不一致。
 */
import type { Ref } from 'vue';

import type {
  NurseStationCostDetailLineDto,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-cost-detail.types';
import type {
  InpatientSettleChargeLineDto,
  InpatientSettleQueueItemDto,
  PreSettleInpatientChargesResponse,
  UploadInpatientFeeDetailsBatchRequest,
} from '#/api/inpatient-settle';
import type { AuditViolation } from '#/chs/api/detail-audit-try';
import type { InsuranceProgressReporter } from '#/chs/composables/use-insurance-progress-dialog';

import { nextTick } from 'vue';

import dayjs from 'dayjs';
import { ElMessage } from 'element-plus';

import { httpQueryNurseStationInpatientCostDetail } from '#/api/inpatient/nurse-station/inpatient-nurse-station-cost-detail.http';
import {
  httpPageInpatientSettleQueue,
  httpPreSettleInpatientCharges,
  httpUploadInpatientFeeDetailsBatch,
} from '#/api/inpatient-settle';
import { analyzeIpGateApi, gateHasViolations } from '#/chs/api/detail-audit-gate';
import { type DetailAuditRemindDialogExpose } from '#/chs/composables/use-detail-audit-gate';
import { ensureInsuranceSignIn } from '#/chs/utils/ensure-insurance-sign-in';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { scaleMoneySettle } from '#/utils/format/money-scale';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  getInpatientContractBusNo,
  loadInpatientRegisterContractMeta,
} from '#/views/inpatient/charge/register/services/inpatient-register-contract-meta';
import { loadRegisterFormInit } from '#/views/outpatient/charge/register/services/register.service';
import {
  ENCOUNTER_STATUS_PENDING,
  INPATIENT_SETTLE_MODE,
  SETTLE_QUEUE_TAB,
} from '#/views/inpatient/charge/settle/inpatient-settle.constants';
import {
  isInpatientInsuranceRegistration,
  isZeroAmountDischargeFullSettle,
} from '#/views/inpatient/charge/settle/use-inpatient-settle-insurance';

/** 完整预结算费用日窗止日外延年数：盖住次日/预约已落账待结行 */
const CLINICAL_PRE_SETTLE_DATE_TO_YEARS_AHEAD = 2;

export interface InpatientClinicalPreSettleParams {
  /** 费用性质展示名（登记账户合同名），用于未入待结队列时反查 contractId */
  contractDisplay?: string;
  /**
   * 费用明细日窗起（yyyy-MM-dd）；不传则入院日或队列 startTime，再回落远起点。
   * 完整预结算默认拉宽日窗盖住全部待结，避免与页面截断区间总合计不一致。
   */
  costDateFrom?: string;
  /**
   * 费用明细日窗止（yyyy-MM-dd）；不传则今日 + {@link CLINICAL_PRE_SETTLE_DATE_TO_YEARS_AHEAD} 年。
   */
  costDateTo?: string;
  encounterBusNo?: string;
  encounterId: string;
  /** 入院险种（310 职工 / 390 居民）；有值则必须走 2303 看报销 */
  insutype?: string;
  patientId: string;
  /** 就诊状态；空则尝试从结算队列行读取 */
  statusEnum?: string;
}

export interface InpatientClinicalPreSettleResult {
  /** 3101 失败说明；成功且无违规时为空 */
  auditRemindNote: string;
  /** 3101 违规提醒；无则空数组。不阻断后续预结算 */
  auditViolations: AuditViolation[];
  chargeItemIds: string[];
  /** 本批试算费用行（弹窗「结算费用」表） */
  chargeLines: InpatientSettleChargeLineDto[];
  snapshot: PreSettleInpatientChargesResponse;
}

/** 结算待结队列解析当前就诊行（取 contractId / status）。 */
async function resolvePendingSettleQueueRow(
  encounterId: string,
  encounterBusNo?: string,
): Promise<InpatientSettleQueueItemDto | null> {
  const eid = preserveApiIdForRequest(encounterId);
  if (!eid) {
    return null;
  }
  const keyword = String(encounterBusNo ?? '').trim() || undefined;
  const queueRes = await httpPageInpatientSettleQueue({
    keyword,
    settleQueueTab: SETTLE_QUEUE_TAB.PENDING_SETTLE,
    pageNo: 1,
    pageSize: 50,
  });
  const rows = parsePagedRowsFromApiData<InpatientSettleQueueItemDto>(queueRes).content;
  return (
    rows.find((r) => preserveApiIdForRequest(r.encounterId) === eid) ??
    rows.find((r) => String(r.encounterBusNo ?? '').trim() === keyword) ??
    null
  );
}

/** 入院账户或读卡缓存已有险种时，完整预结算要看医保报销，不能按自费轧差。 */
function hasAdmissionInsutype(insutype?: string): boolean {
  return String(insutype ?? '').trim().length > 0;
}

/** 按费用性质展示名匹配合同主键（未入待结队列时的回落）。 */
async function resolveContractIdByDisplayName(
  contractDisplay?: string,
): Promise<string | undefined> {
  const display = String(contractDisplay ?? '').trim();
  if (!display || display === '—') {
    return undefined;
  }
  const init = await loadRegisterFormInit({});
  const matched = (init.contractOptions ?? []).find(
    (opt) => String(opt.label ?? '').trim() === display,
  );
  return preserveApiIdForRequest(matched?.value) || undefined;
}

/**
 * 解析完整预结算费用日窗：优先入参，否则入院/队列日起 → 今日外延，盖住次日已落账待结。
 *
 * @param params 完整预结算入参
 * @param queueRow 待结队列行（可空；用 startTime 作日起）
 */
function resolveClinicalPreSettleCostDateWindow(
  params: InpatientClinicalPreSettleParams,
  queueRow: InpatientSettleQueueItemDto | null,
): { dateFrom: string; dateTo: string } {
  const explicitFrom = String(params.costDateFrom ?? '').trim().slice(0, 10);
  const explicitTo = String(params.costDateTo ?? '').trim().slice(0, 10);
  const queueStart = String(queueRow?.startTime ?? '').trim().slice(0, 10);
  let dateFrom = explicitFrom;
  if (!dateFrom && queueStart) {
    dateFrom = queueStart;
  }
  if (!dateFrom) {
    dateFrom = '2000-01-01';
  }
  let dateTo = explicitTo;
  if (!dateTo) {
    dateTo = dayjs().add(CLINICAL_PRE_SETTLE_DATE_TO_YEARS_AHEAD, 'year').format('YYYY-MM-DD');
  }
  // 日起晚于日止时拉齐，避免费用明细接口拒查
  if (dayjs(dateFrom).isAfter(dayjs(dateTo), 'day')) {
    dateFrom = dateTo;
  }
  return { dateFrom, dateTo };
}

/**
 * 护士站费用明细行 → 预结算弹窗结算费用行（主键/金额/展示字段对齐）。
 *
 * @param line 费用明细 DETAIL 行
 */
function mapCostDetailLineToSettleChargeLine(
  line: NurseStationCostDetailLineDto,
): InpatientSettleChargeLineDto | null {
  const chargeItemId = preserveApiIdForRequest(line.chargeItemId);
  if (!chargeItemId) {
    return null;
  }
  return {
    chargeItemId,
    categoryCode: line.categoryCode,
    categoryDisplay: line.categoryDisplay,
    chrgitmLv: line.chrgitmLv,
    chrgitmLvText: line.chrgitmLvText,
    itemName: line.itemName,
    lineAmount: line.totalPrice ?? 0,
    occurrenceTime: line.displayDateTime ?? line.businessDateTime,
    quantityUnit: line.quantityUnitDisplay ?? line.quantityUnit,
    quantityValue: line.quantityValue,
    selected: true,
    sourceText: line.generateSourceDisplay,
    specText: line.itemSpec,
    statusEnum: String(line.statusEnum ?? ''),
    statusEnumText: line.statusDisplay,
    unitPrice: line.unitPrice,
  };
}

/**
 * 按护士站费用明细口径拉取待结收费行（完整预结算上传/弹窗同源）。
 *
 * @param encounterId 就诊主键
 * @param patientId 患者主键
 * @param dateFrom 业务日起（含）
 * @param dateTo 业务日止（含）
 */
async function loadClinicalPreSettleChargesFromCostDetail(options: {
  dateFrom: string;
  dateTo: string;
  encounterId: string;
  patientId: string;
}): Promise<{ chargeItemIds: string[]; chargeLines: InpatientSettleChargeLineDto[] }> {
  const costDetail = await httpQueryNurseStationInpatientCostDetail({
    encounterId: options.encounterId,
    patientId: options.patientId,
    dateFrom: options.dateFrom,
    dateTo: options.dateTo,
    presentationMode: 'DETAIL',
    statusEnum: 'PENDING_SETTLEMENT',
  });
  const chargeLines: InpatientSettleChargeLineDto[] = [];
  const chargeItemIds: string[] = [];
  for (const line of costDetail.detailLines ?? []) {
    const mapped = mapCostDetailLineToSettleChargeLine(line);
    if (!mapped) {
      continue;
    }
    chargeLines.push(mapped);
    chargeItemIds.push(mapped.chargeItemId);
  }
  return { chargeItemIds, chargeLines };
}

/**
 * 医护站结算模式：PENDING → 出院全结；否则试算（跳过 2402，平台 mid 标志后端写死 0）。
 */
function resolveClinicalSettleMode(
  statusEnum: string,
  chargeItemIds: string[],
): string | undefined {
  if (chargeItemIds.length === 0) {
    return statusEnum === ENCOUNTER_STATUS_PENDING
      ? INPATIENT_SETTLE_MODE.DISCHARGE_FULL
      : undefined;
  }
  if (statusEnum === ENCOUNTER_STATUS_PENDING) {
    return INPATIENT_SETTLE_MODE.DISCHARGE_FULL;
  }
  return INPATIENT_SETTLE_MODE.MID_SETTLE;
}

/**
 * 循环调用单批 2301，直到待传为空；进度弹窗显示「已上传 x/y」。
 */
export async function uploadInpatientFeeDetailsWithProgress(options: {
  payload: Omit<UploadInpatientFeeDetailsBatchRequest, 'mdtrtId'>;
  progress?: InsuranceProgressReporter;
  /** 费用上传步骤下标 */
  stepIndex: number;
}): Promise<void> {
  const { payload, progress, stepIndex } = options;
  if (!payload.chargeItemIds.length) {
    return;
  }
  let mdtrtId: string | undefined;
  let uploaded = 0;
  let total = 0;
  let safety = 0;
  const maxRounds = 50;

  progress?.setStep(stepIndex, '正在上传费用明细（2301）…');

  while (safety < maxRounds) {
    safety += 1;
    const batch = await httpUploadInpatientFeeDetailsBatch({
      ...payload,
      mdtrtId,
    });
    const batchUploaded = Number(batch.batchUploaded ?? 0);
    const remainingAfter = Number(batch.remainingAfter ?? 0);
    if (total <= 0) {
      total = Math.max(0, batchUploaded + remainingAfter);
    }
    uploaded = Math.min(total, uploaded + Math.max(0, batchUploaded));
    if (batch.mdtrtId) {
      mdtrtId = String(batch.mdtrtId);
    }
    if (total > 0) {
      progress?.setCount(uploaded, total);
      progress?.setStep(stepIndex, `费用明细上传中（2301）：已上传 ${uploaded}/${total}`);
    }
    if (batch.done || batchUploaded <= 0) {
      break;
    }
  }
  if (total > 0) {
    progress?.setCount(total, total);
    progress?.setStep(stepIndex, `费用明细上传完成：${total}/${total}`);
  }
}

/**
 * 执行医护站完整预结算；用户返回修改或失败时返回 null。
 */
export async function runInpatientClinicalPreSettle(options: {
  dialogRef: Ref<DetailAuditRemindDialogExpose | null | undefined>;
  params: InpatientClinicalPreSettleParams;
  /** 对齐门诊：读卡→1101→3101→2303 过程进度 */
  progress?: InsuranceProgressReporter;
}): Promise<InpatientClinicalPreSettleResult | null> {
  const encounterId = preserveApiIdForRequest(options.params.encounterId);
  const patientId = preserveApiIdForRequest(options.params.patientId);
  if (!encounterId || !patientId) {
    ElMessage.warning('请先选择患者');
    return null;
  }

  // Pre：队列行与合同元数据并行，缩短完整预结算首屏等待
  const [queueRow, contractMeta] = await Promise.all([
    resolvePendingSettleQueueRow(encounterId, options.params.encounterBusNo),
    loadInpatientRegisterContractMeta(),
  ]);
  const statusEnum =
    String(options.params.statusEnum ?? '').trim() || String(queueRow?.statusEnum ?? '').trim();

  // Pre：费用主键与弹窗行走护士站费用明细（与页面总合计同一套过滤），日窗默认拉宽盖住次日待结
  const costDateWindow = resolveClinicalPreSettleCostDateWindow(options.params, queueRow);
  const { chargeItemIds, chargeLines } = await loadClinicalPreSettleChargesFromCostDetail({
    encounterId,
    patientId,
    dateFrom: costDateWindow.dateFrom,
    dateTo: costDateWindow.dateTo,
  });

  const zeroAmount = isZeroAmountDischargeFullSettle(statusEnum, chargeItemIds, chargeItemIds);
  if (chargeItemIds.length === 0 && !zeroAmount) {
    ElMessage.warning('暂无待结算费用');
    return null;
  }

  const settleMode = resolveClinicalSettleMode(statusEnum, chargeItemIds);
  if (!settleMode) {
    ElMessage.warning('暂无待结算费用');
    return null;
  }

  let contractId = preserveApiIdForRequest(queueRow?.contractId);
  if (!contractId) {
    contractId = await resolveContractIdByDisplayName(options.params.contractDisplay);
  }
  const contractRow = contractId
    ? ({ ...(queueRow ?? {}), contractId } as InpatientSettleQueueItemDto)
    : queueRow;
  const registrationInsurance = isInpatientInsuranceRegistration(
    contractRow,
    contractMeta.contractCategoryById,
  );
  const admissionInsured = hasAdmissionInsutype(options.params.insutype);
  // 名称反查到自费合同时不能带上，否则后端不会回落入院医保户
  const insuranceContractId = registrationInsurance ? contractId : undefined;
  const isInsurance = registrationInsurance || admissionInsured;
  const insutype = String(options.params.insutype ?? '').trim();
  const insurancePayload = isInsurance
    ? {
        ...(insuranceContractId ? { contractId: insuranceContractId } : {}),
        cardlessTrial: true as const,
        ...(insutype ? { insutype } : {}),
      }
    : {};

  const progress = options.progress;
  let progressOpened = false;
  let auditViolations: AuditViolation[] = [];
  let auditRemindNote = '';

  try {
    if (isInsurance) {
      // 无卡试算：不选介质、不读卡、不调 1101。合同主键缺失时由后端按入院医保户回填。
      progress?.open(
        '完整预结算处理中',
        [
          { key: 'detail-audit', label: '医保事前提醒（3101）' },
          { key: 'fee-upload', label: '费用明细上传（2301）' },
          { key: 'pre-settle', label: '医保预结算通信（2303）' },
          { key: 'open-dialog', label: '打开预结算结果' },
        ],
        '正在准备…',
      );
      progressOpened = true;
      await nextTick();

      // 与住院门禁同构：3101/2301 前先 9001；本机 Win 取 MAC，失败再走服务端 sign_mac
      const contractBusNo = insuranceContractId
        ? getInpatientContractBusNo(insuranceContractId, contractMeta)
        : undefined;
      if (contractBusNo) {
        try {
          progress?.setStep(0, '医保签到中（9001），请稍候…');
          await ensureInsuranceSignIn(contractBusNo, { warnOnServerFallback: false });
        } catch (error) {
          const message = error instanceof Error ? error.message : '医保签到失败';
          ElMessage.error(message);
          return null;
        }
      }

      // Pre：3101 不阻断预结算 → 与 2301 分批上传并行，墙钟取二者较长者
      const auditPromise = (async (): Promise<{
        note: string;
        violations: AuditViolation[];
      }> => {
        if (!insuranceContractId) {
          progress?.setStep(0, '入院险种已确认，按医保账户继续预结算…');
          return { note: '', violations: [] };
        }
        try {
          progress?.setStep(0, '医保事前提醒分析中（3101），请稍候…');
          const gate = await analyzeIpGateApi({
            encounterId,
            chargeItemIds,
            settleMode,
            contractId: insuranceContractId,
            contractBusNo,
            trigScen: '9',
          });
          const violations = gateHasViolations(gate)
            ? (gate.analyzeResult?.violations ?? [])
            : [];
          progress?.setStep(
            0,
            violations.length > 0
              ? `事前提醒 ${violations.length} 条，继续预结算…`
              : '事前提醒无违规，继续预结算…',
          );
          return { note: '', violations };
        } catch (error) {
          const note = error instanceof Error ? error.message : '事前提醒失败';
          progress?.setStep(0, '事前提醒未完成，继续预结算…');
          return { note, violations: [] };
        }
      })();

      try {
        await uploadInpatientFeeDetailsWithProgress({
          payload: {
            encounterId,
            patientId,
            chargeItemIds,
            settleMode,
            ...insurancePayload,
          },
          progress,
          stepIndex: 1,
        });
      } catch (error) {
        const message = error instanceof Error ? error.message : '费用明细上传失败';
        ElMessage.error(message);
        return null;
      }

      const auditResult = await auditPromise;
      auditViolations = auditResult.violations;
      auditRemindNote = auditResult.note;

      progress?.clearCount();
      progress?.setStep(2, '医保预结算通信中（2303），请稍候…');
    } else {
      progress?.open(
        '完整预结算处理中',
        [
          { key: 'pre-settle', label: '生成预结算试算金额' },
          { key: 'open-dialog', label: '打开预结算结果' },
        ],
        '正在计算应收…',
      );
      progressOpened = true;
      await nextTick();
    }

    const snapshot = await httpPreSettleInpatientCharges({
      encounterId,
      patientId,
      chargeItemIds,
      settleMode,
      ...insurancePayload,
    });
    progress?.setStep(isInsurance ? 3 : 1, '预结算完成，即将打开结果窗口…');
    return { chargeItemIds, chargeLines, snapshot, auditViolations, auditRemindNote };
  } finally {
    if (progressOpened) {
      progress?.close();
    }
  }
}

/**
 * 预交金冲抵额 O：优先后端 `depositOffsetAmount`（自费=医保同一套）。
 */
export function resolveClinicalPreSettlePrepayOffset(
  snap: PreSettleInpatientChargesResponse | null | undefined,
): number {
  if (!snap) {
    return 0;
  }
  if (snap.depositOffsetAmount != null && snap.depositOffsetAmount !== '') {
    const offset = Number(snap.depositOffsetAmount);
    return Number.isFinite(offset) ? Math.max(0, offset) : 0;
  }
  // 旧响应无冲抵字段：自费用应收 − 渠道实付回推；医保不得臆造
  if (snap.insurancePreSettled) {
    return 0;
  }
  const payable = Number(snap.displayAmount ?? 0);
  const safePayable = Number.isFinite(payable) ? Math.max(0, payable) : 0;
  const personal =
    snap.personalCashPayable != null && snap.personalCashPayable !== ''
      ? Number(snap.personalCashPayable)
      : Number(snap.receivableTotal ?? 0);
  const safePersonal = Number.isFinite(personal) ? Math.max(0, personal) : 0;
  return Math.max(0, safePersonal - safePayable);
}

/**
 * 渠道实付 C：预结算 `displayAmount`；无快照时勿用 balanceHint。
 */
export function resolveClinicalPreSettleChannelPayable(
  snap: PreSettleInpatientChargesResponse | null | undefined,
): number {
  if (!snap || snap.displayAmount == null || snap.displayAmount === '') {
    return 0;
  }
  const n = Number(snap.displayAmount);
  return Number.isFinite(n) ? Math.max(0, n) : 0;
}

/**
 * 个人现金应付 P：优先 `personalCashPayable`，医保回落 `ybPsnCashPay`。
 */
export function resolveClinicalPreSettlePersonalCashPayable(
  snap: PreSettleInpatientChargesResponse | null | undefined,
): number | null {
  if (!snap) {
    return null;
  }
  if (snap.personalCashPayable != null && snap.personalCashPayable !== '') {
    const n = Number(snap.personalCashPayable);
    return Number.isFinite(n) ? n : null;
  }
  if (snap.insurancePreSettled && snap.ybPsnCashPay != null && snap.ybPsnCashPay !== '') {
    const n = Number(snap.ybPsnCashPay);
    return Number.isFinite(n) ? n : null;
  }
  return null;
}

/**
 * 结算两位金额；非法当 0。
 */
function toSettleAmount(raw: null | number | string | undefined): number {
  if (raw === null || raw === undefined || raw === '') {
    return 0;
  }
  const n = Number(raw);
  if (!Number.isFinite(n)) {
    return 0;
  }
  const scaled = scaleMoneySettle(n);
  if (scaled < 0) {
    return 0;
  }
  return scaled;
}

/**
 * 本人个账支出：2303 {@code acct_pay} 含共济，展示时拆出本人部分。
 */
export function resolveClinicalPreSettleOwnAcctPay(
  snap: PreSettleInpatientChargesResponse | null | undefined,
): number {
  const acct = toSettleAmount(snap?.ybAcctPay);
  const mulaid = toSettleAmount(snap?.ybAcctMulaidPay);
  const own = scaleMoneySettle(acct - mulaid);
  if (own < 0) {
    return 0;
  }
  return own;
}

/**
 * 医保个人现金（勾稽）：费用合计 − 基金 − 本人个账。
 * 共济另列，不在此扣；窗口应付再减共济和预交金。
 */
export function resolveClinicalPreSettleComputedPsnCash(
  snap: PreSettleInpatientChargesResponse | null | undefined,
): number {
  const fee = toSettleAmount(snap?.receivableTotal);
  const fund = toSettleAmount(snap?.ybFundPaySumamt);
  const ownAcct = resolveClinicalPreSettleOwnAcctPay(snap);
  const cash = scaleMoneySettle(fee - fund - ownAcct);
  if (cash < 0) {
    return 0;
  }
  return cash;
}

/**
 * 窗口应付现金：医保个人现金 − 家庭共济 − 预交金冲抵。
 */
export function resolveClinicalPreSettleHeroPayable(
  snap: PreSettleInpatientChargesResponse | null | undefined,
): number {
  const cash = resolveClinicalPreSettleComputedPsnCash(snap);
  const mulaid = toSettleAmount(snap?.ybAcctMulaidPay);
  const offset = resolveClinicalPreSettlePrepayOffset(snap);
  const windowPay = scaleMoneySettle(cash - mulaid - offset);
  if (windowPay < 0) {
    return 0;
  }
  return windowPay;
}

/**
 * 从预结算快照组装费用明细（对齐门诊确认收费弹窗基金分项 key）。
 * 冲抵 O / 应退 / 渠道实付 C 与款台同一套 R1～R7。
 */
export function buildClinicalPreSettleInsuranceBreakdown(
  snap: PreSettleInpatientChargesResponse | null | undefined,
): Array<{ key: string; label: string; value: number }> {
  if (!snap?.insurancePreSettled) {
    return [];
  }
  const prepayNet = Number(snap.prepayNetBalance ?? 0);
  const offset = resolveClinicalPreSettlePrepayOffset(snap);
  const refundRaw = Number(snap.prepayRefundAmount ?? 0);
  const refund = Number.isFinite(refundRaw) ? Math.max(0, refundRaw) : 0;
  const ownAcct = resolveClinicalPreSettleOwnAcctPay(snap);
  const personal = resolveClinicalPreSettleComputedPsnCash(snap);
  const channel = resolveClinicalPreSettleHeroPayable(snap);
  const refundLabel = snap.prepayFullRefund ? '预交金全额退现金' : '结算后退现金';
  const rows: Array<{ key: string; label: string; value: number }> = [
    { key: 'fundPay', label: '基金支付合计', value: Number(snap.ybFundPaySumamt ?? 0) },
    { key: 'poolingPay', label: '基本医保统筹', value: Number(snap.ybHifpPay ?? 0) },
  ];
  const pushFundIf = (key: string, label: string, raw: null | number | string | undefined) => {
    const n = Number(raw ?? 0);
    if (!Number.isFinite(n) || Math.abs(n) < 0.000_001) {
      return;
    }
    rows.push({ key, label, value: n });
  };
  // 与门诊确认收费一致：大病/救助等有金额才展开，禁止只留「其他支出」
  pushFundIf('cvlservPay', '公务员医疗补助', snap.ybCvlservPay);
  pushFundIf('hifesPay', '企业补充医保', snap.ybHifesPay);
  pushFundIf('hifmiPay', '居民大病保险', snap.ybHifmiPay);
  pushFundIf('hifobPay', '职工大额补助', snap.ybHifobPay);
  pushFundIf('mafPay', '医疗救助基金', snap.ybMafPay);
  pushFundIf('hifdmPay', '伤残人员医疗保障', snap.ybHifdmPay);
  pushFundIf('otherPay', '医保基金分项', snap.ybOthPay);
  rows.push(
    { key: 'accountPay', label: '本人个账支出', value: ownAcct },
  );
  pushFundIf('mulaidPay', '其中家庭共济', snap.ybAcctMulaidPay);
  rows.push(
    { key: 'acctBalc', label: '医保个账余额（支付前）', value: Number(snap.ybBalc ?? 0) },
    { key: 'deductibleLine', label: '起付线', value: Number(snap.ybActPayDedc ?? 0) },
    { key: 'cashPay', label: '医保个人现金', value: personal },
    {
      key: 'prepayBalance',
      label: '预交金余额',
      value: Number.isFinite(prepayNet) ? prepayNet : 0,
    },
    { key: 'prepayOffset', label: '预交金冲抵', value: offset },
    { key: 'prepayRefund', label: refundLabel, value: refund },
    { key: 'finalReceivable', label: '应付个人现金', value: channel },
  );
  return rows;
}
