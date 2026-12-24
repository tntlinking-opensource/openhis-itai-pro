/**
 * 预结算行级基金报销估算：优先用后端估值；否则按 2204 分割权重（符合范围×(1−自付比例)）分摊。
 *
 * <p>后端 {@code OpLineFundPayEstimateSupport} 会给每行预填 estimatedFundPay=0 占位；
 * 若组基金未写入/未分摊成功，前端不能把「全 0」当成已估，须回落本地分摊。</p>
 */
import type {
  OpInsurancePreSettleGroupDto,
  PreSettleChargeLinePreviewDto,
} from '#/api/outpatient-charge/outpatient-charge.types';

import { scaleMoneySettle } from '#/utils/format/money-scale';

export interface LineFundPayEstimate {
  chargeItemId: string;
  /** 按比例分摊的基金支付（估） */
  estimatedFundPay: number;
  /** 报销比例（估）= 分摊基金 / 行金额；行金额为 0 时为 null */
  estimatedFundRatio: null | number;
}

/**
 * 行金额权重回落：优先原价，缺省 lineAmount；负金额按 0。
 */
function resolveLineAmount(row: PreSettleChargeLinePreviewDto): number {
  const raw =
    row.originalAmount !== null && row.originalAmount !== undefined && row.originalAmount !== ''
      ? Number(row.originalAmount)
      : Number(row.lineAmount ?? 0);
  if (!Number.isFinite(raw) || raw <= 0) {
    return 0;
  }
  return raw;
}

/**
 * 分摊权重：有符合范围时用 符合范围×(1−自付比例)；否则回落行金额。
 */
function resolveFundWeight(row: PreSettleChargeLinePreviewDto): number {
  const inscp = Number(row.ybInscpScpAmt ?? NaN);
  if (Number.isFinite(inscp) && inscp > 0.001) {
    let selfpay = Number(row.ybSelfpayProp ?? 0);
    if (!Number.isFinite(selfpay)) {
      selfpay = 0;
    }
    // 自付比例按 0～1 封顶，避免负权重
    if (selfpay > 1) {
      selfpay = 1;
    }
    if (selfpay < 0) {
      selfpay = 0;
    }
    return Math.max(0, inscp * (1 - selfpay));
  }
  return resolveLineAmount(row);
}

/**
 * 是否医保记账行（有险种码）；自费行不参与基金分摊。
 */
function isInsurancePreviewLine(row: PreSettleChargeLinePreviewDto): boolean {
  return String(row.insutype ?? '').trim().length > 0;
}

/**
 * 后端是否下发了行级估算字段（含占位 0）。
 */
function hasBackendEstimateField(row: PreSettleChargeLinePreviewDto): boolean {
  return (
    row.estimatedFundPay !== null &&
    row.estimatedFundPay !== undefined &&
    row.estimatedFundPay !== ''
  );
}

/**
 * 分组内可用基金合计（有 chargeItemIds 且基金>0）。
 */
function resolveGroupFundPool(groups: OpInsurancePreSettleGroupDto[] | null | undefined): number {
  let sum = 0;
  for (const group of groups ?? []) {
    const fund = Number(group.fundPaySumamt ?? 0);
    const ids = group.chargeItemIds ?? [];
    if (Number.isFinite(fund) && fund > 0.001 && ids.length > 0) {
      sum = scaleMoneySettle(sum + fund);
    }
  }
  return sum;
}

/**
 * 将基金总额按权重分摊到指定行；末行吃残差，保证合计对齐。
 */
function allocateFundAcrossRows(
  rows: PreSettleChargeLinePreviewDto[],
  fundTotal: number,
  out: Map<string, LineFundPayEstimate>,
): void {
  const fund = scaleMoneySettle(fundTotal);
  if (fund <= 0.001 || rows.length === 0) {
    return;
  }
  const weights = rows.map((row) => resolveFundWeight(row));
  let weightSum = 0;
  for (const w of weights) {
    weightSum += w;
  }
  let allocated = 0;
  for (let i = 0; i < rows.length; i += 1) {
    const row = rows[i]!;
    const id = String(row.chargeItemId ?? '').trim();
    if (!id) {
      continue;
    }
    let share: number;
    // 最后一行吃残差，避免四舍五入后与整单基金对不上
    if (i === rows.length - 1) {
      share = scaleMoneySettle(fund - allocated);
    } else if (weightSum > 0.001) {
      share = scaleMoneySettle((fund * weights[i]!) / weightSum);
      allocated = scaleMoneySettle(allocated + share);
    } else {
      share = scaleMoneySettle(fund / rows.length);
      allocated = scaleMoneySettle(allocated + share);
    }
    const lineAmt = resolveLineAmount(row);
    const ratio = lineAmt > 0.001 ? share / lineAmt : null;
    out.set(id, {
      chargeItemId: id,
      estimatedFundPay: share,
      estimatedFundRatio: ratio,
    });
  }
}

