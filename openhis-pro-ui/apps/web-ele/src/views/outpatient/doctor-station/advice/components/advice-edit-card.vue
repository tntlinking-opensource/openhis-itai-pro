<script setup lang="ts">
import type {
  AdviceDrugItem,
  AdviceDrugPatchPayload,
  AdviceEditForm,
  AdviceProductOption,
  ProductColumn,
  ProductQueryParams,
} from '../services/advice.types';
import type { WesternDrugFormHandlers } from './advice-western-drug-form-panel.vue';

import type { TerminologyOptionDto } from '#/api/doctor-station/advice.types';
import type { EncounterDiagnosisRowDto } from '#/api/doctor-station/diagnosis.types';
import type { DiagnosisConfirmPayload, DiagnosisItem } from '#/components/doctor-station/diagnosis';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { ElButton, ElMessage, ElMessageBox } from 'element-plus';

import { DiagnosisPickerDialog } from '#/components/doctor-station/diagnosis';
import {
  buildEncounterDiagnosisBindingPatch,
  mapEncounterRowToDiagnosisItem,
  parseEncounterDiagnosisIds,
} from '#/components/doctor-station/diagnosis/services/encounter-diagnosis-select';
import {
  readEncounterDiagnosisSession,
  rememberEncounterDiagnosisSession,
} from '#/components/doctor-station/diagnosis/services/encounter-diagnosis-session';
import { fetchEncounterDiagnosisDisplayList } from '#/components/doctor-station/diagnosis/services/encounter-diagnosis.service';
import { ADVICE_MEDICATION_SESSION_DEFAULT_DIAGNOSIS } from '#/views/outpatient/doctor-station/advice/constants/advice-medication-session-default-diagnosis.config';

import { useAdviceDrugFormKeyboard } from '../composables/use-advice-drug-form-keyboard';
import { calcAdviceTotalFee } from '../composables/use-advice-drug-list';
import { useAdviceFrequencyTotal } from '../composables/use-advice-frequency-total';
import {
  formatCollapsedDiagnosisText,
  formatNonMedicationCollapsedSummary,
  formatNonMedicationCollapsedTooltip,
  formatWesternCollapsedSummary,
  formatWesternCollapsedTooltip,
} from '../services/advice-collapsed-text';
import {
  buildDeviceProductSelectPatch,
  buildTcmProductSelectPatch,
  buildWesternProductSelectPatch,
  createAdviceDrugItem,
  inferDoseBandConvertK,
  parseOptionalNumberInput,
  pickCatalogChrgitmLvPatch,
  resolveDefaultDrugRowDiagnosisBinding,
} from '../services/advice-edit';
import {
  formatMoneyStrYuan,
  formatUnitPriceYuan,
  resolveContractForChrgitmLv,
} from '../services/advice-format';
import { isAdviceCatalogZeroStock } from '../services/advice-list';
import { validateMedicationGroupSharedFields } from '../services/advice-medication-draft';
import {
  formatWesternEditLineMissingMessage,
  inferAdviceLineEditorKind,
  validateWesternEditLineItem,
} from '../services/advice-row';
import { totalUnitSelectOptions } from '../services/medication-unit-bands';
import {
  convertTotalAmountWhenUnitChanges,
  resolveAdviceLineUnitPrice,
  roundMedicationQty,
  roundMedicationSplitQty,
} from '../services/medication-unit-bands';
import AdviceDeviceServiceFormPanel from './advice-device-service-form-panel.vue';
import AdviceOrderSelect from './advice-order-select.vue';
import AdviceWesternDrugFormPanel from './advice-western-drug-form-panel.vue';

defineOptions({ name: 'AdviceEditCard' });

const props = withDefaults(
  defineProps<{
    defaultFeeNature?: string;
    encounterId?: string;
    feeNatureOptions?: TerminologyOptionDto[];
    initialGroup?: AdviceDrugItem[];
    /** 当前就诊开立会话内上次选中的诊断 ids（不跨刷新） */
    lastSelectedEncounterDiagnosisIds?: string[];
    medicationRateOptions?: TerminologyOptionDto[];
    medicationRouteOptions?: TerminologyOptionDto[];
    modelValue: AdviceEditForm;
    orderSelectExpandNonce?: number;
    orderSelectFocusNonce?: number;
    patientId?: string;
    productColumns: ProductColumn[];
    queryProductOptions: (params: ProductQueryParams) => Promise<{
      content: AdviceProductOption[];
      totalElements: number;
    }>;
    /** 顶栏「保存」提交中（由父级写接口期间传入） */
    saveLoading?: boolean;
    /** 侧栏/工具条「输液」入口：打开即进入输液会话 */
    startInfusion?: boolean;
    tcmGroupNo?: string;
    validateRow?: (item: AdviceDrugItem) => boolean;
    variant?: 'tcm' | 'western';
  }>(),
  {
    defaultFeeNature: '',
    feeNatureOptions: () => [],
    encounterId: '',
    lastSelectedEncounterDiagnosisIds: () => [],
    medicationRateOptions: () => [],
    medicationRouteOptions: () => [],
    orderSelectExpandNonce: 0,
    orderSelectFocusNonce: 0,
    patientId: '',
    saveLoading: false,
    startInfusion: false,
    tcmGroupNo: '',
    variant: 'western',
  },
);

const emit = defineEmits<{
  close: [];
  deleteDrug: [index: number, item: AdviceDrugItem];
  editorDirtyChange: [value: boolean];
  /** 医生点选诊断后回写会话记忆（供下一条医嘱默认） */
  'update:lastSelectedEncounterDiagnosisIds': [value: string[]];
  saveGroup: [value: AdviceDrugItem[], encounterDiagnosisRows: EncounterDiagnosisRowDto[]];
}>();

const patientDiagnoses = defineModel<DiagnosisItem[]>('patientDiagnoses', { default: () => [] });

const isTcm = computed(() => props.variant === 'tcm');
const { productColumns, queryProductOptions } = props;

const encounterDiagnosisSnapshot = ref<EncounterDiagnosisRowDto[]>([]);

async function loadEncounterDiagnosisOptions() {
  const encounterId = props.encounterId?.trim() || '';
  const patientId = props.patientId?.trim() || '';
  if (!encounterId || !patientId) {
    encounterDiagnosisSnapshot.value = [];
    patientDiagnoses.value = [];
    return;
  }
  try {
    const displayList = await fetchEncounterDiagnosisDisplayList(
      { encounterId, patientId },
      'outpatient',
    );
    encounterDiagnosisSnapshot.value = displayList;
    patientDiagnoses.value = displayList
      .map((row) => mapEncounterRowToDiagnosisItem(row))
      .filter((item): item is DiagnosisItem => item !== null);
    applyMainDiagnosisDefaultToDrugRowsAfterLoad();
  } catch {
    encounterDiagnosisSnapshot.value = [];
    patientDiagnoses.value = [];
  }
}

async function onDiagnosisPickerSaved() {
  await loadEncounterDiagnosisOptions();
}

/** 选择诊断弹窗内删除已开立诊断后：刷新候选项并清理各行绑定 */
async function onEncounterDiagnosisDeleted(deletedId: string) {
  const id = String(deletedId ?? '').trim();
  await loadEncounterDiagnosisOptions();
  if (!id) return;
  drugItems.value = drugItems.value.map((item) => {
    const ids = (item.encounterDiagnosisIds ?? []).filter((x) => String(x ?? '').trim() !== id);
    if (ids.length === (item.encounterDiagnosisIds ?? []).length) {
      return item;
    }
    const names = ids
      .map((eid) => {
        const hit = patientDiagnoses.value.find(
          (d) => String(d.encounterDiagnosisId ?? d.id ?? '').trim() === eid,
        );
        return String(hit?.name ?? '').trim();
      })
      .filter(Boolean);
    return {
      ...item,
      encounterDiagnosisIds: ids,
      diagnosis: names.join('、'),
    };
  });
}

