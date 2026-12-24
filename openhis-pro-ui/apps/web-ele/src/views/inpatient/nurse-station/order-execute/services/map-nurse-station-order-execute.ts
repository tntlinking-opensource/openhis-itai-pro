import type {
  NurseStationOrderExecuteBindItemDto,
  NurseStationOrderExecuteOrderType,
  NurseStationOrderExecuteRowDto,
  NurseStationOrderExecuteSlotDto,
  NurseStationOrderExecuteTab,
  NurseStationOrderExecuteWriteSlotDto,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-order-execute.types';
import type {
  AdvicePackageChildItemDto,
  ServiceRequestDetailSummaryDto,
} from '#/api/doctor-station/advice.types';
import type { DrugGroupDisplayItem, DrugGroupKey } from '#/utils/doctor-station/drug-group-table';

import { formatDateTime } from '@zxplat/utils';

import dayjs from 'dayjs';

import { mergeConsecutiveRowsByDrugGroup } from '#/utils/doctor-station/drug-group-table';
import {
  formatLongTermMedicationDoseLine,
  formatMedicationDoseSummaryLine,
} from '#/utils/doctor-station/medication-dose-display';
import {
  buildMedicationContentTitleWithPackageSplit,
  mergePackageSplitIntoSpec,
} from '#/utils/doctor-station/package-split-ratio-display';

/** 从后端「1支」形态的开立总量展示拆出数量与单位，供成组项 totalAmount 字段 */
function splitQuantityDisplay(quantityDisplay?: string | null): {
  totalAmount: string;
  totalAmountUnit: string;
} {
  const raw = String(quantityDisplay ?? '').trim();
  if (!raw) {
    return { totalAmount: '', totalAmountUnit: '' };
  }
  const matched = raw.match(/^([\d.]+)\s*(.*)$/);
  if (!matched) {
    return { totalAmount: raw, totalAmountUnit: '' };
  }
  return {
    totalAmount: matched[1] ?? raw,
    totalAmountUnit: String(matched[2] ?? '').trim(),
  };
}
import { formatMoneyYuanWithSymbol } from '#/utils/format/money-scale';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  NURSE_STATION_SHOW_EXECUTION_DEPT,
  NURSE_STATION_SHOW_TECH_EXECUTION_PROGRESS,
} from '#/views/inpatient/nurse-station/nurse-station-tech-execution-progress.config';
import {
  SERVICE_CATEGORY_DISCHARGE,
  SERVICE_CATEGORY_ENTRUST,
  SERVICE_CATEGORY_NURSING,
  SERVICE_CATEGORY_ANESTHESIA,
  SERVICE_CATEGORY_PROCEDURE,
  SERVICE_CATEGORY_PROOF,
  SERVICE_CATEGORY_TEST,
  SERVICE_CATEGORY_TRANSFER,
  SERVICE_CATEGORY_TREATMENT,
} from '#/utils/print/constants/service-request-category-codes';
import { ENTRUST_TYPE_SURGERY } from '#/views/inpatient/doctor-station/advice/services/entrust-type.constants';

/** 表格行：医嘱展示 + 当前 Tab 对应槽位分组 */
export interface NurseStationOrderExecuteTableRow {
  id: string;
  orderId: string;
  orderType: NurseStationOrderExecuteOrderType;
  encounterId: string;
  /** 诊疗类目 code（采血识别） */
  categoryEnum?: string;
  /** 药品成组号（与医生站 group_id 同源） */
  groupId?: string;
  /** 输液组号 int 形态 */
  groupNo?: number;
  /** 长临 + 药/诊，如「长期/药品」 */
  typeLabel: string;
  /** 药/诊短文案 */
  orderKindLabel: string;
  /** 长临 code（LONG_TERM / TEMPORARY） */
  therapyTypeCode?: string;
  /** 长临展示文案 */
  therapyLabel?: string;
  content: string;
  dosage: string;
  extension?: string;
  /** 开立时间+开立人（BR-IP-ORD-031） */
  startTimeDisplay: string;
  /** 停嘱时间+停嘱人；无停嘱时为空 */
  stopTimeDisplay?: string;
  /** 开立/停嘱合并文案（兼容检索/导出） */
  startStopText: string;
  /** 请求状态 code（停嘱判定等；列表状态列不再直接展示） */
  statusEnum?: string;
  /** 执行状态展示：停嘱优先；否则有可选时点=待执行，无=已执行（不展示已校对） */
  statusDisplay: string;
  /**
   * 执行科室列：诊嘱优先 SR 执行科名（`executionOrgName`），药嘱回落校对病区科室
   * （`performerCheckOrgDisplay` / BR-IP-EXE-029）；与后端 BR-IP-EXE-012/044 同轴。
   */
  executeDeptDisplay: string;
  /** 是否已停嘱 */
  halted: boolean;
  /** 开立时间原始值（执行 actual 边界） */
  reqOpenedTime?: string;
  /** 开嘱医生展示名（检查/检验申请单打印） */
  requesterName?: string;
  /** 医嘱备注（申请单明细备注列） */
  remark?: string;
  /** 停嘱时间原始值（执行 actual 边界） */
  stopTime?: string;
  /** 给药途径 code（打印贴/筛选用，禁止用 usageDisplay） */
  methodCode?: string;
  /** 是否输液（瓶贴判定仅看此标记，不按用法 methodCode） */
  infusionFlag?: boolean;
  /**
   * 频次 code（输液贴按每日次数拆张；禁止用 frequencyDisplay）
   */
  rateCode?: string;
  /** 频次展示（口服药贴等；仅印文案，不做分流） */
  frequencyDisplay?: string;
  /**
   * 单次剂量原文（后端 dosageDisplay；瓶贴用，勿用列表「一次x，每日y」）
   */
  perDoseDisplay?: string;
  /** 输液滴速编码（打印/回填；与 DTO speedCode 同源） */
  speedCode?: string;
  /** 输液滴速展示名（列表扩展行与瓶签打印用） */
  speedDisplay?: string;
  planSchedules: NurseStationOrderExecutePlanSchedule[];
  bindItems: NurseStationOrderExecuteBindItemDto[];
  /**
   * 套餐子项（打印用；列表不展示）
   */
  packageChildren?: AdvicePackageChildItemDto[];
  /**
   * 部位/标本明细（打印用；列表不展示）
   */
  serviceRequestDetails?: ServiceRequestDetailSummaryDto[];
  tcmFlag?: boolean;
  prescriptionNo?: string;
  /** 申请业务号（采血贴/LIS applyNo） */
  busNo?: string;
  /** 诊疗目录业务编码（采血费等内置项识别；与申请 busNo 不同） */
  catalogBusNo?: string;
  lineRequestIds?: string[];
  /** 成组括线展示项（同 groupId 合并后） */
  groupItems?: DrugGroupDisplayItem[];
  /** 成组合并前的成员行（取消执行等需展开槽位） */
  mergedMedicationMembers?: NurseStationOrderExecuteTableRow[];
  /** 是否皮试药 */
  skinTestFlag?: boolean;
  /** 皮试临床状态 code */
  skinTestOutcomeCode?: string;
  /** 皮试临床状态展示文案 */
  skinTestOutcomeText?: string;
  /**
   * 术前嘱托锚定的术式 requestId；有值=手术申请开立（非普通嘱托）。
   * 与「嘱托」项目类型分轨，仅手术模式展示。
   */
  basedOnServiceRequestId?: string;
  /**
   * 嘱托细分类型（SURGERY=手术嘱托→「手术」筛选）。
   */
  entrustTypeEnum?: string;
  /** 医嘱优先级 code（加急=EM；采血贴） */
  priorityEnum?: string;
  /** 合管耗材采血管颜色文案（如「紫」） */
  tubeColorText?: string;
  /** 手术本体只读（普通护士站签发后可见不可执行） */
  surgeryBodyReadOnly?: boolean;
}

/** 按日期分组的槽位（用于「预计执行时点」列） */
export interface NurseStationOrderExecutePlanSchedule {
  date: string;
  slots: NurseStationOrderExecutePlanSlot[];
}

/** 可勾选的计划槽位 */
export interface NurseStationOrderExecutePlanSlot {
  slotKey: string;
  /** 计划时点（occurrence；写路径与勾选键始终用此值） */
  planTime: string;
  /**
   * 待执行建议实际时分（后端 defaultActualTime；首次槽=开立+2分钟、停嘱日末槽=停嘱）。
   * 写路径不改时分时优先于 planTime。
   */
  defaultActualTime?: string;
  /** 列表展示用时点文案（待执行=计划；已执行等终态 Tab 优先实际；终态可拼操作人） */
  timeLabel: string;
  /** 实际/登记时刻（recorded_time）；pending 通常为空 */
  recordedTime?: string;
  /** 操作人展示名（终态 Tab；与汇总领药「时刻+数量」同构拼接） */
  operatorName?: string;
  /** 已执行取消执行 / 不执行取消不执行写路径主键（净剩 COMPLETED 或 STOPPED procedureId） */
  procedureId?: string;
  checked: boolean;
}

