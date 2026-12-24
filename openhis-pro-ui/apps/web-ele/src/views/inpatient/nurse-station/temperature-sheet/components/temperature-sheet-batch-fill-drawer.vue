<script setup lang="ts">
import type { NurseStationModulePatient } from '../../components/nurse-station-module-patient.types';
import type { PatientItem } from '../../types';
import type { TemperatureSheetBatchFillRowDraft } from '../services/temperature-sheet-batch-fill';

import type { OptionDto } from '#/api/inpatient/nurse-station/inpatient-nurse-station.types';

import { computed, inject, nextTick, ref } from 'vue';

import { useVirtualList } from '@vueuse/core';
import dayjs from 'dayjs';
import { ElMessage } from 'element-plus';

import { TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT } from '#/views/inpatient/nurse-station/temperature-sheet/temperature-sheet-footer.config';
import { httpLoadNurseStationTemperatureSheetInit } from '#/api/inpatient/nurse-station/inpatient-nurse-station-temperature-sheet.http';
import { httpSaveNurseStationTemperatureSheetAtRecordedTime } from '#/api/inpatient/nurse-station/inpatient-nurse-station-temperature-sheet.http';
import { useFormKeyboardNavigation } from '#/hooks/use-form-keyboard-navigation';
import { useRequest } from '#/hooks/use-request';
import { nurseStationPatientListPanelContextKey } from '../../components/patient-list-panel.context';
import TemperatureSheetBatchFillRow from './temperature-sheet-batch-fill-row.vue';
import TemperatureSheetBottomTimePicker from './temperature-sheet-bottom-time-picker.vue';
import TemperatureSheetSingleFillDrawer from './temperature-sheet-single-fill-drawer.vue';
import {
  collectBatchTemperatureSheetSaveRequests,
  hasBatchFillRowSaveContent,
  isBatchFillRowPersisted,
  loadTemperatureSheetBatchFillRows,
  resolveDefaultBatchRecordTimeHm,
  saveTemperatureSheetBatchFillRows,
  TEMPERATURE_SHEET_BATCH_SAVE_LIMIT,
  type TemperatureSheetBatchSaveProgress,
} from '../services/temperature-sheet-batch-fill';
import {
  DAILY_FOUR_RECORD_TIMES,
  formatDailyFourReasonLabels,
  formatDailyFourReasonShortLabel,
  type TemperatureSheetDailyFourReason,
} from '../services/temperature-sheet-daily-four';
import {
  isTemperatureSheetAdmissionRecordDate,
  normalizeTemperatureSheetRecordTime,
  syncFillRowChartTimeSlot,
} from '../services/map-nurse-station-temperature-sheet';
import {
  buildSpecialEventLabelMap,
  buildSpecialEventSelectOptions,
  type TemperatureSheetSpecialEventOption,
  validateFillRowsSpecialEvents,
} from '../services/temperature-sheet-special-events';
import {
  isRecordDateTimeBeforeAdmission,
  parseDateTimeYmdHm,
  resolveTemperatureSheetChartTimeSlotFromHm,
} from '../services/temperature-sheet-time-format';
import '../styles/temperature-sheet-fill-drawer.css';

/** 批量行展示态（随日期/时点变，不随体征输入变，避免模板反复重算） */
interface TemperatureSheetBatchRowViewState {
  admissionDay: boolean;
  admissionHint: string;
  beforeAdmission: boolean;
  dailyFourLabel: string;
  dailyFourTitle: string;
  persisted: boolean;
}

defineOptions({
  name: 'TemperatureSheetBatchFillDrawer',
});

const visible = defineModel<boolean>('visible', { default: false });

const emit = defineEmits<{
  saved: [];
}>();

const listPanelContext = inject(nurseStationPatientListPanelContextKey, null);
const initRequest = useRequest(httpLoadNurseStationTemperatureSheetInit, { manual: true });

const recordDate = ref('');
/** 本次批量录入时间 HH:mm（默认落近日四时点） */
const activeRecordTime = ref(resolveDefaultBatchRecordTimeHm());
const batchRows = ref<TemperatureSheetBatchFillRowDraft[]>([]);
const loading = ref(false);
const saving = ref(false);
const loadProgress = ref({ done: 0, total: 0 });
/** 超 50 自动拆批保存时的工具栏进度文案；≤50 为空 */
const saveProgressText = ref('');
/**
 * 日四原因筛选（可多选；未选则显示全部）。
 * admission=入院后三天 / postOp=术后三天 / highTemp=体温偏高后三天 / levelOne=一级护理
 */
