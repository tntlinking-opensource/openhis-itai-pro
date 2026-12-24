/** 事前提醒试调页常量（trig_scen / 处置方式） */

export const DETAIL_AUDIT_TRIG_SCEN_OPTIONS = [
  { value: '1', label: '1 门诊挂号' },
  { value: '2', label: '2 门诊收费登记' },
  { value: '3', label: '3 住院登记' },
  { value: '4', label: '4 住院收费登记' },
  { value: '5', label: '5 住院执行医嘱' },
  { value: '6', label: '6 门诊结算' },
  { value: '7', label: '7 门诊预结算' },
  { value: '8', label: '8 住院结算' },
  { value: '9', label: '9 住院预结算' },
  { value: '10', label: '10 购药划卡' },
] as const;

export const DETAIL_AUDIT_WARN_TYPE_OPTIONS = [
  { value: '1', label: '1 事前' },
  { value: '2', label: '2 事中' },
] as const;

export const DETAIL_AUDIT_DSPO_WAY_OPTIONS = [
  { value: '1', label: '1 继续执行' },
  { value: '2', label: '2 返回修改' },
] as const;

/** 严重程度展示 */
export function formatSevDeg(code?: string | null): string {
  if (code === '1') {
    return '明确违规';
  }
  if (code === '2') {
    return '高度可疑';
  }
  if (code === '3') {
    return '轻度可疑';
  }
  if (!code) {
    return '—';
  }
  return code;
}

/** 违规明细类型（VOLA_ITEM_TYPE） */
export function formatVolaItemType(code?: string | null): string {
  if (code === '1') {
    return '违规项';
  }
  if (code === '2') {
    return '涉及项';
  }
  if (!code) {
    return '—';
  }
  return code;
}

/** 违规行为分类（VOLA_BHVR_TYPE） */
export function formatVolaBhvrType(code?: string | null): string {
  if (code === '1') {
    return '行为类';
  }
  if (code === '2') {
    return '项目类';
  }
  if (!code) {
    return '—';
  }
  return code;
}

/**
 * 违规依据展示：平台偶发只回数字码（如 "2"），对人无说明则不展示。
 */
export function formatVolaEvidDisplay(evid?: string | null): string {
  const text = String(evid ?? '').trim();
  if (!text) {
    return '';
  }
  if (/^\d{1,3}$/.test(text)) {
    return '';
  }
  return text;
}

/**
 * 平台 vola_cont 残缺（如「不满足限定：，故检出违规」）时的通俗补充。
 */
export function buildAuditViolationHumanHint(
  volaCont?: string | null,
  itemNames: string[] = [],
): string {
  const cont = String(volaCont ?? '').trim();
  if (!cont) {
    return '';
  }
  // 「不满足限定：」后紧接逗号/句号/「故」→ 平台未填限定条件正文
  const limitEmpty =
    /不满足限定[：:]\s*[，,。；;]?/.test(cont) || /不满足限定[：:]\s*故/.test(cont);
  if (!limitEmpty) {
    return '';
  }
  const names = itemNames.map((n) => String(n ?? '').trim()).filter(Boolean);
  const itemPart =
    names.length > 0
      ? `请重点核对：${names.join('、')}。`
      : '请核对下方违规明细中的药品/项目。';
  return `医保平台未写明具体限定条件。常见原因：出院主诊断与该项目的医保限定支付范围（适应症）不符。${itemPart}可改为真实疾病主诊断，或将该项改自费后再试。`;
}

/** 从违规明细汇总可读项目名（去重保序） */
export function summarizeViolationItemNames(
  details?: Array<{ itemName?: string | null }> | null,
): string[] {
  const names: string[] = [];
  const seen = new Set<string>();
  for (const row of details ?? []) {
    const name = String(row?.itemName ?? '').trim();
    if (!name || seen.has(name)) {
      continue;
    }
    seen.add(name);
    names.push(name);
  }
  return names;
}
