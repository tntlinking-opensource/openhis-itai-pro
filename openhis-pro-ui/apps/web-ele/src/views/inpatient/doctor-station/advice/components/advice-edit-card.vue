<script setup lang="ts">
import type {
  AdviceDrugItem,
  AdviceDrugPatchPayload,
  AdviceEditForm,
  AdviceProductOption,
  InpatientAdviceTherapyType,
  ProductColumn,
  ProductQueryParams,
} from '../services/advice.types';
import type { WesternDrugFormHandlers } from './advice-western-drug-form-panel.vue';

import type { TerminologyOptionDto } from '#/api/doctor-station/advice.types';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { ElButton, ElDatePicker, ElMessage } from 'element-plus';

import { naturalTotalAmountUnitCode } from '#/utils/doctor-station/medication-order-total-calc';

import { useAdviceDrugFormKeyboard } from '../composables/use-advice-drug-form-keyboard';
import { calcAdviceTotalFee } from '../composables/use-advice-drug-list';
import { useAdviceFrequencyTotal } from '../composables/use-advice-frequency-total';
import {
  formatNonMedicationCollapsedSummary,
  formatNonMedicationCollapsedTooltip,
  formatWesternCollapsedSummary,
  formatWesternCollapsedTooltip,
} from '../services/advice-collapsed-text';
import {
  buildTcmProductSelectPatch,
  buildWesternProductSelectPatch,
  createAdviceDrugItem,
  inferDoseBandConvertK,
  parseOptionalNumberInput,
  pickCatalogChrgitmLvPatch,
} from '../services/advice-edit';
import {
  defaultMedicationRateCode,
  formatMoneyStrYuan,
  formatUnitPriceYuan,
  isImmediateMedicationRateCode,
  resolveContractForChrgitmLv,
} from '../services/advice-format';
import { isAdviceCatalogZeroStock } from '../services/advice-list';
import {
  inferAdviceLineEditorKind,
  isEntrustAdviceDrugItem,
  isInpatientDischargeMedicationTherapy,
  isInpatientLongTermMedicationTherapy,
  resolveDefaultInpatientAdviceTherapyType,
  validateWesternEditLineItem,
} from '../services/advice-row';
import {
  INPATIENT_ENTRUST_ACTIVITY_NAME,
  INPATIENT_ENTRUST_CATEGORY_CODE,
  INPATIENT_NURSING_LEVEL_CATEGORY_CODE,
} from '../services/advice-tab.constants';
import {
  convertTotalAmountWhenUnitChanges,
  resolveAdviceLineUnitPrice,
  roundMedicationQty,
  roundMedicationSplitQty,
} from '../services/medication-unit-bands';
import AdviceDeviceServiceFormPanel from './advice-device-service-form-panel.vue';
import AdviceOrderSelect from './advice-order-select.vue';
import AdviceWesternDrugFormPanel from './advice-western-drug-form-panel.vue';

const props = withDefaults(
  defineProps<{
    /** 改量模式：锁定药品与长嘱类型 */
    changeDoseMode?: boolean;
    /** 改量且源嘱在用：展示可改停嘱时间 */
    doseChangeStopTimeEditable?: boolean;
    /** 改量停嘱时间（YYYY-MM-DD HH:mm:ss） */
    doseChangeStopTime?: string;
    /** 结算后嘱托改错：锁定长临，顶栏改开立/停嘱时间 */
    entrustCorrectionMode?: boolean;
    /** 改错开立时间（YYYY-MM-DD HH:mm:ss） */
    correctionOpenedTime?: string;
    /** 改错停嘱时间（YYYY-MM-DD HH:mm:ss；可空） */
    correctionStopTime?: string;
    /** 改错源嘱已停嘱：展示停嘱时间 */
    correctionStopTimeEditable?: boolean;
    /** 新开空白卡时的默认治疗类型（与列表右上角筛选联动；编辑已有行仍以 initialGroup 为准） */
    defaultTherapyType?: InpatientAdviceTherapyType;
    encounterId?: string;
    /**
     * 当前开立科室（登录/就诊科室）。
     * 嘱托不展示执行科室下拉，选品时强制用此值，禁止带入目录医院根。
     */
    organizationUnitId?: string;
    feeNatureOptions?: TerminologyOptionDto[];
    initialGroup?: AdviceDrugItem[];
    medicationRateOptions?: TerminologyOptionDto[];
    /** 频次码 → day_times 段数（用量不一致） */
    dayTimesCountByRateCode?: Record<string, number>;
    medicationRouteOptions?: TerminologyOptionDto[];
    /** IF-IP-DOR-18 输液滴速选项 */
    medicationSpeedOptions?: TerminologyOptionDto[];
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
    tcmGroupNo?: string;
    validateRow?: (item: AdviceDrugItem) => boolean;
    variant?: 'tcm' | 'western';
  }>(),
  {
    changeDoseMode: false,
    doseChangeStopTimeEditable: false,
    doseChangeStopTime: '',
    entrustCorrectionMode: false,
    correctionOpenedTime: '',
    correctionStopTime: '',
    correctionStopTimeEditable: false,
    defaultTherapyType: 'LONG_TERM',
    feeNatureOptions: () => [],
    encounterId: '',
    organizationUnitId: '',
    medicationRateOptions: () => [],
    dayTimesCountByRateCode: () => ({}),
    medicationRouteOptions: () => [],
    medicationSpeedOptions: () => [],
    orderSelectExpandNonce: 0,
    orderSelectFocusNonce: 0,
    patientId: '',
    saveLoading: false,
    tcmGroupNo: '',
    variant: 'western',
  },
);

