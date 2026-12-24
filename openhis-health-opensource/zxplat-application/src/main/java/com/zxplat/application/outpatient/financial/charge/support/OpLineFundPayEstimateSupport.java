/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.charge.support;

import com.zxplat.application.outpatient.financial.charge.dto.PreSettleChargeLinePreviewDto;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargeFeeLineCutExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut.OutpatientChargePreSettleGroupExtensionOut;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 门诊预结算行级基金报销估算：用 2204 分割权重分摊组内基金，合计对齐整单/分组 fund_pay。
 *
 * <p>仅供确认收费参考展示；权威仍以费用分摊总价为准。</p>
 */
public final class OpLineFundPayEstimateSupport {

    private OpLineFundPayEstimateSupport() {
    }

    /**
     * 将各组 2204 分割写回预览行，并按权重分摊组内基金支付到行估算字段。
     *
     * @param previews 预结算预览行（就地改写）
     * @param groups   医保预结算分组（含 feeLineCuts / fundPaySumamt）
     */
    public static void applyFeeCutsAndFundEstimates(
        List<PreSettleChargeLinePreviewDto> previews,
        List<OutpatientChargePreSettleGroupExtensionOut> groups) {
        if (previews == null || previews.isEmpty()) {
            return;
        }
        Map<Long, PreSettleChargeLinePreviewDto> previewById = new HashMap<>();
        for (PreSettleChargeLinePreviewDto preview : previews) {
            if (preview == null || preview.getChargeItemId() == null) {
                continue;
            }
            // Pre：无估算时默认 0，避免前端空列
            if (preview.getEstimatedFundPay() == null) {
                preview.setEstimatedFundPay(MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO));
            }
            if (preview.getEstimatedFundRatio() == null) {
                preview.setEstimatedFundRatio(BigDecimal.ZERO);
            }
            previewById.put(preview.getChargeItemId(), preview);
        }
        if (groups == null || groups.isEmpty()) {
            return;
        }
        for (OutpatientChargePreSettleGroupExtensionOut group : groups) {
            if (group == null) {
                continue;
            }
            // Asm：先把分割字段写回预览，再按组基金分摊
            applyFeeCutsToPreviews(group.getFeeLineCuts(), previewById);
            allocateGroupFundToPreviews(group, previewById);
        }
    }

    /**
     * 把一组 2204 分割字段抄到对应预览行。
     *
     * @param cuts        行级分割
     * @param previewById 预览行索引
     */
    private static void applyFeeCutsToPreviews(
        List<OutpatientChargeFeeLineCutExtensionOut> cuts,
        Map<Long, PreSettleChargeLinePreviewDto> previewById) {
        if (cuts == null || cuts.isEmpty()) {
            return;
        }
        for (OutpatientChargeFeeLineCutExtensionOut cut : cuts) {
            if (cut == null || cut.getChargeItemId() == null) {
                continue;
            }
            PreSettleChargeLinePreviewDto preview = previewById.get(cut.getChargeItemId());
            if (preview == null) {
                continue;
            }
            preview.setYbSelfpayProp(cut.getSelfpayProp());
            preview.setYbInscpScpAmt(cut.getInscpScpAmt());
            preview.setYbFulamtOwnpayAmt(cut.getFulamtOwnpayAmt());
            preview.setYbPreselfpayAmt(cut.getPreselfpayAmt());
            preview.setYbOverlmtAmt(cut.getOverlmtAmt());
            preview.setYbChrgitmLv(cut.getChrgitmLv());
        }
    }

    /**
     * 组内按「符合范围×(1−自付比例)」权重分摊 fundPay；缺分割时回落行原价。
     *
     * @param group       医保预结算组
     * @param previewById 预览行索引
     */
    private static void allocateGroupFundToPreviews(
        OutpatientChargePreSettleGroupExtensionOut group,
        Map<Long, PreSettleChargeLinePreviewDto> previewById) {
        BigDecimal fundRaw = group.getFundPaySumamt();
        if (fundRaw == null) {
            fundRaw = BigDecimal.ZERO;
        }
        BigDecimal fund = MonetaryAmountSupport.scaleSettle(fundRaw);
        if (fund.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        List<Long> memberIds = group.getChargeItemIds();
        if (memberIds == null || memberIds.isEmpty()) {
            return;
        }
        List<PreSettleChargeLinePreviewDto> members = new ArrayList<>();
        for (Long id : memberIds) {
            PreSettleChargeLinePreviewDto preview = previewById.get(id);
            if (preview != null) {
                members.add(preview);
            }
        }
        if (members.isEmpty()) {
            return;
        }
        List<BigDecimal> weights = new ArrayList<>(members.size());
        BigDecimal weightSum = BigDecimal.ZERO;
        for (PreSettleChargeLinePreviewDto member : members) {
            BigDecimal weight = resolveFundWeight(member);
            weights.add(weight);
            weightSum = weightSum.add(weight);
        }
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < members.size(); i++) {
            PreSettleChargeLinePreviewDto member = members.get(i);
            BigDecimal share;
            // 末行吃残差，保证组内估算合计 = 组基金
            if (i == members.size() - 1) {
                share = MonetaryAmountSupport.scaleSettle(fund.subtract(allocated));
            } else if (weightSum.compareTo(BigDecimal.ZERO) > 0) {
                share = MonetaryAmountSupport.scaleSettle(
                    fund.multiply(weights.get(i)).divide(weightSum, 8, RoundingMode.HALF_UP));
                allocated = MonetaryAmountSupport.scaleSettle(allocated.add(share));
            } else {
                share = MonetaryAmountSupport.scaleSettle(
                    fund.divide(BigDecimal.valueOf(members.size()), 8, RoundingMode.HALF_UP));
                allocated = MonetaryAmountSupport.scaleSettle(allocated.add(share));
            }
            member.setEstimatedFundPay(share);
            BigDecimal lineAmt = resolveLineAmount(member);
            if (lineAmt.compareTo(BigDecimal.ZERO) > 0) {
                member.setEstimatedFundRatio(
                    share.divide(lineAmt, 6, RoundingMode.HALF_UP));
            } else {
                member.setEstimatedFundRatio(BigDecimal.ZERO);
            }
        }
    }

    /**
     * 行权重：优先 符合范围×(1−自付比例)；否则回落行原价。
     *
     * @param preview 预览行
     * @return 非负权重
     */
    private static BigDecimal resolveFundWeight(PreSettleChargeLinePreviewDto preview) {
        BigDecimal inscp = preview.getYbInscpScpAmt();
        if (inscp != null && inscp.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal selfpay = preview.getYbSelfpayProp();
            if (selfpay == null) {
                selfpay = BigDecimal.ZERO;
            }
            // Gate：自付比例按 0～1；异常超 1 时按 1 封顶，避免负权重
            if (selfpay.compareTo(BigDecimal.ONE) > 0) {
                selfpay = BigDecimal.ONE;
            }
            if (selfpay.compareTo(BigDecimal.ZERO) < 0) {
                selfpay = BigDecimal.ZERO;
            }
            BigDecimal factor = BigDecimal.ONE.subtract(selfpay);
            return MonetaryAmountSupport.scaleCalc(inscp.multiply(factor));
        }
        return MonetaryAmountSupport.scaleCalc(resolveLineAmount(preview));
    }

    /**
     * 行金额口径：原价优先，否则折后/行金额。
     *
     * @param preview 预览行
     * @return 非负金额
     */
    private static BigDecimal resolveLineAmount(PreSettleChargeLinePreviewDto preview) {
        BigDecimal amount = preview.getOriginalAmount();
        if (amount == null) {
            amount = preview.getLineAmount();
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return amount;
    }
}
