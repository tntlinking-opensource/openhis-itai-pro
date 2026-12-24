import type { TemperatureSheetTimeSlot } from '#/api/inpatient/nurse-station/inpatient-nurse-station-temperature-sheet.types';

const CHINESE_DIGITS = ['零', '一', '二', '三', '四', '五', '六', '七', '八', '九'] as const;

/**
 * 三测时次测量区间起止小时（与日界红线一致：22 不跨零点，02 含当日凌晨）。
 * 区间为 [start, end] 的整点小时；展示截止为 end:59。
 */
const TEMPERATURE_SHEET_TIME_SLOT_RANGE_START_HOUR: Record<TemperatureSheetTimeSlot, number> = {
  '02': 0,
  '06': 6,
  '10': 10,
  '14': 14,
  '18': 18,
  '22': 22,
};

const TEMPERATURE_SHEET_TIME_SLOT_RANGE_END_HOUR: Record<TemperatureSheetTimeSlot, number> = {
  '02': 5,
  '06': 9,
  '10': 13,
  '14': 17,
  '18': 21,
  '22': 23,
};

/** 解析日期时间字符串为 YYYY-MM-DD + HH:mm */
export function parseDateTimeYmdHm(value?: string): { dateYmd: string; hm: string } | null {
  const text = (value ?? '').trim();
  if (!text) {
    return null;
  }
  const match = /^(\d{4}-\d{2}-\d{2})[T\s](\d{1,2}):(\d{2})/.exec(text);
  if (match) {
    const hour = Number(match[2]);
    const minute = Number(match[3]);
    if (Number.isFinite(hour) && Number.isFinite(minute)) {
      return {
        dateYmd: match[1],
        hm: `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`,
      };
    }
  }
  const dateOnly = /^(\d{4}-\d{2}-\d{2})/.exec(text);
  if (dateOnly) {
    return { dateYmd: dateOnly[1], hm: '00:00' };
  }
  return null;
}

/** 比较两个 HH:mm；左小返回负，相等返回 0，左大返回正 */
export function compareHm(leftHm: string, rightHm: string): number {
  const left = (leftHm ?? '').trim();
  const right = (rightHm ?? '').trim();
  if (left === right) {
    return 0;
  }
  return left < right ? -1 : 1;
}

/** 解析入院日期 YYYY-MM-DD */
export function resolveAdmissionDateYmd(admissionAt?: string): null | string {
  return parseDateTimeYmdHm(admissionAt)?.dateYmd ?? null;
}

/**
 * 录入日当天的测量时间下限 HH:mm。
 * 仅入院日当天有下限（入院时分）；其他日期无限制时返回 null。
 */
export function resolveMinRecordHmForDate(recordDate: string, admissionAt?: string): null | string {
  const admission = parseDateTimeYmdHm(admissionAt);
  const dateYmd = (recordDate ?? '').trim();
  if (!admission || !dateYmd) {
    return null;
  }
  if (dateYmd !== admission.dateYmd) {
    return null;
  }
  return admission.hm;
}

/** 录入日+时分是否早于入院时间 */
export function isRecordDateTimeBeforeAdmission(
  recordDate: string,
  recordTimeHm: string,
  admissionAt?: string,
): boolean {
  const admission = parseDateTimeYmdHm(admissionAt);
  const dateYmd = (recordDate ?? '').trim();
  const hm = (recordTimeHm ?? '').trim();
  if (!admission || !dateYmd || !hm) {
    return false;
  }
  if (dateYmd < admission.dateYmd) {
    return true;
  }
  if (dateYmd > admission.dateYmd) {
    return false;
  }
  return compareHm(hm, admission.hm) < 0;
}

/**
 * 小时映射到三测时次（与测量区间 / 日界红线一致）。
 * 00~05 → 当日 02；22~23 → 当日 22（不跨到次日）。
 */