/** 选择诊断弹窗内切换主诊后：仅刷新候选项（不改行绑定） */
async function onEncounterDiagnosisMainSwitched() {
  await loadEncounterDiagnosisOptions();
}

/** 「选择诊断」打开时面板已拉取最新列表：同步候选项与保存用快照 */
function onEncounterDiagnosisOptionsRefreshed(payload: {
  displayRows: EncounterDiagnosisRowDto[];
  items: DiagnosisItem[];
}) {
  encounterDiagnosisSnapshot.value = payload.displayRows;
  patientDiagnoses.value = payload.items;
}

watch(
  () => [props.encounterId, props.patientId],
  () => {
    void loadEncounterDiagnosisOptions();
  },
  { immediate: true },
);

const diagnosisDialogVisible = ref(false);
const diagnosisDialogTargetIndex = ref<null | number>(null);
const diagnosisDialogOpenByAuto = ref(false);
const diagnosisDialogConfirmed = ref(false);
const diagnosisAutoPromptMuted = ref(false);

const createDrugItem = (seed?: Partial<AdviceDrugItem>): AdviceDrugItem =>
  createAdviceDrugItem(seed, {
    feeNatureOptions: props.feeNatureOptions ?? [],
    medicationRateOptions: props.medicationRateOptions ?? [],
    medicationRouteOptions: props.medicationRouteOptions ?? [],
  });

const toDrugItem = (item: AdviceDrugItem): AdviceDrugItem => ({
  ...inferDoseBandConvertK(item),
  expanded: Boolean(item.expanded),
});

const getInitialDrugItems = () => {
  if (props.initialGroup && props.initialGroup.length > 0) {
    return props.initialGroup.map((item, index) => toDrugItem({ ...item, expanded: index === 0 }));
  }
  /** 西药空白卡首张：生成会话组号，后续「添加药品」沿用同一 groupId（暂存写入 medicationPayload） */
  if (props.variant !== 'tcm') {
    return [createDrugItem({ ...props.modelValue, groupId: String(Date.now()) })];
  }
  return [createDrugItem(props.modelValue)];
};

const drugItems = ref<AdviceDrugItem[]>(getInitialDrugItems());

/** 输液会话：同卡多组，仅「结束并保存」落库；可由工具条「输液」入口带入 */
const infusionMode = ref(Boolean(props.startInfusion));
/** 当前操作组（组内加药写入此 groupId） */
const activeGroupId = ref(String(drugItems.value[0]?.groupId ?? '').trim() || String(Date.now()));

type AdviceCatalogCategory = 'ALL' | 'DEVICE' | 'MEDICATION';

/** 头栏目录筛选：全部 / 西药 / 耗材（不再含诊疗独立 Tab） */
const HEADER_CATEGORY_TABS: Array<{ code: AdviceCatalogCategory; label: string }> = [
  { code: 'ALL', label: '全部' },
  { code: 'MEDICATION', label: '西药' },
  { code: 'DEVICE', label: '耗材' },
];

/** 选品目录（与头栏 Tab、AdviceOrderSelect 同步） */
const catalogCategory = ref<AdviceCatalogCategory>(
  props.startInfusion ? 'MEDICATION' : 'ALL',
);

/** 输液会话内组数（用于顶栏展示） */
const infusionGroupCount = computed(() => {
  const ids = new Set<string>();
  for (const item of drugItems.value) {
    const gid = String(item.groupId ?? '').trim();
    if (gid) {
      ids.add(gid);
    }
  }
  return ids.size;
});

/** 将会话内上次诊断选择回写给父级，并写入医嘱/申请单共用记忆。 */
function rememberEncounterDiagnosisSelection(ids: string[] | undefined) {
  const parsed = parseEncounterDiagnosisIds(ids);
  if (parsed.length === 0) return;
  rememberEncounterDiagnosisSession(props.encounterId, parsed);
  emit('update:lastSelectedEncounterDiagnosisIds', parsed);
}

/**
 * 按「已选 > 上次 > 唯一诊断」解析行诊断绑定。
 * @param useSessionDefault 为 false 时不回落会话/唯一诊断（仅保留行上已有）
 */
function resolveRowDiagnosisBinding(
  item: Pick<AdviceDrugItem, 'diagnosis' | 'encounterDiagnosisIds'>,
  useSessionDefault = true,
) {
  const propLast = parseEncounterDiagnosisIds(props.lastSelectedEncounterDiagnosisIds);
  const lastSelectedIds =
    propLast.length > 0 ? propLast : readEncounterDiagnosisSession(props.encounterId);
  return resolveDefaultDrugRowDiagnosisBinding(
    item.encounterDiagnosisIds,
    item.diagnosis,
    encounterDiagnosisSnapshot.value,
    lastSelectedIds,
    { useSessionDefault },
  );
}

/** 药品行：受院点开关控制是否会话默认；诊疗始终可会话默认。 */
function resolveKindDiagnosisBinding(
  item: AdviceDrugItem,
  kind = inferAdviceLineEditorKind(item),
) {
  if (kind === 'DEVICE') {
    return { diagnosis: '', encounterDiagnosisIds: [] as string[] };
  }
  const useSessionDefault =
    kind === 'MEDICATION' ? ADVICE_MEDICATION_SESSION_DEFAULT_DIAGNOSIS : true;
  return resolveRowDiagnosisBinding(item, useSessionDefault);
}

/** 就诊诊断加载后：空白行按上次 / 唯一诊断默认（药品可读院点关；耗材跳过）。 */
function applyMainDiagnosisDefaultToDrugRowsAfterLoad() {
  const snapshot = encounterDiagnosisSnapshot.value;
  if (snapshot.length === 0) return;
  drugItems.value = drugItems.value.map((item) => {
    const kind = inferAdviceLineEditorKind(item);
    // 耗材不绑定就诊诊断
    if (kind === 'DEVICE') {
      return item;
    }
    const binding = resolveKindDiagnosisBinding(item, kind);
    rememberEncounterDiagnosisSelection(binding.encounterDiagnosisIds);
    return {
      ...item,
      ...binding,
    };
  });
}

/** 保存前规范化各行诊断绑定（诊疗/药品；耗材跳过）。 */
function ensureAdviceRowsDiagnosisBeforeSave() {
  const snapshot = encounterDiagnosisSnapshot.value;
  if (snapshot.length === 0) return;
  drugItems.value = drugItems.value.map((item) => {
    const kind = inferAdviceLineEditorKind(item);
    if (kind === 'DEVICE') {
      return item;
    }
    return {
      ...item,
      ...resolveKindDiagnosisBinding(item, kind),
    };
  });
}

/**
 * 保存前补齐费用性质：只读「自费」展示可能未写入 contractId，
 * 按医保等级从下拉取默认可选项，避免假通过 UI、真缺合同。
 */
function ensureAdviceRowsContractBeforeSave() {
  const options = props.feeNatureOptions ?? [];
  if (options.length === 0) return;
  drugItems.value = drugItems.value.map((item) => {
    if (String(item.contractId ?? '').trim()) return item;
    const sel = resolveContractForChrgitmLv(options, item.chrgitmLv, item.contractId);
    if (!sel.contractId) return item;
    return {
      ...item,
      contractId: sel.contractId,
      feeNature: sel.feeNature || item.feeNature,
    };
  });
}

