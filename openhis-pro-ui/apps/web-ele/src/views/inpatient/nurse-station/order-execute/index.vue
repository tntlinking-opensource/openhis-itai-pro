<script setup lang="ts">
import type { NurseStationModulePatient } from '../components/nurse-station-module-patient.types';
import type {
  NurseStationOrderExecutePlanSchedule,
  NurseStationOrderExecutePlanSlot,
  NurseStationOrderExecuteProjectType,
  NurseStationOrderExecuteTableRow,
} from './services/map-nurse-station-order-execute';

import type { NurseStationOrderExecuteTab } from '#/api/inpatient/nurse-station/inpatient-nurse-station-order-execute.types';

import {
  computed,
  h,
  inject,
  nextTick,
  onActivated,
  onBeforeUnmount,
  onMounted,
  reactive,
  ref,
  watch,
} from 'vue';

import { ArrowRight } from '@element-plus/icons-vue';
import dayjs from 'dayjs';
import { ElMessage, ElMessageBox, ElTimePicker } from 'element-plus';

import { httpCancelNurseStationOrderExecutions } from '#/api/inpatient/nurse-station/inpatient-nurse-station-order-cancel-execute.http';
import {
  httpCancelSkippedNurseStationOrderSlots,
  httpExecuteNurseStationOrders,
  httpListNurseStationOrderExecute,
  httpSkipNurseStationOrderSlots,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-order-execute.http';
import {
  httpCancelExecuteSurgeryWorkstationOrders,
  httpExecuteSurgeryWorkstationOrders,
  httpVerifyPendingSurgeryWorkstationOrders,
} from '#/api/inpatient/surgery-workstation/inpatient-surgery-workstation.http';
import InsuranceProgressDialog from '#/chs/components/insurance-progress-dialog.vue';
import { useInsuranceProgressDialog } from '#/chs/composables/use-insurance-progress-dialog';
import AdviceOrderDisplayCell from '#/components/outpatient/advice-order-display-cell.vue';
import { useRequest } from '#/hooks/use-request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  ENCOUNTER_CLINICAL_ORDER_MUTATION_BLOCKED_MESSAGE,
  isEncounterClinicalOrderMutationBlocked,
} from '#/utils/inpatient/encounter-clinical-order-gate';
import {
  validateExecuteActualNotBeforeOpened,
  validateNurseExecuteActualTimeBounds,
} from '#/utils/inpatient/encounter-order-time-bounds';
import { adviceTherapyTypeClass } from '#/views/inpatient/doctor-station/advice/services/advice-list';
import { SERVICE_CATEGORY_PROOF } from '#/utils/print/constants/service-request-category-codes';
import { resolveSpecimenBarcodeUrgencyText } from '#/utils/print/constants/service-request-priority';
import { NURSE_STATION_ORDER_LIST_DEEP_BORDER } from '#/views/inpatient/nurse-station/nurse-station-order-list-border.config';
import { NURSE_STATION_DEFAULT_SELECT_ALL_PLAN_SLOTS } from '#/views/inpatient/nurse-station/nurse-station-plan-slot-select.config';
import { NURSE_STATION_SHOW_EXECUTION_DEPT } from '#/views/inpatient/nurse-station/nurse-station-tech-execution-progress.config';
import { PRINT_CENTER_HIDDEN_DOC_TYPES } from '#/views/inpatient/nurse-station/print-center/print-center-doc.config';
import {
  isBloodCollectionFeePrintItem,
  resolveSpecimenBarcodeLabelCount,
  resolveSpecimenBarcodeValue,
} from '#/utils/print/nurse-station-print-targets';
import { printInfusionLabel, printSpecimenBarcode } from '#/utils/print/print-nurse-station';
import { print, PRINT_SCENARIO } from '#/utils/print/runtime';

import BatchPricingDialog from '../inpatient-billing/components/batch-pricing-dialog.vue';
import NurseStationPatientOrderCollapseTitle from '../components/nurse-station-patient-order-collapse-title.vue';
import { nurseStationPatientListPanelContextKey } from '../components/patient-list-panel.context';
import OrderExecutePrintDrawer from './components/order-execute-print-drawer.vue';
import SurgeryOrderPricingExpand from './components/surgery-order-pricing-expand.vue';
import { useSurgeryOrderExecutePricing } from './composables/use-surgery-order-execute-pricing';
import {
  applyLongTermBindQtyMemoryToIndex,
  buildExecutePlanDateHint,
  collectSelectedSlotPlanTimes,
  countUnselectedFuturePlanSlots,
  filterExecuteIndexByProjectTypes,
  hasExecuteRowPlanSlots,
  indexExecuteGroupsByEncounterId,
  mapSelectedSlotsToCancelProcedureIds,
  mapSelectedSlotsToSkipItems,
  mapSelectedSlotsToWriteItems,
  mergeExecutePatientGroups,
  shouldMergeSurgeryApplyOnlyExecuteList,
  resolveExecuteActualTime,
  resolveExecuteBindItemDisplayText,
  resolveExecuteBindItemKey,
  resolveExecuteBindItemUnitLabel,
  resolveExecuteBindQuantityValue,
  resolveExecuteScheduleColumnLabel,
  writeLongTermBindQtyMemory,
} from './services/map-nurse-station-order-execute';
import {
  buildExamApplyPrintSourceFromExecuteRow,
  buildInfusionPrintSourceFromExecuteRow,
  buildLabApplyPrintSourceFromExecuteRow,
  buildOralMedLabelPrintSourceFromExecuteRow,
  buildTreatmentApplyPrintSourceFromExecuteRow,
  resolveExecuteRowLabelPrintQueryDate,
  resolveExecuteRowPrintDocType,
} from './services/resolve-order-execute-label-print';
import { printSurgeryTempOrder } from '#/views/inpatient/surgery-anesth-workstation/print-surgery-anesth-temp-order';

type ExecuteTab = NurseStationOrderExecuteTab;
type TimeTypeFilter = 'all' | 'long' | 'temp';
/** 右键行打印类型文案 */
type OrderRowPrintDocType = NonNullable<ReturnType<typeof resolveExecuteRowPrintDocType>>;
/** 批量改时跳过项（弹窗分行展示） */
interface BatchAdjustSkipReason {
  patientLabel: string;
  orderLabel: string;
  planLabel: string;
  actualLabel: string;
  reason: string;
}

interface ExecutePatientCard {
  patient: NurseStationModulePatient;
  orders: NurseStationOrderExecuteTableRow[];
}

interface Props {
  patients?: NurseStationModulePatient[];
  /**
   * 手术工作站模式：仅手术项目类型；执行写走手术站旁路 API。
   * 普通护士站勿传。
   */
  surgeryWorkstationMode?: boolean;
  /**
   * 麻醉工作站模式：列表强制 anesthesiaApplyOnly；写仍走护士站执行 API。
   * 普通护士站勿传。
   */
  anesthesiaWorkstationMode?: boolean;
}

defineOptions({
  name: 'InpatientNurseStationOrderExecuteModule',
});

const props = withDefaults(defineProps<Props>(), {
  patients: () => [],
  surgeryWorkstationMode: false,
  anesthesiaWorkstationMode: false,
});

/** 取消执行写路径默认原因（与门诊护士站一致，前端不弹窗收集） */
const DEFAULT_CANCEL_STATUS_REASON = '护士站取消执行';

/** 手术站取消执行默认原因（后端会再退回草稿，对称一键校对并执行） */
const DEFAULT_SURGERY_CANCEL_STATUS_REASON = '手术工作站取消执行';
/** 取消不执行写路径默认原因（不弹窗收集） */
const DEFAULT_CANCEL_SKIP_STATUS_REASON = '护士站取消不执行';
/**
 * 取消执行单批 procedureId 上限（对齐后端 ORDER_CANCEL_EXECUTE_BATCH_MAX）。
 * 胰岛素泵入等「每小时一次」跨多日可达数百点，前端自动拆批提交。
 */
const CANCEL_EXECUTE_BATCH_MAX = 50;
/** ≤50：页面普通 loading；>50：走百分比进度弹窗，不再叠普通 loading */
const cancelExecuteWriting = ref(false);
const {
  activeIndex: cancelExecuteProgressActiveIndex,
  countCurrent: cancelExecuteProgressCountCurrent,
  countLabelText: cancelExecuteProgressCountLabelText,
  countTotal: cancelExecuteProgressCountTotal,
  detail: cancelExecuteProgressDetail,
  progress: cancelExecuteProgress,
  steps: cancelExecuteProgressSteps,
  title: cancelExecuteProgressTitle,
  visible: cancelExecuteProgressVisible,
} = useInsuranceProgressDialog();

/** 项目类型多选选项（value=code，label 仅展示） */
const projectTypeOptions: Array<{ label: string; value: NurseStationOrderExecuteProjectType }> = [
  { label: '西药', value: 'west' },
  { label: '中药', value: 'tcm' },
  { label: '检验', value: 'lab' },
  { label: '检查', value: 'exam' },
  { label: '治疗', value: 'treatment' },
  { label: '手术', value: 'surgery' },
  { label: '嘱托', value: 'entrust' },
];

const listPanelContext = inject(nurseStationPatientListPanelContextKey, null);

const statusTabs: Array<{ label: string; value: ExecuteTab }> = [
  { label: '待执行', value: 'pending' },
  { label: '已执行', value: 'executed' },
  { label: '不执行', value: 'skipped' },
  { label: '取消执行', value: 'cancelled' },
];

const activeStatus = ref<ExecuteTab>('pending');
/** 项目类型多选；默认不选（空选=不过滤）；手术站锁定「手术」 */
const selectedProjectTypes = ref<NurseStationOrderExecuteProjectType[]>(
  props.surgeryWorkstationMode === true ? ['surgery'] : [],
);
/** 手术站/麻醉站隐藏项目类型工具条 */
const hideProjectTypeFilter = computed(
  () => props.surgeryWorkstationMode === true || props.anesthesiaWorkstationMode === true,
);
/** 手术站：隐藏长临/截止时间等筛选行，查询上移主工具栏；行内挂手术划价。 */
const surgeryToolbarSimplified = computed(() => props.surgeryWorkstationMode === true);
const activeTimeType = ref<TimeTypeFilter>('all');

/** 仅手术站行内补费划价；麻醉站改为直接划价（InpatientBilling），与父项无关 */
const surgeryPricingEnabled = computed(() => props.surgeryWorkstationMode === true);
const surgeryPatientsRef = computed(() => props.patients);
/** reactive 包一层，模板内嵌套 ref 可直接解包（含 v-model） */
const surgeryPricing = reactive(
  useSurgeryOrderExecutePricing({
    enabled: surgeryPricingEnabled,
    patients: surgeryPatientsRef,
    workstationKind: computed(() => 'surgery' as const),
  }),
);

/**
 * 手术站表格 remount 键：列表刷新后配合 default-expand-all 默认展开划价子行
 *（Element Plus expand-row-keys 非响应，故用 remount；展开箭头用 CSS 隐藏）。
 */
const surgeryTableExpandKey = ref(0);
/** 列表拉取 loading（可并行 west/tcm 两次请求） */
const listFetching = ref(false);
/** 槽位勾选态（按 slotKey 存，避免每次勾选克隆 Set 触发整表重渲染） */
const slotSelectionByKey = ref<Record<string, boolean>>({});
/** 右键改时覆盖：按 slotKey 存待执行 HH:mm（仅改时分，日期跟计划日） */
const slotAdjustHHmmByKey = ref<Record<string, string>>({});
/** 就地改时编辑态：按 slotKey 标记正在编辑的槽位 */
const slotTimeEditingByKey = ref<Record<string, boolean>>({});
/**
 * 就地改时草稿 HH:mm（面板滚动中的临时值）。
 * 仅面板关闭确认后才校验写入 slotAdjustHHmmByKey，避免选时过程被校验打断。
 */
const slotTimeDraftHHmmByKey = ref<Record<string, string>>({});
/** 就地 TimePicker 实例（用于「修改时间」后自动展开面板） */
const slotTimePickerInstByKey = new Map<string, { handleOpen?: () => void }>();
/**
 * 多日时点展开态（按医嘱行 id）；未记录视为折叠。
 * 默认折叠，避免长期医嘱时间列过长。
 */
