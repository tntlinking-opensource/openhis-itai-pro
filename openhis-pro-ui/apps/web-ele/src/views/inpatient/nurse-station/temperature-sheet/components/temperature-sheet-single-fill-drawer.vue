<script setup lang="ts">
import type {
  TemperatureSheetExtraRecordDraft,
  TemperatureSheetFillRowDraft,
} from '../services/map-nurse-station-temperature-sheet';
import type {
  TemperatureSheetSpecialEventOption,
  TemperatureSheetSpecialEventStore,
} from '../services/temperature-sheet-special-events';

import type { TemperatureSheetTimeSlot } from '#/api/inpatient/nurse-station/inpatient-nurse-station-temperature-sheet.types';
import type { OptionDto } from '#/api/inpatient/nurse-station/inpatient-nurse-station.types';

import { computed, nextTick, ref, watch } from 'vue';

import dayjs from 'dayjs';
import { ElMessage } from 'element-plus';

import {
  resolveTemperatureSheetPreviousDayTipNames,
  TEMPERATURE_SHEET_EXTRA_INPUT_LABELS,
  TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES,
  TEMPERATURE_SHEET_SHOW_ALLERGY_DRUG_INPUT,
  TEMPERATURE_SHEET_SHOW_DRAINAGE_INPUT,
  TEMPERATURE_SHEET_SHOW_OTHER_INPUT,
  TEMPERATURE_SHEET_SHOW_OUTPUT_INPUT,
  TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT,
  TEMPERATURE_SHEET_SHOW_REMARK_INPUT,
  TEMPERATURE_SHEET_SHOW_URINE_VOL_INPUT,
  TEMPERATURE_SHEET_SHOW_WAIST_INPUT,
} from '#/views/inpatient/nurse-station/temperature-sheet/temperature-sheet-footer.config';
import {
  httpDeleteNurseStationTemperatureSheet,
  httpGetNurseStationTemperatureSheetData,
  httpLoadNurseStationTemperatureSheetInit,
  httpSaveNurseStationTemperatureSheetAtRecordedTime,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-temperature-sheet.http';
import { useFormKeyboardNavigation } from '#/hooks/use-form-keyboard-navigation';
import { useRequest } from '#/hooks/use-request';

import {
  applyFillSlotsToEditableDraft,
  applySavedVitalSignIdsToFillRows,
  buildPostoperativeDaysByDateForWindow,
  clearTemperatureSheetPreviousDaySupplementFields,
  collectTemperatureSheetClearedVitalSignIds,
  collectTemperatureSheetSaveRequests,
  createDefaultEditableFillRows,
  createEmptyExtraRecord,
  createEmptyFillRow,
  formatTemperatureSheetDisplayDate,
  formatTemperatureSheetTimeSlotHm,
  hasEditableFillRowVitalContent,
  isBloodPressureInputDisabled,
  isTemperatureSheetAdmissionRecordDate,
  resolveMergedTemperatureSheetGridRows,
  shiftTemperatureSheetRecordDateYmd,
  syncFillRowChartTimeSlot,
} from '../services/map-nurse-station-temperature-sheet';
import {
  collectDailyFourHighTempDates,
  formatDailyFourReasonLabels,
  resolveDailyFourHighTempLookbackStartDate,
  resolveDailyFourPrefabricateTimes,
  resolveDailyFourStatus,
  resolveTemperatureSheetPageIndexForRecordDate,
} from '../services/temperature-sheet-daily-four';
import {
  buildSpecialEventLabelMap,
  buildSpecialEventSelectOptions,
  buildSpecialEventStoreFromGridRows,
  collectSurgeryDatesFromSpecialEventStore,
  createEmptySpecialEventStore,
  extractSlotFlagsFromFillRows,
  mergeSlotFlagsForDate,
  syncSpecialEventShortcutFields,
  syncSpecialEventTimesOnSelectionChange,
  validateFillRowsSpecialEvents,
  validateSpecialEventStore,
} from '../services/temperature-sheet-special-events';
import {
  isRecordDateTimeBeforeAdmission,
  resolveAdmissionDateYmd,
  resolveMinRecordHmForDate,
} from '../services/temperature-sheet-time-format';
import TemperatureSheetFillSlotSpecial from './temperature-sheet-fill-slot-special.vue';
import TemperatureSheetBottomTimePicker from './temperature-sheet-bottom-time-picker.vue';
import '../styles/temperature-sheet-fill-drawer.css';

defineOptions({
  name: 'TemperatureSheetSingleFillDrawer',
});

/** 单人录入目标患者 */
export interface TemperatureSheetSingleFillPatient {
  admissionAt?: string;
  bedNo: string;
  encounterId: string;
  gender?: string;
  name: string;
  /** 护理级别展示名（一级护理每日日四） */
  nurseLevel?: string;
  patientId: string;
}

interface Props {
  /** 嵌套在批量抽屉之上时提高层级 */
  zIndex?: number;
}

const props = withDefaults(defineProps<Props>(), {
  zIndex: 3001,
});

const visible = defineModel<boolean>('visible', { default: false });

const emit = defineEmits<{
  saved: [encounterId: string];
}>();

const WINDOW_DAY_COUNT = 7;
const WINDOW_RANGE = '7d' as const;

const dataRequest = useRequest(httpGetNurseStationTemperatureSheetData, { manual: true });
const initRequest = useRequest(httpLoadNurseStationTemperatureSheetInit, { manual: true });

const currentPatient = ref<TemperatureSheetSingleFillPatient | null>(null);
const recordDate = ref('');
const activeFillSlotIndex = ref(0);
const savingAll = ref(false);
/** 正在删除的录入行下标；空串表示无进行中删除 */
const deletingFillRowIndex = ref<null | number>(null);
/** 上一天/下一天切换中的方向；null 表示非按钮触发的加载 */
const shiftingDayOffset = ref<null | number>(null);
const fillFormAreaRef = ref<HTMLElement | null>(null);
const tempRecordRows = ref<TemperatureSheetFillRowDraft[]>(createDefaultEditableFillRows());
const extraRecord = ref<TemperatureSheetExtraRecordDraft>(createEmptyExtraRecord());
const specialEventStore = ref<TemperatureSheetSpecialEventStore>(createEmptySpecialEventStore());
const specialEventOptions = ref<TemperatureSheetSpecialEventOption[]>([]);

const specialEventSelectOptions = computed(() =>
  buildSpecialEventSelectOptions(specialEventOptions.value),
);
const specialEventLabelMap = computed(() => buildSpecialEventLabelMap(specialEventOptions.value));
/** 单人录入最多条数（防误点） */
const MAX_EDITABLE_FILL_ROWS = 48;
const canAddFillRow = computed(() => tempRecordRows.value.length < MAX_EDITABLE_FILL_ROWS);

const patientTitleText = computed(() => {
  const patient = currentPatient.value;
  if (!patient) {
    return '';
  }
  const bedNo = patient.bedNo?.trim() || '-';
  const name = patient.name?.trim() || '-';
  const gender = patient.gender?.trim();
  return gender ? `${bedNo}床 ${name}（${gender}）` : `${bedNo}床 ${name}`;
});

/** 补充记录中前一日统计项的归属日期（录入日 - 1） */
const supplementStatisticalDateLabel = computed(() => {
  const entryDate = recordDate.value.trim();
  if (!entryDate) {
    return '';
  }
  return formatTemperatureSheetDisplayDate(shiftTemperatureSheetRecordDateYmd(entryDate, -1));
});

/** 当前录入日是否为入院日（入院日不填前一日统计项） */
const isAdmissionDayRecord = computed(() =>
  isTemperatureSheetAdmissionRecordDate(recordDate.value, currentPatient.value?.admissionAt),
);

/** 前一日统计项名称（随院点底部行变化） */
const previousDayTipNames = computed(() => resolveTemperatureSheetPreviousDayTipNames());

/** 入院日 YYYY-MM-DD；无入院时间时为空 */
const admissionDateYmd = computed(() => resolveAdmissionDateYmd(currentPatient.value?.admissionAt));

/** 入院日当天的测量时间下限；非入院日为空 */
const minRecordHm = computed(() =>
  resolveMinRecordHmForDate(recordDate.value, currentPatient.value?.admissionAt),
);

/** 当前录入日的日四状态（入院后三天/术后三天/体温偏高后三天/一级护理） */
const dailyFourStatus = ref(resolveDailyFourStatus({ recordDate: '' }));

/** 日四原因文案（工具栏提示） */
const dailyFourHintText = computed(() => {
  if (!dailyFourStatus.value.required) {
    return '';
  }
  return `日四体温：${formatDailyFourReasonLabels(dailyFourStatus.value.reasons).join('、')}（已预制 06/10/14/18）`;
});

/** 上一天是否可点（不可早于入院日） */
const canShiftToPreviousDay = computed(() => {
  const admissionDate = admissionDateYmd.value;
  const currentDate = recordDate.value.trim();
  if (!admissionDate || !currentDate) {
    return true;
  }
  return currentDate > admissionDate;
});

/** 日期选择器禁用入院日之前的日期 */
function isRecordDateDisabled(date: Date): boolean {
  const admissionDate = admissionDateYmd.value;
  if (!admissionDate) {
    return false;
  }
  return dayjs(date).format('YYYY-MM-DD') < admissionDate;
}

/** 将录入日抬到不低于入院日 */
function clampRecordDateToAdmission(dateYmd: string): string {
  const admissionDate = resolveAdmissionDateYmd(currentPatient.value?.admissionAt);
  const nextDate = dateYmd.trim();
  if (!admissionDate || !nextDate) {
    return nextDate;
  }
  if (nextDate < admissionDate) {
    return admissionDate;
  }
  return nextDate;
}

const { handleFormKeydown: handleFillFormKeydown } = useFormKeyboardNavigation(fillFormAreaRef, {
  keys: ['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown', 'Enter'],
  resolveFocusIndex: ({ currentIndex, direction, event, focusable }) => {
    const currentTarget = focusable[currentIndex];
    const currentCell = currentTarget?.closest<HTMLElement>('.nav-cell');
    if ((event.key === 'ArrowUp' || event.key === 'ArrowDown') && currentCell) {
      const { navCol, navGroup, navRow } = currentCell.dataset;
      if (navGroup === 'vital' && navCol !== undefined && navRow !== undefined) {
        const nextRow = Number(navRow) + (event.key === 'ArrowUp' ? -1 : 1);
        const nextCell = fillFormAreaRef.value?.querySelector<HTMLElement>(
          `.nav-cell[data-nav-group="${navGroup}"][data-nav-col="${navCol}"][data-nav-row="${nextRow}"]`,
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
});

/** 将 init 接口 OptionDto 转为特殊事件下拉项 */
function mapSpecialEventOptionsFromInit(options: OptionDto[] | null | undefined) {
  return (options ?? [])
    .map((option) => ({
      label: (option.label ?? '').trim(),
      value: String(option.value ?? '').trim(),
    }))
    .filter((option) => option.value.length > 0);
}

/** 加载特殊事件字典（首次打开时） */
async function ensureSpecialEventOptionsLoaded(): Promise<void> {
  if (specialEventOptions.value.length > 0) {
    return;
  }
  const initRes = await initRequest.run();
  specialEventOptions.value = mapSpecialEventOptionsFromInit(initRes.specialEventOptions);
}

/** 按时次解析默认激活行索引 */
function resolveActiveSlotIndex(
  timeSlot?: TemperatureSheetTimeSlot,
  rows: TemperatureSheetFillRowDraft[] = tempRecordRows.value,
): number {
  if (!timeSlot) {
    return 0;
  }
  const index = rows.findIndex((row) => row.timeSlot === timeSlot);
  return index >= 0 ? index : 0;
}

/** 按派生 meta + 护理级别 + 高热日解析当前录入日是否日四，并得到预制时分 */
function resolveDailyFourPrefabricateForLoad(
  recordDateYmd: string,
  admissionAt: string | undefined,
  nurseLevel: string | undefined,
  hospitalizationDay: null | number | undefined,
  postoperativeDay: null | number | undefined,
  highTempDates: string[] = [],
): string[] {
  const status = resolveDailyFourStatus({
    recordDate: recordDateYmd,
    admissionAt,
    hospitalizationDay,
    postoperativeDay,
    nurseLevel,
    highTempDates,
  });
  dailyFourStatus.value = status;
  if (!status.required) {
    return [];
  }
  return resolveDailyFourPrefabricateTimes(recordDateYmd, admissionAt);
}

/** 加载指定患者、日期的录入回显 */
async function loadFillDrawerSlots(): Promise<void> {
  const patient = currentPatient.value;
  if (!patient || !recordDate.value.trim()) {
    tempRecordRows.value = createDefaultEditableFillRows();
    extraRecord.value = createEmptyExtraRecord();
    specialEventStore.value = createEmptySpecialEventStore();
    dailyFourStatus.value = resolveDailyFourStatus({ recordDate: '' });
    shiftingDayOffset.value = null;
    return;
  }

  try {
    const dateYmd = recordDate.value;
    const pageIndex = resolveTemperatureSheetPageIndexForRecordDate(
      dateYmd,
      patient.admissionAt,
      WINDOW_DAY_COUNT,
    );
    const response = await dataRequest.run({
      encounterId: patient.encounterId,
      patientId: patient.patientId,
      windowRange: WINDOW_RANGE,
      pageIndex,
      focusRecordDate: dateYmd,
    });

    const sheetGridRows = resolveMergedTemperatureSheetGridRows(response, WINDOW_DAY_COUNT);
    specialEventStore.value = buildSpecialEventStoreFromGridRows(sheetGridRows);

    const hospitalizationDay =
      response.derivedMeta?.hospitalizationDaysByDate?.[dateYmd] ?? null;
    // 术后天数优先用体温单「手术」事件（与图表一致），否则回落派生 meta
    const surgeryDates = collectSurgeryDatesFromSpecialEventStore(specialEventStore.value);
    let postoperativeDay = response.derivedMeta?.postoperativeDaysByDate?.[dateYmd] ?? null;
    if (surgeryDates.length > 0) {
      const postOpByDate = buildPostoperativeDaysByDateForWindow(surgeryDates, dateYmd, 1);
      postoperativeDay = postOpByDate[dateYmd] ?? null;
    }
    // 高热日四需回溯录入日前 3 天；跨页时补载上一页体温点
    let highTempDates = collectDailyFourHighTempDates({
      temperaturePoints: response.temperaturePoints,
      gridRows: response.gridRows,
    });
    const lookbackStart = resolveDailyFourHighTempLookbackStartDate(dateYmd);
    const windowFrom = (response.pagination?.dateFrom ?? '').trim();
    if (pageIndex > 0 && windowFrom && lookbackStart && lookbackStart < windowFrom) {
      try {
        // 直调 http，避免覆盖 dataRequest 主回显状态
        const prevResponse = await httpGetNurseStationTemperatureSheetData({
          encounterId: patient.encounterId,
          patientId: patient.patientId,
          windowRange: WINDOW_RANGE,
          pageIndex: pageIndex - 1,
        });
        highTempDates = [
          ...new Set([
            ...highTempDates,
            ...collectDailyFourHighTempDates({
              temperaturePoints: prevResponse.temperaturePoints,
              gridRows: prevResponse.gridRows,
            }),
          ]),
        ].sort();
      } catch {
        // 上一页补载失败不影响主回显
      }
    }
    const prefabricateTimes = resolveDailyFourPrefabricateForLoad(
      dateYmd,
      patient.admissionAt,
      patient.nurseLevel,
      hospitalizationDay,
      postoperativeDay,
      highTempDates,
    );

    if (response.fillSlots) {
      const draft = applyFillSlotsToEditableDraft(response.fillSlots, {
        dailyFourPrefabricateTimes: prefabricateTimes,
      });
      // 回显后同步特殊事件快捷字段与时间
      draft.rows.forEach((row) => {
        syncSpecialEventTimesOnSelectionChange(row);
        syncSpecialEventShortcutFields(row);
      });
      tempRecordRows.value = draft.rows;
      // 入院日不回显前一日统计项（业务上入院当日不填）
      extraRecord.value = isTemperatureSheetAdmissionRecordDate(
        recordDate.value,
        patient.admissionAt,
      )
        ? clearTemperatureSheetPreviousDaySupplementFields(draft.extraRecord)
        : draft.extraRecord;
      return;
    }

    const emptyDraft = applyFillSlotsToEditableDraft([], {
      dailyFourPrefabricateTimes: prefabricateTimes,
    });
    tempRecordRows.value = emptyDraft.rows;
    extraRecord.value = createEmptyExtraRecord();
  } finally {
    shiftingDayOffset.value = null;
  }
}

/** 修改行测量时间（自选时分，禁止与其他行重复；不可早于入院时间） */
function handleRowRecordTimeChange(row: TemperatureSheetFillRowDraft, timeHm: null | string): void {
  if (!timeHm?.trim()) {
    return;
  }
  const nextTime = timeHm.trim();
  if (nextTime === row.recordTime) {
    return;
  }
  if (
    isRecordDateTimeBeforeAdmission(recordDate.value, nextTime, currentPatient.value?.admissionAt)
  ) {
    const minHm = minRecordHm.value;
    ElMessage.warning(minHm ? `测量时间不能早于入院时间 ${minHm}` : '测量时间不能早于入院时间');
    return;
  }
  const duplicated = tempRecordRows.value.some(
    (item) => item.rowUid !== row.rowUid && item.recordTime === nextTime,
  );
  if (duplicated) {
    ElMessage.warning(`${nextTime} 已有录入行`);
    return;
  }
  row.recordTime = nextTime;
  syncFillRowChartTimeSlot(row);
  syncSpecialEventTimesOnSelectionChange(row);
  syncSpecialEventShortcutFields(row);
}

/** 手动新增一条待填写行 */
function handleAddFillRow(): void {
  if (tempRecordRows.value.length >= MAX_EDITABLE_FILL_ROWS) {
    ElMessage.warning(`单日最多 ${MAX_EDITABLE_FILL_ROWS} 条`);
    return;
  }
  const row = createEmptyFillRow();
  const minHm = minRecordHm.value;
  // 入院日当天：默认时分不低于入院时间
  if (
    minHm &&
    isRecordDateTimeBeforeAdmission(
      recordDate.value,
      row.recordTime,
      currentPatient.value?.admissionAt,
    )
  ) {
    row.recordTime = minHm;
    syncFillRowChartTimeSlot(row);
  }
  // 若与已有行撞同一时分，顺延一分钟
  while (tempRecordRows.value.some((item) => item.recordTime === row.recordTime)) {
    const [hourText, minuteText] = row.recordTime.split(':');
    const hour = Number(hourText);
    const minute = Number(minuteText);
    const nextMinuteTotal = hour * 60 + minute + 1;
    const nextHour = Math.floor(nextMinuteTotal / 60) % 24;
    const nextMinute = nextMinuteTotal % 60;
    row.recordTime = `${String(nextHour).padStart(2, '0')}:${String(nextMinute).padStart(2, '0')}`;
    syncFillRowChartTimeSlot(row);
  }
  tempRecordRows.value.push(row);
  activeFillSlotIndex.value = tempRecordRows.value.length - 1;
}

/** 删除录入行：已落库调删除接口；末行清空为空白待填 */
async function handleRemoveFillRow(index: number): Promise<void> {
  const target = tempRecordRows.value[index];
  if (!target) {
    return;
  }
  const patient = currentPatient.value;
  const vitalSignId = target.vitalSignId?.trim();
  // 仅一条且未落库：保留空白行，避免抽屉无录入位
  if (!vitalSignId && tempRecordRows.value.length <= 1) {
    ElMessage.warning('至少保留一条待填写记录');
    return;
  }

  if (vitalSignId) {
    if (!patient) {
      ElMessage.warning('请先选择患者');
      return;
    }
    deletingFillRowIndex.value = index;
    try {
      await httpDeleteNurseStationTemperatureSheet({
        vitalSignId,
        encounterId: patient.encounterId,
        patientId: patient.patientId,
      });
    } finally {
      deletingFillRowIndex.value = null;
    }
  }

  // 末行：清空为空白待填（日四日仍预制四时点）；多行：直接移除
  if (tempRecordRows.value.length <= 1) {
    const prefabricateTimes = dailyFourStatus.value.required
      ? resolveDailyFourPrefabricateTimes(recordDate.value, currentPatient.value?.admissionAt)
      : [];
    tempRecordRows.value =
      prefabricateTimes.length > 0
        ? applyFillSlotsToEditableDraft([], { dailyFourPrefabricateTimes: prefabricateTimes }).rows
        : createDefaultEditableFillRows();
    activeFillSlotIndex.value = 0;
  } else {
    tempRecordRows.value.splice(index, 1);
    if (activeFillSlotIndex.value >= tempRecordRows.value.length) {
      activeFillSlotIndex.value = tempRecordRows.value.length - 1;
    }
  }

  if (vitalSignId && patient) {
    ElMessage.success('已删除记录');
    emit('saved', patient.encounterId);
  }
}

/** 打开后聚焦首个体温输入框（避开时间列，避免误打开时间下拉） */
async function focusFirstInput(): Promise<void> {
  await nextTick();
  const rows = fillFormAreaRef.value?.querySelectorAll<HTMLElement>('.fill-row');
  const activeRow = rows?.[activeFillSlotIndex.value];
  const firstInput = activeRow?.querySelector<HTMLInputElement>(
    '.nav-cell[data-nav-col="0"] .el-input input',
  );
  firstInput?.focus();
}

/** 预加载数据后打开抽屉 */
async function open(options: {
  activeTimeSlot?: TemperatureSheetTimeSlot;
  patient: TemperatureSheetSingleFillPatient;
  recordDate?: string;
}): Promise<void> {
  currentPatient.value = options.patient;
  const requestedDate = options.recordDate?.trim() || dayjs().format('YYYY-MM-DD');
  recordDate.value = clampRecordDateToAdmission(requestedDate);
  await ensureSpecialEventOptionsLoaded();
  await loadFillDrawerSlots();
  // 从批量入口带入时次：空行时落到该槽整点（不低于入院时分）
  if (options.activeTimeSlot && tempRecordRows.value.length === 1) {
    const onlyRow = tempRecordRows.value[0];
    if (onlyRow && !hasEditableFillRowVitalContent(onlyRow)) {
      const slotHm = formatTemperatureSheetTimeSlotHm(options.activeTimeSlot);
      const minHm = resolveMinRecordHmForDate(recordDate.value, options.patient.admissionAt);
      onlyRow.recordTime =
        minHm &&
        isRecordDateTimeBeforeAdmission(recordDate.value, slotHm, options.patient.admissionAt)
          ? minHm
          : slotHm;
      syncFillRowChartTimeSlot(onlyRow);
    }
  }
  activeFillSlotIndex.value = resolveActiveSlotIndex(options.activeTimeSlot);
  visible.value = true;
  await focusFirstInput();
}

/** 录入日期加减天数；可见时由 recordDate watch 触发回显加载 */
function shiftRecordDateByDays(offset: number): void {
  if (dataRequest.loading.value) {
    return;
  }
  const base = recordDate.value?.trim() ? dayjs(recordDate.value) : dayjs();
  if (!base.isValid()) {
    return;
  }
  const nextDate = base.add(offset, 'day').format('YYYY-MM-DD');
  const admissionDate = admissionDateYmd.value;
  // 上一天不可早于入院日
  if (admissionDate && nextDate < admissionDate) {
    ElMessage.warning(`录入日期不能早于入院日期 ${admissionDate}`);
    return;
  }
  shiftingDayOffset.value = offset;
  recordDate.value = nextDate;
}

/** 复制上一行生命体征（不含时间；首行不可用） */
function copyPrevRow(index: number): void {
  if (index <= 0) {
    ElMessage.warning('已是第一条，无法复制上条');
    return;
  }
  const prev = tempRecordRows.value[index - 1];
  const current = tempRecordRows.value[index];
  if (!prev || !current) {
    return;
  }
  const hasPrevVital =
    Boolean(prev.temp.trim()) ||
    Boolean(prev.pulse.trim()) ||
    Boolean(prev.respiratory.trim()) ||
    Boolean((prev.oxygenPercent ?? '').trim()) ||
    Boolean(prev.systolic.trim()) ||
    Boolean(prev.diastolic.trim());
  if (!hasPrevVital) {
    ElMessage.warning('上一条暂无生命体征可复制');
    return;
  }
  // 整行替换，避免个别输入框未及时回显；心率与脉搏同值
  tempRecordRows.value[index] = {
    ...current,
    temp: prev.temp,
    pulse: prev.pulse,
    respiratory: prev.respiratory,
    oxygenPercent: prev.oxygenPercent,
    heartRate: prev.pulse,
    systolic: prev.systolic,
    diastolic: prev.diastolic,
  };
  ElMessage.success('已复制上条生命体征');
}

/** 保存前校验特殊事件（合并当日编辑到窗口存储） */
function validateSpecialEventsBeforeSave(): string | null {
  if (!recordDate.value) {
    return null;
  }
  const specialError = validateFillRowsSpecialEvents(
    tempRecordRows.value,
    specialEventLabelMap.value,
  );
  if (specialError) {
    return specialError;
  }
  const slotFlags = extractSlotFlagsFromFillRows(tempRecordRows.value, recordDate.value);
  const mergedStore = mergeSlotFlagsForDate(specialEventStore.value, recordDate.value, slotFlags);
  return validateSpecialEventStore(mergedStore);
}

/** 将首行体温同步到全部时次 */
function fillSameTemperature(value?: string): void {
  const text = (value ?? '').trim();
  if (!text) {
    return;
  }
  tempRecordRows.value.forEach((row) => {
    row.temp = text;
  });
}

/** 将首行生命体征同步到其余时次 */
function fillSameFromFirstRow(): void {
  const firstRow = tempRecordRows.value[0];
  if (!firstRow) {
    return;
  }
  tempRecordRows.value.forEach((row, index) => {
    if (index === 0) {
      return;
    }
    row.temp = firstRow.temp;
    row.pulse = firstRow.pulse;
    row.respiratory = firstRow.respiratory;
    row.oxygenPercent = firstRow.oxygenPercent ?? '';
    row.heartRate = firstRow.pulse;
  });
}

/** 保存前校验测量时间是否重复 */
function validateFillRowTimesUnique(): string | null {
  const seen = new Set<string>();
  for (const row of tempRecordRows.value) {
    if (seen.has(row.recordTime)) {
      return `${row.recordTime} 重复，请调整后再保存`;
    }
    seen.add(row.recordTime);
  }
  return null;
}

/** 保存前校验测量时间不早于入院时间 */
function validateFillRowsNotBeforeAdmission(): string | null {
  const patient = currentPatient.value;
  const admissionDate = admissionDateYmd.value;
  if (!patient?.admissionAt || !recordDate.value.trim()) {
    return null;
  }
  if (admissionDate && recordDate.value.trim() < admissionDate) {
    return `录入日期不能早于入院日期 ${admissionDate}`;
  }
  const minHm = minRecordHm.value;
  // 仅检查有内容的行（空行会在保存收集时跳过）
  for (const row of tempRecordRows.value) {
    if (!hasEditableFillRowVitalContent(row) && !row.vitalSignId?.trim()) {
      continue;
    }
    if (isRecordDateTimeBeforeAdmission(recordDate.value, row.recordTime, patient.admissionAt)) {
      return minHm
        ? `${row.recordTime} 早于入院时间 ${minHm}，请调整后再保存`
        : `${row.recordTime} 早于入院时间，请调整后再保存`;
    }
  }
  return null;
}

/** 批量保存当日全部已填写时次 */
async function handleSaveAllSlots(): Promise<void> {
  const patient = currentPatient.value;
  if (!patient || !recordDate.value) {
    ElMessage.warning('请先选择患者与录入日期');
    return;
  }

  const admissionError = validateFillRowsNotBeforeAdmission();
  if (admissionError) {
    ElMessage.warning(admissionError);
    return;
  }

  const timeError = validateFillRowTimesUnique();
  if (timeError) {
    ElMessage.warning(timeError);
    return;
  }

  const extraForSave = isAdmissionDayRecord.value
    ? clearTemperatureSheetPreviousDaySupplementFields(extraRecord.value)
    : extraRecord.value;
  const saveRequests = collectTemperatureSheetSaveRequests(
    tempRecordRows.value,
    extraForSave,
    recordDate.value,
    patient.encounterId,
    patient.patientId,
  );
  const clearedVitalSignIds = collectTemperatureSheetClearedVitalSignIds(
    tempRecordRows.value,
    extraForSave,
  );
  if (saveRequests.length === 0 && clearedVitalSignIds.length === 0) {
    ElMessage.warning('请至少填写一项生命体征或特殊事件');
    return;
  }

  const specialEventError = validateSpecialEventsBeforeSave();
  if (specialEventError) {
    ElMessage.warning(specialEventError);
    return;
  }

  savingAll.value = true;
  try {
    const savedResults: Array<{ timeSlot: string; vitalSignId?: string }> = [];
    // 先删已落库空槽，避免大便次数 0 等被空请求跳过后原值仍在
    for (const vitalSignId of clearedVitalSignIds) {
      await httpDeleteNurseStationTemperatureSheet({
        vitalSignId,
        encounterId: patient.encounterId,
        patientId: patient.patientId,
      });
    }
    // 后端单槽保存，按有时次内容逐条提交（含特殊事件）
    for (const request of saveRequests) {
      const response = await httpSaveNurseStationTemperatureSheetAtRecordedTime(request);
      savedResults.push({
        timeSlot: request.timeSlot,
        vitalSignId: response.vitalSignId ?? undefined,
      });
    }

    tempRecordRows.value = applySavedVitalSignIdsToFillRows(tempRecordRows.value, savedResults);
    await loadFillDrawerSlots();
    if (saveRequests.length > 0 && clearedVitalSignIds.length > 0) {
      ElMessage.success(
        `已保存 ${saveRequests.length} 条，已清除 ${clearedVitalSignIds.length} 条空记录`,
      );
    } else if (clearedVitalSignIds.length > 0) {
      ElMessage.success('已清除空记录');
    } else {
      ElMessage.success(`已保存 ${saveRequests.length} 条体温单记录`);
    }
    emit('saved', patient.encounterId);
  } finally {
    savingAll.value = false;
  }
}

watch(recordDate, (nextDate) => {
  if (!visible.value) {
    return;
  }
  // 防护：录入日被改到入院日之前时抬回入院日
  const clampedDate = clampRecordDateToAdmission(nextDate ?? '');
  if (clampedDate && clampedDate !== nextDate) {
    recordDate.value = clampedDate;
    ElMessage.warning(`录入日期不能早于入院日期 ${clampedDate}`);
    return;
  }
  void loadFillDrawerSlots();
});

defineExpose({
  open,
});
</script>

<template>
  <ElDrawer
    v-model="visible"
    :append-to-body="true"
    :destroy-on-close="false"
    :with-header="false"
    :z-index="props.zIndex"
    class="temp-fill-drawer temp-single-fill-drawer"
    direction="btt"
    size="72%"
  >
    <div ref="fillFormAreaRef" class="fill-drawer" @keydown="handleFillFormKeydown">
      <div class="fill-toolbar">
        <div class="fill-toolbar-left">
          <div class="fill-record-date-nav">
            <ElDatePicker
              v-model="recordDate"
              :disabled="dataRequest.loading.value"
              :disabled-date="isRecordDateDisabled"
              format="YYYY-MM-DD"
              placeholder="录入日期"
              popper-class="temperature-sheet-fill-popper"
              teleported
              type="date"
              value-format="YYYY-MM-DD"
            />
            <ElButton
              :disabled="dataRequest.loading.value || !canShiftToPreviousDay"
              :loading="shiftingDayOffset === -1 && dataRequest.loading.value"
              plain
              size="small"
              @click="shiftRecordDateByDays(-1)"
            >
              上一天
            </ElButton>
            <ElButton
              :disabled="dataRequest.loading.value"
              :loading="shiftingDayOffset === 1 && dataRequest.loading.value"
              plain
              size="small"
              @click="shiftRecordDateByDays(1)"
            >
              下一天
            </ElButton>
          </div>
          <ElTag v-if="patientTitleText" type="info">{{ patientTitleText }}</ElTag>
          <ElTag v-if="dailyFourHintText" type="warning">{{ dailyFourHintText }}</ElTag>
          <ElTag type="info">键盘快捷：←/→ 切换，↑/↓ 同列切换，Enter 下一项</ElTag>
        </div>
        <div class="fill-toolbar-right">
          <ElButton plain @click="fillSameTemperature(tempRecordRows[0]?.temp)">
            同步体温到全部
          </ElButton>
          <ElButton plain @click="fillSameFromFirstRow">同步首行生命体征</ElButton>
          <ElButton :disabled="!canAddFillRow" type="primary" @click="handleAddFillRow">
            新增
          </ElButton>
        </div>
      </div>

      <div v-loading="dataRequest.loading.value" class="fill-drawer-main">
        <section class="fill-card">
          <header class="fill-card-title">
            生命体征（主录入）
            <span class="fill-card-tip"
              >快捷项：出院/物理降温/药物降温/体温不升；图表竖排仅展示入院/转科/手术/回室/分娩/出院/死亡；手术/回室/转科/死亡/分娩/出院须选时间；入院由患者入院时间自动带入</span
            >
          </header>
          <div
            class="fill-grid-head"
            :class="{ 'has-oxygen-pct': TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT }"
          >
            <span>时间</span>
            <span>体温(℃)</span>
            <span>脉搏</span>
            <span>呼吸</span>
            <span v-if="TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT">摄氧%</span>
            <span>收缩压</span>
            <span>舒张压</span>
            <span>特殊</span>
            <span>操作</span>
          </div>
          <div class="fill-grid-body">
            <div
              v-for="(row, index) in tempRecordRows"
              :key="row.rowUid"
              class="fill-row"
              :class="{
                'is-active-slot': index === activeFillSlotIndex,
                'has-oxygen-pct': TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT,
              }"
              @click="activeFillSlotIndex = index"
            >
              <div
                class="time-slot-cell nav-cell"
                :data-nav-col="-1"
                data-nav-group="vital"
                :data-nav-row="index"
                @click.stop
              >
                <TemperatureSheetBottomTimePicker
                  :min-hm="minRecordHm || ''"
                  :model-value="row.recordTime"
                  @update:model-value="(value) => handleRowRecordTimeChange(row, value)"
                />
              </div>
              <div class="nav-cell" :data-nav-col="0" data-nav-group="vital" :data-nav-row="index">
                <ElInput v-model="row.temp" placeholder="体温">
                  <template #suffix>℃</template>
                </ElInput>
              </div>
              <div class="nav-cell" :data-nav-col="1" data-nav-group="vital" :data-nav-row="index">
                <ElInput v-model="row.pulse" placeholder="脉搏">
                  <template #suffix>次/分</template>
                </ElInput>
              </div>
              <div class="nav-cell" :data-nav-col="2" data-nav-group="vital" :data-nav-row="index">
                <ElInput v-model="row.respiratory" placeholder="呼吸">
                  <template #suffix>次/分</template>
                </ElInput>
              </div>
              <div
                v-if="TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT"
                class="nav-cell"
                :data-nav-col="3"
                data-nav-group="vital"
                :data-nav-row="index"
              >
                <ElInput v-model="row.oxygenPercent" placeholder="摄氧">
                  <template #suffix>%</template>
                </ElInput>
              </div>
              <div
                class="nav-cell"
                :data-nav-col="TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT ? 4 : 3"
                data-nav-group="vital"
                :data-nav-row="index"
              >
                <ElInput
                  v-model="row.systolic"
                  :disabled="isBloodPressureInputDisabled(row, tempRecordRows)"
                  placeholder="收缩压"
                >
                  <template #suffix>mmHg</template>
                </ElInput>
              </div>
              <div
                class="nav-cell"
                :data-nav-col="TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT ? 5 : 4"
                data-nav-group="vital"
                :data-nav-row="index"
              >
                <ElInput
                  v-model="row.diastolic"
                  :disabled="isBloodPressureInputDisabled(row, tempRecordRows)"
                  placeholder="舒张压"
                >
                  <template #suffix>mmHg</template>
                </ElInput>
              </div>
              <TemperatureSheetFillSlotSpecial
                :row="row"
                :special-event-select-options="specialEventSelectOptions"
              />
              <div class="fill-row-action">
                <ElButton
                  :disabled="index === 0"
                  link
                  type="primary"
                  @click.stop="copyPrevRow(index)"
                >
                  复制上条
                </ElButton>
                <ElButton
                  :disabled="
                    deletingFillRowIndex === index ||
                    (!row.vitalSignId?.trim() && tempRecordRows.length <= 1)
                  "
                  :loading="deletingFillRowIndex === index"
                  link
                  type="danger"
                  @click.stop="handleRemoveFillRow(index)"
                >
                  删除
                </ElButton>
              </div>
            </div>
          </div>
        </section>

        <section class="fill-card fill-extra-card">
          <header class="fill-card-title">
            补充记录
            <span v-if="isAdmissionDayRecord" class="fill-card-tip">
              入院当日不填{{ previousDayTipNames }}；次日录入后显示在入院日列
            </span>
            <span v-else class="fill-card-tip">
              {{ previousDayTipNames }}为前一日（{{
                supplementStatisticalDateLabel || '—'
              }}）统计，保存后显示在前一日列
            </span>
          </header>
          <div class="extra-grid">
            <div class="extra-item">
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.weight }}</span>
              <ElInput
                v-model="extraRecord.weight"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.weight"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.weight" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.weight }}
                </template>
              </ElInput>
            </div>
            <div v-if="!isAdmissionDayRecord" class="extra-item">
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.urineCount }}</span>
              <ElInput
                v-model="extraRecord.urineCount"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.urineCount"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.urineCount" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.urineCount }}
                </template>
              </ElInput>
            </div>
            <div v-if="TEMPERATURE_SHEET_SHOW_WAIST_INPUT" class="extra-item">
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.waist }}</span>
              <ElInput
                v-model="extraRecord.abdominalCircumference"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.waist"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.waist" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.waist }}
                </template>
              </ElInput>
            </div>
            <div v-if="!isAdmissionDayRecord" class="extra-item">
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.stoolCount }}</span>
              <ElInput
                v-model="extraRecord.stoolCount"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.stoolCount"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.stoolCount" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.stoolCount }}
                </template>
              </ElInput>
            </div>
            <div class="extra-item">
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.height }}</span>
              <ElInput
                v-model="extraRecord.height"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.height"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.height" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.height }}
                </template>
              </ElInput>
            </div>
            <div v-if="!isAdmissionDayRecord" class="extra-item">
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.intake }}</span>
              <ElInput
                v-model="extraRecord.intake"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.intake"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.intake" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.intake }}
                </template>
              </ElInput>
            </div>
            <div
              v-if="!isAdmissionDayRecord && TEMPERATURE_SHEET_SHOW_OUTPUT_INPUT"
              class="extra-item"
            >
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.output }}</span>
              <ElInput
                v-model="extraRecord.output"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.output"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.output" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.output }}
                </template>
              </ElInput>
            </div>
            <div
              v-if="!isAdmissionDayRecord && TEMPERATURE_SHEET_SHOW_URINE_VOL_INPUT"
              class="extra-item"
            >
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.urine }}</span>
              <ElInput
                v-model="extraRecord.urine"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.urine"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.urine" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.urine }}
                </template>
              </ElInput>
            </div>
            <div
              v-if="!isAdmissionDayRecord && TEMPERATURE_SHEET_SHOW_DRAINAGE_INPUT"
              class="extra-item"
            >
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.drainage }}</span>
              <ElInput
                v-model="extraRecord.drainage"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.drainage"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.drainage" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.drainage }}
                </template>
              </ElInput>
            </div>
            <div v-if="TEMPERATURE_SHEET_SHOW_ALLERGY_DRUG_INPUT" class="extra-item">
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.allergyDrug }}</span>
              <ElInput
                v-model="extraRecord.allergyDrug"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.allergyDrug"
              />
            </div>
            <div v-if="TEMPERATURE_SHEET_SHOW_OTHER_INPUT" class="extra-item">
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.other }}</span>
              <ElInput
                v-model="extraRecord.other"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.other"
              >
                <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.other" #suffix>
                  {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.other }}
                </template>
              </ElInput>
            </div>
            <div v-if="TEMPERATURE_SHEET_SHOW_REMARK_INPUT" class="extra-item">
              <span class="extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.remark }}</span>
              <ElInput
                v-model="extraRecord.remark"
                :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.remark"
              />
            </div>
          </div>
        </section>
      </div>
    </div>
    <template #footer>
      <div class="fill-footer">
        <ElButton @click="visible = false">取消</ElButton>
        <ElButton :loading="savingAll" type="primary" @click="handleSaveAllSlots">保存</ElButton>
      </div>
    </template>
  </ElDrawer>
