import type {
  ChargeSettlementInsuranceSummaryDto,
  PendingChargeItemRowDto,
} from '#/api/outpatient-charge/outpatient-charge.types';
import type { OutpatientRefundPaymentGroupDto } from '#/api/outpatient-refund/outpatient-refund.types';

import {
  formatMoneyDisplay,
  sumMoneyThenCalc,
  sumMoneyThenSettle,
} from '#/utils/format/money-scale';

/** 患者信息栏费用摘要：待收 + 已收（已配置有效折扣时另含折扣额） */
export interface OutpatientChargePatientFeeSummary {
  collectedAmount: number;
  /** 已结算行原价合计 − 已收；未配置有效折扣时为 0 */
  discountGapAmount: number;
  pendingCollectionAmount: number;
}

/** 患者信息栏费用摘要：待退 + 已退 */
export interface OutpatientRefundPatientFeeSummary {
  pendingRefundAmount: number;
  refundedAmount: number;
}

/** 收费费用摘要可选口径 */
export interface SummarizeOutpatientChargeFeeAmountsOptions {
  /** 产品已配置 ACTIVE 折扣内容时为 true；为 true 时待收按原价合计、已收按折后实收 */
  discountFeatureEnabled?: boolean;
  /**
   * 已结算支付摘要（含支付头 cashierDiscountAmount）。
   * 金额/抹零优惠不落行，患者栏折扣须按支付头整单扣减（BR-OPC-029/034）。
   */
  settlementInsuranceOptions?: ChargeSettlementInsuranceSummaryDto[] | null;
}

/** 结算折扣来源：整单金额/抹零（不改行价） */
const SETTLE_DISCOUNT_SOURCE_AMOUNT = 'AMOUNT';

/** 将金额格式化为两位小数字符串（展示用；权威应收以后端预结算为准） */
export function formatPatientFeeMoney(value: null | number | string | undefined): string {
  return formatMoneyDisplay(value);
}

/**
 * 把接口金额转成可加总的数字；空或非法按 0，避免把缺失当 NaN 污染合计。
 *
 * @param value 行上的金额字段
 */
function toChargeLineMoneyNumber(value: null | number | string | undefined): number {
  if (value === null || value === undefined || value === '') {
    return 0;
  }
  const parsed = Number(value);
  if (Number.isNaN(parsed)) {
    return 0;
  }
  return parsed;
}

/**
 * 是否金额/抹零结算来源（整单优惠，禁止摊到行折后价）。
 *
 * @param row 收费明细行
 */
function isAmountModeSettleDiscount(row: PendingChargeItemRowDto): boolean {
  return String(row.settleDiscountSourceEnum ?? '').trim().toUpperCase() === SETTLE_DISCOUNT_SOURCE_AMOUNT;
}

/**
 * 行实收刻度（折率路径）：优先库内折后应收 discountAmount，否则原价。
 * 金额/抹零行禁止用摊后折后价，一律按原价，整单优惠另从支付头扣。
 *
 * @param row 收费明细行
 */
function resolveChargeLineCollectedAmount(row: PendingChargeItemRowDto): number {
  // 抹零/金额：行价未改，行实收展示原价
  if (isAmountModeSettleDiscount(row)) {
    return toChargeLineMoneyNumber(row.totalPrice);
  }
  if (row.discountAmount === null || row.discountAmount === undefined || row.discountAmount === '') {
    return toChargeLineMoneyNumber(row.totalPrice);
  }
  return toChargeLineMoneyNumber(row.discountAmount);
}

/**
 * 已结抹零支付头优惠合计：仅统计命中本屏已结 AMOUNT 行的支付，按 payment 去重。
 *
 * @param items 本屏明细
 * @param isSettled 是否已结算
 * @param settlementOptions 支付摘要
 */
function sumAmountModePaymentHeadGaps(
  items: PendingChargeItemRowDto[],
  isSettled: (row: PendingChargeItemRowDto) => boolean,
  settlementOptions: ChargeSettlementInsuranceSummaryDto[] | null | undefined,
): number {
  if (!settlementOptions || settlementOptions.length === 0) {
    return 0;
  }
  const settledAmountItemIds = new Set<string>();
  for (const row of items) {
    if (!isSettled(row) || !isAmountModeSettleDiscount(row)) {
      continue;
    }
    const id = String(row.chargeItemId ?? '').trim();
    if (id) {
      settledAmountItemIds.add(id);
    }
  }
  if (settledAmountItemIds.size === 0) {
    return 0;
  }
  const gaps: number[] = [];
  for (const option of settlementOptions) {
    if (!option) {
      continue;
    }
    const chargeItemIds = option.chargeItemIds ?? [];
    // 本支付未挂任何本屏已结抹零行：不扣其支付头
    const touchesAmountSettled = chargeItemIds.some((id) =>
      settledAmountItemIds.has(String(id ?? '').trim()),
    );
    if (!touchesAmountSettled) {
      continue;
    }
    const gap = toChargeLineMoneyNumber(option.cashierDiscountAmount);
    if (gap > 0) {
      gaps.push(gap);
    }
  }
  return sumMoneyThenSettle(gaps);
}

/**
 * 收费工作站：从待收明细汇总「待收」「已收」，与下方明细表同源。
 * 行金额按 6 位加总，摘要展示按 2 位 settle（非支付权威）。
 *
 * 未配置有效折扣：待收=未结原价、已收=已结原价。
 * 已配置有效折扣：待收=未结原价；已收=折率行折后 + 抹零行原价 − 支付头抹零合计；折扣=已结原价−已收。
 */