const scheduleExpandedByRowId = ref<Record<string, boolean>>({});
const ordersByEncounterId = ref<Map<string, NurseStationOrderExecuteTableRow[]>>(new Map());
const executeDeadline = ref(dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss'));
/** 日历点选日期时默认落到当日 23:59:59（避免 Element Plus 默认 00:00:00 漏掉当天频次点）。 */
const executeDeadlineDefaultTime = new Date(2000, 0, 1, 23, 59, 59);

/**
 * 截止时间变更：禁止空值；若落到当日 00:00:00 则抬到 23:59:59（截止语义=覆盖该自然日）。
 */
function onExecuteDeadlineChange(value: string | null | undefined) {
  const raw = String(value ?? '').trim();
  if (!raw) {
    executeDeadline.value = dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss');
    return;
  }
  const parsed = dayjs(raw);
  if (!parsed.isValid()) {
    executeDeadline.value = dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss');
    return;
  }
  if (parsed.hour() === 0 && parsed.minute() === 0 && parsed.second() === 0) {
    executeDeadline.value = parsed.endOf('day').format('YYYY-MM-DD HH:mm:ss');
  }
}

/** 槽位右键菜单（跟随鼠标定位） */
const slotContextMenuVisible = ref(false);
const slotContextMenuX = ref(0);
const slotContextMenuY = ref(0);
const slotContextMenuSlot = ref<null | NurseStationOrderExecutePlanSlot>(null);
/** 右键所在医嘱（「当前医嘱已选」操作作用域） */
const slotContextMenuRow = ref<null | NurseStationOrderExecuteTableRow>(null);
/** 是否点在具体时点 Checkbox 上打开（决定是否显示单槽操作项） */
const slotContextMenuFromSlot = ref(false);
/** 右键打开节流：避免连点反复弹菜单 */
const SLOT_CONTEXT_MENU_THROTTLE_MS = 300;
let slotContextMenuOpenAt = 0;

/**
 * 执行写 HTTP：手术站走旁路 API，护士站走原接口。
 * 与下方按槽位集合执行的 runExecuteOrders 区分命名，避免同名覆盖。
 *
 * @param body 执行请求
 */
async function requestExecuteOrdersHttp(
  body: Parameters<typeof httpExecuteNurseStationOrders>[0],
) {
  if (props.surgeryWorkstationMode === true) {
    return httpExecuteSurgeryWorkstationOrders(body);
  }
  return httpExecuteNurseStationOrders(body);
}

const executeRequest = useRequest(requestExecuteOrdersHttp, {
  manual: true,
  refreshOnStale: () => loadExecuteList(),
});
const skipRequest = useRequest(httpSkipNurseStationOrderSlots, {
  manual: true,
  refreshOnStale: () => loadExecuteList(),
});
const cancelSkippedRequest = useRequest(httpCancelSkippedNurseStationOrderSlots, {
  manual: true,
  refreshOnStale: () => loadExecuteList(),
});

const encounterIds = computed(() =>
  props.patients.map((p) => String(p.id).trim()).filter((id) => id.length > 0),
);

/**
 * 稳定就诊集合键：左侧静默轮询只改「校/执」时 props 会换新数组，
 * 若直接 watch encounterIds 数组引用会误触发整表重拉并清空勾选。
 */
const encounterIdsKey = computed(() => encounterIds.value.join('\0'));

/** 就诊 id → 住院账户 id（来自左侧患者队列） */
const accountIdByEncounterId = computed(() => {
  const map = new Map<string, string>();
  for (const patient of props.patients) {
    const encounterId = String(patient.id).trim();
    const accountId = preserveApiIdForRequest(patient.accountId);
    if (encounterId && accountId) {
      map.set(encounterId, accountId);
    }
  }
  return map;
});

/** 选中患者中是否存在出院结算轨（提示条用；勿据此全局关掉时点勾选） */
const hasEncounterClinicalOrderBlocked = computed(() =>
  props.patients.some((p) => isEncounterClinicalOrderMutationBlocked(p.statusEnum)),
);

/** 选中患者中是否存在可操作就诊（未进出院结算轨） */
const hasOperableSelectedPatient = computed(() =>
  props.patients.some((p) => !isEncounterClinicalOrderMutationBlocked(p.statusEnum)),
);

/** 当前 Tab 是否属于可勾选时点的状态（不含就诊门禁） */
const slotSelectionTabEnabled = computed(
  () =>
    activeStatus.value === 'pending' ||
    activeStatus.value === 'cancelled' ||
    activeStatus.value === 'executed' ||
    activeStatus.value === 'skipped',
);

/** 待执行 / 取消执行 Tab：批量正向执行（至少一名可操作患者） */
const executeActionsEnabled = computed(
  () =>
    hasOperableSelectedPatient.value &&
    (activeStatus.value === 'pending' || activeStatus.value === 'cancelled'),
);

/** 待执行 Tab：批量不执行 */
const skipActionsEnabled = computed(
  () => hasOperableSelectedPatient.value && activeStatus.value === 'pending',
);

/** 已执行 Tab：批量取消执行 */
const cancelActionsEnabled = computed(
  () => hasOperableSelectedPatient.value && activeStatus.value === 'executed',
);

/** 不执行 Tab：批量取消不执行（回待执行） */
const cancelSkippedActionsEnabled = computed(
  () => hasOperableSelectedPatient.value && activeStatus.value === 'skipped',
);

/** 工具栏全选时点开关：当前 Tab 可勾选且存在可操作患者 */
const slotSelectionEnabled = computed(
  () => slotSelectionTabEnabled.value && hasOperableSelectedPatient.value,
);

/** 单个患者卡片是否允许勾选时点（门禁患者只读，不影响其他人） */
function isCardSlotSelectionEnabled(patient: NurseStationModulePatient): boolean {
  return (
    slotSelectionTabEnabled.value &&
    !isEncounterClinicalOrderMutationBlocked(patient.statusEnum)
  );
}

const visibleCards = computed<ExecutePatientCard[]>(() => {
  const index = ordersByEncounterId.value;
  return props.patients.map((patient) => {
    const encounterId = String(patient.id).trim();
    const orders = [...(index.get(encounterId) ?? [])];
    return { patient, orders };
  });
});

const cardCountText = computed(() => `${visibleCards.value.length}位患者`);
const expandedPatientIds = ref<string[]>([]);

/** 时间列标题：待执行/不执行/取消=计划时间；已执行=执行时间 */
const scheduleColumnLabel = computed(() => resolveExecuteScheduleColumnLabel(activeStatus.value));

/** 当前状态 Tab 文案（待执行/已执行…），用于患者行医嘱数量标签 */
const activeStatusLabel = computed(
  () => statusTabs.find((item) => item.value === activeStatus.value)?.label ?? '待执行',
);

/**
 * 当前 Tab 下「有时点」的医嘱条数。
 * 待执行：无计划时点的行视为当前截止范围内已执行完，不计入待执行医嘱。
 */
function countOrdersWithPlanSlotsOnCard(card: ExecutePatientCard): number {
  let count = 0;
  for (const row of card.orders) {
    if (hasExecuteRowPlanSlots(row)) {
      count += 1;
    }
  }
  return count;
}

/** 单个患者卡片的计划时间点合计 */
function countPlanSlotsOnCard(card: ExecutePatientCard): number {
  let count = 0;
  for (const row of card.orders) {
    for (const schedule of row.planSchedules ?? []) {
      count += schedule.slots?.length ?? 0;
    }
  }
  return count;
}

/** 当前 Tab 下全部可勾选槽位（用于全选）；门禁患者不参与 */
const allVisiblePlanSlots = computed(() => {
  const slots: NurseStationOrderExecutePlanSlot[] = [];
  for (const card of visibleCards.value) {
    if (!isCardSlotSelectionEnabled(card.patient)) continue;
    for (const row of card.orders) {
      for (const schedule of row.planSchedules) {
        slots.push(...schedule.slots);
      }
    }
  }
  return slots;
});

/** 已勾选槽位数（供全选态与批量写路径复用） */
const selectedSlotCount = computed(() => {
  let count = 0;
  const selection = slotSelectionByKey.value;
  for (const key in selection) {
    if (selection[key]) {
      count += 1;
    }
  }
  return count;
});

/** 全选开关：当前 Tab 下可操作槽位已全部勾选 */
const selectedAll = computed(() => {
  const total = allVisiblePlanSlots.value.length;
  return total > 0 && selectedSlotCount.value === total;
});

/** 写路径过滤用：已勾选 slotKey 集合 */
function buildSelectedSlotKeySet(): Set<string> {
  const keys = new Set<string>();
  const selection = slotSelectionByKey.value;
  for (const key in selection) {
    if (selection[key]) {
      keys.add(key);
    }
  }
  return keys;
}

/** 清空槽位勾选、改时覆盖、就地编辑态与时点折叠展开态 */
function clearSlotSelection() {
  slotSelectionByKey.value = {};
  slotAdjustHHmmByKey.value = {};
  slotTimeEditingByKey.value = {};
  slotTimeDraftHHmmByKey.value = {};
  slotTimePickerInstByKey.clear();
  scheduleExpandedByRowId.value = {};
}

/** 勾选当前 Tab 下全部可操作时点 */
function selectAllVisiblePlanSlots() {
  if (!slotSelectionEnabled.value) {
    clearSlotSelection();
    return;
  }
  const next: Record<string, boolean> = {};
  for (const slot of allVisiblePlanSlots.value) {
    next[slot.slotKey] = true;
  }
  slotSelectionByKey.value = next;
}

/** 全选开关：选中或清空当前列表全部可操作时点 */
function handleSelectedAllChange(on: boolean) {
  if (!on) {
    clearSlotSelection();
    return;
  }
  selectAllVisiblePlanSlots();
}

/**
 * 患者集合变化时的折叠策略：
 * - 已展开的保持展开，已折叠的不强制再展开；
 * - 单增一名患者时默认展开新人；
 * - 批量全选（一次新增多人）时新人保持折叠，避免一次挂载多张大表导致时点勾选渲染异常。
 */
watch(
  visibleCards,
  (cards, prevCards) => {
    const nextIds = cards.map((item) => item.patient.id);
    const prevList = prevCards ?? [];
    const prevIdSet = new Set(prevList.map((item) => item.patient.id));
    const prevExpanded = new Set(expandedPatientIds.value);
    if (prevList.length === 0) {
      // 首屏：多人时只展开第一人
      expandedPatientIds.value = nextIds.length > 1 ? nextIds.slice(0, 1) : [...nextIds];
      return;
    }
    const kept = nextIds.filter((id) => prevExpanded.has(id));
    const newlyAdded = nextIds.filter((id) => !prevIdSet.has(id));
    const expandNew = newlyAdded.length === 1 ? newlyAdded : [];
    expandedPatientIds.value = [...kept, ...expandNew];
  },
  { immediate: true },
);

watch(
  [encounterIdsKey, activeStatus, selectedProjectTypes, activeTimeType, executeDeadline],
  () => {
    void loadExecuteList();
  },
  { immediate: true },
);

/** 主文案：优先医嘱名称摘要 */
function executeOrderDisplayedContent(item: NurseStationOrderExecuteTableRow): string {
  const c = item.content?.trim();
  if (c && c.length > 0) return item.content;
  return item.typeLabel;
}

/**
 * 状态列展示文案。
 * 待执行 Tab：照常显示待执行/已执行/待校对/停嘱；
 * 已执行/不执行/取消执行：仅停嘱显示，其余显示 —（列表逻辑不变，只藏状态标签）。
 * 手术站合并四态仍用行上 statusDisplay 驱动操作。
 */
function resolveStatusColumnDisplay(row: NurseStationOrderExecuteTableRow): string {
  if (surgeryToolbarSimplified.value) {
    return String(row.statusDisplay ?? '').trim() || '—';
  }
  if (
    activeStatus.value === 'executed' ||
    activeStatus.value === 'skipped' ||
    activeStatus.value === 'cancelled'
  ) {
    if (row.halted === true) {
      return String(row.statusDisplay ?? '').trim() || '已停嘱';
    }
    return '—';
  }
  return String(row.statusDisplay ?? '').trim() || '—';
}

/** 执行状态 Tag 颜色（待执行主色；已停嘱仍用危险色） */
function getExecuteStatusTagType(
  row: NurseStationOrderExecuteTableRow,
): 'danger' | 'info' | 'primary' | 'success' | 'warning' {
  if (row.halted) return 'danger';
  const statusText = resolveStatusColumnDisplay(row);
  if (statusText === '待执行') return 'primary';
  if (statusText === '已执行') return 'success';
  if (statusText === '不执行') return 'info';
  if (statusText === '取消执行') return 'warning';
  return 'info';
}

/**
 * 行底色：停嘱优先浅红；待执行淡蓝（与待执行主色同源 light-9）。
 */
function resolveExecuteRowClassName({
  row,
}: {
  row: NurseStationOrderExecuteTableRow;
}): 'order-execute-row--halted' | 'order-execute-row--pending' | '' {
  if (row.halted) {
    return 'order-execute-row--halted';
  }
  if (row.statusDisplay === '待执行') {
    return 'order-execute-row--pending';
  }
  return '';
}

/** 是否药嘱行（绑定项下沉到用法频次下方） */
function isExecuteMedicineOrder(row: NurseStationOrderExecuteTableRow): boolean {
  return row.orderType === 'MED_REQUEST';
}

/** 待执行 Tab 允许护士手改绑定项数量 */
const bindQuantityEditable = computed(() => executeActionsEnabled.value);

/** 回写绑定项数量到列表行（执行写路径会原样携带 bindItems） */
function updateBindItemQuantity(
  encounterId: string,
  row: NurseStationOrderExecuteTableRow,
  bindIndex: number,
  value: number | undefined,
) {
  // 就诊键与列表索引同源（优先行上 encounterId，避免 patient.id 形态不一致导致静默失败）
  const encounterKey = String(row.encounterId ?? '').trim() || String(encounterId ?? '').trim();
  const rows = ordersByEncounterId.value.get(encounterKey);
  if (!rows) return;
  const rowIndex = rows.findIndex((item) => item.id === row.id);
  if (rowIndex === -1) return;
  const currentRow = rows[rowIndex];
  const bindItems = currentRow?.bindItems;
  if (!bindItems?.[bindIndex]) return;
  // 允许 0：本趟不带出该绑定项；清空输入按 0 处理
  const nextValue =
    value === null || value === undefined || Number.isNaN(value)
      ? 0
      : Math.max(0, Math.floor(value));
  // 不可变替换 bindItems，保证 ElTable 行与受控 InputNumber 同步刷新
  const nextBindItems = bindItems.map((bind, index) => {
    if (index !== bindIndex) {
      return bind;
    }
    return {
      ...bind,
      quantityNumerator: nextValue,
      // 手改按整数次/个计，分母归一，避免模板分数口径干扰写路径
      quantityDenominator: 1,
    };
  });
  rows[rowIndex] = {
    ...currentRow,
    bindItems: nextBindItems,
  };
  ordersByEncounterId.value = new Map(ordersByEncounterId.value);
  // 长期医嘱：手改带出量写入本地记忆，下次加载/执行仍回显该数量
  if (
    String(row.therapyTypeCode ?? '')
      .trim()
      .toUpperCase() === 'LONG_TERM'
  ) {
    const updatedBind = nextBindItems[bindIndex];
    if (updatedBind) {
      writeLongTermBindQtyMemory(row.orderId, updatedBind, nextValue);
    }
  }
}

/** 切换槽位勾选（按 key 原地更新，仅刷新对应勾选框） */
function toggleSlotSelection(slot: NurseStationOrderExecutePlanSlot, checked: boolean) {
  if (checked) {
    slotSelectionByKey.value[slot.slotKey] = true;
    return;
  }
  delete slotSelectionByKey.value[slot.slotKey];
}

/** 解析槽位当前展示/改时用的 HH:mm（右键覆盖 > 标签时刻 > 建议实际 > 计划） */
function resolveSlotCurrentHHmm(slot: NurseStationOrderExecutePlanSlot): string {
  const override = String(slotAdjustHHmmByKey.value[slot.slotKey] ?? '').trim();
  if (override) {
    return override;
  }
  // timeLabel 可能带操作人名，取首段 HH:mm
  const fromLabel = String(slot.timeLabel ?? '')
    .trim()
    .split(/\s+/)[0];
  if (fromLabel && /^\d{1,2}:\d{2}$/.test(fromLabel)) {
    return fromLabel.length === 4 ? `0${fromLabel}` : fromLabel;
  }
  const fromDefault = String(slot.defaultActualTime ?? '').trim();
  if (fromDefault) {
    const parsed = dayjs(fromDefault);
    if (parsed.isValid()) {
      return parsed.format('HH:mm');
    }
  }
  const fromPlan = dayjs(slot.planTime);
  return fromPlan.isValid() ? fromPlan.format('HH:mm') : '08:00';
}

/** checkbox 文案：有右键改时时显示新时分，否则用列表 timeLabel */
function resolveSlotCheckboxLabel(slot: NurseStationOrderExecutePlanSlot): string {
  const override = String(slotAdjustHHmmByKey.value[slot.slotKey] ?? '').trim();
  if (!override) {
    return slot.timeLabel;
  }
  const operator = String(slot.operatorName ?? '').trim();
  return operator ? `${override} ${operator}` : override;
}

/** MM-DD → M.D（折叠摘要用，如 08-04 → 8.4） */
function formatScheduleDateShort(mmDd: string): string {
  const [monthPart, dayPart] = String(mmDd ?? '')
    .trim()
    .split('-');
  const month = Number(monthPart);
  const day = Number(dayPart);
  if (!Number.isFinite(month) || !Number.isFinite(day)) {
    return String(mmDd ?? '').trim();
  }
  return `${month}.${day}`;
}

/** 多日时点折叠摘要：首日-末日，如 8.4-8.6 */
function resolveScheduleDateRangeText(schedules: NurseStationOrderExecutePlanSchedule[]): string {
  if (schedules.length === 0) {
    return '';
  }
  const first = formatScheduleDateShort(schedules[0]!.date);
  if (schedules.length === 1) {
    return first;
  }
  const last = formatScheduleDateShort(schedules[schedules.length - 1]!.date);
  return `${first}-${last}`;
}

/** 是否可折叠时点（跨日才折叠；单日直接展示） */
function canCollapseRowSchedules(row: NurseStationOrderExecuteTableRow): boolean {
  return (row.planSchedules?.length ?? 0) > 1;
}

/** 该行时点是否已展开（默认折叠） */
function isScheduleExpanded(rowId: string): boolean {
  return !!scheduleExpandedByRowId.value[rowId];
}

/** 切换医嘱行时点折叠/展开 */
function toggleScheduleExpanded(rowId: string) {
  const next = { ...scheduleExpandedByRowId.value };
  if (next[rowId]) {
    delete next[rowId];
  } else {
    next[rowId] = true;
  }
  scheduleExpandedByRowId.value = next;
}

/** 关闭医嘱行/时点右键菜单 */
function closeSlotContextMenu() {
  slotContextMenuVisible.value = false;
  slotContextMenuSlot.value = null;
  slotContextMenuRow.value = null;
  slotContextMenuFromSlot.value = false;
}

const hiddenNursePrintDocTypeSet = new Set<string>(PRINT_CENTER_HIDDEN_DOC_TYPES);

/** 当前右键行可打的打印类型（贴签 / 检查/检验/治疗申请单；院点隐藏的单据不出现） */
const contextMenuRowPrintDocType = computed(() => {
  const row = slotContextMenuRow.value;
  if (!row) {
    return null;
  }
  const docType = resolveExecuteRowPrintDocType(row);
  if (!docType) {
    return null;
  }
  if (hiddenNursePrintDocTypeSet.has(docType)) {
    return null;
  }
  return docType;
});

/** 右键行是否可打采血贴（检验 categoryEnum=22，排除合管派生采血费） */
const contextMenuCanPrintSpecimenBarcode = computed(() => {
  const row = slotContextMenuRow.value;
  if (!row || row.orderType !== 'SERVICE_REQUEST') {
    return false;
  }
  if (String(row.categoryEnum ?? '').trim() !== SERVICE_CATEGORY_PROOF) {
    return false;
  }
  // 采血费只计费，右键不提供采血贴（按目录 bus_no）
  if (isBloodCollectionFeePrintItem(row.catalogBusNo)) {
    return false;
  }
  return true;
});

/** 右键打印菜单文案 */
const contextMenuRowPrintLabel = computed(() => {
  const docType = contextMenuRowPrintDocType.value;
  if (docType === 'infusion_label') {
    return '打印输液贴';
  }
  if (docType === 'oral_med_label') {
    return '打印口服药贴';
  }
  if (docType === 'exam_apply') {
    return '打印检查单';
  }
  if (docType === 'lab_apply') {
    return '打印检验单';
  }
  if (docType === 'treatment_apply') {
    return '打印治疗申请单';
  }
  return '';
});

/** 定位并打开右键菜单（共用坐标与节流） */
function positionAndShowContextMenu(event: MouseEvent) {
  const now = Date.now();
  if (now - slotContextMenuOpenAt < SLOT_CONTEXT_MENU_THROTTLE_MS) {
    return false;
  }
  slotContextMenuOpenAt = now;
  const menuWidth = 200;
  const menuHeight = 320;
  const pad = 8;
  const maxX = window.innerWidth - menuWidth - pad;
  const maxY = window.innerHeight - menuHeight - pad;
  slotContextMenuX.value = Math.max(pad, Math.min(event.clientX, maxX));
  slotContextMenuY.value = Math.max(pad, Math.min(event.clientY, maxY));
  slotContextMenuVisible.value = true;
  return true;
}

/** 打开时点右键菜单（点在计划时点 Checkbox 上；含单槽执行/改时） */
function openSlotContextMenu(
  event: MouseEvent,
  slot: NurseStationOrderExecutePlanSlot,
  row: NurseStationOrderExecuteTableRow,
) {
  event.preventDefault();
  event.stopPropagation();
  // 就地改时中的时点不弹菜单
  if (slotTimeEditingByKey.value[slot.slotKey]) {
    return;
  }
  if (!positionAndShowContextMenu(event)) {
    return;
  }
  slotContextMenuFromSlot.value = true;
  slotContextMenuSlot.value = slot;
  slotContextMenuRow.value = row;
}

/** 打开医嘱行右键菜单（非整点；不展示单槽「修改时间/执行/不执行/取消执行」） */
function openRowContextMenu(event: MouseEvent, row: NurseStationOrderExecuteTableRow) {
  event.preventDefault();
  event.stopPropagation();
  const target = event.target;
  // 点在时点 Checkbox：由槽位菜单处理，避免行菜单抢先
  if (target instanceof Element && target.closest('.el-checkbox')) {
    return;
  }
  // 就地改时 TimePicker 上不弹行菜单
  if (
    target instanceof Element &&
    target.closest('.execute-slot-time-edit-wrap, .el-time-panel, .el-picker__popper')
  ) {
    return;
  }
  if (!positionAndShowContextMenu(event)) {
    return;
  }
  slotContextMenuFromSlot.value = false;
  slotContextMenuSlot.value = null;
  slotContextMenuRow.value = row;
}

/** 收集「当前医嘱」内已勾选的计划时点 */
function collectSelectedSlotKeysOnRow(row: NurseStationOrderExecuteTableRow): Set<string> {
  const selected = buildSelectedSlotKeySet();
  const keys = new Set<string>();
  for (const schedule of row.planSchedules) {
    for (const slot of schedule.slots) {
      if (selected.has(slot.slotKey)) {
        keys.add(slot.slotKey);
      }
    }
  }
  return keys;
}

/** 收集「当前医嘱」内已勾选的槽位对象 */
function collectSelectedSlotsOnRow(
  row: NurseStationOrderExecuteTableRow,
): NurseStationOrderExecutePlanSlot[] {
  const selected = buildSelectedSlotKeySet();
  const slots: NurseStationOrderExecutePlanSlot[] = [];
  for (const schedule of row.planSchedules) {
    for (const slot of schedule.slots) {
      if (selected.has(slot.slotKey)) {
        slots.push(slot);
      }
    }
  }
  return slots;
}

/** 收集当前 Tab 下全部已勾选槽位（跨患者） */
function collectSelectedSlots(): NurseStationOrderExecutePlanSlot[] {
  const selected = buildSelectedSlotKeySet();
  if (selected.size === 0) {
    return [];
  }
  const slots: NurseStationOrderExecutePlanSlot[] = [];
  for (const slot of allVisiblePlanSlots.value) {
    if (selected.has(slot.slotKey)) {
      slots.push(slot);
    }
  }
  return slots;
}

/** 规范化 HH:mm；无效则返回空串 */
function normalizeSlotHHmm(raw: string): string {
  const hhmm = String(raw ?? '').trim();
  if (!/^\d{1,2}:\d{2}$/.test(hhmm)) {
    return '';
  }
  const parsed = dayjs(`2000-01-01 ${hhmm}`);
  return parsed.isValid() ? parsed.format('HH:mm') : '';
}

/** 写入单槽改时覆盖 */
function applySlotAdjustHHmm(slotKey: string, hhmm: string) {
  const normalized = normalizeSlotHHmm(hhmm);
  if (!normalized) {
    return;
  }
  slotAdjustHHmmByKey.value = {
    ...slotAdjustHHmmByKey.value,
    [slotKey]: normalized,
  };
}

/** 按 encounterId 找模块患者（取入院/出院时间窗） */
function findModulePatientByEncounterId(
  encounterId: string,
): NurseStationModulePatient | undefined {
  const id = String(encounterId ?? '').trim();
  if (!id) {
    return undefined;
  }
  return props.patients.find((p) => String(p.id).trim() === id);
}

/** 按 slotKey 反查所属医嘱行 */
function findExecuteRowBySlotKey(slotKey: string): NurseStationOrderExecuteTableRow | undefined {
  const key = String(slotKey ?? '').trim();
  if (!key) {
    return undefined;
  }
  for (const rows of ordersByEncounterId.value.values()) {
    for (const row of rows) {
      for (const schedule of row.planSchedules) {
        if (schedule.slots.some((slot) => slot.slotKey === key)) {
          return row;
        }
      }
    }
  }
  return undefined;
}

/**
 * 校验单槽改时后的实际时刻是否落在入院~出院、开立~停嘱窗内。
 * @returns 违规文案；通过返回 null
 */
function validateSlotAdjustAgainstEncounterBounds(
  slot: NurseStationOrderExecutePlanSlot,
  hhmm: string,
): null | string {
  const row = findExecuteRowBySlotKey(slot.slotKey) ?? slotContextMenuRow.value;
  const patient = row ? findModulePatientByEncounterId(String(row.encounterId ?? '')) : undefined;
  const actualTime = resolveExecuteActualTime(slot.planTime, hhmm, slot.defaultActualTime);
  return validateNurseExecuteActualTimeBounds(
    actualTime,
    patient?.admissionAt ?? patient?.inWardAt,
    patient?.dischargeAt,
    row?.reqOpenedTime,
    row?.stopTime,
  );
}

/** 清除指定槽位的就地改时草稿 */
function clearSlotTimeDraft(slotKey: string) {
  if (!slotTimeDraftHHmmByKey.value[slotKey]) {
    return;
  }
  const next = { ...slotTimeDraftHHmmByKey.value };
  delete next[slotKey];
  slotTimeDraftHHmmByKey.value = next;
}

/** 结束指定槽位的就地改时（同时丢弃未确认草稿） */
function endSlotTimeEditing(slotKey: string) {
  clearSlotTimeDraft(slotKey);
  if (!slotTimeEditingByKey.value[slotKey]) {
    return;
  }
  const next = { ...slotTimeEditingByKey.value };
  delete next[slotKey];
  slotTimeEditingByKey.value = next;
}

/** 结束全部就地改时（Esc 等：不落库草稿） */
function clearSlotTimeEditing() {
  slotTimeEditingByKey.value = {};
  slotTimeDraftHHmmByKey.value = {};
}

/** 指定槽位进入就地改时（无弹窗）；草稿初始化为当前展示时分 */
function enterSlotTimeEditing(slots: NurseStationOrderExecutePlanSlot[]) {
  if (slots.length === 0) {
    return;
  }
  const editing: Record<string, boolean> = { ...slotTimeEditingByKey.value };
  const adjustNext = { ...slotAdjustHHmmByKey.value };
  const draftNext = { ...slotTimeDraftHHmmByKey.value };
  for (const slot of slots) {
    editing[slot.slotKey] = true;
    const current = resolveSlotCurrentHHmm(slot);
    if (!adjustNext[slot.slotKey]) {
      adjustNext[slot.slotKey] = current;
    }
    draftNext[slot.slotKey] = adjustNext[slot.slotKey] ?? current;
  }
  slotAdjustHHmmByKey.value = adjustNext;
  slotTimeDraftHHmmByKey.value = draftNext;
  slotTimeEditingByKey.value = editing;
}

/** 就地编辑中的展示时分：优先草稿，否则已确认/当前值 */
function resolveSlotEditDisplayHHmm(slot: NurseStationOrderExecutePlanSlot): string {
  const draft = String(slotTimeDraftHHmmByKey.value[slot.slotKey] ?? '').trim();
  if (draft) {
    return draft;
  }
  return resolveSlotCurrentHHmm(slot);
}

/** 绑定就地 TimePicker 实例（卸载时清理） */
function bindSlotTimePickerRef(slotKey: string, el: unknown) {
  if (el) {
    slotTimePickerInstByKey.set(slotKey, el as { handleOpen?: () => void });
    return;
  }
  slotTimePickerInstByKey.delete(slotKey);
}

/** 弹窗选择统一改时 HH:mm（日期仍跟各点计划日） */
async function promptBatchExecuteHHmm(slotCount: number): Promise<null | string> {
  let picked = dayjs().format('HH:mm');
  try {
    await ElMessageBox({
      title: '批量修改执行时间',
      message: h({
        setup() {
          const value = ref(picked);
          return () =>
            h('div', { class: 'execute-batch-time-prompt' }, [
              h(
                'p',
                { style: 'margin: 0 0 12px; color: var(--el-text-color-regular)' },
                `已选 ${slotCount} 个计划点，将统一改为以下时分（日期仍跟各点计划日）。`,
              ),
              h(ElTimePicker, {
                modelValue: value.value,
                'onUpdate:modelValue': (v: unknown) => {
                  const next = String(v ?? '').trim();
                  value.value = next;
                  picked = next;
                },
                format: 'HH:mm',
                valueFormat: 'HH:mm',
                clearable: false,
                teleported: true,
                style: 'width: 100%',
              }),
            ]);
        },
      }),
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      distinguishCancelAndClose: true,
    });
    return normalizeSlotHHmm(picked) || null;
  } catch {
    return null;
  }
}

/**
 * 将同一 HH:mm 写入多个槽位改时覆盖（逐槽校验入院~出院、开立~停嘱）。
 * @returns applied 成功数；skipped 未通过数；skipReasons 逐条原因
 */
function applyBatchSlotAdjustHHmm(
  slots: NurseStationOrderExecutePlanSlot[],
  hhmm: string,
): { applied: number; skipReasons: BatchAdjustSkipReason[]; skipped: number } {
  const normalized = normalizeSlotHHmm(hhmm);
  if (!normalized || slots.length === 0) {
    return { applied: 0, skipped: slots.length, skipReasons: [] };
  }
  clearSlotTimeEditing();
  const adjustNext = { ...slotAdjustHHmmByKey.value };
  let applied = 0;
  const skipReasons: BatchAdjustSkipReason[] = [];
  // 跨患者时窗不同：逐槽校验，通过的写入覆盖
  for (const slot of slots) {
    const boundErr = validateSlotAdjustAgainstEncounterBounds(slot, normalized);
    if (boundErr) {
      skipReasons.push(formatSlotAdjustSkipReason(slot, normalized, boundErr));
      continue;
    }
    adjustNext[slot.slotKey] = normalized;
    applied += 1;
  }
  slotAdjustHHmmByKey.value = adjustNext;
  return { applied, skipped: skipReasons.length, skipReasons };
}

/**
 * 组装单槽跳过原因（弹窗分行展示用）。
 */
function formatSlotAdjustSkipReason(
  slot: NurseStationOrderExecutePlanSlot,
  hhmm: string,
  reason: string,
): BatchAdjustSkipReason {
  const row = findExecuteRowBySlotKey(slot.slotKey);
  const patient = row ? findModulePatientByEncounterId(String(row.encounterId ?? '')) : undefined;
  const patientLabel = patient
    ? `${patient.bedNo || '-'}床 ${patient.name || ''}`.trim()
    : '未知患者';
  const orderLabel = String(row?.content ?? '').trim() || '医嘱';
  const planLabel = String(slot.planTime ?? '').trim() || '-';
  const actualLabel =
    resolveExecuteActualTime(slot.planTime, hhmm, slot.defaultActualTime) || `${hhmm}`;
  return {
    patientLabel,
    orderLabel,
    planLabel,
    actualLabel,
    reason,
  };
}

/** 反馈批量改时结果（有跳过则弹窗分行列原因） */
async function notifyBatchAdjustResult(
  applied: number,
  skipped: number,
  hhmm: string,
  skipReasons: BatchAdjustSkipReason[],
) {
  if (applied > 0 && skipped === 0) {
    ElMessage.success(`已将 ${applied} 个计划点统一改为 ${hhmm}`);
    return;
  }
  if (skipReasons.length === 0) {
    ElMessage.warning(
      applied === 0
        ? '所选计划点均未通过时间校验，未修改'
        : `已将 ${applied} 个计划点改为 ${hhmm}，另有 ${skipped} 个未通过校验已跳过`,
    );
    return;
  }
  const summary =
    applied === 0
      ? `所选 ${skipped} 个计划点均未通过校验，未修改：`
      : `已将 ${applied} 个计划点改为 ${hhmm}，另有 ${skipped} 个未通过校验已跳过：`;
  const previewReasons = skipReasons.slice(0, 20);
  const moreCount = skipReasons.length - previewReasons.length;
  await ElMessageBox.alert(
    h('div', { class: 'execute-batch-adjust-result' }, [
      h(
        'p',
        {
          style:
            'margin: 0 0 10px; color: var(--el-text-color-primary); line-height: 1.5; font-weight: 500',
        },
        summary,
      ),
      h(
        'ul',
        {
          style: 'margin: 0; padding: 0; list-style: none; max-height: 360px; overflow: auto',
        },
        previewReasons.map((item, index) =>
          h(
            'li',
            {
              style:
                'margin: 0 0 10px; padding: 8px 10px; border-radius: 4px; background: var(--el-fill-color-light); line-height: 1.55; color: var(--el-text-color-regular)',
            },
            [
              h(
                'div',
                { style: 'color: var(--el-text-color-primary)' },
                `${index + 1}. ${item.patientLabel} · ${item.orderLabel}`,
              ),
              h('div', null, `计划 ${item.planLabel} → ${item.actualLabel}`),
              h('div', { style: 'color: var(--el-color-warning)' }, `原因：${item.reason}`),
            ],
          ),
        ),
      ),
      moreCount > 0
        ? h(
            'p',
            {
              style: 'margin: 0; color: var(--el-text-color-secondary); line-height: 1.5',
            },
            `…另有 ${moreCount} 条未列出`,
          )
        : null,
    ]),
    '批量修改执行时间',
    {
      type: 'warning',
      confirmButtonText: '知道了',
    },
  );
}

/** 工具栏：勾选后批量改执行时间为同一时分 */
async function handleToolbarBatchAdjustTime() {
  if (!executeActionsEnabled.value) {
    return;
  }
  const slots = collectSelectedSlots();
  if (slots.length === 0) {
    ElMessage.warning('请先勾选要改时间的计划点');
    return;
  }
  const picked = await promptBatchExecuteHHmm(slots.length);
  if (!picked) {
    return;
  }
  const { applied, skipped, skipReasons } = applyBatchSlotAdjustHHmm(slots, picked);
  await notifyBatchAdjustResult(applied, skipped, picked, skipReasons);
}

/** 右键「修改时间」：仅当前槽就地编辑，并自动展开时分面板 */
async function handleContextMenuAdjustCurrentTime() {
  if (!executeActionsEnabled.value) {
    return;
  }
  const slot = slotContextMenuSlot.value;
  closeSlotContextMenu();
  if (!slot) {
    return;
  }
  enterSlotTimeEditing([slot]);
  await nextTick();
  slotTimePickerInstByKey.get(slot.slotKey)?.handleOpen?.();
}

/** 右键「修改当前医嘱已选时间」：弹窗选同一时分写入当前医嘱已勾选点 */
async function handleContextMenuAdjustSelectedTime() {
  if (!executeActionsEnabled.value) {
    return;
  }
  const row = slotContextMenuRow.value;
  closeSlotContextMenu();
  if (!row) {
    return;
  }
  const slots = collectSelectedSlotsOnRow(row);
  if (slots.length === 0) {
    ElMessage.warning('当前医嘱没有勾选的计划时点');
    return;
  }
  const picked = await promptBatchExecuteHHmm(slots.length);
  if (!picked) {
    return;
  }
  const { applied, skipped, skipReasons } = applyBatchSlotAdjustHHmm(slots, picked);
  await notifyBatchAdjustResult(applied, skipped, picked, skipReasons);
}

/**
 * 就地 TimePicker 滚动/点选：只更新草稿，不校验、不退出编辑。
 * 校验与写入推迟到面板关闭（用户确定）时。
 */
function handleSlotInlineTimeChange(slot: NurseStationOrderExecutePlanSlot, value: null | string) {
  if (!value) {
    return;
  }
  const normalized = normalizeSlotHHmm(value);
  if (!normalized) {
    return;
  }
  slotTimeDraftHHmmByKey.value = {
    ...slotTimeDraftHHmmByKey.value,
    [slot.slotKey]: normalized,
  };
}

/**
 * 面板关闭 = 用户确定改时：用最终草稿做入院/出院/开立/停嘱校验，通过才写入。
 * EP TimePicker 关面板可能早于最终 update:modelValue，延后两拍再提交，避免「改了不生效」。
 */
function handleSlotTimePickerVisible(slot: NurseStationOrderExecutePlanSlot, open: boolean) {
  if (open) {
    return;
  }
  void nextTick(() => {
    void nextTick(() => commitSlotInlineTimeEdit(slot));
  });
}

/**
 * 确认就地改时：草稿相对已确认值有变化才校验；失败提示且不写入，成功写入后退出编辑。
 */
function commitSlotInlineTimeEdit(slot: NurseStationOrderExecutePlanSlot) {
  const draft = normalizeSlotHHmm(String(slotTimeDraftHHmmByKey.value[slot.slotKey] ?? '').trim());
  const baseline = normalizeSlotHHmm(
    String(slotAdjustHHmmByKey.value[slot.slotKey] ?? resolveSlotCurrentHHmm(slot)),
  );
  if (!draft || (baseline && draft === baseline)) {
    endSlotTimeEditing(slot.slotKey);
    return;
  }
  const boundErr = validateSlotAdjustAgainstEncounterBounds(slot, draft);
  if (boundErr) {
    ElMessage.warning(boundErr);
    endSlotTimeEditing(slot.slotKey);
    return;
  }
  applySlotAdjustHHmm(slot.slotKey, draft);
  endSlotTimeEditing(slot.slotKey);
}

/** 右键「执行」：仅当前槽 */
function handleContextMenuExecuteCurrent() {
  if (!executeActionsEnabled.value) {
    return;
  }
  const slot = slotContextMenuSlot.value;
  closeSlotContextMenu();
  if (!slot) {
    return;
  }
  void runExecuteOrders(new Set([slot.slotKey]));
}

/** 右键「不执行」：仅当前槽 */
function handleContextMenuSkipCurrent() {
  if (!skipActionsEnabled.value) {
    return;
  }
  const slot = slotContextMenuSlot.value;
  closeSlotContextMenu();
  if (!slot) {
    return;
  }
  void runSkipOrders(new Set([slot.slotKey]));
}

/** 右键「取消执行」：仅当前槽 */
function handleContextMenuCancelCurrent() {
  if (!cancelActionsEnabled.value) {
    return;
  }
  const slot = slotContextMenuSlot.value;
  closeSlotContextMenu();
  if (!slot) {
    return;
  }
  void runCancelExecute(new Set([slot.slotKey]));
}

/** 右键「取消不执行」：仅当前槽 */
function handleContextMenuCancelSkippedCurrent() {
  if (!cancelSkippedActionsEnabled.value) {
    return;
  }
  const slot = slotContextMenuSlot.value;
  closeSlotContextMenu();
  if (!slot) {
    return;
  }
  void runCancelSkipped(new Set([slot.slotKey]));
}

/** 右键「执行当前医嘱已选时点」：仅当前医嘱内已勾选时点 */
function handleContextMenuExecuteSelected() {
  if (!executeActionsEnabled.value) {
    return;
  }
  const row = slotContextMenuRow.value;
  closeSlotContextMenu();
  if (!row) {
    return;
  }
  const keys = collectSelectedSlotKeysOnRow(row);
  if (keys.size === 0) {
    ElMessage.warning('当前医嘱没有勾选的计划时点');
    return;
  }
  void runExecuteOrders(keys);
}

/** 收集当前医嘱内全部可勾选槽位 key */
function collectOperableSlotKeysOnRow(row: NurseStationOrderExecuteTableRow): string[] {
  const keys: string[] = [];
  for (const schedule of row.planSchedules) {
    for (const slot of schedule.slots) {
      keys.push(slot.slotKey);
    }
  }
  return keys;
}

/** 右键「全选当前医嘱时点」：勾选本行全部可操作计划点 */
function handleContextMenuSelectAllOnRow() {
  const row = slotContextMenuRow.value;
  closeSlotContextMenu();
  if (!row) {
    return;
  }
  const next = { ...slotSelectionByKey.value };
  for (const key of collectOperableSlotKeysOnRow(row)) {
    next[key] = true;
  }
  slotSelectionByKey.value = next;
}

/** 右键「取消全选当前医嘱时点」：清空本行勾选 */
function handleContextMenuDeselectAllOnRow() {
  const row = slotContextMenuRow.value;
  closeSlotContextMenu();
  if (!row) {
    return;
  }
  const next = { ...slotSelectionByKey.value };
  for (const key of collectOperableSlotKeysOnRow(row)) {
    delete next[key];
  }
  slotSelectionByKey.value = next;
}

/** 全局点击/滚动/Esc 关闭右键菜单；Esc 同时退出就地改时 */
function handleGlobalCloseSlotContextMenu(event: Event) {
  if (event instanceof KeyboardEvent && event.key === 'Escape') {
    if (slotContextMenuVisible.value) {
      closeSlotContextMenu();
    }
    if (Object.keys(slotTimeEditingByKey.value).length > 0) {
      clearSlotTimeEditing();
    }
    return;
  }
  if (!slotContextMenuVisible.value) {
    return;
  }
  // 菜单内部点击不关，留给菜单项自己处理
  if (event instanceof MouseEvent) {
    const target = event.target;
    if (target instanceof Element && target.closest('.execute-slot-context-menu')) {
      return;
    }
  }
  closeSlotContextMenu();
}

/** 收集当前列表全部表格行 */
function collectAllTableRows(): NurseStationOrderExecuteTableRow[] {
  const rows: NurseStationOrderExecuteTableRow[] = [];
  for (const card of visibleCards.value) {
    rows.push(...card.orders);
  }
  return rows;
}

/**
 * 手术站：仅在用户点「执行」时自动校对待校手术本体（禁止选患者即校对）。
 * 无待校时静默；写失败由全局拦截器提示。
 */
async function ensureSurgeryOrdersAutoVerified() {
  if (props.surgeryWorkstationMode !== true) {
    return;
  }
  if (encounterIds.value.length === 0) {
    return;
  }
  await httpVerifyPendingSurgeryWorkstationOrders({
    encounterIds: encounterIds.value,
  });
}

/** 行内是否含带 procedureId 的计划槽（取消执行 / 取消不执行写路径需要） */
function hasExecuteRowProcedureSlots(row: NurseStationOrderExecuteTableRow): boolean {
  for (const schedule of row.planSchedules ?? []) {
    for (const slot of schedule.slots ?? []) {
      if (String(slot.procedureId ?? '').trim()) {
        return true;
      }
    }
  }
  return false;
}

/**
 * 合并多 Tab 执行列表索引（手术站无状态头时拉全态）。
 * 同 encounter + orderId 去重；优先保留「有时点 / 有 procedureId」的行，
 * 避免 pending 空壳或无 procedureId 槽盖住已执行/不执行槽（行点取消仍走时点写路径）。
 */
function mergeExecuteIndexMaps(
  maps: Array<Map<string, NurseStationOrderExecuteTableRow[]>>,
): Map<string, NurseStationOrderExecuteTableRow[]> {
  const merged = new Map<string, NurseStationOrderExecuteTableRow[]>();
  for (const map of maps) {
    for (const [encounterId, rows] of map) {
      const existing = merged.get(encounterId) ?? [];
      const indexByOrderId = new Map<string, number>();
      existing.forEach((row, index) => {
        const orderId = String(row.orderId ?? '').trim();
        if (orderId) {
          indexByOrderId.set(orderId, index);
        }
      });
      for (const row of rows) {
        const orderId = String(row.orderId ?? '').trim();
        if (orderId && indexByOrderId.has(orderId)) {
          const prevIndex = indexByOrderId.get(orderId)!;
          const prev = existing[prevIndex];
          if (!prev) {
            continue;
          }
          const prevHasProc = hasExecuteRowProcedureSlots(prev);
          const nextHasProc = hasExecuteRowProcedureSlots(row);
          // 已执行/不执行槽带 procedureId，优先于 pending 空壳或仅计划槽
          if (!prevHasProc && nextHasProc) {
            existing[prevIndex] = row;
            continue;
          }
          if (
            !prevHasProc &&
            !hasExecuteRowPlanSlots(prev) &&
            hasExecuteRowPlanSlots(row)
          ) {
            existing[prevIndex] = row;
          }
          continue;
        }
        if (orderId) {
          indexByOrderId.set(orderId, existing.length);
        }
        existing.push(row);
      }
      merged.set(encounterId, existing);
    }
  }
  return merged;
}

async function loadExecuteList() {
  clearSlotSelection();
  ordersByEncounterId.value = new Map();

  if (encounterIds.value.length === 0) {
    surgeryPricing.clearPricingChildren();
    return;
  }

  const deadline = String(executeDeadline.value ?? '').trim();
  if (!deadline) {
    ElMessage.warning('请选择截止时间');
    return;
  }

  const selected = selectedProjectTypes.value;
  const quickFilterOn = selected.length > 0;
  const needTcm = !quickFilterOn || selected.includes('tcm');
  const needWest = !quickFilterOn || selected.some((t) => t !== 'tcm');
  const mergeSurgeryTrack =
    props.anesthesiaWorkstationMode === true || props.surgeryWorkstationMode === true
      ? false
      : shouldMergeSurgeryApplyOnlyExecuteList(selected);

  const base = {
    encounterIds: encounterIds.value,
    executeTab: activeStatus.value,
    therapyType: activeTimeType.value,
    executionDeadline: deadline,
  };

  listFetching.value = true;
  try {
    // 手术站：去掉头上状态 Tab，并行拉四态再合并展示
    if (props.surgeryWorkstationMode === true) {
      const surgeryTabs: ExecuteTab[] = ['pending', 'executed', 'skipped', 'cancelled'];
      const surgeryResults = await Promise.all(
        surgeryTabs.map((tab) =>
          httpListNurseStationOrderExecute({
            encounterIds: encounterIds.value,
            executeTab: tab,
            therapyType: activeTimeType.value,
            executionDeadline: deadline,
            medicineCategoryTab: 'west',
            surgeryApplyOnly: true,
            surgeryWorkstationList: true,
          }),
        ),
      );
      const indexedMaps = surgeryResults.map((res, index) =>
        indexExecuteGroupsByEncounterId(
          mergeExecutePatientGroups([res.groups]),
          surgeryTabs[index]!,
        ),
      );
      const withMemory = applyLongTermBindQtyMemoryToIndex(mergeExecuteIndexMaps(indexedMaps));
      ordersByEncounterId.value = withMemory;
      if (NURSE_STATION_DEFAULT_SELECT_ALL_PLAN_SLOTS === true) {
        selectAllVisiblePlanSlots();
      }
      await surgeryPricing.refreshSurgeryPricingChildren(encounterIds.value);
      surgeryTableExpandKey.value += 1;
      return;
    }

    const tasks: Array<ReturnType<typeof httpListNurseStationOrderExecute>> = [];
    const pushListTask = (
      medicineCategoryTab: 'all' | 'tcm' | 'west',
      surgeryApplyOnly?: true,
    ) => {
      tasks.push(
        httpListNurseStationOrderExecute({
          ...base,
          medicineCategoryTab,
          ...(surgeryApplyOnly === true ? { surgeryApplyOnly: true } : {}),
          ...(props.anesthesiaWorkstationMode === true
            ? { anesthesiaApplyOnly: true }
            : {}),
        }),
      );
    };
    if (props.anesthesiaWorkstationMode === true) {
      // 麻醉站：单次全量拉麻醉申请域，不做项目类型分轨
      pushListTask('all');
    } else if (!quickFilterOn) {
      pushListTask('all');
      if (mergeSurgeryTrack) {
        pushListTask('west', true);
      }
    } else {
      if (needWest) {
        pushListTask('west');
        if (mergeSurgeryTrack) {
          pushListTask('west', true);
        }
      }
      if (needTcm) {
        pushListTask('tcm');
      }
    }
    if (tasks.length === 0) {
      return;
    }
    const results = await Promise.all(tasks);
    const mergedGroups = mergeExecutePatientGroups(results.map((res) => res.groups));
    const indexed = indexExecuteGroupsByEncounterId(mergedGroups, activeStatus.value);
    // 长期带出量：本地记忆覆盖模板（与后端上次执行回显互补）
    const withMemory = applyLongTermBindQtyMemoryToIndex(indexed);
    // 手术站/麻醉站：后端已按域收窄，禁止再按项目类型把 52+SURGERY 滤成空
    ordersByEncounterId.value =
      props.anesthesiaWorkstationMode === true || props.surgeryWorkstationMode === true
        ? withMemory
        : filterExecuteIndexByProjectTypes(withMemory, selected);
    // 院点默认全选可操作时点；院点 override 为加载后不勾选
    if (NURSE_STATION_DEFAULT_SELECT_ALL_PLAN_SLOTS === true) {
      selectAllVisiblePlanSlots();
    }
    // 工作站简化工具栏路径已提前 return；此处清理划价子行以免护士站串显
    surgeryPricing.clearPricingChildren();
  } finally {
    listFetching.value = false;
  }
}

/** 手术站：就诊是否允许冲销划价 */
function canCancelSurgeryPricingForEncounter(encounterId: string): boolean {
  const id = preserveApiIdForRequest(encounterId);
  if (!id) {
    return false;
  }
  const patient = props.patients.find((p) => preserveApiIdForRequest(p.id) === id);
  return Boolean(patient && !isEncounterClinicalOrderMutationBlocked(patient.statusEnum));
}

/**
 * 手术站：收集行内计划槽 key（页面不展示时点勾选，行点操作时自动带上；仍走后端时点写路径）。
 * @param requireProcedureId 取消执行/取消不执行时仅收带 procedureId 的槽
 */
function collectSurgeryRowSlotKeys(
  row: NurseStationOrderExecuteTableRow,
  options?: { requireProcedureId?: boolean },
): string[] {
  const keys: string[] = [];
  const requireProcedureId = options?.requireProcedureId === true;
  for (const schedule of row.planSchedules ?? []) {
    for (const slot of schedule.slots ?? []) {
      const key = String(slot.slotKey ?? '').trim();
      if (!key) {
        continue;
      }
      if (requireProcedureId && !String(slot.procedureId ?? '').trim()) {
        continue;
      }
      keys.push(key);
    }
  }
  return keys;
}

/**
 * 手术站「执行时间」列：仅已执行行展示实际执行操作时间（recordedTime，到秒）。
 * 待执行 / 无实际执行时间 → —；禁止回落计划时点。
 */
function resolveSurgeryExecuteTimeDisplay(row: NurseStationOrderExecuteTableRow): string {
  if (String(row.statusDisplay ?? '').trim() !== '已执行') {
    return '—';
  }
  const labels: string[] = [];
  for (const schedule of row.planSchedules ?? []) {
    for (const slot of schedule.slots ?? []) {
      const raw = String(slot.recordedTime ?? '').trim();
      if (!raw) {
        continue;
      }
      const parsed = dayjs(raw);
      labels.push(parsed.isValid() ? parsed.format('YYYY-MM-DD HH:mm:ss') : raw);
    }
  }
  if (labels.length === 0) {
    return '—';
  }
  return labels.join('、');
}

/** 手术站行状态文案 */
function surgeryRowStatusText(row: NurseStationOrderExecuteTableRow): string {
  return String(row.statusDisplay ?? '').trim();
}

/** 手术站行是否可正向执行（待校对 / 待执行 / 取消执行后） */
function surgeryRowCanExecute(row: NurseStationOrderExecuteTableRow): boolean {
  if (!canCancelSurgeryPricingForEncounter(row.encounterId || '')) {
    return false;
  }
  const status = surgeryRowStatusText(row);
  // 待校对：行内执行会先自动校对再写执行
  if (status !== '待校对' && status !== '待执行' && status !== '取消执行') {
    return false;
  }
  return collectSurgeryRowSlotKeys(row).length > 0;
}

/** 手术站行是否可取消执行 */
function surgeryRowCanCancelExecute(row: NurseStationOrderExecuteTableRow): boolean {
  if (!canCancelSurgeryPricingForEncounter(row.encounterId || '')) {
    return false;
  }
  return (
    surgeryRowStatusText(row) === '已执行' &&
    collectSurgeryRowSlotKeys(row, { requireProcedureId: true }).length > 0
  );
}

/** 手术站行是否可登记不执行 */
function surgeryRowCanSkip(row: NurseStationOrderExecuteTableRow): boolean {
  if (!canCancelSurgeryPricingForEncounter(row.encounterId || '')) {
    return false;
  }
  return (
    surgeryRowStatusText(row) === '待执行' && collectSurgeryRowSlotKeys(row).length > 0
  );
}

/** 手术站行是否可取消不执行 */
function surgeryRowCanCancelSkip(row: NurseStationOrderExecuteTableRow): boolean {
  if (!canCancelSurgeryPricingForEncounter(row.encounterId || '')) {
    return false;
  }
  return (
    surgeryRowStatusText(row) === '不执行' &&
    collectSurgeryRowSlotKeys(row, { requireProcedureId: true }).length > 0
  );
}

/**
 * 手术站行首钮：执行 / 取消执行 / 取消不执行（按行状态互斥）。
 */
function surgeryRowPrimaryAction(
  row: NurseStationOrderExecuteTableRow,
): 'cancelExecute' | 'cancelSkip' | 'execute' | 'none' {
  if (surgeryRowCanCancelExecute(row)) {
    return 'cancelExecute';
  }
  if (surgeryRowCanCancelSkip(row)) {
    return 'cancelSkip';
  }
  if (surgeryRowCanExecute(row)) {
    return 'execute';
  }
  return 'none';
}

function surgeryRowPrimaryActionLabel(row: NurseStationOrderExecuteTableRow): string {
  const action = surgeryRowPrimaryAction(row);
  if (action === 'cancelExecute') {
    return '取消执行';
  }
  if (action === 'cancelSkip') {
    return '取消不执行';
  }
  return '执行';
}

/** 手术站：行内「执行」——前端不展示时点，自动带上该行唯一槽位 */
async function handleSurgeryRowExecute(row: NurseStationOrderExecuteTableRow) {
  if (!surgeryRowCanExecute(row)) {
    ElMessage.warning('当前医嘱不可执行');
    return;
  }
  const keys = collectSurgeryRowSlotKeys(row);
  await runExecuteOrders(new Set(keys), { bypassTabGate: true });
}

/** 手术站：行内取消执行（对冲 + 退回草稿；走 cancelExecuteSurgeryOrders） */
async function handleSurgeryRowCancelExecute(row: NurseStationOrderExecuteTableRow) {
  if (!surgeryRowCanCancelExecute(row)) {
    ElMessage.warning('当前医嘱不可取消执行');
    return;
  }
  const keys = collectSurgeryRowSlotKeys(row, { requireProcedureId: true });
  await runCancelExecute(new Set(keys), { bypassTabGate: true });
}

/** 手术站：行内不执行 */
async function handleSurgeryRowSkip(row: NurseStationOrderExecuteTableRow) {
  if (!surgeryRowCanSkip(row)) {
    ElMessage.warning('当前医嘱不可登记不执行');
    return;
  }
  const keys = collectSurgeryRowSlotKeys(row);
  await runSkipOrders(new Set(keys), { bypassTabGate: true });
}

/** 手术站：行内取消不执行（自动带该行不执行时点 procedureId） */
async function handleSurgeryRowCancelSkip(row: NurseStationOrderExecuteTableRow) {
  if (!surgeryRowCanCancelSkip(row)) {
    ElMessage.warning('当前医嘱不可取消不执行');
    return;
  }
  const keys = collectSurgeryRowSlotKeys(row, { requireProcedureId: true });
  await runCancelSkipped(new Set(keys), { bypassTabGate: true });
}

/** 手术站：行首钮点击 */
async function handleSurgeryRowPrimaryAction(row: NurseStationOrderExecuteTableRow) {
  const action = surgeryRowPrimaryAction(row);
  if (action === 'execute') {
    await handleSurgeryRowExecute(row);
    return;
  }
  if (action === 'cancelExecute') {
    await handleSurgeryRowCancelExecute(row);
    return;
  }
  if (action === 'cancelSkip') {
    await handleSurgeryRowCancelSkip(row);
  }
}

/** 手术站行内打印中（防连点） */
const surgeryRowPrinting = ref(false);

/**
 * 手术站：行内「打印」——仅该手术申请（手术轨，不含麻醉 AA / 普通临嘱）。
 * 按申请单号 / 术式 requestId 收窄；先预览，确认后再送打。
 */
async function handleSurgeryRowPrint(row: NurseStationOrderExecuteTableRow) {
  if (surgeryRowPrinting.value) {
    return;
  }
  const encounterId = preserveApiIdForRequest(row.encounterId);
  const patient = props.patients.find(
    (p) => preserveApiIdForRequest(p.id) === encounterId,
  );
  if (!patient) {
    ElMessage.warning('未找到当前行对应患者');
    return;
  }
  // 手术行：按术式 requestId / 申请单号收窄（仅手术本体）
  const requestId = preserveApiIdForRequest(row.orderId) || '';
  const prescriptionNo = String(row.prescriptionNo ?? '').trim();
  if (!requestId && !prescriptionNo) {
    ElMessage.warning('当前手术缺少申请标识，无法打印');
    return;
  }
  surgeryRowPrinting.value = true;
  try {
    await printSurgeryTempOrder({
      patient,
      prescriptionNo: prescriptionNo || undefined,
      requestId: requestId || undefined,
      preview: true,
    });
  } finally {
    surgeryRowPrinting.value = false;
  }
}

/** 工具栏「查询」：显式刷新列表 */
function handleRunFilterQuery() {
  void loadExecuteList();
}

/** 右键单行贴签打印中 */
const orderPrinting = ref(false);
/** 工具栏打印抽屉 */
const printDrawerVisible = ref(false);

/** 右键打印文案 */
function resolveOrderPrintLabel(docType: OrderRowPrintDocType): string {
  if (docType === 'infusion_label') {
    return '输液贴';
  }
  if (docType === 'oral_med_label') {
    return '口服药贴';
  }
  if (docType === 'exam_apply') {
    return '检查单';
  }
  if (docType === 'treatment_apply') {
    return '治疗申请单';
  }
  return '检验单';
}

/** 打开打印抽屉（选单据 + 勾选待打项后再确认） */
function handleOpenPrintDrawer() {
  if (props.patients.length < 1) {
    ElMessage.warning('请先勾选患者');
    return;
  }
  printDrawerVisible.value = true;
}

/** 右键打印当前行：贴签 / 检查/检验/治疗申请单（直接用列表已加载数据） */
async function handleContextMenuPrintLabel() {
  const row = slotContextMenuRow.value;
  const docType = row ? resolveExecuteRowPrintDocType(row) : null;
  closeSlotContextMenu();
  if (!row || !docType) {
    return;
  }
  if (orderPrinting.value) {
    return;
  }
  const encounterId = String(row.encounterId ?? '').trim();
  const patient = props.patients.find((p) => String(p.id).trim() === encounterId);
  if (!patient) {
    ElMessage.warning('未找到当前行对应患者');
    return;
  }
  const deadline = executeDeadline.value || dayjs().endOf('day').format('YYYY-MM-DD HH:mm:ss');
  const date = resolveExecuteRowLabelPrintQueryDate(row, deadline);
  const label = resolveOrderPrintLabel(docType);
  orderPrinting.value = true;
  try {
    if (docType === 'exam_apply') {
      const source = buildExamApplyPrintSourceFromExecuteRow(row, patient);
      if (!String(source.itemRows?.[0]?.itemName ?? '').trim()) {
        ElMessage.warning('当前医嘱暂无检查项目可打印');
        return;
      }
      const result = await print({
        scenarioCode: PRINT_SCENARIO.ipExamApplyPrint,
        source,
        jobName: `住院检查单·${patient.bedNo}${patient.name}`,
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipExamApplyPrint,
          encounterId,
          serviceRequestId: row.orderId,
        },
      });
      if (result.ok) {
        ElMessage.success(`已发送打印：${label}，共 1 份`);
      }
      return;
    }

    if (docType === 'lab_apply') {
      const source = buildLabApplyPrintSourceFromExecuteRow(row, patient);
      if (!String(source.itemRows?.[0]?.itemName ?? '').trim()) {
        ElMessage.warning('当前医嘱暂无检验项目可打印');
        return;
      }
      const result = await print({
        scenarioCode: PRINT_SCENARIO.ipLabApplyPrint,
        source,
        jobName: `住院检验单·${patient.bedNo}${patient.name}`,
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipLabApplyPrint,
          encounterId,
          serviceRequestId: row.orderId,
        },
      });
      if (result.ok) {
        ElMessage.success(`已发送打印：${label}，共 1 份`);
      }
      return;
    }

    if (docType === 'treatment_apply') {
      const source = buildTreatmentApplyPrintSourceFromExecuteRow(row, patient);
      if (!String(source.itemRows?.[0]?.itemName ?? '').trim()) {
        ElMessage.warning('当前医嘱暂无治疗项目可打印');
        return;
      }
      const result = await print({
        scenarioCode: PRINT_SCENARIO.ipExamApplyPrint,
        source,
        jobName: `住院治疗申请单·${patient.bedNo}${patient.name}`,
        bizRef: {
          scenarioCode: PRINT_SCENARIO.ipExamApplyPrint,
          encounterId,
          serviceRequestId: row.orderId,
        },
      });
      if (result.ok) {
        ElMessage.success(`已发送打印：${label}，共 1 份`);
      }
      return;
    }

    if (docType === 'infusion_label') {
      const source = buildInfusionPrintSourceFromExecuteRow(row, patient, date);
      if ((source.medicationLines?.length ?? 0) <= 0) {
        ElMessage.warning('当前医嘱暂无输液药品可打印');
        return;
      }
      const result = await printInfusionLabel({
        encounterId,
        source,
        jobName: `输液贴·${patient.bedNo}${patient.name}`,
        scenarioCode: PRINT_SCENARIO.ipInfusionLabelPrint,
      });
      if (result.ok) {
        ElMessage.success(`已发送打印：${label}，共 ${result.count} 份`);
      }
      return;
    }

    const source = buildOralMedLabelPrintSourceFromExecuteRow(row, patient);
    if (!String(source.drugName ?? '').trim()) {
      ElMessage.warning('当前医嘱暂无口服药可打印');
      return;
    }
    const result = await print({
      scenarioCode: PRINT_SCENARIO.ipOralMedLabelPrint,
      source,
      jobName: `口服药贴·${patient.bedNo}${patient.name}`,
      bizRef: {
        scenarioCode: PRINT_SCENARIO.ipOralMedLabelPrint,
        encounterId,
        orderId: row.orderId,
        listRowKey: row.id,
      },
    });
    if (result.ok) {
      ElMessage.success(`已发送打印：${label}，共 1 份`);
    }
  } catch (error) {
    const message = error instanceof Error ? error.message : `打印${label}失败`;
    ElMessage.error(message);
  } finally {
    orderPrinting.value = false;
  }
}