const dailyFourFilterReasons = ref<TemperatureSheetDailyFourReason[]>([]);
const batchFormAreaRef = ref<HTMLElement | null>(null);
const singleFillDrawerRef = ref<InstanceType<typeof TemperatureSheetSingleFillDrawer> | null>(null);
const specialEventOptions = ref<TemperatureSheetSpecialEventOption[]>([]);

const specialEventSelectOptions = computed(() =>
  buildSpecialEventSelectOptions(specialEventOptions.value),
);
const specialEventLabelMap = computed(() => buildSpecialEventLabelMap(specialEventOptions.value));

/** 将 init 接口 OptionDto 转为特殊事件下拉项 */
function mapSpecialEventOptionsFromInit(options: OptionDto[] | null | undefined) {
  return (options ?? [])
    .map((option) => ({
      label: (option.label ?? '').trim(),
      value: String(option.value ?? '').trim(),
    }))
    .filter((option) => option.value.length > 0);
}

/** 将左侧患者队列项映射为体温单模块入参 */
function mapPatientItemToModulePatient(item: PatientItem): NurseStationModulePatient {
  const regionName = listPanelContext?.regionNameByIdRecord.value[item.regionId] ?? '-';
  const wardName = listPanelContext?.wardNameByIdRecord.value[item.wardId] ?? '-';
  return {
    id: item.id,
    patientId: item.patientId,
    encounterBusNo: item.encounterBusNo,
    admissionAt: item.admissionTime ?? item.startTime,
    dischargeAt: item.endTime,
    bedNo: item.bedNo,
    name: item.name,
    gender: item.gender,
    age: item.age,
    nurseLevel: item.level,
    feeType: item.feeType,
    diagnosis: item.diagnosis,
    organizationName: (item.organizationName ?? '').trim() || undefined,
    organizationId: item.organizationId,
    regionName,
    wardName,
    pendingAudit: item.pendingAudit,
    pendingExecute: item.pendingExecute,
    accountId: item.accountId,
    accountBalance: item.accountBalance,
    accountBalanceDisplayMode: item.accountBalanceDisplayMode,
    accountBalanceSummaryText: item.accountBalanceSummaryText,
    accountBalanceSubText: item.accountBalanceSubText,
    availableBalance: item.availableBalance,
    pendingSettlementTotal: item.pendingSettlementTotal,
    lowBalanceWarning: item.lowBalanceWarning,
    riskTags: item.riskText ? [item.riskText] : [],
  };
}

/** 左侧筛选列表中的在院患者（批量录入数据源） */
const wardPatients = computed<NurseStationModulePatient[]>(() => {
  const rows = listPanelContext?.filteredPatients.value ?? [];
  return rows.map((item) => mapPatientItemToModulePatient(item));
});

const patientCountText = computed(() => `${wardPatients.value.length} 位患者`);
const dailyFourPatientCount = computed(
  () => batchRows.value.filter((row) => row.dailyFourReasons.length > 0).length,
);
/** 各日四原因人数（筛选勾选旁展示） */
const dailyFourFilterCounts = computed(() => {
  let admission = 0;
  let postOp = 0;
  let highTemp = 0;
  let levelOne = 0;
  for (const row of batchRows.value) {
    if (row.dailyFourReasons.includes('admission')) {
      admission += 1;
    }
    if (row.dailyFourReasons.includes('postOp')) {
      postOp += 1;
    }
    if (row.dailyFourReasons.includes('highTemp')) {
      highTemp += 1;
    }
    if (row.dailyFourReasons.includes('levelOne')) {
      levelOne += 1;
    }
  }
  return { admission, postOp, highTemp, levelOne };
});
const loadProgressText = computed(() => {
  if (!loading.value || loadProgress.value.total === 0) {
    return '';
  }
  return `加载中 ${loadProgress.value.done}/${loadProgress.value.total}`;
});
/** 待保存按「有内容的患者行」计，非 IF-IP-TMP-03 请求条数 */
const filledRowCount = computed(
  () =>
    batchRows.value.filter(
      (row) => hasBatchFillRowSaveContent(row) && !isBatchRowBeforeAdmission(row),
    ).length,
);

/**
 * 将拆批进度写成工具栏短文案。
 * @param progress 保存进度
 */
