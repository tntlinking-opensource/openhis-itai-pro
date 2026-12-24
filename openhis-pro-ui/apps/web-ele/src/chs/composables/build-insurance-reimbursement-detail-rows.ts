/**
 * 门诊/住院结算「报销详情」行组装：国家局 setlinfo 收银可读分项。
 * 有 setldetail 时优先展开具名基金（慢病常见基本/大病/救助），避免只剩「基金合计+统筹」粗摘要。
 * 金额≈0 默认隐藏；汇总类关键行（医疗费总额、基金合计等）始终保留便于对照。
 */

export type InsuranceReimbursementDetailRow = {
  key: string;
  label: string;
  /** 金额（元）；比例类时为百分数分子，由 kind 决定展示 */
  value: number;
  kind?: 'money' | 'ratio' | 'text';
  /** 文本类展示（公务员标志等） */
  text?: string;
};

export type InsuranceReimbursementFundDetailLine = {
  fundPayamt?: null | number | string;
  fundPayType?: null | string;
  fundPayTypeName?: null | string;
};

/** setlinfo 具名基金分项（有 setldetail 时改由明细行展示，避免与平台分项重复）。 */
const SETLINFO_FUND_COMPONENT_KEYS = new Set([
  'hifpPay',
  'cvlservPay',
  'hifesPay',
  'hifmiPay',
  'hifobPay',
  'mafPay',
  'hifdmPay',
  'othPay',
]);

/** 报销详情字段定义（与支付记录 setlinfo 口径对齐，预结算用 yb* 前缀源）。 */
const MONEY_FIELD_DEFS: ReadonlyArray<{
  alwaysShow?: boolean;
  key: string;
  label: string;
  sourceKeys: string[];
}> = [
  {
    key: 'medfeeSumamt',
    label: '医疗费总额',
    sourceKeys: ['ybMedfeeSumamt', 'medfeeSumamt'],
    alwaysShow: true,
  },
  {
    key: 'fundPaySumamt',
    label: '基金支付合计',
    sourceKeys: ['ybFundPaySumamt', 'fundPaySumamt'],
    alwaysShow: true,
  },
  {
    key: 'psnPartAmt',
    label: '个人负担总金额',
    sourceKeys: ['ybPsnPartAmt', 'psnPartAmt'],
  },
  {
    key: 'hospPartAmt',
    label: '医院负担金额',
    sourceKeys: ['ybHospPartAmt', 'hospPartAmt'],
  },
  {
    key: 'hifpPay',
    label: '基本医保统筹',
    sourceKeys: ['ybHifpPay', 'hifpPay'],
    alwaysShow: true,
  },
  {
    key: 'cvlservPay',
    label: '公务员医疗补助',
    sourceKeys: ['ybCvlservPay', 'cvlservPay'],
  },
  {
    key: 'hifesPay',
    label: '企业补充医保',
    sourceKeys: ['ybHifesPay', 'hifesPay'],
  },
  {
    key: 'hifmiPay',
    label: '居民大病保险',
    sourceKeys: ['ybHifmiPay', 'hifmiPay'],
  },
  {
    key: 'hifobPay',
    label: '职工大额补助',
    sourceKeys: ['ybHifobPay', 'hifobPay'],
  },
  {
    key: 'mafPay',
    label: '医疗救助基金',
    sourceKeys: ['ybMafPay', 'mafPay'],
  },
  {
    key: 'hifdmPay',
    label: '伤残人员医疗保障',
    sourceKeys: ['ybHifdmPay', 'hifdmPay'],
  },
  {
    key: 'othPay',
    label: '医保基金分项',
    sourceKeys: ['ybOthPay', 'othPay'],
  },
  {
    key: 'inscpScpAmt',
    label: '符合政策范围金额',
    sourceKeys: ['ybInscpScpAmt', 'inscpScpAmt'],
  },
  {
    key: 'actPayDedc',
    label: '实际支付起付线',
    sourceKeys: ['ybActPayDedc', 'actPayDedc'],
  },
  {
    key: 'fulamtOwnpayAmt',
    label: '全自费金额',
    sourceKeys: ['ybFulamtOwnpayAmt', 'fulamtOwnpayAmt'],
  },
  {
    key: 'overlmtSelfpay',
    label: '超限价自费费用',
    sourceKeys: ['ybOverlmtSelfpay', 'overlmtSelfpay'],
  },
  {
    key: 'preselfpayAmt',
    label: '先行自付金额',
    sourceKeys: ['ybPreselfpayAmt', 'preselfpayAmt'],
  },
  {
    key: 'acctPay',
    label: '医保个账支出',
    sourceKeys: ['ybAcctPay', 'acctPay'],
    alwaysShow: true,
  },
  {
    key: 'acctMulaidPay',
    label: '家庭共济',
    sourceKeys: ['ybAcctMulaidPay', 'acctMulaidPay'],
  },
  {
    key: 'wltPay',
    label: '医保钱包',
    sourceKeys: ['ybWltPay', 'wltPay'],
  },
  {
    key: 'wltAcctMulaidPay',
    label: '跨省共济',
    sourceKeys: ['ybWltAcctMulaidPay', 'wltAcctMulaidPay'],
  },
  {
    key: 'psnCashPay',
    label: '个人现金',
    sourceKeys: ['ybPsnCashPay', 'psnCashPay'],
    alwaysShow: true,
  },
];