/** 右键打印当前行采血贴（检验医嘱，住院 30×50mm 模板，不复用门诊） */
async function handleContextMenuPrintSpecimenBarcode() {
  const row = slotContextMenuRow.value;
  closeSlotContextMenu();
  if (!row || orderPrinting.value) {
    return;
  }
  const encounterId = String(row.encounterId ?? '').trim();
  const serviceRequestId = String(row.orderId ?? '').trim();
  const patient = props.patients.find((p) => String(p.id).trim() === encounterId);
  if (!patient) {
    ElMessage.warning('未找到当前行对应患者');
    return;
  }
  if (!serviceRequestId) {
    ElMessage.warning('当前医嘱缺少申请主键，无法打印采血贴');
    return;
  }
  orderPrinting.value = true;
  try {
    const result = await printSpecimenBarcode({
      encounterId,
      bedNo: String(patient.bedNo ?? '').trim(),
      patientName: String(patient.name ?? '').trim(),
      genderEnumText: String(patient.gender ?? '').trim(),
      ageText: patient.age == null ? '' : `${patient.age}岁`,
      items: [
        {
          serviceRequestId,
          barcode: resolveSpecimenBarcodeValue(row.busNo, serviceRequestId),
          itemName: String(row.content ?? '').trim(),
          // 开立数量（如「2次」）→ 对应贴数；与检验单数量列同源
          labelCount: resolveSpecimenBarcodeLabelCount(row.perDoseDisplay || row.dosage),
          priorityEnum: String(row.priorityEnum ?? '').trim() || undefined,
          tubeColorText: String(row.tubeColorText ?? '').trim() || undefined,
        },
      ],
      jobName: `采血贴·${patient.bedNo}${patient.name}`,
      scenarioCode: PRINT_SCENARIO.ipSpecimenBarcodePrint,
    });
    if (result.ok) {
      ElMessage.success(`已发送打印：采血贴，共 ${result.count} 份`);
    }
  } catch (error) {
    const message = error instanceof Error ? error.message : '打印采血贴失败';
    ElMessage.error(message);
  } finally {
    orderPrinting.value = false;
  }
}