const emit = defineEmits<{
  close: [];
  deleteDrug: [index: number, item: AdviceDrugItem];
  'update:doseChangeStopTime': [value: string];
  'update:correctionOpenedTime': [value: string];
  'update:correctionStopTime': [value: string];
  editorDirtyChange: [value: boolean];
  saveGroup: [value: AdviceDrugItem[]];
}>();

const doseChangeStopTimeModel = computed({
  get: () => props.doseChangeStopTime ?? '',
  set: (value: string) => {
    emit('update:doseChangeStopTime', String(value ?? '').trim());
  },
});

/** 改错顶栏开立时间 */
const correctionOpenedTimeModel = computed({
  get: () => props.correctionOpenedTime ?? '',
  set: (value: string) => {
    emit('update:correctionOpenedTime', String(value ?? '').trim());
  },
});

/** 改错顶栏停嘱时间 */
const correctionStopTimeModel = computed({
  get: () => props.correctionStopTime ?? '',
  set: (value: string) => {
    emit('update:correctionStopTime', String(value ?? '').trim());
  },
});

const isTcm = computed(() => props.variant === 'tcm');

/** 住院西药编辑卡：长期 / 临时 / 出院带药（新开默认对齐列表筛选） */
const therapyType = ref<InpatientAdviceTherapyType>(
  resolveDefaultInpatientAdviceTherapyType(props.defaultTherapyType),
);

const THERAPY_TYPE_CODES = new Set<InpatientAdviceTherapyType>([
  'DISCHARGE_MEDICATION',
  'LONG_TERM',
  'TEMPORARY',
]);

/** 从回填组或列表筛选解析开立治疗类型（空白新开跟筛选；编辑行跟组内） */
function resolveEditorTherapyTypeFromProps(
  group: AdviceDrugItem[] | undefined,
): InpatientAdviceTherapyType {
  if (group?.length) {
    const med = group.find((item) => inferAdviceLineEditorKind(item) === 'MEDICATION');
    const svc = group.find((item) => inferAdviceLineEditorKind(item) === 'SERVICE');
    const code = String((med ?? svc)?.therapyEnum ?? '').trim();
    if (THERAPY_TYPE_CODES.has(code as InpatientAdviceTherapyType)) {
      return code as InpatientAdviceTherapyType;
    }
  }
  return resolveDefaultInpatientAdviceTherapyType(props.defaultTherapyType);
}

watch(
  () => props.initialGroup,
  (group) => {
    if (isTcm.value) return;
    // 空白新开也要重置：表格槽复用时避免沿用上一张卡的长临
    therapyType.value = resolveEditorTherapyTypeFromProps(group);
  },
  { immediate: true },
);

watch(
  () => props.defaultTherapyType,
  () => {
    if (isTcm.value || props.changeDoseMode || props.entrustCorrectionMode) return;
    // 仅空白开立跟列表筛选；已回填编辑行不覆盖
    if (props.initialGroup?.length) return;
    therapyType.value = resolveDefaultInpatientAdviceTherapyType(props.defaultTherapyType);
  },
);

const { productColumns, queryProductOptions } = props;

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
    return [
      createDrugItem({
        ...props.modelValue,
        groupId: String(Date.now()),
        therapyEnum: therapyType.value,
      }),
    ];
  }
  return [createDrugItem(props.modelValue)];
};

const drugItems = ref<AdviceDrugItem[]>(getInitialDrugItems());

