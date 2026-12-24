<script setup lang="ts">
import type {
  DispensePrescriptionBlock,
  DispensePrescriptionItemRow,
  DispenseQueuePatient,
  DispenseRxKindBadgeCounts,
  DispenseRxTableRow,
} from './components/types';

import type {
  EncounterMedicationDispenseSlipRowDto,
  PendingDispenseEncounterQueueRowDto,
  PractitionerOptionDto,
} from '#/api/outpatient-pharmacy-dispense/outpatient-pharmacy-dispense.types';

import { computed, nextTick, onBeforeUnmount, onDeactivated, onMounted, ref, watch } from 'vue';

import { useDebounceFn } from '@vueuse/core';
import { ElMessage, ElMessageBox } from 'element-plus';

import {
  httpDispenseOutpatientMedications,
  httpLoadPharmacyDispensePageInit,
  httpPageEncounterMedicationDispenseSlips,
  httpPagePendingDispenseEncounterQueue,
  httpSavePrepareOutpatientMedicationDispense,
} from '#/api/outpatient-pharmacy-dispense/outpatient-pharmacy-dispense.http';
import { createAutoReviewAfterDispenseApi } from '#/api/pharmacy/prescription-review';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { fetchEncounterTcmDiagnosisDisplayText } from '#/components/doctor-station/diagnosis/services/fetch-encounter-tcm-diagnosis-text';
import StationTriPaneLayout from '#/components/layouts/station-tri-pane-layout.vue';
import { useCompactViewport } from '#/composables/use-compact-viewport';
import { usePrintClientWarmup } from '#/composables/use-print-client-warmup';
import { PHARMACY_DISPENSE_SIDEBAR_WIDTH_PX } from '#/constants/layout/viewport-breakpoints';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { formatLocalDateYmd, getDateRangeQuick } from '#/utils/format/date-range-quick';
import {
  DISPENSE_TRACE_CACHE_SCENE,
  readDispenseTraceCache,
  removeDispenseTraceCacheLines,
  writeDispenseTraceCache,
} from '#/utils/medication/dispense-trace-cache';
import {
  readAutoPrintPrescriptionPreference,
  writeAutoPrintPrescriptionPreference,
} from '#/utils/medication/auto-print-prescription-preference';
import {
  readAutoReviewPreference,
  writeAutoReviewPreference,
} from '#/utils/medication/auto-review-preference';
import {
  resolvePreparerSelection,
  writePreparerPreference,
} from '#/utils/medication/preparer-preference';
import { PRINT_SCENARIO } from '#/utils/print/constants/print-scenario';
import { printOutpatientTcmPrescription } from '#/utils/print/print-outpatient-tcm-prescription';
import { resolveOutpatientPrescriptionPrintScenario } from '#/utils/print/resolve-outpatient-prescription-scenario';
import { groupSlipRowsByPrescriptionNo, print } from '#/utils/print/runtime';
import {
  isDispenseScannedTraceInsufficient,
  loadRemainingSplitByTraceNos,
  splitTraceNoCommaString,
} from '#/utils/trace';
import { MSFX_HIS_SCENE } from '#/msfx/constants';

import DispenseQueuePanel from './components/dispense-queue-panel.vue';
import DispenseRxCenter from './components/dispense-rx-center.vue';
import { flattenPrescriptionBlocks } from './components/dispense-rx-helpers';
import TraceScanDialog from './components/trace-scan-dialog.vue';
import {
  isAlreadyPreparedDispenseStatus,
  isBatchDispenseActionableStatus,
  PENDING_DISPENSE_STATUS_FILTER,
} from './services/dispense-batch-workflow';
import {
  filterInventoryByLockedPharmacy,
  isInventoryPickInOptions,
  resolveFifoInventoryPickValue,
  resolveLotPickOptionsForDispenseLine,
} from './services/dispense-lot-pick';
import { loadActiveStoreOptionsByPharmacyIds } from './services/dispense-store-pick';
import { decodeInventoryPick, encodeInventoryPick } from './services/inventory-pick-codec';
import {
  mapPendingQueueRowToPatient,
  mapSlipRowsToPrescriptionBlocks,
} from './services/map-api-to-dispense-ui';
import {
  computeRxKindSummaryFromSlips,
  filterSlipRowsByRxKind,
} from './services/resolve-default-rx-kind';
import { useOutpatientDispenseQueuePoll } from './use-outpatient-dispense-queue-poll';
import {
  resolveDispenseOperationSplitQty,
  resolveDispenseRequiredTraceCount,
} from './services/resolve-dispense-trace-scan-inventory';

defineOptions({
  name: 'PharmacyDispenseOutpatient',
});

usePrintClientWarmup();

/** 左侧队列宽：≥1680 default 264，<1680 compact 228 */
const { pickPreset } = useCompactViewport();
const leftAsideWidthPx = pickPreset(PHARMACY_DISPENSE_SIDEBAR_WIDTH_PX);
const leftTrack = computed(() => `${leftAsideWidthPx.value}px`);

const keyword = ref('');
/** 发药队列默认近一周（筛结算 ChargeItem.entered_date） */
const QUEUE_DEFAULT_SPAN_DAYS = 7;
const queueDateRange = ref<[string, string] | null>(
  getDateRangeQuick({ strategy: 'rolling-days', spanDays: QUEUE_DEFAULT_SPAN_DAYS }),
);
const selectedPatientId = ref<null | string>(null);
const activeRxKind = ref<'herbal' | 'western'>('western');
const rxKindBadgeCounts = ref<DispenseRxKindBadgeCounts>({ western: 0, herbal: 0 });
const selectedPrescriptionId = ref<null | string>(null);
const selectedDispenserId = ref<string | undefined>(undefined);
/** 发药核发成功后是否自动写入合理点评（按登录用户缓存在本机）。 */
const autoReviewEnabled = ref(readAutoReviewPreference());
/** 发药核发成功后是否自动打印本次处方（按登录用户缓存在本机）。 */
const autoPrintPrescriptionEnabled = ref(readAutoPrintPrescriptionPreference());

const rxCenterRef = ref<InstanceType<typeof DispenseRxCenter> | null>(null);

/** 处方单视图：就诊下全部中西药处方块（与表格当前 tab 的 slip 列表无关） */
const sheetViewBlocks = ref<DispensePrescriptionBlock[]>([]);
/** 处方单视图：中医主诊断展示（病证合并） */
const sheetTcmDiagnosisText = ref('');
const sheetLoading = ref(false);

const traceScanVisible = ref(false);
/** 批量扫码弹窗明细：打开时按当前勾选处方截取 */
const traceScanDialogLines = ref<DispensePrescriptionItemRow[]>([]);
const traceCodeByLineId = ref<Record<string, string>>({});
/** 表格每行选中的库房×批号（仅待发且有 inventory 候选时出现下拉） */
const inventoryPickByLineId = ref<Record<string, string>>({});
/** 表格每行选中的发放货位（库房启用货位时） */
const storePickByLineId = ref<Record<string, string>>({});
/** 发放库房 id → 启用货位下拉 */
const locationStoreOptionsByPharmacyId = ref<
  Record<string, { label: string; value: string }[]>
>({});

const OUTPATIENT_TRACE_CACHE_SCENE = DISPENSE_TRACE_CACHE_SCENE.outpatient;

const dispenserOptions = ref<{ label: string; value: string }[]>([]);
const queueScope = ref<'completed' | 'pending'>('pending');

