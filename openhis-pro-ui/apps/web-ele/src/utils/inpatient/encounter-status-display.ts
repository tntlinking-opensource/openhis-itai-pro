/**
 * 住院就诊状态：展示文案优先后端 statusEnumText；色调只认 statusEnum。
 * 回落文案对齐 IMP 产品口径（待入科 / 已入科 / 待出院 …）。
 */

export type InpatientEncounterStatusTone =
  | 'completed'
  | 'default'
  | 'discharged'
  | 'in-progress'
  | 'on-hold'
  | 'pending'
  | 'registered';

const STATUS_LABEL_BY_CODE: Record<string, string> = {
  PLANNED: '待登记',
  REGISTERED: '待入科',
  IN_PROGRESS: '已入科',
  ON_HOLD: '待出院',
  PENDING: '待结算',
  COMPLETED: '已结算',
  DISCHARGED: '已离院',
  CANCELLED: '取消登记',
};

/** 住院就诊状态展示文案：优先读模型 statusEnumText */
export function formatInpatientEncounterStatusLabel(
  statusEnum?: null | string,
  statusEnumText?: null | string,
): string {
  const text = (statusEnumText ?? '').trim();
  if (text) {
    return text;
  }
  const code = String(statusEnum ?? '').trim();
  return STATUS_LABEL_BY_CODE[code] || code || '—';
}

/** 住院就诊状态色调：只认 statusEnum code */
export function resolveInpatientEncounterStatusTone(
  statusEnum?: null | string,
): InpatientEncounterStatusTone {
  const code = String(statusEnum ?? '').trim();
  if (code === 'REGISTERED' || code === 'PLANNED') {
    return 'registered';
  }
  if (code === 'IN_PROGRESS') {
    return 'in-progress';
  }
  if (code === 'ON_HOLD') {
    return 'on-hold';
  }
  if (code === 'PENDING') {
    return 'pending';
  }
  if (code === 'COMPLETED') {
    return 'completed';
  }
  if (code === 'DISCHARGED' || code === 'CANCELLED') {
    return 'discharged';
  }
  return 'default';
}