function formatBatchSaveProgressText(progress: TemperatureSheetBatchSaveProgress): string {
  return `保存中 第 ${progress.batchIndex + 1}/${progress.totalBatches} 批（${progress.doneRequests}/${progress.totalRequests}）`;
}
/** 日四快捷时点按钮 */
const dailyFourTimeOptions = DAILY_FOUR_RECORD_TIMES;

/** 按日四原因筛选源列表；未勾选则全部 */
function filterBatchRowsByDailyFourReasons(
  rows: TemperatureSheetBatchFillRowDraft[],
  reasons: TemperatureSheetDailyFourReason[],
): TemperatureSheetBatchFillRowDraft[] {
  if (reasons.length === 0) {
    return rows;
  }
  return rows.filter((row) => reasons.some((reason) => row.dailyFourReasons.includes(reason)));
}

/**
 * 可见行 + 展示态一并算出，模板只遍历一次。
 * 展示态不依赖体征输入字段，避免打字时整表重算。
 */
const visibleBatchRowViews = computed(() => {
  const dateYmd = recordDate.value.trim();
  const timeHm = activeRecordTime.value;
  const source = filterBatchRowsByDailyFourReasons(
    batchRows.value,
    dailyFourFilterReasons.value,
  );
  return source.map((row, index) => {
    const beforeAdmission =
      Boolean(dateYmd) &&
      isRecordDateTimeBeforeAdmission(dateYmd, timeHm, row.admissionAt);
    const state: TemperatureSheetBatchRowViewState = {
      beforeAdmission,
      admissionDay: isTemperatureSheetAdmissionRecordDate(dateYmd, row.admissionAt),
      admissionHint: resolveBatchRowAdmissionHintFor(row, dateYmd, timeHm, beforeAdmission),
      dailyFourLabel: formatDailyFourReasonShortLabel(row.dailyFourReasons),
      dailyFourTitle: formatDailyFourReasonTitle(row),
      persisted: isBatchFillRowPersisted(row),
    };
    return { row, index, state };
  });
});

/**
 * 虚拟列表固定占位 = 卡片高度 + 患者间距。
 * 间距必须加在外层 wrapper 上，不能加在绿色卡片上，否则空白会变成卡片内底色。
 */
/** 体征一行 + 补充一行（含过敏/备注），尽量压紧 */
const BATCH_VIRTUAL_CARD_HEIGHT = 122;
const BATCH_VIRTUAL_GAP = 10;
const BATCH_VIRTUAL_ITEM_HEIGHT = BATCH_VIRTUAL_CARD_HEIGHT + BATCH_VIRTUAL_GAP;

const {
  list: virtualBatchRows,
  containerProps: batchVirtualContainerProps,
  wrapperProps: batchVirtualWrapperProps,
  scrollTo: scrollBatchVirtualTo,
} = useVirtualList(visibleBatchRowViews, {
  itemHeight: BATCH_VIRTUAL_ITEM_HEIGHT,
  overscan: 12,
});

const { handleFormKeydown: handleBatchFormKeydownBase } = useFormKeyboardNavigation(
  batchFormAreaRef,
  {
    keys: ['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown', 'Enter'],
    resolveFocusIndex: ({ currentIndex, direction, event, focusable }) => {
      const currentTarget = focusable[currentIndex];
      const currentCell = currentTarget?.closest<HTMLElement>('.nav-cell');
      if ((event.key === 'ArrowUp' || event.key === 'ArrowDown') && currentCell) {
        const { navCol, navRow } = currentCell.dataset;
        if (navCol !== undefined && navRow !== undefined) {
          const nextRow = Number(navRow) + (event.key === 'ArrowUp' ? -1 : 1);
          const nextCell = batchFormAreaRef.value?.querySelector<HTMLElement>(
            `.nav-cell[data-nav-col="${navCol}"][data-nav-row="${nextRow}"]`,
          );
          if (nextCell) {
            const nextFocusableIndex = focusable.findIndex(
              (el) => el === nextCell || nextCell.contains(el),
            );
            if (nextFocusableIndex !== -1) return nextFocusableIndex;
          }
        }
      }
      return currentIndex + direction;
    },
  },
);

/**
 * 虚拟列表下先滚到目标行再导航，避免 ↑↓ 时下一行尚未挂载。
 */