/**
 * 保存前补齐总量单位：计量带有单位但选品未写入 totalAmountUnit 时，
 * 取下拉首项，避免界面已显示「支」而字段仍为空。
 */
function ensureAdviceRowsTotalUnitBeforeSave() {
  drugItems.value = drugItems.value.map((item) => {
    if (String(item.totalAmountUnit ?? '').trim()) return item;
    const first = totalUnitSelectOptions(item)[0]?.value;
    if (!first) return item;
    return { ...item, totalAmountUnit: first };
  });
}

const setField = <K extends keyof AdviceDrugItem>(
  index: number,
  key: K,
  value: AdviceDrugItem[K],
) => {
  const next = [...drugItems.value];
  const current = next[index];
  if (!current) return;
  next[index] = { ...current, [key]: value };
  drugItems.value = next;
  if (key === 'encounterDiagnosisIds') {
    rememberEncounterDiagnosisSelection(value as AdviceDrugItem['encounterDiagnosisIds']);
  }
};

function mergeDrugRow(index: number, patch: Partial<AdviceDrugItem>) {
  const next = [...drugItems.value];
  const cur = next[index];
  if (!cur) return;
  next[index] = { ...cur, ...patch };
  drugItems.value = next;
}

const {
  autoCalcTotalAmount,
  debouncedRefreshFrequencyExecutionCount,
  debouncedEnsureFrequencyCountAndRecalcTotal,
  invalidateRowFrequencyRefresh,
  markRowTotalAmountManualOverride,
  refreshRowFrequencyExecutionCount,
  recalcRowTotalAmountForTargetUnit,
} = useAdviceFrequencyTotal({
  drugItems,
  isTcm,
  setField,
  patchRow: mergeDrugRow,
});

const adviceCardBodyRef = ref<HTMLElement | null>(null);
const formAreaRef = ref<HTMLElement | null>(null);
const headerSaveButtonRef = ref<InstanceType<typeof ElButton> | null>(null);

const { handleDrugFormKeydown, setFormScope } = useAdviceDrugFormKeyboard(
  formAreaRef,
  headerSaveButtonRef,
);

async function focusWesternPrimarySingleDose() {
  if (isTcm.value) return;
  await nextTick();
  const root = adviceCardBodyRef.value;
  const input = root?.querySelector?.(
    '.western-single-dose-primary input, .simple-line-qty-primary input',
  ) as HTMLInputElement | null;
  input?.focus?.();
}

function applySplitDoseToDoseSide(index: number, singleDose: number) {
  const item = drugItems.value[index];
  const k = item?.doseBandConvertK;
  if (k === undefined || !Number.isFinite(k) || k <= 0) return;
  const currentDose = Number(item.doseConvertRatio);
  // 剂量侧改完会同步左侧拆零；若拆零只是剂量反算结果，禁止再反推剂量（避免往返抖一位）
  if (Number.isFinite(currentDose) && currentDose > 0) {
    const splitFromDose = roundMedicationSplitQty(currentDose / k);
    if (roundMedicationSplitQty(singleDose) === splitFromDose) {
      return;
    }
  }
  // 剂量侧落库/换算 6 位；界面另按 3 位展示
  setField(index, 'doseConvertRatio', roundMedicationQty(singleDose * k));
}

function applyDoseQtyToSplitSide(index: number, doseQty: number) {
  const item = drugItems.value[index];
  const k = item?.doseBandConvertK;
  if (k === undefined || !Number.isFinite(k) || k <= 0) return;
  setField(index, 'singleDose', roundMedicationSplitQty(doseQty / k));
}

function handleTotalAmountUnitSelect(index: number, value: unknown) {
  const nu = String(value ?? '').trim();
  const item = drugItems.value[index];
  if (!item) return;
  const converted = convertTotalAmountWhenUnitChanges({
    oldUnit: String(item.totalAmountUnit ?? ''),
    newUnit: nu,
    bands: item.unitBands,
    splitCode: String(item.totalUnitSplitCode ?? ''),
    salesCode: String(item.totalUnitSalesCode ?? ''),
    splitToSalesK: item.totalAmountSplitToSalesK,
    currentAmount: Number(item.totalAmount ?? Number.NaN),
  });
  if (converted !== undefined) {
    setField(index, 'totalAmount', converted);
  }
  setField(index, 'totalAmountUnit', nu);
  const linePrice = resolveAdviceLineUnitPrice({
    bands: item.unitBands,
    catalogUnitPrice: item.catalogUnitPrice,
    totalAmountUnit: nu,
  });
  if (linePrice !== undefined) {
    setField(index, 'selectedDrugPrice', linePrice);
  }
}

function handleTotalAmountFocus(index: number) {
  markRowTotalAmountManualOverride(index);
}

function handleTotalAmountManualInput(index: number, value: unknown) {
  invalidateRowFrequencyRefresh(index);
  mergeDrugRow(index, {
    totalAmountManualOverride: true,
    totalAmount: parseOptionalNumberInput(value) as AdviceDrugItem['totalAmount'],
  });
}

function handleTotalAmountUnitManualSelect(index: number, value: unknown) {
  const nu = String(value ?? '').trim();
  const item = drugItems.value[index];
  if (!item || nu === String(item.totalAmountUnit ?? '').trim()) return;

  if (autoCalcTotalAmount.value && !item.totalAmountManualOverride) {
    recalcRowTotalAmountForTargetUnit(index, nu);
    return;
  }

  markRowTotalAmountManualOverride(index);
  handleTotalAmountUnitSelect(index, value);
}

const clearMedicationOnlyFields = (): Partial<AdviceDrugItem> => ({
  singleDose: undefined,
  doseConvertRatio: undefined,
  doseBandConvertK: undefined,
  catalogDose: undefined,
  catalogMinUnit: undefined,
  catalogMaxUnit: undefined,
  dosePresetKind: undefined,
  frequency: '',
  usage: '',
  medicationDays: undefined,
  skinTest: false,
  pharmacy: '',
  doseMainUnit: '',
  doseSubUnit: '',
  unitBands: undefined,
  catalogUnitPrice: undefined,
  chrgitmLv: undefined,
  chrgitmLvText: undefined,
  totalUnitPackageCode: undefined,
  totalUnitPackageName: undefined,
  totalUnitSplitCode: undefined,
  totalUnitSplitName: undefined,
  totalUnitSalesCode: undefined,
  totalUnitSalesName: undefined,
  totalAmountSplitToSalesK: undefined,
  partAttributeEnum: undefined,
  frequencyExecutionCount: undefined,
  totalAmountManualOverride: false,
  tcmSpecialDecoction: '',
  serviceQuantity: undefined,
});