export function resolveTemperatureSheetTimeSlotFromHour(hour: number): TemperatureSheetTimeSlot {
  if (hour >= 0 && hour <= 5) {
    return '02';
  }
  if (hour >= 6 && hour <= 9) {
    return '06';
  }
  if (hour >= 10 && hour <= 13) {
    return '10';
  }
  if (hour >= 14 && hour <= 17) {
    return '14';
  }
  if (hour >= 18 && hour <= 21) {
    return '18';
  }
  return '22';
}

/** HH:mm 映射到三测时次 */
export function resolveTemperatureSheetTimeSlotFromHm(hm: string): TemperatureSheetTimeSlot {
  const match = /^(\d{1,2}):(\d{2})$/.exec(hm.trim());
  const hour = match ? Number(match[1]) : 0;
  return resolveTemperatureSheetTimeSlotFromHour(Number.isFinite(hour) ? hour : 0);
}

/** 图表落格就近整点（分小于 30 取当时，分大于等于 30 进位下一时） */
export interface TemperatureSheetNearestHour {
  hour: number;
  hm: string;
}

/**
 * 按 30 分界就近取整点，供体温/脉搏/入院等图表落格。
 * 会跨三测时次的半点：01:30、05:30、09:30、13:30、17:30、21:30；
 * 23:30 进位后的 00:00 由 {@link resolveTemperatureSheetChartTimeSlotFromHm} 仍归当日 22。
 */
export function roundTemperatureSheetHmToNearestHour(
  hm: string,
): TemperatureSheetNearestHour | null {
  const match = /^(\d{1,2}):(\d{2})$/.exec(hm.trim());
  if (!match) {
    return null;
  }
  let hour = Number(match[1]);
  const minute = Number(match[2]);
  if (
    !Number.isFinite(hour) ||
    !Number.isFinite(minute) ||
    hour < 0 ||
    hour > 23 ||
    minute < 0 ||
    minute > 59
  ) {
    return null;
  }
  // 半点起进位；23:30→00:00 的跨日由图表落格单独压回当日 22
  if (minute >= 30) {
    hour = (hour + 1) % 24;
  }
  return {
    hour,
    hm: `${String(hour).padStart(2, '0')}:00`,
  };
}

/**
 * 就近整点后再映射三测时次（体温/脉搏等曲线落格；入院竖排勿用本函数）。
 * 日界红线：当日 22:00~23:59 → 22；次日 00:00~05:59（含 00:34）→ 当日 02。
 */
export function resolveTemperatureSheetChartTimeSlotFromHm(hm: string): TemperatureSheetTimeSlot {
  const match = /^(\d{1,2}):(\d{2})$/.exec((hm ?? '').trim());
  const originalHour = match ? Number(match[1]) : Number.NaN;
  const originalMinute = match ? Number(match[2]) : Number.NaN;
  // 23:30~23:59：红线左侧仍落当日 22，不因进位到 00:00 而进 02
  if (originalHour === 23 && Number.isFinite(originalMinute) && originalMinute >= 30) {
    return '22';
  }
  const rounded = roundTemperatureSheetHmToNearestHour(hm);
  if (!rounded) {
    return resolveTemperatureSheetTimeSlotFromHm(hm);
  }
  return resolveTemperatureSheetTimeSlotFromHour(rounded.hour);
}

/** 体温单日列槽数（02/06/10/14/18/22） */
export const TEMPERATURE_SHEET_CHART_SLOTS_PER_DAY = 6;

/** 相邻三测时次间隔（分钟），与横轴 1 个槽宽对应（4 小时槽） */
export const TEMPERATURE_SHEET_CHART_MINUTES_PER_SLOT = 240;

/** 表头时次列顺序（与日×6 槽一致） */
const TEMPERATURE_SHEET_CHART_SLOT_ORDER: TemperatureSheetTimeSlot[] = [
  '02',
  '06',
  '10',
  '14',
  '18',
  '22',
];

/**
 * 入院竖排专用：按距 02/06/10/14/18/22 的绝对分钟就近落栏。
 * 例：11 时→10，13 时→14；恰在中间整点（如 12:00）取前一栏（10）。
 */
