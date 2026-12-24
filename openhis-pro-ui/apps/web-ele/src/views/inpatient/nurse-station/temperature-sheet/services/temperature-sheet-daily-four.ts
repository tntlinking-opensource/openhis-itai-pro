/**
 * 日四体温：入院后三天 / 术后三天 / 体温偏高后三天 / 一级护理每日，预制 06/10/14/18。
 * 入院、手术、体温偏高均不含触发当日，仅其后自然日共三天。
 */

import type {
  TemperatureSheetGridRowDto,
  TemperatureSheetTemperaturePointDto,
  TemperatureSheetTimeSlot,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-temperature-sheet.types';

import {
  readVitalValueFromDetailItems,
  VITAL_ITEM_CODE,
} from './temperature-sheet-detail-items';
import {
  compareHm,
  isRecordDateTimeBeforeAdmission,
  parseDateTimeYmdHm,
  resolveAdmissionDateYmd,
  resolveMinRecordHmForDate,
} from './temperature-sheet-time-format';

/** 日四固定时次（图表槽 code） */
export const DAILY_FOUR_TIME_SLOTS: TemperatureSheetTimeSlot[] = ['06', '10', '14', '18'];

/** 日四固定时分 HH:mm */
export const DAILY_FOUR_RECORD_TIMES = ['06:00', '10:00', '14:00', '18:00'] as const;

/**
 * 入院后需日四的住院日数下限（不含入院当日；次日起为住院日 2）。
 */
export const DAILY_FOUR_ADMISSION_DAY_MIN = 2;

/**
 * 入院后需日四的住院日数上限（不含入院当日，共三天 → 住院日 2/3/4）。
 */
export const DAILY_FOUR_ADMISSION_DAY_LIMIT = 4;

/**
 * 术后需日四的术后天数下限（术日=0 不含；次日起为术后第 1 日）。
 */
export const DAILY_FOUR_POST_OP_DAY_MIN = 1;

/**
 * 术后需日四的术后天数上限（不含术日，共三天 → 术后第 1/2/3 日）。
 */
export const DAILY_FOUR_POST_OP_DAY_MAX = 3;

/** 体温偏高触发日四的阈值（℃，含） */
export const DAILY_FOUR_HIGH_TEMP_THRESHOLD = 37.5;

/**
 * 体温偏高后需日四的天数下限（发热日=0 不含；次日起为第 1 日）。
 */
export const DAILY_FOUR_HIGH_TEMP_FOLLOW_DAY_MIN = 1;

/**
 * 体温偏高后需日四的天数上限（不含发热日，共三天 → 后第 1/2/3 日）。
 */
export const DAILY_FOUR_HIGH_TEMP_FOLLOW_DAY_MAX = 3;

/** 日四触发原因 */
export type TemperatureSheetDailyFourReason =
  | 'admission'
  | 'highTemp'
  | 'levelOne'
  | 'postOp';

export interface TemperatureSheetDailyFourStatus {
  /** 是否需要日四预制 */
  required: boolean;
  /** 触发原因（可叠加） */
  reasons: TemperatureSheetDailyFourReason[];
}

export interface ResolveDailyFourStatusInput {
  /** 入院时间（算住院日 / 过滤早于入院的时点） */
  admissionAt?: string;
  /** 录入日 YYYY-MM-DD */
  recordDate: string;
  /** 住院天数（优先；缺省由 admissionAt 推算） */
  hospitalizationDay?: null | number;
  /** 术后天数（术日=0；无手术为 null/undefined） */
  postoperativeDay?: null | number;
  /** 护理级别展示名 */
  nurseLevel?: string;
  /**
   * 曾出现体温≥37.5 的日期 YYYY-MM-DD（可多日）。
   * 录入日落在任一发热日后第 1～3 自然日时触发日四（不含发热当日）。
   */
  highTempDates?: string[];
}

const DAILY_FOUR_REASON_LABEL: Record<TemperatureSheetDailyFourReason, string> = {
  admission: '入院后三天',
  postOp: '手术后三天',
  highTemp: '体温偏高后三天',
  levelOne: '一级护理',
};

/** 日四原因短标签（表头格内） */
const DAILY_FOUR_REASON_SHORT_LABEL: Record<TemperatureSheetDailyFourReason, string> = {
  admission: '入院',
  postOp: '术后',
  highTemp: '高热',
  levelOne: 'Ⅰ级',
};

/** 是否一级护理（兼容「一级护理」「Ⅰ级护理」「I级」等展示名） */
export function isLevelOneNursing(nurseLevel?: null | string): boolean {
  const text = (nurseLevel ?? '').trim();
  if (!text) {
    return false;
  }
  if (text.includes('一级')) {
    return true;
  }
  // 罗马数字 / 拉丁 I 级
  if (/[ⅠI]\s*级/.test(text) || /^1\s*级/.test(text)) {
    return true;
  }
  return false;
}

/** 解析体温数值 */
export function parseTemperatureNumber(value?: null | string): number | undefined {
  const text = (value ?? '').trim();
  if (!text) {
    return undefined;
  }
  const num = Number(text);
  return Number.isFinite(num) ? num : undefined;
}

/** 是否达到日四「体温偏高」阈值 */
export function isDailyFourHighTemperature(tempCelsius: number): boolean {
  return tempCelsius >= DAILY_FOUR_HIGH_TEMP_THRESHOLD;
}

/** YYYY-MM-DD 偏移自然日 */
function addDaysToYmd(dateYmd: string, days: number): string {
  const parts = dateYmd.split('-').map((part) => Number(part));
  if (parts.length !== 3 || parts.some((part) => !Number.isFinite(part))) {
    return dateYmd;
  }
  const [year, month, day] = parts;
  const date = new Date(year, month - 1, day);
  date.setDate(date.getDate() + days);
  const nextYear = date.getFullYear();
  const nextMonth = `${date.getMonth() + 1}`.padStart(2, '0');
  const nextDay = `${date.getDate()}`.padStart(2, '0');
  return `${nextYear}-${nextMonth}-${nextDay}`;
}

/** 两个 YYYY-MM-DD 的自然日差（to - from） */
function diffDaysBetweenYmd(fromYmd: string, toYmd: string): number | null {
  const fromParts = fromYmd.split('-').map((part) => Number(part));
  const toParts = toYmd.split('-').map((part) => Number(part));
  if (
    fromParts.length !== 3 ||
    toParts.length !== 3 ||
    fromParts.some((part) => !Number.isFinite(part)) ||
    toParts.some((part) => !Number.isFinite(part))
  ) {
    return null;
  }
  const fromDate = new Date(fromParts[0], fromParts[1] - 1, fromParts[2]);
  const toDate = new Date(toParts[0], toParts[1] - 1, toParts[2]);
  return Math.round((toDate.getTime() - fromDate.getTime()) / 86_400_000);
}

/** 由入院日推算某日住院天数（入院当日=1） */
export function resolveHospitalizationDayFromAdmission(
  recordDate: string,
  admissionAt?: string,
): null | number {
  const admissionDate = resolveAdmissionDateYmd(admissionAt);
  const dateYmd = (recordDate ?? '').trim();
  if (!admissionDate || !dateYmd || dateYmd < admissionDate) {
    return null;
  }
  const diff = diffDaysBetweenYmd(admissionDate, dateYmd);
  if (diff == null) {
    return null;
  }
  return Math.max(1, diff + 1);
}

/**
 * 按入院日与录入日推算体温单分页页码（与后端入科日起算、windowDays 分页一致）。
 */
export function resolveTemperatureSheetPageIndexForRecordDate(
  recordDate: string,
  admissionAt?: string,
  windowDays = 7,
): number {
  const hospitalDay = resolveHospitalizationDayFromAdmission(recordDate, admissionAt);
  if (hospitalDay == null || hospitalDay < 1 || windowDays <= 0) {
    return 0;
  }
  return Math.floor((hospitalDay - 1) / windowDays);
}

/** 录入日相对发热日是否落在「后三天」窗口（不含发热当日） */
function isWithinHighTempFollowWindow(recordDate: string, highTempDate: string): boolean {
  const diff = diffDaysBetweenYmd(highTempDate, recordDate);
  if (diff == null) {
    return false;
  }
  return (
    diff >= DAILY_FOUR_HIGH_TEMP_FOLLOW_DAY_MIN && diff <= DAILY_FOUR_HIGH_TEMP_FOLLOW_DAY_MAX
  );
}

/** 从曲线点收集体温≥阈值的日期 */
export function collectHighTempDatesFromTemperaturePoints(
  points: TemperatureSheetTemperaturePointDto[] | null | undefined,
): string[] {
  const dates = new Set<string>();
  for (const point of points ?? []) {
    const temp = parseTemperatureNumber(point.temperature);
    if (temp == null || !isDailyFourHighTemperature(temp)) {
      continue;
    }
    const parsed = parseDateTimeYmdHm(point.recordedAt ?? undefined);
    if (!parsed?.dateYmd) {
      continue;
    }
    dates.add(parsed.dateYmd);
  }
  return [...dates];
}

/** 从日网格明细收集体温≥阈值的日期 */
export function collectHighTempDatesFromGridRows(
  gridRows: TemperatureSheetGridRowDto[] | null | undefined,
): string[] {
  const dates = new Set<string>();
  for (const row of gridRows ?? []) {
    const dateYmd = (row.recordDate ?? '').trim();
    if (!dateYmd) {
      continue;
    }
    for (const cell of row.slotCells ?? []) {
      const temp = parseTemperatureNumber(
        readVitalValueFromDetailItems(cell.detailItems, VITAL_ITEM_CODE.TEMP),
      );
      if (temp == null || !isDailyFourHighTemperature(temp)) {
        continue;
      }
      dates.add(dateYmd);
      break;
    }
  }
  return [...dates];
}

/** 合并曲线点与网格中的体温偏高日期（去重排序） */
export function collectDailyFourHighTempDates(input: {
  gridRows?: TemperatureSheetGridRowDto[] | null;
  temperaturePoints?: TemperatureSheetTemperaturePointDto[] | null;
}): string[] {
  const dates = new Set<string>([
    ...collectHighTempDatesFromTemperaturePoints(input.temperaturePoints),
    ...collectHighTempDatesFromGridRows(input.gridRows),
  ]);
  return [...dates].sort();
}

/**
 * 日四判定所需的最早发热回溯日（录入日前推 followMax 天）。
 * 用于判断当前体温单窗口是否覆盖高热判定所需历史。
 */
export function resolveDailyFourHighTempLookbackStartDate(recordDate: string): string {
  return addDaysToYmd((recordDate ?? '').trim(), -DAILY_FOUR_HIGH_TEMP_FOLLOW_DAY_MAX);
}

/** 判定某日是否需要日四及触发原因 */
export function resolveDailyFourStatus(
  input: ResolveDailyFourStatusInput,
): TemperatureSheetDailyFourStatus {
  const reasons: TemperatureSheetDailyFourReason[] = [];
  const dateYmd = (input.recordDate ?? '').trim();
  if (!dateYmd) {
    return { required: false, reasons };
  }

  let hospitalDay = input.hospitalizationDay ?? null;
  if (hospitalDay == null) {
    hospitalDay = resolveHospitalizationDayFromAdmission(dateYmd, input.admissionAt);
  }
  // 不含入院当天（day=1），仅住院第 2～4 日
  if (
    hospitalDay != null &&
    hospitalDay >= DAILY_FOUR_ADMISSION_DAY_MIN &&
    hospitalDay <= DAILY_FOUR_ADMISSION_DAY_LIMIT
  ) {
    reasons.push('admission');
  }

  const postOpDay = input.postoperativeDay;
  // 不含手术当天（day=0），仅术后第 1～3 日
  if (
    postOpDay != null &&
    postOpDay >= DAILY_FOUR_POST_OP_DAY_MIN &&
    postOpDay <= DAILY_FOUR_POST_OP_DAY_MAX
  ) {
    reasons.push('postOp');
  }

  // 不含发热当天，任一≥37.5 日后第 1～3 日
  const highTempDates = input.highTempDates ?? [];
  if (highTempDates.some((highTempDate) => isWithinHighTempFollowWindow(dateYmd, highTempDate))) {
    reasons.push('highTemp');
  }

  if (isLevelOneNursing(input.nurseLevel)) {
    reasons.push('levelOne');
  }

  return {
    required: reasons.length > 0,
    reasons,
  };
}

/** 日四原因完整文案列表 */
export function formatDailyFourReasonLabels(
  reasons: TemperatureSheetDailyFourReason[],
): string[] {
  return reasons.map((reason) => DAILY_FOUR_REASON_LABEL[reason]);
}

/** 表头格短文案（多原因用顿号） */
export function formatDailyFourReasonShortLabel(
  reasons: TemperatureSheetDailyFourReason[],
): string {
  if (reasons.length === 0) {
    return '';
  }
  return reasons.map((reason) => DAILY_FOUR_REASON_SHORT_LABEL[reason]).join('·');
}

/**
 * 解析当日应预制的日四时分（入院日过滤早于入院的槽）。
 */
export function resolveDailyFourPrefabricateTimes(
  recordDate: string,
  admissionAt?: string,
): string[] {
  const minHm = resolveMinRecordHmForDate(recordDate, admissionAt);
  return DAILY_FOUR_RECORD_TIMES.filter((hm) => {
    if (minHm && compareHm(hm, minHm) < 0) {
      return false;
    }
    if (isRecordDateTimeBeforeAdmission(recordDate, hm, admissionAt)) {
      return false;
    }
    return true;
  });
}

/** 取最接近当前时刻的日四时分（用于批量默认时间） */
export function resolveNearestDailyFourRecordTime(now: Date = new Date()): string {
  const currentMinutes = now.getHours() * 60 + now.getMinutes();
  let best = DAILY_FOUR_RECORD_TIMES[0];
  let bestDistance = Number.POSITIVE_INFINITY;
  for (const hm of DAILY_FOUR_RECORD_TIMES) {
    const [hourText, minuteText] = hm.split(':');
    const slotMinutes = Number(hourText) * 60 + Number(minuteText);
    const distance = Math.abs(slotMinutes - currentMinutes);
    if (distance < bestDistance) {
      bestDistance = distance;
      best = hm;
    }
  }
  return best;
}

/** 当前 HH:mm 是否属于日四固定时点 */
export function isDailyFourRecordTime(recordTimeHm: string): boolean {
  const normalized = (recordTimeHm ?? '').trim();
  return (DAILY_FOUR_RECORD_TIMES as readonly string[]).includes(normalized);
}
