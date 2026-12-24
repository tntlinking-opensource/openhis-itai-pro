/**
 * 门诊接诊「收费开立」有效期（与后端 OutpatientEncounterClinicalWriteGate 同口径）。
 *
 * 锚点 reception_time 自然日；未接诊不过期；
 * DAYS.between(接诊日, 今天) >= 2 视为过期（写死 2 天）。
 * 只拦会产生收费项的开立/签发；病历/诊断/日志/完诊/退费不在此列。
 */

/** 自接诊自然日起允许收费开立的天数（含接诊当日）；满此天数即过期。 */
export const OUTPATIENT_CLINICAL_WRITE_VALID_CALENDAR_DAYS = 2;

/** 过期提示（与后端 DOR-BIZ-430 文案一致）。 */
export const MSG_OUTPATIENT_CLINICAL_WRITE_EXPIRED =
  '该就诊已超过接诊有效期（2天），不可再开立或签发（产生收费）；如需继续请重新挂号';

/**
 * 将接诊时刻解析为本地自然日起点（毫秒）；无法解析返回 null。
 *
 * @param receptionTime ISO/本地时间串或空
 */
function parseReceptionDayStartMs(receptionTime: null | string | undefined): null | number {
  const raw = String(receptionTime ?? '').trim();
  if (!raw) {
    return null;
  }
  const parsed = new Date(raw.replace(' ', 'T'));
  if (Number.isNaN(parsed.getTime())) {
    return null;
  }
  return new Date(parsed.getFullYear(), parsed.getMonth(), parsed.getDate()).getTime();
}

/**
 * 判定已接诊就诊是否超出临床写有效期（仅可查看）。
 *
 * @param receptionTime 接诊时刻；空=未接诊=未过期
 * @param now 参照「今天」，默认本机当前时刻
 */
export function isOutpatientClinicalWriteExpired(
  receptionTime: null | string | undefined,
  now: Date = new Date(),
): boolean {
  const receptionDayMs = parseReceptionDayStartMs(receptionTime);
  if (receptionDayMs === null) {
    return false;
  }
  const todayMs = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
  const dayMs = 24 * 60 * 60 * 1000;
  const daysSince = Math.floor((todayMs - receptionDayMs) / dayMs);
  return daysSince >= OUTPATIENT_CLINICAL_WRITE_VALID_CALENDAR_DAYS;
}