/** 校验批量槽位数并提示（暂不卡单批上限，仅拦空勾选） */
function assertBatchWithinLimit(count: number): boolean {
  if (count <= 0) {
    ElMessage.warning('请先勾选计划执行时点');
    return false;
  }
  return true;
}

/** 写操作成功后刷新列表与左侧待执行计数 */
async function afterWriteSuccess(message: string) {
  ElMessage.success(message);
  await loadExecuteList();
  await listPanelContext?.refreshPatientFilters();
}

/** 按指定槽位集合执行（工具栏批量 / 右键单槽 / 手术站行内共用） */
async function runExecuteOrders(
  selectedKeys: Set<string>,
  options?: { bypassTabGate?: boolean },
) {
  if (!options?.bypassTabGate && !executeActionsEnabled.value) return;
  if (options?.bypassTabGate && !hasOperableSelectedPatient.value) return;
  const selectedCount = selectedKeys.size;
  if (!assertBatchWithinLimit(selectedCount)) return;

  const tableRows = collectAllTableRows();
  const selectedPlanTimes = collectSelectedSlotPlanTimes(tableRows, selectedKeys);
  const planDateHint = buildExecutePlanDateHint(selectedPlanTimes);
  const unselectedFutureCount = countUnselectedFuturePlanSlots(
    tableRows,
    selectedKeys,
    executeDeadline.value,
  );
  // 手术站：前端按行执行（临时术式单时点），文案不强调「计划点」
  let confirmMessage =
    props.surgeryWorkstationMode === true
      ? selectedCount === 1
        ? '确认执行该手术医嘱？'
        : `确认执行已选 ${selectedCount} 条手术医嘱？`
      : `确认执行已选 ${selectedCount} 个计划点${planDateHint}？`;
  if (props.surgeryWorkstationMode !== true && unselectedFutureCount > 0) {
    confirmMessage +=
      `<br/><br/>注意：当前截止已含明日及以后，仍有 ${unselectedFutureCount} 个未来计划点未勾选；` +
      `若要执行次日，请先勾选对应时点后再执行。`;
  }
  try {
    await ElMessageBox.confirm(confirmMessage, '执行医嘱', {
      type: 'warning',
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      dangerouslyUseHTMLString: true,
    });
  } catch {
    return;
  }

  const items = mapSelectedSlotsToWriteItems(
    tableRows,
    selectedKeys,
    slotAdjustHHmmByKey.value,
    true,
    accountIdByEncounterId.value,
    true,
  );
  if (items.length < selectedCount) {
    ElMessage.warning('部分患者缺少账户信息，请刷新患者列表后重试');
    return;
  }
  // 执行提交前再校一次改时结果，避免绕过就地校验
  const orderIdToEncounterId = new Map<string, string>();
  for (const row of tableRows) {
    const orderId = preserveApiIdForRequest(row.orderId);
    if (!orderId) {
      continue;
    }
    orderIdToEncounterId.set(orderId, String(row.encounterId ?? '').trim());
  }
  for (const item of items) {
    const orderId = preserveApiIdForRequest(item.orderId);
    const encounterId = orderId ? (orderIdToEncounterId.get(orderId) ?? '') : '';
    const patient = findModulePatientByEncounterId(encounterId);
    const row = tableRows.find((r) => preserveApiIdForRequest(r.orderId) === orderId);
    const boundErr = validateNurseExecuteActualTimeBounds(
      String(item.actualTime ?? ''),
      patient?.admissionAt ?? patient?.inWardAt,
      patient?.dischargeAt,
      row?.reqOpenedTime,
      row?.stopTime,
    );
    if (boundErr) {
      ElMessage.warning(boundErr);
      return;
    }
  }
  if (!assertBatchWithinLimit(items.length)) return;

  // 手术站：点执行时才自动校对（ACTIVE→VERIFIED），再写执行
  if (props.surgeryWorkstationMode === true) {
    try {
      await ensureSurgeryOrdersAutoVerified();
    } catch {
      ElMessage.warning('自动校对失败，无法执行');
      return;
    }
  }

  const res = await executeRequest.run({ items });
  const n = res.processedCount ?? items.length;
  const successDateHint = buildExecutePlanDateHint(items.map((item) => item.planTime));
  await afterWriteSuccess(
    props.surgeryWorkstationMode === true
      ? `已成功执行 ${n} 条手术医嘱`
      : `已成功执行 ${n} 个计划点${successDateHint}`,
  );
  // BR-IP-EXE-034：长嘱皮试药跨批软提示（不阻断成功）
  if (res.warnings?.length) {
    await ElMessageBox.alert(res.warnings.join('\n'), '皮试批号提示', {
      type: 'warning',
      confirmButtonText: '知道了',
    });
  }
}