async function handleBatchFormKeydown(event: KeyboardEvent): Promise<void> {
  if (event.key === 'ArrowUp' || event.key === 'ArrowDown') {
    const currentCell = (event.target as HTMLElement | null)?.closest?.('.nav-cell');
    const navRow = currentCell?.getAttribute('data-nav-row');
    const navCol = currentCell?.getAttribute('data-nav-col');
    if (navRow != null && navCol != null) {
      const nextRow = Number(navRow) + (event.key === 'ArrowUp' ? -1 : 1);
      if (nextRow >= 0 && nextRow < visibleBatchRowViews.value.length) {
        scrollBatchVirtualTo(nextRow);
        await nextTick();
        const nextCell = batchFormAreaRef.value?.querySelector<HTMLElement>(
          `.nav-cell[data-nav-col="${navCol}"][data-nav-row="${nextRow}"]`,
        );
        const nextInput = nextCell?.querySelector<HTMLInputElement>('input:not([disabled])');
        if (nextInput) {
          event.preventDefault();
          nextInput.focus();
          nextInput.select?.();
          return;
        }
      }
    }
  }
  handleBatchFormKeydownBase(event);
}

/** 初始化录入日期为今天 */
function initRecordDateIfEmpty(): void {
  if (!recordDate.value.trim()) {
    recordDate.value = dayjs().format('YYYY-MM-DD');
  }
}

/** 加载特殊事件字典（首次打开时） */
async function ensureSpecialEventOptionsLoaded(): Promise<void> {
  if (specialEventOptions.value.length > 0) {
    return;
  }
  const initRes = await initRequest.run();
  specialEventOptions.value = mapSpecialEventOptionsFromInit(initRes.specialEventOptions);
}

/** 加载批量回显数据 */
async function loadBatchRows(): Promise<void> {
  initRecordDateIfEmpty();
  if (!recordDate.value.trim()) {
    batchRows.value = [];
    return;
  }
  if (wardPatients.value.length === 0) {
    batchRows.value = [];
    ElMessage.warning('左侧患者列表为空，请先筛选病区患者');
    return;
  }

  loading.value = true;
  loadProgress.value = { done: 0, total: wardPatients.value.length };
  try {
    batchRows.value = await loadTemperatureSheetBatchFillRows(
      wardPatients.value,
      recordDate.value,
      activeRecordTime.value,
      (progress) => {
        loadProgress.value = progress;
      },
    );
  } finally {
    loading.value = false;
  }
}

/** 修改批量录入时间后刷新各患者该时分回显（不按入院时间抬升） */
function handleActiveRecordTimeChange(timeHm: string): void {
  const nextTime = normalizeTemperatureSheetRecordTime(timeHm);
  if (!nextTime || nextTime === activeRecordTime.value) {
    return;
  }
  activeRecordTime.value = nextTime;
  if (visible.value) {
    void loadBatchRows();
  }
}

/** 预加载数据后再打开抽屉，避免滑入后内容撑高导致二次上弹 */
async function prepareOpen(): Promise<void> {
  initRecordDateIfEmpty();
  activeRecordTime.value = resolveDefaultBatchRecordTimeHm();
  await ensureSpecialEventOptionsLoaded();
  await loadBatchRows();
}

/** 打开后聚焦首个体温输入框 */
async function focusFirstInput(): Promise<void> {
  await nextTick();
  const firstInput = batchFormAreaRef.value?.querySelector<HTMLInputElement>(
    '.batch-row .el-input input',
  );
  firstInput?.focus();
}

/** 录入日期加减天数并重新加载 */
function shiftRecordDateByDays(offset: number): void {
  const base = recordDate.value?.trim() ? dayjs(recordDate.value) : dayjs();
  if (!base.isValid()) {
    return;
  }
  recordDate.value = base.add(offset, 'day').format('YYYY-MM-DD');
  if (visible.value) {
    void loadBatchRows();
  }
}

/** 当前批量日期+时间是否早于该患者入院时间 */
function isBatchRowBeforeAdmission(row: TemperatureSheetBatchFillRowDraft): boolean {
  const dateYmd = recordDate.value.trim();
  if (!dateYmd) {
    return false;
  }
  return isRecordDateTimeBeforeAdmission(dateYmd, activeRecordTime.value, row.admissionAt);
}

/** 组装早于入院提示文案 */
function resolveBatchRowAdmissionHintFor(
  row: TemperatureSheetBatchFillRowDraft,
  dateYmd: string,
  _timeHm: string,
  beforeAdmission: boolean,
): string {
  if (!beforeAdmission) {
    return '';
  }
  const admission = parseDateTimeYmdHm(row.admissionAt);
  if (!admission) {
    return '测量时间早于入院时间，该患者本次不录入';
  }
  if (dateYmd < admission.dateYmd) {
    return `录入日期早于入院时间 ${admission.dateYmd} ${admission.hm}，该患者本次不录入`;
  }
  return `测量时间早于入院时间 ${admission.hm}，该患者本次不录入`;
}