export function summarizeOutpatientChargeFeeAmounts(
  items: PendingChargeItemRowDto[],
  isSettled: (row: PendingChargeItemRowDto) => boolean,
  options?: SummarizeOutpatientChargeFeeAmountsOptions,
): null | OutpatientChargePatientFeeSummary {
  if (items.length === 0) {
    return null;
  }
  const discountFeatureEnabled = Boolean(options?.discountFeatureEnabled);
  if (discountFeatureEnabled) {
    return summarizeChargeFeeAmountsWithDiscount(
      items,
      isSettled,
      options?.settlementInsuranceOptions,
    );
  }
  return summarizeChargeFeeAmountsByStatus(items, isSettled);
}

/**
 * 无折扣配置：按收费状态把原价拆成待收 / 已收，不展示折扣额。
 *
 * @param items 本屏明细
 * @param isSettled 是否已结算
 */
function summarizeChargeFeeAmountsByStatus(
  items: PendingChargeItemRowDto[],
  isSettled: (row: PendingChargeItemRowDto) => boolean,
): OutpatientChargePatientFeeSummary {
  const pendingAmounts: number[] = [];
  const collectedAmounts: number[] = [];
  for (const row of items) {
    const amount = toChargeLineMoneyNumber(row.totalPrice);
    if (isSettled(row)) {
      collectedAmounts.push(amount);
    } else {
      pendingAmounts.push(amount);
    }
  }
  return {
    pendingCollectionAmount: sumMoneyThenSettle(pendingAmounts),
    collectedAmount: sumMoneyThenSettle(collectedAmounts),
    discountGapAmount: 0,
  };
}

/**
 * 已配置折扣：待收=未结原价；已收按折率行折后 + 抹零支付头整单扣减；折扣=已结原价−已收。
 *
 * @param items 本屏明细
 * @param isSettled 是否已结算
 * @param settlementOptions 支付摘要（抹零头优惠）
 */
function summarizeChargeFeeAmountsWithDiscount(
  items: PendingChargeItemRowDto[],
  isSettled: (row: PendingChargeItemRowDto) => boolean,
  settlementOptions: ChargeSettlementInsuranceSummaryDto[] | null | undefined,
): OutpatientChargePatientFeeSummary {
  const pendingAmounts: number[] = [];
  const collectedAmounts: number[] = [];
  const settledOriginalAmounts: number[] = [];
  for (const row of items) {
    const original = toChargeLineMoneyNumber(row.totalPrice);
    if (isSettled(row)) {
      collectedAmounts.push(resolveChargeLineCollectedAmount(row));
      settledOriginalAmounts.push(original);
    } else {
      pendingAmounts.push(original);
    }
  }
  const lineCollected = sumMoneyThenSettle(collectedAmounts);
  const amountModeHeadGap = sumAmountModePaymentHeadGaps(items, isSettled, settlementOptions);
  // 抹零整单优惠从已收扣减；折率已含在行折后内，支付头不再扣
  const collectedRaw = sumMoneyThenSettle([lineCollected, -amountModeHeadGap]);
  const collectedAmount = collectedRaw < 0 ? 0 : collectedRaw;
  const settledOriginal = sumMoneyThenSettle(settledOriginalAmounts);
  return {
    pendingCollectionAmount: sumMoneyThenSettle(pendingAmounts),
    collectedAmount,
    discountGapAmount: sumMoneyThenSettle([settledOriginal, collectedAmount * -1]),
  };
}

/**
 * 把库内折后应收写到列表「折后价」列；已结算行不再走试算。
 * 金额/抹零行强制折后价=原价（整单优惠不落行）。
 *
 * @param items IF-OPC-03 明细
 */
export function seedPersistedDiscountedAmounts(
  items: PendingChargeItemRowDto[],
): PendingChargeItemRowDto[] {
  const seeded: PendingChargeItemRowDto[] = [];
  for (const row of items) {
    seeded.push(seedPersistedDiscountedAmountOnRow(row));
  }
  return seeded;
}

/**
 * 单行：折率有折后应收则同步 discountedAmount；抹零行折后价固定等于原价。
 *
 * @param row 收费明细行
 */
export function seedPersistedDiscountedAmountOnRow(
  row: PendingChargeItemRowDto,
): PendingChargeItemRowDto {
  // 抹零/金额：禁止把整单优惠摊到行「折后价」
  if (isAmountModeSettleDiscount(row)) {
    return { ...row, discountedAmount: row.totalPrice };
  }
  if (row.discountAmount === null || row.discountAmount === undefined || row.discountAmount === '') {
    return row;
  }
  return { ...row, discountedAmount: row.discountAmount };
}

/**
 * 退费工作站：从支付分组明细行按状态汇总「待退」「已退」。
 * REFUNDING 计入待退，REFUNDED 计入已退，与明细表状态列一致。
 */
export function summarizeOutpatientRefundFeeAmounts(
  groups: OutpatientRefundPaymentGroupDto[],
): null | OutpatientRefundPatientFeeSummary {
  if (groups.length === 0) {
    return null;
  }
  const pendingAmounts: number[] = [];
  const refundedAmounts: number[] = [];
  for (const group of groups) {
    for (const line of group.refundingLines ?? []) {
      const status = (line.chargeItemStatusEnum ?? '').trim().toUpperCase();
      const amount = line.lineTotalAmount ?? 0;
      if (status === 'REFUNDING') {
        pendingAmounts.push(amount);
      } else if (status === 'REFUNDED') {
        refundedAmounts.push(amount);
      }
    }
  }
  return {
    pendingRefundAmount: sumMoneyThenSettle(pendingAmounts),
    refundedAmount: sumMoneyThenSettle(refundedAmounts),
  };
}

/** 块内行金额 6 位加总（非支付场景） */
export function sumChargeLineAmountsCalc(values: number[]): number {
  return sumMoneyThenCalc(values);
}