/** 批量执行医嘱：确认后按各槽计划/右键改时写入 actualTime */
async function handleExecuteOrders() {
  await runExecuteOrders(buildSelectedSlotKeySet());
}

/** 按指定槽位集合登记不执行 */
async function runSkipOrders(
  selectedKeys: Set<string>,
  options?: { bypassTabGate?: boolean },
) {
  if (!options?.bypassTabGate && !skipActionsEnabled.value) return;
  if (options?.bypassTabGate && !hasOperableSelectedPatient.value) return;
  const items = mapSelectedSlotsToSkipItems(collectAllTableRows(), selectedKeys);
  if (!assertBatchWithinLimit(items.length)) return;

  let statusReasonText: string | undefined;
  try {
    const skipPrompt =
      props.surgeryWorkstationMode === true
        ? items.length === 1
          ? '确认将该手术医嘱登记为不执行？请填写不执行原因：'
          : `确认将已选 ${items.length} 条手术医嘱登记为不执行？请填写不执行原因：`
        : `确认将已选 ${items.length} 个计划点登记为不执行？请填写不执行原因：`;
    const { value } = await ElMessageBox.prompt(skipPrompt, '不执行', {
      type: 'warning',
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputPlaceholder: '不执行原因',
      inputValidator: (val) => (val?.trim() ? true : '请填写不执行原因'),
    });
    statusReasonText = value.trim();
  } catch {
    return;
  }

  const res = await skipRequest.run({ items, statusReasonText: statusReasonText ?? '' });
  const n = res.processedCount ?? items.length;
  await afterWriteSuccess(
    props.surgeryWorkstationMode === true
      ? `已登记不执行 ${n} 条手术医嘱`
      : `已登记不执行 ${n} 个计划点`,
  );
}