/** 日四原因完整提示 */
function formatDailyFourReasonTitle(row: TemperatureSheetBatchFillRowDraft): string {
  const labels = formatDailyFourReasonLabels(row.dailyFourReasons);
  if (labels.length === 0) {
    return '';
  }
  return `日四体温：${labels.join('、')}`;
}

/** 早于入院且有内容的患者摘要（整批都无法保存时提示） */
function formatBeforeAdmissionSkipMessage(rows: TemperatureSheetBatchFillRowDraft[]): string {
  const preview = rows
    .slice(0, 3)
    .map((row) => `${row.bedNo} ${row.name}`)
    .join('、');
  const suffix = rows.length > 3 ? ` 等 ${rows.length} 人` : '';
  return `${preview}${suffix} 的测量时间早于入院时间，未保存`;
}

/** 保存前校验各行特殊事件（早于入院的患者不参与本次保存） */
function validateBatchSpecialEvents(rows: TemperatureSheetBatchFillRowDraft[]): string | null {
  for (const row of rows) {
    const error = validateFillRowsSpecialEvents([row.slotRow], specialEventLabelMap.value);
    if (error) {
      return `${row.bedNo} ${row.name}：${error}`;
    }
  }
  return null;
}

/** 打开该患者的单人全时点录入抽屉（日四患者会预制 06/10/14/18） */
async function openSingleFillForRow(row: TemperatureSheetBatchFillRowDraft): Promise<void> {
  const drawer = singleFillDrawerRef.value;
  if (!drawer) {
    return;
  }
  await drawer.open({
    patient: {
      encounterId: row.encounterId,
      patientId: row.patientId,
      bedNo: row.bedNo,
      name: row.name,
      gender: row.gender,
      admissionAt: row.admissionAt,
      nurseLevel: row.nurseLevel,
    },
    recordDate: recordDate.value,
    activeTimeSlot: resolveTemperatureSheetChartTimeSlotFromHm(activeRecordTime.value),
  });
}

/** 单人录入保存后刷新批量列表对应行 */
async function handleSingleFillSaved(): Promise<void> {
  if (!visible.value || !recordDate.value.trim()) {
    return;
  }
  await loadBatchRows();
  emit('saved');
}

/** 批量保存已填写行 */
async function handleSaveBatch(): Promise<void> {
  if (!recordDate.value.trim()) {
    ElMessage.warning('请选择录入日期');
    return;
  }
  if (!activeRecordTime.value.trim()) {
    ElMessage.warning('请选择录入时间');
    return;
  }

  // 写回统一录入时间到各行（防止中途改时间未刷新）
  const normalizedTime = normalizeTemperatureSheetRecordTime(activeRecordTime.value);
  for (const row of batchRows.value) {
    row.slotRow.recordTime = normalizedTime;
    syncFillRowChartTimeSlot(row.slotRow);
  }

  // 早于入院的患者只做行内提醒，不拦截其他人的时间，也不参与本次保存
  const savableRows = batchRows.value.filter((row) => !isBatchRowBeforeAdmission(row));
  const skippedRows = batchRows.value.filter(
    (row) => isBatchRowBeforeAdmission(row) && hasBatchFillRowSaveContent(row),
  );

  const specialEventError = validateBatchSpecialEvents(savableRows);
  if (specialEventError) {
    ElMessage.warning(specialEventError);
    return;
  }

  const saveRequests = collectBatchTemperatureSheetSaveRequests(savableRows, recordDate.value);
  if (saveRequests.length === 0) {
    if (skippedRows.length > 0) {
      ElMessage.warning(formatBeforeAdmissionSkipMessage(skippedRows));
      return;
    }
    ElMessage.warning('请至少为一位患者填写生命体征或补充记录');
    return;
  }

  // 对齐医嘱取消执行：超 TEMPERATURE_SHEET_BATCH_SAVE_LIMIT 自动拆批，禁止硬拦
  const totalRequests = saveRequests.length;
  const needProgress = totalRequests > TEMPERATURE_SHEET_BATCH_SAVE_LIMIT;
  const totalBatches = Math.ceil(totalRequests / TEMPERATURE_SHEET_BATCH_SAVE_LIMIT);
  if (needProgress) {
    ElMessage.info(
      `共 ${totalRequests} 条保存请求（含补充记录拆分），将自动分 ${totalBatches} 批提交`,
    );
  }

  const rowByEncounterId = new Map(batchRows.value.map((row) => [row.encounterId, row] as const));

  saving.value = true;
  saveProgressText.value = '';
  /** 仅超限拆批时回写工具栏进度；≤上限不打扰 */
  let onSaveProgress: ((progress: TemperatureSheetBatchSaveProgress) => void) | undefined;
  if (needProgress) {
    onSaveProgress = (progress) => {
      saveProgressText.value = formatBatchSaveProgressText(progress);
    };
  }
  try {
    const result = await saveTemperatureSheetBatchFillRows(
      saveRequests,
      rowByEncounterId,
      httpSaveNurseStationTemperatureSheetAtRecordedTime,
      onSaveProgress,
    );
    if (result.savedCount > 0) {
      ElMessage.success(`已保存 ${result.savedCount} 位患者的体温记录`);
      emit('saved');
    }
    if (result.failedPatients.length > 0) {
      const preview = result.failedPatients
        .slice(0, 3)
        .map((item) => `${item.bedNo}床 ${item.name}`)
        .join('、');
      const suffix =
        result.failedPatients.length > 3 ? ` 等 ${result.failedPatients.length} 人` : '';
      ElMessage.warning(`部分保存失败：${preview}${suffix}`);
    }
  } finally {
    saving.value = false;
    saveProgressText.value = '';
  }
}