const handleProductSelect = (index: number, row: AdviceProductOption) => {
  if (isAdviceCatalogZeroStock(row)) {
    ElMessage.warning(`${String(row.name ?? '该药品')}库存不足，无法开立`);
    return;
  }
  const prev = drugItems.value[index];
  if (!prev) return;
  const tbl = String(row.productTableName ?? '')
    .trim()
    .toLowerCase();

  // 输液会话：仅开药品（诊疗/耗材走绑定带出）
  if (infusionMode.value && !isTcm.value) {
    if (tbl === 'wkf_activity_definition' || tbl === 'adm_device_definition') {
      ElMessage.warning('输液模式下不可开立诊疗或耗材');
      return;
    }
  }

  const base: Partial<AdviceDrugItem> = {
    /** 与目录下拉 `mapCatalogRowToOption` 的复合 id 一致，保存时组包取定义主键 */
    selectedId: String(row.id ?? '').trim(),
    selectedDrugName: row.name || '',
    selectedDrugSpec: row.spec || '',
    productTableName: String(row.productTableName ?? '').trim() || undefined,
  };
  if (isTcm.value) {
    mergeDrugRow(index, {
      ...base,
      selectedDrugPrice: row.price ?? '',
      ...buildTcmProductSelectPatch(row),
      ...pickCatalogChrgitmLvPatch(row),
    });
  } else if (tbl === 'wkf_activity_definition') {
    const orgId = String(row.defaultPerformOrgId ?? '').trim();
    const orgName = String(row.defaultPerformOrgName ?? '').trim();
    const uCode = String(row.defaultUnitCode ?? '').trim();
    const uName = String(row.defaultUnitName ?? '').trim() || uCode;
    if (!uCode) {
      ElMessage.warning('该诊疗项目未维护销售/计价单位，请先在「基础数据 > 诊疗目录」维护后再开立');
    }
    // 诊疗：保持会话上次 / 唯一诊断默认
    const diagnosisBinding = resolveRowDiagnosisBinding(prev, true);
    mergeDrugRow(index, {
      ...base,
      selectedDrugPrice: row.price ?? '',
      ...clearMedicationOnlyFields(),
      ...pickCatalogChrgitmLvPatch(row),
      ...diagnosisBinding,
      performOrgId: orgId || undefined,
      performOrgName: orgName || undefined,
      serviceQuantity: 1,
      totalAmount: 1,
      totalAmountUnit: uCode,
      totalUnitSalesCode: uCode,
      totalUnitSalesName: uName,
    });
    rememberEncounterDiagnosisSelection(diagnosisBinding.encounterDiagnosisIds);
  } else if (tbl === 'adm_device_definition') {
    // 耗材不绑定诊断；数量单位默认拆零，不取目录包装单位
    mergeDrugRow(index, {
      ...base,
      ...clearMedicationOnlyFields(),
      ...buildDeviceProductSelectPatch(row),
      diagnosis: '',
      encounterDiagnosisIds: [],
      performOrgId: undefined,
      performOrgName: undefined,
      totalAmount: 1,
    });
  } else {
    // 药品：院点可关会话默认；行上已有（成组/追加带入）仍保留
    const diagnosisBinding = resolveKindDiagnosisBinding(prev, 'MEDICATION');
    mergeDrugRow(index, {
      ...base,
      ...diagnosisBinding,
      totalAmountManualOverride: false,
      ...buildWesternProductSelectPatch(prev, row),
      // 输液会话内保持当前组号
      ...(infusionMode.value
        ? { groupId: String(prev.groupId ?? '').trim() || activeGroupId.value }
        : {}),
    });
    rememberEncounterDiagnosisSelection(diagnosisBinding.encounterDiagnosisIds);
  }
  drugItems.value = drugItems.value.map((item, itemIndex) => ({
    ...item,
    expanded: itemIndex === index,
  }));
  let mergedRow = drugItems.value[index];
  // 医保等级=自费：强制费用性质为自费合同，避免仍挂医保
  if (mergedRow && !isTcm.value) {
    const contractSel = resolveContractForChrgitmLv(
      props.feeNatureOptions ?? [],
      mergedRow.chrgitmLv,
      mergedRow.contractId,
    );
    if (
      contractSel.contractId &&
      (contractSel.contractId !== String(mergedRow.contractId ?? '').trim() ||
        contractSel.feeNature !== String(mergedRow.feeNature ?? '').trim())
    ) {
      mergedRow = {
        ...mergedRow,
        contractId: contractSel.contractId || undefined,
        feeNature: contractSel.feeNature,
      };
      drugItems.value[index] = mergedRow;
    }
  }
  if (infusionMode.value && mergedRow) {
    const gid = String(mergedRow.groupId ?? '').trim();
    if (gid) {
      activeGroupId.value = gid;
    }
  }
  if (
    !isTcm.value &&
    autoCalcTotalAmount.value &&
    mergedRow &&
    inferAdviceLineEditorKind(mergedRow) === 'MEDICATION'
  ) {
    void nextTick(() => refreshRowFrequencyExecutionCount(index));
  }
  void focusWesternPrimarySingleDose();
};

function validateEditorLineItem(item: AdviceDrugItem) {
  if (isTcm.value) {
    return props.validateRow ? props.validateRow(item) : false;
  }
  return validateWesternEditLineItem(item);
}

function assertRowValid(item: AdviceDrugItem) {
  return validateEditorLineItem(item);
}

const collapsedTextOpts = computed(() => ({
  medicationRateOptions: props.medicationRateOptions ?? [],
  medicationRouteOptions: props.medicationRouteOptions ?? [],
  patientDiagnoses: patientDiagnoses.value,
}));

/** 收起态诊断文案（含慢/特角标） */
function getCollapsedDiagnosisText(item: AdviceDrugItem) {
  return formatCollapsedDiagnosisText(item, patientDiagnoses.value);
}

const getCollapsedSummary = (item: AdviceDrugItem) => {
  const kind = inferAdviceLineEditorKind(item);
  if (kind === 'DEVICE' || kind === 'SERVICE') {
    return formatNonMedicationCollapsedSummary(item, kind);
  }
  return formatWesternCollapsedSummary(item, collapsedTextOpts.value);
};

const getCollapsedTooltip = (item: AdviceDrugItem) => {
  const kind = inferAdviceLineEditorKind(item);
  if (kind === 'DEVICE' || kind === 'SERVICE') {
    const mid = formatNonMedicationCollapsedSummary(item, kind);
    const full = `${getCollapsedDiagnosisText(item)} | ${item.feeNature} | ${mid} | 总金额：${formatMoneyStrYuan(calcAdviceTotalFee(item))}`;
    return formatNonMedicationCollapsedTooltip(item, kind, full);
  }
  return formatWesternCollapsedTooltip(item, collapsedTextOpts.value);
};

const handleEditDrug = (index: number) => {
  if (!drugItems.value[index]) return;
  const currentEditingIndex = drugItems.value.findIndex((item) => item.expanded);
  if (currentEditingIndex !== -1 && currentEditingIndex !== index) {
    const editingItem = drugItems.value[currentEditingIndex];
    if (editingItem && !assertRowValid(editingItem)) {
      ElMessage.warning(formatWesternEditLineMissingMessage(editingItem, currentEditingIndex + 1));
      return;
    }
  }
  drugItems.value = drugItems.value.map((item, itemIndex) => ({
    ...item,
    expanded: itemIndex === index,
  }));
  if (infusionMode.value) {
    const gid = String(drugItems.value[index]?.groupId ?? '').trim();
    if (gid) {
      activeGroupId.value = gid;
    }
  }
  void focusWesternPrimarySingleDose();
};

const handleDeleteDrug = (index: number) => {
  const item = drugItems.value[index];
  if (!item) {
    return;
  }
  const requestId = String(item.medicationRequestId ?? '').trim();
  if (requestId) {
    emit('deleteDrug', index, item);
    return;
  }
  if (drugItems.value.length <= 1) {
    ElMessage.warning('至少保留一条药品记录');
    return;
  }
  const deletedExpanded = drugItems.value[index]?.expanded ?? false;
  let next = drugItems.value.filter((_, itemIndex) => itemIndex !== index);
  if (deletedExpanded && next.length > 0) {
    next = next.map((it, i) => ({ ...it, expanded: i === 0 }));
  }
  drugItems.value = next;
};