/**
 * 把平台笼统的 oth_pay / 差额收成收银可读名。
 * 禁止对患者/收银员展示「其他支出」——慢病常见落此栏。
 *
 * @param source 含 medType / diseName / medTypeDisplay
 */
export function resolveInsuranceOthPayLabel(
  source: Record<string, unknown> | null | undefined,
): string {
  if (!source) {
    return '医保基金分项';
  }
  const medType = String(
    readFirstPresent(source, ['ybMedType', 'medType', 'med_type']) ?? '',
  ).trim();
  const display = String(
    readFirstPresent(source, ['medTypeDisplay', 'ybMedTypeDisplay']) ?? '',
  ).trim();
  const dise = String(readFirstPresent(source, ['diseName', 'ybDiseName']) ?? '').trim();
  const chronicByCode =
    medType === '14' || medType === '140104' || medType === '140201' || medType === '15';
  const chronicByText = /慢病|特病|门慢|门特|慢特/.test(`${display}${dise}`);
  if (chronicByCode || chronicByText) {
    if (dise) {
      return `门诊慢特病（${dise}）`;
    }
    if (medType === '140201' || display.includes('特病')) {
      return '门诊特病基金';
    }
    if (medType === '15' || display.includes('特药')) {
      return '特药基金';
    }
    return '门诊慢病基金';
  }
  if (display) {
    return `${display}基金`;
  }
  return '医保基金分项';
}

/**
 * 从预结算/已结摘要扁平对象组装报销详情行。
 *
 * @param source 含 yb* 或裸 setlinfo 字段的对象
 * @param fundDetails 可选 setldetail；有值时优先展开具名基金行
 */
export function buildInsuranceReimbursementDetailRows(
  source: Record<string, unknown> | null | undefined,
  fundDetails?: InsuranceReimbursementFundDetailLine[] | null,
): InsuranceReimbursementDetailRow[] {
  if (!source) {
    return [];
  }
  const detailFundRows = buildInsuranceFundDetailTableRows(fundDetails);
  const useSetldetail = detailFundRows.length > 0;
  const othLabel = resolveInsuranceOthPayLabel(source);
  const rows: InsuranceReimbursementDetailRow[] = [];
  let namedFundSum = 0;

  for (const def of MONEY_FIELD_DEFS) {
    // 有 setldetail 时不再摊 setlinfo 粗分项（基本/大病/救助等），改由平台分项具名展示
    if (useSetldetail && SETLINFO_FUND_COMPONENT_KEYS.has(def.key)) {
      continue;
    }
    const raw = readFirstPresent(source, def.sourceKeys);
    const value = toFiniteNumber(raw);
    if (!def.alwaysShow && Math.abs(value) < 0.000001) {
      continue;
    }
    if (SETLINFO_FUND_COMPONENT_KEYS.has(def.key)) {
      namedFundSum += value;
    }
    rows.push({
      key: def.key,
      // oth_pay 禁止展示「其他支出」
      label: def.key === 'othPay' ? othLabel : def.label,
      value,
      kind: 'money',
    });
  }

  if (useSetldetail) {
    const fundTotalIndex = rows.findIndex((row) => row.key === 'fundPaySumamt');
    const insertAt = fundTotalIndex >= 0 ? fundTotalIndex + 1 : rows.length;
    const insertRows: InsuranceReimbursementDetailRow[] = detailFundRows.map((line) => {
      namedFundSum += line.amount;
      return {
        key: line.key,
        label: line.label,
        value: line.amount,
        kind: 'money' as const,
      };
    });
    rows.splice(insertAt, 0, ...insertRows);
  } else {
    // 无 setldetail：基金合计对不上具名分项时补差额（慢病常落 oth 但回执未填时）
    const fundTotal = toFiniteNumber(
      readFirstPresent(source, ['ybFundPaySumamt', 'fundPaySumamt']),
    );
    const remainder = fundTotal - namedFundSum;
    if (remainder >= 0.005) {
      const fundTotalIndex = rows.findIndex((row) => row.key === 'fundPaySumamt');
      const insertAt = fundTotalIndex >= 0 ? fundTotalIndex + 1 : rows.length;
      const hifpIndex = rows.findIndex((row) => row.key === 'hifpPay');
      const at = hifpIndex >= 0 ? hifpIndex + 1 : insertAt;
      rows.splice(at, 0, {
        key: 'fundRemainder',
        label: othLabel,
        value: remainder,
        kind: 'money',
      });
    }
  }

  const cvlservFlag = readFirstPresent(source, ['ybCvlservFlag', 'cvlservFlag']);
  if (cvlservFlag !== undefined && cvlservFlag !== null && String(cvlservFlag).trim() !== '') {
    const flagText = String(cvlservFlag).trim() === '1' ? '是' : '否';
    rows.push({
      key: 'cvlservFlag',
      label: '公务员待遇',
      value: 0,
      kind: 'text',
      text: flagText,
    });
  }
  return rows;
}

