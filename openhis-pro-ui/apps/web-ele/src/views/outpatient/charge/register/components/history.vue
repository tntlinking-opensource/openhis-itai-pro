<script setup lang="ts">
import type { OptionDto, RegisterHistoryTableRow } from '../services';

import type { OriginalPayChannelAmountDto } from '#/api/outpatient-refund/outpatient-refund.types';
import type { DateRangeQuickSpec } from '#/utils/format/date-range-quick';
import type {
  PayChannelOption,
  RefundChannelDisplayItem,
} from '#/utils/payment/payment-channel-options';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { Refresh } from '@element-plus/icons-vue';
import {
  ElAlert,
  ElButton,
  ElDatePicker,
  ElDropdown,
  ElDropdownItem,
  ElDropdownMenu,
  ElInput,
  ElOption,
  ElSelect,
  ElMessage,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { httpConfirmOutpatientInsuranceBeforeScan } from '#/api/outpatient-charge/outpatient-charge.http';
import { httpAbortRegisterAfterUnionPayFailure } from '#/api/outpatient-registration';
import {
  httpListOriginalPayChannelAmounts,
  httpListOriginalPayChannelCodes,
} from '#/api/outpatient-refund/outpatient-refund.http';
import InsutypeCashierTag from '#/chs/components/insutype-cashier-tag.vue';
import AppDialog from '#/components/app-dialog.vue';
import MultiPaymentDetailRows from '#/components/payment/multi-payment-detail-rows.vue';
import ReviseSelfPayChannelsDialog from '#/components/payment/revise-self-pay-channels-dialog.vue';
import SelectFuzzyInput from '#/components/select-fuzzy-input.vue';
import { buildDefaultDateRangeShortcuts } from '#/utils/format/date-picker-shortcuts';
import { getDateRangeQuick } from '#/utils/format/date-range-quick';
import { formatMoneyDisplay, formatMoneyYuanWithSymbol } from '#/utils/format/money-scale';
import { tagTypeByCode } from '#/utils/format/status-tag';
import {
  alignCashPaymentRowsToReceivable,
  buildRegisterPaymentDetailsForSubmit,
  type CashPaymentDetailRow,
  hasScanPayInCashPaymentRows,
  resolveExclusiveScanPayRowAmount,
  seedCashPaymentDetailRows,
  validateCashPaymentDetailsAgainstReceivable,
} from '#/utils/payment/multi-payment-details';
import {
  resolveCollectPayChannelCode,
  resolvePayChannelDisplayLabel,
} from '#/utils/payment/payment-channel-options';
import {
  clearCachedClientScanResult,
  hasCachedClientScanSuccess,
} from '#/utils/payment/scan-settle-cache';
import {
  ScanSettleIncompleteError,
  ScanSettleRefundedError,
  settleWithScanRecovery,
} from '#/utils/payment/scan-settle-recovery';
import { submitScanPayment } from '#/utils/payment/submit-scan-payment';
import {
  clearCachedClientRefundResult,
  submitScanRefund,
} from '#/utils/payment/submit-scan-refund';
import {
  isUncertainUnionPayScanFailure,
  REGISTER_ABORT_AFTER_UNION_PAY_FAILURE_MESSAGE,
  UNION_PAY_SCAN_UNCERTAIN_MESSAGE,
} from '#/utils/payment/union-pay-scan-failure';
import {
  printRegistrationReceipt,
  schedulePrintRegistrationReceipt,
  shouldSkipAutoPrintRegistrationReceipt,
} from '#/utils/print/print-registration-receipt';

import { useRegisterPayChannels } from '../composables/use-register-pay-channels';

import {
  cancelPlannedRegisterEncounter,
  cancelRegisterEncounter,
  changeRegistrationDepartment,
  listPractitioners,
  loadRegisterFormInit,
  ENCOUNTER_CANCELABLE_STATUS_CODES,
  ENCOUNTER_STATUS_CODE,
  ENCOUNTER_STATUS_EL_TAG_MAP,
  pageRegisterHistoryForTable,
  payRegisterFee,
  refreshRegisterFeeInsurancePreSettle,
} from '../services';
import { formatInsuplcAdmdvsDisplay } from '../services/charge-type-category';
import { readYbEcVoucherSnapshot } from '../services/read-yb-ec-voucher';
import {
  formatInsuranceCredentialExpiredHint,
  isInsuranceCredentialExpiredError,
} from '../services/register-insurance-credential';
import { applyRefreshToHistoryRow } from '../services/register-insurance-refresh.utils';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({
  name: 'RegisterHistory',
});

const props = withDefaults(
  defineProps<{
    dateRange?: [string, string];
    /** full：日期+关键字；keyword-only：仅关键字；hidden：无工具栏筛选 */
    toolbarMode?: 'full' | 'hidden' | 'keyword-only';
  }>(),
  {
    dateRange: undefined,
    toolbarMode: 'full',
  },
);

const keywordModel = defineModel<string>('keyword', { default: '' });

const emit = defineEmits<{
  recordsChanged: [];
}>();

const loading = ref(false);

/** 收费 / 退号 / 取消挂号共用一个核对弹窗 */
const historyActionDialogVisible = ref(false);
/** charge=续付；void=未收费取消；cancel=已挂号退号 */
const historyActionMode = ref<'cancel' | 'charge' | 'void'>('charge');
const historyActionRow = ref<null | RegisterHistoryTableRow>(null);
const departmentChangeVisible = ref(false);
const departmentChangeRow = ref<null | RegisterHistoryTableRow>(null);
const departmentChangeTargetId = ref('');
const departmentChangeDoctorId = ref('');
const departmentChangeOptions = ref<OptionDto[]>([]);
const departmentChangeDoctorOptions = ref<OptionDto[]>([]);
const departmentChangeDoctorLoading = ref(false);
const departmentChangeSubmitting = ref(false);
const actionDialogLoading = ref(false);
/** 本窗口已因扫码失败整单撤销：禁止再扫（须重新挂号） */
const insuranceReversedLock = ref(false);
const historyRefreshLoading = ref(false);
const historyCredentialExpiredHint = ref(false);
/** 补打挂号小票 loading（按 encounterId 区分行） */
const reprintLoading = ref(false);
const reprintEncounterId = ref<null | string>(null);

/** 组合收款明细行（合计须等于个人现金应收） */
const paymentDetailRows = ref<CashPaymentDetailRow[]>([]);
const scanCode = ref('');
const scanStatusText = ref('');
const scanCodeInputRef = ref<{ focus?: () => void } | null>(null);

const {
  scanPayEnabled,
  hasScanPayChannel,
  effectivePayChannelOptions,
  payChannelOptions,
  ensurePayChannelsLoaded,
  refreshPayChannelsForDialog,
  refreshUnionPayCapabilities,
} = useRegisterPayChannels();

/** 退号确认：原支付落库渠道码 */
const cancelOriginalPayChannelCodes = ref<string[]>([]);
const cancelRefundChannelItems = ref<RefundChannelDisplayItem[]>([]);
const cancelDialogLoadingChannels = ref(false);

const showDateToolbar = computed(() => props.toolbarMode === 'full');
const showKeywordToolbar = computed(
  () => props.toolbarMode === 'full' || props.toolbarMode === 'keyword-only',
);

const showScanPaySection = computed(
  () =>
    historyActionMode.value === 'charge' &&
    hasScanPayChannel.value &&
    hasScanPayInCashPaymentRows(paymentDetailRows.value) &&
    Boolean(historyActionRow.value) &&
    historyPayableCashAmount(historyActionRow.value!) > 0.001,
);

/**
 * 按应收现金预填一条支付明细。
 *
 * @param cash 个人现金应收
 */
function seedPaymentDetailRows(cash: number) {
  paymentDetailRows.value = seedCashPaymentDetailRows(
    cash,
    resolveCollectPayChannelCode(cash, effectivePayChannelOptions.value),
  );
}

function focusScanCodeInput() {
  void nextTick(() => {
    requestAnimationFrame(() => {
      scanCodeInputRef.value?.focus?.();
    });
  });
}

function onHistoryActionDialogOpened() {
  if (showScanPaySection.value) {
    focusScanCodeInput();
  }
}

watch(
  () => hasScanPayInCashPaymentRows(paymentDetailRows.value),
  (hasScan) => {
    // 收费弹窗含扫码行时聚焦付款码
    if (
      historyActionDialogVisible.value &&
      historyActionMode.value === 'charge' &&
      hasScan
    ) {
      focusScanCodeInput();
    }
  },
);

const historyActionTitle = computed(() => {
  if (historyActionMode.value === 'charge') {
    return '确认收费';
  }
  if (historyActionMode.value === 'cancel') {
    return '确认退号';
  }
  if (historyActionMode.value === 'void') {
    return '确认取消';
  }
  return '';
});
const tableData = ref<RegisterHistoryTableRow[]>([]);
const total = ref(0);
/** 与工具栏、分页绑定的查询条件（日期、已提交 keyword、分页） */
const queryParams = ref({
  pageNo: 1,
  pageSize: 20,
  dateRange: getDateRangeQuick({ strategy: 'calendar-day' }) as [string, string],
  keyword: '',
});
/** 区间查询：展开面板默认快捷时间范围 */
const dateRangeShortcuts = buildDefaultDateRangeShortcuts();
/** 已生效的检索关键字；输入框草稿不得直接参与分页，避免未回车就带条件查空 */
const committedKeyword = ref('');
/** 防止分页/筛选并发时旧请求回写空表 */
let loadHistorySeq = 0;

const l2HeaderCellStyle = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const l2CellStyle = {
  borderColor: '#b0b5bf',
} as const;

/** 序号跨页 */
function rowIndexMethod(index: number) {
  return (queryParams.value.pageNo - 1) * queryParams.value.pageSize + index + 1;
}

/**
 * 按当前日期范围、已提交关键字与分页拉取就诊记录表格数据。
 */
const handleQuery = async () => {
  const seq = ++loadHistorySeq;
  loading.value = true;
  try {
    const [start, end] = queryParams.value.dateRange;
    const pageNo = Number(queryParams.value.pageNo) || 1;
    const pageSize = Number(queryParams.value.pageSize) || 20;
    queryParams.value.pageNo = pageNo;
    queryParams.value.pageSize = pageSize;
    const { list, total: totalCount } = await pageRegisterHistoryForTable({
      dateFrom: start ?? '',
      dateTo: end ?? '',
      keyword: committedKeyword.value,
      pageNo,
      pageSize,
    });
    if (seq !== loadHistorySeq) {
      return;
    }
    tableData.value = list;
    total.value = totalCount;
  } finally {
    if (seq === loadHistorySeq) {
      loading.value = false;
    }
  }
};

watch(
  () => props.dateRange,
  (range) => {
    if (!range) {
      return;
    }
    const [start, end] = range;
    const [currentStart, currentEnd] = queryParams.value.dateRange;
    if (start === currentStart && end === currentEnd) {
      return;
    }
    queryParams.value.dateRange = range;
    queryParams.value.pageNo = 1;
    void handleQuery();
  },
);

/**
 * 列表「患者信息」列：姓名/性别（年龄单独成列，见 patientAgeText）。
 */
function formatPatientInfoCell(row: RegisterHistoryTableRow): string {
  const name = String(row.patientName ?? '').trim();
  const gender = String(row.patientGenderText ?? '').trim();
  const parts = [name, gender].filter(Boolean);
  return parts.length > 0 ? parts.join('/') : '--';
}

/**
 * 列表单元格空值占位。
 */
function cellText(value: unknown): string {
  const t = String(value ?? '').trim();
  return t || '--';
}

/**
 * 参保地列展示。
 */
function insuplcAdmdvsCell(row: RegisterHistoryTableRow): string {
  const text = formatInsuplcAdmdvsDisplay(row.insuplcAdmdvs, row.insuplcAdmdvsName);
  const t = String(text ?? '').trim();
  return t || '--';
}

/**
 * 金额四舍五入保留两位小数（列表费用列、弹窗等共用）。
 */
function formatAmountTwoDecimals(value: unknown): string {
  const n = Number(value);
  if (!Number.isFinite(n)) {
    return '—';
  }
  return formatMoneyDisplay(n);
}

/**
 * 核对弹窗内空值展示。
 */
function historyDialogCell(value: string | undefined): string {
  const t = String(value ?? '').trim();
  return t || '—';
}

/**
 * 核对弹窗内挂号费金额（带 ¥）。
 */
function historyDialogAmountYuan(row: RegisterHistoryTableRow): string {
  const n = Number(row.amount);
  if (!Number.isFinite(n)) {
    return '—';
  }
  return formatMoneyYuanWithSymbol(n);
}

/**
 * 核对弹窗关闭后清空行与提交态。
 */
function onHistoryActionDialogClosed() {
  historyActionRow.value = null;
  actionDialogLoading.value = false;
  historyRefreshLoading.value = false;
  historyCredentialExpiredHint.value = false;
  paymentDetailRows.value = [];
  scanCode.value = '';
  scanStatusText.value = '';
  cancelOriginalPayChannelCodes.value = [];
  cancelRefundChannelItems.value = [];
  cancelDialogLoadingChannels.value = false;
}

function resolvePayError(error: unknown): { code?: string; message: string } {
  if (error && typeof error === 'object') {
    const row = error as {
      code?: string;
      message?: string;
      response?: { data?: { code?: string; message?: string } };
    };
    const data = row.response?.data;
    return {
      code: data?.code ?? row.code,
      message: String(data?.message ?? row.message ?? ''),
    };
  }
  return { message: String(error ?? '') };
}

/** HTTP 业务错误已由 request 拦截器提示，避免重复弹窗。 */
function isRequestLayerError(error: unknown): boolean {
  return Boolean(error && typeof error === 'object' && 'response' in error);
}

function resolveLocalActionErrorMessage(error: unknown, fallback: string): string {
  if (isRequestLayerError(error)) {
    return '';
  }
  if (error instanceof Error) {
    return error.message.trim() || fallback;
  }
  if (error && typeof error === 'object') {
    const maybeMessage = (error as { message?: unknown }).message;
    if (typeof maybeMessage === 'string' && maybeMessage.trim()) {
      return maybeMessage.trim();
    }
  }
  if (typeof error === 'string' && error.trim()) {
    return error.trim();
  }
  return fallback;
}

async function handleHistoryRescanRefresh() {
  const row = historyActionRow.value;
  if (!row?.paymentDraftId || !row.insurancePreSettled) {
    return;
  }
  historyRefreshLoading.value = true;
  try {
    const snapshot = await readYbEcVoucherSnapshot();
    const credential = snapshot?.insuranceCredential;
    if (!credential?.mdtrtCertNo) {
      return;
    }
    const refresh = await refreshRegisterFeeInsurancePreSettle({
      paymentDraftId: row.paymentDraftId,
      ybMediumType: credential.mdtrtCertType,
      ybCardInfo: credential.mdtrtCertNo,
    });
    historyActionRow.value = applyRefreshToHistoryRow(row, refresh);
    historyCredentialExpiredHint.value = false;
    ElMessage.success('已刷新医保预结算');
  } finally {
    historyRefreshLoading.value = false;
  }
}

/**
 * 是否可补打挂号小票（已产生成功支付流水）。
 */
function canReprintReceipt(row: RegisterHistoryTableRow): boolean {
  return Boolean(String(row.paymentId ?? '').trim());
}

/** 改支付方式弹窗 */
const reviseChannelVisible = ref(false);
/** 当前待改渠道的支付单主键 */
const reviseChannelPaymentId = ref('');

/**
 * 已成功缴费行可改自付渠道（与补打同前提：有 paymentId）。
 */
function canShowReviseChannel(row: RegisterHistoryTableRow): boolean {
  return canReprintReceipt(row);
}

/**
 * 打开改支付方式弹窗。
 */
function handleOpenReviseChannel(row: RegisterHistoryTableRow) {
  const paymentId = String(row.paymentId ?? '').trim();
  if (!paymentId) {
    return;
  }
  reviseChannelPaymentId.value = paymentId;
  reviseChannelVisible.value = true;
}

/**
 * 改渠道成功后刷新挂号历史列表。
 */
function handleReviseChannelSuccess(_payload: { payMethodText: string }) {
  emit('recordsChanged');
  void handleQuery();
}

/**
 * 待挂号（未收费）展示「取消」。
 * 自费与医保预结算均走 cancelPlannedRegistration（后端按需 2205/2202）。
 */
function canShowVoid(row: RegisterHistoryTableRow): boolean {
  return String(row.statusEnum ?? '').trim() === ENCOUNTER_STATUS_CODE.PLANNED;
}

/** 已挂号至完诊：展示窗口「退号」（已接诊时点退后由后端提示先取消接诊）。 */
function canShowCancel(row: RegisterHistoryTableRow): boolean {
  return ENCOUNTER_CANCELABLE_STATUS_CODES.has(row.statusEnum);
}

/** 待挂号到就诊中可改科室/医生；完诊、退号、取消不再改。 */
const DEPARTMENT_CHANGEABLE_STATUS_CODES: ReadonlySet<string> = new Set([
  ENCOUNTER_STATUS_CODE.PLANNED,
  ENCOUNTER_STATUS_CODE.REGISTERED,
  ENCOUNTER_STATUS_CODE.TRIAGED,
  ENCOUNTER_STATUS_CODE.IN_PROGRESS,
  ENCOUNTER_STATUS_CODE.ON_HOLD,
]);

function canShowChangeDepartment(row: RegisterHistoryTableRow): boolean {
  return DEPARTMENT_CHANGEABLE_STATUS_CODES.has(String(row.statusEnum ?? '').trim());
}

/** 行尾「更多」：补打 / 改支付 / 改科医，避免露出超过 3 个操作 */
function canShowHistoryMore(row: RegisterHistoryTableRow): boolean {
  return (
    canReprintReceipt(row) ||
    canShowReviseChannel(row) ||
    canShowChangeDepartment(row)
  );
}

/**
 * 按目标科室 + 本单号源类型拉取可挂号医生（科室 ∩ 可接诊号源）。
 * 不回填不在范围内的原医生，避免绕过号源一致性。
 */
async function loadDepartmentChangeDoctors(organizationId: string) {
  const deptId = String(organizationId ?? '').trim();
  if (!deptId) {
    departmentChangeDoctorOptions.value = [];
    return;
  }
  const healthcareServiceId = String(
    departmentChangeRow.value?.serviceTypeId ?? '',
  ).trim();
  departmentChangeDoctorLoading.value = true;
  try {
    const res = await listPractitioners({
      healthcareServiceId: healthcareServiceId || undefined,
      organizationId: deptId,
    });
    departmentChangeDoctorOptions.value = [...(res.practitionerOptions ?? [])];
  } catch (error) {
    departmentChangeDoctorOptions.value = [];
    const message = resolveLocalActionErrorMessage(error, '医生列表加载失败');
    if (message) {
      ElMessage.error(message);
    }
  } finally {
    departmentChangeDoctorLoading.value = false;
  }
}

/** 当前选中医生若不在下拉范围内则清空。 */
function clearDepartmentChangeDoctorIfUnavailable() {
  const selected = departmentChangeDoctorId.value.trim();
  if (!selected) {
    return;
  }
  const stillAvailable = departmentChangeDoctorOptions.value.some(
    (item) => String(item.value ?? '').trim() === selected,
  );
  if (!stillAvailable) {
    departmentChangeDoctorId.value = '';
  }
}

/**
 * 补打挂号小票。
 */
async function handleReprintReceipt(row: RegisterHistoryTableRow) {
  const paymentId = String(row.paymentId ?? '').trim();
  const encounterId = String(row.encounterId ?? '').trim();
  if (!paymentId) {
    ElMessage.warning('暂无支付单号，无法补打挂号小票');
    return;
  }
  reprintEncounterId.value = encounterId || null;
  reprintLoading.value = true;
  try {
    await printRegistrationReceipt({
      paymentId,
      encounterId: encounterId || undefined,
      jobName: '挂号小票（补打）',
    });
  } finally {
    reprintLoading.value = false;
    reprintEncounterId.value = null;
  }
}

/**
 * 打开收费核对弹窗（正式结算前由用户确认）。
 */
async function handleCharge(row: RegisterHistoryTableRow) {
  const draftId = String(row.paymentDraftId ?? '').trim();
  if (!draftId) {
    ElMessage.warning('当前记录无支付草稿，无法收费');
    return;
  }
  historyActionMode.value = 'charge';
  historyActionRow.value = row;
  const cashPay = historyPayableCashAmount(row);
  scanCode.value = '';
  scanStatusText.value = '';
  insuranceReversedLock.value = false;
  historyCredentialExpiredHint.value = false;
  await refreshPayChannelsForDialog();
  seedPaymentDetailRows(cashPay);
  historyActionDialogVisible.value = true;
}

/**
 * 弹窗内确认收费：提交挂号费正式结算后刷新列表。
 */
async function executeChargeRegister() {
  // 防连点：loading 中忽略二次确认
  if (actionDialogLoading.value || historyRefreshLoading.value) {
    return;
  }
  const row = historyActionRow.value;
  if (!row || historyActionMode.value !== 'charge') {
    return;
  }
  const draftId = String(row.paymentDraftId ?? '').trim();
  if (!draftId) {
    return;
  }
  // 扫码失败已整单撤销：禁止同窗再扫，须重新挂号
  if (insuranceReversedLock.value) {
    ElMessage.warning(REGISTER_ABORT_AFTER_UNION_PAY_FAILURE_MESSAGE);
    return;
  }
  const cashPay = historyPayableCashAmount(row);
  const needScanPay =
    cashPay > 0.001 && hasScanPayInCashPaymentRows(paymentDetailRows.value);
  /** 半成功：本机已有银联成功凭证时允许空付款码，走补结算而非重扫 */
  const halfSuccessLocked = hasCachedClientScanSuccess(draftId);
  if (needScanPay && !halfSuccessLocked && !scanCode.value.trim()) {
    ElMessage.warning('请输入付款码');
    return;
  }
  /** 医保挂号：先 2207 成功再银联，避免 2207 失败时款已扣、就诊仍待挂号 */
  const chsBeforeScan = Boolean(row.insurancePreSettled) && needScanPay;
  actionDialogLoading.value = true;
  scanStatusText.value = '';
  let chs2207BeforeScanDone = false;
  let payCash = cashPay;
  try {
    if (chsBeforeScan) {
      const ybConfirm = await httpConfirmOutpatientInsuranceBeforeScan({
        paymentDraftId: draftId,
        encounterId:
          row.encounterId === null || row.encounterId === undefined
            ? undefined
            : String(row.encounterId),
      });
      if ((ybConfirm?.confirmedBatchCount ?? 0) < 1) {
        insuranceReversedLock.value = true;
        ElMessage.error('医保结算未确认，请关闭后重新挂号，勿扫码');
        return;
      }
      if (ybConfirm?.patientCashAmount != null && ybConfirm.patientCashAmount !== '') {
        const ybCash = Number(ybConfirm.patientCashAmount);
        if (Number.isFinite(ybCash)) {
          payCash = Math.max(0, ybCash);
        }
      }
      // 2207 后个人现金可能变动：单行改写金额，多行须已对齐否则阻断
      if (!alignCashPaymentRowsToReceivable(paymentDetailRows.value, payCash)) {
        ElMessage.warning('医保确认后个人现金已变，请关闭后重新预结算并调整支付明细');
        return;
      }
      chs2207BeforeScanDone = true;
    }

    // Gate：明细合计=应收；扫码至多一条
    const detailError = validateCashPaymentDetailsAgainstReceivable(
      paymentDetailRows.value,
      payCash,
    );
    if (detailError) {
      ElMessage.warning(detailError);
      return;
    }

    const scanRowAmount = resolveExclusiveScanPayRowAmount(paymentDetailRows.value);
    let clientScanResult;
    if (needScanPay && scanRowAmount != null && scanRowAmount > 0.001) {
      await refreshUnionPayCapabilities();
      if (!scanPayEnabled.value) {
        ElMessage.error('请启动本地客户端（Zxplat.Win）并确认银联组件已安装');
        return;
      }
      scanStatusText.value = halfSuccessLocked ? '银联已扣款，正在补结算…' : '等待支付结果…';
      try {
        const scanOutcome = await submitScanPayment({
          paymentDraftId: draftId,
          amount: scanRowAmount,
          scanCode: scanCode.value,
        });
        clientScanResult = scanOutcome.clientScanResult;
      } catch (scanError) {
        if (chs2207BeforeScanDone) {
          if (isUncertainUnionPayScanFailure(scanError)) {
            insuranceReversedLock.value = true;
            ElMessage.error(UNION_PAY_SCAN_UNCERTAIN_MESSAGE);
            throw scanError;
          }
          try {
            const abortResult = await httpAbortRegisterAfterUnionPayFailure({
              encounterId: String(row.encounterId),
              paymentDraftId: draftId,
            });
            insuranceReversedLock.value = true;
            clearCachedClientScanResult(draftId);
            const tip =
              abortResult?.message?.trim() || REGISTER_ABORT_AFTER_UNION_PAY_FAILURE_MESSAGE;
            ElMessage.error(tip);
            historyActionDialogVisible.value = false;
            historyActionRow.value = null;
            await handleQuery();
            emit('recordsChanged');
            return;
          } catch {
            ElMessage.error(
              '网银收款失败，且本单撤销未完成，请联系信息科/医保办，勿重复扫码或重复收费',
            );
          }
        }
        throw scanError;
      }
    }
    const payDetails =
      payCash > 0.001 ? buildRegisterPaymentDetailsForSubmit(paymentDetailRows.value) : [];

    const payResult = await (clientScanResult
      ? settleWithScanRecovery(
          clientScanResult,
          () =>
            payRegisterFee({
              paymentDetails: payDetails,
              paymentDraftId: draftId,
              clientScanResult,
            }),
          { paymentDraftId: draftId, refundAmountYuan: scanRowAmount ?? cashPay },
        )
      : payRegisterFee({
          paymentDetails: payDetails,
          paymentDraftId: draftId,
        }));
    if (clientScanResult) {
      clearCachedClientScanResult(draftId);
    }
    historyActionDialogVisible.value = false;
    historyActionRow.value = null;
    ElMessage.success('收费成功');
    await handleQuery();
    emit('recordsChanged');
    // 按号别原价判定零元号；医保全报后现金 0 仍自动打小票
    const skipAutoPrint = shouldSkipAutoPrintRegistrationReceipt({
      originalFeeAmount: row.amount,
      insurancePreSettled: row.insurancePreSettled,
      ybFundPaySumamt: row.ybFundPaySumamt,
      ybAcctPay: row.ybAcctPay,
    });
    if (!skipAutoPrint) {
      schedulePrintRegistrationReceipt({
        encounterId: payResult?.encounterId ?? row.encounterId,
        paymentId: payResult?.paymentId,
        jobName: '挂号小票',
      });
    }
  } catch (error) {
    if (error instanceof ScanSettleRefundedError) {
      ElMessage.warning(error.message);
      scanStatusText.value = '';
      return;
    }
    if (error instanceof ScanSettleIncompleteError) {
      ElMessage.error(error.message);
      scanStatusText.value = '银联已扣款，请补结算或银联退货，勿重复扫码';
      return;
    }
    const { code, message } = resolvePayError(error);
    // INS-015：拦截器已跳过重复 toast，本页展示重读提示
    if (isInsuranceCredentialExpiredError(code, message)) {
      historyCredentialExpiredHint.value = true;
      ElMessage.warning(message || formatInsuranceCredentialExpiredHint());
    } else if (message) {
      ElMessage.error(message);
    }
  } finally {
    actionDialogLoading.value = false;
  }
}

function historyPayableCashAmount(row: RegisterHistoryTableRow): number {
  if (row.insurancePreSettled) {
    const cash = Number(row.ybPsnCashPay ?? 0);
    return Number.isFinite(cash) ? cash : 0;
  }
  const amount = Number(row.amount ?? 0);
  return Number.isFinite(amount) ? amount : 0;
}

/**
 * 退号弹窗渠道行：金额只认挂号费支付明细，同一渠道已由后端汇总。
 * 不用就诊预结算个人现金，避免未收费处方的 2206 现金盖住挂号费。
 */
function buildCancelRefundChannelItems(
  details: OriginalPayChannelAmountDto[],
  options: PayChannelOption[],
): RefundChannelDisplayItem[] {
  const items: RefundChannelDisplayItem[] = [];
  for (const detail of details) {
    const code = String(detail?.payChannelCode ?? '').trim();
    // 无渠道码无法对应原路退回
    if (!code) {
      continue;
    }
    const amount = Number(detail.amount);
    // 非正数不是本次应退实付
    if (!Number.isFinite(amount) || amount <= 0.001) {
      continue;
    }
    const label = resolvePayChannelDisplayLabel(code, options);
    items.push({
      amount,
      label: label || '原支付渠道',
    });
  }
  return items;
}

/**
 * 打开退号核对弹窗：渠道金额取挂号费支付明细，与退号逆向单同源。
 */
async function handleCancel(row: RegisterHistoryTableRow) {
  historyActionMode.value = 'cancel';
  historyActionRow.value = row;
  cancelOriginalPayChannelCodes.value = [];
  cancelRefundChannelItems.value = [];
  historyActionDialogVisible.value = true;

  const paymentId = String(row.paymentId ?? '').trim();

  cancelDialogLoadingChannels.value = true;
  try {
    await ensurePayChannelsLoaded();
    // 无挂号支付流水时不展示渠道金额，避免拿就诊预结算顶上
    if (!paymentId) {
      return;
    }
    try {
      const rows = await httpListOriginalPayChannelAmounts({ paymentId });
      const details = Array.isArray(rows) ? rows : [];
      cancelOriginalPayChannelCodes.value = details
        .map((item) => String(item?.payChannelCode ?? '').trim())
        .filter(Boolean);
      cancelRefundChannelItems.value = buildCancelRefundChannelItems(
        details,
        payChannelOptions.value,
      );
    } catch {
      // 金额接口失败时只保留渠道码供银联判断，渠道行不填金额
      try {
        const codes = await httpListOriginalPayChannelCodes({ paymentId });
        cancelOriginalPayChannelCodes.value = Array.isArray(codes)
          ? codes.map((code) => String(code ?? '').trim()).filter(Boolean)
          : [];
      } catch {
        cancelOriginalPayChannelCodes.value = [];
      }
    }
  } finally {
    cancelDialogLoadingChannels.value = false;
  }
}

/**
 * 打开改科室/医生弹窗；科室下拉与挂号表单同源，医生按目标科室 ∩ 本单号源联动。
 */
async function handleChangeDepartment(row: RegisterHistoryTableRow) {
  departmentChangeRow.value = row;
  departmentChangeTargetId.value = String(row.organizationId ?? '');
  departmentChangeDoctorId.value = String(row.practitionerId ?? '');
  departmentChangeVisible.value = true;
  const loadTasks: Promise<void>[] = [
    loadDepartmentChangeDoctors(departmentChangeTargetId.value),
  ];
  if (departmentChangeOptions.value.length === 0) {
    loadTasks.push(
      (async () => {
        try {
          const init = await loadRegisterFormInit({});
          departmentChangeOptions.value = [...init.departmentOptions];
        } catch (error) {
          const message = resolveLocalActionErrorMessage(error, '科室列表加载失败');
          if (message) {
            ElMessage.error(message);
          }
        }
      })(),
    );
  }
  await Promise.all(loadTasks);
  clearDepartmentChangeDoctorIfUnavailable();
}

/**
 * 目标科室变更：重拉医生（科室 ∩ 本单号源）；原医生不在范围则清空。
 */
async function handleDepartmentChangeTargetChange(departmentId: string) {
  await loadDepartmentChangeDoctors(departmentId);
  clearDepartmentChangeDoctorIfUnavailable();
}

/**
 * 提交改科室/医生。科室变化且已医保挂号时后端会重挂，失败信息直接展示。
 */
async function confirmChangeDepartment() {
  const row = departmentChangeRow.value;
  const departmentId = departmentChangeTargetId.value.trim();
  const practitionerId = departmentChangeDoctorId.value.trim();
  if (!row || !departmentId) {
    ElMessage.warning('请选择目标科室');
    return;
  }
  const sameDepartment = departmentId === String(row.organizationId ?? '');
  const sameDoctor = practitionerId === String(row.practitionerId ?? '').trim();
  if (sameDepartment && sameDoctor) {
    ElMessage.warning('挂号科室与医生均未变化');
    return;
  }
  departmentChangeSubmitting.value = true;
  try {
    const result = await changeRegistrationDepartment({
      departmentId,
      encounterId: row.encounterId,
      practitionerId: practitionerId || null,
    });
    departmentChangeVisible.value = false;
    departmentChangeRow.value = null;
    departmentChangeDoctorId.value = '';
    if (result?.insurancePlatformChanged) {
      ElMessage.success('已修改，医保挂号已按新科室重挂');
    } else if (sameDepartment) {
      ElMessage.success('医生已修改');
    } else {
      ElMessage.success('科室已修改');
    }
    await handleQuery();
    emit('recordsChanged');
  } catch (error) {
    const message = resolveLocalActionErrorMessage(error, '修改失败，请稍后重试');
    if (message) {
      ElMessage.error(message);
    }
  } finally {
    departmentChangeSubmitting.value = false;
  }
}

/**
 * 打开取消核对弹窗（PLANNED 未收费）。
 */
function handleVoid(row: RegisterHistoryTableRow) {
  historyActionMode.value = 'void';
  historyActionRow.value = row;
  historyActionDialogVisible.value = true;
}

/**
 * 弹窗内确认取消：调用 cancelPlannedRegistration（未上平台纯本地；有平台按需 2205/2202）。
 */
async function executeVoidRegister() {
  const row = historyActionRow.value;
  if (!row || historyActionMode.value !== 'void') {
    return;
  }
  actionDialogLoading.value = true;
  try {
    await cancelPlannedRegisterEncounter({
      cancelReason: '窗口取消挂号',
      encounterId: row.encounterId,
    });
    historyActionDialogVisible.value = false;
    historyActionRow.value = null;
    ElMessage.success('取消成功');
    await handleQuery();
    emit('recordsChanged');
  } catch (error) {
    const message = resolveLocalActionErrorMessage(error, '取消失败，请稍后重试');
    if (message) {
      ElMessage.error(message);
    }
  } finally {
    actionDialogLoading.value = false;
  }
}

/**
 * 弹窗内确认退号：调用接口成功后刷新列表。
 */
async function executeCancelRegister() {
  const row = historyActionRow.value;
  if (!row || historyActionMode.value !== 'cancel') {
    return;
  }
  actionDialogLoading.value = true;
  try {
    let clientRefundResult;
    const paymentId = String(row.paymentId ?? '').trim();
    if (paymentId) {
      try {
        clientRefundResult =
          (await submitScanRefund({
            originalPaymentId: paymentId,
            originalPayChannelCodes: cancelOriginalPayChannelCodes.value,
            refundAmountYuan: row.amount,
          })) ?? undefined;
      } catch (error) {
        const message = error instanceof Error ? error.message : '退费前银联校验失败，请稍后重试';
        ElMessage.error(message);
        return;
      }
    }

    const result = await cancelRegisterEncounter({
      cancelReason: '窗口退号',
      encounterId: row.encounterId,
      ...(clientRefundResult ? { clientRefundResult } : {}),
    });
    if (paymentId) {
      clearCachedClientRefundResult(paymentId);
    }
    historyActionDialogVisible.value = false;
    historyActionRow.value = null;
    ElMessage.success('退号成功');
    if (result.appointmentReleaseMessage) {
      ElMessage.info(result.appointmentReleaseMessage);
    } else if (row.hasLinkedAppointment) {
      ElMessage.info('关联预约已按院点策略释放');
    }
    await handleQuery();
    emit('recordsChanged');
  } catch (error) {
    const message = resolveLocalActionErrorMessage(error, '退号失败，请稍后重试');
    if (message) {
      ElMessage.error(message);
    }
  } finally {
    actionDialogLoading.value = false;
  }
}

/**
 * 表格分页变更：写回页码与每页条数后重新查询（沿用已提交关键字）。
 */
const handlePagination = ({ page, limit }: { limit: number; page: number }) => {
  queryParams.value.pageNo = Number(page) || 1;
  queryParams.value.pageSize = Number(limit) || queryParams.value.pageSize || 20;
  void handleQuery();
};

/**
 * 关键字搜索：提交输入草稿后回到第一页再查。
 */
const handleKeywordSearch = async () => {
  const draft =
    props.toolbarMode === 'hidden'
      ? String(keywordModel.value ?? '')
      : String(queryParams.value.keyword ?? '');
  committedKeyword.value = draft.trim();
  queryParams.value.keyword = committedKeyword.value;
  queryParams.value.pageNo = 1;
  await handleQuery();
};

/**
 * 日期范围变更：同样回到第一页再查（区间变了结果集可能变短）。
 */
const handleDateRangeChange = () => {
  queryParams.value.pageNo = 1;
  handleQuery();
};

/**
 * 重置查询条件为当天并清空关键字后重查。
 */
function handleQueryReset() {
  queryParams.value.keyword = '';
  committedKeyword.value = '';
  queryParams.value.dateRange = getDateRangeQuick({ strategy: 'calendar-day' }) as [string, string];
  queryParams.value.pageNo = 1;
  void handleQuery();
}

/** 快捷筛：入参为 `getDateRangeQuick` 的规则对象，各页按需组合 */
function applyDateRangeQuick(spec: DateRangeQuickSpec) {
  queryParams.value.dateRange = getDateRangeQuick(spec) as [string, string];
  handleDateRangeChange();
}

/** 进入页面默认按父级日期（缺省今天）拉一次列表（不等待本地 Win / 支付渠道 init） */
onMounted(() => {
  if (props.dateRange) {
    queryParams.value.dateRange = props.dateRange;
  }
  void handleQuery();
  void ensurePayChannelsLoaded();
});

/** 供父页在挂号成功等场景触发右侧列表刷新 */
defineExpose({
  refresh: handleQuery,
  search: handleKeywordSearch,
});
</script>

<template>
  <div class="register-history flex h-full min-h-0 flex-1 flex-col overflow-hidden">
    <L2ListShell
      class="register-history__shell h-full min-h-0 flex-1"
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template v-if="showDateToolbar || showKeywordToolbar" #query>
        <L2QueryBar :searching="loading" @search="handleKeywordSearch" @reset="handleQueryReset">
          <L2QueryField v-if="showKeywordToolbar" label="关键词">
            <SelectFuzzyInput
              v-model="queryParams.keyword"
              placeholder="患者姓名/就诊号"
              @search="handleKeywordSearch"
            />
          </L2QueryField>
          <L2QueryField v-if="showDateToolbar" label="挂号日期" wide>
            <ElDatePicker
              v-model="queryParams.dateRange"
              type="daterange"
              unlink-panels
              range-separator="至"
              start-placeholder="开始"
              end-placeholder="结束"
              value-format="YYYY-MM-DD"
              :shortcuts="dateRangeShortcuts"
              @change="handleDateRangeChange"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>
      <template v-if="showDateToolbar" #toolbar>
        <ElButton @click="applyDateRangeQuick({ strategy: 'calendar-day' })">今天</ElButton>
        <ElButton @click="applyDateRangeQuick({ strategy: 'calendar-week' })">本周</ElButton>
        <ElButton @click="applyDateRangeQuick({ strategy: 'calendar-month' })">本月</ElButton>
        <span class="flex-1" />
        <ElButton :icon="Refresh" circle title="刷新" @click="handleKeywordSearch" />
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="encounterId"
        highlight-current-row
        :header-cell-style="l2HeaderCellStyle"
        :cell-style="l2CellStyle"
      >
        <ElTableColumn
          type="index"
          label="序号"
          width="56"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn
          prop="encounterBusNo"
          label="就诊号"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ cellText(row.encounterBusNo) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="患者信息" min-width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ formatPatientInfoCell(row) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="patientAgeText" label="年龄" width="56" align="center">
          <template #default="{ row }">
            {{ cellText(row.patientAgeText) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="contactPhone" label="联系电话" min-width="110" align="center">
          <template #default="{ row }">
            {{ cellText(row.contactPhone) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="organizationName" label="科室" min-width="100" align="center">
          <template #default="{ row }">
            {{ cellText(row.organizationName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="doctorName" label="医生" min-width="88" align="center">
          <template #default="{ row }">
            {{ cellText(row.doctorName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="费用性质" min-width="160" align="center">
          <template #default="{ row }">
            <span class="register-history__fee-type">
              <span>{{ cellText(row.contractName) }}</span>
              <InsutypeCashierTag :insutype="row.insutype" />
            </span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="insuplcAdmdvs" label="参保地" min-width="100" align="center">
          <template #default="{ row }">
            {{ insuplcAdmdvsCell(row) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="serviceTypeName" label="挂号类型" min-width="100" align="center">
          <template #default="{ row }">
            {{ cellText(row.serviceTypeName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="amount" label="挂号费" width="100" align="right" header-align="right">
          <template #default="{ row }">
            <template v-if="Number.isFinite(Number(row.amount))">
              {{ formatMoneyYuanWithSymbol(row.amount) }}
            </template>
            <template v-else>--</template>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="cashierName" label="收费人" min-width="88" align="center">
          <template #default="{ row }">
            {{ cellText(row.cashierName) }}
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="startTime"
          label="挂号时间"
          width="168"
          align="center"
          show-overflow-tooltip
          class-name="register-history__time-cell"
        >
          <template #default="{ row }">
            <span class="register-history__time">{{ cellText(row.startTime) }}</span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusText" label="状态" min-width="88" align="center">
          <template #default="{ row }">
            <ElTag
              class="register-history__status-tag"
              :type="tagTypeByCode(row.statusEnum, ENCOUNTER_STATUS_EL_TAG_MAP)"
              effect="light"
            >
              {{
                row.statusEnum === ENCOUNTER_STATUS_CODE.CANCELLED
                  ? '退号'
                  : cellText(row.statusText)
              }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" fixed="right" width="168" align="center">
          <template #default="{ row }">
            <div class="register-history__actions">
              <ElButton
                type="primary"
                link
                :disabled="row.statusEnum !== ENCOUNTER_STATUS_CODE.PLANNED"
                @click="handleCharge(row)"
              >
                收费
              </ElButton>
              <ElButton v-if="canShowVoid(row)" type="danger" link @click="handleVoid(row)">
                取消
              </ElButton>
              <ElButton v-else-if="canShowCancel(row)" type="danger" link @click="handleCancel(row)">
                退号
              </ElButton>
              <ElDropdown v-if="canShowHistoryMore(row)" trigger="click">
                <ElButton type="primary" link>更多</ElButton>
                <template #dropdown>
                  <ElDropdownMenu>
                    <ElDropdownItem
                      v-if="canReprintReceipt(row)"
                      :disabled="
                        reprintLoading && reprintEncounterId === String(row.encounterId ?? '')
                      "
                      @click="handleReprintReceipt(row)"
                    >
                      补打
                    </ElDropdownItem>
                    <ElDropdownItem
                      v-if="canShowReviseChannel(row)"
                      @click="handleOpenReviseChannel(row)"
                    >
                      改支付方式
                    </ElDropdownItem>
                    <ElDropdownItem
                      v-if="canShowChangeDepartment(row)"
                      @click="handleChangeDepartment(row)"
                    >
                      改科室/医生
                    </ElDropdownItem>
                  </ElDropdownMenu>
                </template>
              </ElDropdown>
            </div>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <AppDialog
      v-model="historyActionDialogVisible"
      class="register-history-action-dialog"
      :title="historyActionTitle"
      width="560px"
      append-to-body
      destroy-on-close
      @opened="onHistoryActionDialogOpened"
      @closed="onHistoryActionDialogClosed"
    >
      <div
        v-if="historyActionRow"
        class="register-history-action-dialog__body text-left text-[14px] leading-relaxed"
      >
        <template v-if="historyActionMode === 'charge'">
          <div class="register-history-action-dialog__amount">
            <span class="register-history-action-dialog__amount-label">应收金额</span>
            <span class="register-history-action-dialog__amount-value">{{
              historyDialogAmountYuan({
                ...historyActionRow,
                amount: historyPayableCashAmount(historyActionRow),
              })
            }}</span>
          </div>

          <div class="register-history-action-dialog__meta">
            <div class="register-history-action-dialog__meta-row">
              <span>就诊号</span>
              <span class="break-all">{{
                historyDialogCell(historyActionRow.encounterBusNo)
              }}</span>
            </div>
            <div class="register-history-action-dialog__meta-row">
              <span>患者</span>
              <span class="break-all">{{ historyDialogCell(historyActionRow.patientName) }}</span>
            </div>
            <div class="register-history-action-dialog__meta-row">
              <span>挂号类型</span>
              <span class="break-all">{{
                historyDialogCell(historyActionRow.serviceTypeName)
              }}</span>
            </div>
            <template v-if="historyActionRow.insurancePreSettled">
              <div class="register-history-action-dialog__meta-row">
                <span>基金支付</span>
                <span>{{
                  historyDialogAmountYuan({
                    ...historyActionRow,
                    amount: historyActionRow.ybFundPaySumamt ?? 0,
                  })
                }}</span>
              </div>
              <div class="register-history-action-dialog__meta-row">
                <span>个账支付</span>
                <span>{{
                  historyDialogAmountYuan({
                    ...historyActionRow,
                    amount: historyActionRow.ybAcctPay ?? 0,
                  })
                }}</span>
              </div>
            </template>
          </div>

          <ElAlert
            v-if="historyActionRow.insurancePreSettled && historyCredentialExpiredHint"
            class="mt-3"
            type="warning"
            :closable="false"
            show-icon
            :title="formatInsuranceCredentialExpiredHint()"
          />

          <div v-if="historyActionRow.insurancePreSettled" class="mt-3">
            <ElButton
              type="warning"
              plain
              :loading="historyRefreshLoading"
              :disabled="actionDialogLoading"
              @click="handleHistoryRescanRefresh"
            >
              重新扫医保码并刷新预结算
            </ElButton>
          </div>

          <div class="register-history-action-dialog__pay">
            <div class="register-history-action-dialog__section-title">支付方式</div>
            <MultiPaymentDetailRows
              v-if="historyPayableCashAmount(historyActionRow) > 0.001"
              v-model="paymentDetailRows"
              :pay-channel-options="effectivePayChannelOptions"
              :receivable-amount="historyPayableCashAmount(historyActionRow)"
              :disabled="actionDialogLoading"
            />
            <p v-else class="text-[13px] text-[var(--el-text-color-secondary)]">
              {{
                historyActionRow.insurancePreSettled
                  ? '医保已全额覆盖，无需额外现金支付'
                  : '本单金额为 0，无需支付'
              }}
            </p>
          </div>

          <div v-if="showScanPaySection" class="register-history-action-dialog__scan">
            <ElInput
              ref="scanCodeInputRef"
              v-model="scanCode"
              clearable
              placeholder="请扫码或输入付款码（仅扫码行金额），回车确认收费"
              @keyup.enter="executeChargeRegister"
            />
            <p v-if="scanStatusText" class="register-history-action-dialog__scan-status">
              {{ scanStatusText }}
            </p>
          </div>
        </template>

        <template v-else-if="historyActionMode === 'void'">
          <div
            class="mb-1 border-0 border-b border-solid border-[var(--el-border-color-lighter)] pb-1 text-[14px] font-semibold text-[var(--el-text-color-primary)]"
          >
            取消说明
          </div>
          <p class="text-[13px] leading-relaxed text-[var(--el-text-color-regular)]">
            确认后将取消本笔未收费挂号并作废支付草稿。若本单已做过挂号费医保预结算，将按需撤销未结算明细与平台挂号（med_type=12）；未上平台则仅本地取消。
          </p>
        </template>

        <template v-else>
          <div class="register-history-action-dialog__amount">
            <span class="register-history-action-dialog__amount-label">退费金额</span>
            <span class="register-history-action-dialog__amount-value">{{
              historyDialogAmountYuan(historyActionRow)
            }}</span>
          </div>

          <div class="register-history-action-dialog__refund-channels">
            <div class="register-history-action-dialog__section-title">退费渠道（原路返回）</div>
            <div
              v-if="cancelDialogLoadingChannels"
              class="text-[13px] text-[var(--el-text-color-secondary)]"
            >
              正在加载原支付渠道…
            </div>
            <template v-else-if="cancelRefundChannelItems.length > 0">
              <div
                v-for="(item, idx) in cancelRefundChannelItems"
                :key="`${item.label}-${idx}`"
                class="register-history-action-dialog__refund-channel-row"
              >
                <span>{{ item.label }}</span>
                <strong v-if="item.amount != null">{{
                  formatMoneyYuanWithSymbol(item.amount)
                }}</strong>
                <strong v-else>原路返回</strong>
              </div>
            </template>
            <p v-else class="text-[13px] text-[var(--el-text-color-secondary)]">
              按原支付渠道原路返回
            </p>
          </div>

          <div
            class="mb-1 mt-4 border-0 border-b border-solid border-[var(--el-border-color-lighter)] pb-1 text-[14px] font-semibold text-[var(--el-text-color-primary)]"
          >
            就诊与患者
          </div>
          <div class="grid grid-cols-[96px_1fr] gap-x-2 gap-y-1 py-0.5">
            <span class="text-[var(--el-text-color-regular)]">就诊号</span>
            <span class="break-all text-[var(--el-text-color-primary)]">{{
              historyDialogCell(historyActionRow.encounterBusNo)
            }}</span>
            <span class="text-[var(--el-text-color-regular)]">患者姓名</span>
            <span class="break-all text-[var(--el-text-color-primary)]">{{
              historyDialogCell(historyActionRow.patientName)
            }}</span>
            <span class="text-[var(--el-text-color-regular)]">联系电话</span>
            <span class="break-all text-[var(--el-text-color-primary)]">{{
              historyDialogCell(historyActionRow.contactPhone)
            }}</span>
          </div>
          <div
            class="mb-1 mt-4 border-0 border-b border-solid border-[var(--el-border-color-lighter)] pb-1 text-[14px] font-semibold text-[var(--el-text-color-primary)]"
          >
            挂号信息
          </div>
          <div class="grid grid-cols-[96px_1fr] gap-x-2 gap-y-1 py-0.5">
            <span class="text-[var(--el-text-color-regular)]">挂号科室</span>
            <span class="break-all text-[var(--el-text-color-primary)]">{{
              historyDialogCell(historyActionRow.organizationName)
            }}</span>
            <span class="text-[var(--el-text-color-regular)]">接诊医生</span>
            <span class="break-all text-[var(--el-text-color-primary)]">{{
              historyDialogCell(historyActionRow.doctorName)
            }}</span>
            <span class="text-[var(--el-text-color-regular)]">挂号类型</span>
            <span class="break-all text-[var(--el-text-color-primary)]">{{
              historyDialogCell(historyActionRow.serviceTypeName)
            }}</span>
            <span class="text-[var(--el-text-color-regular)]">挂号时间</span>
            <span class="text-[var(--el-text-color-primary)]">{{
              historyDialogCell(historyActionRow.startTime)
            }}</span>
            <span class="text-[var(--el-text-color-regular)]">当前状态</span>
            <span class="text-[var(--el-text-color-primary)]">{{
              historyDialogCell(historyActionRow.statusText)
            }}</span>
          </div>
        </template>
      </div>

      <template #footer>
        <div class="flex justify-end gap-2">
          <ElButton :disabled="actionDialogLoading" @click="historyActionDialogVisible = false">
            取消
          </ElButton>
          <ElButton
            v-if="historyActionMode === 'charge'"
            type="primary"
            :loading="actionDialogLoading"
            @click="executeChargeRegister"
          >
            确认收费
          </ElButton>
          <ElButton
            v-else-if="historyActionMode === 'void'"
            type="danger"
            :loading="actionDialogLoading"
            @click="executeVoidRegister"
          >
            确认取消
          </ElButton>
          <ElButton
            v-else-if="historyActionMode === 'cancel'"
            type="danger"
            :loading="actionDialogLoading"
            @click="executeCancelRegister"
          >
            确认退号
          </ElButton>
        </div>
      </template>
    </AppDialog>

    <AppDialog
      v-model="departmentChangeVisible"
      title="修改科室/医生"
      width="520px"
      append-to-body
      destroy-on-close
      class="register-history-department-change-dialog"
    >
      <div v-if="departmentChangeRow" class="register-history-department-change">
        <div class="register-history-department-change__summary">
          <div class="register-history-department-change__summary-title">
            {{ departmentChangeRow.patientName }}
          </div>
          <div class="register-history-department-change__summary-grid">
            <div class="register-history-department-change__summary-item">
              <span>当前科室</span>
              <strong>{{ departmentChangeRow.organizationName || '—' }}</strong>
            </div>
            <div class="register-history-department-change__summary-item">
              <span>当前医生</span>
              <strong>{{ departmentChangeRow.doctorName || '未指定' }}</strong>
            </div>
            <div class="register-history-department-change__summary-item">
              <span>号源类型</span>
              <strong>{{ departmentChangeRow.serviceTypeName || '—' }}</strong>
            </div>
          </div>
        </div>

        <div class="register-history-department-change__form">
          <label class="register-history-department-change__label">目标科室</label>
          <ElSelect
            v-model="departmentChangeTargetId"
            filterable
            placeholder="请选择门诊科室"
            class="register-history-department-change__control"
            @change="handleDepartmentChangeTargetChange"
          >
            <ElOption
              v-for="item in departmentChangeOptions"
              :key="item.value"
              :label="item.label"
              :value="String(item.value)"
            />
          </ElSelect>

          <label class="register-history-department-change__label">目标医生</label>
          <ElSelect
            v-model="departmentChangeDoctorId"
            filterable
            clearable
            :loading="departmentChangeDoctorLoading"
            placeholder="仅列出可接诊本单号源的医生；可不选"
            class="register-history-department-change__control"
          >
            <ElOption
              v-for="item in departmentChangeDoctorOptions"
              :key="item.value"
              :label="item.label"
              :value="String(item.value)"
            />
          </ElSelect>
        </div>

        <p class="register-history-department-change__hint">
          目标医生须属目标科室，且可接诊本单号源类型（号源类型不变、不重占号源）。可只改科室、只改医生，或两者一起改；医生非必选。换科室且已在医保挂号、尚未上传费用时，会按新科室重挂；已结算请先退号。不改接诊医生。
        </p>
      </div>
      <template #footer>
        <ElButton @click="departmentChangeVisible = false">取消</ElButton>
        <ElButton type="primary" :loading="departmentChangeSubmitting" @click="confirmChangeDepartment">
          确认修改
        </ElButton>
      </template>
    </AppDialog>

    <ReviseSelfPayChannelsDialog
      v-model="reviseChannelVisible"
      :payment-id="reviseChannelPaymentId"
      @success="handleReviseChannelSuccess"
    />
  </div>
</template>

<style scoped>
/* 嵌在历史区：去掉 L2 外壳二重线框 */
.register-history__shell {
  border: none !important;
  border-radius: 0 !important;
}

/*
 * 密度交给 L2（pad 5px）+ layout-viewport-compact（表头 32 / 行 34）。
 * 禁止再叠 line-height/padding，否则 1600 窄屏表头会被撑到接近两行。
 */
.register-history :deep(.el-table .cell) {
  white-space: nowrap;
}

.register-history__fee-type {
  display: inline-flex;
  flex-wrap: nowrap;
  gap: 4px;
  align-items: center;
  justify-content: center;
  max-width: 100%;
  overflow: hidden;
}

.register-history__status-tag {
  height: 22px;
  padding: 0 7px;
  line-height: 20px;
}

.register-history__time {
  display: inline-block;
  white-space: nowrap;
}

.register-history__actions {
  display: inline-flex;
  flex-wrap: nowrap;
  gap: 0;
  align-items: center;
  white-space: nowrap;
}

.register-history__actions :deep(.el-button.is-link) {
  height: auto;
  padding: 0 4px;
  line-height: 22px;
}

.register-history-department-change {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.register-history-department-change__summary {
  padding: 14px 16px;
  border-radius: 10px;
  background: linear-gradient(180deg, #f5f9ff 0%, #eef4fc 100%);
  border: 1px solid #e2ebf5;
}

.register-history-department-change__summary-title {
  margin-bottom: 10px;
  font-size: 16px;
  font-weight: 600;
  color: #1a2b3c;
  line-height: 1.3;
}

.register-history-department-change__summary-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px 16px;
}

.register-history-department-change__summary-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.register-history-department-change__summary-item > span {
  font-size: 12px;
  color: #6b7c8f;
}

.register-history-department-change__summary-item > strong {
  font-size: 13px;
  font-weight: 600;
  color: #1a2b3c;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.register-history-department-change__form {
  display: grid;
  grid-template-columns: 72px 1fr;
  gap: 12px 10px;
  align-items: center;
}

.register-history-department-change__label {
  font-size: 13px;
  color: #5a6b7d;
  line-height: 1.2;
}

.register-history-department-change__control {
  width: 100%;
}

.register-history-department-change__hint {
  margin: 0;
  padding: 10px 12px;
  font-size: 12px;
  line-height: 1.55;
  color: #5a6b7d;
  background: #f8fafc;
  border-radius: 8px;
  border: 1px solid #eef2f6;
}

.register-history-action-dialog__body {
  max-height: min(460px, 62vh);
  overflow-y: auto;
}

.register-history-action-dialog__amount {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  margin-bottom: 12px;
  background: var(--el-color-primary-light-9);
  border-radius: 8px;
}

.register-history-action-dialog__amount-label {
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.register-history-action-dialog__amount-value {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--el-color-primary);
}

.register-history-action-dialog__refund-channels {
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #f8fafc;
}

.register-history-action-dialog__refund-channel-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 4px 0;
  color: var(--el-text-color-primary);
  font-size: 13px;
}

.register-history-action-dialog__refund-channel-row strong {
  font-weight: 600;
}

.register-history-action-dialog__meta {
  display: grid;
  gap: 6px;
  margin-bottom: 4px;
}

.register-history-action-dialog__meta-row {
  display: grid;
  grid-template-columns: 72px 1fr;
  gap: 8px;
  font-size: 13px;
}

.register-history-action-dialog__meta-row > span:first-child {
  color: var(--el-text-color-secondary);
}

.register-history-action-dialog__meta-row > span:last-child {
  color: var(--el-text-color-primary);
}

.register-history-action-dialog__pay {
  margin-top: 16px;
}

.register-history-action-dialog__section-title {
  margin-bottom: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.register-history-action-dialog__channels {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.register-history-action-dialog__scan {
  margin-top: 14px;
}

.register-history-action-dialog__scan-status {
  margin-top: 8px;
  font-size: 13px;
  color: var(--el-color-primary);
}
</style>