/** 槽位列展示数据源：待执行看计划；终态 Tab 看实际（无则回落计划） */
export type ExecuteSlotDisplaySource = 'plan' | 'recorded';

/** 按 executeTab 决定时间列展示用计划还是实际 */
export function resolveExecuteSlotDisplaySource(
  executeTab: NurseStationOrderExecuteTab,
): ExecuteSlotDisplaySource {
  if (executeTab === 'pending') {
    return 'plan';
  }
  // 已执行：展示执行时间；不执行/取消：展示登记事实时间（无则回落计划）
  if (executeTab === 'executed') {
    return 'recorded';
  }
  // 不执行 / 取消执行：以「哪一次计划」为主（计划时点），与操作确认语义一致
  return 'plan';
}

/** 时间列标题：随 Tab 切换，避免「预计执行」歧义 */
export function resolveExecuteScheduleColumnLabel(executeTab: NurseStationOrderExecuteTab): string {
  if (executeTab === 'executed') {
    return '执行时间';
  }
  return '计划时间';
}

/**
 * 解析槽位「时间列」展示时刻（逻辑键 / 勾选 / 写路径仍锚 planTime）。
 * 待执行：优先 defaultActualTime（开嘱日首次=开立+2分钟、停嘱日末=停嘱）；
 * 已执行：优先 recordedTime。
 */
function resolveSlotDisplayInstant(
  slot: NurseStationOrderExecuteSlotDto,
  displaySource: ExecuteSlotDisplaySource,
): string {
  const planTime = String(slot.planTime ?? '').trim();
  if (displaySource === 'recorded') {
    const recorded = String(slot.recordedTime ?? '').trim();
    if (recorded) {
      return recorded;
    }
    return planTime;
  }
  // 首次槽：展示开立时刻；频次点（如 18:00）仅作逻辑锚，不进时间列文案
  const defaultActual = String(slot.defaultActualTime ?? '').trim();
  if (defaultActual) {
    return defaultActual;
  }
  return planTime;
}

const SLOT_KEY_SEP = '\u0001';

function orderTypeToShortLabel(orderType: string): string {
  const t = orderType.trim().toUpperCase();
  if (t === 'MED_REQUEST') return '药品';
  if (t === 'SERVICE_REQUEST') return '诊疗';
  return orderType || '医嘱';
}

/**
 * 类型列：优先后端 orderKindDisplay，回落目录类目（检验/检查/治疗/手术/麻醉…）。
 *
 * @param dto 执行行 DTO
 * @returns 类型列文案
 */
function resolveExecuteOrderKindLabel(dto: NurseStationOrderExecuteRowDto): string {
  const fromApi = String(dto.orderKindDisplay ?? '').trim();
  // 后端已给具体类目文案则直接用
  if (fromApi) return fromApi;
  const category = String(dto.categoryEnum ?? '').trim();
  if (category === '34') return '出院';
  if (category === '32') return '转科';
  if (category === '26') return '护理';
  // 术前嘱托（挂靠术式）与普通嘱托分轨
  if (category === '52' && String(dto.basedOnServiceRequestId ?? '').trim()) {
    return '术前嘱托';
  }
  if (category === '52') return '嘱托';
  if (category === SERVICE_CATEGORY_PROOF) return '检验';
  if (category === SERVICE_CATEGORY_TEST) return '检查';
  if (category === SERVICE_CATEGORY_TREATMENT) return '治疗';
  if (category === SERVICE_CATEGORY_PROCEDURE) return '手术';
  if (category === SERVICE_CATEGORY_ANESTHESIA) return '麻醉';
  // 未识别类目回落 orderType 短文案
  return orderTypeToShortLabel(String(dto.orderType ?? ''));
}

/** 长临 code → 短文案 */
function therapyEnumToLabel(code: string): string {
  const c = code.trim().toUpperCase();
  if (c === 'LONG_TERM') return '长期';
  if (c === 'TEMPORARY') return '临时';
  if (c === 'DISCHARGE_MEDICATION') return '出院带药';
  return '';
}

/** 列表长临 code */
function resolveExecuteTherapyTypeCode(dto: NurseStationOrderExecuteRowDto): string {
  return String(dto.therapyEnum ?? '')
    .trim()
    .toUpperCase();
}

/** 列表「长临」列：按 therapyEnum 推导 */
export function resolveExecuteTherapyLabel(dto: NurseStationOrderExecuteRowDto): string {
  return therapyEnumToLabel(String(dto.therapyEnum ?? '')) || '—';
}

/** 组装列表「类型」列：长临 + 药/诊/嘱托等 */
function buildExecuteTypeLabel(dto: NurseStationOrderExecuteRowDto): string {
  const therapy = resolveExecuteTherapyLabel(dto);
  const kind = resolveExecuteOrderKindLabel(dto);
  if (therapy && therapy !== '—' && kind) return `${therapy}/${kind}`;
  return therapy === '—' ? kind || '—' : therapy;
}

/** 医嘱名称摘要：名称【5mg1片x100】；皮试结果由单元格内联角标展示 */
function buildExecuteContentTitle(dto: NurseStationOrderExecuteRowDto): string {
  if (dto.tcmFlag === true) {
    const collapsedName = String(dto.adviceDisplayName ?? '').trim();
    if (collapsedName) return collapsedName;
  }
  const name = String(dto.adviceDisplayName ?? '').trim();
  const spec = String(dto.specificationText ?? '').trim();
  const title = buildMedicationContentTitleWithPackageSplit(
    name,
    spec,
    dto.packageSplitRatioText,
    dto.infusionFlag === true,
  );
  return title || '—';
}

/** 剂量/数量：长期「一次一片，每日三片，首日…」；临时/出院带药拼「共总量」；中药方展示各味单次量 + 付数 */
function buildExecuteDosageDisplay(dto: NurseStationOrderExecuteRowDto): string {
  if (dto.tcmFlag === true) {
    const singleDose = String(dto.dosageDisplay ?? '').trim();
    const fuCount = dto.chineseHerbsDoseQuantity;
    const fuText =
      fuCount !== null && fuCount !== undefined && String(fuCount).trim()
        ? `${String(fuCount).trim()}付`
        : '';
    if (singleDose && fuText) {
      return `${singleDose} ${fuText}`;
    }
    return singleDose || fuText || '—';
  }
  // 长期药：单次量 + 日总量 + 可选首日用量（频次在用法行）
  const therapy = String(dto.therapyEnum ?? '')
    .trim()
    .toUpperCase();
  if (therapy === 'LONG_TERM') {
    const longTermLine = formatLongTermMedicationDoseLine({
      dosageDisplay: dto.dosageDisplay,
      dailyDoseDisplay: dto.dailyDoseDisplay,
      firstDose: dto.firstDose,
      firstDoseUnitCode: dto.firstDoseUnitCode,
      firstDoseUnitName: dto.firstDoseUnitName,
      injectFlag: dto.infusionFlag === true,
    });
    if (longTermLine) return longTermLine;
  }
  // 临时/出院带药：单次量 + 开立总量（quantityDisplay 如「1支」）
  const { totalAmount, totalAmountUnit } = splitQuantityDisplay(dto.quantityDisplay);
  if (totalAmount) {
    return (
      formatMedicationDoseSummaryLine({
        dosageDisplay: dto.dosageDisplay,
        quantity: totalAmount,
        unitName: totalAmountUnit || undefined,
        includeTotal: true,
      }) || '—'
    );
  }
  return String(dto.dosageDisplay ?? '').trim() || '—';
}

function mapLineRequestIds(
  ids: NurseStationOrderExecuteRowDto['lineRequestIds'],
): string[] | undefined {
  if (!ids?.length) return undefined;
  const mapped = ids
    .map((id) => preserveApiIdForRequest(id) ?? String(id ?? '').trim())
    .filter((id) => id.length > 0);
  return mapped.length > 0 ? mapped : undefined;
}

/** 用法、频次、滴速、备注拼成扩展行 */
/**
 * 医技执行进度副文案（与医生站 BR-IP-ORD-038 同口径）。
 * 非 TECH 行（计数字段空）返回空串；执行科室名由扩展行另段拼接。
 */
function buildExecuteTechExecutionProgressText(dto: NurseStationOrderExecuteRowDto): string {
  if (dto.techPlannedExecutionCount === null || dto.techPlannedExecutionCount === undefined) {
    return '';
  }
  const completed = Number(dto.techCompletedCount ?? 0);
  const cancelled = Number(dto.techCancelledCount ?? 0);
  let net = completed - cancelled;
  if (!Number.isFinite(net) || net < 0) {
    net = 0;
  }
  const planned = Number(dto.techPlannedExecutionCount);
  if (Number.isFinite(planned) && planned > 0 && net >= planned) {
    return '医技已执行';
  }
  return '医技待执行';
}