defineExpose({
  prepareOpen,
  focusFirstInput,
});
</script>

<template>
  <ElDrawer
    v-model="visible"
    :append-to-body="true"
    :destroy-on-close="false"
    :with-header="false"
    class="temp-batch-fill-drawer"
    direction="btt"
    size="82%"
  >
    <div ref="batchFormAreaRef" class="batch-fill-drawer" @keydown="handleBatchFormKeydown">
      <div class="batch-toolbar">
        <div class="batch-toolbar-left">
          <div class="batch-record-date-nav">
            <ElDatePicker
              v-model="recordDate"
              format="YYYY-MM-DD"
              placeholder="录入日期"
              popper-class="temperature-sheet-fill-popper"
              teleported
              type="date"
              value-format="YYYY-MM-DD"
              @change="loadBatchRows"
            />
            <div class="batch-record-time">
              <span class="batch-record-time-label">时间</span>
              <TemperatureSheetBottomTimePicker
                :model-value="activeRecordTime"
                @update:model-value="handleActiveRecordTimeChange"
              />
            </div>
            <div class="batch-daily-four-times" title="日四体温快捷时点 06/10/14/18">
              <span class="batch-daily-four-times-label">日四</span>
              <div class="batch-daily-four-times-group" role="group" aria-label="日四时点">
                <button
                  v-for="hm in dailyFourTimeOptions"
                  :key="hm"
                  class="batch-daily-four-time-btn"
                  :class="{ 'is-active': activeRecordTime === hm }"
                  type="button"
                  @click="handleActiveRecordTimeChange(hm)"
                >
                  {{ hm.slice(0, 2) }}
                </button>
              </div>
            </div>
            <ElButton plain size="small" @click="shiftRecordDateByDays(-1)">上一天</ElButton>
            <ElButton plain size="small" @click="shiftRecordDateByDays(1)">下一天</ElButton>
          </div>
          <ElTag type="info">{{ patientCountText }} · {{ activeRecordTime }}</ElTag>
          <ElTag v-if="dailyFourPatientCount > 0" type="warning">
            日四 {{ dailyFourPatientCount }} 人
          </ElTag>
          <ElTag v-if="loadProgressText" type="warning">{{ loadProgressText }}</ElTag>
          <ElTag v-if="saveProgressText" type="warning">{{ saveProgressText }}</ElTag>
        </div>
        <div class="batch-toolbar-right">
          <ElTag type="success">待保存 {{ filledRowCount }} 人</ElTag>
          <ElTag size="small" type="info">姓名可点开单人录入</ElTag>
          <ElTag type="info">键盘：←/→ 切换，↑/↓ 同列下一位患者</ElTag>
        </div>
      </div>

      <div class="batch-filter-bar">
        <span class="batch-filter-label">患者筛选</span>
        <ElCheckboxGroup v-model="dailyFourFilterReasons" class="batch-filter-group">
          <ElCheckbox border label="admission" size="small">
            入院后三天（{{ dailyFourFilterCounts.admission }}）
          </ElCheckbox>
          <ElCheckbox border label="postOp" size="small">
            术后三天（{{ dailyFourFilterCounts.postOp }}）
          </ElCheckbox>
          <ElCheckbox border label="highTemp" size="small">
            体温偏高后三天（{{ dailyFourFilterCounts.highTemp }}）
          </ElCheckbox>
          <ElCheckbox border label="levelOne" size="small">
            一级护理（{{ dailyFourFilterCounts.levelOne }}）
          </ElCheckbox>
        </ElCheckboxGroup>
        <ElButton
          v-if="dailyFourFilterReasons.length > 0"
          link
          size="small"
          type="primary"
          @click="dailyFourFilterReasons = []"
        >
          清除筛选
        </ElButton>
        <span class="batch-filter-hint">未勾选显示全部；可多选</span>
        <div class="batch-color-legend" title="患者行背景色含义">
          <span class="batch-color-legend-label">背景色</span>
          <span class="batch-color-swatch is-normal">普通</span>
          <span class="batch-color-swatch is-daily-four">日四</span>
          <span class="batch-color-swatch is-persisted">已保存</span>
          <span class="batch-color-swatch is-before-admission">早于入院</span>
          <span class="batch-color-swatch is-load-error">加载失败</span>
        </div>
      </div>

      <section class="batch-card">
        <header class="batch-card-title">生命体征（按时间批量录入）</header>

        <div v-loading="loading" class="batch-card-body">
          <div
            class="batch-grid-head"
            :class="{ 'has-oxygen-pct': TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT }"
          >
            <span>床号</span>
            <span>姓名</span>
            <span>体温(℃)</span>
            <span>脉搏</span>
            <span>呼吸</span>
            <span v-if="TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT">摄氧%</span>
            <span>收缩压</span>
            <span>舒张压</span>
            <span>特殊</span>
          </div>

          <div class="batch-grid-scroll" v-bind="batchVirtualContainerProps">
            <ElEmpty
              v-if="!loading && visibleBatchRowViews.length === 0"
              :description="
                dailyFourFilterReasons.length > 0 && batchRows.length > 0
                  ? '当前筛选下无匹配患者'
                  : '暂无患者可录入'
              "
            />

            <div v-else v-bind="batchVirtualWrapperProps">
              <div
                v-for="item in virtualBatchRows"
                :key="item.data.row.encounterId"
                class="batch-virtual-item"
                :style="{ height: `${BATCH_VIRTUAL_ITEM_HEIGHT}px` }"
              >
                <TemperatureSheetBatchFillRow
                  :admission-day="item.data.state.admissionDay"
                  :admission-hint="item.data.state.admissionHint"
                  :before-admission="item.data.state.beforeAdmission"
                  :daily-four-label="item.data.state.dailyFourLabel"
                  :daily-four-title="item.data.state.dailyFourTitle"
                  :index="item.data.index"
                  :persisted="item.data.state.persisted"
                  :row="item.data.row"
                  :special-event-select-options="specialEventSelectOptions"
                  class="batch-virtual-card"
                  @open-single="openSingleFillForRow"
                />
              </div>
            </div>
          </div>
        </div>
      </section>
    </div>

    <template #footer>
      <div class="batch-footer">
        <ElButton @click="visible = false">取消</ElButton>
        <ElButton :loading="saving" type="primary" @click="handleSaveBatch">保存</ElButton>
      </div>
    </template>
  </ElDrawer>

  <TemperatureSheetSingleFillDrawer ref="singleFillDrawerRef" @saved="handleSingleFillSaved" />