/** 批量登记不执行（需填写不执行原因） */
async function handleSkipOrders() {
  await runSkipOrders(buildSelectedSlotKeySet());
}

/** 按指定槽位集合取消执行（超 50 自动拆批 + 百分比进度；≤50 普通 loading） */
async function runCancelExecute(
  selectedKeys: Set<string>,
  options?: { bypassTabGate?: boolean },
) {
  if (!options?.bypassTabGate && !cancelActionsEnabled.value) return;
  if (options?.bypassTabGate && !hasOperableSelectedPatient.value) return;
  const selectedCount = selectedKeys.size;
  const tableRows = collectAllTableRows();
  const { procedureIds, missingCount } = mapSelectedSlotsToCancelProcedureIds(
    tableRows,
    selectedKeys,
  );
  if (missingCount > 0) {
    ElMessage.warning('部分计划点缺少执行记录，请刷新列表后重试');
    return;
  }
  if (!assertBatchWithinLimit(procedureIds.length)) return;
  if (procedureIds.length < selectedCount) {
    ElMessage.warning('部分计划点不可取消，请刷新后重试');
    return;
  }

  const totalCount = procedureIds.length;
  const needProgress = totalCount > CANCEL_EXECUTE_BATCH_MAX;
  const totalBatches = Math.ceil(totalCount / CANCEL_EXECUTE_BATCH_MAX);
  const batchHint = needProgress ? `（将自动分 ${totalBatches} 批提交）` : '';
  const cancelPlanDateHint = buildExecutePlanDateHint(
    collectSelectedSlotPlanTimes(tableRows, selectedKeys),
  );
  try {
    const cancelConfirmMessage =
      props.surgeryWorkstationMode === true
        ? totalCount === 1
          ? `确认取消执行该手术医嘱并退回草稿${batchHint}？已发药将生成待退单。`
          : `确认取消执行已选 ${totalCount} 条手术医嘱并退回草稿${batchHint}？已发药将生成待退单。`
        : `将取消已选 ${totalCount} 个计划点${cancelPlanDateHint}${batchHint}；已发药将生成待退单，是否继续？`;
    await ElMessageBox.confirm(cancelConfirmMessage, '取消执行', {
      type: 'warning',
      confirmButtonText: '确定',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }

  if (needProgress) {
    const steps = [];
    for (let i = 0; i < totalBatches; i += 1) {
      steps.push({
        key: `cancel-batch-${i + 1}`,
        label: `第 ${i + 1}/${totalBatches} 批`,
      });
    }
    cancelExecuteProgress.open(
      '取消执行中',
      steps,
      `共 ${totalCount} 个计划点，请勿关闭窗口或重复点击`,
    );
    cancelExecuteProgress.setCount(0, totalCount, `已取消 0/${totalCount}`);
  } else {
    cancelExecuteWriting.value = true;
  }

  const cancelledIds: string[] = [];
  const rebuiltNos: string[] = [];
  let lastMessage = '';
  try {
    // 直调 HTTP：避免 useRequest 每批成功后刷新列表导致后续勾选失效
    let batchIndex = 0;
    for (let offset = 0; offset < procedureIds.length; offset += CANCEL_EXECUTE_BATCH_MAX) {
      const chunk = procedureIds.slice(offset, offset + CANCEL_EXECUTE_BATCH_MAX);
      if (needProgress) {
        cancelExecuteProgress.setStep(
          batchIndex,
          `正在取消第 ${batchIndex + 1}/${totalBatches} 批（本批 ${chunk.length} 个）…`,
        );
      }
      // 手术站：专用取消执行+退回草稿；麻醉站仍走护士站取消（撤回逆流另链退回）
      const res =
        props.surgeryWorkstationMode === true
          ? await httpCancelExecuteSurgeryWorkstationOrders({
              encounterIds: encounterIds.value,
              procedureIds: chunk,
              statusReasonText: DEFAULT_SURGERY_CANCEL_STATUS_REASON,
              surgeryAnesthWorkstationScope: true,
            })
          : await httpCancelNurseStationOrderExecutions({
              encounterIds: encounterIds.value,
              procedureIds: chunk,
              statusReasonText: DEFAULT_CANCEL_STATUS_REASON,
              ...(props.anesthesiaWorkstationMode === true
                ? { surgeryAnesthWorkstationScope: true }
                : {}),
            });
      const chunkCancelled = res.cancelledProcedureIds ?? chunk;
      cancelledIds.push(...chunkCancelled);
      for (const summaryNo of res.rebuiltSummaryNos ?? []) {
        const trimmed = String(summaryNo ?? '').trim();
        if (trimmed.length > 0 && !rebuiltNos.includes(trimmed)) {
          rebuiltNos.push(trimmed);
        }
      }
      if (res.message?.trim()) {
        lastMessage = res.message.trim();
      }
      if (needProgress) {
        cancelExecuteProgress.setCount(
          cancelledIds.length,
          totalCount,
          `已取消 ${cancelledIds.length}/${totalCount}`,
        );
      }
      batchIndex += 1;
    }
    if (needProgress) {
      cancelExecuteProgress.setStep(totalBatches, '取消完成，正在刷新列表…');
      cancelExecuteProgress.setCount(
        totalCount,
        totalCount,
        `已取消 ${totalCount}/${totalCount}`,
      );
    }
  } catch {
    // 全失败：HTTP 拦截器已提示业务错误；部分成功则补提示并刷新
    if (cancelledIds.length > 0) {
      ElMessage.error(
        `已取消 ${cancelledIds.length} 个计划点，后续批次失败，请刷新后对剩余点重试`,
      );
      await loadExecuteList();
      await listPanelContext?.refreshPatientFilters();
    }
    return;
  } finally {
    if (needProgress) {
      cancelExecuteProgress.close();
    } else {
      cancelExecuteWriting.value = false;
    }
  }

  const n = cancelledIds.length > 0 ? cancelledIds.length : totalCount;
  const summaryHint = rebuiltNos.length > 0 ? '，已自动重建汇总单' : '';
  await afterWriteSuccess(
    lastMessage ||
      (props.surgeryWorkstationMode === true
        ? `已成功取消执行并退回草稿 ${n} 条手术医嘱${summaryHint}`
        : `已成功取消 ${n} 个计划点${cancelPlanDateHint}${summaryHint}`),
  );
}

/** 批量取消已执行计划点（确认提示，不弹窗填写原因） */
async function handleCancelExecute() {
  await runCancelExecute(buildSelectedSlotKeySet());
}

/**
 * 按指定槽位集合取消不执行（回待执行队列）。
 *
 * @param selectedKeys 勾选槽位 key 集合
 */
async function runCancelSkipped(
  selectedKeys: Set<string>,
  options?: { bypassTabGate?: boolean },
) {
  if (!options?.bypassTabGate && !cancelSkippedActionsEnabled.value) return;
  if (options?.bypassTabGate && !hasOperableSelectedPatient.value) return;
  const selectedCount = selectedKeys.size;
  const { procedureIds, missingCount } = mapSelectedSlotsToCancelProcedureIds(
    collectAllTableRows(),
    selectedKeys,
  );
  if (missingCount > 0) {
    ElMessage.warning('部分计划点缺少不执行记录，请刷新列表后重试');
    return;
  }
  if (!assertBatchWithinLimit(procedureIds.length)) return;
  if (procedureIds.length < selectedCount) {
    ElMessage.warning('部分计划点不可取消不执行，请刷新后重试');
    return;
  }

  try {
    const cancelSkipConfirm =
      props.surgeryWorkstationMode === true
        ? procedureIds.length === 1
          ? '确认取消该手术医嘱的不执行登记？取消后将回到待执行。'
          : `确认取消已选 ${procedureIds.length} 条手术医嘱的不执行登记？取消后将回到待执行。`
        : `确认取消已选 ${procedureIds.length} 个计划点的不执行登记？取消后将回到待执行队列。`;
    await ElMessageBox.confirm(cancelSkipConfirm, '取消不执行', {
      type: 'warning',
      confirmButtonText: '确定',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }

  const res = await cancelSkippedRequest.run({
    encounterIds: encounterIds.value,
    procedureIds,
    statusReasonText: DEFAULT_CANCEL_SKIP_STATUS_REASON,
  });
  const n = res.cancelledSkippedProcedureIds?.length ?? procedureIds.length;
  await afterWriteSuccess(
    props.surgeryWorkstationMode === true
      ? `已取消不执行 ${n} 条手术医嘱`
      : `已取消不执行 ${n} 个计划点`,
  );
}

/** 批量取消不执行（确认提示，不弹窗填写原因） */
async function handleCancelSkipped() {
  await runCancelSkipped(buildSelectedSlotKeySet());
}

/**
 * 解析槽位用于「开立边界」校验的执行时刻：
 * 待执行优先右键改时/defaultActual；已执行优先 recorded。
 */
function resolveSlotCheckExecuteTime(slot: NurseStationOrderExecutePlanSlot): string {
  // 已执行 Tab：以 recorded 为准（无则回落 plan）
  if (activeStatus.value === 'executed') {
    const recorded = String(slot.recordedTime ?? '').trim();
    if (recorded) {
      return recorded;
    }
    return String(slot.planTime ?? '').trim();
  }
  // 待执行/不执行/取消：与写路径同口径（改时优先，否则 defaultActual/plan）
  const adjustHHmm = slotAdjustHHmmByKey.value[slot.slotKey];
  return resolveExecuteActualTime(slot.planTime, adjustHHmm, slot.defaultActualTime);
}

/**
 * 工具栏「校验执行时间」：扫选中患者当前列表全部医嘱槽位，
 * 排查执行时刻是否早于开立（理论上不应出现；缺开立字段跳过）。
 */
async function handleValidateExecuteTimesBeforeOpened() {
  if (props.patients.length < 1) {
    ElMessage.warning('请先选择患者');
    return;
  }
  // 违规清单：床号+姓名 + 医嘱内容 + 两时刻
  const violations: string[] = [];
  for (const card of visibleCards.value) {
    const patientLabel = `${card.patient.bedNo || '-'}床 ${card.patient.name || ''}`.trim();
    for (const row of card.orders) {
      const openedTime = String(row.reqOpenedTime ?? '').trim();
      // 无开立时间无法比对，与后端 Gate「缺字段不拦」同口径
      if (!openedTime) {
        continue;
      }
      for (const schedule of row.planSchedules) {
        for (const slot of schedule.slots) {
          const executeTime = resolveSlotCheckExecuteTime(slot);
          const err = validateExecuteActualNotBeforeOpened(executeTime, openedTime);
          if (!err) {
            continue;
          }
          const orderLabel = String(row.content ?? '').trim() || '医嘱';
          violations.push(
            `${patientLabel}｜${orderLabel}｜执行 ${executeTime}｜开立 ${openedTime}`,
          );
        }
      }
    }
  }
  if (violations.length === 0) {
    ElMessage.success('校验通过：所选患者医嘱执行时间均不早于开立时间');
    return;
  }
  const preview = violations.slice(0, 20).join('\n');
  const more = violations.length > 20 ? `\n…另有 ${violations.length - 20} 条未列出` : '';
  await ElMessageBox.alert(
    `发现 ${violations.length} 条执行时间早于开立时间：\n${preview}${more}`,
    '执行时间校验',
    {
      type: 'warning',
      confirmButtonText: '知道了',
    },
  );
}

onMounted(() => {
  // 右键菜单打开后：单击/滚轮/Esc 关闭
  document.addEventListener('mousedown', handleGlobalCloseSlotContextMenu, true);
  document.addEventListener('scroll', handleGlobalCloseSlotContextMenu, true);
  document.addEventListener('keydown', handleGlobalCloseSlotContextMenu, true);
});

/**
 * KeepAlive 再次进入执行页时重拉列表，拿到最新计划时点。
 * 首次进入已由筛选 watch 的 immediate 拉取，这里跳过避免重复请求。
 */
let executeListActivatedOnce = false;
onActivated(() => {
  if (!executeListActivatedOnce) {
    executeListActivatedOnce = true;
    return;
  }
  void loadExecuteList();
});

onBeforeUnmount(() => {
  document.removeEventListener('mousedown', handleGlobalCloseSlotContextMenu, true);
  document.removeEventListener('scroll', handleGlobalCloseSlotContextMenu, true);
  document.removeEventListener('keydown', handleGlobalCloseSlotContextMenu, true);
});
</script>

<template>
  <div
    v-loading="
      listFetching ||
      executeRequest.loading.value ||
      skipRequest.loading.value ||
      cancelExecuteWriting
    "
    class="execute-module flex h-full min-h-0 w-full flex-1 flex-col overflow-hidden rounded-md bg-[#eef9fd]"
  >
    <ElAlert
      v-if="hasEncounterClinicalOrderBlocked"
      class="mx-2 mt-2 shrink-0"
      type="warning"
      :closable="false"
      show-icon
      :title="`${ENCOUNTER_CLINICAL_ORDER_MUTATION_BLOCKED_MESSAGE}（不可执行、不执行、取消执行或取消不执行）`"
    />
    <!-- 第1行：状态导航 + 批量操作（主路径）；手术站隐藏四态 Tab，操作改行尾 -->
    <section
      class="execute-toolbar-main flex w-full flex-wrap items-center justify-between gap-x-3 gap-y-2 border-b border-solid border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] px-2 py-1.5"
    >
      <ElRadioGroup
        v-if="!surgeryToolbarSimplified"
        v-model="activeStatus"
        class="execute-filter-segment shrink-0"
      >
        <ElRadioButton v-for="status in statusTabs" :key="status.value" :label="status.value">
          {{ status.label }}
        </ElRadioButton>
      </ElRadioGroup>
      <span
        v-else
        class="shrink-0 text-sm font-medium text-[var(--el-text-color-primary)]"
      >
        手术执行
      </span>

      <div class="flex flex-wrap items-center gap-2">
        <span class="shrink-0 text-xs text-[var(--el-text-color-secondary)]">
          {{ cardCountText }}
        </span>
        <label
          v-if="slotSelectionEnabled && !surgeryToolbarSimplified"
          class="flex shrink-0 items-center gap-1 text-xs text-[var(--el-text-color-regular)]"
        >
          全选
          <ElSwitch
            :model-value="selectedAll"
            :disabled="allVisiblePlanSlots.length === 0"
            inline-prompt
            active-text=" "
            inactive-text=" "
            @update:model-value="handleSelectedAllChange"
          />
        </label>
        <span
          v-if="
            !surgeryToolbarSimplified &&
            (slotSelectionEnabled ||
              executeActionsEnabled ||
              skipActionsEnabled ||
              cancelActionsEnabled ||
              cancelSkippedActionsEnabled)
          "
          class="execute-toolbar__divider"
          aria-hidden="true"
        ></span>
        <ElButton
          v-if="executeActionsEnabled && !surgeryToolbarSimplified"
          type="primary"
          @click="handleExecuteOrders"
        >
          执行医嘱
        </ElButton>
        <ElButton
          v-if="executeActionsEnabled && !surgeryToolbarSimplified"
          type="primary"
          plain
          @click="handleToolbarBatchAdjustTime"
        >
          批量修改时间
        </ElButton>
        <ElButton
          v-if="skipActionsEnabled && !surgeryToolbarSimplified"
          type="warning"
          plain
          @click="handleSkipOrders"
        >
          不执行
        </ElButton>
        <ElButton
          v-if="cancelActionsEnabled && !surgeryToolbarSimplified"
          type="danger"
          plain
          @click="handleCancelExecute"
        >
          取消执行
        </ElButton>
        <ElButton
          v-if="cancelSkippedActionsEnabled && !surgeryToolbarSimplified"
          type="warning"
          plain
          @click="handleCancelSkipped"
        >
          取消不执行
        </ElButton>
        <ElButton
          v-if="!surgeryToolbarSimplified"
          plain
          :disabled="patients.length < 1"
          @click="handleOpenPrintDrawer"
        >
          打印
        </ElButton>
        <ElButton
          v-if="!surgeryToolbarSimplified"
          plain
          :disabled="patients.length < 1"
          @click="handleValidateExecuteTimesBeforeOpened"
        >
          校验执行时间
        </ElButton>
        <ElButton
          v-if="surgeryToolbarSimplified"
          plain
          :loading="listFetching || surgeryPricing.pricingChildrenLoading"
          @click="handleRunFilterQuery"
        >
          查询
        </ElButton>
      </div>
    </section>

    <!-- 第2行：条件筛选；手术站整行隐藏（查询已上移） -->
    <section
      v-if="!surgeryToolbarSimplified"
      class="execute-toolbar-filter flex w-full flex-wrap items-center gap-x-3 gap-y-2 border-b border-solid border-[var(--el-border-color-lighter)] bg-[var(--el-fill-color-blank)] px-2 py-1.5"
    >
      <template v-if="!hideProjectTypeFilter">
        <span class="shrink-0 text-sm text-[var(--el-text-color-regular)]">项目类型</span>
        <ElCheckboxGroup
          v-model="selectedProjectTypes"
          class="execute-project-type-checkboxes inline-flex min-w-0 flex-wrap items-center gap-x-3"
        >
          <ElCheckbox
            v-for="opt in projectTypeOptions"
            :key="opt.value"
            :value="opt.value"
            :label="opt.value"
          >
            {{ opt.label }}
          </ElCheckbox>
        </ElCheckboxGroup>
        <span class="execute-toolbar__divider" aria-hidden="true"></span>
      </template>
      <ElRadioGroup
        v-model="activeTimeType"
        class="execute-time-type-radio inline-flex shrink-0 flex-wrap items-center gap-3"
      >
        <ElRadio label="all">全部</ElRadio>
        <ElRadio label="long">长期</ElRadio>
        <ElRadio label="temp">临时</ElRadio>
      </ElRadioGroup>
      <span class="execute-toolbar__divider" aria-hidden="true"></span>
      <span class="shrink-0 text-sm text-[var(--el-text-color-regular)]">截止时间</span>
      <ElDatePicker
        v-model="executeDeadline"
        type="datetime"
        value-format="YYYY-MM-DD HH:mm:ss"
        format="YYYY-MM-DD HH:mm:ss"
        placeholder="请选择截止时间"
        class="execute-datetime"
        :clearable="false"
        :default-time="executeDeadlineDefaultTime"
        @change="onExecuteDeadlineChange"
      />
      <ElButton plain @click="handleRunFilterQuery">查询</ElButton>
    </section>

    <section v-if="visibleCards.length > 0" class="min-h-0 flex-1 overflow-auto p-2.5">
      <ElCollapse v-model="expandedPatientIds" class="patient-collapse">
        <ElCollapseItem
          v-for="card in visibleCards"
          :key="card.patient.id"
          :name="card.patient.id"
          class="patient-order-card mb-2.5 rounded-lg border border-solid border-[var(--el-border-color-lighter)] bg-[var(--el-bg-color)] last:mb-0"
        >
          <template #title>
            <NurseStationPatientOrderCollapseTitle
              :patient="card.patient"
              :order-count="countOrdersWithPlanSlotsOnCard(card)"
              :order-count-label="surgeryToolbarSimplified ? '手术' : activeStatusLabel"
              :plan-slot-count="countPlanSlotsOnCard(card)"
            />
          </template>

          <div class="card-table-wrap">
            <ElTable
              v-if="card.orders.length > 0"
              :key="
                surgeryToolbarSimplified
                  ? `surgery-exec-${card.patient.id}-${surgeryTableExpandKey}`
                  : `exec-${card.patient.id}`
              "
              :data="card.orders"
              class="order-table order-table--horizontal-only order-execute-table"
              :class="{
                'order-execute-table--surgery-pricing': surgeryToolbarSimplified,
                'order-table--soft-border': !NURSE_STATION_ORDER_LIST_DEEP_BORDER,
              }"
              row-key="id"
              :default-expand-all="surgeryToolbarSimplified"
              :row-class-name="resolveExecuteRowClassName"
              @row-contextmenu="
                (row: NurseStationOrderExecuteTableRow, _column: unknown, event: Event) =>
                  openRowContextMenu(event as MouseEvent, row)
              "
            >
              <!-- 手术站：真实子行承载划价；箭头列宽压成 0 并 CSS 隐藏 -->
              <ElTableColumn
                v-if="surgeryToolbarSimplified"
                type="expand"
                width="1"
                class-name="order-execute-expand-col--hidden"
              >
                <template #default="{ row }">
                  <SurgeryOrderPricingExpand
                    :children="surgeryPricing.resolvePricingChildren(row.orderId)"
                    :can-cancel="canCancelSurgeryPricingForEncounter(row.encounterId)"
                    @cancel="surgeryPricing.handleCancelSurgeryPricingChild"
                  />
                </template>
              </ElTableColumn>
              <ElTableColumn
                align="center"
                label="状态"
                :width="surgeryToolbarSimplified ? 80 : 96"
              >
                <template #default="{ row }">
                  <div>
                    <ElTag
                      v-if="
                        resolveStatusColumnDisplay(row) &&
                        resolveStatusColumnDisplay(row) !== '—'
                      "
                      effect="light"
                      :type="getExecuteStatusTagType(row)"
                    >
                      {{ resolveStatusColumnDisplay(row) }}
                    </ElTag>
                    <span v-else class="text-[var(--el-text-color-secondary)]">—</span>
                  </div>
                </template>
              </ElTableColumn>
              <ElTableColumn
                align="center"
                label="类型"
                :width="surgeryToolbarSimplified ? 128 : 108"
                :class-name="
                  surgeryToolbarSimplified ? 'order-execute-type-col--nowrap' : undefined
                "
              >
                <template #default="{ row }">
                  <div
                    :class="{ 'order-execute-type-cell--nowrap': surgeryToolbarSimplified }"
                  >
                    <span>{{ row.orderKindLabel }}</span>
                    <template v-if="row.therapyLabel">
                      <span class="ip-advice-type-sep"> / </span>
                      <span
                        class="ip-advice-therapy-text"
                        :class="adviceTherapyTypeClass(row.therapyTypeCode)"
                      >
                        {{ row.therapyLabel }}
                      </span>
                    </template>
                  </div>
                </template>
              </ElTableColumn>
              <ElTableColumn label="医嘱内容" min-width="420">
                <template #default="{ row }">
                  <div class="nurse-order-content-wrap">
                    <div class="nurse-order-content-cell">
                      <template v-if="isExecuteMedicineOrder(row)">
                        <AdviceOrderDisplayCell
                          :row-key="row.id"
                          :content="executeOrderDisplayedContent(row)"
                          :dosage-text="row.dosage"
                          :extension="row.extension"
                          :group-items="row.groupItems"
                          :tcm-flag="row.tcmFlag === true"
                          :skin-test-outcome-code="row.skinTestOutcomeCode"
                          :skin-test-outcome-text="row.skinTestOutcomeText"
                          :urgency-text="resolveSpecimenBarcodeUrgencyText(row.priorityEnum)"
                          wrap-title
                        />
                      </template>
                      <template v-else-if="row.bindItems?.length">
                        <div class="advice-order-line-row">
                          <span
                            class="drug-main-text drug-main-text--wrap"
                            :title="executeOrderDisplayedContent(row)"
                          >
                            {{ executeOrderDisplayedContent(row) }}
                          </span>
                          <ElTag
                            v-if="resolveSpecimenBarcodeUrgencyText(row.priorityEnum)"
                            type="danger"
                            effect="dark"
                            title="加急"
                          >
                            {{ resolveSpecimenBarcodeUrgencyText(row.priorityEnum) }}
                          </ElTag>
                          <span v-if="row.dosage" class="group-drug-dose">{{ row.dosage }}</span>
                        </div>
                        <div v-if="row.extension" class="normal-drug-shared">
                          {{ row.extension }}
                        </div>
                      </template>
                      <AdviceOrderDisplayCell
                        v-else
                        :row-key="row.id"
                        :content="executeOrderDisplayedContent(row)"
                        :dosage-text="row.dosage"
                        :extension="row.extension"
                        :tcm-flag="row.tcmFlag === true"
                        :skin-test-outcome-code="row.skinTestOutcomeCode"
                        :skin-test-outcome-text="row.skinTestOutcomeText"
                        :urgency-text="resolveSpecimenBarcodeUrgencyText(row.priorityEnum)"
                        wrap-title
                      />
                      <div
                        v-if="row.bindItems?.length"
                        class="order-execute-bind-follow"
                        :class="{ 'order-execute-bind-follow--after-extension': !!row.extension }"
                      >
                        <div
                          v-for="(bind, bindIndex) in row.bindItems"
                          :key="resolveExecuteBindItemKey(bind, bindIndex)"
                          class="order-execute-bind-attach-row"
                        >
                          <span class="order-execute-bind-tag">带</span>
                          <span
                            class="order-execute-bind-name"
                            :title="resolveExecuteBindItemDisplayText(bind)"
                          >
                            {{ resolveExecuteBindItemDisplayText(bind) }}
                          </span>
                          <div class="order-execute-bind-qty-group">
                            <ElInputNumber
                              v-if="bindQuantityEditable"
                              class="order-execute-bind-qty-input"
                              :model-value="resolveExecuteBindQuantityValue(bind)"
                              :min="0"
                              :step="1"
                              :precision="0"
                              :controls="false"
                              @update:model-value="
                                (value) =>
                                  updateBindItemQuantity(
                                    row.encounterId || card.patient.id,
                                    row,
                                    bindIndex,
                                    value,
                                  )
                              "
                            />
                            <span v-else class="order-execute-bind-qty-readonly">
                              {{ resolveExecuteBindQuantityValue(bind) }}
                            </span>
                            <span
                              v-if="resolveExecuteBindItemUnitLabel(bind)"
                              class="order-execute-bind-unit"
                            >
                              {{ resolveExecuteBindItemUnitLabel(bind) }}
                            </span>
                          </div>
                        </div>
                      </div>
                    </div>
                    <span
                      v-if="!row.groupItems?.length && row.skinTestFlag && !row.skinTestOutcomeText"
                      class="skin-test-pill"
                      title="该药品需皮试，请在皮试管理登记结果"
                    >
                      皮试
                    </span>
                  </div>
                </template>
              </ElTableColumn>
              <ElTableColumn align="center" label="开立/停嘱" width="250">
                <template #default="{ row }">
                  <div class="start-stop-cell">
                    <div class="start-stop-line start-stop-line--start">
                      <span class="start-stop-tag">开</span>
                      <span class="start-stop-text">{{ row.startTimeDisplay }}</span>
                    </div>
                    <div
                      v-if="row.stopTimeDisplay"
                      class="start-stop-line start-stop-line--stop"
                      title="停嘱时间 / 停嘱医生"
                    >
                      <span class="start-stop-tag">停</span>
                      <span class="start-stop-text">{{ row.stopTimeDisplay }}</span>
                    </div>
                  </div>
                </template>
              </ElTableColumn>
              <ElTableColumn
                v-if="NURSE_STATION_SHOW_EXECUTION_DEPT && !surgeryToolbarSimplified"
                align="center"
                label="执行科室"
                width="112"
              >
                <template #default="{ row }">
                  <span class="execute-dept-cell">{{ row.executeDeptDisplay }}</span>
                </template>
              </ElTableColumn>
              <ElTableColumn
                v-if="!surgeryToolbarSimplified"
                :label="scheduleColumnLabel"
                min-width="320"
                class-name="execute-schedule-column"
              >
                <template #default="{ row }">
                  <div
                    class="execute-schedule-cell"
                    :class="{
                      'execute-schedule-cell--collapsible': canCollapseRowSchedules(row),
                    }"
                  >
                    <div class="execute-schedule-list">
                      <!-- 跨日折叠：摘要/时点在左；三角绝对定位在单元格右侧垂直居中 -->
                      <button
                        v-if="canCollapseRowSchedules(row) && !isScheduleExpanded(row.id)"
                        type="button"
                        class="execute-schedule-fold-btn execute-schedule-fold-btn--range"
                        title="展开时点"
                        :aria-expanded="false"
                        @click.stop="toggleScheduleExpanded(row.id)"
                      >
                        <span class="execute-schedule-range">
                          {{ resolveScheduleDateRangeText(row.planSchedules) }}
                        </span>
                      </button>
                      <template v-if="!canCollapseRowSchedules(row) || isScheduleExpanded(row.id)">
                        <div
                          v-for="schedule in row.planSchedules"
                          :key="`${row.id}-${schedule.date}`"
                          class="execute-schedule-row"
                        >
                          <span class="execute-schedule-date">{{ schedule.date }}</span>
                          <div class="execute-schedule-slots">
                            <template v-if="isCardSlotSelectionEnabled(card.patient)">
                              <template v-for="slot in schedule.slots" :key="slot.slotKey">
                                <span
                                  v-if="slotTimeEditingByKey[slot.slotKey]"
                                  class="execute-slot-time-edit-wrap"
                                >
                                  <ElTimePicker
                                    :ref="(el) => bindSlotTimePickerRef(slot.slotKey, el)"
                                    :model-value="resolveSlotEditDisplayHHmm(slot)"
                                    format="HH:mm"
                                    value-format="HH:mm"
                                    :clearable="false"
                                    teleported
                                    class="execute-slot-time-edit"
                                    style="width: 64px; height: 24px"
                                    @update:model-value="
                                      (v: string | null) => handleSlotInlineTimeChange(slot, v)
                                    "
                                    @visible-change="
                                      (open: boolean) => handleSlotTimePickerVisible(slot, open)
                                    "
                                  />
                                </span>
                                <ElCheckbox
                                  v-else
                                  :model-value="!!slotSelectionByKey[slot.slotKey]"
                                  border
                                  @update:model-value="
                                    (v: boolean) => toggleSlotSelection(slot, v)
                                  "
                                  @contextmenu="
                                    (e: MouseEvent) => openSlotContextMenu(e, slot, row)
                                  "
                                >
                                  <span>{{ resolveSlotCheckboxLabel(slot) }}</span>
                                </ElCheckbox>
                              </template>
                            </template>
                            <template v-else>
                              <span
                                v-for="slot in schedule.slots"
                                :key="slot.slotKey"
                                class="execute-slot-readonly"
                              >
                                {{ slot.timeLabel }}
                              </span>
                            </template>
                          </div>
                        </div>
                      </template>
                    </div>
                    <button
                      v-if="canCollapseRowSchedules(row)"
                      type="button"
                      class="execute-schedule-fold-btn execute-schedule-fold-btn--end"
                      :title="isScheduleExpanded(row.id) ? '收起时点' : '展开时点'"
                      :aria-expanded="isScheduleExpanded(row.id)"
                      @click.stop="toggleScheduleExpanded(row.id)"
                    >
                      <ElIcon
                        class="execute-schedule-fold-caret"
                        :class="{ 'is-expanded': isScheduleExpanded(row.id) }"
                      >
                        <ArrowRight />
                      </ElIcon>
                    </button>
                  </div>
                </template>
              </ElTableColumn>
              <ElTableColumn
                v-if="surgeryToolbarSimplified"
                align="center"
                label="执行时间"
                width="178"
              >
                <template #default="{ row }">
                  <span class="surgery-execute-time-cell">{{
                    resolveSurgeryExecuteTimeDisplay(row)
                  }}</span>
                </template>
              </ElTableColumn>
              <ElTableColumn
                v-if="surgeryToolbarSimplified"
                label="操作"
                width="268"
                align="center"
                fixed="right"
              >
                <template #default="{ row }">
                  <div class="surgery-row-actions">
                    <ElButton
                      link
                      :type="
                        surgeryRowPrimaryAction(row) === 'cancelExecute'
                          ? 'danger'
                          : surgeryRowPrimaryAction(row) === 'cancelSkip'
                            ? 'warning'
                            : 'primary'
                      "
                      :disabled="surgeryRowPrimaryAction(row) === 'none'"
                      :title="surgeryRowPrimaryActionLabel(row)"
                      @click.stop="handleSurgeryRowPrimaryAction(row)"
                    >
                      {{ surgeryRowPrimaryActionLabel(row) }}
                    </ElButton>
                    <ElButton
                      link
                      type="warning"
                      :disabled="!surgeryRowCanSkip(row)"
                      title="登记为不执行"
                      @click.stop="handleSurgeryRowSkip(row)"
                    >
                      不执行
                    </ElButton>
                    <ElButton
                      link
                      type="primary"
                      :disabled="!surgeryPricing.canOpenSurgeryPricing(row)"
                      :title="
                        surgeryPricing.canOpenSurgeryPricing(row)
                          ? '为该手术医嘱划价'
                          : '请先执行手术后再划价'
                      "
                      @click.stop="surgeryPricing.openSurgeryOrderPricing(row)"
                    >
                      划价
                    </ElButton>
                    <ElButton
                      link
                      type="primary"
                      :loading="surgeryRowPrinting"
                      title="预览并打印该手术医嘱（不含普通临嘱）"
                      @click.stop="handleSurgeryRowPrint(row)"
                    >
                      打印
                    </ElButton>
                  </div>
                </template>
              </ElTableColumn>
            </ElTable>
            <div v-else class="py-6 text-center text-sm text-[var(--el-text-color-secondary)]">
              当前筛选下暂无医嘱
            </div>
          </div>
        </ElCollapseItem>
      </ElCollapse>
    </section>
    <section v-else class="flex min-h-0 min-w-0 flex-1 items-center justify-center bg-[#eef9fd]">
      <ElEmpty description="请先选择患者" />
    </section>

    <Teleport to="body">
      <ul
        v-if="slotContextMenuVisible"
        class="execute-slot-context-menu"
        :style="{ left: `${slotContextMenuX}px`, top: `${slotContextMenuY}px` }"
        @mousedown.stop
      >
        <template v-if="slotContextMenuFromSlot">
          <li
            class="execute-slot-context-menu__item"
            :class="{ 'is-disabled': !executeActionsEnabled }"
            @click="handleContextMenuAdjustCurrentTime"
          >
            修改时间
          </li>
          <li class="execute-slot-context-menu__divider"></li>
          <li
            class="execute-slot-context-menu__item"
            :class="{ 'is-disabled': !executeActionsEnabled }"
            @click="handleContextMenuExecuteCurrent"
          >
            执行
          </li>
          <li
            class="execute-slot-context-menu__item"
            :class="{ 'is-disabled': !skipActionsEnabled }"
            @click="handleContextMenuSkipCurrent"
          >
            不执行
          </li>
          <li
            class="execute-slot-context-menu__item"
            :class="{ 'is-disabled': !cancelActionsEnabled }"
            @click="handleContextMenuCancelCurrent"
          >
            取消执行
          </li>
          <li
            class="execute-slot-context-menu__item"
            :class="{ 'is-disabled': !cancelSkippedActionsEnabled }"
            @click="handleContextMenuCancelSkippedCurrent"
          >
            取消不执行
          </li>
          <li class="execute-slot-context-menu__divider"></li>
        </template>
        <li
          class="execute-slot-context-menu__item"
          :class="{ 'is-disabled': !executeActionsEnabled }"
          @click="handleContextMenuAdjustSelectedTime"
        >
          已选时点改为同一时间
        </li>
        <li class="execute-slot-context-menu__item" @click="handleContextMenuSelectAllOnRow">
          全选当前医嘱时点
        </li>
        <li class="execute-slot-context-menu__item" @click="handleContextMenuDeselectAllOnRow">
          取消全选当前医嘱时点
        </li>
        <li class="execute-slot-context-menu__divider"></li>
        <li
          class="execute-slot-context-menu__item"
          :class="{ 'is-disabled': !executeActionsEnabled }"
          @click="handleContextMenuExecuteSelected"
        >
          执行当前医嘱已选时点
        </li>
        <template v-if="contextMenuRowPrintDocType || contextMenuCanPrintSpecimenBarcode">
          <li class="execute-slot-context-menu__divider"></li>
          <li
            v-if="contextMenuRowPrintDocType"
            class="execute-slot-context-menu__item"
            :class="{ 'is-disabled': orderPrinting }"
            @click="handleContextMenuPrintLabel"
          >
            {{ contextMenuRowPrintLabel }}
          </li>
          <li
            v-if="contextMenuCanPrintSpecimenBarcode"
            class="execute-slot-context-menu__item"
            :class="{ 'is-disabled': orderPrinting }"
            @click="handleContextMenuPrintSpecimenBarcode"
          >
            打印采血贴
          </li>
        </template>
      </ul>
    </Teleport>

    <OrderExecutePrintDrawer
      v-model:visible="printDrawerVisible"
      :patients="patients"
      :execution-deadline="executeDeadline"
    />

    <InsuranceProgressDialog
      v-model="cancelExecuteProgressVisible"
      :title="cancelExecuteProgressTitle"
      :steps="cancelExecuteProgressSteps"
      :active-index="cancelExecuteProgressActiveIndex"
      :detail="cancelExecuteProgressDetail"
      :count-current="cancelExecuteProgressCountCurrent"
      :count-total="cancelExecuteProgressCountTotal"
      :count-label-text="cancelExecuteProgressCountLabelText"
    />

    <BatchPricingDialog
      v-if="surgeryToolbarSimplified"
      v-model="surgeryPricing.batchDialogVisible"
      :title="surgeryPricing.pricingModeLabel"
      :can-operate-billing="true"
      :patient-label="surgeryPricing.batchPricingPatientLabel"
      :mode-label="surgeryPricing.pricingModeLabel"
      :show-item-type-column="true"
      :supplement-order-content="surgeryPricing.supplementFeeOrderRow?.content ?? ''"
      :project-type="surgeryPricing.projectType"
      v-model:project-keyword="surgeryPricing.projectKeyword"
      v-model:positive-quantity-only="surgeryPricing.positiveQuantityOnly"
      v-model:batch-pricing-time="surgeryPricing.batchPricingTime"
      :catalog-rows="surgeryPricing.catalogRows"
      :catalog-loading="surgeryPricing.catalogLoading"
      :catalog-page-no="surgeryPricing.catalogPageNo"
      :catalog-page-size="surgeryPricing.CATALOG_PAGE_SIZE"
      :catalog-total="surgeryPricing.catalogTotal"
      :selected-items="surgeryPricing.selectedPricingItems"
      :selected-quantity-total="surgeryPricing.selectedQuantityTotal"
      :selected-amount-total="surgeryPricing.selectedAmountTotal"
      :saving="surgeryPricing.saving"
      :template-applying="surgeryPricing.pricingOrderTemplateApplying"
      @opened="surgeryPricing.handleBatchPricingDialogOpened"
      @closed="surgeryPricing.closeBatchPricingDialog"
      @catalog-search="surgeryPricing.handleCatalogSearch"
      @positive-quantity-only-change="surgeryPricing.handlePositiveQuantityOnlyChange"
      @catalog-page-change="surgeryPricing.handleCatalogPageChange"
      @project-type-change="surgeryPricing.handleProjectTypeChange"
      @catalog-row-click="surgeryPricing.handleCatalogRowClick"
      @quantity-change="surgeryPricing.handleQuantityChange"
      @band-kind-change="surgeryPricing.handleSelectedBandKindChange"
      @remove-item="surgeryPricing.removeSelectedPricingItem"
      @clear-selected="surgeryPricing.clearSelectedPricingItems"
      @submit="surgeryPricing.submitSurgerySupplementPricing"
      @cancel="surgeryPricing.closeBatchPricingDialog"
      @template-select="surgeryPricing.handlePricingOrderTemplateSelect"
    />
  </div>
</template>

<style scoped lang="scss">
@use '../components/nurse-station-patient-order-list.scss';

.execute-datetime {
  width: 200px;
  max-width: 100%;
}

.execute-project-type-checkboxes :deep(.el-checkbox) {
  margin-right: 0;
  height: auto;
  align-items: center;
}

.execute-toolbar__divider {
  display: inline-block;
  width: 1px;
  height: 20px;
  margin: 0 2px;
  background: var(--el-border-color-lighter);
  flex-shrink: 0;
}

.surgery-row-actions {
  align-items: center;
  display: inline-flex;
  flex-wrap: nowrap;
  gap: 4px;
  justify-content: center;
  white-space: nowrap;
}

.surgery-execute-time-cell {
  color: var(--el-text-color-regular);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  line-height: 1.4;
}

/** 手术站类型列：禁止「手术 / 临时」折成两行 */
.order-execute-type-cell--nowrap {
  white-space: nowrap;
}

.order-execute-table--surgery-pricing :deep(.order-execute-type-col--nowrap .cell) {
  white-space: nowrap;
}

/** 手术站：隐藏展开箭头，子行左缩进对齐「医嘱内容」列（状态80+类型128） */
.order-execute-table--surgery-pricing :deep(.order-execute-expand-col--hidden) {
  padding: 0 !important;
  width: 0 !important;
  border-right: none !important;
}

.order-execute-table--surgery-pricing :deep(.order-execute-expand-col--hidden .cell) {
  display: none;
  padding: 0 !important;
  width: 0 !important;
}

.order-execute-table--surgery-pricing :deep(.el-table__expanded-cell) {
  background: var(--el-fill-color-blank) !important;
  /* 左对齐医嘱内容（状态80+类型128）；右侧贴齐开立/执行/操作列，不再额外右缩 */
  padding: 2px 0 8px 208px !important;
}

.order-execute-table--surgery-pricing :deep(.nurse-order-content-cell) {
  gap: 2px;
}

.order-execute-table--surgery-pricing :deep(.surgery-advice-block__title) {
  font-size: 16px;
  font-weight: 700;
}

.order-execute-table--surgery-pricing :deep(.advice-order-extension-row--surgery) {
  border-top: 1px dashed #cbd5e1;
  margin-top: 4px;
  padding-top: 6px;
}

.execute-time-type-radio :deep(.el-radio) {
  margin-right: 0;
  height: auto;
  align-items: center;
}

/** 状态 Segment：选中用 plain 浅底描边，避免实心蓝抢主操作 */
.execute-filter-segment :deep(.el-radio-button__inner) {
  color: var(--el-text-color-regular);
  background-color: var(--el-fill-color-blank);
  border-color: var(--el-border-color);
  box-shadow: none !important;
}

.execute-filter-segment :deep(.el-radio-button.is-active .el-radio-button__inner) {
  color: var(--el-color-primary);
  background-color: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-5);
  box-shadow: none !important;
}

.execute-filter-segment :deep(.el-radio-button:not(.is-active) .el-radio-button__inner:hover) {
  color: var(--el-color-primary);
}

/* 开立/停嘱分行；停嘱行用危险色加粗醒目（BR-IP-ORD-031） */
.start-stop-cell {
  display: inline-flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  text-align: left;
  line-height: 1.35;
}

.start-stop-line {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  white-space: nowrap;
  font-size: 13px;
}

.start-stop-tag {
  flex-shrink: 0;
  min-width: 16px;
  height: 16px;
  padding: 0 3px;
  border-radius: 3px;
  font-size: 11px;
  line-height: 16px;
  text-align: center;
  font-weight: 600;
}

.start-stop-line--start {
  color: var(--el-text-color-regular);
}

.start-stop-line--start .start-stop-tag {
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color);
}