const queuePatients = ref<DispenseQueuePatient[]>([]);
/** 当前就诊下全量发放行（未按中西药 tab 过滤，供角标与 tab 切换复用） */
const allSlipRowsForEncounter = ref<EncounterMedicationDispenseSlipRowDto[]>([]);
const slipRows = ref<EncounterMedicationDispenseSlipRowDto[]>([]);

const queueLoading = ref(false);
/** 首次队列请求结束后才开始静默轮询 */
const queueBootstrapped = ref(false);
/** 队列请求序号：后发的手动刷新覆盖尚未返回的轮询 */
let queueRequestSeq = 0;
const slipLoading = ref(false);
const batchSubmitting = ref(false);
const printSubmitting = ref(false);
const initLoading = ref(false);

const selectedPatient = computed(() => {
  const id = selectedPatientId.value;
  if (!id) return null;
  return queuePatients.value.find((p) => p.id === id) ?? null;
});

const filteredQueuePatients = computed(() => {
  const range = queueDateRange.value;
  const startDay = normalizeQueueDay(range?.[0]);
  const endDay = normalizeQueueDay(range?.[1]);
  if (!startDay || !endDay) {
    return queuePatients.value;
  }
  // 与后端「就诊 startTime」同轴：按卡片就诊日再收一层，避免后端未重启时日期控件看似无效
  return queuePatients.value.filter((p) => {
    const visitDay = normalizeQueueDay(p.visitTimeLabel);
    if (!visitDay) {
      return true;
    }
    return visitDay >= startDay && visitDay <= endDay;
  });
});

/** 日期控件值统一为 YYYY-MM-DD（兼容 Date / ISO / 展示串） */
function normalizeQueueDay(raw: Date | null | string | undefined): string {
  if (raw == null || raw === '') {
    return '';
  }
  if (raw instanceof Date) {
    if (Number.isNaN(raw.getTime())) {
      return '';
    }
    return formatLocalDateYmd(raw);
  }
  const text = String(raw).trim();
  const ymd = text.slice(0, 10);
  if (/^\d{4}-\d{2}-\d{2}$/.test(ymd)) {
    return ymd;
  }
  return '';
}

const prescriptionBlocks = computed(() => {
  if (!selectedPatientId.value) return [];
  return mapSlipRowsToPrescriptionBlocks(
    slipRows.value,
    locationStoreOptionsByPharmacyId.value,
  );
});

const prescriptionList = computed(() => flattenPrescriptionBlocks(prescriptionBlocks.value));

const prescriptionListWithTrace = computed(() =>
  prescriptionList.value.map((row) => {
    // 已发药：只信服务端落库码，禁止本地扫码缓存盖住（否则弹窗码与主档扣减不一致）
    if (row.status === 'completed') {
      return row;
    }
    return {
      ...row,
      traceCode: traceCodeByLineId.value[row.id] ?? row.traceCode,
    };
  }),
);

const displayTableRows = computed<DispenseRxTableRow[]>(() => {
  const rows = prescriptionListWithTrace.value;
  const out: DispenseRxTableRow[] = [];
  if (rows.length > 0) {
    out.push({ id: 'rx-gap-after-header', rowKind: 'spacer' });
  }
  rows.forEach((r, idx) => {
    out.push(r);
    if (r.isLastInRx && idx < rows.length - 1) {
      out.push({ id: `rx-gap-${r.rxId}-${idx}`, rowKind: 'spacer' });
    }
  });
  return out;
});

/** 进入页时拉初始化数据（调配药师候选等） */
async function loadPageInit() {
  initLoading.value = true;
  try {
    const res = await httpLoadPharmacyDispensePageInit({
      pageNo: 1,
      pageSize: 100,
    });
    const page = res.preparerCandidatePage;
    const { content: list } = parsePagedRowsFromApiData<PractitionerOptionDto>(page ?? {});
    dispenserOptions.value = list.map((p) => ({
      value: String(p.practitionerId),
      label: p.displayName?.trim() || String(p.practitionerId),
    }));
    // 优先回填当前用户上次选择的调配药师，否则默认首项
    if (!selectedDispenserId.value) {
      selectedDispenserId.value = resolvePreparerSelection(dispenserOptions.value);
    }
  } catch {
    dispenserOptions.value = [];
  } finally {
    initLoading.value = false;
  }
}

/** 用户变更调配药师时写入本地偏好，供下次进入页回填 */
watch(selectedDispenserId, (id) => {
  writePreparerPreference(id);
});

/** 自动点评开关变更：写入本机缓存，并提示开/关后的发药行为 */
watch(autoReviewEnabled, (enabled) => {
  writeAutoReviewPreference(enabled);
  if (enabled) {
    ElMessage.success('已开启发药完成自动点评：核发成功后将自动写入合理用药点评');
    return;
  }
  ElMessage.info('已关闭发药完成自动点评：核发成功后需到处方点评页手工点评');
});

/** 自动打印处方开关变更：写入本机缓存，并提示开/关后的发药行为 */
watch(autoPrintPrescriptionEnabled, (enabled) => {
  writeAutoPrintPrescriptionPreference(enabled);
  if (enabled) {
    ElMessage.success('已开启发药后自动打印处方：单张或批量核发成功后将自动打印对应处方');
    return;
  }
  ElMessage.info('已关闭发药后自动打印处方：核发成功后需手工打印');
});

/**
 * 按当前筛选拉取就诊队列。
 * @returns 日期无效时返回 null；成功返回患者列表
 */
async function fetchQueuePatients(options?: { silentPoll?: boolean }) {
  const range = queueDateRange.value;
  const startDay = normalizeQueueDay(range?.[0]);
  const endDay = normalizeQueueDay(range?.[1]);
  if (!startDay || !endDay) {
    return null;
  }
  // 控件偶发回写 Date：仅手动刷新写回规范字符串，避免轮询触发日期 watch 再刷一遍
  if (!options?.silentPoll && (range?.[0] !== startDay || range?.[1] !== endDay)) {
    queueDateRange.value = [startDay, endDay];
  }
  const dispenseStatusEnumIn =
    queueScope.value === 'pending' ? [...PENDING_DISPENSE_STATUS_FILTER] : ['COMPLETED'];
  const res = await httpPagePendingDispenseEncounterQueue(
    {
      startDate: `${startDay} 00:00:00`,
      endDate: `${endDay} 23:59:59`,
      keyword: keyword.value.trim() || undefined,
      dispenseStatusEnumIn,
      pageNo: 1,
      pageSize: 50,
    },
    options?.silentPoll ? { silentPoll: true } : undefined,
  );
  const { content: rows } = parsePagedRowsFromApiData<PendingDispenseEncounterQueueRowDto>(res);
  return rows.map((r) => mapPendingQueueRowToPatient(r));
}

/**
 * 队列刷新成功后：当前选中就诊仍在新队列中时，同步重拉 IF-OPP-03 明细与笺面。
 * 解决同诊后续缴费晋升的处方仍卡在旧 slip（局部刷新只见 1 张、整页 F5 才全）的问题。
 *
 * @param queueList 本轮新队列；选中人不在其中则跳过（交由 filteredQueuePatients watch 清选中）
 * @param options.silent 静默轮询：不闪 loading，失败保留上一帧明细
 */
