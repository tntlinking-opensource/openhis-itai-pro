import { isScanPayChannel } from '#/composables/payment/useUnionPayScanPay';

import { FALLBACK_DEFAULT_PAY_CHANNEL } from './payment-channel-options';

/**
 * 收银台组合收款明细行（渠道 + 本渠道金额）。
 * 与住院预交金 / 登记首笔预交金 UI 同构，供门诊挂号、门诊收费、住院结算复用。
 */
export type CashPaymentDetailRow = {
  /** 本渠道实付金额（元） */
  amount: number;
  /** 支付渠道 code（CASH / WECHAT / SCAN_PAY 等） */
  payChannelCode: string;
};

/**
 * 按应收金额预填一条支付行（默认渠道优先扫码/现金）。
 *
 * @param amount 应收个人现金
 * @param defaultChannel 默认渠道 code
 * @returns 单行明细
 */
export function seedCashPaymentDetailRows(
  amount: number,
  defaultChannel: string = FALLBACK_DEFAULT_PAY_CHANNEL,
): CashPaymentDetailRow[] {
  let rowAmount = 0;
  if (Number.isFinite(amount) && amount > 0) {
    rowAmount = Number(amount.toFixed(2));
  }
  return [
    {
      payChannelCode: defaultChannel || FALLBACK_DEFAULT_PAY_CHANNEL,
      amount: rowAmount,
    },
  ];
}

/**
 * 累加明细行正数金额（两位小数）。
 *
 * @param rows 明细行
 * @returns 合计
 */
export function sumCashPaymentDetailRows(rows: CashPaymentDetailRow[] | null | undefined): number {
  if (!rows || rows.length === 0) {
    return 0;
  }
  let sum = 0;
  for (const row of rows) {
    const amount = Number(row?.amount);
    // 仅累加正数行，忽略空/非法
    if (Number.isFinite(amount) && amount > 0) {
      sum += amount;
    }
  }
  return Number(sum.toFixed(2));
}

/**
 * 组装提交用支付明细（金额 > 0 且渠道非空）。
 *
 * @param rows 界面明细行
 * @returns 提交数组；无有效行时为空数组
 */
export function buildCashPaymentDetailsForSubmit(
  rows: CashPaymentDetailRow[] | null | undefined,
): Array<{ amount: number; payChannelCode: string }> {
  if (!rows || rows.length === 0) {
    return [];
  }
  const result: Array<{ amount: number; payChannelCode: string }> = [];
  for (const row of rows) {
    const code = String(row?.payChannelCode ?? '').trim();
    const amount = Number(row?.amount);
    // 跳过空渠道或非正金额
    if (!code || !Number.isFinite(amount) || amount <= 0) {
      continue;
    }
    result.push({
      payChannelCode: code,
      amount: Number(amount.toFixed(2)),
    });
  }
  return result;
}

/**
 * 挂号缴费提交体字段为 payAmount（与收费/结算的 amount 不同）。
 *
 * @param rows 界面明细行
 * @returns `{ payChannelCode, payAmount }[]`
 */
export function buildRegisterPaymentDetailsForSubmit(
  rows: CashPaymentDetailRow[] | null | undefined,
): Array<{ payAmount: number; payChannelCode: string }> {
  return buildCashPaymentDetailsForSubmit(rows).map((row) => ({
    payChannelCode: row.payChannelCode,
    payAmount: row.amount,
  }));
}

/**
 * 明细中是否包含扫码渠道。
 *
 * @param rows 明细行
 * @returns 含 SCAN_PAY 时 true
 */
export function hasScanPayInCashPaymentRows(
  rows: CashPaymentDetailRow[] | null | undefined,
): boolean {
  if (!rows || rows.length === 0) {
    return false;
  }
  return rows.some((row) => isScanPayChannel(row.payChannelCode));
}

/**
 * 唯一扫码渠道行金额；0 条或多于 1 条扫码时返回 null（提交前拦截）。
 *
 * @param rows 明细行
 * @returns 扫码行金额；不唯一或不合法时 null
 */
export function resolveExclusiveScanPayRowAmount(
  rows: CashPaymentDetailRow[] | null | undefined,
): null | number {
  if (!rows || rows.length === 0) {
    return null;
  }
  const scanRows = rows.filter((row) => isScanPayChannel(row.payChannelCode));
  // 无扫码行
  if (scanRows.length === 0) {
    return null;
  }
  // 多于一条扫码不允许（银联整笔挂接只能一条）
  if (scanRows.length > 1) {
    return null;
  }
  const amount = Number(scanRows[0]?.amount);
  if (!Number.isFinite(amount) || amount <= 0) {
    return null;
  }
  return Number(amount.toFixed(2));
}

/**
 * 校验组合收款合计是否等于应收；扫码至多一条。
 *
 * @param rows 明细行
 * @param receivable 应收个人现金（元）
 * @returns 错误文案；通过时 null
 */
export function validateCashPaymentDetailsAgainstReceivable(
  rows: CashPaymentDetailRow[] | null | undefined,
  receivable: number,
): null | string {
  const expected = Number.isFinite(receivable) ? Math.max(0, Number(receivable.toFixed(2))) : 0;
  // 零元：允许空明细
  if (expected <= 0.001) {
    return null;
  }
  const details = buildCashPaymentDetailsForSubmit(rows);
  if (details.length === 0) {
    return '请录入支付明细';
  }
  const scanCount = details.filter((row) => isScanPayChannel(row.payChannelCode)).length;
  // 扫码每次仅支持一条明细
  if (scanCount > 1) {
    return '扫码支付每次仅支持一条明细';
  }
  const sum = sumCashPaymentDetailRows(details);
  if (Math.abs(sum - expected) > 0.001) {
    return `支付明细合计须等于应收 ¥${expected.toFixed(2)}（当前 ¥${sum.toFixed(2)}）`;
  }
  return null;
}

/**
 * 医保确认后个人现金变动时，尽量对齐明细：仅一行则改写金额；多行则要求已与新应收一致。
 *
 * @param rows 可变明细行
 * @param receivable 新的应收个人现金
 * @returns 对齐成功 true；多行且合计不符 false
 */
export function alignCashPaymentRowsToReceivable(
  rows: CashPaymentDetailRow[],
  receivable: number,
): boolean {
  const expected = Number.isFinite(receivable) ? Math.max(0, Number(receivable.toFixed(2))) : 0;
  // 零元：清空为正数行无意义，保留占位一行 0
  if (expected <= 0.001) {
    if (rows.length === 0) {
      rows.push({ payChannelCode: FALLBACK_DEFAULT_PAY_CHANNEL, amount: 0 });
      return true;
    }
    rows[0]!.amount = 0;
    return true;
  }
  // 单行：直接改写金额，渠道保留
  if (rows.length === 1) {
    rows[0]!.amount = expected;
    return true;
  }
  // 多行：合计已对齐则通过，否则由调用方提示重开预结算
  const sum = sumCashPaymentDetailRows(rows);
  return Math.abs(sum - expected) <= 0.001;
}
