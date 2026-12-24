/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.caserecord.homepage.support;

import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentReconciliationQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.financial.paymentreconciliation.support.PaymentYbSettlementSupport;
import com.zxplat.domain.mrms.caserecord.resolver.HomepageSelfpayAmtResolver;
import com.zxplat.domain.share.enums.PaymentKind;
import com.zxplat.domain.share.enums.PaymentStatus;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut.InsuranceSettlementFundLookupExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.InsuranceSettlementRecordLookupExtension;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * domain {@link HomepageSelfpayAmtResolver} 适配：住院出院结算 + 医保回执读侧。
 */
@Component
@RequiredArgsConstructor
public class MrmsHomepageSelfpayAmtResolverAdapter implements HomepageSelfpayAmtResolver {

    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    private final InsuranceSettlementRecordLookupExtension insuranceSettlementRecordLookupExtension;

    /**
     * 解析病案首页自付：优先最近一次正向出院结算的已确认医保 {@code psn_part_amt}，否则纯自费取医疗费总额。
     *
     * <p>反结再结后禁止把多轮 SUCCESS 的自付加总（与费用快照「只认最后一次结算」同口径）。</p>
     *
     * @param encounterId  就诊主键
     * @param medfeeSumamt 费用占用合计（charge item 汇总）
     * @return 4401 selfpay_amt；无结算且无总额时 null
     */
    @Override
    public BigDecimal resolveByEncounterId(Long encounterId, BigDecimal medfeeSumamt) {
        // Gate：无就诊无法解析自付
        if (encounterId == null) {
            return null;
        }
        List<PaymentReconciliationQueryModel> payments =
                paymentReconciliationQueryService.findPaymentsByEncounter(encounterId);
        // 只认最近一次正向出院 SUCCESS（与费用快照 medfee 同口径；禁止多轮结算 Σ 自付）
        PaymentReconciliationQueryModel latestForwardSuccess = null;
        for (PaymentReconciliationQueryModel payment : payments) {
            // 空头跳过
            if (payment == null || payment.getId() == null) {
                continue;
            }
            // Gate：非住院出院结算跳过
            if (!PaymentKind.INPATIENT_CLINIC.equals(payment.getKindEnum())) {
                continue;
            }
            // Gate：非 SUCCESS 跳过
            if (!PaymentStatus.SUCCESS.equals(payment.getStatusEnum())) {
                continue;
            }
            // 逆向反结单不参与自付汇总
            if (payment.getRelationId() != null) {
                continue;
            }
            // 支付主键更大者视为最近一次
            if (latestForwardSuccess == null || payment.getId() > latestForwardSuccess.getId()) {
                latestForwardSuccess = payment;
            }
        }
        boolean hasInpatientClinicSuccess = latestForwardSuccess != null;
        List<Long> ybPaymentIds = new ArrayList<>();
        // 最近一次结算已确认医保：只取该单 psn_part
        if (latestForwardSuccess != null
                && PaymentYbSettlementSupport.hasConfirmed(latestForwardSuccess.getYbSettlements())) {
            ybPaymentIds.add(latestForwardSuccess.getId());
        }
        if (!ybPaymentIds.isEmpty() && insuranceSettlementRecordLookupExtension.isEnabled()) {
            BigDecimal fromYb = this.sumPsnPartAmtByPayments(ybPaymentIds);
            // 回执可读：直接回自付
            if (fromYb != null) {
                return MonetaryAmountSupport.scaleCalc(fromYb);
            }
            // 已确认医保但回执分项暂不可读：不回落 medfee，避免把统筹段算进自付
            return null;
        }
        // 有医保桥但 SPI 未启用：同样不回落 medfee
        if (!ybPaymentIds.isEmpty()) {
            return null;
        }
        // 纯自费出院结算：个人负担=医疗费总额
        if (hasInpatientClinicSuccess) {
            // 优先用同源 medfee 快照
            if (medfeeSumamt != null && medfeeSumamt.compareTo(BigDecimal.ZERO) > 0) {
                return MonetaryAmountSupport.scaleCalc(medfeeSumamt);
            }
            Map<Long, BigDecimal> netByEncounter =
                    paymentReconciliationQueryService.mapInpatientClinicSettledNetAmountByEncounterIds(
                            List.of(encounterId));
            BigDecimal net = netByEncounter.get(encounterId);
            // 回落支付净额
            if (net != null) {
                return net;
            }
        }
        return null;
    }

    /**
     * 按支付单累加已确认医保回执个人负担；无 psn_part 时回落 medfee − fund。
     *
     * @param paymentIds 含已确认 YB 桥表的出院结算 paymentId
     * @return 累加额；全无有效分项时 null
     */
    private BigDecimal sumPsnPartAmtByPayments(List<Long> paymentIds) {
        BigDecimal total = BigDecimal.ZERO;
        boolean any = false;
        for (Long paymentId : paymentIds) {
            if (paymentId == null) {
                continue;
            }
            Optional<InsuranceSettlementFundLookupExtensionOut> fundOpt =
                    insuranceSettlementRecordLookupExtension.findFundByPaymentId(paymentId);
            if (fundOpt.isEmpty()) {
                continue;
            }
            InsuranceSettlementFundLookupExtensionOut fund = fundOpt.get();
            BigDecimal part = fund.getPsnPartAmt();
            if (part == null && fund.getMedfeeSumamt() != null && fund.getFundPaySumamt() != null) {
                part = fund.getMedfeeSumamt().subtract(fund.getFundPaySumamt());
            }
            if (part == null) {
                continue;
            }
            any = true;
            total = total.add(part);
        }
        if (!any) {
            return null;
        }
        if (total.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        return total;
    }
}