function openDiagnosisDialog(index: number, byAuto = false) {
  diagnosisDialogTargetIndex.value = index;
  diagnosisDialogOpenByAuto.value = byAuto;
  diagnosisDialogConfirmed.value = false;
  if (!byAuto) {
    diagnosisAutoPromptMuted.value = false;
  }
  diagnosisDialogVisible.value = true;
}

function handleDiagnosisFocus(index: number) {
  const current = drugItems.value[index];
  if (!current) return;
  const hasBound =
    (current.encounterDiagnosisIds?.length ?? 0) > 0 ||
    Boolean(String(current.diagnosis ?? '').trim());
  if (patientDiagnoses.value.length === 0 && !hasBound && !diagnosisAutoPromptMuted.value) {
    openDiagnosisDialog(index, true);
  }
}

function handleDiagnosisConfirm(payload: DiagnosisConfirmPayload) {
  const targetIndex = diagnosisDialogTargetIndex.value;
  if (targetIndex === null) return;
  diagnosisDialogConfirmed.value = true;
  const exists = patientDiagnoses.value.some((item) => item.id === payload.selected.id);
  if (!exists) {
    patientDiagnoses.value = [...patientDiagnoses.value, payload.selected];
  }
  const current = drugItems.value[targetIndex];
  const eid = String(payload.selected.encounterDiagnosisId ?? '').trim();
  if (eid) {
    const nextIds = [...(current?.encounterDiagnosisIds ?? []), eid];
    const patch = buildEncounterDiagnosisBindingPatch(nextIds, encounterDiagnosisSnapshot.value);
    mergeDrugRow(targetIndex, patch);
    rememberEncounterDiagnosisSelection(patch.encounterDiagnosisIds);
  } else if (payload.selected.name) {
    setField(targetIndex, 'diagnosis', payload.selected.name);
  }
  diagnosisAutoPromptMuted.value = false;
  if (payload.saveAsPersonal || payload.saveAsDepartment || payload.saveAsCommon) {
    ElMessage.success('诊断已保存为常用');
  }
}

function handleDiagnosisDialogVisibleChange(visible: boolean) {
  diagnosisDialogVisible.value = visible;
  if (visible) return;
  if (diagnosisDialogOpenByAuto.value && !diagnosisDialogConfirmed.value) {
    diagnosisAutoPromptMuted.value = true;
    ElMessage.info('当前患者尚未开立诊断，可点击诊断字段右侧“新增”直接开诊断');
  }
  diagnosisDialogOpenByAuto.value = false;
  diagnosisDialogConfirmed.value = false;
  diagnosisDialogTargetIndex.value = null;
}

/** 生成新的就诊内组号（毫秒 + 序号，避免同毫秒碰撞） */
function createNewGroupId(seq = 0): string {
  return String(Date.now() + seq);
}

/** 卡内是否有已选品行 */
function hasSelectedDrugContent(): boolean {
  return drugItems.value.some((item) => Boolean(String(item.selectedId ?? '').trim()));
}

/** 输液模式：第 index 行是否为新组首行（用于组头） */
function isInfusionGroupStart(index: number): boolean {
  if (!infusionMode.value || isTcm.value) {
    return false;
  }
  const curr = String(drugItems.value[index]?.groupId ?? '').trim();
  if (!curr) {
    return false;
  }
  if (index <= 0) {
    return true;
  }
  return String(drugItems.value[index - 1]?.groupId ?? '').trim() !== curr;
}

/** 输液组头文案：第 N 组 */
function resolveInfusionGroupHeaderLabel(index: number): string {
  const seen = new Set<string>();
  let ordinal = 0;
  for (let i = 0; i <= index; i += 1) {
    const gid = String(drugItems.value[i]?.groupId ?? '').trim();
    if (!gid || seen.has(gid)) {
      continue;
    }
    seen.add(gid);
    ordinal += 1;
  }
  return `第 ${ordinal} 组`;
}

/** 头栏切换目录时递增，选品组件打开/保持下拉 */
const categoryReopenNonce = ref(0);

/**
 * 西药 / 耗材（及全部）互切时清空已选明细，避免品类与表单错位。
 * 输液会话不在此清（目录固定药品）。
 */
function clearComposerFormOnCategorySwitch() {
  if (infusionMode.value || isTcm.value) {
    return;
  }
  if (!hasSelectedDrugContent()) {
    return;
  }
  const gid = String(drugItems.value[0]?.groupId ?? '').trim() || createNewGroupId();
  drugItems.value = [
    createDrugItem({
      groupId: gid,
      expanded: true,
    }),
  ];
  activeGroupId.value = gid;
}

function handleHeaderCategoryClick(code: AdviceCatalogCategory) {
  if (catalogCategory.value !== code) {
    catalogCategory.value = code;
    clearComposerFormOnCategorySwitch();
  }
  categoryReopenNonce.value += 1;
}

/** 退出输液模式（可丢弃未保存内容） */
async function handleExitInfusionMode() {
  if (!infusionMode.value) {
    return;
  }
  if (hasSelectedDrugContent()) {
    try {
      await ElMessageBox.confirm('退出将丢弃本卡未保存的输液内容，是否继续？', '退出输液', {
        type: 'warning',
        confirmButtonText: '退出',
        cancelButtonText: '取消',
      });
    } catch {
      return;
    }
  }
  const gid = createNewGroupId();
  infusionMode.value = false;
  activeGroupId.value = gid;
  drugItems.value = [
    createDrugItem({
      ...props.modelValue,
      groupId: gid,
      expanded: true,
    }),
  ];
}

/** 向当前组追加一行（输液模式「组内加药」） */
async function handleAddWithinInfusionGroup() {
  await commitDrugFormPendingInputs();
  if (patientDiagnoses.value.length === 0) {
    ElMessage.warning('请先开立诊断后再新增医嘱，可在诊断字段右侧点击“新增”直接开诊断');
    openDiagnosisDialog(drugItems.value.length - 1);
    return;
  }

  // 当前组最后一行须已选品且校验通过
  const groupId = activeGroupId.value || createNewGroupId();
  activeGroupId.value = groupId;
  let lastInGroupIndex = -1;
  for (let i = drugItems.value.length - 1; i >= 0; i -= 1) {
    if (String(drugItems.value[i]?.groupId ?? '').trim() === groupId) {
      lastInGroupIndex = i;
      break;
    }
  }
  const lastItem =
    lastInGroupIndex >= 0 ? drugItems.value[lastInGroupIndex] : drugItems.value.at(-1);
  if (!lastItem || !String(lastItem.selectedId ?? '').trim()) {
    ElMessage.warning('请先完善当前组药品后再追加');
    return;
  }
  if (!assertRowValid(lastItem)) {
    ElMessage.warning(formatWesternEditLineMissingMessage(lastItem, Math.max(lastInGroupIndex, 0) + 1));
    return;
  }

  // 组内追加：显式带上一行诊断（不依赖会话默认，院点关默认后仍可跟组）
  rememberEncounterDiagnosisSelection(lastItem.encounterDiagnosisIds);
  const diagnosisBinding = resolveRowDiagnosisBinding(lastItem, false);
  const nextItems = drugItems.value.map((item, index) => ({
    ...item,
    expanded: false,
    ...(index === lastInGroupIndex ? { groupId } : {}),
  }));
  const insertAt = lastInGroupIndex >= 0 ? lastInGroupIndex + 1 : nextItems.length;
  nextItems.splice(insertAt, 0, {
    ...createDrugItem({
      orderType: lastItem.orderType,
      diagnosis: diagnosisBinding.diagnosis,
      encounterDiagnosisIds: diagnosisBinding.encounterDiagnosisIds,
      contractId: lastItem.contractId,
      feeNature: lastItem.feeNature,
      // 皮试不继承上一行；默认不选，须医生手勾
      pharmacy: lastItem.pharmacy,
      usage: lastItem.usage,
      frequency: lastItem.frequency,
      medicationDays: lastItem.medicationDays,
      groupId,
    }),
    expanded: true,
  });
  drugItems.value = nextItems;
}