.start-stop-line--stop {
  color: var(--el-color-danger);
  font-weight: 600;
}

.start-stop-line--stop .start-stop-tag {
  color: var(--el-color-white);
  background: var(--el-color-danger);
}

.start-stop-text {
  white-space: nowrap;
}

.execute-slot-readonly {
  display: inline-flex;
  align-items: center;
  padding: 0 6px;
  height: 24px;
  border: 1px solid #8a8a8a;
  border-radius: var(--el-border-radius-small);
  font-size: 14px;
  color: var(--el-text-color-regular);
}

/*
 * 多日时点折叠：三角相对整格 td 固定右上角（不跟内容块走）。
 * .cell 设 static，绝对定位才能锚到 td，展开/收起才不漂。
 */
.order-execute-table :deep(td.execute-schedule-column.el-table__cell) {
  position: relative;
  vertical-align: top;
}

.order-execute-table :deep(td.execute-schedule-column > .cell) {
  position: static;
  padding-right: 20px;
}

.execute-schedule-cell {
  min-width: 0;
}

.execute-schedule-cell--collapsible .execute-schedule-list {
  min-width: 0;
}

.execute-schedule-fold-btn {
  display: inline-flex;
  align-items: center;
  margin: 0;
  padding: 0;
  border: none;
  background: transparent;
  color: var(--el-text-color-regular);
  font-size: 14px;
  line-height: 24px;
  cursor: pointer;
  user-select: none;

  &:hover {
    color: var(--el-color-primary);
  }
}