export function resolveTemperatureSheetAdmissionChartTimeSlotFromHm(
  hm: string,
): TemperatureSheetTimeSlot {
  const match = /^(\d{1,2}):(\d{2})$/.exec((hm ?? '').trim());
  if (!match) {
    return resolveTemperatureSheetChartTimeSlotFromHm(hm);
  }
  const hour = Number(match[1]);
  const minute = Number(match[2]);
  if (
    !Number.isFinite(hour) ||
    !Number.isFinite(minute) ||
    hour < 0 ||
    hour > 23 ||
    minute < 0 ||
    minute > 59
  ) {
    return resolveTemperatureSheetChartTimeSlotFromHm(hm);
  }
  const pointMinutes = hour * 60 + minute;
  let bestSlot: TemperatureSheetTimeSlot = TEMPERATURE_SHEET_CHART_SLOT_ORDER[0]!;
  let bestDistance = Number.POSITIVE_INFINITY;
  for (const timeSlot of TEMPERATURE_SHEET_CHART_SLOT_ORDER) {
    const slotMinutes = Number(timeSlot) * 60;
    const distance = Math.abs(pointMinutes - slotMinutes);
    // 距离更近取该栏；相等时保留已选（更早的栏），使 12:00 落 10 而非 14
    if (distance < bestDistance) {
      bestDistance = distance;
      bestSlot = timeSlot;
    }
  }
  return bestSlot;
}

/**
 * 按实际测量时分计算曲线横轴坐标。
 * 先落入所属三测时次列（14 槽=14:00~17:59），时次整点在列中心；
 * 同槽内其它时分按区间比例落在本列左右半侧，不越界到下一时次表头
 * （避免把 17:07 画进 18 列）。
 */
export function resolveTemperatureSheetChartXFromHm(
  hm: string,
  dayIndex: number,
): null | number {
  const match = /^(\d{1,2}):(\d{2})$/.exec((hm ?? '').trim());
  if (!match) {
    return null;
  }
  const hour = Number(match[1]);
  const minute = Number(match[2]);
  if (
    !Number.isFinite(hour) ||
    !Number.isFinite(minute) ||
    hour < 0 ||
    hour > 23 ||
    minute < 0 ||
    minute > 59 ||
    !Number.isFinite(dayIndex) ||
    dayIndex < 0
  ) {
    return null;
  }
  const timeSlot = resolveTemperatureSheetTimeSlotFromHm(hm);
  const slotIndex = TEMPERATURE_SHEET_CHART_SLOT_ORDER.indexOf(timeSlot);
  if (slotIndex < 0) {
    return null;
  }
  const startHour = TEMPERATURE_SHEET_TIME_SLOT_RANGE_START_HOUR[timeSlot];
  const endHour = TEMPERATURE_SHEET_TIME_SLOT_RANGE_END_HOUR[timeSlot];
  const nominalHour = Number(timeSlot);
  if (!Number.isFinite(nominalHour)) {
    return null;
  }
  const startMinutes = startHour * 60;
  const endMinutesExclusive = (endHour + 1) * 60;
  const nominalMinutes = nominalHour * 60;
  const pointMinutes = hour * 60 + minute;
  const beforeSpan = Math.max(nominalMinutes - startMinutes, 0);
  const afterSpan = Math.max(endMinutesExclusive - nominalMinutes, 0);

  let fraction: number;
  if (pointMinutes <= nominalMinutes) {
    // 时次整点及更早：落在列左半 [0, 0.5]
    fraction = beforeSpan <= 0 ? 0.5 : (0.5 * (pointMinutes - startMinutes)) / beforeSpan;
  } else {
    // 时次整点之后：落在列右半 (0.5, 1)，夹紧避免画进下一槽
    fraction =
      afterSpan <= 0 ? 0.5 : 0.5 + (0.5 * (pointMinutes - nominalMinutes)) / afterSpan;
  }
  fraction = Math.min(Math.max(fraction, 0), 0.999);
  return dayIndex * TEMPERATURE_SHEET_CHART_SLOTS_PER_DAY + slotIndex + fraction;
}