/**
 * 是否手术主句展示名（拟于…下行… / 在…下行…），扩展行不再拼执行科室。
 */
function isSurgeryAdviceDisplayName(raw: string): boolean {
  const text = String(raw ?? '').trim();
  if (!text.includes('下行')) {
    return false;
  }
  return text.startsWith('拟于') || text.startsWith('在') || text.includes('｜');
}

function buildExecuteExtensionLine(dto: NurseStationOrderExecuteRowDto): string {
  const parts: string[] = [];
  // 医技 TECH 诊疗：副行「医技已执行 / 医技待执行」+ 执行科室名（院点可分别关掉）
  const techLine = NURSE_STATION_SHOW_TECH_EXECUTION_PROGRESS
    ? buildExecuteTechExecutionProgressText(dto)
    : '';
  if (techLine) {
    parts.push(techLine);
  }
  const orderType = String(dto.orderType ?? '')
    .trim()
    .toUpperCase();
  const surgeryAdvice = isSurgeryAdviceDisplayName(String(dto.adviceDisplayName ?? ''));
  // 手术医嘱：麻醉方式/医生进附加信息，扩展行不再挂执行科室（如「住院外科」）
  if (
    NURSE_STATION_SHOW_EXECUTION_DEPT &&
    !surgeryAdvice &&
    (orderType === 'SERVICE_REQUEST' || techLine)
  ) {
    const dept = String(dto.executionOrgName ?? '').trim();
    if (dept) {
      parts.push(dept);
    }
  }
  const usage = String(dto.usageDisplay ?? '').trim();
  const freq = String(dto.frequencyDisplay ?? '').trim();
  const speed = String(dto.speedDisplay ?? '').trim();
  if (usage && freq) {
    parts.push(`${usage}，${freq}`);
  } else if (usage || freq) {
    parts.push(usage || freq);
  }
  if (speed) {
    parts.push(`滴速：${speed}`);
  }
  const remark = String(dto.remark ?? '').trim();
  if (remark) {
    parts.push(`备注：${remark}`);
  }
  // 口服一盒一点剩余（BR-IP-EXE-038）
  if (dto.oralPackageBatchInventoryApplied === true) {
    const unit = String(dto.oralPackageSplitUnitDisplay ?? '').trim() || '片';
    const eaten = String(dto.oralPackageConsumedSplitQuantity ?? '').trim();
    const remain = String(dto.oralPackageRemainSplitQuantity ?? '').trim();
    const next = String(dto.oralPackageNextClaimDate ?? '').trim();
    if (eaten !== '' || remain !== '') {
      parts.push(`已吃${eaten || '0'}${unit}，剩余${remain || '0'}${unit}`);
    }
    if (next) {
      parts.push(`预计下次领盒 ${next}`);
    }
  }
  return parts.join('；');
}

/** 执行列表时间展示到秒（YYYY-MM-DD HH:mm:ss；缺秒默认 00） */
function formatExecuteTimeSecond(raw: string): string {
  const full = formatDateTime(raw);
  const matched = String(full ?? '').match(/^(\d{4}-\d{2}-\d{2} \d{2}:\d{2})(?::(\d{2}))?/);
  if (!matched) {
    return String(full ?? '').trim();
  }
  return `${matched[1]}:${matched[2] || '00'}`;
}

/** 开立/停嘱时间分行文案（时间后跟人名，BR-IP-ORD-031） */
function buildStartStopParts(dto: NurseStationOrderExecuteRowDto): {
  start: string;
  stop: string;
} {
  const startRaw = String(dto.reqOpenedTime ?? '').trim();
  const stopRaw = String(dto.stopTime ?? '').trim();
  const requester = String(dto.requesterName ?? '').trim();
  const stopper = String(dto.stopperName ?? '').trim();
  let start = startRaw ? formatExecuteTimeSecond(startRaw) : '';
  let stop = stopRaw ? formatExecuteTimeSecond(stopRaw) : '';
  if (start && requester) {
    start = `${start} ${requester}`;
  }
  if (stop && stopper) {
    stop = `${stop} ${stopper}`;
  }
  return { start: start || '—', stop };
}

/** 按 executeTab 取当前应展示的槽位列表 */
function resolveSlotsForTab(
  dto: NurseStationOrderExecuteRowDto,
  executeTab: NurseStationOrderExecuteTab,
): NurseStationOrderExecuteSlotDto[] {
  if (executeTab === 'pending') return dto.pendingSlots ?? [];
  if (executeTab === 'executed') return dto.executedSlots ?? [];
  if (executeTab === 'skipped') return dto.skippedSlots ?? [];
  if (executeTab === 'cancelled') return dto.cancelledSlots ?? [];
  return [
    ...(dto.pendingSlots ?? []),
    ...(dto.executedSlots ?? []),
    ...(dto.skippedSlots ?? []),
    ...(dto.cancelledSlots ?? []),
  ];
}

/**
 * 执行页状态列文案（纯前端，不展示请求态「已校对」）。
 * 停嘱优先保留「已停嘱」；ACTIVE 待校=待校对；待执行 Tab：有可选时点=待执行，无=已执行。
 */
export function resolveExecuteStatusDisplay(
  executeTab: NurseStationOrderExecuteTab,
  hasPlanSlots: boolean,
  options?: { halted?: boolean; statusEnum?: string; statusEnumText?: string },
): string {
  // 停嘱态不被待执行/已执行盖掉
  if (options?.halted === true) {
    const stoppedText = String(options.statusEnumText ?? '').trim();
    return stoppedText || '已停嘱';
  }
  const statusEnum = String(options?.statusEnum ?? '')
    .trim()
    .toUpperCase();
  // 签发后未校：手术站可执行；普通护士站手术轨只读，状态列仍「待校对」
  if (executeTab === 'pending' && statusEnum === 'ACTIVE') {
    return '待校对';
  }
  if (executeTab === 'pending') {
    return hasPlanSlots ? '待执行' : '已执行';
  }
  if (executeTab === 'executed') {
    return '已执行';
  }
  if (executeTab === 'skipped') {
    return '不执行';
  }
  return '取消执行';
}

/** 生成槽位稳定键（orderId + orderType + planTime） */
export function buildExecuteSlotKey(orderId: string, orderType: string, planTime: string): string {
  return `${orderId}${SLOT_KEY_SEP}${orderType}${SLOT_KEY_SEP}${planTime}`;
}

/** 槽位列表按日期分组为表格展示结构 */
export function groupSlotsByDate(
  orderId: string,
  orderType: string,
  slots: NurseStationOrderExecuteSlotDto[],
  displaySource: ExecuteSlotDisplaySource = 'plan',
): NurseStationOrderExecutePlanSchedule[] {
  const byDate = new Map<string, NurseStationOrderExecutePlanSlot[]>();
  for (const slot of slots) {
    const planTime = String(slot.planTime ?? '').trim();
    if (!planTime) continue;
    // 日期分组必须锚定 planTime（哪一天的哪一顿）；已执行仅「时刻文案」改读 recorded
    const planParsed = dayjs(planTime);
    if (!planParsed.isValid()) continue;
    const dateKey = planParsed.format('MM-DD');
    const displayInstant = resolveSlotDisplayInstant(slot, displaySource);
    const displayParsed = dayjs(displayInstant);
    const timeSource = displayParsed.isValid() ? displayParsed : planParsed;
    // 终态 Tab：时刻后拼接操作人（同汇总领药「HH:mm 数量单位」）
    const timePart = timeSource.format('HH:mm');
    const operatorName = String(slot.operatorName ?? '').trim();
    const timeLabel = operatorName.length > 0 ? `${timePart} ${operatorName}` : timePart;
    const slotKey = buildExecuteSlotKey(orderId, orderType, planTime);
    const recordedTime = String(slot.recordedTime ?? '').trim() || undefined;
    const defaultActualTime = String(slot.defaultActualTime ?? '').trim() || undefined;
    const bucket = byDate.get(dateKey) ?? [];
    bucket.push({
      slotKey,
      planTime,
      defaultActualTime,
      timeLabel,
      recordedTime,
      operatorName: operatorName || undefined,
      procedureId: preserveApiIdForRequest(slot.procedureId) ?? undefined,
      checked: false,
    });
    byDate.set(dateKey, bucket);
  }
  const schedules: NurseStationOrderExecutePlanSchedule[] = [];
  for (const [date, planSlots] of byDate) {
    // 同日按计划点排序，避免已执行 Tab 按 recorded 文案打乱频次顺序
    planSlots.sort((a, b) => a.planTime.localeCompare(b.planTime));
    schedules.push({ date, slots: planSlots });
  }
  schedules.sort((a, b) => a.date.localeCompare(b.date));
  return schedules;
}

/** 绑定项展示名 */
export function resolveExecuteBindItemDisplayName(
  bind: NurseStationOrderExecuteBindItemDto,
): string {
  const name = String(bind.displayName ?? bind.bindDisplayName ?? '').trim();
  return name || '—';
}