.execute-schedule-fold-btn--range {
  justify-content: flex-start;
  width: 100%;
  text-align: left;
}

.execute-schedule-fold-btn--end {
  position: absolute;
  top: 10px;
  right: 6px;
  z-index: 1;
  height: 24px;
  padding: 0 2px;
}

.execute-schedule-fold-caret {
  flex: 0 0 auto;
  font-size: 12px;
  transition: transform 0.15s ease;

  &.is-expanded {
    transform: rotate(90deg);
  }
}

.execute-schedule-range {
  white-space: nowrap;
}

.execute-slot-context-menu {
  position: fixed;
  z-index: 4000;
  margin: 0;
  padding: 4px 0;
  min-width: 200px;
  list-style: none;
  background: var(--el-bg-color-overlay);
  border: 1px solid var(--el-border-color-light);
  border-radius: 4px;
  box-shadow: var(--el-box-shadow-light);
  user-select: none;
}

.execute-slot-context-menu__item {
  padding: 7px 16px;
  font-size: 13px;
  line-height: 1.4;
  color: var(--el-text-color-primary);
  cursor: pointer;
  white-space: nowrap;

  &:hover:not(.is-disabled) {
    background: var(--el-color-primary-light-9);
    color: var(--el-color-primary);
  }

  &.is-disabled {
    color: var(--el-text-color-disabled);
    cursor: not-allowed;
  }
}

.execute-slot-context-menu__divider {
  height: 1px;
  margin: 4px 0;
  background: var(--el-border-color-lighter);
}

.order-execute-bind-follow {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.order-execute-bind-follow:not(.order-execute-bind-follow--after-extension) {
  border-top: 1px dashed #cbd5e1;
  padding-top: 3px;
}

.order-execute-bind-attach-row {
  align-items: center;
  display: flex;
  font-size: 12px;
  gap: 6px;
  min-width: 0;
}

.order-execute-bind-tag {
  color: #2563eb;
  flex-shrink: 0;
}

.order-execute-bind-name {
  color: var(--el-text-color-primary);
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.order-execute-bind-qty-group {
  align-items: center;
  display: inline-flex;
  flex-shrink: 0;
  gap: 2px;
  margin-left: auto;
}

.order-execute-bind-qty-input {
  width: 48px;
}

.order-execute-bind-qty-input :deep(.el-input__wrapper) {
  background: var(--el-fill-color-blank);
  box-shadow: 0 0 0 1px var(--el-border-color-lighter) inset;
  padding: 0 4px;
}

.order-execute-bind-qty-input :deep(.el-input__inner) {
  color: var(--el-text-color-regular);
  font-size: 12px;
  height: 22px;
  text-align: center;
}

.order-execute-bind-qty-readonly,
.order-execute-bind-unit {
  color: var(--el-text-color-regular);
  white-space: nowrap;
}

/** 执行列表：行分隔更清晰，方便整行右键定位 */
.order-execute-table :deep(.el-table__body tr) {
  cursor: context-menu;
}

.order-execute-table :deep(.el-table__body td.el-table__cell) {
  border-bottom: 1px solid var(--ns-order-row-border, #8a8a8a);
  padding-top: 6px;
  padding-bottom: 6px;
}

/** 院点关闭加深时回落 EP 默认行线 */
.order-execute-table.order-table--soft-border :deep(.el-table__body td.el-table__cell) {
  border-bottom: 1px solid var(--el-border-color);
}

.order-execute-table :deep(.el-table__body tr:hover > td.el-table__cell) {
  background-color: var(--el-color-primary-light-9) !important;
}

/** 待执行行：浅蓝底（light-8，比 light-9 略深）；悬停不变色 */
.order-execute-table :deep(.order-execute-row--pending) {
  --el-table-tr-bg-color: var(--el-color-primary-light-8);

  td.el-table__cell {
    background: var(--el-color-primary-light-8) !important;
  }

  &.el-table__row--striped td.el-table__cell,
  td.el-table-fixed-column--left,
  td.el-table-fixed-column--right {
    background: var(--el-color-primary-light-8) !important;
  }

  &:hover > td.el-table__cell {
    background-color: var(--el-color-primary-light-8) !important;
  }
}

/** 停嘱行：浅红底；悬停不变色 */
.order-execute-table :deep(.order-execute-row--halted) {
  --el-table-tr-bg-color: var(--el-color-danger-light-7);

  td.el-table__cell {
    background: var(--el-color-danger-light-7) !important;
  }

  &.el-table__row--striped td.el-table__cell,
  td.el-table-fixed-column--left,
  td.el-table-fixed-column--right {
    background: var(--el-color-danger-light-7) !important;
  }

  &:hover > td.el-table__cell {
    background-color: var(--el-color-danger-light-7) !important;
  }
}
</style>