</template>

<style scoped>
.batch-fill-drawer {
  display: flex;
  flex-direction: column;
  gap: 4px;
  height: 100%;
  min-height: 0;
}
.batch-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 2px;
  flex-shrink: 0;
}
.batch-toolbar-left,
.batch-toolbar-right {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.batch-record-date-nav {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}
.batch-record-time {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 140px;
}
.batch-record-time-label {
  flex-shrink: 0;
  font-size: 12px;
  color: var(--el-text-color-regular);
}
.batch-record-time :deep(.bottom-time-trigger) {
  width: 100%;
}
.batch-daily-four-times {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}
.batch-daily-four-times-label {
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
  white-space: nowrap;
}
.batch-daily-four-times-group {
  display: inline-flex;
  align-items: stretch;
  overflow: hidden;
  border: 1px solid #94a3b8;
  border-radius: 6px;
  background: #fff;
}
.batch-daily-four-time-btn {
  margin: 0;
  padding: 0 12px;
  min-width: 40px;
  height: 28px;
  border: none;
  border-right: 1px solid #cbd5e1;
  background: #fff;
  color: #334155;
  font-size: 13px;
  font-weight: 600;
  line-height: 28px;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
}
.batch-daily-four-time-btn:last-child {
  border-right: none;
}
.batch-daily-four-time-btn:hover {
  background: #f1f5f9;
  color: #0f172a;
}
.batch-daily-four-time-btn.is-active {
  background: var(--el-color-primary);
  color: #fff;
}
.batch-daily-four-time-btn.is-active:hover {
  background: var(--el-color-primary);
  color: #fff;
  filter: brightness(1.05);
}
.batch-card {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
  overflow: hidden;
}
.batch-card-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 32px;
  padding: 0 8px;
  font-size: 13px;
  font-weight: 600;
  color: #334155;
  background: #f8fafc;
  border-bottom: 1px solid #e5e7eb;
  flex-shrink: 0;
}
.batch-card-body {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}
.batch-grid-head {
  display: grid;
  grid-template-columns: 72px 132px repeat(5, 160px) minmax(0, 1fr);
  gap: 8px;
  align-items: center;
  padding: 6px 8px;
  background: #eff6ff;
  font-size: 12px;
  color: #334155;
  text-align: center;
  flex-shrink: 0;
}
.batch-grid-head.has-oxygen-pct {
  grid-template-columns: 72px 132px repeat(6, 160px) minmax(0, 1fr);
}
.batch-filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  flex-shrink: 0;
  padding: 6px 8px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #f8fafc;
}
.batch-filter-label {
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
}
.batch-filter-group {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 6px;
}
.batch-filter-group :deep(.el-checkbox) {
  margin-right: 0;
}
.batch-filter-hint {
  font-size: 12px;
  color: #94a3b8;
}
.batch-color-legend {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-left: auto;
}
.batch-color-legend-label {
  font-size: 12px;
  font-weight: 600;
  color: #475569;
}
.batch-color-swatch {
  display: inline-flex;
  align-items: center;
  padding: 0 8px;
  border: 1px solid #94a3b8;
  border-radius: 4px;
  font-size: 12px;
  line-height: 22px;
  color: #0f172a;
}
.batch-color-swatch.is-normal {
  background: #f5f7fa;
  border-color: #cbd5e1;
}
.batch-color-swatch.is-daily-four {
  background: #fef6d0;
  border-color: #facc15;
}
.batch-color-swatch.is-persisted {
  background: #e8f8ee;
  border-color: #86efac;
}
.batch-color-swatch.is-before-admission {
  background: #fff1e0;
  border-color: #fdba74;
}
.batch-color-swatch.is-load-error {
  background: #fee8e8;
  border-color: #fca5a5;
}
.batch-grid-scroll {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 8px;
  background: #eef2f6;
}
/* 本页表单边框加深；聚焦高亮加粗，避免黄/绿底上看不清 */
.batch-fill-drawer :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px #64748b inset;
  transition: box-shadow 0.12s ease, background-color 0.12s ease;
}
.batch-fill-drawer :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px #334155 inset;
}
.batch-fill-drawer :deep(.el-input__wrapper.is-focus) {
  background: #eff6ff;
  box-shadow:
    0 0 0 2px var(--el-color-primary) inset,
    0 0 0 3px rgb(37 99 235 / 22%);
}
.batch-fill-drawer :deep(.el-select__wrapper) {
  box-shadow: 0 0 0 1px #64748b inset;
  transition: box-shadow 0.12s ease, background-color 0.12s ease;
}
.batch-fill-drawer :deep(.el-select__wrapper.is-focused) {
  background: #eff6ff;
  box-shadow:
    0 0 0 2px var(--el-color-primary) inset,
    0 0 0 3px rgb(37 99 235 / 22%);
}
.batch-virtual-item {
  box-sizing: border-box;
  /* 底部 12px 露列表灰底 = 患者与患者之间的间距 */
  padding-bottom: 12px;
}
.batch-virtual-card {
  display: block;
  height: 100%;
}
.batch-footer {
  display: flex;
  justify-content: flex-end;
  gap: 4px;
}
</style>