/**
 * 特殊事件日历日 + HH:mm → 图表落格日与时次。
 * 按事件发生的日历日落格；与体温/脉搏共用日界红线规则（凌晨进当日 02，不退前一日 22）。
 */
export function resolveTemperatureSheetChartDateAndSlot(
  dateYmd: string,
  hm: string,
): { chartDateYmd: string; timeSlot: TemperatureSheetTimeSlot } {
  return {
    chartDateYmd: dateYmd,
    timeSlot: resolveTemperatureSheetChartTimeSlotFromHm(hm),
  };
}

/**
 * 入院竖排：日历日 + HH:mm → 就近三测栏（中间整点偏前一栏）。
 */
export function resolveTemperatureSheetAdmissionChartDateAndSlot(
  dateYmd: string,
  hm: string,
): { chartDateYmd: string; timeSlot: TemperatureSheetTimeSlot } {
  return {
    chartDateYmd: dateYmd,
    timeSlot: resolveTemperatureSheetAdmissionChartTimeSlotFromHm(hm),
  };
}
/** 时次转 HH:mm（用于事件时间默认值） */
export function resolveDefaultEventTimeHm(timeSlot: TemperatureSheetTimeSlot): string {
  const hour = Number(timeSlot);
  if (!Number.isFinite(hour)) {
    return '00:00';
  }
  return `${String(hour).padStart(2, '0')}:00`;
}

/** 时次对应测量时间范围（如 02 → 0:00~5:59；22 → 22:00~23:59） */
export function formatTemperatureSheetTimeSlotRange(timeSlot: TemperatureSheetTimeSlot): string {
  const startHour = TEMPERATURE_SHEET_TIME_SLOT_RANGE_START_HOUR[timeSlot];
  const endHour = TEMPERATURE_SHEET_TIME_SLOT_RANGE_END_HOUR[timeSlot];
  if (startHour === undefined || endHour === undefined) {
    return '';
  }
  return `${startHour}:00~${endHour}:59`;
}

/** 将 HH:mm 转为纸质体温单中文时间（如 14:30 → 十四时三十分） */
export function formatHmToChineseTime(hm: string): string {
  const match = /^(\d{1,2}):(\d{2})$/.exec(hm.trim());
  if (!match) {
    return hm.trim();
  }
  const hour = Number(match[1]);
  const minute = Number(match[2]);
  if (!Number.isFinite(hour) || !Number.isFinite(minute)) {
    return hm.trim();
  }
  const hourText = formatHourChinese(hour);
  if (minute === 0) {
    return `${hourText}时`;
  }
  return `${hourText}时${formatMinuteChinese(minute)}分`;
}

/** 将中文时间或 HH:mm 解析为 HH:mm（解析失败则回退到时次默认） */
export function parseChineseTimeToHm(
  text: string,
  fallbackTimeSlot?: TemperatureSheetTimeSlot,
): string {
  const trimmed = (text ?? '').trim();
  const hmMatch = /^(\d{1,2}):(\d{2})$/.exec(trimmed);
  if (hmMatch) {
    const hour = Number(hmMatch[1]);
    const minute = Number(hmMatch[2]);
    if (
      Number.isFinite(hour) &&
      Number.isFinite(minute) &&
      hour >= 0 &&
      hour <= 23 &&
      minute >= 0 &&
      minute <= 59
    ) {
      return `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`;
    }
  }
  const chineseMatch = /^(.+?)时(?:(.+?)分)?$/.exec(trimmed);
  if (chineseMatch) {
    const hour = parseChineseNumber(chineseMatch[1] ?? '');
    const minute = chineseMatch[2] ? parseChineseNumber(chineseMatch[2]) : 0;
    if (
      hour !== null &&
      minute !== null &&
      hour >= 0 &&
      hour <= 23 &&
      minute >= 0 &&
      minute <= 59
    ) {
      return `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`;
    }
  }
  return fallbackTimeSlot ? resolveDefaultEventTimeHm(fallbackTimeSlot) : '00:00';
}