async function refreshSelectedEncounterAfterQueueReload(
  queueList: DispenseQueuePatient[],
  options?: { silent?: boolean },
) {
  const enc = selectedPatientId.value;
  if (!enc) {
    return;
  }
  // 选中就诊已不在新队列：不再拉明细，避免用过期 encounter 覆盖
  if (!queueList.some((p) => p.id === enc)) {
    return;
  }
  await reloadEncounterSlipsFromServer(false, options);
  await loadAllPrescriptionBlocksForSheet(options);
}

/** 按时间范围、队列类型与关键字拉取就诊队列；成功后若仍选中就诊则同步重拉处方明细 */
async function reloadQueue() {
  const seq = ++queueRequestSeq;
  queueLoading.value = true;
  try {
    const list = await fetchQueuePatients();
    if (seq !== queueRequestSeq) {
      return;
    }
    const next = list ?? [];
    queuePatients.value = next;
    // 手动刷新/搜索：当前人仍在队列时一并重拉明细与笺面
    await refreshSelectedEncounterAfterQueueReload(next);
  } catch {
    if (seq !== queueRequestSeq) {
      return;
    }
    queuePatients.value = [];
  } finally {
    if (seq === queueRequestSeq) {
      queueLoading.value = false;
    }
    queueBootstrapped.value = true;
  }
}

/**
 * 静默重拉当前筛选下的患者队列（无 loading、失败保留上一帧）。
 * 选中患者仍在列表中时不改 selectedPatientId，并静默重拉其处方明细。
 */
async function silentReloadQueue() {
  if (queueLoading.value || batchSubmitting.value) {
    return;
  }
  const seq = ++queueRequestSeq;
  try {
    const list = await fetchQueuePatients({ silentPoll: true });
    if (seq !== queueRequestSeq || list == null) {
      return;
    }
    queuePatients.value = list;
    // 静默轮询：当前人仍在队列时无 loading 重拉明细，避免同诊后缴处方卡旧帧
    await refreshSelectedEncounterAfterQueueReload(list, { silent: true });
  } catch {
    // 轮询失败静默忽略，保留上一帧队列与选中
  }
}

useOutpatientDispenseQueuePoll({
  queueBootstrapped,
  queueLoading,
  silentReloadQueue,
});

const debouncedReloadQueue = useDebounceFn(() => {
  void reloadQueue();
}, 400);

function applySlipRowsForActiveKind(all: EncounterMedicationDispenseSlipRowDto[]) {
  slipRows.value = filterSlipRowsByRxKind(all, activeRxKind.value);
}

/**
 * 拉取当前就诊发放明细（单次请求）：更新角标缓存，并按需切换默认 tab 或刷新当前 tab 列表。
 * @param resetRxKind 切换就诊/队列范围时为 true，按数据推断默认中西药 tab
 * @param options.silent 静默重拉：不闪 loading；失败保留上一帧（供队列轮询）
 */
/** 按 slip 行上的发放库房刷新货位下拉缓存 */
async function refreshLocationStoreOptionsForSlips(
  slipList: EncounterMedicationDispenseSlipRowDto[],
) {
  const locationIds = slipList
    .map((r) => String(r.dispenseLocationId ?? '').trim())
    .filter(Boolean);
  locationStoreOptionsByPharmacyId.value =
    await loadActiveStoreOptionsByPharmacyIds(locationIds);
}

async function reloadEncounterSlipsFromServer(
  resetRxKind = false,
  options?: { silent?: boolean },
) {
  const enc = selectedPatientId.value;
  if (!enc) {
    allSlipRowsForEncounter.value = [];
    slipRows.value = [];
    rxKindBadgeCounts.value = { western: 0, herbal: 0 };
    return;
  }
  const silent = options?.silent === true;
  if (!silent) {
    slipLoading.value = true;
  }
  try {
    const dispenseStatusEnumIn =
      queueScope.value === 'pending' ? [...PENDING_DISPENSE_STATUS_FILTER] : ['COMPLETED'];
    const res = await httpPageEncounterMedicationDispenseSlips({
      encounterId: enc,
      dispenseStatusEnumIn,
      pageNo: 1,
      pageSize: 200,
    });
    const { content: slipList } =
      parsePagedRowsFromApiData<EncounterMedicationDispenseSlipRowDto>(res);
    allSlipRowsForEncounter.value = slipList;
    await refreshLocationStoreOptionsForSlips(slipList);
    const summary = computeRxKindSummaryFromSlips(slipList);
    rxKindBadgeCounts.value = summary.badgeCounts;
    if (resetRxKind && summary.defaultKind !== activeRxKind.value) {
      activeRxKind.value = summary.defaultKind;
    } else {
      applySlipRowsForActiveKind(slipList);
    }
  } catch {
    // 静默轮询失败保留上一帧；手动刷新失败才清空，避免误显示空方
    if (!silent) {
      allSlipRowsForEncounter.value = [];
      slipRows.value = [];
    }
  } finally {
    if (!silent) {
      slipLoading.value = false;
    }
  }
}

watch(filteredQueuePatients, (list) => {
  const sid = selectedPatientId.value;
  if (!sid) return;
  if (!list.some((p) => p.id === sid)) {
    selectedPatientId.value = null;
  }
});

/** 清空表格勾选/库房/追溯等临时态（不碰处方单笺面，笺面随就诊另拉） */
function clearRxWorkbenchTransientState() {
  selectedPrescriptionId.value = null;
  traceCodeByLineId.value = {};
  inventoryPickByLineId.value = {};
  storePickByLineId.value = {};
  void nextTick(() => {
    rxCenterRef.value?.clearRxTableSelection();
  });
}

/** 将当前内存扫码/库房选择写入指定就诊的 session 缓存 */
function persistDispenseTraceCacheForEncounter(encounterId: string): void {
  const enc = String(encounterId ?? '').trim();
  if (!enc) return;
  writeDispenseTraceCache({
    scene: OUTPATIENT_TRACE_CACHE_SCENE,
    encounterId: enc,
    snap: {
      traceCodeByLineId: { ...traceCodeByLineId.value },
      inventoryPickByLineId: { ...inventoryPickByLineId.value },
      storePickByLineId: { ...storePickByLineId.value },
    },
  });
}

/** 从 session 恢复某就诊的扫码/库房选择到内存 */
function restoreDispenseTraceCacheForEncounter(encounterId: string): void {
  const enc = String(encounterId ?? '').trim();
  if (!enc) return;
  const snap = readDispenseTraceCache(OUTPATIENT_TRACE_CACHE_SCENE, enc);
  if (!snap) return;
  traceCodeByLineId.value = { ...snap.traceCodeByLineId };
  if (snap.inventoryPickByLineId) {
    inventoryPickByLineId.value = { ...snap.inventoryPickByLineId };
  }
  // 货位与批号编码成对恢复，避免空货位过滤后 ElSelect 把 JSON 搂出来
  if (snap.storePickByLineId) {
    storePickByLineId.value = { ...snap.storePickByLineId };
  }
}

/** 当前就诊有变更时防抖落盘（扫码/选库房后误切菜单可恢复） */
const debouncedPersistCurrentDispenseTrace = useDebounceFn(() => {
  const enc = String(selectedPatientId.value ?? '').trim();
  if (!enc) return;
  // 空态不落盘：换患者先清空内存时，避免误删新就诊已有 session 缓存
  if (
    Object.keys(traceCodeByLineId.value).length === 0 &&
    Object.keys(inventoryPickByLineId.value).length === 0 &&
    Object.keys(storePickByLineId.value).length === 0
  ) {
    return;
  }
  persistDispenseTraceCacheForEncounter(enc);
}, 300);

