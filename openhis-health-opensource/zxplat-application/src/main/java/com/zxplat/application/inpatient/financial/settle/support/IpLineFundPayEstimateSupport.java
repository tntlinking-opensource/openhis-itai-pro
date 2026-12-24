/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.settle.support;

import com.zxplat.application.inpatient.financial.settle.dto.InpatientPreSettleLineEstimateDto;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.infrastructure.integration.insurance.inpatient.ExtensionOut.InpatientChargeFeeLineCutExtensionOut;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 住院预结算行级基金报销估算：2301 分割权重分摊 fund_pay，合计对齐整单基金。
 *
 * <p>仅供确认结算参考；权威仍以费用合计/轧差总价为准。</p>
 */
public final class IpLineFundPayEstimateSupport {

    private IpLineFundPayEstimateSupport() {
    }

    /**
     * 按所选收费项与 2301 分割生成行级估算列表。
     *
     * @param chargeItems 本次预结算收费项
     * @param feeLineCuts 扩展回传的行分割（可多行同 chargeItemId）
     * @param fundPaySumamt 2303 基金支付总额
     * @return 行级估算；无收费项时为空列表
     */
    public static List<InpatientPreSettleLineEstimateDto> buildLineEstimates(
        List<ChargeItem> chargeItems,
        List<InpatientChargeFeeLineCutExtensionOut> feeLineCuts,
        BigDecimal fundPaySumamt) {
        if (chargeItems == null || chargeItems.isEmpty()) {
            return List.of();
        }
        BigDecimal fundRaw = fundPaySumamt;
        if (fundRaw == null) {
            fundRaw = BigDecimal.ZERO;
        }
        BigDecimal fund = MonetaryAmountSupport.scaleSettle(fundRaw);
        // Pre：无基金时不装配行估算，减少响应体与前端列渲染
        if (fund.compareTo(BigDecimal.ZERO) <= 0) {
            return List.of();
        }
        Map<Long, ChargeItem> itemById = new LinkedHashMap<>();
        for (ChargeItem item : chargeItems) {
            if (item == null || item.getId() == null) {
                continue;
            }
            itemById.put(item.getId(), item);
        }
        if (itemById.isEmpty()) {
            return List.of();
        }
        // Pre：按 chargeItemId 聚合分割（套餐多 feedetl）
        Map<Long, AggregatedCut> cutByItemId = aggregateCuts(feeLineCuts, itemById.keySet());
        List<InpatientPreSettleLineEstimateDto> lines = new ArrayList<>(itemById.size());
        List<BigDecimal> weights = new ArrayList<>(itemById.size());
        BigDecimal weightSum = BigDecimal.ZERO;
        for (Map.Entry<Long, ChargeItem> entry : itemById.entrySet()) {
            Long id = entry.getKey();
            ChargeItem item = entry.getValue();
            InpatientPreSettleLineEstimateDto dto = new InpatientPreSettleLineEstimateDto();
            dto.setChargeItemId(id);
            AggregatedCut cut = cutByItemId.get(id);
            if (cut != null) {
                dto.setYbSelfpayProp(cut.displaySelfpayProp);
                dto.setYbInscpScpAmt(cut.inscpScpAmt);
                dto.setYbFulamtOwnpayAmt(cut.fulamtOwnpayAmt);
                dto.setYbPreselfpayAmt(cut.preselfpayAmt);
                dto.setYbOverlmtAmt(cut.overlmtAmt);
            }
            BigDecimal weight = resolveWeight(cut, item);
            weights.add(weight);
            weightSum = weightSum.add(weight);
            lines.add(dto);
        }
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < lines.size(); i++) {
            InpatientPreSettleLineEstimateDto line = lines.get(i);
            BigDecimal share;
            // 末行吃残差，保证合计 = 整单基金
            if (i == lines.size() - 1) {
                share = MonetaryAmountSupport.scaleSettle(fund.subtract(allocated));
            } else if (weightSum.compareTo(BigDecimal.ZERO) > 0) {
                share = MonetaryAmountSupport.scaleSettle(
                    fund.multiply(weights.get(i)).divide(weightSum, 8, RoundingMode.HALF_UP));
                allocated = MonetaryAmountSupport.scaleSettle(allocated.add(share));
            } else {
                share = MonetaryAmountSupport.scaleSettle(
                    fund.divide(BigDecimal.valueOf(lines.size()), 8, RoundingMode.HALF_UP));
                allocated = MonetaryAmountSupport.scaleSettle(allocated.add(share));
            }
            line.setEstimatedFundPay(share);
            BigDecimal lineAmt = resolveLineAmount(itemById.get(line.getChargeItemId()));
            if (lineAmt.compareTo(BigDecimal.ZERO) > 0) {
                line.setEstimatedFundRatio(share.divide(lineAmt, 6, RoundingMode.HALF_UP));
            } else {
                line.setEstimatedFundRatio(BigDecimal.ZERO);
            }
        }
        return lines;
    }

    /**
     * 把多 feedetl 分割按收费项聚合。
     *
     * @param feeLineCuts 扩展行分割
     * @param allowedIds  本批收费项 id
     * @return chargeItemId → 聚合分割
     */
    private static Map<Long, AggregatedCut> aggregateCuts(
        List<InpatientChargeFeeLineCutExtensionOut> feeLineCuts,
        Set<Long> allowedIds) {
        Map<Long, AggregatedCut> map = new HashMap<>();
        if (feeLineCuts == null || feeLineCuts.isEmpty()) {
            return map;
        }
        for (InpatientChargeFeeLineCutExtensionOut cut : feeLineCuts) {
            if (cut == null || cut.getChargeItemId() == null) {
                continue;
            }
            if (!allowedIds.contains(cut.getChargeItemId())) {
                continue;
            }
            AggregatedCut agg = map.computeIfAbsent(cut.getChargeItemId(), id -> new AggregatedCut());
            agg.inscpScpAmt = addNullable(agg.inscpScpAmt, cut.getInscpScpAmt());
            agg.fulamtOwnpayAmt = addNullable(agg.fulamtOwnpayAmt, cut.getFulamtOwnpayAmt());
            agg.preselfpayAmt = addNullable(agg.preselfpayAmt, cut.getPreselfpayAmt());
            agg.overlmtAmt = addNullable(agg.overlmtAmt, cut.getOverlmtAmt());
            // 权重累加各 feedetl 的 符合范围×(1−自付)
            agg.weight = addNullable(agg.weight, cutWeight(cut));
            if (agg.displaySelfpayProp == null && cut.getSelfpayProp() != null) {
                agg.displaySelfpayProp = cut.getSelfpayProp();
            }
        }
        return map;
    }

    /**
     * 单条 feedetl 权重。
     *
     * @param cut 行分割
     * @return 非负权重
     */
    private static BigDecimal cutWeight(InpatientChargeFeeLineCutExtensionOut cut) {
        BigDecimal inscp = cut.getInscpScpAmt();
        if (inscp == null || inscp.compareTo(BigDecimal.ZERO) <= 0) {
            BigDecimal fee = cut.getDetItemFeeSumamt();
            if (fee == null || fee.compareTo(BigDecimal.ZERO) < 0) {
                return BigDecimal.ZERO;
            }
            return MonetaryAmountSupport.scaleCalc(fee);
        }
        BigDecimal selfpay = cut.getSelfpayProp();
        if (selfpay == null) {
            selfpay = BigDecimal.ZERO;
        }
        if (selfpay.compareTo(BigDecimal.ONE) > 0) {
            selfpay = BigDecimal.ONE;
        }
        if (selfpay.compareTo(BigDecimal.ZERO) < 0) {
            selfpay = BigDecimal.ZERO;
        }
        return MonetaryAmountSupport.scaleCalc(inscp.multiply(BigDecimal.ONE.subtract(selfpay)));
    }

    /**
     * 收费项最终权重：优先聚合分割权重，否则行金额。
     *
     * @param cut  聚合分割（可空）
     * @param item 收费项
     * @return 非负权重
     */
    private static BigDecimal resolveWeight(AggregatedCut cut, ChargeItem item) {
        if (cut != null && cut.weight != null && cut.weight.compareTo(BigDecimal.ZERO) > 0) {
            return cut.weight;
        }
        return MonetaryAmountSupport.scaleCalc(resolveLineAmount(item));
    }

    /**
     * 行金额口径：totalPrice。
     *
     * @param item 收费项
     * @return 非负金额
     */
    private static BigDecimal resolveLineAmount(ChargeItem item) {
        if (item == null || item.getTotalPrice() == null) {
            return BigDecimal.ZERO;
        }
        if (item.getTotalPrice().compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return item.getTotalPrice();
    }

    /**
     * 可空金额相加。
     *
     * @param left  左值
     * @param right 右值
     * @return 和；皆空则空
     */
    private static BigDecimal addNullable(BigDecimal left, BigDecimal right) {
        if (left == null) {
            return right;
        }
        if (right == null) {
            return left;
        }
        return left.add(right);
    }

    /** 同收费项多 feedetl 聚合中间态。 */
    private static final class AggregatedCut {
        private BigDecimal inscpScpAmt;
        private BigDecimal fulamtOwnpayAmt;
        private BigDecimal preselfpayAmt;
        private BigDecimal overlmtAmt;
        private BigDecimal weight;
        private BigDecimal displaySelfpayProp;
    }
}