function formatHourChinese(hour: number): string {
  if (hour === 10) {
    return '十';
  }
  if (hour === 20) {
    return '二十';
  }
  if (hour < 10) {
    return CHINESE_DIGITS[hour] ?? String(hour);
  }
  const tens = Math.floor(hour / 10);
  const ones = hour % 10;
  const tensText = tens === 1 ? '十' : `${CHINESE_DIGITS[tens] ?? String(tens)}十`;
  if (ones === 0) {
    return tensText;
  }
  return `${tensText}${CHINESE_DIGITS[ones] ?? String(ones)}`;
}

function formatMinuteChinese(minute: number): string {
  if (minute === 0) {
    return '零';
  }
  if (minute < 10) {
    return CHINESE_DIGITS[minute] ?? String(minute);
  }
  const tens = Math.floor(minute / 10);
  const ones = minute % 10;
  if (tens === 1) {
    return ones === 0 ? '十' : `十${CHINESE_DIGITS[ones] ?? String(ones)}`;
  }
  const tensText = `${CHINESE_DIGITS[tens] ?? String(tens)}十`;
  if (ones === 0) {
    return tensText;
  }
  return `${tensText}${CHINESE_DIGITS[ones] ?? String(ones)}`;
}

function parseChineseNumber(text: string): number | null {
  const trimmed = text.trim();
  if (!trimmed) {
    return 0;
  }
  if (/^\d+$/.test(trimmed)) {
    const num = Number(trimmed);
    return Number.isFinite(num) ? num : null;
  }
  if (trimmed === '十') {
    return 10;
  }
  if (trimmed.startsWith('十')) {
    const ones = trimmed.slice(1);
    return (
      10 +
      (CHINESE_DIGITS.indexOf(ones as (typeof CHINESE_DIGITS)[number]) >= 0
        ? CHINESE_DIGITS.indexOf(ones as (typeof CHINESE_DIGITS)[number])
        : 0)
    );
  }
  if (trimmed.endsWith('十')) {
    const tens = trimmed.slice(0, -1);
    const tensIndex = CHINESE_DIGITS.indexOf(tens as (typeof CHINESE_DIGITS)[number]);
    return tensIndex >= 0 ? tensIndex * 10 : null;
  }
  const tenIndex = trimmed.indexOf('十');
  if (tenIndex >= 0) {
    const tensPart = trimmed.slice(0, tenIndex);
    const onesPart = trimmed.slice(tenIndex + 1);
    const tens = tensPart ? CHINESE_DIGITS.indexOf(tensPart as (typeof CHINESE_DIGITS)[number]) : 1;
    const ones = onesPart ? CHINESE_DIGITS.indexOf(onesPart as (typeof CHINESE_DIGITS)[number]) : 0;
    if (tens >= 0 && ones >= 0) {
      return tens * 10 + ones;
    }
  }
  const digitIndex = CHINESE_DIGITS.indexOf(trimmed as (typeof CHINESE_DIGITS)[number]);
  return digitIndex >= 0 ? digitIndex : null;
}

/** 时次转中文（纸质体温单「十时」口径） */
export function formatTemperatureSheetTimeSlotChinese(timeSlot: TemperatureSheetTimeSlot): string {
  const hour = Number(timeSlot);
  if (!Number.isFinite(hour)) {
    return timeSlot;
  }
  const chineseDigits = ['零', '一', '二', '三', '四', '五', '六', '七', '八', '九'];
  if (hour === 10) {
    return '十时';
  }
  if (hour === 20) {
    return '二十时';
  }
  if (hour === 22) {
    return '二十二时';
  }
  if (hour < 10) {
    return `${chineseDigits[hour] ?? String(hour)}时`;
  }
  const tens = Math.floor(hour / 10);
  const ones = hour % 10;
  const tensText = tens === 1 ? '十' : `${chineseDigits[tens] ?? String(tens)}十`;
  if (ones === 0) {
    return `${tensText}时`;
  }
  return `${tensText}${chineseDigits[ones] ?? String(ones)}时`;
}