</template>

<style scoped>
.fill-drawer {
  display: flex;
  flex-direction: column;
  gap: 4px;
  height: 100%;
  min-height: 0;
}
.fill-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 2px;
  flex-shrink: 0;
}
.fill-toolbar-left,
.fill-toolbar-right {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.fill-record-date-nav {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}
.fill-drawer-main {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 0;
  flex: 1;
  overflow: auto;
}
.fill-card {
  display: flex;
  flex-direction: column;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
  overflow-x: auto;
  overflow-y: hidden;
}
.fill-card-title {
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
}
.fill-card-tip {
  flex: 1;
  min-width: 0;
  padding: 4px 8px;
  border-radius: 4px;
  border: 1px solid #f59e0b;
  background: #fffbeb;
  color: #9a3412;
  font-size: 12px;
  font-weight: 700;
  line-height: 1.45;
  text-align: right;
}
.fill-grid-head,
.fill-row {
  display: grid;
  grid-template-columns: 120px repeat(5, 160px) minmax(520px, 1fr) 120px;
  gap: 8px;
  align-items: start;
}
.fill-grid-head.has-oxygen-pct,
.fill-row.has-oxygen-pct {
  grid-template-columns: 120px repeat(6, 160px) minmax(520px, 1fr) 120px;
}
.fill-grid-head {
  padding: 6px 8px;
  background: #eff6ff;
  font-size: 12px;
  color: #334155;
  text-align: center;
  align-items: center;
}
.fill-grid-body {
  flex: 1;
  overflow: auto;
  padding: 4px 8px 8px;
}
.fill-row {
  padding: 8px 0;
  border-bottom: 1px dashed #e5e7eb;
}
.fill-row:last-child {
  border-bottom: none;
}
.fill-row.is-active-slot {
  margin: 0 -4px;
  padding: 8px 4px;
  background: #eff6ff;
  border-radius: 6px;
  outline: 1px solid #93c5fd;
}
.fill-row-action {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: center;
  gap: 2px;
  padding-top: 4px;
}
.time-slot-cell {
  display: flex;
  align-items: center;
  justify-content: center;
}
.time-slot-cell :deep(.bottom-time-trigger) {
  width: 100%;
}
.fill-row .nav-cell :deep(.el-input),
.extra-grid :deep(.el-input) {
  width: 100%;
}
.fill-row .nav-cell :deep(.el-input__suffix),
.extra-grid :deep(.el-input__suffix) {
  color: #6b7280;
  font-size: 11px;
}
.fill-extra-card {
  flex-shrink: 0;
}
.extra-grid {
  display: grid;
  grid-template-columns: repeat(8, minmax(0, 1fr));
  gap: 8px;
  padding: 8px;
  align-items: end;
}
.extra-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}
.extra-label {
  height: 18px;
  line-height: 18px;
  text-align: center;
  font-size: 12px;
  color: #4b5563;
  white-space: nowrap;
}
.extra-item :deep(.el-input__wrapper) {
  min-height: 26px;
}
.fill-footer {
  display: flex;
  justify-content: flex-end;
  gap: 4px;
}
</style>