/** 绑定项展示：名称【规格】 */
export function resolveExecuteBindItemDisplayText(
  bind: NurseStationOrderExecuteBindItemDto,
): string {
  const name = resolveExecuteBindItemDisplayName(bind);
  const spec = String(bind.specificationText ?? '').trim();
  if (name === '—') return spec || '—';
  if (spec) return `${name}【${spec}】`;
  return name;
}

/** 绑定项单位文案（仅单位，不含数量） */
export function resolveExecuteBindItemUnitLabel(bind: NurseStationOrderExecuteBindItemDto): string {
  return String(bind.unitCode_dictText ?? bind.unitCode ?? '').trim();
}

/** 绑定项数量输入值（模板未配置时默认 1；显式 0 表示本趟不带出） */
export function resolveExecuteBindQuantityValue(bind: NurseStationOrderExecuteBindItemDto): number {
  const numerator = bind.quantityNumerator;
  if (numerator === null || numerator === undefined || Number.isNaN(Number(numerator))) {
    return 1;
  }
  return Number(numerator);
}

/** 长期医嘱带出数量本地记忆（按医嘱+目标项记住上次手改量） */
const LONG_TERM_BIND_QTY_MEMORY_KEY = 'zxplat.ip.ns.order-execute.long-bind-qty';

/** 长期带出数量记忆键：orderId + 诊疗/耗材目标 */
export function buildLongTermBindQtyMemoryKey(
  orderId: string,
  bind: NurseStationOrderExecuteBindItemDto,
): null | string {
  const oid = preserveApiIdForRequest(orderId);
  if (!oid) {
    return null;
  }
  const activityId = preserveApiIdForRequest(bind.activityId);
  if (activityId) {
    return `${oid}|A|${activityId}`;
  }
  const deviceId = preserveApiIdForRequest(bind.deviceId);
  if (deviceId) {
    return `${oid}|D|${deviceId}`;
  }
  return null;
}

/** 读取长期带出数量记忆（localStorage；失败回空对象） */
export function readLongTermBindQtyMemory(): Record<string, number> {
  try {
    const raw = localStorage.getItem(LONG_TERM_BIND_QTY_MEMORY_KEY);
    if (!raw) {
      return {};
    }
    const parsed = JSON.parse(raw) as Record<string, number>;
    if (!parsed || typeof parsed !== 'object') {
      return {};
    }
    return parsed;
  } catch {
    return {};
  }
}

/** 写入长期带出数量记忆（护士手改后下次列表沿用） */
export function writeLongTermBindQtyMemory(
  orderId: string,
  bind: NurseStationOrderExecuteBindItemDto,
  qty: number,
) {
  const key = buildLongTermBindQtyMemoryKey(orderId, bind);
  if (!key) {
    return;
  }
  const nextQty = Number.isFinite(qty) ? Math.max(0, Math.floor(qty)) : 0;
  const memory = readLongTermBindQtyMemory();
  memory[key] = nextQty;
  try {
    localStorage.setItem(LONG_TERM_BIND_QTY_MEMORY_KEY, JSON.stringify(memory));
  } catch {
    // 忽略配额/隐私模式失败，不影响当次编辑
  }
}

/**
 * 长期医嘱行：用本地记忆覆盖 bindItems 数量（优先于模板；与后端上次执行回显互补）。
 * 仅 therapyTypeCode=LONG_TERM 生效。
 */
export function applyLongTermBindQtyMemoryToRows(rows: NurseStationOrderExecuteTableRow[]): void {
  const memory = readLongTermBindQtyMemory();
  if (Object.keys(memory).length === 0) {
    return;
  }
  for (const row of rows) {
    if (
      String(row.therapyTypeCode ?? '')
        .trim()
        .toUpperCase() !== 'LONG_TERM'
    ) {
      continue;
    }
    const bindItems = row.bindItems;
    if (!bindItems?.length) {
      continue;
    }
    for (let i = 0; i < bindItems.length; i += 1) {
      const bind = bindItems[i];
      if (!bind) {
        continue;
      }
      const key = buildLongTermBindQtyMemoryKey(row.orderId, bind);
      if (!key) {
        continue;
      }
      const remembered = memory[key];
      if (remembered === null || remembered === undefined || Number.isNaN(Number(remembered))) {
        continue;
      }
      bindItems[i] = {
        ...bind,
        quantityNumerator: Math.max(0, Math.floor(Number(remembered))),
        quantityDenominator: 1,
      };
    }
  }
}

/** 对 encounter 索引内全部行应用长期带出数量记忆 */
export function applyLongTermBindQtyMemoryToIndex(
  index: Map<string, NurseStationOrderExecuteTableRow[]>,
): Map<string, NurseStationOrderExecuteTableRow[]> {
  const next = new Map<string, NurseStationOrderExecuteTableRow[]>();
  for (const [encounterId, rows] of index) {
    const cloned = rows.map((row) => ({
      ...row,
      bindItems: row.bindItems?.map((b) => ({ ...b })) ?? [],
    }));
    applyLongTermBindQtyMemoryToRows(cloned);
    next.set(encounterId, cloned);
  }
  return next;
}

/** 绑定项数量 + 单位展示 */
export function formatExecuteBindItemQuantity(bind: NurseStationOrderExecuteBindItemDto): string {
  const unit = String(bind.unitCode_dictText ?? bind.unitCode ?? '').trim();
  const numerator = bind.quantityNumerator;
  if (numerator === null || numerator === undefined) {
    return unit || '—';
  }
  const denominator = bind.quantityDenominator;
  let qtyText = String(numerator);
  if (denominator !== null && denominator !== undefined && denominator !== 1) {
    qtyText = `${numerator}/${denominator}`;
  }
  return unit ? `${qtyText}${unit}` : qtyText;
}

/** 绑定项单价展示 */
export function formatExecuteBindItemUnitPrice(unitPrice?: number): string {
  if (unitPrice === null || unitPrice === undefined || Number.isNaN(unitPrice)) {
    return '—';
  }
  return formatMoneyYuanWithSymbol(unitPrice);
}

/** 绑定项稳定 key（展开列表渲染） */
export function resolveExecuteBindItemKey(
  bind: NurseStationOrderExecuteBindItemDto,
  index: number,
): string {
  const bindingId = preserveApiIdForRequest(bind.bindingId) ?? '';
  const targetId =
    preserveApiIdForRequest(bind.deviceId) ?? preserveApiIdForRequest(bind.activityId) ?? '';
  return `${bindingId}-${targetId}-${index}`;
}