/**
 * 优先采信后端 estimatedFund*；占位全 0 且整单有基金时回落本地分摊。
 */
export function estimateLineFundPayByProportion(
  rows: PreSettleChargeLinePreviewDto[],
  groups: OpInsurancePreSettleGroupDto[] | null | undefined,
  fundPayTotal: number,
): Map<string, LineFundPayEstimate> {
  const out = new Map<string, LineFundPayEstimate>();
  let backendEstimateSum = 0;
  let backendFieldCount = 0;

  for (const row of rows) {
    const id = String(row.chargeItemId ?? '').trim();
    if (!id) {
      continue;
    }
    if (hasBackendEstimateField(row)) {
      const fund = scaleMoneySettle(Number(row.estimatedFundPay ?? 0));
      const ratioRaw = Number(row.estimatedFundRatio ?? NaN);
      const lineAmt = resolveLineAmount(row);
      let ratio: null | number = null;
      if (Number.isFinite(ratioRaw)) {
        ratio = ratioRaw;
      } else if (lineAmt > 0.001) {
        ratio = fund / lineAmt;
      }
      out.set(id, {
        chargeItemId: id,
        estimatedFundPay: fund,
        estimatedFundRatio: ratio,
      });
      backendEstimateSum = scaleMoneySettle(backendEstimateSum + fund);
      backendFieldCount += 1;
      continue;
    }
    out.set(id, {
      chargeItemId: id,
      estimatedFundPay: 0,
      estimatedFundRatio: 0,
    });
  }
  if (rows.length === 0) {
    return out;
  }

  const groupFundPool = resolveGroupFundPool(groups);
  const rollupFund = Number(fundPayTotal ?? 0);
  const fundPool =
    groupFundPool > 0.001
      ? groupFundPool
      : Number.isFinite(rollupFund) && rollupFund > 0.001
        ? scaleMoneySettle(rollupFund)
        : 0;

  // 后端预填 0 占位：行级合计≈0 但费用去向有基金 → 丢弃占位，走本地分摊
  const backendPlaceholderOnly =
    backendFieldCount > 0 && backendEstimateSum <= 0.001 && fundPool > 0.001;

  const allRowsHaveBackendField = rows.every(
    (row) => !String(row.chargeItemId ?? '').trim() || hasBackendEstimateField(row),
  );
  if (allRowsHaveBackendField && !backendPlaceholderOnly) {
    return out;
  }

  const rowById = new Map<string, PreSettleChargeLinePreviewDto>();
  for (const row of rows) {
    const id = String(row.chargeItemId ?? '').trim();
    if (id) {
      rowById.set(id, row);
    }
  }

  const usableGroups = (groups ?? []).filter((g) => {
    const fund = Number(g.fundPaySumamt ?? 0);
    const ids = g.chargeItemIds ?? [];
    return Number.isFinite(fund) && fund > 0.001 && ids.length > 0;
  });

  if (usableGroups.length > 0) {
    for (const group of usableGroups) {
      const members: PreSettleChargeLinePreviewDto[] = [];
      for (const rawId of group.chargeItemIds ?? []) {
        const id = String(rawId ?? '').trim();
        const row = rowById.get(id);
        if (!row) {
          continue;
        }
        // 占位全 0 时整组重算；否则只补未下发字段的行
        if (backendPlaceholderOnly || !hasBackendEstimateField(row)) {
          members.push(row);
        }
      }
      allocateFundAcrossRows(members, Number(group.fundPaySumamt ?? 0), out);
    }
    // 组 ID 对不上导致仍全 0 时，继续用整单基金池
    if (!backendPlaceholderOnly || sumEstimates(out) > 0.001) {
      return out;
    }
  }

  if (fundPool <= 0.001) {
    return out;
  }
  const needLocal = rows.filter((row) => {
    const id = String(row.chargeItemId ?? '').trim();
    if (!id) {
      return false;
    }
    return backendPlaceholderOnly || !hasBackendEstimateField(row);
  });
  const insured = needLocal.filter((row) => isInsurancePreviewLine(row));
  allocateFundAcrossRows(insured.length > 0 ? insured : needLocal, fundPool, out);
  return out;
}

/** 估算 Map 金额合计 */
function sumEstimates(out: Map<string, LineFundPayEstimate>): number {
  let sum = 0;
  for (const item of out.values()) {
    sum = scaleMoneySettle(sum + Number(item.estimatedFundPay ?? 0));
  }
  return sum;
}
