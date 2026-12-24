/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inpatient.support;

import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationDomainService;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientPreSettle;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadDomainService;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientPreSettleDomainService;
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

import java.util.List;

/**
 * 2305 平台成功后的本地同态提交（独立事务）。
 *
 * <p>反结编排为 2305→2405→2302；若 2305 已出站成功而后续 2405 失败，外层事务回滚会吞掉
 * 本地 {@code REVOKED}/冲销行，形成「医保已撤、院内仍 CONFIRMED」单边。本组件用
 * {@code REQUIRES_NEW} 先提交本地同态，对齐 2601 {@code persistLocalAfterPlatformSuccess}。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Ip2305LocalCommitSupport {

    private final YbSettlementRecordDomainService settlementRecordDomainService;
    private final YbSettlementReversalDomainService settlementReversalDomainService;
    private final YbInpatientPreSettleDomainService inpatientPreSettleDomainService;
    private final YbInpatientFeeUploadDomainService inpatientFeeUploadDomainService;
    private final PaymentReconciliationDomainService paymentReconciliationDomainService;

    /**
     * 平台 2305 已成功后，独立事务落冲销凭证、结算回执 REVOKED、预结算/费用行与支付桥表。
     *
     * @param settlementRecordId 结算回执主键
     * @param tenantId           租户
     * @param revokeSetlinfo     平台撤销 setlinfo
     * @param setldetailJson     撤销基金明细 JSON
     * @param operatorId         操作人
     * @param invokeLogId        2305 调用日志 ID
     * @param preSettleId        关联预结算；可空
     * @param feeUploadChargeItemIds 须标 REVOKED 的费用上传收费项（已展开）；可空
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
            List<Long> feeUploadChargeItemIds) {
        // Gate：无回执主键无法落同态
        if (settlementRecordId == null || tenantId == null) {
            return null;
        }
        YbSettlementRecord record = settlementRecordDomainService
            .findByIdAndTenant(settlementRecordId, tenantId)
            .orElse(null);
        // Pre：回执已删或不存在则跳过，避免空写
        if (record == null) {
            log.warn("2305 平台成功但本地回执不存在 settlementRecordId={}", settlementRecordId);
            return null;
        }
        Long reversalId;
        // Pre：已 REVOKED 则只补冲销行幂等，不重复改态
        if (YbSettlementVoucherStatus.REVOKED.equals(record.getStatus())) {
            reversalId = settlementReversalDomainService.persistSyntheticIfAbsent(
                record, operatorId, invokeLogId);
            settlementRecordDomainService.save(record);
        } else {
            // Cmd：冲销凭证 + 回执 REVOKED
            reversalId = settlementReversalDomainService.persistReversal(
                record, revokeSetlinfo, setldetailJson, operatorId, invokeLogId);
            settlementRecordDomainService.save(record);
        }
        // Cmd：预结算与费用上传行同态 REVOKED，供后续 2405/2302 半成功重试
        if (preSettleId != null) {
            YbInpatientPreSettle pre = inpatientPreSettleDomainService
                .findOptionalByIdAndTenant(preSettleId, tenantId)
                .orElse(null);
            if (pre != null) {
                inpatientPreSettleDomainService.markRevokedAndSave(pre);
            }
        }
        if (feeUploadChargeItemIds != null && !feeUploadChargeItemIds.isEmpty()) {
            inpatientFeeUploadDomainService.markSettleRevokedByChargeItemIds(
                feeUploadChargeItemIds, tenantId);
        }
        // Cmd：支付侧医保桥表与 yb 凭证同态 REVOKED（须同独立事务，防外层回滚）
        paymentReconciliationDomainService.markYbSettlementsRevoked(
            record.getId(), record.getSetlId());
        return reversalId;
    }
}