/** 列表行 DTO → 表格行 */
export function mapExecuteRowDtoToTableRow(
  dto: NurseStationOrderExecuteRowDto,
  executeTab: NurseStationOrderExecuteTab,
): NurseStationOrderExecuteTableRow {
  const orderId = preserveApiIdForRequest(dto.orderId) ?? '';
  const orderTypeRaw = String(dto.orderType ?? '')
    .trim()
    .toUpperCase();
  const orderType =
    orderTypeRaw === 'MED_REQUEST' || orderTypeRaw === 'SERVICE_REQUEST'
      ? orderTypeRaw
      : 'MED_REQUEST';
  const listKey = String(dto.listRowKey ?? '').trim();
  const id =
    listKey ||
    (orderId && orderType
      ? `${orderId}${SLOT_KEY_SEP}${orderType}`
      : `execute-${orderId || Date.now()}`);
  const tabSlots = resolveSlotsForTab(dto, executeTab);
  const statusEnum = String(dto.statusEnum ?? '')
    .trim()
    .toUpperCase();
  const planSchedules = groupSlotsByDate(
    orderId,
    orderType,
    tabSlots,
    resolveExecuteSlotDisplaySource(executeTab),
  );
  // 执行页：ACTIVE=待校对；否则有可选时点=待执行 / 无=已执行；停嘱保留
  const statusDisplay = resolveExecuteStatusDisplay(
    executeTab,
    planSchedules.some((schedule) => (schedule.slots?.length ?? 0) > 0),
    {
      halted: statusEnum === 'STOPPED',
      statusEnum,
      statusEnumText: String(dto.statusEnumText ?? '').trim() || undefined,
    },
  );
  const groupId = String(dto.groupId ?? dto.groupNo ?? '').trim() || undefined;
  // 开立/停嘱分行，供列表醒目展示停嘱行
  const startStopParts = buildStartStopParts(dto);

  return {
    id,
    orderId,
    orderType,
    encounterId: preserveApiIdForRequest(dto.encounterId) ?? '',
    categoryEnum: String(dto.categoryEnum ?? '').trim() || undefined,
    groupId,
    groupNo: dto.groupNo ?? undefined,
    typeLabel: buildExecuteTypeLabel(dto),
    // 与校对同源：嘱托类目 52 / orderKindDisplay 展示「嘱托」，禁止仅按 orderType 回落「诊疗」
    orderKindLabel: resolveExecuteOrderKindLabel(dto) || '—',
    therapyTypeCode: resolveExecuteTherapyTypeCode(dto) || undefined,
    therapyLabel: (() => {
      const label = resolveExecuteTherapyLabel(dto);
      return label === '—' ? undefined : label;
    })(),
    content: buildExecuteContentTitle(dto),
    dosage: buildExecuteDosageDisplay(dto),
    extension: buildExecuteExtensionLine(dto) || undefined,
    startTimeDisplay: startStopParts.start,
    stopTimeDisplay: startStopParts.stop || undefined,
    startStopText: startStopParts.stop
      ? `${startStopParts.start}\n${startStopParts.stop}`
      : startStopParts.start,
    statusEnum: statusEnum || undefined,
    statusDisplay,
    // 诊嘱优先 SR 执行科（检验/检查科）；药嘱无 executionOrg 时回落校对病区科室（BR-IP-EXE-029）
    executeDeptDisplay:
      String(dto.executionOrgName ?? '').trim() ||
      String(dto.performerCheckOrgDisplay ?? '').trim() ||
      '—',
    halted: statusEnum === 'STOPPED',
    reqOpenedTime: String(dto.reqOpenedTime ?? '').trim() || undefined,
    requesterName: String(dto.requesterName ?? '').trim() || undefined,
    remark: String(dto.remark ?? '').trim() || undefined,
    stopTime: String(dto.stopTime ?? '').trim() || undefined,
    methodCode: String(dto.methodCode ?? '').trim() || undefined,
    infusionFlag: dto.infusionFlag === true ? true : dto.infusionFlag === false ? false : undefined,
    rateCode: String(dto.rateCode ?? '').trim() || undefined,
    frequencyDisplay: String(dto.frequencyDisplay ?? '').trim() || undefined,
    // 瓶贴剂量用每次量原文；列表 dosage 可为长期「一次x，每日y」
    perDoseDisplay: String(dto.dosageDisplay ?? '').trim() || undefined,
    speedCode: String(dto.speedCode ?? '').trim() || undefined,
    speedDisplay: String(dto.speedDisplay ?? '').trim() || undefined,
    planSchedules,
    bindItems: dto.bindItems ?? [],
    // 打印用；页面表格不展示
    packageChildren: dto.packageChildren ?? undefined,
    serviceRequestDetails: dto.serviceRequestDetails ?? undefined,
    tcmFlag: dto.tcmFlag === true ? true : undefined,
    prescriptionNo: String(dto.prescriptionNo ?? '').trim() || undefined,
    busNo: String(dto.busNo ?? '').trim() || undefined,
    catalogBusNo: String(dto.catalogBusNo ?? '').trim() || undefined,
    lineRequestIds: mapLineRequestIds(dto.lineRequestIds),
    skinTestFlag: dto.skinTestFlag === true ? true : undefined,
    skinTestOutcomeCode: String(dto.skinTestOutcomeCode ?? '').trim() || undefined,
    skinTestOutcomeText: String(dto.skinTestOutcomeText ?? '').trim() || undefined,
    basedOnServiceRequestId:
      preserveApiIdForRequest(dto.basedOnServiceRequestId) || undefined,
    entrustTypeEnum: String(dto.entrustTypeEnum ?? '').trim() || undefined,
    priorityEnum: String(dto.priorityEnum ?? '').trim() || undefined,
    tubeColorText: String(dto.tubeColorText ?? '').trim() || undefined,
    surgeryBodyReadOnly: dto.surgeryBodyReadOnly === true ? true : undefined,
  };
}

/** 成组括线展示项：对齐门诊护士站 */
function executeDtoToDrugGroupItem(dto: NurseStationOrderExecuteRowDto): DrugGroupDisplayItem {
  const therapy = String(dto.therapyEnum ?? '')
    .trim()
    .toUpperCase();
  // 长期：单次+日总量+可选首日；瓶贴打印与列表剂量列同源
  const longTermDoseLine =
    therapy === 'LONG_TERM'
      ? formatLongTermMedicationDoseLine({
          dosageDisplay: dto.dosageDisplay,
          dailyDoseDisplay: dto.dailyDoseDisplay,
          firstDose: dto.firstDose,
          firstDoseUnitCode: dto.firstDoseUnitCode,
          firstDoseUnitName: dto.firstDoseUnitName,
          injectFlag: dto.infusionFlag === true,
        })
      : '';
  const doseText = longTermDoseLine || String(dto.dosageDisplay ?? '').trim();
  // 临时/出院带药成组行：总量进 totalAmount，供 AdviceOrderDisplayCell 拼「共…」
  const totalParts =
    therapy === 'LONG_TERM'
      ? { totalAmount: '', totalAmountUnit: '' }
      : splitQuantityDisplay(dto.quantityDisplay);
  return {
    selectedDrugName: String(dto.adviceDisplayName ?? '').trim(),
    selectedDrugSpec: mergePackageSplitIntoSpec(
      String(dto.specificationText ?? '').trim(),
      dto.packageSplitRatioText,
      dto.infusionFlag === true,
    ),
    skinTestOutcomeCode: String(dto.skinTestOutcomeCode ?? '').trim() || undefined,
    skinTestOutcomeText: String(dto.skinTestOutcomeText ?? '').trim() || undefined,
    pharmacy: '',
    singleDose: doseText,
    doseSubUnit: '',
    totalAmount: totalParts.totalAmount,
    totalAmountUnit: totalParts.totalAmountUnit,
    usage: String(dto.usageDisplay ?? '').trim(),
    frequency: String(dto.frequencyDisplay ?? '').trim(),
    medicationDays: '',
    dosageDisplay: doseText || undefined,
    speedDisplay:
      String(dto.speedDisplay ?? '').trim() || String(dto.speedCode ?? '').trim() || undefined,
    remark: String(dto.remark ?? '').trim() || undefined,
  };
}

/** 西药成组合并键：仅药嘱且非中药方折叠行 */
function executeMedicationGroupMergeKey(dto: NurseStationOrderExecuteRowDto): DrugGroupKey {
  const orderTypeRaw = String(dto.orderType ?? '')
    .trim()
    .toUpperCase();
  if (orderTypeRaw !== 'MED_REQUEST') {
    return '';
  }
  if (dto.tcmFlag === true) {
    return '';
  }
  const gid = String(dto.groupId ?? dto.groupNo ?? '').trim();
  return gid === '' ? '' : gid;
}

/** 成组同滴速：取组内首条非空 speedDisplay/speedCode（溶媒首行常为空） */
function pickGroupSpeedFromExecuteSlice(slice: readonly NurseStationOrderExecuteRowDto[]): {
  speedCode?: string;
  speedDisplay?: string;
} {
  for (const dto of slice) {
    const speedDisplay = String(dto.speedDisplay ?? '').trim();
    const speedCode = String(dto.speedCode ?? '').trim();
    if (speedDisplay || speedCode) {
      return {
        speedCode: speedCode || undefined,
        speedDisplay: speedDisplay || undefined,
      };
    }
  }
  return {};
}

/** 成组同备注：取组内首条非空 remark（备注常写在加药行，溶媒首行可能为空） */
function pickGroupRemarkFromExecuteSlice(
  slice: readonly NurseStationOrderExecuteRowDto[],
): string | undefined {
  for (const dto of slice) {
    const remark = String(dto.remark ?? '').trim();
    if (remark) {
      return remark;
    }
  }
  return undefined;
}

/**
 * 开立日首次槽默认 actualTime 延后分钟（与后端 FIRST_EXECUTION_DEFAULT_ACTUAL_DELAY_MINUTES / BR-IP-EXE-032 对齐）。
 */
const FIRST_EXECUTION_DEFAULT_ACTUAL_DELAY_MINUTES = 2;

/**
 * 成组/方级开立轴最晚时刻（YYYY-MM-DD HH:mm:ss）；无有效开立时 undefined。
 *
 * @param slice 同组连续 DTO
 */
function resolveLatestExecuteGroupOpenedTime(
  slice: readonly NurseStationOrderExecuteRowDto[],
): string | undefined {
  let latest: dayjs.Dayjs | null = null;
  for (const dto of slice) {
    const raw = String(dto.reqOpenedTime ?? '').trim();
    if (!raw) {
      continue;
    }
    const parsed = dayjs(raw);
    if (!parsed.isValid()) {
      continue;
    }
    if (latest === null || parsed.isAfter(latest)) {
      latest = parsed;
    }
  }
  if (latest === null) {
    return undefined;
  }
  return latest.format('YYYY-MM-DD HH:mm:ss');
}

/**
 * 由开立时刻推首次槽建议 actualTime（开立+延后分钟；跨日钳开立日 23:59:59）。
 *
 * @param openedTime 开立时刻
 */
function resolveFirstSlotDefaultActualFromOpened(openedTime: string): string {
  const opened = dayjs(openedTime);
  if (!opened.isValid()) {
    return String(openedTime ?? '').trim();
  }
  const delayed = opened.add(FIRST_EXECUTION_DEFAULT_ACTUAL_DELAY_MINUTES, 'minute');
  // 跨日则钳开立日末，与 LongTermFirstExecutionSlotSupport 同口径
  if (!delayed.isSame(opened, 'day')) {
    return opened.hour(23).minute(59).second(59).format('YYYY-MM-DD HH:mm:ss');
  }
  return delayed.format('YYYY-MM-DD HH:mm:ss');
}