/** 嘱托编辑卡：隐藏出院带药（仅长期/临时） */
const isEntrustEditor = computed(() => {
  if (isTcm.value) return false;
  const items = drugItems.value;
  if (items.length === 0) return false;
  return items.every((item) => {
    if (!String(item.selectedId ?? '').trim()) return false;
    return isEntrustAdviceDrugItem(item);
  });
});

watch(isEntrustEditor, (entrust) => {
  if (entrust && isInpatientDischargeMedicationTherapy(therapyType.value)) {
    therapyType.value = 'LONG_TERM';
  }
});

/** 顶栏长临选项；嘱托卡不提供出院带药 */
const therapyTypeOptions = computed(
  (): Array<{ label: string; value: InpatientAdviceTherapyType }> => {
    const options: Array<{ label: string; value: InpatientAdviceTherapyType }> = [
      { label: '长期', value: 'LONG_TERM' },
      { label: '临时', value: 'TEMPORARY' },
    ];
    if (!isEntrustEditor.value) {
      options.push({ label: '出院带药', value: 'DISCHARGE_MEDICATION' });
    }
    return options;
  },
);

/** 顶栏切换长期 / 临时 / 出院带药 */
function selectTherapyType(code: InpatientAdviceTherapyType) {
  if (therapyType.value === code) {
    return;
  }
  therapyType.value = code;
}

const setField = <K extends keyof AdviceDrugItem>(
  index: number,
  key: K,
  value: AdviceDrugItem[K],
) => {
  // 子面板改 therapyEnum（如勾选手术嘱托→临时）须同步顶栏长临单选；交给 watch(therapyType) 回写各行
  if (key === 'therapyEnum') {
    const code = String(value ?? '').trim();
    if (THERAPY_TYPE_CODES.has(code as InpatientAdviceTherapyType)) {
      therapyType.value = code as InpatientAdviceTherapyType;
      return;
    }
  }
  const next = [...drugItems.value];
  const current = next[index];
  if (!current) return;
  next[index] = { ...current, [key]: value };
  // 同组滴速一致：改一条同步到同 groupId 全部药品行
  if (key === 'speedCode') {
    const gid = String(next[index]?.groupId ?? '').trim();
    const speed = String(value ?? '').trim() || undefined;
    if (gid) {
      for (let i = 0; i < next.length; i += 1) {
        if (i === index) {
          continue;
        }
        const row = next[i];
        if (!row || inferAdviceLineEditorKind(row) !== 'MEDICATION') {
          continue;
        }
        if (String(row.groupId ?? '').trim() !== gid) {
          continue;
        }
        next[i] = { ...row, speedCode: speed };
      }
    }
  }
  // 同组频次一致：改一条同步到同 groupId（BR-IP-ORD-033，避免主药 QD、溶媒 ST）
  if (key === 'frequency') {
    const gid = String(next[index]?.groupId ?? '').trim();
    const frequency = String(value ?? '').trim();
    if (gid && frequency) {
      for (let i = 0; i < next.length; i += 1) {
        if (i === index) {
          continue;
        }
        const row = next[i];
        if (!row || inferAdviceLineEditorKind(row) !== 'MEDICATION') {
          continue;
        }
        if (String(row.groupId ?? '').trim() !== gid) {
          continue;
        }
        next[i] = { ...row, frequency };
      }
    }
  }
  drugItems.value = next;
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
  refreshRowFrequencyExecutionCount,
  recalcRowTotalAmountForTargetUnit,
} = useAdviceFrequencyTotal({
  drugItems,
  isTcm,
  setField,
  therapyType,
});

/** 出院带药目录仅药品 */
const catalogScope = computed(() =>
  isInpatientDischargeMedicationTherapy(therapyType.value) ? 'MEDICATION_ONLY' : 'ALL',
);