/**
 * 发药成功后仅清除本批已核发行的临时扫码/库房选择。
 * 单独发药时保留其余待发行的批量扫码结果，避免一发全清。
 *
 * @param lineIds 本批已成功核发的发放行 id
 */
function clearTransientStateForDispensedLines(lineIds: string[]) {
  if (lineIds.length === 0) return;
  const idSet = new Set(lineIds);
  const nextTrace: Record<string, string> = {};
  // 仅保留未核发行的扫码回显
  for (const [id, code] of Object.entries(traceCodeByLineId.value)) {
    if (!idSet.has(id)) nextTrace[id] = code;
  }
  traceCodeByLineId.value = nextTrace;
  const nextPick: Record<string, string> = {};
  // 仅保留未核发行的库房×批号选择
  for (const [id, pick] of Object.entries(inventoryPickByLineId.value)) {
    if (!idSet.has(id)) nextPick[id] = pick;
  }
  inventoryPickByLineId.value = nextPick;
  const nextStore: Record<string, string> = {};
  for (const [id, store] of Object.entries(storePickByLineId.value)) {
    if (!idSet.has(id)) nextStore[id] = store;
  }
  storePickByLineId.value = nextStore;
  // 同步 session：已发行从缓存剔除
  const enc = String(selectedPatientId.value ?? '').trim();
  if (enc) {
    removeDispenseTraceCacheLines({
      scene: OUTPATIENT_TRACE_CACHE_SCENE,
      encounterId: enc,
      lineIds,
    });
  }
}

/**
 * 批号下拉默认值：对齐开药 FIFO 批号+货位（单框；下拉为本库全部）。
 *
 * @param row 展开后的发药明细行
 * @returns 选项 value；无候选时 undefined
 */
function resolveDefaultInventoryPickValue(row: DispensePrescriptionItemRow): string | undefined {
  const opts = row.locationStorePickEnabled
    ? resolveLotPickOptionsForDispenseLine(row)
    : row.inventoryPickOptions;
  return resolveFifoInventoryPickValue(opts, row.batchNo, row.locationStoreId);
}

/**
 * 将处方块行的批号默认选中合并进 inventoryPickByLineId（笺面全量 / 当前 tab 共用）。
 * 默认回显开药 FIFO；失配/无候选时清掉陈旧编码，避免笺面露 JSON。
 *
 * @param lines 处方明细行
 */
function mergeDefaultInventoryPicksFromLines(
  lines: {
    id: string;
    batchNo?: string;
    locationStoreId?: string;
    dispenseLocationId?: string;
    inventoryCandidates?: DispensePrescriptionItemRow['inventoryCandidates'];
    inventoryPickOptions?: DispensePrescriptionItemRow['inventoryPickOptions'];
    locationStorePickEnabled?: boolean;
    packageSplitRatioText?: string;
    packageUnitCode?: string;
    packageUnitRatio?: number;
    splitUnitCode?: string;
    unitCode?: string;
    unitText?: string;
    doseUnitCode?: string;
    doseUnitText?: string;
  }[],
) {
  if (lines.length === 0) return;
  const next = { ...inventoryPickByLineId.value };
  for (const line of lines) {
    const row = line as DispensePrescriptionItemRow;
    const opts = row.locationStorePickEnabled
      ? resolveLotPickOptionsForDispenseLine(row)
      : row.inventoryPickOptions;
    if (!opts?.length) {
      delete next[row.id];
      continue;
    }
    const prev = next[row.id];
    // 已选手动选择且仍在候选内则保留
    if (prev && isInventoryPickInOptions(opts, prev)) continue;
    const keep = resolveDefaultInventoryPickValue(row);
    if (!keep) {
      delete next[row.id];
      continue;
    }
    next[row.id] = keep;
  }
  inventoryPickByLineId.value = next;
}

watch(selectedPatientId, (enc, prevEnc) => {
  // 换患者前：先把上一位的扫码落盘，避免误切白扫
  const prev = String(prevEnc ?? '').trim();
  if (prev) {
    persistDispenseTraceCacheForEncounter(prev);
  }
  // 换患者：清空扫码/勾选等临时态，并先清笺面避免闪上一位
  clearRxWorkbenchTransientState();
  sheetViewBlocks.value = [];
  sheetTcmDiagnosisText.value = '';
  // 再恢复新就诊已缓存的扫码（切走再回来）
  const next = String(enc ?? '').trim();
  if (next) {
    restoreDispenseTraceCacheForEncounter(next);
  }
});

watch(
  [traceCodeByLineId, inventoryPickByLineId, storePickByLineId],
  () => {
    debouncedPersistCurrentDispenseTrace();
  },
  { deep: true },
);

watch(activeRxKind, () => {
  // 切中西药 tab：只清勾选，保留另一 tab 已扫追溯码（批量扫码后可分批发药）
  selectedPrescriptionId.value = null;
  void nextTick(() => {
    rxCenterRef.value?.clearRxTableSelection();
  });
});

watch(
  prescriptionList,
  (list) => {
    if (list.length === 0) {
      selectedPrescriptionId.value = null;
      return;
    }
    const cur = selectedPrescriptionId.value;
    if (!cur || !list.some((r) => r.rxId === cur)) {
      selectedPrescriptionId.value = list[0]?.rxId ?? null;
    }
    // 合并当前 tab 批号选择；保留另一 tab 行上的已选，避免切 tab 冲掉
    const currentIds = new Set(list.map((row) => row.id));
    const next: Record<string, string> = {};
    // 先保留非当前 tab 行（另一侧中西药）的批号选择
    for (const [id, pick] of Object.entries(inventoryPickByLineId.value)) {
      if (!currentIds.has(id)) next[id] = pick;
    }
    for (const row of list) {
      const opts = row.locationStorePickEnabled
        ? resolveLotPickOptionsForDispenseLine(row)
        : row.inventoryPickOptions;
      if (!opts?.length) continue;
      const prev = inventoryPickByLineId.value[row.id];
      // 已选手动选择且仍在候选内则保留；否则对齐开药 FIFO 批号+货位
      const keep =
        prev && isInventoryPickInOptions(opts, prev) ? prev : resolveDefaultInventoryPickValue(row);
      if (!keep) continue;
      next[row.id] = keep;
    }
    inventoryPickByLineId.value = next;
  },
  { immediate: true },
);

watch(
  sheetViewBlocks,
  (blocks) => {
    // 笺面全量处方块也需默认批号，避免默认视图改批/发药缺 pick
    const lines = blocks.flatMap((b) => b.items.filter((i) => i.lineKind !== 'decoctionFee'));
    mergeDefaultInventoryPicksFromLines(lines);
  },
  { deep: false },
);

watch(
  () => [selectedPatientId.value, queueScope.value] as const,
  async ([enc, scope], old) => {
    if (!enc) {
      allSlipRowsForEncounter.value = [];
      slipRows.value = [];
      rxKindBadgeCounts.value = { western: 0, herbal: 0 };
      sheetViewBlocks.value = [];
      sheetTcmDiagnosisText.value = '';
      return;
    }
    const [oldEnc, oldScope] = old ?? [null, scope];
    const encounterChanged = enc !== oldEnc || scope !== oldScope;
    await reloadEncounterSlipsFromServer(encounterChanged);
    // 处方单为默认视图：切换就诊/队列范围后同步拉笺面数据
    await loadAllPrescriptionBlocksForSheet();
  },
);

