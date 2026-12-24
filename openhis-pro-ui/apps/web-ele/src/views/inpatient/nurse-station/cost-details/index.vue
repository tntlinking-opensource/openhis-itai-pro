<script setup lang="ts">
import type { NurseStationModulePatient } from '../components/nurse-station-module-patient.types';

import type {
  NurseStationCostDetailFilterOptionDto,
  NurseStationCostDetailLineDto,
  NurseStationCostDetailPresentationMode,
  NurseStationCostDetailPresentationOptionDto,
  NurseStationCostDetailStatusFilter,
  NurseStationCostDetailTotalsDto,
  NurseStationCostSummaryLineDto,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-cost-detail.types';

import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue';

import { useDebounceFn } from '@vueuse/core';
import dayjs from 'dayjs';
import { ElMessage } from 'element-plus';

import {
  httpLoadNurseStationCostDetailPageInit,
  httpQueryNurseStationInpatientCostDetail,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-cost-detail.http';
import type { AuditViolation } from '#/chs/api/detail-audit-try';
import type {
  InpatientSettleChargeLineDto,
  PreSettleInpatientChargesResponse,
} from '#/api/inpatient-settle';
import DetailAuditRemindDialog from '#/chs/components/detail-audit-remind-dialog.vue';
import InpatientClinicalPreSettlePreviewDialog from '#/chs/components/inpatient-clinical-pre-settle-preview-dialog.vue';
import InsuranceProgressDialog from '#/chs/components/insurance-progress-dialog.vue';
import type { DetailAuditRemindDialogExpose } from '#/chs/composables/use-detail-audit-gate';
import {
  buildClinicalPreSettleInsuranceBreakdown,
  resolveClinicalPreSettleHeroPayable,
  resolveClinicalPreSettlePrepayOffset,
  runInpatientClinicalPreSettle,
} from '#/chs/composables/use-inpatient-clinical-pre-settle';
import { useInsuranceProgressDialog } from '#/chs/composables/use-insurance-progress-dialog';
import InpatientPatientInfoHeader from '#/components/inpatient/patient-info-header.vue';
import { useRequest } from '#/hooks/use-request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

import CostDetailPanel from './components/cost-detail-panel.vue';
import {
  buildNurseStationStickyPatientInfoFromModulePatient,
  buildNurseStationStickyPatientInfoPlaceholder,
} from '../components/build-nurse-station-sticky-patient-info';
import { loadPrintPendingRows } from '../print-center/load-print-pending';
import { printInpatientPrintCenter } from '../print-center/print-center-print';

import {
  isCostDetailPresentationMode,
  isCostDetailStatusFilter,
} from './services/map-nurse-station-cost-detail';

/** 快捷日；空串表示用户自选区间，打印/回页时不得覆盖 dateRange */
type CostDetailQuickDay = '' | 'today' | 'yesterday';

interface Props {
  patients?: NurseStationModulePatient[];
  /** 隐藏顶部吸顶患者信息（医生站外层已有患者栏时用） */
  hidePatientHeader?: boolean;
  /**
   * 外部首选日期起（yyyy-MM-dd）；病案等场景按入院日打开。
   * 有值时覆盖页 init 默认日期。
   */
  preferredDateFrom?: string;
  /** 外部首选日期止（yyyy-MM-dd）；出院日或今日。 */
  preferredDateTo?: string;
  /** 外部首选费用状态；已结算患者建议传 SETTLED。 */
  preferredStatusEnum?: NurseStationCostDetailStatusFilter;
  /** 隐藏「完整预结算」工具条（病案费用清单等只读场景） */
  hideClinicalPreSettle?: boolean;
  /**
   * 手麻工作站费用域：强制手术/麻醉统计过滤（护士站勿传）。
   * surgery → surgeryStatisticsOnly；anesthesia → anesthesiaStatisticsOnly。
   */
  statisticsDomain?: 'anesthesia' | 'none' | 'surgery';
}

defineOptions({
  name: 'InpatientNurseStationCostDetailsModule',
});

const props = withDefaults(defineProps<Props>(), {
  patients: () => [],
  hidePatientHeader: false,
  preferredDateFrom: undefined,
  preferredDateTo: undefined,
  preferredStatusEnum: undefined,
  hideClinicalPreSettle: false,
  statisticsDomain: 'none',
});

const DEFAULT_PRESENTATION_OPTIONS: NurseStationCostDetailPresentationOptionDto[] = [
  { code: 'DETAIL', display: '明细' },
  { code: 'SUMMARY', display: '汇总' },
];

const DEFAULT_STATUS_FILTER_OPTIONS: NurseStationCostDetailPresentationOptionDto[] = [
  { code: 'PENDING_SETTLEMENT', display: '待结算' },
  { code: 'SETTLED', display: '已结算' },
];

const DEFAULT_STATUS_FILTER: NurseStationCostDetailStatusFilter = 'PENDING_SETTLEMENT';

const costDetailQuickDay = ref<CostDetailQuickDay>('');
const costDetailDateRange = ref<string[]>([]);
const costDetailKeyword = ref('');
const costDetailCategoryCodes = ref<string[]>([]);
const costDetailMrSettlementTypeCodes = ref<string[]>([]);
const costDetailStatusEnum = ref<NurseStationCostDetailStatusFilter>(DEFAULT_STATUS_FILTER);
const presentationMode = ref<NurseStationCostDetailPresentationMode>('DETAIL');
const presentationOptions = ref<NurseStationCostDetailPresentationOptionDto[]>(
  DEFAULT_PRESENTATION_OPTIONS,
);
const statusFilterOptions = ref<NurseStationCostDetailPresentationOptionDto[]>(
  DEFAULT_STATUS_FILTER_OPTIONS,
);
const categoryFilterOptions = ref<NurseStationCostDetailFilterOptionDto[]>([]);
const mrSettlementTypeFilterOptions = ref<NurseStationCostDetailFilterOptionDto[]>([]);
const detailLines = ref<NurseStationCostDetailLineDto[]>([]);
const summaryLines = ref<NurseStationCostSummaryLineDto[]>([]);
const totals = ref<NurseStationCostDetailTotalsDto | null>(null);
/** 住院就诊合计（手麻统计场景由后端 encounterTotals 回填） */
const encounterTotals = ref<NurseStationCostDetailTotalsDto | null>(null);
const pageInitialized = ref(false);
/** 费用清单打印中 */
const printingFeeList = ref(false);
/** 费用明细单打印中 */
const printingFeeDetail = ref(false);

const detailAuditDialogRef = ref<DetailAuditRemindDialogExpose | null>(null);
const clinicalPreSettleLoading = ref(false);
const {
  activeIndex: clinicalPreSettleProgressActiveIndex,
  countCurrent: clinicalPreSettleProgressCountCurrent,
  countTotal: clinicalPreSettleProgressCountTotal,
  detail: clinicalPreSettleProgressDetail,
  progress: clinicalPreSettleProgress,
  steps: clinicalPreSettleProgressSteps,
  title: clinicalPreSettleProgressTitle,
  visible: clinicalPreSettleProgressVisible,
} = useInsuranceProgressDialog();
const clinicalPreSettleVisible = ref(false);
const clinicalPreSettleSnapshot = ref<PreSettleInpatientChargesResponse | null>(null);
const clinicalPreSettleChargeLines = ref<InpatientSettleChargeLineDto[]>([]);
const clinicalPreSettleAuditViolations = ref<AuditViolation[]>([]);
const clinicalPreSettleAuditNote = ref('');

const initRequest = useRequest(httpLoadNurseStationCostDetailPageInit, { manual: true });
const queryRequest = useRequest(httpQueryNurseStationInpatientCostDetail, { manual: true });

/** 费用明细要求左侧患者单选。 */
const canOperateCostDetail = computed(() => props.patients.length === 1);

/** 与行同口径合计标签：手术/麻醉域过滤时区分「手术合计」「麻醉合计」。 */
const domainGrandTotalLabel = computed(() => {
  if (props.statisticsDomain === 'surgery') {
    return '手术合计';
  }
  if (props.statisticsDomain === 'anesthesia') {
    return '麻醉合计';
  }
  return '总合计';
});

/** 完整预结算工具条说明：手术站强调试算覆盖整次住院待结算，非仅手术明细。 */
const clinicalPreSettleToolbarHint = computed(() => {
  if (props.statisticsDomain === 'surgery') {
    return '试算整次住院待结算医保金额（3101→2303），不落账；下方明细仍为手术费用；正式结算须护士出院后到收费处办理';
  }
  return '可随时试算医保金额（3101→2303），不落账；正式结算仍须护士出院后到收费处办理';
});

/** 当前选中就诊与患者主键（单选场景）。 */
const selectedPatientContext = computed(() => {
  if (!canOperateCostDetail.value) {
    return null;
  }
  const patient = props.patients[0];
  if (!patient) {
    return null;
  }
  const encounterId = preserveApiIdForRequest(patient.id);
  const patientId = preserveApiIdForRequest(patient.patientId ?? patient.id);
  if (!encounterId || !patientId) {
    return null;
  }
  return { encounterId, patientId, patient };
});

/** 页面顶部吸顶患者信息。 */
const stickyPatientInfo = computed(() => {
  if (props.patients.length === 0) {
    return null;
  }
  if (!canOperateCostDetail.value) {
    return buildNurseStationStickyPatientInfoPlaceholder({
      diagnosis: `当前已选 ${props.patients.length} 位患者（请单选后查看费用明细）`,
      name: '请选择单一患者',
    });
  }
  const patient = props.patients[0];
  if (!patient) {
    return null;
  }
  return buildNurseStationStickyPatientInfoFromModulePatient(patient);
});

/**
 * 按当前 dateRange 回写快捷日高亮：仅单日且等于今日/昨日时点亮，否则清空。
 * 避免入院～出院等自选区间仍挂着「今日」，导致打印前被强行盖回当天。
 */
function syncQuickDayFromDateRange() {
  const [from, to] = costDetailDateRange.value;
  if (!from || !to || from !== to) {
    costDetailQuickDay.value = '';
    return;
  }
  const today = dayjs().format('YYYY-MM-DD');
  const yesterday = dayjs().subtract(1, 'day').format('YYYY-MM-DD');
  if (from === today) {
    costDetailQuickDay.value = 'today';
    return;
  }
  if (from === yesterday) {
    costDetailQuickDay.value = 'yesterday';
    return;
  }
  costDetailQuickDay.value = '';
}

/**
 * 住院期间费用默认日窗：入院日（无则入科日）～出院日；在院未出院则止于今日。
 *
 * @param patient 当前单选患者
 */
function resolveHospitalStayCostDateRange(
  patient: NurseStationModulePatient,
): [string, string] {
  const today = dayjs().format('YYYY-MM-DD');
  const admissionDay = String(patient.admissionAt ?? patient.inWardAt ?? '')
    .trim()
    .slice(0, 10);
  const dischargeDay = String(patient.dischargeAt ?? '').trim().slice(0, 10);
  const dateFrom = admissionDay || today;
  let dateTo = today;
  if (dischargeDay) {
    // 已出院：止于出院日；出院日落在未来时回落今日，避免空窗
    if (!dayjs(dischargeDay).isAfter(dayjs(today), 'day')) {
      dateTo = dischargeDay;
    }
  }
  if (dayjs(dateFrom).isAfter(dayjs(dateTo), 'day')) {
    return [dateTo, dateTo];
  }
  return [dateFrom, dateTo];
}

/**
 * 写入住院期间默认日窗；外嵌 preferredDateFrom/To（病案入院～出院）优先不覆盖。
 *
 * @param patient 当前单选患者
 */
function applyHospitalStayCostDateRange(patient: NurseStationModulePatient) {
  const preferredFrom = props.preferredDateFrom?.trim().slice(0, 10);
  const preferredTo = props.preferredDateTo?.trim().slice(0, 10);
  if (preferredFrom && preferredTo) {
    costDetailDateRange.value = [preferredFrom, preferredTo];
  } else {
    costDetailDateRange.value = resolveHospitalStayCostDateRange(patient);
  }
  syncQuickDayFromDateRange();
}

/** 将服务端默认状态筛选写入查询条件；日期改由住院期间日窗驱动。 */
function applyPageInitDefaults(dateFrom?: string, dateTo?: string, defaultStatusEnum?: string) {
  const preferredFrom = props.preferredDateFrom?.trim().slice(0, 10);
  const preferredTo = props.preferredDateTo?.trim().slice(0, 10);
  // 病案等外嵌：优先入院～出院；否则有单选患者用住院期间，无患者才回落 init/今日
  if (preferredFrom && preferredTo) {
    costDetailDateRange.value = [preferredFrom, preferredTo];
  } else if (selectedPatientContext.value) {
    costDetailDateRange.value = resolveHospitalStayCostDateRange(
      selectedPatientContext.value.patient,
    );
  } else {
    const from = dateFrom?.trim();
    const to = dateTo?.trim();
    if (from && to) {
      costDetailDateRange.value = [from, to];
    } else {
      const today = dayjs().format('YYYY-MM-DD');
      costDetailDateRange.value = [today, today];
    }
  }
  syncQuickDayFromDateRange();
  const preferredStatus = props.preferredStatusEnum?.trim();
  if (isCostDetailStatusFilter(preferredStatus)) {
    costDetailStatusEnum.value = preferredStatus;
    return;
  }
  const statusCode = defaultStatusEnum?.trim();
  if (isCostDetailStatusFilter(statusCode)) {
    costDetailStatusEnum.value = statusCode;
  } else {
    costDetailStatusEnum.value = DEFAULT_STATUS_FILTER;
  }
}

/** 加载费用明细页默认配置。 */
async function loadPageInit() {
  const data = await initRequest.run();
  presentationOptions.value =
    data.presentationOptions?.length > 0 ? data.presentationOptions : DEFAULT_PRESENTATION_OPTIONS;
  statusFilterOptions.value =
    data.statusFilterOptions?.length > 0 ? data.statusFilterOptions : DEFAULT_STATUS_FILTER_OPTIONS;
  categoryFilterOptions.value = data.categoryOptions ?? [];
  mrSettlementTypeFilterOptions.value = data.mrSettlementTypeOptions ?? [];
  applyPageInitDefaults(data.dateFrom, data.dateTo, data.defaultStatusEnum);
  pageInitialized.value = true;
}

/** 按快捷日切换日期区间并即查（单选组属非文本控件，改了就查）。 */
function handleCostDetailQuickDayChange(day: CostDetailQuickDay) {
  if (day !== 'today' && day !== 'yesterday') {
    return;
  }
  costDetailQuickDay.value = day;
  const targetDay = day === 'today' ? dayjs() : dayjs().subtract(1, 'day');
  const dateText = targetDay.format('YYYY-MM-DD');
  costDetailDateRange.value = [dateText, dateText];
  // 未单选患者时只回填日期，不弹提示（等选患者后重置/查询再查）
  if (!selectedPatientContext.value) {
    return;
  }
  void handleCostDetailQuery();
}

/** 用户改日期区间并即查：清掉「今日/昨日」高亮，打印按所选区间走。 */
function handleCostDetailDateRangeChange(value: string[] | null) {
  costDetailDateRange.value = Array.isArray(value) ? value : [];
  syncQuickDayFromDateRange();
  // 日期属非文本控件：区间选满（起止都有）才即查；清空/只选一边/起止倒置时不打扰
  const [dateFrom, dateTo] = costDetailDateRange.value;
  if (!dateFrom || !dateTo || !selectedPatientContext.value) {
    return;
  }
  if (dayjs(dateFrom).isAfter(dayjs(dateTo))) {
    return;
  }
  void handleCostDetailQuery();
}

/** 用户改费用状态筛选并即查（下拉属非文本控件，改了就查）。 */
function handleCostDetailStatusEnumChange(value: NurseStationCostDetailStatusFilter) {
  if (costDetailStatusEnum.value === value) {
    return;
  }
  costDetailStatusEnum.value = value;
  // 未单选患者时只记录状态，不弹提示
  if (!selectedPatientContext.value) {
    return;
  }
  void handleCostDetailQuery();
}

/**
 * 多选筛选收口后防抖重查：连点勾选不连打 IF-02，等 400ms 静默再查。
 */
const debouncedCostDetailQueryAfterMultiFilter = useDebounceFn(() => {
  if (!selectedPatientContext.value) {
    return;
  }
  void handleCostDetailQuery();
}, 400);

/** 用户改类型筛选：只回写条件，防抖后再查（避免多选每次勾选都打接口）。 */
function handleCostDetailCategoryCodesChange(value: string[]) {
  costDetailCategoryCodes.value = Array.isArray(value) ? value : [];
  debouncedCostDetailQueryAfterMultiFilter();
}

/** 用户改病案结算项筛选：只回写条件，防抖后再查。 */
function handleCostDetailMrSettlementTypeCodesChange(value: string[]) {
  costDetailMrSettlementTypeCodes.value = Array.isArray(value) ? value : [];
  debouncedCostDetailQueryAfterMultiFilter();
}

/** 切换明细/汇总展示模式后重新查询。 */
function handlePresentationModeChange(mode: NurseStationCostDetailPresentationMode) {
  if (presentationMode.value === mode) {
    return;
  }
  presentationMode.value = mode;
  void handleCostDetailQuery();
}

/** 重置筛选条件：住院期间待结算（有患者）或今日，并重查。 */
function handleCostDetailReset() {
  const patient = selectedPatientContext.value?.patient;
  if (patient) {
    applyHospitalStayCostDateRange(patient);
  } else {
    handleCostDetailQuickDayChange('today');
  }
  costDetailStatusEnum.value = DEFAULT_STATUS_FILTER;
  costDetailKeyword.value = '';
  costDetailCategoryCodes.value = [];
  costDetailMrSettlementTypeCodes.value = [];
  void handleCostDetailQuery();
}

/**
 * 打印前对齐日期：仅快捷「今日/昨日」按当前日历重算；
 * 自选区间（quickDay 为空）原样保留，禁止盖回当天。
 */
function syncCostDetailQuickDayRangeForPrint() {
  if (costDetailQuickDay.value === 'today' || costDetailQuickDay.value === 'yesterday') {
    handleCostDetailQuickDayChange(costDetailQuickDay.value);
  }
}

/** 解析当前可打印的日期区间；非法则返回 null */
function resolvePrintDateRange(): null | { dateFrom: string; dateTo: string } {
  syncCostDetailQuickDayRangeForPrint();
  const [dateFrom, dateTo] = costDetailDateRange.value;
  if (!dateFrom || !dateTo) {
    ElMessage.warning('请选择有效的查询日期');
    return null;
  }
  if (dayjs(dateFrom).isAfter(dayjs(dateTo))) {
    ElMessage.warning('请选择有效的查询日期');
    return null;
  }
  return { dateFrom, dateTo };
}

/** 按当前日期区间打印或预览住院费用清单 */
async function handlePrintFeeList(payload?: { preview?: boolean }) {
  const preview = payload?.preview === true;
  if (!canOperateCostDetail.value || props.patients.length !== 1) {
    ElMessage.warning('费用清单仅支持单选患者，请在左侧只勾选 1 位患者');
    return;
  }
  const range = resolvePrintDateRange();
  if (!range) {
    return;
  }
  const { dateFrom, dateTo } = range;
  if (printingFeeList.value) {
    return;
  }
  printingFeeList.value = true;
  try {
    // 打印前先刷屏内明细，再按同条件拉最新待打/打印数据（避免挂起页脏数据）
    await handleCostDetailQuery();
    const selectedRows = await loadPrintPendingRows({
      docType: 'fee_list',
      patients: props.patients,
      dateFrom,
      dateTo,
      executionDeadline: `${dateTo} 23:59:59`,
      costStatusEnum: costDetailStatusEnum.value,
    });
    if (selectedRows.length <= 0) {
      ElMessage.warning('暂无「费用清单」可打印数据');
      return;
    }
    const result = await printInpatientPrintCenter({
      docType: 'fee_list',
      patients: props.patients,
      selectedRows,
      dateFrom,
      dateTo,
      executionDeadline: `${dateTo} 23:59:59`,
      costStatusEnum: costDetailStatusEnum.value,
      costKeyword: costDetailKeyword.value.trim() || undefined,
      costCategoryCodes:
        costDetailCategoryCodes.value.length > 0 ? [...costDetailCategoryCodes.value] : undefined,
      costMrSettlementTypeCodes:
        costDetailMrSettlementTypeCodes.value.length > 0
          ? [...costDetailMrSettlementTypeCodes.value]
          : undefined,
      preview,
    });
    if (result.ok && !preview) {
      ElMessage.success(`已发送打印：费用清单，共 ${result.count} 份`);
    }
  } finally {
    printingFeeList.value = false;
  }
}

/** 按当前日期区间打印或预览住院费用明细单（DETAIL 流水，按分类分组，无分类合计） */
async function handlePrintFeeDetail(payload?: { preview?: boolean }) {
  const preview = payload?.preview === true;
  if (!canOperateCostDetail.value || props.patients.length !== 1) {
    ElMessage.warning('费用明细单仅支持单选患者，请在左侧只勾选 1 位患者');
    return;
  }
  const range = resolvePrintDateRange();
  if (!range) {
    return;
  }
  const { dateFrom, dateTo } = range;
  if (printingFeeDetail.value) {
    return;
  }
  printingFeeDetail.value = true;
  try {
    await handleCostDetailQuery();
    const selectedRows = await loadPrintPendingRows({
      docType: 'fee_detail',
      patients: props.patients,
      dateFrom,
      dateTo,
      executionDeadline: `${dateTo} 23:59:59`,
      costStatusEnum: costDetailStatusEnum.value,
    });
    if (selectedRows.length <= 0) {
      ElMessage.warning('暂无「费用明细单」可打印数据');
      return;
    }
    const result = await printInpatientPrintCenter({
      docType: 'fee_detail',
      patients: props.patients,
      selectedRows,
      dateFrom,
      dateTo,
      executionDeadline: `${dateTo} 23:59:59`,
      costStatusEnum: costDetailStatusEnum.value,
      costKeyword: costDetailKeyword.value.trim() || undefined,
      costCategoryCodes:
        costDetailCategoryCodes.value.length > 0 ? [...costDetailCategoryCodes.value] : undefined,
      costMrSettlementTypeCodes:
        costDetailMrSettlementTypeCodes.value.length > 0
          ? [...costDetailMrSettlementTypeCodes.value]
          : undefined,
      preview,
    });
    if (result.ok && !preview) {
      ElMessage.success(`已发送打印：费用明细单，共 ${result.count} 份`);
    }
  } finally {
    printingFeeDetail.value = false;
  }
}

/** 校验查询入参是否完整。 */
function resolveQueryPayload() {
  const context = selectedPatientContext.value;
  if (!context) {
    ElMessage.warning('费用明细仅支持单选患者，请在左侧只勾选 1 位患者');
    return null;
  }
  const [dateFrom, dateTo] = costDetailDateRange.value;
  if (!dateFrom || !dateTo) {
    ElMessage.warning('请选择有效的查询日期');
    return null;
  }
  if (dayjs(dateFrom).isAfter(dayjs(dateTo))) {
    ElMessage.warning('请选择有效的查询日期');
    return null;
  }
  if (!isCostDetailPresentationMode(presentationMode.value)) {
    ElMessage.warning('查询参数错误，请刷新页面');
    return null;
  }
  if (!isCostDetailStatusFilter(costDetailStatusEnum.value)) {
    ElMessage.warning('查询参数错误，请刷新页面');
    return null;
  }
  // 关键字 trim 后空串不传，避免后端无意义过滤
  const keyword = costDetailKeyword.value.trim();
  const categoryCodes = costDetailCategoryCodes.value.filter((code) => String(code ?? '').trim());
  const mrSettlementTypeCodes = costDetailMrSettlementTypeCodes.value.filter((code) =>
    String(code ?? '').trim(),
  );
  const domain = props.statisticsDomain;
  return {
    encounterId: context.encounterId,
    patientId: context.patientId,
    dateFrom,
    dateTo,
    presentationMode: presentationMode.value,
    statusEnum: costDetailStatusEnum.value,
    keyword: keyword || undefined,
    categoryCodes: categoryCodes.length > 0 ? categoryCodes : undefined,
    mrSettlementTypeCodes:
      mrSettlementTypeCodes.length > 0 ? mrSettlementTypeCodes : undefined,
    // 手术站/麻醉站费用清单强制域过滤
    ...(domain === 'surgery' ? { surgeryStatisticsOnly: true } : {}),
    ...(domain === 'anesthesia' ? { anesthesiaStatisticsOnly: true } : {}),
  };
}

/**
 * 合并筛选项：按 value 去重，后写不覆盖先写（保留已展示文案）。
 *
 * @param current 当前下拉
 * @param incoming 新选项
 */
function mergeFilterOptions(
  current: NurseStationCostDetailFilterOptionDto[],
  incoming: NurseStationCostDetailFilterOptionDto[] | undefined,
): NurseStationCostDetailFilterOptionDto[] {
  if (!incoming || incoming.length <= 0) {
    return current;
  }
  const byValue = new Map<string, NurseStationCostDetailFilterOptionDto>();
  for (const option of current) {
    const value = String(option.value ?? '').trim();
    if (!value) {
      continue;
    }
    byValue.set(value, option);
  }
  for (const option of incoming) {
    const value = String(option.value ?? '').trim();
    if (!value || byValue.has(value)) {
      continue;
    }
    byValue.set(value, {
      value,
      label: String(option.label ?? value).trim() || value,
    });
  }
  return [...byValue.values()];
}

/**
 * 从本页合计/行数据兜底拼类型与病案结算项选项（init 术语空、旧后端未回筛选项时仍有下拉）。
 */
function collectFilterOptionsFromLoadedRows(
  nextTotals: NurseStationCostDetailTotalsDto | null,
  nextDetailLines: NurseStationCostDetailLineDto[],
  nextSummaryLines: NurseStationCostSummaryLineDto[],
): {
  categoryOptions: NurseStationCostDetailFilterOptionDto[];
  mrSettlementTypeOptions: NurseStationCostDetailFilterOptionDto[];
} {
  const categoryByCode = new Map<string, NurseStationCostDetailFilterOptionDto>();
  const mrByCode = new Map<string, NurseStationCostDetailFilterOptionDto>();
  for (const item of nextTotals?.categoryTotals ?? []) {
    const value = String(item.categoryCode ?? '').trim();
    if (!value || categoryByCode.has(value)) {
      continue;
    }
    categoryByCode.set(value, {
      value,
      label: String(item.categoryDisplay ?? value).trim() || value,
    });
  }
  for (const line of nextDetailLines) {
    const categoryCode = String(line.categoryCode ?? '').trim();
    if (categoryCode && !categoryByCode.has(categoryCode)) {
      categoryByCode.set(categoryCode, {
        value: categoryCode,
        label: String(line.categoryDisplay ?? categoryCode).trim() || categoryCode,
      });
    }
    const mrCode = String(line.mrSettlementTypeCode ?? '').trim();
    if (mrCode && !mrByCode.has(mrCode)) {
      mrByCode.set(mrCode, {
        value: mrCode,
        label: String(line.mrSettlementTypeDisplay ?? mrCode).trim() || mrCode,
      });
    }
  }
  for (const line of nextSummaryLines) {
    const categoryCode = String(line.categoryCode ?? '').trim();
    if (categoryCode && !categoryByCode.has(categoryCode)) {
      categoryByCode.set(categoryCode, {
        value: categoryCode,
        label: String(line.categoryDisplay ?? categoryCode).trim() || categoryCode,
      });
    }
    const mrCode = String(line.mrSettlementTypeCode ?? '').trim();
    if (mrCode && !mrByCode.has(mrCode)) {
      mrByCode.set(mrCode, {
        value: mrCode,
        label: String(line.mrSettlementTypeDisplay ?? mrCode).trim() || mrCode,
      });
    }
  }
  return {
    categoryOptions: [...categoryByCode.values()],
    mrSettlementTypeOptions: [...mrByCode.values()],
  };
}

/** 查询住院费用明细或汇总。 */
async function handleCostDetailQuery() {
  if (!pageInitialized.value) {
    await loadPageInit();
  }
  const payload = resolveQueryPayload();
  if (!payload) {
    return;
  }
  const data = await queryRequest.run(payload);
  detailLines.value = data.detailLines ?? [];
  summaryLines.value = data.summaryLines ?? [];
  totals.value = data.totals ?? null;
  // 手麻统计响应才有住院合计；护士站普通查询保持空
  encounterTotals.value = data.encounterTotals ?? null;
  if (isCostDetailPresentationMode(data.presentationMode)) {
    presentationMode.value = data.presentationMode;
  }
  // 下拉优先用查询响应本窗选项；再合并行/合计兜底，避免术语空表「没有下拉」
  const fromRows = collectFilterOptionsFromLoadedRows(
    totals.value,
    detailLines.value,
    summaryLines.value,
  );
  categoryFilterOptions.value = mergeFilterOptions(
    mergeFilterOptions(categoryFilterOptions.value, data.categoryOptions),
    fromRows.categoryOptions,
  );
  mrSettlementTypeFilterOptions.value = mergeFilterOptions(
    mergeFilterOptions(mrSettlementTypeFilterOptions.value, data.mrSettlementTypeOptions),
    fromRows.mrSettlementTypeOptions,
  );
}

/** 左侧患者切换为单选时：按该患者住院期间重置日窗并刷新费用。 */
watch(
  () => selectedPatientContext.value?.encounterId,
  (encounterId, prevEncounterId) => {
    if (!encounterId) {
      detailLines.value = [];
      summaryLines.value = [];
      totals.value = null;
      encounterTotals.value = null;
      costDetailCategoryCodes.value = [];
      costDetailMrSettlementTypeCodes.value = [];
      return;
    }
    // 挂载首帧由 onMounted 查询，避免与 watch 重复弹错
    if (prevEncounterId === undefined) {
      return;
    }
    if (encounterId === prevEncounterId) {
      return;
    }
    const patient = selectedPatientContext.value?.patient;
    if (patient) {
      applyHospitalStayCostDateRange(patient);
    }
    void handleCostDetailQuery();
  },
);

onMounted(async () => {
  await loadPageInit();
  if (selectedPatientContext.value) {
    // 单选已在：按住院期间覆盖 init 的「当日」，再查全住院费用
    applyHospitalStayCostDateRange(selectedPatientContext.value.patient);
    await handleCostDetailQuery();
  }
  document.addEventListener('visibilitychange', handleCostDetailVisibilityChange);
});

onUnmounted(() => {
  document.removeEventListener('visibilitychange', handleCostDetailVisibilityChange);
});

/** 页签重新可见时：快捷日对齐日历并静默重查，降低挂起页脏数据概率 */
function handleCostDetailVisibilityChange() {
  if (document.visibilityState !== 'visible') {
    return;
  }
  if (!pageInitialized.value || !selectedPatientContext.value) {
    return;
  }
  if (costDetailQuickDay.value === 'today' || costDetailQuickDay.value === 'yesterday') {
    handleCostDetailQuickDayChange(costDetailQuickDay.value);
  }
  void handleCostDetailQuery();
}

/**
 * 完整预结算前：住院期间日起 + 止日外延 2 年并静默重查，
 * 盖住次日已落账待结，使页面总合计与预结算/上传同源。
 */
async function widenCostDetailDateWindowForClinicalPreSettle(patient: NurseStationModulePatient) {
  applyHospitalStayCostDateRange(patient);
  const [dateFrom] = costDetailDateRange.value;
  const dateTo = dayjs().add(2, 'year').format('YYYY-MM-DD');
  costDetailDateRange.value = [dateFrom || dayjs().format('YYYY-MM-DD'), dateTo];
  syncQuickDayFromDateRange();
  await handleCostDetailQuery();
}

/** 完整预结算：不读卡，3101→2301→2303 仅展示金额；费用行复用本页护士站明细查询 */
async function handleClinicalPreSettle() {
  const context = selectedPatientContext.value;
  if (!context) {
    ElMessage.warning('费用明细仅支持单选患者，请在左侧只勾选 1 位患者');
    return;
  }
  clinicalPreSettleLoading.value = true;
  let openPreviewAfterProgress = false;
  try {
    // Pre：先对齐日窗并重查，页面总合计与随后上传同源
    await widenCostDetailDateWindowForClinicalPreSettle(context.patient);
    const [dateFrom, dateTo] = costDetailDateRange.value;
    const result = await runInpatientClinicalPreSettle({
      params: {
        encounterId: context.encounterId,
        patientId: context.patientId,
        encounterBusNo: context.patient.encounterBusNo,
        statusEnum: context.patient.statusEnum,
        contractDisplay: context.patient.feeType,
        insutype: context.patient.insutype,
        costDateFrom: dateFrom,
        costDateTo: dateTo,
      },
      dialogRef: detailAuditDialogRef,
      progress: clinicalPreSettleProgress,
    });
    if (!result) {
      return;
    }
    clinicalPreSettleSnapshot.value = result.snapshot;
    clinicalPreSettleChargeLines.value = result.chargeLines;
    clinicalPreSettleAuditViolations.value = result.auditViolations;
    clinicalPreSettleAuditNote.value = result.auditRemindNote;
    openPreviewAfterProgress = true;
  } catch (error) {
    const message = error instanceof Error ? error.message : '完整预结算失败';
    ElMessage.error(message);
  } finally {
    clinicalPreSettleLoading.value = false;
  }
  if (openPreviewAfterProgress) {
    await nextTick();
    clinicalPreSettleVisible.value = true;
  }
}

const clinicalPreSettleInsuranceBreakdown = computed(() =>
  buildClinicalPreSettleInsuranceBreakdown(clinicalPreSettleSnapshot.value),
);

/** 本次预交金冲抵额 O（后端 depositOffsetAmount）。 */
const clinicalPreSettlePrepayOffset = computed(() =>
  resolveClinicalPreSettlePrepayOffset(clinicalPreSettleSnapshot.value),
);
</script>

<template>
  <div class="cost-details-page flex min-h-0 flex-1 flex-col">
    <InpatientPatientInfoHeader v-if="!hidePatientHeader" :patient-info="stickyPatientInfo" />
    <CostDetailPanel
      v-model:keyword="costDetailKeyword"
      :category-codes="costDetailCategoryCodes"
      :mr-settlement-type-codes="costDetailMrSettlementTypeCodes"
      :status-enum="costDetailStatusEnum"
      @update:status-enum="handleCostDetailStatusEnumChange"
      @update:category-codes="handleCostDetailCategoryCodesChange"
      @update:mr-settlement-type-codes="handleCostDetailMrSettlementTypeCodesChange"
      :category-options="categoryFilterOptions"
      :clinical-pre-settle-disabled="!canOperateCostDetail"
      :clinical-pre-settle-hint="clinicalPreSettleToolbarHint"
      :clinical-pre-settle-loading="clinicalPreSettleLoading"
      :date-range="costDetailDateRange"
      :detail-lines="detailLines"
      :domain-grand-total-label="domainGrandTotalLabel"
      :encounter-totals="encounterTotals"
      :loading="queryRequest.loading.value || initRequest.loading.value"
      :mr-settlement-type-options="mrSettlementTypeFilterOptions"
      :printing="printingFeeList"
      :printing-detail="printingFeeDetail"
      :presentation-mode="presentationMode"
      :presentation-options="presentationOptions"
      :quick-day="costDetailQuickDay"
      :show-clinical-pre-settle="!hideClinicalPreSettle"
      :status-filter-options="statusFilterOptions"
      :summary-lines="summaryLines"
      :totals="totals"
      @update:date-range="handleCostDetailDateRangeChange"
      @on-clinical-pre-settle="handleClinicalPreSettle"
      @on-presentation-mode-change="handlePresentationModeChange"
      @on-print="handlePrintFeeList"
      @on-print-detail="handlePrintFeeDetail"
      @on-query="handleCostDetailQuery"
      @on-quick-day-change="handleCostDetailQuickDayChange"
      @on-reset="handleCostDetailReset"
    />

    <DetailAuditRemindDialog ref="detailAuditDialogRef" warn-type="1" />
    <InsuranceProgressDialog
      v-model="clinicalPreSettleProgressVisible"
      :title="clinicalPreSettleProgressTitle"
      :steps="clinicalPreSettleProgressSteps"
      :active-index="clinicalPreSettleProgressActiveIndex"
      :detail="clinicalPreSettleProgressDetail"
      :count-current="clinicalPreSettleProgressCountCurrent"
      :count-total="clinicalPreSettleProgressCountTotal"
    />
    <InpatientClinicalPreSettlePreviewDialog
      v-model="clinicalPreSettleVisible"
      :display-amount="resolveClinicalPreSettleHeroPayable(clinicalPreSettleSnapshot)"
      :receivable-total="clinicalPreSettleSnapshot?.receivableTotal ?? 0"
      :prepay-net-balance="clinicalPreSettleSnapshot?.prepayNetBalance"
      :prepay-offset-amount="clinicalPreSettlePrepayOffset"
      :prepay-refund-amount="clinicalPreSettleSnapshot?.prepayRefundAmount"
      :prepay-full-refund="Boolean(clinicalPreSettleSnapshot?.prepayFullRefund)"
      :preview-text="clinicalPreSettleSnapshot?.previewText"
      :insurance-pre-settled="clinicalPreSettleSnapshot?.insurancePreSettled"
      :insurance-breakdown-items="clinicalPreSettleInsuranceBreakdown"
      :charge-lines="clinicalPreSettleChargeLines"
      :audit-violations="clinicalPreSettleAuditViolations"
      :audit-remind-note="clinicalPreSettleAuditNote"
    />
  </div>
</template>

<style scoped>
.cost-details-page {
  background: #f3f5f8;
  gap: 6px;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  padding: 0 2px 6px;
}

.cost-details-page :deep(.inpatient-patient-info-header) {
  margin-bottom: 0;
}
</style>