/** 新开一组：新 groupId + 空行 */
async function handleStartNewInfusionGroup() {
  await commitDrugFormPendingInputs();
  const filled = drugItems.value.filter((item) => Boolean(String(item.selectedId ?? '').trim()));
  if (filled.length === 0) {
    ElMessage.warning('请先开立当前组药品后再新开一组');
    return;
  }
  const invalidIndex = filled.findIndex((item) => !assertRowValid(item));
  if (invalidIndex !== -1) {
    const invalidItem = filled[invalidIndex]!;
    ElMessage.warning(formatWesternEditLineMissingMessage(invalidItem, invalidIndex + 1));
    return;
  }
  const groupValidationError = validateMedicationGroupSharedFields(drugItems.value);
  if (groupValidationError) {
    ElMessage.warning(groupValidationError);
    return;
  }

  const lastFilled = filled[filled.length - 1];
  // 输液新开一组：带上一组末行诊断，避免组间漏改时整空
  rememberEncounterDiagnosisSelection(lastFilled?.encounterDiagnosisIds);
  const diagnosisBinding = lastFilled
    ? resolveRowDiagnosisBinding(lastFilled, false)
    : { diagnosis: '', encounterDiagnosisIds: [] as string[] };
  const gid = createNewGroupId(1);
  activeGroupId.value = gid;
  drugItems.value = [
    ...drugItems.value.map((item) => ({ ...item, expanded: false })),
    {
      ...createDrugItem({
        orderType: lastFilled?.orderType,
        diagnosis: diagnosisBinding.diagnosis,
        encounterDiagnosisIds: diagnosisBinding.encounterDiagnosisIds,
        contractId: lastFilled?.contractId,
        feeNature: lastFilled?.feeNature,
        // 皮试不继承上一行；默认不选，须医生手勾
        pharmacy: lastFilled?.pharmacy,
        usage: lastFilled?.usage,
        frequency: lastFilled?.frequency,
        medicationDays: lastFilled?.medicationDays,
        groupId: gid,
      }),
      expanded: true,
    },
  ];
}

const handleAddDrug = async () => {
  if (infusionMode.value) {
    await handleAddWithinInfusionGroup();
    return;
  }
  await commitDrugFormPendingInputs();
  const lastItem = drugItems.value[drugItems.value.length - 1];
  if (!lastItem) return;
  const lastKind = inferAdviceLineEditorKind(lastItem);
  if (!isTcm.value && lastKind === 'MEDICATION' && patientDiagnoses.value.length === 0) {
    ElMessage.warning('请先开立诊断后再新增医嘱，可在诊断字段右侧点击“新增”直接开诊断');
    openDiagnosisDialog(drugItems.value.length - 1);
    return;
  }
  if (!assertRowValid(lastItem)) {
    ElMessage.warning(
      formatWesternEditLineMissingMessage(lastItem, drugItems.value.length),
    );
    return;
  }
  // 成组追加：从上一行带诊断（不走会话默认，院点关默认后仍跟组）
  rememberEncounterDiagnosisSelection(lastItem.encounterDiagnosisIds);
  const diagnosisBinding = resolveRowDiagnosisBinding(lastItem, false);
  const base: Partial<AdviceEditForm> = {
    orderType: lastItem.orderType,
    diagnosis: diagnosisBinding.diagnosis,
    encounterDiagnosisIds: diagnosisBinding.encounterDiagnosisIds,
    contractId: lastItem.contractId,
    feeNature: lastItem.feeNature,
    // 皮试不继承上一行；默认不选，须医生手勾
    pharmacy: lastItem.pharmacy,
    usage: lastItem.usage,
    frequency: lastItem.frequency,
    medicationDays: lastItem.medicationDays,
  };
  /** 西药：本条与上新行共用组号（首添时本条可能尚无 groupId，则此时生成并由两行共享） */
  let sessionGroupId: string | undefined;
  if (!isTcm.value && lastKind === 'MEDICATION') {
    sessionGroupId = String(lastItem.groupId ?? '').trim() || String(Date.now());
  }
  const nextItems = [...drugItems.value];
  nextItems[nextItems.length - 1] = {
    ...lastItem,
    expanded: false,
    ...(sessionGroupId ? { groupId: sessionGroupId } : {}),
  };
  nextItems.push({
    ...createDrugItem({
      ...base,
      ...(sessionGroupId ? { groupId: sessionGroupId } : {}),
    }),
    expanded: false,
  });
  drugItems.value = nextItems;
};

/** 保存前从 DOM 读取总量输入框当前值，避免 ElInputNumber 未失焦时 state 仍为自动推算值。 */
function syncExpandedWesternTotalAmountFromDom(root: HTMLElement) {
  const entries = root.querySelectorAll(':scope > .drug-entry');
  entries.forEach((entryEl, index) => {
    const item = drugItems.value[index];
    if (!item?.selectedId?.trim() || !item.expanded || isTcm.value) return;
    if (inferAdviceLineEditorKind(item) !== 'MEDICATION') return;
    const input = entryEl.querySelector(
      '.total-amount-item .dose-qty-input input',
    ) as HTMLInputElement | null;
    if (!input) return;
    const parsed = parseOptionalNumberInput(input.value);
    if (parsed === undefined || !(parsed > 0)) return;
    if (Number(item.totalAmount) === parsed) return;
    invalidateRowFrequencyRefresh(index);
    mergeDrugRow(index, {
      totalAmountManualOverride: true,
      totalAmount: parsed as AdviceDrugItem['totalAmount'],
    });
  });
}

/** 保存/新增前提交表单内未失焦的 ElInputNumber 等控件，避免手工总量尚未写入 state。 */
async function commitDrugFormPendingInputs() {
  const root = adviceCardBodyRef.value;
  if (!root) return;
  syncExpandedWesternTotalAmountFromDom(root);
  const active = document.activeElement;
  if (active instanceof HTMLElement && root.contains(active)) {
    active.blur();
    await nextTick();
  }
  syncExpandedWesternTotalAmountFromDom(root);
  drugItems.value.forEach((item, index) => {
    if (item.totalAmountManualOverride) {
      invalidateRowFrequencyRefresh(index);
    }
  });
  await nextTick();
}

const handleSaveGroup = async () => {
  await commitDrugFormPendingInputs();
  ensureAdviceRowsDiagnosisBeforeSave();
  ensureAdviceRowsContractBeforeSave();
  ensureAdviceRowsTotalUnitBeforeSave();
  // 丢掉未选品空行（新开一组后未填的尾行）
  const toSave = drugItems.value.filter((item) => Boolean(String(item.selectedId ?? '').trim()));
  if (toSave.length === 0) {
    ElMessage.warning(infusionMode.value ? '请先开立输液药品' : '请先选择医嘱项目');
    return;
  }
  const invalidIndex = toSave.findIndex((item) => !assertRowValid(item));
  if (invalidIndex !== -1) {
    const invalidItem = toSave[invalidIndex]!;
    ElMessage.warning(formatWesternEditLineMissingMessage(invalidItem, invalidIndex + 1));
    return;
  }
  const groupValidationError = validateMedicationGroupSharedFields(toSave);
  if (groupValidationError) {
    ElMessage.warning(groupValidationError);
    return;
  }
  // 保存前把本组最后一次有效诊断写入会话记忆，供下一条空白行默认
  for (let i = toSave.length - 1; i >= 0; i -= 1) {
    const ids = toSave[i]?.encounterDiagnosisIds;
    if ((ids?.length ?? 0) > 0) {
      rememberEncounterDiagnosisSelection(ids);
      break;
    }
  }
  emit('saveGroup', toSave, encounterDiagnosisSnapshot.value);
};

