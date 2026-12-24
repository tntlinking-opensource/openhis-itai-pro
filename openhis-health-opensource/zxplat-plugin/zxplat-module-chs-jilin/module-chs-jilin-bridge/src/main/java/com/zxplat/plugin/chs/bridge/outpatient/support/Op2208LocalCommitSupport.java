/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.outpatient.support;

import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationDomainService;
import com.zxplat.plugin.chs.domain.outpatient.entity.YbClinicPreSettle;
import com.zxplat.plugin.chs.domain.outpatient.service.YbClinicFeeUploadDomainService;
import com.zxplat.plugin.chs.domain.outpatient.service.YbClinicPreSettleDomainService;
import com.zxplat.plugin.chs.domain.settlement.YbSettlementVoucherStatus;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.plugin.chs.domain.settlement.model.PlatformSetlinfoFields;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementRecordDomainService;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementReversalDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * 2208 平台成功后的本地同态提交（独立事务）。
 *
 * <p>银联/支付宝失败补偿会先 2208 再回滚外层收银；若本地 {@code REVOKED}/冲销行挂在外层事务，
 * 回滚后出现「中心已退、院内仍 CONFIRMED」单边，补收还会复用孤儿回执。本组件对齐住院
 * {@code Ip2305LocalCommitSupport}，用 {@code REQUIRES_NEW} 先提交本地同态。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Op2208LocalCommitSupport {

    private final YbSettlementRecordDomainService settlementRecordDomainService;
    private final YbSettlementReversalDomainService settlementReversalDomainService;
    private final YbClinicPreSettleDomainService clinicPreSettleDomainService;
    private final YbClinicFeeUploadDomainService clinicFeeUploadDomainService;
    private final PaymentReconciliationDomainService paymentReconciliationDomainService;

    /**
     * 平台 2208 已成功后，独立事务落冲销凭证、结算回执 REVOKED、预结算/费用行与支付桥表。
     *
     * @param settlementRecordId 结算回执主键
     * @param tenantId           租户
     * @param revokeSetlinfo     平台撤销 setlinfo；空则按原回执合成负金额
     * @param setldetailJson     撤销基金明细 JSON
     * @param operatorId         操作人
     * @param invokeLogId        2208 调用日志 ID
     * @param preSettleId        关联预结算；可空
     * @param chrgBchno          须标 REVOKED 的费用上传批次；可空
     * @return 冲销凭证主键；回执不存在时 null
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Long commitAfterPlatformSuccess(
            Long settlementRecordId,
            Long tenantId,
            PlatformSetlinfoFields revokeSetlinfo,
            String setldetailJson,
            Long operatorId,
            Long invokeLogId,
            Long preSettleId,
            String chrgBchno) {
        if (settlementRecordId == null || tenantId == null) {
            return null;
        }
        YbSettlementRecord record = settlementRecordDomainService
            .findByIdAndTenant(settlementRecordId, tenantId)
            .orElse(null);
        if (record == null) {
            log.warn("2208 平台成功但本地回执不存在 settlementRecordId={}", settlementRecordId);
            return null;
        }
        Long reversalId;
        if (YbSettlementVoucherStatus.REVOKED.equals(record.getStatus())) {
            // Pre：已 REVOKED 则只补冲销行幂等
            reversalId = settlementReversalDomainService.persistSyntheticIfAbsent(
                record, operatorId, invokeLogId);
            settlementRecordDomainService.save(record);
        } else {
            PlatformSetlinfoFields fields = revokeSetlinfo != null
                ? revokeSetlinfo
                : syntheticNegatedFields(record);
            reversalId = settlementReversalDomainService.persistReversal(
                record, fields, setldetailJson, operatorId, invokeLogId);
            settlementRecordDomainService.save(record);
        }
        if (preSettleId != null) {
            YbClinicPreSettle pre = clinicPreSettleDomainService.findById(preSettleId);
            if (pre != null
                && tenantId.equals(pre.getTenantId())
                && !Boolean.TRUE.equals(pre.getIsDeleted())) {
                clinicPreSettleDomainService.markRevokedAndSave(pre);
            }
        }
        if (chrgBchno != null && !chrgBchno.isBlank()) {
            clinicFeeUploadDomainService.markSettleRevokedByChrgBchno(chrgBchno.trim(), tenantId);
        }
        // Cmd：支付侧医保桥表与 yb 凭证同态 REVOKED（独立事务口径，防外层回滚）
        paymentReconciliationDomainService.markYbSettlementsRevoked(
            record.getId(), record.getSetlId());
        return reversalId;
    }

    /**
     * 按原回执合成负金额撤销字段（平台已退、本地补同态时无 setlinfo 可用）。
     *
     * @param record 原结算回执
     * @return 合成字段
     */
    private static PlatformSetlinfoFields syntheticNegatedFields(YbSettlementRecord record) {
        PlatformSetlinfoFields fields = new PlatformSetlinfoFields();
        fields.setSetlId(record.getSetlId());
        fields.setMdtrtId(record.getMdtrtId());
        fields.setPsnNo(record.getPsnNo());
        fields.setMedfeeSumamt(negate(record.getMedfeeSumamt()));
        fields.setFundPaySumamt(negate(record.getFundPaySumamt()));
        fields.setAcctPay(negate(record.getAcctPay()));
        fields.setPsnCashPay(negate(record.getPsnCashPay()));
        return fields;
    }

    private static BigDecimal negate(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value.negate();
    }
}