watch(activeRxKind, () => {
  if (!selectedPatientId.value) return;
  applySlipRowsForActiveKind(allSlipRowsForEncounter.value);
});

watch(
  () => [queueDateRange.value, queueScope.value] as const,
  () => {
    void reloadQueue();
  },
);

watch(keyword, () => {
  debouncedReloadQueue();
});

watch(queueScope, () => {
  selectedPatientId.value = null;
  allSlipRowsForEncounter.value = [];
  slipRows.value = [];
  activeRxKind.value = 'western';
  rxKindBadgeCounts.value = { western: 0, herbal: 0 };
});

/** 选中卡片切换当前就诊；再次点击已选患者仍刷新处方明细（避免 ref 不变导致 watch 不触发） */
async function handleQueueCardSelect(patient: { id: string }) {
  const id = patient.id;
  if (selectedPatientId.value === id) {
    // 再点同一人：刷新明细，但扫码先落盘再恢复，避免误触清空白扫
    persistDispenseTraceCacheForEncounter(id);
    clearRxWorkbenchTransientState();
    restoreDispenseTraceCacheForEncounter(id);
    // 必须先等 IF-OPP-03 写完 allSlipRows，再装笺面；并行 void 会用旧 slip 画出发药单
    await reloadEncounterSlipsFromServer(false);
    await loadAllPrescriptionBlocksForSheet();
    return;
  }
  selectedPatientId.value = id;
}

/** 切菜单 / 停用前落盘当前就诊扫码 */
function flushCurrentDispenseTraceCache(): void {
  const enc = String(selectedPatientId.value ?? '').trim();
  if (!enc) return;
  persistDispenseTraceCacheForEncounter(enc);
}

onBeforeUnmount(() => {
  flushCurrentDispenseTraceCache();
});

onDeactivated(() => {
  flushCurrentDispenseTraceCache();
});

/** 时间范围变更：清空时回退为近一周结算窗 */
function handleQueueDateRangeChange(range: [Date | string, Date | string] | null) {
  const startDay = normalizeQueueDay(range?.[0]);
  const endDay = normalizeQueueDay(range?.[1]);
  if (startDay && endDay) {
    queueDateRange.value = [startDay, endDay];
    return;
  }
  queueDateRange.value = getDateRangeQuick({
    strategy: 'rolling-days',
    spanDays: QUEUE_DEFAULT_SPAN_DAYS,
  });
}

/**
 * 批量扫描追溯码：药品明细随当前勾选处方走（笺面勾选 / 列表明细勾选同构）。
 */
function handleBatchTraceScan() {
  const selectedIds = rxCenterRef.value?.getSelectedDispenseLineIds() ?? [];
  if (selectedIds.length === 0) {
    ElMessage.warning('请先勾选处方');
    return;
  }
  const selected = new Set(selectedIds);
  const lines = prescriptionList.value.filter((row) => {
    const sourceIds =
      row.sourceDispenseIds && row.sourceDispenseIds.length > 0 ? row.sourceDispenseIds : [row.id];
    return sourceIds.some((id) => selected.has(id));
  });
  if (lines.length === 0) {
    ElMessage.warning('所选处方暂无药品明细');
    return;
  }
  traceScanDialogLines.value = lines;
  traceScanVisible.value = true;
}

/**
 * 解析本行本次提交应带的追溯码（核发/保存配药共用，杜绝「删了又捡回旧码」）。
 *
 * <p>界面扫码态（{@code traceCodeByLineId}）里存在该行键时，就以界面为准：
 * 清空后是空串，必须原样传空，绝不能回落服务端行上的旧码——否则用户删掉的旧码
 * 会被顶回，重试发药继续按旧码做剩余盖住校验并重复报错。
 * 界面没有该行键＝用户本次未动，回落到调用方给定值（保存配药传行上原值以保持原样）。</p>
 *
 * @param lineId 发放行 id
 * @param fallback 界面未表态时的回落码；传 {@code null} 表示不改动已落库码
 * @returns 逗号串（可能是空串＝清空）；{@code null}＝不改
 */
function resolveSubmittingTraceNo(lineId: string, fallback?: null | string): string | null {
  const cache = traceCodeByLineId.value;
  // 界面有该行：以界面为准，空串即清空
  if (Object.prototype.hasOwnProperty.call(cache, lineId)) {
    return String(cache[lineId] ?? '').trim();
  }
  // 界面无该行：用户未动，按调用方给定回落（null 表示不动已落库码）
  return fallback ?? null;
}

/**
 * 发药前确认弹窗读取行追溯码：与提交同口径，避免「弹窗当成未扫、提交却捡回旧码」。
 *
 * @param lineId 发放行 id
 * @param row 发放行（仅在其自带展示码时参与回落）
 * @returns 用于盖住判定的码串；空串表示该行按未扫处理
 */
function resolveConfirmTraceRaw(
  lineId: string,
  row: { traceCode?: string | undefined },
): string {
  const submitting = resolveSubmittingTraceNo(lineId);
  // 界面已清空：按未扫处理，禁止再拿行上旧码判盖住
  if (submitting !== null) {
    return submitting;
  }
  const fromRow = String(row?.traceCode ?? '').trim();
  // 行上展示占位符视为未扫
  if (fromRow === '—') {
    return '';
  }
  return fromRow;
}

/**
 * 发药前追溯码：可不扫；已扫但剩余盖不住须弹窗确认后方可继续（BR-OPP-015 / DD §7）。
 *
 * <p>用户确认「仍继续」后：保留已扫码并提交，避免扫码落库被清掉；覆盖不足仅作软提示。</p>
 *
 * @param lineIds 待发发放行 id
 * @returns 用户确认继续或无需确认时为 true；取消则为 false
 */
async function confirmTraceCodesBeforeDispense(lineIds: string[]): Promise<boolean> {
  const rowById = new Map(prescriptionList.value.map((row) => [row.id, row]));
  // 先汇总本批已扫码，一次反查主档剩余（DD §3 / §7 盖住口径）
  const allCodes: string[] = [];
  for (const id of lineIds) {
    const row = rowById.get(id);
    if (!row) continue;
    const traceRaw = resolveConfirmTraceRaw(id, row);
    if (!traceRaw || traceRaw === '—') continue;
    allCodes.push(...splitTraceNoCommaString(traceRaw));
  }
  const remainingByTraceNo = await loadRemainingSplitByTraceNos(allCodes);

  const insufficient: string[] = [];
  for (const id of lineIds) {
    const row = rowById.get(id);
    if (!row) continue;
    const needCount = resolveDispenseRequiredTraceCount(row);
    const opSplit = resolveDispenseOperationSplitQty(row);
    const traceRaw = resolveConfirmTraceRaw(id, row);
    // 优先剩余盖住；缺数据回落个数
    if (
      !isDispenseScannedTraceInsufficient({
        traceRaw,
        operationSplitQty: opSplit,
        needCount,
        remainingByTraceNo,
      })
    ) {
      continue;
    }
    const boundCount = splitTraceNoCommaString(traceRaw).length;
    insufficient.push(
      `「${row.itemName}」已扫码剩余未盖住发药拆零（建议约 ${needCount} 码，当前 ${boundCount} 个）`,
    );
  }
  if (insufficient.length === 0) {
    return true;
  }
  try {
    await ElMessageBox.confirm(
      `${insufficient.join('\n')}\n\n确认后仍提交已扫追溯码并发药（覆盖可能不足，追溯账或不全）。`,
      '追溯码覆盖不足',
      {
        type: 'warning',
        confirmButtonText: '仍继续发药',
        cancelButtonText: '返回补扫',
      },
    );
    // 确认继续：保留已扫码写入发放行，避免「扫了又被清掉」
    return true;
  } catch {
    return false;
  }
}