/**
 * 待执行槽：defaultActualTime 早于组内最晚开立时抬到最晚开立+延后分钟。
 *
 * @param slots 槽位列表
 * @param latestOpened 组内最晚开立
 * @param floorDefault 抬升目标（最晚开立+2 分钟）
 */
function bumpPendingSlotsDefaultActualNotBeforeOpened(
  slots: NurseStationOrderExecuteSlotDto[] | undefined,
  latestOpened: dayjs.Dayjs,
  floorDefault: string,
): NurseStationOrderExecuteSlotDto[] | undefined {
  if (!slots || slots.length === 0) {
    return slots;
  }
  return slots.map((slot) => {
    const defRaw = String(slot.defaultActualTime ?? '').trim();
    if (!defRaw) {
      return slot;
    }
    const defParsed = dayjs(defRaw);
    if (!defParsed.isValid()) {
      return slot;
    }
    // 建议执行早于组内最晚开立 → 抬升，避免扩行后 BR-IP-EXE-024 拒批
    if (defParsed.isBefore(latestOpened)) {
      return { ...slot, defaultActualTime: floorDefault };
    }
    return slot;
  });
}

/**
 * 西药成组合并代表行：展示开立取组内最晚；待执行 defaultActual 不得早于该最晚开立（BR-IP-NUR-004-GRP-001）。
 *
 * @param slice 同 groupId 连续行（含首行载体）
 * @param groupSpeed 组内统一滴速
 */
function alignExecuteGroupHeadDtoForOpenedBounds(
  slice: readonly NurseStationOrderExecuteRowDto[],
  groupSpeed: { speedCode?: string; speedDisplay?: string },
): NurseStationOrderExecuteRowDto {
  const head = slice[0];
  if (head === undefined) {
    throw new Error('alignExecuteGroupHeadDtoForOpenedBounds: empty slice');
  }
  const latestOpenedText = resolveLatestExecuteGroupOpenedTime(slice);
  const groupRemark = pickGroupRemarkFromExecuteSlice(slice);
  const base: NurseStationOrderExecuteRowDto = {
    ...head,
    speedCode: groupSpeed.speedCode ?? head.speedCode,
    speedDisplay: groupSpeed.speedDisplay ?? head.speedDisplay,
    remark: groupRemark ?? head.remark,
  };
  if (!latestOpenedText) {
    return base;
  }
  const latestOpened = dayjs(latestOpenedText);
  const floorDefault = resolveFirstSlotDefaultActualFromOpened(latestOpenedText);
  return {
    ...base,
    // 仅展示/预检用最晚开立；库内各成员开立不变，写 Gate 仍按各成员自身开立
    reqOpenedTime: latestOpenedText,
    pendingSlots: bumpPendingSlotsDefaultActualNotBeforeOpened(
      head.pendingSlots,
      latestOpened,
      floorDefault,
    ),
  };
}

/**
 * 相同 groupId 且连续的西药行合并为一行，挂 groupItems；槽位取代表行（组员同频次）。
 * 写路径回传 lineRequestIds，后端按成组/方级扩行。
 * 合并后开立展示取组内最晚（与中药方 BR-IP-NUR-004-TCM-002 同口径）。
 */
function mergeExecuteMedicationRowsForDisplay(
  rows: NurseStationOrderExecuteRowDto[],
  executeTab: NurseStationOrderExecuteTab,
): NurseStationOrderExecuteTableRow[] {
  return mergeConsecutiveRowsByDrugGroup(rows, {
    getGroupKey: executeMedicationGroupMergeKey,
    toGroupItem: executeDtoToDrugGroupItem,
    buildMergedRow: ({ slice, groupItems }) => {
      const members = slice.map((dto) => mapExecuteRowDtoToTableRow(dto, executeTab));
      const firstMember = members[0];
      const headDto = slice[0];
      if (firstMember === undefined || headDto === undefined) {
        throw new Error('mergeExecuteMedicationRowsForDisplay: empty slice');
      }
      if (members.length === 1) {
        return { ...firstMember };
      }
      const lineRequestIds = members.map((m) => m.orderId).filter((id) => id.length > 0);
      const gid = String(headDto.groupId ?? headDto.groupNo ?? '').trim();
      const idPart = lineRequestIds.join('&');
      const groupSpeed = pickGroupSpeedFromExecuteSlice(slice);
      // 代表行开立/建议执行按组内最晚对齐后再映射槽位，保证预检与展示过 BR-IP-EXE-024
      const alignedHeadDto = alignExecuteGroupHeadDtoForOpenedBounds(slice, groupSpeed);
      const alignedHeadMember = mapExecuteRowDtoToTableRow(alignedHeadDto, executeTab);
      const skinTestOutcomeMember = members.find((m) => String(m.skinTestOutcomeText ?? '').trim());
      return {
        ...alignedHeadMember,
        id: gid ? `merged-med-${gid}-${idPart}` : `merged-med-${idPart}`,
        groupItems,
        mergedMedicationMembers: members,
        lineRequestIds,
        speedCode: groupSpeed.speedCode ?? alignedHeadMember.speedCode,
        speedDisplay: groupSpeed.speedDisplay ?? alignedHeadMember.speedDisplay,
        skinTestFlag: members.some((m) => m.skinTestFlag === true) ? true : undefined,
        skinTestOutcomeCode: skinTestOutcomeMember?.skinTestOutcomeCode,
        skinTestOutcomeText: skinTestOutcomeMember?.skinTestOutcomeText,
        extension: buildExecuteExtensionLine(alignedHeadDto) || undefined,
      };
    },
  });
}

/** 当前 Tab 下该行是否仍有可展示时点（待执行 Tab 即是否还有待执行点） */
export function hasExecuteRowPlanSlots(row: NurseStationOrderExecuteTableRow): boolean {
  for (const schedule of row.planSchedules ?? []) {
    if ((schedule.slots?.length ?? 0) > 0) {
      return true;
    }
  }
  return false;
}

/**
 * 每人医嘱列表：有当前 Tab 时点的置顶，无时点（如待执行 Tab 下已全部执行完）沉底。
 * 稳定排序，同组相对顺序保持后端开立时间序。
 */
export function sortExecuteRowsByHasPlanSlots(
  rows: NurseStationOrderExecuteTableRow[],
): NurseStationOrderExecuteTableRow[] {
  return [...rows].sort((a, b) => {
    const aRank = hasExecuteRowPlanSlots(a) ? 0 : 1;
    const bRank = hasExecuteRowPlanSlots(b) ? 0 : 1;
    return aRank - bRank;
  });
}

/** 接口分组 → encounterId → 表格行（含西药成组合并） */
export function indexExecuteGroupsByEncounterId(
  groups: undefined | { encounterId?: string; orders?: NurseStationOrderExecuteRowDto[] }[],
  executeTab: NurseStationOrderExecuteTab,
): Map<string, NurseStationOrderExecuteTableRow[]> {
  const map = new Map<string, NurseStationOrderExecuteTableRow[]>();
  for (const group of groups ?? []) {
    const encounterId = preserveApiIdForRequest(group.encounterId);
    if (!encounterId) continue;
    const rawRows = (group.orders ?? []).filter(
      (dto): dto is NonNullable<typeof dto> => dto !== null && dto !== undefined,
    );
    map.set(
      encounterId,
      sortExecuteRowsByHasPlanSlots(mergeExecuteMedicationRowsForDisplay(rawRows, executeTab)),
    );
  }
  return map;
}

/**
 * 医嘱执行「项目类型」快捷筛选（UI code；与后端 medicineCategoryTab 不同）。
 * 检验=22、检查=23、治疗=21、手术=24 / 手术嘱托(52+SURGERY) / 术前嘱托、嘱托=52（普通/自带药）。
 * 空选=不过滤；勾选后按类型收窄。麻醉申请（类目 25 / AA）永不展示。
 */
export type NurseStationOrderExecuteProjectType =
  | 'entrust'
  | 'exam'
  | 'lab'
  | 'surgery'
  | 'tcm'
  | 'treatment'
  | 'west';

/** 快捷筛选可选项（仅用于勾选收窄；空选不依赖本列表） */
export const NURSE_STATION_ORDER_EXECUTE_PROJECT_TYPES: NurseStationOrderExecuteProjectType[] = [
  'west',
  'tcm',
  'lab',
  'exam',
  'treatment',
  'surgery',
  'entrust',
];

/**
 * 是否麻醉申请医嘱（护士站列表永久排除）。
 *
 * @param row 类目或申请单号
 * @returns true=麻醉申请
 */