watch(therapyType, (code) => {
  const longTerm = isInpatientLongTermMedicationTherapy(code);
  // 长期关自动算；临时/出院带药重开（与门诊一致，按住院临时拆分属性推总量）
  autoCalcTotalAmount.value = !longTerm;
  const isTemporary =
    String(code ?? '')
      .trim()
      .toUpperCase() === 'TEMPORARY';
  const temporaryRate = isTemporary
    ? defaultMedicationRateCode(props.medicationRateOptions ?? [], 'TEMPORARY')
    : '';
  // 已从列表回填为临时的行：保留已有频次，避免打开编辑时被「立即」覆盖
  const syncingFromLoadedTemporary =
    isTemporary &&
    drugItems.value.some(
      (item) =>
        String(item.therapyEnum ?? '')
          .trim()
          .toUpperCase() === 'TEMPORARY',
    );
  // 出院带药：移除已选诊疗/嘱托行（BR-IP-ORD-029）
  if (isInpatientDischargeMedicationTherapy(code)) {
    const before = drugItems.value.length;
    drugItems.value = drugItems.value.filter(
      (item) => inferAdviceLineEditorKind(item) !== 'SERVICE',
    );
    if (drugItems.value.length < before) {
      ElMessage.warning('出院带药仅允许开立药品，已移除诊疗行');
    }
  }
  drugItems.value = drugItems.value.map((item) => {
    const kind = inferAdviceLineEditorKind(item);
    if (kind === 'MEDICATION' || kind === 'SERVICE') {
      const fillTemporaryRate = isTemporary && temporaryRate && !syncingFromLoadedTemporary;
      // 切长期：已选「立即」须清空（长期不允许立即）
      const clearImmediateRate =
        longTerm &&
        isImmediateMedicationRateCode(item.frequency, props.medicationRateOptions ?? []);
      // 切到临时、总量还没落数：单位跟拆分属性（拆零单次取整 → 支），避免停在包装单位
      let totalAmountUnit = item.totalAmountUnit;
      let selectedDrugPrice = item.selectedDrugPrice;
      if (
        isTemporary &&
        kind === 'MEDICATION' &&
        !item.totalAmountManualOverride &&
        !(Number(item.totalAmount) > 0) &&
        String(item.selectedId ?? '').trim()
      ) {
        const natural = naturalTotalAmountUnitCode(item.partAttributeEnum, item.unitBands);
        if (natural) {
          totalAmountUnit = natural;
          const linePrice = resolveAdviceLineUnitPrice({
            bands: item.unitBands,
            catalogUnitPrice: item.catalogUnitPrice,
            totalAmountUnit: natural,
          });
          if (linePrice !== undefined) selectedDrugPrice = linePrice;
        }
      }
      const daysRaw = Number(item.medicationDays);
      // 临时/出院带药：天数未填时默认 1，否则频次执行次数为 0、总量推不出
      const needDefaultDays =
        !longTerm && kind === 'MEDICATION' && !(Number.isFinite(daysRaw) && daysRaw > 0);
      return {
        ...item,
        therapyEnum: code,
        totalAmountUnit,
        selectedDrugPrice,
        ...(longTerm && kind === 'MEDICATION' ? { medicationDays: undefined } : {}),
        ...(needDefaultDays ? { medicationDays: 1 } : {}),
        ...(fillTemporaryRate ? { frequency: temporaryRate } : {}),
        ...(clearImmediateRate ? { frequency: '' } : {}),
      };
    }
    return item;
  });
  // 切到临时/出院带药后按住院临时拆分属性重算总量
  if (!longTerm && !isTcm.value && autoCalcTotalAmount.value) {
    void nextTick(() => {
      drugItems.value.forEach((item, index) => {
        if (inferAdviceLineEditorKind(item) !== 'MEDICATION') return;
        if (!String(item.selectedId ?? '').trim() || item.totalAmountManualOverride) return;
        void refreshRowFrequencyExecutionCount(index);
      });
    });
  }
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

function markTotalAmountManualOverride(index: number) {
  setField(index, 'totalAmountManualOverride', true);
}

function handleTotalAmountManualInput(index: number, value: unknown) {
  markTotalAmountManualOverride(index);
  setField(index, 'totalAmount', parseOptionalNumberInput(value) as AdviceDrugItem['totalAmount']);
}

function handleTotalAmountUnitManualSelect(index: number, value: unknown) {
  const nu = String(value ?? '').trim();
  const item = drugItems.value[index];
  if (!item || !nu || nu === String(item.totalAmountUnit ?? '').trim()) return;

  // 自动算总量依赖频次执行次数；天数未齐时重算会直接返回，单位必须仍切过去（如盒 → 支）
  if (autoCalcTotalAmount.value && !item.totalAmountManualOverride) {
    recalcRowTotalAmountForTargetUnit(index, nu);
    if (String(drugItems.value[index]?.totalAmountUnit ?? '').trim() === nu) return;
  } else {
    markTotalAmountManualOverride(index);
  }
  handleTotalAmountUnitSelect(index, nu);
}

const clearMedicationOnlyFields = (): Partial<AdviceDrugItem> => ({
  singleDose: undefined,
  doseConvertRatio: undefined,
  doseBandConvertK: undefined,
  frequency: '',
  usage: '',
  speedCode: undefined,
  injectFlag: undefined,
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
  if (props.changeDoseMode) {
    ElMessage.warning('改量不可更换药品');
    return;
  }
  if (props.entrustCorrectionMode) {
    ElMessage.warning('改错不可更换医嘱项目');
    return;
  }
  if (isAdviceCatalogZeroStock(row)) {
    ElMessage.warning('库存不足');
    return;
  }
  const prev = drugItems.value[index];
  if (!prev) return;
  const base: Partial<AdviceDrugItem> = {
    /** 与目录下拉 `mapCatalogRowToOption` 的复合 id 一致，保存时组包取定义主键 */
    selectedId: String(row.id ?? '').trim(),
    selectedDrugName: row.name || '',
    selectedDrugSpec: row.spec || '',
    productTableName: String(row.productTableName ?? '').trim() || undefined,
  };
  const tbl = String(row.productTableName ?? '')
    .trim()
    .toLowerCase();
  if (isTcm.value) {
    mergeDrugRow(index, {
      ...base,
      selectedDrugPrice: row.price ?? '',
      ...buildTcmProductSelectPatch(row),
      ...pickCatalogChrgitmLvPatch(row),
    });
  } else if (tbl === 'wkf_activity_definition') {
    // 出院带药禁止选诊疗（含嘱托）
    if (isInpatientDischargeMedicationTherapy(therapyType.value)) {
      ElMessage.warning('出院带药仅允许开立药品医嘱');
      return;
    }
    const catalogRate = String(row.rateCode ?? '').trim();
    const defaultRate = defaultMedicationRateCode(
      props.medicationRateOptions ?? [],
      therapyType.value,
    );
    // 长期不得带入目录「立即」
    const rateForTherapy =
      isInpatientLongTermMedicationTherapy(therapyType.value) &&
      isImmediateMedicationRateCode(catalogRate, props.medicationRateOptions ?? [])
        ? defaultRate
        : catalogRate || defaultRate;
    const uCode = String(row.defaultUnitCode ?? '').trim() || '次';
    const uName = String(row.defaultUnitName ?? '').trim() || uCode;
    const categoryCode = String(row.categoryCode ?? '').trim();
    // 护理级别禁止从普通选品开立，须走顶部「护理」快捷（BR-IP-ORD-026⑥）
    if (categoryCode === INPATIENT_NURSING_LEVEL_CATEGORY_CODE) {
      ElMessage.warning('护理级别请通过顶部「护理」按钮开立');
      return;
    }
    const isEntrust =
      categoryCode === INPATIENT_ENTRUST_CATEGORY_CODE ||
      String(row.name ?? '').trim() === INPATIENT_ENTRUST_ACTIVITY_NAME;
    // 嘱托：执行科=开立科室（编辑卡不展示执行科，禁止目录医院根静默写入）
    const orderingOrgId = String(props.organizationUnitId ?? '').trim();
    const catalogOrgId = String(row.defaultPerformOrgId ?? '').trim();
    const orgId = isEntrust ? orderingOrgId || catalogOrgId : catalogOrgId;
    const orgName = isEntrust
      ? ''
      : String(row.defaultPerformOrgName ?? '').trim();
    mergeDrugRow(index, {
      ...base,
      selectedDrugPrice: row.price ?? '',
      ...clearMedicationOnlyFields(),
      ...pickCatalogChrgitmLvPatch(row),
      frequency: rateForTherapy,
      therapyEnum: therapyType.value,
      performOrgId: orgId || undefined,
      performOrgName: orgName || undefined,
      catalogCategoryCode: categoryCode || undefined,
      // 嘱托：数量/单位默认 1 次，正文待医生录入
      serviceQuantity: 1,
      totalAmount: 1,
      totalAmountUnit: uCode,
      totalUnitSalesCode: uCode,
      totalUnitSalesName: uName,
      entrustContent: isEntrust ? String(prev.entrustContent ?? '').trim() || undefined : undefined,
    });
  } else if (tbl === 'adm_device_definition') {
    ElMessage.warning('住院医生站不支持开立耗材医嘱');
    return;
  } else {
    const catalogPatch = buildWesternProductSelectPatch(prev, row);
    // 已在成组：优先本行频次，否则取同组任一非空频次，禁止目录默认 ST 冲掉主药 QD（BR-IP-ORD-033）
    const gid = String(prev.groupId ?? '').trim();
    let groupFreq = String(prev.frequency ?? '').trim();
    if (gid && !groupFreq) {
      for (const sibling of drugItems.value) {
        if (!sibling || String(sibling.groupId ?? '').trim() !== gid) {
          continue;
        }
        const sf = String(sibling.frequency ?? '').trim();
        if (sf) {
          groupFreq = sf;
          break;
        }
      }
    }
    if (gid && groupFreq) {
      catalogPatch.frequency = groupFreq;
    }
    let nextFreq = String(catalogPatch.frequency ?? prev.frequency ?? '').trim();
    const longTerm = isInpatientLongTermMedicationTherapy(therapyType.value);
    // 长期不得保留「立即」（目录/成组带入均拦）
    if (
      longTerm &&
      isImmediateMedicationRateCode(nextFreq, props.medicationRateOptions ?? [])
    ) {
      nextFreq = '';
      catalogPatch.frequency = '';
    }
    const daysRaw = Number(catalogPatch.medicationDays ?? prev.medicationDays);
    // 临时/出院带药：天数未填时默认 1，否则频次执行次数算不出、总量推不出
    const needDefaultDays = !longTerm && !(Number.isFinite(daysRaw) && daysRaw > 0);
    mergeDrugRow(index, {
      ...base,
      totalAmountManualOverride: false,
      ...catalogPatch,
      // 临时且目录未带频次：默认「立即」；长期空频次用非立即默认
      ...(!nextFreq
        ? {
            frequency: defaultMedicationRateCode(
              props.medicationRateOptions ?? [],
              therapyType.value,
            ),
          }
        : {}),
      ...(needDefaultDays ? { medicationDays: 1 } : {}),
    });
    // 临时/出院带药：按住院临时拆分属性（thoPartAttributeEnum→partAttributeEnum）自动算总量
    if (!isTcm.value && autoCalcTotalAmount.value && !longTerm) {
      void nextTick(() => refreshRowFrequencyExecutionCount(index));
    }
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
  void focusWesternPrimarySingleDose();
};

function validateEditorLineItem(item: AdviceDrugItem) {
  if (isTcm.value) {
    return props.validateRow ? props.validateRow(item) : false;
  }
  return validateWesternEditLineItem(item, therapyType.value);
}

function assertRowValid(item: AdviceDrugItem) {
  return validateEditorLineItem(item);
}

const collapsedTextOpts = computed(() => ({
  medicationRateOptions: props.medicationRateOptions ?? [],
  medicationRouteOptions: props.medicationRouteOptions ?? [],
}));

const getCollapsedSummary = (item: AdviceDrugItem) => {
  const kind = inferAdviceLineEditorKind(item);
  if (kind === 'DEVICE' || kind === 'SERVICE') {
    return formatNonMedicationCollapsedSummary(item, kind, collapsedTextOpts.value);
  }
  return formatWesternCollapsedSummary(item, collapsedTextOpts.value);
};

const getCollapsedTooltip = (item: AdviceDrugItem) => {
  const kind = inferAdviceLineEditorKind(item);
  if (kind === 'DEVICE' || kind === 'SERVICE') {
    const mid = formatNonMedicationCollapsedSummary(item, kind);
    const full = `${item.feeNature} | ${mid} | 总金额：${formatMoneyStrYuan(calcAdviceTotalFee(item))}`;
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
      ElMessage.warning(`请先完善第${currentEditingIndex + 1}条医嘱的必填项`);
      return;
    }
  }
  drugItems.value = drugItems.value.map((item, itemIndex) => ({
    ...item,
    expanded: itemIndex === index,
  }));
  void focusWesternPrimarySingleDose();
};

const handleDeleteDrug = (index: number) => {
  if (props.changeDoseMode) {
    ElMessage.warning('改量不可删除药品行');
    return;
  }
  if (props.entrustCorrectionMode) {
    ElMessage.warning('改错不可删除医嘱行');
    return;
  }
  const item = drugItems.value[index];
  if (!item) {
    return;
  }
  const requestId = String(item.medicationRequestId ?? '').trim();
  if (requestId) {
    // 已落库：交父级立即 DELETE；本地仅删会导致保存不带 DELETE
    emit('deleteDrug', index, {
      ...item,
      therapyEnum: String(item.therapyEnum ?? '').trim() || therapyType.value,
    });
    return;
  }
  if (drugItems.value.length <= 1) {
    ElMessage.warning('至少保留一条药品记录');
    return;
  }
  const deletedExpanded = item.expanded ?? false;
  let next = drugItems.value.filter((_, itemIndex) => itemIndex !== index);
  if (deletedExpanded && next.length > 0) {
    next = next.map((it, i) => ({ ...it, expanded: i === 0 }));
  }
  drugItems.value = next;
};

const handleAddDrug = () => {
  if (props.changeDoseMode) {
    ElMessage.warning('改量仅允许调整当前药品剂量与频次等');
    return;
  }
  if (props.entrustCorrectionMode) {
    ElMessage.warning('改错仅允许调整当前嘱托正文、频次与时间');
    return;
  }
  const lastItem = drugItems.value[drugItems.value.length - 1];
  if (!lastItem) return;
  const lastKind = inferAdviceLineEditorKind(lastItem);
  if (!assertRowValid(lastItem)) {
    ElMessage.warning('请先完善上一条医嘱的必填项后再添加');
    return;
  }
  const base: Partial<AdviceEditForm> = {
    orderType: lastItem.orderType,
    feeNature: lastItem.feeNature,
    // 皮试不继承上一行；默认不选，须医生手勾
    pharmacy: lastItem.pharmacy,
    usage: lastItem.usage,
    frequency: lastItem.frequency,
    speedCode: lastItem.speedCode,
    injectFlag: lastItem.injectFlag,
    medicationDays: isInpatientLongTermMedicationTherapy(therapyType.value)
      ? undefined
      : lastItem.medicationDays,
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

/** 顶栏保存：西药行带上当前长期/临时选择 */
const handleSaveGroup = () => {
  const invalidIndex = drugItems.value.findIndex((item) => !assertRowValid(item));
  if (invalidIndex !== -1) {
    ElMessage.warning(`第${invalidIndex + 1}条医嘱必填项未完成`);
    return;
  }
  const rows = drugItems.value.map((item) => {
    const kind = inferAdviceLineEditorKind(item);
    if (kind === 'SERVICE' || kind === 'MEDICATION') {
      return { ...item, therapyEnum: therapyType.value };
    }
    return item;
  });
  emit('saveGroup', rows);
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
    debouncedRecalcFrequencyTotal: () => debouncedRefreshFrequencyExecutionCount(index),
    debouncedEnsureFrequencyCountAndRecalcTotal: () =>
      debouncedEnsureFrequencyCountAndRecalcTotal(index),
    handleTotalAmountManualInput: (v) => handleTotalAmountManualInput(index, v),
    handleTotalAmountUnitManualSelect: (v) => handleTotalAmountUnitManualSelect(index, v),
  };
}

watch(
  () => props.initialGroup,
  () => {
    drugItems.value = getInitialDrugItems();
  },
  { deep: true },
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
      <div class="flex min-w-0 flex-1 flex-wrap items-center gap-2 text-sm">
        <div
          v-if="!isTcm && !changeDoseMode && !entrustCorrectionMode"
          class="advice-card-header__tabs"
          role="tablist"
          aria-label="医嘱类型"
        >
          <ElButton
            v-for="opt in therapyTypeOptions"
            :key="opt.value"
            link
            class="card-header-btn advice-card-header__tab"
            :class="{ 'is-active': therapyType === opt.value }"
            @click="selectTherapyType(opt.value)"
          >
            {{ opt.label }}
          </ElButton>
        </div>
        <span v-else-if="changeDoseMode" class="text-sm">改量 · 长期药品</span>
        <span v-else-if="entrustCorrectionMode" class="text-sm">改错 · 嘱托</span>
        <span v-if="isTcm && tcmGroupNo">组号 {{ tcmGroupNo }}</span>
        <template v-if="doseChangeStopTimeEditable">
          <span class="text-sm opacity-90">原嘱停嘱时间</span>
          <ElDatePicker
            v-model="doseChangeStopTimeModel"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm:ss"
            time-format="HH:mm:ss"
            :clearable="false"
            teleported
            class="change-dose-stop-time-picker"
            popper-class="ip-advice-time-picker-popper"
          />
        </template>
        <template v-if="entrustCorrectionMode">
          <span class="text-sm opacity-90">开立时间</span>
          <ElDatePicker
            v-model="correctionOpenedTimeModel"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            format="YYYY-MM-DD HH:mm:ss"
            time-format="HH:mm:ss"
            :clearable="false"
            teleported
            class="change-dose-stop-time-picker"
            popper-class="ip-advice-time-picker-popper"
          />
          <template v-if="correctionStopTimeEditable">
            <span class="text-sm opacity-90">停嘱时间</span>
            <ElDatePicker
              v-model="correctionStopTimeModel"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              format="YYYY-MM-DD HH:mm:ss"
              time-format="HH:mm:ss"
              :clearable="false"
              teleported
              class="change-dose-stop-time-picker"
              popper-class="ip-advice-time-picker-popper"
            />
          </template>
        </template>
      </div>
      <div class="flex items-center gap-2">
        <ElButton
          v-if="!isEntrustEditor && !changeDoseMode && !entrustCorrectionMode"
          link
          class="card-header-btn"
          @click="handleAddDrug"
        >
          追加药品
        </ElButton>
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
      </div>
    </div>

    <div ref="adviceCardBodyRef" class="advice-card-body bg-white px-3 py-2">
      <div
        v-for="(item, index) in drugItems"
        :key="`${item.selectedId}-${index}`"
        class="drug-entry"
      >
        <div
          class="drug-entry-top-row mb-2 min-w-0 items-center gap-2"
          :class="
            item.selectedId && !item.expanded && !isTcm
              ? 'drug-entry-top-row--western-collapsed'
              : 'drug-entry-top-row--search'
          "
        >
          <AdviceOrderSelect
            v-if="!isEntrustEditor"
            class="advice-order-select-cell min-w-0"
            :class="
              item.selectedId && !item.expanded && !isTcm
                ? 'advice-order-select-cell--compact shrink-0'
                : 'advice-order-select-cell--hero'
            "
            :expand-nonce="item.expanded && !isTcm ? (props.orderSelectExpandNonce ?? 0) : 0"
            :focus-trigger-nonce="item.expanded && !isTcm ? (props.orderSelectFocusNonce ?? 0) : 0"
            :model-value="item.selectedId"
            :display-label="item.selectedDrugName"
            keep-selected-label-on-open
            use-dialog
            :show-category-tabs="true"
            :placeholder="
              isInpatientDischargeMedicationTherapy(therapyType)
                ? '请选择药品（出院带药）'
                : '请选择药品/诊疗项目'
            "
            :columns="productColumns"
            :catalog-scope="catalogScope"
            :remote-method="queryProductOptions"
            @select="(row) => handleProductSelect(index, row)"
            @update:model-value="
              (value: unknown) => {
                const v = String(value ?? '').trim();
                setField(index, 'selectedId', v);
                if (!v) {
                  setField(index, 'productTableName', undefined);
                  setField(index, 'catalogCategoryCode', undefined);
                  setField(index, 'entrustContent', undefined);
                }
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
                | {{ item.feeNature }} | {{ getCollapsedSummary(item) }} | 总金额：{{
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
              v-if="
                !changeDoseMode &&
                !entrustCorrectionMode &&
                (drugItems.length > 1 || item.medicationRequestId)
              "
              link
              class="entry-action-btn danger"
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
            ></slot>
          </template>
          <template v-else>
            <AdviceWesternDrugFormPanel
              v-if="inferAdviceLineEditorKind(item) === 'MEDICATION'"
              v-model:auto-calc-total-amount="autoCalcTotalAmount"
              :hide-total-amount="isInpatientLongTermMedicationTherapy(therapyType)"
              :form-handlers="westernFormHandlers(index)"
              :item="item"
              :fee-nature-options="feeNatureOptions"
              :medication-rate-options="medicationRateOptions"
              :day-times-count-by-rate-code="dayTimesCountByRateCode"
              :medication-route-options="medicationRouteOptions"
              :medication-speed-options="medicationSpeedOptions"
            />
            <AdviceDeviceServiceFormPanel
              v-else
              :editor-kind="inferAdviceLineEditorKind(item) === 'DEVICE' ? 'DEVICE' : 'SERVICE'"
              :encounter-id="props.encounterId"
              :patient-id="props.patientId"
              :medication-rate-options="medicationRateOptions"
              :therapy-type="therapyType"
              :lock-entrust-type="entrustCorrectionMode"
              :item="item"
              :set-field="(k, v) => setField(index, k, v)"
            />
          </template>
        </div>
        <div v-else-if="item.selectedId && isTcm">
          <slot name="collapsed" :item="item" :index="index" :is-tcm="true"></slot>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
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
  background: var(--el-color-primary-dark-2);
  border-top-left-radius: 14px;
  border-top-right-radius: 14px;
}

.advice-card-body {
  border-bottom-left-radius: 14px;
  border-bottom-right-radius: 14px;
  background: var(--el-bg-color);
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

.change-dose-stop-time-picker {
  width: 168px;
}

.change-dose-stop-time-picker :deep(.el-input__wrapper) {
  background: rgb(255 255 255 / 92%);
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
</style>