/**
 * 装配处方单视图：复用当前就诊已拉好的全量 slip，再补中医诊断文案。
 * 不按中西药 tab 过滤，与原「处方查看」弹窗一致。
 *
 * @param options.silent 静默装配：不闪 loading、失败不弹错（供队列轮询）
 */
async function loadAllPrescriptionBlocksForSheet(options?: {
  silent?: boolean;
}): Promise<boolean> {
  const enc = selectedPatientId.value;
  if (!enc) {
    sheetViewBlocks.value = [];
    sheetTcmDiagnosisText.value = '';
    return false;
  }
  const silent = options?.silent === true;
  const patientId = selectedPatient.value?.patientId ?? '';
  if (!silent) {
    sheetLoading.value = true;
  }
  try {
    sheetViewBlocks.value = mapSlipRowsToPrescriptionBlocks(
      allSlipRowsForEncounter.value,
      locationStoreOptionsByPharmacyId.value,
    );
    // 队列若尚未带 genderEnumText，回落用明细行后端文案（禁止前端按 code 翻译）
    const genderText = allSlipRowsForEncounter.value
      .map((r) => r.genderEnumText?.trim() ?? '')
      .find(Boolean);
    if (genderText) {
      const queueRow = queuePatients.value.find((p) => p.id === enc);
      if (queueRow && !queueRow.genderLabel) {
        queueRow.genderLabel = genderText;
      }
    }
    sheetTcmDiagnosisText.value = patientId
      ? await fetchEncounterTcmDiagnosisDisplayText(enc, patientId)
      : '';
    return sheetViewBlocks.value.length > 0;
  } catch {
    // 静默失败保留上一帧笺面；手动失败才清空并提示
    if (!silent) {
      sheetViewBlocks.value = [];
      sheetTcmDiagnosisText.value = '';
      ElMessage.error('加载处方单失败');
    }
    return false;
  } finally {
    if (!silent) {
      sheetLoading.value = false;
    }
  }
}

/** 多选处方：每张处方号静默打印一次 */
async function handlePrintPrescriptions() {
  const selectedLineIds = rxCenterRef.value?.getSelectedDispenseLineIds() ?? [];
  if (selectedLineIds.length === 0) {
    ElMessage.warning('请先勾选要打印的处方');
    return;
  }
  const selectedSet = new Set(selectedLineIds);
  const selectedSlips = slipRows.value.filter((row) => selectedSet.has(row.dispenseId));
  await printSlipGroups(selectedSlips);
}

/**
 * 打印前补偿：slip 未返回费用性质时，回填患者队列合同展示名。
 */
function withPatientFeeNatureFallback(
  slips: EncounterMedicationDispenseSlipRowDto[],
): EncounterMedicationDispenseSlipRowDto[] {
  const fallback = selectedPatient.value?.feeNatureLabel?.trim() || '';
  if (!fallback) return slips;
  return slips.map((row) => {
    if ((row.feeNatureText ?? '').trim()) return row;
    return { ...row, feeNatureText: fallback };
  });
}

/**
 * 按 slip 组分中西药场景逐张静默打印。
 * @param options.background 为 true 时单张失败不弹排查指引，由调用方汇总提示
 * @returns printed 成功张数；total 处方分组数
 */
async function printSlipGroups(
  selectedSlips: EncounterMedicationDispenseSlipRowDto[],
  options?: { background?: boolean },
): Promise<{ printed: number; total: number }> {
  const background = options?.background === true;
  const groups = groupSlipRowsByPrescriptionNo(withPatientFeeNatureFallback(selectedSlips));
  if (groups.length === 0) {
    if (!background) {
      ElMessage.warning('未找到可打印的处方数据');
    }
    return { printed: 0, total: 0 };
  }
  const encounterId = selectedPatientId.value;
  const patientId = selectedPatient.value?.patientId ?? '';
  printSubmitting.value = true;
  let printed = 0;
  try {
    for (const group of groups) {
      const prescriptionNo = group[0]?.prescriptionNo?.trim() ?? '';
      const scenarioCode = resolveOutpatientPrescriptionPrintScenario(group);
      if (scenarioCode === PRINT_SCENARIO.outpatientTcmRx) {
        if (!encounterId || !patientId) {
          if (!background) {
            ElMessage.warning('缺少就诊或患者信息，无法打印中药处方诊断');
          }
          continue;
        }
        const result = await printOutpatientTcmPrescription({
          slipRows: group,
          encounterId,
          patientId,
          prescriptionNo: prescriptionNo || undefined,
          background,
        });
        if (result.ok) {
          printed += 1;
        }
        continue;
      }
      const result = await print({
        scenarioCode,
        source: group,
        background,
        bizRef: {
          scenarioCode,
          encounterId: encounterId ?? undefined,
          prescriptionNo: prescriptionNo || undefined,
        },
      });
      if (result.ok) {
        printed += 1;
      }
    }
    return { printed, total: groups.length };
  } finally {
    printSubmitting.value = false;
  }
}

/** 发药单视图：按单张处方块打印 */
async function handleSinglePrescriptionPrint(rxId: string) {
  const block = sheetViewBlocks.value.find((b) => b.id === rxId);
  if (!block) {
    ElMessage.warning('未找到可打印的发药单');
    return;
  }
  const lineIds = new Set(block.items.map((line) => line.id));
  const slips = allSlipRowsForEncounter.value.filter((row) => lineIds.has(row.dispenseId));
  await printSlipGroups(slips);
}

/**
 * 先保存配药再发药：PREPARATION 先配药；IN_PROGRESS/PREPARED 可直接重试发药。
 * @param lineIds 待发发放行；空则按表格勾选
 * @param confirmTitle 确认框标题
 */