function patchRowFromSlot(index: number, payload: AdviceDrugPatchPayload) {
  setField(index, payload.key, payload.value);
}

function rowPatchWrapper(index: number) {
  return (payload: AdviceDrugPatchPayload) => {
    patchRowFromSlot(index, payload);
  };
}

function westernFormHandlers(index: number): WesternDrugFormHandlers {
  return {
    setField: (key, value) => setField(index, key, value),
    applySplitDoseToDoseSide: (v) => applySplitDoseToDoseSide(index, v),
    applyDoseQtyToSplitSide: (v) => applyDoseQtyToSplitSide(index, v),
    debouncedRefreshFrequencyExecutionCount: () => debouncedRefreshFrequencyExecutionCount(index),
    debouncedEnsureFrequencyCountAndRecalcTotal: () =>
      debouncedEnsureFrequencyCountAndRecalcTotal(index),
    handleTotalAmountFocus: () => handleTotalAmountFocus(index),
    handleTotalAmountManualInput: (v) => handleTotalAmountManualInput(index, v),
    handleTotalAmountUnitManualSelect: (v) => handleTotalAmountUnitManualSelect(index, v),
    handleDiagnosisFocus: () => handleDiagnosisFocus(index),
    openDiagnosisDialog: () => openDiagnosisDialog(index),
    onEncounterDiagnosisDeleted: (deletedId: string) => {
      void onEncounterDiagnosisDeleted(deletedId);
    },
    onEncounterDiagnosisMainSwitched: () => {
      void onEncounterDiagnosisMainSwitched();
    },
    onEncounterDiagnosisOptionsRefreshed,
  };
}

watch(
  () => props.initialGroup,
  () => {
    drugItems.value = getInitialDrugItems();
    const editingExisting = drugItems.value.some((item) =>
      Boolean(String(item.medicationRequestId ?? '').trim()),
    );
    // 编辑已有行退出输液；工具条「输液」新增保持会话
    infusionMode.value = Boolean(props.startInfusion) && !editingExisting;
    if (infusionMode.value) {
      catalogCategory.value = 'MEDICATION';
    }
    activeGroupId.value = String(drugItems.value[0]?.groupId ?? '').trim() || createNewGroupId();
    void nextTick(() => {
      applyMainDiagnosisDefaultToDrugRowsAfterLoad();
    });
  },
  { deep: true },
);

watch(
  () => props.startInfusion,
  (value) => {
    const editingExisting = drugItems.value.some((item) =>
      Boolean(String(item.medicationRequestId ?? '').trim()),
    );
    infusionMode.value = Boolean(value) && !editingExisting;
    if (infusionMode.value) {
      catalogCategory.value = 'MEDICATION';
    }
  },
);

watch(
  () => drugItems.value,
  (value: AdviceDrugItem[]) => {
    emit(
      'editorDirtyChange',
      value.some((item) => Boolean(item.selectedId)),
    );
  },
  { deep: true, immediate: true },
);

watch(
  () =>
    drugItems.value
      .map((d) => `${String(d.selectedId ?? '').trim()}:${d.expanded ? '1' : '0'}`)
      .join('|'),
  () => {
    void focusWesternPrimarySingleDose();
  },
);

onMounted(() => {
  void focusWesternPrimarySingleDose();
});
</script>