export function isNurseStationAnesthesiaOrderRow(
  row: Pick<NurseStationOrderExecuteTableRow, 'categoryEnum' | 'prescriptionNo'>,
): boolean {
  if (String(row.categoryEnum ?? '').trim() === SERVICE_CATEGORY_ANESTHESIA) {
    return true;
  }
  return String(row.prescriptionNo ?? '').trim().startsWith('AA');
}

/**
 * 列表拉取是否需合并 surgeryApplyOnly 轨（后端默认列表不含术式时补全）。
 *
 * @param selected 项目类型多选；空选=全类型含手术；有勾选则仅当含 surgery
 */
export function shouldMergeSurgeryApplyOnlyExecuteList(
  selected: readonly NurseStationOrderExecuteProjectType[],
): boolean {
  if (selected.length === 0) {
    return true;
  }
  return selected.includes('surgery');
}

/** 执行列表永不展示的诊疗类目（护理级别 / 转科 / 出院） */
const EXECUTE_LIST_EXCLUDED_SERVICE_CATEGORIES = new Set([
  SERVICE_CATEGORY_NURSING,
  SERVICE_CATEGORY_TRANSFER,
  SERVICE_CATEGORY_DISCHARGE,
]);

/**
 * 是否手术申请开立的术前嘱托（挂靠术式；与普通嘱托分轨）。
 * basedOnServiceRequestId 非空即术前嘱托；普通嘱托该字段为空。
 */
export function isSurgeryLinkedEntrustRow(
  row: Pick<NurseStationOrderExecuteTableRow, 'basedOnServiceRequestId' | 'categoryEnum'>,
): boolean {
  if (!String(row.basedOnServiceRequestId ?? '').trim()) {
    return false;
  }
  return String(row.categoryEnum ?? '').trim() === SERVICE_CATEGORY_ENTRUST;
}

/**
 * 是否手术嘱托（类目 52 + entrustType=SURGERY；与普通嘱托分轨）。
 * entrustType 未回传时回落类型列「手术」（后端 orderKindDisplay 已写 PROCEDURE）。
 *
 * @param row 类目与嘱托细分
 * @returns true=手术嘱托，归「手术」筛选
 */
export function isSurgeryEntrustExecuteRow(
  row: Pick<
    NurseStationOrderExecuteTableRow,
    'categoryEnum' | 'entrustTypeEnum' | 'orderKindLabel'
  >,
): boolean {
  if (String(row.categoryEnum ?? '').trim() !== SERVICE_CATEGORY_ENTRUST) {
    return false;
  }
  if (String(row.entrustTypeEnum ?? '').trim().toUpperCase() === ENTRUST_TYPE_SURGERY) {
    return true;
  }
  // 兼容：后端尚未透出 entrustTypeEnum 时，类型列已是「手术」
  return String(row.orderKindLabel ?? '').trim() === '手术';
}

/**
 * 行是否命中某快捷筛选项（用 orderType / tcmFlag / categoryEnum / entrustTypeEnum）。
 * 未挂快捷项的诊疗（如会诊）返回 null，空选时仍展示。
 * 手术嘱托与术前嘱托归「手术」，禁止混入「嘱托」。
 */
export function resolveExecuteRowProjectType(
  row: Pick<
    NurseStationOrderExecuteTableRow,
    | 'basedOnServiceRequestId'
    | 'categoryEnum'
    | 'entrustTypeEnum'
    | 'orderKindLabel'
    | 'orderType'
    | 'tcmFlag'
  >,
): NurseStationOrderExecuteProjectType | null {
  if (row.tcmFlag === true) {
    return 'tcm';
  }
  if (row.orderType === 'MED_REQUEST') {
    return 'west';
  }
  const category = String(row.categoryEnum ?? '').trim();
  if (EXECUTE_LIST_EXCLUDED_SERVICE_CATEGORIES.has(category)) {
    return null;
  }
  if (category === SERVICE_CATEGORY_PROOF) {
    return 'lab';
  }
  if (category === SERVICE_CATEGORY_TEST) {
    return 'exam';
  }
  if (category === SERVICE_CATEGORY_TREATMENT) {
    return 'treatment';
  }
  if (category === SERVICE_CATEGORY_PROCEDURE) {
    return 'surgery';
  }
  // 术前嘱托 / 手术嘱托 → 手术；普通嘱托 → 嘱托
  if (isSurgeryLinkedEntrustRow(row) || isSurgeryEntrustExecuteRow(row)) {
    return 'surgery';
  }
  if (category === SERVICE_CATEGORY_ENTRUST) {
    return 'entrust';
  }
  return null;
}

/**
 * 项目类型快捷过滤：空选不过滤；有勾选按类型收窄。
 * 麻醉申请永久排除。
 */
export function filterExecuteRowsByProjectTypes(
  rows: NurseStationOrderExecuteTableRow[],
  selected: readonly NurseStationOrderExecuteProjectType[],
): NurseStationOrderExecuteTableRow[] {
  const allowed = selected.length > 0 ? new Set(selected) : null;
  return rows.filter((row) => {
    if (isNurseStationAnesthesiaOrderRow(row)) {
      return false;
    }
    const category = String(row.categoryEnum ?? '').trim();
    // 排除法：护理/转科/出院永不展示
    if (EXECUTE_LIST_EXCLUDED_SERVICE_CATEGORIES.has(category)) {
      return false;
    }
    const projectType = resolveExecuteRowProjectType(row);
    // 空选：不过滤
    if (!allowed) {
      return true;
    }
    // 有勾选：仅保留命中项
    return projectType !== null && allowed.has(projectType);
  });
}

/** 合并多次 list 的就诊分组（按 encounterId 拼订单，行按 listRowKey/orderId+orderType 去重） */
export function mergeExecutePatientGroups(
  groupLists: Array<
    undefined | { encounterId?: string; orders?: NurseStationOrderExecuteRowDto[] }[]
  >,
): { encounterId?: string; orders?: NurseStationOrderExecuteRowDto[] }[] {
  const ordersByEncounter = new Map<string, NurseStationOrderExecuteRowDto[]>();
  const seenRowKeyByEncounter = new Map<string, Set<string>>();

  for (const groups of groupLists) {
    for (const group of groups ?? []) {
      const encounterId = preserveApiIdForRequest(group.encounterId);
      if (!encounterId) continue;
      let orders = ordersByEncounter.get(encounterId);
      if (!orders) {
        orders = [];
        ordersByEncounter.set(encounterId, orders);
        seenRowKeyByEncounter.set(encounterId, new Set());
      }
      const seen = seenRowKeyByEncounter.get(encounterId)!;
      for (const dto of group.orders ?? []) {
        if (!dto) continue;
        const orderId = preserveApiIdForRequest(dto.orderId) ?? '';
        const orderType = String(dto.orderType ?? '')
          .trim()
          .toUpperCase();
        const listKey = String(dto.listRowKey ?? '').trim();
        const dedupeKey = listKey || `${orderId}${SLOT_KEY_SEP}${orderType}`;
        if (!dedupeKey || seen.has(dedupeKey)) continue;
        seen.add(dedupeKey);
        orders.push(dto);
      }
    }
  }

  const merged: { encounterId?: string; orders?: NurseStationOrderExecuteRowDto[] }[] = [];
  for (const [encounterId, orders] of ordersByEncounter) {
    merged.push({ encounterId, orders });
  }
  return merged;
}

/** 索引后按项目类型过滤各就诊下的行 */
export function filterExecuteIndexByProjectTypes(
  index: Map<string, NurseStationOrderExecuteTableRow[]>,
  selected: readonly NurseStationOrderExecuteProjectType[],
): Map<string, NurseStationOrderExecuteTableRow[]> {
  const next = new Map<string, NurseStationOrderExecuteTableRow[]>();
  for (const [encounterId, rows] of index) {
    next.set(encounterId, filterExecuteRowsByProjectTypes(rows, selected));
  }
  return next;
}

/**
 * 组装单槽位 actualTime：不改时分则优先 defaultActualTime（首次=开立+2分钟、停嘱日末=停嘱），否则 planTime；
 * 改则日期钉死计划日、仅替换 HH:mm。
 *
 * @param planTime 计划时点（逻辑锚点，原样回传）
 * @param adjustHHmm 该槽右键「修改时间」的时分（如 08:20）；空则按默认/计划
 * @param defaultActualTime 后端建议实际时分（首次=开立+2分钟，停嘱日末=停嘱）
 */
export function resolveExecuteActualTime(
  planTime: string,
  adjustHHmm?: null | string,
  defaultActualTime?: null | string,
): string {
  const plan = dayjs(planTime);
  if (!plan.isValid()) {
    return String(planTime ?? '').trim();
  }
  const trimmed = String(adjustHHmm ?? '').trim();
  if (!trimmed) {
    // 有 defaultActualTime 则用建议值（开立+2分钟/停嘱），否则回落 planTime
    const fallback = String(defaultActualTime ?? '').trim();
    if (fallback) {
      const suggested = dayjs(fallback);
      if (suggested.isValid()) {
        return suggested.format('YYYY-MM-DD HH:mm:ss');
      }
    }
    return plan.format('YYYY-MM-DD HH:mm:ss');
  }
  const parts = trimmed.split(':');
  const hour = Number(parts[0]);
  const minute = Number(parts[1] ?? 0);
  if (Number.isNaN(hour) || Number.isNaN(minute)) {
    return plan.format('YYYY-MM-DD HH:mm:ss');
  }
  return plan.hour(hour).minute(minute).second(0).format('YYYY-MM-DD HH:mm:ss');
}