async function executeDispenseForLineIds(
  lineIds: string[],
  confirmTitle = '批量发药',
): Promise<void> {
  const enc = selectedPatientId.value;
  const preparerId = selectedDispenserId.value;
  if (!enc) {
    ElMessage.warning('请先选择患者');
    return;
  }
  if (!preparerId) {
    ElMessage.warning('请选择调配药师');
    return;
  }
  if (lineIds.length === 0) {
    ElMessage.warning('请先勾选处方');
    return;
  }
  const slipById = new Map(slipRows.value.map((r) => [r.dispenseId, r]));
  // 仅保留可发药状态明细
  const actionable = lineIds.filter((id) =>
    isBatchDispenseActionableStatus(slipById.get(id)?.statusEnum),
  );
  if (actionable.length === 0) {
    ElMessage.warning('所选处方无可发药明细');
    return;
  }
  if (!(await confirmTraceCodesBeforeDispense(actionable))) {
    return;
  }
  try {
    await ElMessageBox.confirm(`确认对所选处方执行保存配药并发药？`, confirmTitle, {
      type: 'warning',
    });
  } catch {
    return;
  }
  batchSubmitting.value = true;
  try {
    const prepLines: {
      dispenseId: string;
      dispenseLocationId: string;
      locationStoreId?: string;
      lotNumber?: null | string;
      quantity: string;
      traceNo?: null | string;
    }[] = [];
    const alreadyPreparedIds: string[] = [];
    for (const id of actionable) {
      const row = slipById.get(id);
      if (!row) continue;
      if (isAlreadyPreparedDispenseStatus(row.statusEnum)) {
        alreadyPreparedIds.push(id);
        continue;
      }
      // 发放药房锁死为发药单行库房；批号来自本库候选选中项
      const lockedLocationId = String(row.dispenseLocationId ?? '').trim();
      if (!lockedLocationId) {
        ElMessage.error(`「${row.medicationName ?? '药品'}」缺少发放库房，无法发药`);
        return;
      }
      const uiLine = prescriptionList.value.find((line) => line.id === id);
      let pickRaw = inventoryPickByLineId.value[id];
      // 无手动选择时：按开药 FIFO 批号+货位对齐本库候选，再回落首项
      if (!pickRaw) {
        const lockedInv = filterInventoryByLockedPharmacy(
          row.inventoryDetailList,
          lockedLocationId,
        );
        const fifoStore = String(row.locationStoreId ?? '').trim();
        const anchoredLot = String(row.lotNumber ?? '').trim();
        const invHit =
          (anchoredLot
            ? lockedInv.find((inv) => {
                if ((inv.lotNumber?.trim() || '') !== anchoredLot) return false;
                const invStore = String(inv.locationStoreId ?? '').trim();
                return fifoStore ? invStore === fifoStore : !invStore;
              }) ?? lockedInv.find((inv) => (inv.lotNumber?.trim() || '') === anchoredLot)
            : undefined) ?? lockedInv[0];
        if (invHit) {
          pickRaw = encodeInventoryPick({
            pharmacyOrganizationId: lockedLocationId,
            locationStoreId: invHit.locationStoreId,
            lotNumber: invHit.lotNumber,
          });
        } else if (anchoredLot) {
          pickRaw = encodeInventoryPick({
            pharmacyOrganizationId: lockedLocationId,
            locationStoreId: fifoStore || undefined,
            lotNumber: anchoredLot,
          });
        } else if (uiLine) {
          pickRaw = resolveDefaultInventoryPickValue(uiLine);
        }
      }
      if (!pickRaw) {
        ElMessage.error(`请为「${row.medicationName ?? '药品'}」选择批号`);
        return;
      }
      let lotNumber: string | undefined;
      // 货位随批号编码提交；无货位则不传（挂库房级）
      let locationStoreId: string | undefined;
      try {
        const decoded = decodeInventoryPick(pickRaw);
        lotNumber = decoded.lotNumber;
        const storeFromPick = String(decoded.locationStoreId ?? '').trim();
        if (storeFromPick) {
          locationStoreId = preserveApiIdForRequest(storeFromPick) ?? storeFromPick;
        }
      } catch {
        ElMessage.error(`「${row.medicationName ?? '药品'}」批号选择无效，请重新选择`);
        return;
      }
      prepLines.push({
        dispenseId: id,
        dispenseLocationId: preserveApiIdForRequest(lockedLocationId) ?? lockedLocationId,
        locationStoreId,
        lotNumber,
        quantity: String(row.quantity),
        // 界面有该行扫码态（含清空后的空串）就以界面为准；未动过则保持行上原值
        traceNo: resolveSubmittingTraceNo(id, row.traceNo || undefined),
      });
    }
    if (prepLines.length > 0) {
      await httpSavePrepareOutpatientMedicationDispense({
        encounterId: enc,
        preparerPractitionerId: preparerId,
        lines: prepLines,
      });
      // 配药成功后同步服务端状态，避免发药失败重试时仍按 PREPARATION 重复 savePrepare
      await reloadEncounterSlipsFromServer(false);
    }
    const dispenseIds = [
      ...new Set([...alreadyPreparedIds, ...prepLines.map((l) => l.dispenseId)]),
    ];
    const res = await httpDispenseOutpatientMedications({
      encounterId: enc,
      // 核发须带当前界面最终扫码：已配药跳过 savePrepare 时否则仍按旧码扣主档
      lines: dispenseIds.map((dispenseId) => {
        // 三态：界面有该行＝按界面（空串即清空）；无该行＝null 表示不改
        return {
          dispenseId,
          traceNo: resolveSubmittingTraceNo(dispenseId),
        };
      }),
    });
    const message = res.message?.trim() || '发药提交成功';
    if (message.includes('EX-OPP-207')) {
      ElMessage.warning(message);
    } else {
      ElMessage.success(message);
    }
    // 核发成功后再自动点评、自动打印：失败只软提示，绝不影响已成功发药
    await tryAutoReviewAfterDispense(dispenseIds, slipById, preparerId);
    await tryAutoPrintAfterDispense(dispenseIds, slipById);
    // 只清本批已发，保留同患者其余待发行的批量扫码
    clearTransientStateForDispensedLines(dispenseIds);
    await reloadEncounterSlipsFromServer(false);
    await loadAllPrescriptionBlocksForSheet();
    await reloadQueue();
    await nextTick(() => {
      rxCenterRef.value?.clearRxTableSelection();
    });
  } catch {
    /* 错误提示由请求拦截器处理；同步已配药态以便用户直接重试发药 */
    await reloadEncounterSlipsFromServer(false);
    await loadAllPrescriptionBlocksForSheet();
    await reloadQueue();
  } finally {
    batchSubmitting.value = false;
  }
}

/** 工具栏批量发药：按表格勾选处方 */
async function handleBatchDispense() {
  const selectedIds = rxCenterRef.value?.getSelectedDispenseLineIds() ?? [];
  await executeDispenseForLineIds(selectedIds, '批量发药');
}

/**
 * 发药成功后按开关触发自动点评；softFailed 仅提示手工补评。
 *
 * @param dispenseIds 本批已核发行 id
 * @param slipById 核发前的发放行快照
 * @param dispenserId 调配药师（点评人）
 */
async function tryAutoReviewAfterDispense(
  dispenseIds: string[],
  slipById: Map<string, EncounterMedicationDispenseSlipRowDto>,
  dispenserId: string,
) {
  if (!autoReviewEnabled.value) {
    return;
  }
  // 本批涉及处方号去重
  const prescriptionNos: string[] = [];
  const seen = new Set<string>();
  for (const id of dispenseIds) {
    const rxNo = String(slipById.get(id)?.prescriptionNo ?? '').trim();
    if (!rxNo || seen.has(rxNo)) {
      continue;
    }
    seen.add(rxNo);
    prescriptionNos.push(rxNo);
  }
  if (prescriptionNos.length === 0) {
    return;
  }
  const dispenserIdForRequest = preserveApiIdForRequest(dispenserId);
  if (!dispenserIdForRequest) {
    ElMessage.warning('发药成功，但自动点评未写入（缺少发药人），请稍后手工点评');
    return;
  }
  try {
    const autoRes = await createAutoReviewAfterDispenseApi({
      prescriptionNos,
      dispenserId: dispenserIdForRequest,
      autoReviewEnabled: true,
    });
    if (autoRes?.softFailed) {
      ElMessage.warning('发药成功，但自动点评未写入，请稍后手工点评');
    }
  } catch {
    // 接口异常也不阻断发药成功事实
    ElMessage.warning('发药成功，但自动点评未写入，请稍后手工点评');
  }
}

