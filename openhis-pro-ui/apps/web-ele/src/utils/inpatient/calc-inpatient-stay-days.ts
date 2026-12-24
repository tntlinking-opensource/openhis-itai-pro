import dayjs from 'dayjs';

/**
 * 住院天数（即进不计出）：入院日计、止点日不计；同日至少 1。
 * 无出院时间时止点取今天（与后端 InpatientStayDaysCalculator#calcDisplayStayDays 一致）。
 *
 * @param admissionAt 入院时间
 * @param dischargeAt 出院时间；空则截至今天且不计当日
 * @returns 天数；无有效入院时间返回 undefined
 */
export function calcInpatientStayDays(
  admissionAt?: string | null,
  dischargeAt?: string | null,
): number | undefined {
  const admissionRaw = (admissionAt ?? '').trim();
  if (!admissionRaw) {
    return undefined;
  }
  const admission = dayjs(admissionRaw);
  if (!admission.isValid()) {
    return undefined;
  }
  const dischargeRaw = (dischargeAt ?? '').trim();
  let end = dayjs();
  // 有有效出院时间：止点取出院日（不计出院日）
  if (dischargeRaw && dayjs(dischargeRaw).isValid()) {
    end = dayjs(dischargeRaw);
  }
  const diff = end.startOf('day').diff(admission.startOf('day'), 'day');
  // 同日入出 / 同日入院仍在院：至少 1 天
  return Math.max(1, diff);
}