/**
 * 收集已勾选槽位 → 写请求 items。
 * actualTime：有右键改时时分则同日替换 HH:mm；否则优先 defaultActualTime / planTime。
 */
export function mapSelectedSlotsToWriteItems(
  rows: NurseStationOrderExecuteTableRow[],
  selectedSlotKeys: Set<string>,
  adjustHHmmBySlotKey: null | Readonly<Record<string, string>> | undefined,
  includeBindItems: boolean,
  accountIdByEncounterId?: Map<string, string>,
  requireAccountId = false,
): NurseStationOrderExecuteWriteSlotDto[] {
  const items: NurseStationOrderExecuteWriteSlotDto[] = [];
  for (const row of rows) {
    const orderId = preserveApiIdForRequest(row.orderId);
    if (!orderId) continue;
    const encounterId = String(row.encounterId ?? '').trim();
    const accountId = encounterId ? accountIdByEncounterId?.get(encounterId) : undefined;
    if (requireAccountId && !accountId) continue;
    for (const schedule of row.planSchedules) {
      for (const slot of schedule.slots) {
        if (!selectedSlotKeys.has(slot.slotKey)) continue;
        // 每槽独立：右键改时优先；否则 defaultActualTime（首次=开立+2分钟）/ planTime
        const slotAdjustHHmm = String(adjustHHmmBySlotKey?.[slot.slotKey] ?? '').trim() || null;
        const actualTime = resolveExecuteActualTime(
          slot.planTime,
          slotAdjustHHmm,
          slot.defaultActualTime,
        );
        // planTime 始终回传列表逻辑锚（开立/频次点）；临嘱双轨同值由后端
        // alignTemporaryExecutePlanAndActualTimes 收敛。禁止前端先把 plan 改成 actual：
        // 否则后端若仍用「actual==plan ⇒ 未改时分」会把护士改时盖回开立+2 分钟。
        const item: NurseStationOrderExecuteWriteSlotDto = {
          orderId,
          orderType: row.orderType,
          planTime: slot.planTime,
          actualTime,
        };
        if (accountId) {
          item.accountId = accountId;
        }
        if (includeBindItems && row.bindItems.length > 0) {
          item.bindItems = row.bindItems.map((bind) => ({
            bindType: bind.bindType,
            bindingId: preserveApiIdForRequest(bind.bindingId),
            activityId: preserveApiIdForRequest(bind.activityId),
            deviceId: preserveApiIdForRequest(bind.deviceId),
            displayName: bind.displayName ?? bind.bindDisplayName,
            busNo: bind.busNo,
            specificationText: bind.specificationText,
            unitPrice: bind.unitPrice,
            chargeItemDefinitionId: preserveApiIdForRequest(bind.chargeItemDefinitionId),
            // 未配置时显式回传 1，避免后端按 null 默认而前端展示已改量不同步
            quantityNumerator: resolveExecuteBindQuantityValue(bind),
            quantityDenominator:
              bind.quantityDenominator === null || bind.quantityDenominator === undefined
                ? 1
                : bind.quantityDenominator,
            unitCode: bind.unitCode,
            unitCode_dictText: bind.unitCode_dictText,
            priority: bind.priority,
          }));
        }
        if (row.lineRequestIds?.length) {
          item.lineRequestIds = [...row.lineRequestIds];
        }
        if (row.prescriptionNo) {
          item.prescriptionNo = row.prescriptionNo;
        }
        items.push(item);
      }
    }
  }
  return items;
}

/** 不执行写请求（不含 actualTime / bindItems） */
export function mapSelectedSlotsToSkipItems(
  rows: NurseStationOrderExecuteTableRow[],
  selectedSlotKeys: Set<string>,
): NurseStationOrderExecuteWriteSlotDto[] {
  return mapSelectedSlotsToWriteItems(rows, selectedSlotKeys, null, false).map(
    ({ orderId, orderType, planTime }) => ({
      orderId,
      orderType,
      planTime,
    }),
  );
}

/**
 * 已执行 Tab「取消执行」/ 不执行 Tab「取消不执行」勾选槽位 → procedureId 列表
 * （去重、保序；成组展开各成员同 planTime）。
 */
export function mapSelectedSlotsToCancelProcedureIds(
  rows: NurseStationOrderExecuteTableRow[],
  selectedSlotKeys: Set<string>,
): { missingCount: number; procedureIds: string[] } {
  const procedureIds: string[] = [];
  const seen = new Set<string>();
  let missingCount = 0;

  for (const row of rows) {
    for (const schedule of row.planSchedules) {
      for (const slot of schedule.slots) {
        if (!selectedSlotKeys.has(slot.slotKey)) continue;
        // 成组：收集全部成员在同 planTime 的 procedureId；非成组仅本行
        const memberRows = row.mergedMedicationMembers?.length
          ? row.mergedMedicationMembers
          : [row];
        let foundAny = false;
        for (const member of memberRows) {
          for (const memberSchedule of member.planSchedules) {
            for (const memberSlot of memberSchedule.slots) {
              if (memberSlot.planTime !== slot.planTime) continue;
              const procedureId = String(memberSlot.procedureId ?? '').trim();
              if (!procedureId) continue;
              foundAny = true;
              if (seen.has(procedureId)) continue;
              seen.add(procedureId);
              procedureIds.push(procedureId);
            }
          }
        }
        if (!foundAny) {
          missingCount += 1;
        }
      }
    }
  }

  return { procedureIds, missingCount };
}

/**
 * 从勾选槽位收集 planTime（保序；供执行/取消确认的计划日汇总）。
 */
export function collectSelectedSlotPlanTimes(
  rows: NurseStationOrderExecuteTableRow[],
  selectedSlotKeys: Set<string>,
): string[] {
  const planTimes: string[] = [];
  for (const row of rows) {
    for (const schedule of row.planSchedules ?? []) {
      for (const slot of schedule.slots ?? []) {
        if (!selectedSlotKeys.has(slot.slotKey)) {
          continue;
        }
        const planTime = String(slot.planTime ?? '').trim();
        if (planTime) {
          planTimes.push(planTime);
        }
      }
    }
  }
  return planTimes;
}

/**
 * 计划日汇总（如「10-26、10-27」）；无有效日期返回空串。
 */
export function formatExecutePlanDateSummary(planTimes: Iterable<string>): string {
  const dateSet = new Set<string>();
  for (const raw of planTimes) {
    const parsed = dayjs(String(raw ?? '').trim());
    if (!parsed.isValid()) {
      continue;
    }
    dateSet.add(parsed.format('MM-DD'));
  }
  return [...dateSet].sort((a, b) => a.localeCompare(b)).join('、');
}

/** 拼进确认/成功文案的计划日括号段；无日期时返回空串。 */
export function buildExecutePlanDateHint(planTimes: Iterable<string>): string {
  const summary = formatExecutePlanDateSummary(planTimes);
  if (!summary) {
    return '';
  }
  return `（计划日：${summary}）`;
}

/**
 * 截止已越过「今天」且列表有未来计划点、但勾选里一个未来点都没有时，返回未勾选的未来点数。
 * 用于提示：改了截止却只勾了当天。
 */
export function countUnselectedFuturePlanSlots(
  rows: NurseStationOrderExecuteTableRow[],
  selectedSlotKeys: Set<string>,
  executionDeadline: string,
  now: dayjs.ConfigType = dayjs(),
): number {
  const deadline = dayjs(String(executionDeadline ?? '').trim());
  const nowDj = dayjs(now);
  if (!deadline.isValid() || !nowDj.isValid()) {
    return 0;
  }
  // 截止未晚于今日末 → 次日槽不在列表，无需本提示
  if (!deadline.isAfter(nowDj.endOf('day'))) {
    return 0;
  }

  const todayStart = nowDj.startOf('day');
  let selectedFuture = 0;
  let unselectedFuture = 0;
  for (const row of rows) {
    for (const schedule of row.planSchedules ?? []) {
      for (const slot of schedule.slots ?? []) {
        const plan = dayjs(String(slot.planTime ?? '').trim());
        if (!plan.isValid()) {
          continue;
        }
        if (!plan.startOf('day').isAfter(todayStart)) {
          continue;
        }
        if (selectedSlotKeys.has(slot.slotKey)) {
          selectedFuture += 1;
        } else {
          unselectedFuture += 1;
        }
      }
    }
  }
  if (selectedFuture > 0) {
    return 0;
  }
  return unselectedFuture;
}