/**
 * 按发放行主键拉已核发 slip，供自动打印回填发药人等核发后字段。
 * 查询失败或未命中时由调用方回落核发前快照。
 */
async function loadCompletedSlipsByDispenseIds(
  encounterId: string,
  dispenseIds: string[],
): Promise<EncounterMedicationDispenseSlipRowDto[]> {
  const idSet = new Set(dispenseIds.map((id) => String(id)));
  const res = await httpPageEncounterMedicationDispenseSlips({
    encounterId,
    dispenseStatusEnumIn: ['COMPLETED'],
    pageNo: 1,
    pageSize: 200,
  });
  const { content } = parsePagedRowsFromApiData<EncounterMedicationDispenseSlipRowDto>(res);
  return content.filter((row) => idSet.has(String(row.dispenseId)));
}

/**
 * 已核发行优先用核发后 slip，缺行回落核发前快照，保证批量每一张都能打。
 */
function mergeDispensedSlipsForPrint(
  dispenseIds: string[],
  snapshot: Map<string, EncounterMedicationDispenseSlipRowDto>,
  refreshed: EncounterMedicationDispenseSlipRowDto[],
): EncounterMedicationDispenseSlipRowDto[] {
  const refreshedById = new Map<string, EncounterMedicationDispenseSlipRowDto>();
  for (const row of refreshed) {
    refreshedById.set(String(row.dispenseId), row);
  }
  const merged: EncounterMedicationDispenseSlipRowDto[] = [];
  for (const id of dispenseIds) {
    const row = refreshedById.get(String(id)) ?? snapshot.get(id);
    if (row) {
      merged.push(row);
    }
  }
  return merged;
}

/**
 * 发药成功后按开关自动打印本次处方（单张与批量共用）。
 * 打印失败只软提示，不回滚已成功发药。
 */
async function tryAutoPrintAfterDispense(
  dispenseIds: string[],
  slipById: Map<string, EncounterMedicationDispenseSlipRowDto>,
): Promise<void> {
  if (!autoPrintPrescriptionEnabled.value) {
    return;
  }
  const snapshot: EncounterMedicationDispenseSlipRowDto[] = [];
  for (const id of dispenseIds) {
    const row = slipById.get(id);
    if (row) {
      snapshot.push(row);
    }
  }
  let slips = snapshot;
  const encounterId = selectedPatientId.value;
  if (encounterId) {
    try {
      const refreshed = await loadCompletedSlipsByDispenseIds(encounterId, dispenseIds);
      if (refreshed.length > 0) {
        slips = mergeDispensedSlipsForPrint(dispenseIds, slipById, refreshed);
      }
    } catch {
      // 核发后明细刷新失败时仍用发药前快照打印
    }
  }
  if (slips.length === 0) {
    ElMessage.warning('发药成功，但未找到可自动打印的处方');
    return;
  }
  try {
    const { printed, total } = await printSlipGroups(slips, { background: true });
    if (total === 0 || printed === 0) {
      ElMessage.warning('发药成功，但处方未自动打印，请稍后手工打印');
      return;
    }
    if (printed < total) {
      ElMessage.warning(
        `发药成功，已自动打印 ${printed} 张处方，其余 ${total - printed} 张请手工补打`,
      );
      return;
    }
    if (printed === 1) {
      ElMessage.success('已自动打印处方');
      return;
    }
    ElMessage.success(`已自动打印处方 ${printed} 张`);
  } catch {
    ElMessage.warning('发药成功，但处方未自动打印，请稍后手工打印');
  }
}

/** 处方单视图：按单张处方块发药 */
async function handleSinglePrescriptionDispense(rxId: string) {
  // 取该处方块在当前 tab 下列表中的全部发放行
  const lineIds = prescriptionList.value.filter((row) => row.rxId === rxId).map((row) => row.id);
  if (lineIds.length === 0) {
    ElMessage.warning('当前处方无可发药明细');
    return;
  }
  await executeDispenseForLineIds(lineIds, '单独发药');
}

onMounted(async () => {
  await loadPageInit();
  await reloadQueue();
});
</script>

<template>
  <div
    v-loading="initLoading"
    class="pharmacy-dispense-outpatient-root flex h-[calc(100vh-120px)] min-h-[480px] w-full min-w-0 flex-col overflow-hidden"
  >
    <StationTriPaneLayout
      :show-right="false"
      :show-footer="false"
      class="pharmacy-dispense-outpatient min-h-0 min-w-0 flex-1"
      :left-track="leftTrack"
      :left-track-lg="leftTrack"
      center-track="minmax(0, 1fr)"
    >
      <template #left>
        <div class="flex h-full min-h-0 flex-col">
          <div class="min-h-0 flex-1 overflow-hidden">
            <DispenseQueuePanel
              v-model:keyword="keyword"
              v-model:queue-date-range="queueDateRange"
              v-model:queue-scope="queueScope"
              :filtered-patients="filteredQueuePatients"
              :loading-queue="queueLoading"
              :selected-patient-id="selectedPatientId"
              @queue-date-range-change="handleQueueDateRangeChange"
              @refresh="reloadQueue"
              @select-patient="handleQueueCardSelect"
            />
          </div>
        </div>
      </template>

      <template #center>
        <DispenseRxCenter
          ref="rxCenterRef"
          v-model:active-rx-kind="activeRxKind"
          v-model:inventory-pick-by-line-id="inventoryPickByLineId"
          v-model:store-pick-by-line-id="storePickByLineId"
          v-model:selected-dispenser-id="selectedDispenserId"
          v-model:auto-review-enabled="autoReviewEnabled"
          v-model:auto-print-prescription-enabled="autoPrintPrescriptionEnabled"
          v-model:selected-prescription-id="selectedPrescriptionId"
          :batch-dispense-disabled="queueScope === 'completed' || batchSubmitting || slipLoading"
          :print-prescriptions-disabled="printSubmitting || slipLoading"
          :selected-patient="selectedPatient"
          :prescription-blocks="prescriptionBlocks"
          :prescription-sheet-blocks="sheetViewBlocks"
          :sheet-loading="sheetLoading"
          :sheet-tcm-diagnosis-text="sheetTcmDiagnosisText"
          :trace-code-by-line-id="traceCodeByLineId"
          :display-table-rows="displayTableRows"
          :prescription-row-count="prescriptionList.length"
          :dispenser-options="dispenserOptions"
          :rx-kind-badge-counts="rxKindBadgeCounts"
          :msfx-his-scene="MSFX_HIS_SCENE.OP_DISPENSE"
          :show-auto-review-switch="true"
          :show-auto-print-prescription-switch="true"
          @batch-dispense="handleBatchDispense"
          @batch-trace-scan="handleBatchTraceScan"
          @dispense-prescription="handleSinglePrescriptionDispense"
          @print-prescription="handleSinglePrescriptionPrint"
          @print-prescriptions="handlePrintPrescriptions"
        />
      </template>
    </StationTriPaneLayout>

    <TraceScanDialog
      v-model="traceScanVisible"
      v-model:trace-by-line-id="traceCodeByLineId"
      :lines="traceScanDialogLines"
      :inventory-pick-by-line-id="inventoryPickByLineId"
      :patient-name="selectedPatient?.patientName ?? ''"
    />
  </div>
</template>