/**
 * 将 setldetail 基金行转成详情弹窗底部表数据（金额≈0 跳过）。
 *
 * @param lines 已结 ybFundDetails
 */
export function buildInsuranceFundDetailTableRows(
  lines: InsuranceReimbursementFundDetailLine[] | null | undefined,
): Array<{ amount: number; key: string; label: string }> {
  if (!lines || lines.length === 0) {
    return [];
  }
  const rows: Array<{ amount: number; key: string; label: string }> = [];
  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i];
    const amount = toFiniteNumber(line?.fundPayamt);
    if (Math.abs(amount) < 0.000001) {
      continue;
    }
    const name = String(line?.fundPayTypeName ?? '').trim();
    const code = String(line?.fundPayType ?? '').trim();
    rows.push({
      key: `fund-${code || i}-${i}`,
      label: shortFundDetailLabel(code, name),
      amount,
    });
  }
  return rows;
}

/**
 * 平台基金名称收成收银可读短名（慢病/大病/救助等）。
 *
 * @param code fund_pay_type
 * @param name fund_pay_type_name
 */
function shortFundDetailLabel(code: string, name: string): string {
  const text = name.trim();
  if (code === '310210' || text.includes('钱包共济')) {
    return '跨省共济';
  }
  if (text.includes('电子钱包') || text.includes('钱包') || code.startsWith('999998')) {
    return '电子钱包';
  }
  if (text.includes('医疗救助') || text.includes('救助') || code.startsWith('610')) {
    return '医疗救助';
  }
  if (text.includes('大病') || code.startsWith('390201') || code.startsWith('310201')) {
    return '居民大病保险';
  }
  if (text.includes('大额') || code.startsWith('330')) {
    return '职工大额补助';
  }
  if (text.includes('公务员')) {
    return '公务员医疗补助';
  }
  if (text.includes('企业补充') || text.includes('补充医疗')) {
    return '企业补充医保';
  }
  if (text.includes('伤残')) {
    return '伤残人员医疗保障';
  }
  if (text.includes('慢病') || text.includes('门慢') || text.includes('特病') || text.includes('门特')) {
    return text.length <= 12 ? text : '门诊慢特病基金';
  }
  if (
    text.includes('基本医保') ||
    text.includes('统筹') ||
    code.startsWith('390101') ||
    code.startsWith('310101')
  ) {
    return '基本医保统筹';
  }
  if (text.includes('离休')) {
    return '离休医疗';
  }
  if (text.length > 0 && text.length <= 12) {
    return text;
  }
  if (text.length > 12) {
    return text.slice(0, 12);
  }
  // 禁止回落「其他支出」——无名称时用码或中性「医保基金分项」
  return code ? `基金${code}` : '医保基金分项';
}

/**
 * 按候选键顺序取第一个有定义的值（含 0）。
 *
 * @param source 源对象
 * @param keys 候选字段名
 */
function readFirstPresent(
  source: Record<string, unknown>,
  keys: string[],
): unknown {
  for (const key of keys) {
    if (Object.prototype.hasOwnProperty.call(source, key) && source[key] !== undefined) {
      return source[key];
    }
  }
  return undefined;
}

/**
 * 金额/比例安全转 number；非法为 0。
 *
 * @param raw 原始值
 */
function toFiniteNumber(raw: unknown): number {
  const n = Number(raw ?? 0);
  if (!Number.isFinite(n)) {
    return 0;
  }
  return n;
}