<template>
  <div class="advice-card rounded-xl border">
    <div class="advice-card-header flex items-center justify-between gap-2 px-3 py-2 text-white">
      <div class="flex min-w-0 flex-1 items-center gap-2 text-sm">
        <span v-if="isTcm && tcmGroupNo">组号 {{ tcmGroupNo }}</span>
        <span v-else-if="infusionMode">输液中 · 共 {{ infusionGroupCount }} 组</span>
        <div
          v-else-if="!isTcm"
          class="advice-card-header__tabs"
          role="tablist"
          aria-label="选品目录"
        >
          <ElButton
            v-for="tab in HEADER_CATEGORY_TABS"
            :key="tab.code"
            link
            class="card-header-btn advice-card-header__tab"
            :class="{ 'is-active': catalogCategory === tab.code }"
            @click="handleHeaderCategoryClick(tab.code)"
          >
            {{ tab.label }}
          </ElButton>
        </div>
      </div>
      <div class="flex shrink-0 items-center gap-2">
        <template v-if="infusionMode">
          <ElButton link class="card-header-btn" @click="handleAddWithinInfusionGroup">
            组内加药
          </ElButton>
          <ElButton link class="card-header-btn" @click="handleStartNewInfusionGroup">
            新开一组
          </ElButton>
          <ElButton
            ref="headerSaveButtonRef"
            link
            class="card-header-btn"
            :loading="saveLoading"
            @click="handleSaveGroup"
          >
            结束并保存
          </ElButton>
          <ElButton link class="card-header-btn" @click="handleExitInfusionMode">退出</ElButton>
        </template>
        <template v-else>
          <ElButton link class="card-header-btn" @click="handleAddDrug">追加药品</ElButton>
          <ElButton
            ref="headerSaveButtonRef"
            link
            class="card-header-btn"
            :loading="saveLoading"
            @click="handleSaveGroup"
          >
            保存
          </ElButton>
          <ElButton link class="card-header-btn" @click="emit('close')">关闭</ElButton>
        </template>
      </div>
    </div>

    <div ref="adviceCardBodyRef" class="advice-card-body bg-white px-3 py-2">
      <div
        v-for="(item, index) in drugItems"
        :key="`${item.groupId ?? ''}-${item.selectedId}-${index}`"
        class="drug-entry"
      >
        <div v-if="isInfusionGroupStart(index)" class="infusion-group-header mb-2 text-xs">
          {{ resolveInfusionGroupHeaderLabel(index) }}
        </div>
        <div
          class="drug-entry-top-row mb-2 min-w-0 items-center gap-2"
          :class="
            item.selectedId && !item.expanded && !isTcm
              ? 'drug-entry-top-row--western-collapsed'
              : 'drug-entry-top-row--search'
          "
        >
          <AdviceOrderSelect
            class="advice-order-select-cell min-w-0"
            :class="
              item.selectedId && !item.expanded && !isTcm
                ? 'advice-order-select-cell--compact shrink-0'
                : 'advice-order-select-cell--hero'
            "
            :expand-nonce="item.expanded && !isTcm ? (props.orderSelectExpandNonce ?? 0) : 0"
            :focus-trigger-nonce="item.expanded && !isTcm ? (props.orderSelectFocusNonce ?? 0) : 0"
            :reopen-nonce="item.expanded ? categoryReopenNonce : 0"
            :model-value="item.selectedId"
            :display-label="item.selectedDrugName"
            keep-selected-label-on-open
            use-dialog
            :show-category-tabs="false"
            :category="catalogCategory"
            :placeholder="infusionMode ? '请选择药品' : '请选择药品/诊疗项目/耗材'"
            :columns="productColumns"
            :remote-method="queryProductOptions"
            @select="(row) => handleProductSelect(index, row)"
            @update:model-value="
              (value: unknown) => {
                const v = String(value ?? '').trim();
                setField(index, 'selectedId', v);
                if (!v) setField(index, 'productTableName', undefined);
              }
            "
          />
          <div
            v-if="item.selectedId && !item.expanded && !isTcm"
            class="collapsed-summary collapsed-summary--inline collapsed-summary--one-line w-full min-w-0"
          >
            <div class="collapsed-single-line" :title="getCollapsedTooltip(item)">
              <span class="collapsed-name"
                >{{ item.selectedDrugName || '-' }}【{{ item.selectedDrugSpec || '-' }}】单价：{{
                  formatUnitPriceYuan(item.selectedDrugPrice)
                }}</span
              >
              <span class="collapsed-rest">
                | {{ getCollapsedDiagnosisText(item) }} | {{ item.feeNature }} |
                {{ getCollapsedSummary(item) }} | 总金额：{{
                  formatMoneyStrYuan(calcAdviceTotalFee(item))
                }}
              </span>
            </div>
          </div>
          <div class="drug-entry-actions shrink-0">
            <ElButton
              v-if="item.selectedId && !item.expanded"
              link
              class="entry-action-btn"
              @click="handleEditDrug(index)"
            >
              编辑
            </ElButton>
            <ElButton
              v-if="drugItems.length > 1 || item.medicationRequestId"
              link
              class="entry-action-btn danger"
              :loading="saveLoading"
              @click="handleDeleteDrug(index)"
            >
              删除
            </ElButton>
          </div>
        </div>

        <div
          v-if="item.selectedId && item.expanded"
          class="drug-form-panel"
          @focusin="setFormScope"
          @keydown="handleDrugFormKeydown"
        >
          <template v-if="isTcm">
            <slot
              name="detail"
              :item="item"
              :index="index"
              :drug-items="drugItems"
              :is-tcm="true"
              :calc-total-fee="calcAdviceTotalFee"
              :patch="rowPatchWrapper(index)"
              :patient-diagnoses="[]"
              :update-patient-diagnoses="() => {}"
            ></slot>
          </template>
          <template v-else>
            <AdviceWesternDrugFormPanel
              v-if="inferAdviceLineEditorKind(item) === 'MEDICATION'"
              v-model:auto-calc-total-amount="autoCalcTotalAmount"
              :form-handlers="westernFormHandlers(index)"
              :item="item"
              :encounter-id="props.encounterId"
              :patient-id="props.patientId"
              :fee-nature-options="feeNatureOptions"
              :medication-rate-options="medicationRateOptions"
              :medication-route-options="medicationRouteOptions"
              :patient-diagnoses="patientDiagnoses"
            />
            <AdviceDeviceServiceFormPanel
              v-else
              :editor-kind="inferAdviceLineEditorKind(item) === 'DEVICE' ? 'DEVICE' : 'SERVICE'"
              :encounter-id="props.encounterId"
              :patient-id="props.patientId"
              :fee-nature-options="feeNatureOptions"
              :item="item"
              :patient-diagnoses="patientDiagnoses"
              :set-field="(k, v) => setField(index, k, v)"
              :open-diagnosis-dialog="() => openDiagnosisDialog(index)"
              :on-encounter-diagnosis-deleted="onEncounterDiagnosisDeleted"
              :on-encounter-diagnosis-main-switched="onEncounterDiagnosisMainSwitched"
              :on-encounter-diagnosis-options-refreshed="onEncounterDiagnosisOptionsRefreshed"
            />
          </template>
        </div>
        <div v-else-if="item.selectedId && isTcm">
          <slot name="collapsed" :item="item" :index="index" :is-tcm="true"></slot>
        </div>
      </div>
    </div>
    <DiagnosisPickerDialog
      :model-value="diagnosisDialogVisible"
      :encounter-id="props.encounterId"
      :patient-id="props.patientId"
      :existing-diagnosis-list="encounterDiagnosisSnapshot"
      :patient-diagnoses="patientDiagnoses"
      @update:model-value="handleDiagnosisDialogVisibleChange"
      @confirm="handleDiagnosisConfirm"
      @saved="onDiagnosisPickerSaved"
    />
  </div>
</template>

<style scoped>
/* 线框 / 控件边：对齐 09 §2.4、01 §4.4 → #b0b5bf */
.advice-card {
  --advice-form-line: #b0b5bf;
  --advice-control-border: #b0b5bf;
  border-color: var(--advice-form-line);
  border-radius: 14px;
  box-shadow: 0 6px 14px rgb(15 23 42 / 10%);
  overflow: visible;
  background: var(--el-bg-color);
}

.advice-card-header {
  /* 取消渐变：统一原渐变最右侧色，左右对比一致 */
  background: var(--el-color-primary-dark-2);
  border-top-left-radius: 14px;
  border-top-right-radius: 14px;
}

.advice-card-body {
  border-bottom-left-radius: 14px;
  border-bottom-right-radius: 14px;
  background: var(--el-bg-color);
}

.infusion-group-header {
  color: var(--el-text-color-primary);
  border-bottom: 1px dashed var(--advice-form-line);
  padding-bottom: 4px;
}

.card-header-btn {
  color: var(--el-color-white) !important;
}

.advice-card-header__tabs {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.advice-card-header__tab {
  font-weight: 500;
}

.advice-card-header__tab.is-active {
  font-weight: 700;
  text-decoration: underline;
  text-decoration-color: #fff;
  text-decoration-thickness: 2px;
  text-underline-offset: 4px;
}

.drug-entry-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.entry-action-btn {
  color: var(--el-color-primary) !important;
}

.entry-action-btn.danger {
  color: var(--el-color-danger) !important;
}

.advice-card :deep(.vxe-pulldown--panel) {
  z-index: 5000 !important;
}

.drug-entry + .drug-entry {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px dashed var(--advice-form-line);
}

.drug-form-panel {
  border: 1px solid var(--advice-form-line);
  border-radius: 10px;
  background: var(--el-color-primary-light-9);
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  align-items: stretch;
  width: 100%;
  min-width: 0;
  box-sizing: border-box;
}

.collapsed-summary {
  border: 1px dashed var(--advice-form-line);
  border-radius: 8px;
  background: var(--el-fill-color-blank);
  padding: 8px 10px;
}

/* 录入控件默认边 #b0b5bf；hover → 主色 light-5；focus → 主色 */
.advice-card :deep(.el-input__wrapper),
.advice-card :deep(.el-select__wrapper),
.advice-card :deep(.el-textarea__inner) {
  box-shadow: 0 0 0 1px var(--advice-control-border) inset !important;
}

.advice-card :deep(.el-input__wrapper:hover),
.advice-card :deep(.el-select__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset !important;
}

.advice-card :deep(.el-input__wrapper.is-focus),
.advice-card :deep(.el-select__wrapper.is-focused),
.advice-card :deep(.el-textarea__inner:focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.collapsed-summary--inline {
  min-width: 0;
}

.collapsed-summary--one-line .collapsed-single-line {
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  line-height: 1.35;
  color: var(--el-text-color-primary);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.collapsed-summary--one-line .collapsed-name {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.collapsed-summary--one-line .collapsed-rest {
  font-weight: 400;
}

.drug-entry-top-row--search {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}

.drug-entry-top-row--western-collapsed {
  display: grid;
  grid-template-columns: 400px minmax(0, 1fr) auto;
  align-items: center;
}

.drug-entry-top-row--flex-only {
  min-width: 0;
}

.drug-entry-top-row {
  min-width: 0;
}

.advice-order-select-cell--hero {
  display: block;
  flex: 1 1 auto;
  min-width: 0;
  width: auto;
  max-width: 100%;
}

.advice-order-select-cell--compact {
  width: 400px;
  max-width: 100%;
}
</style>
