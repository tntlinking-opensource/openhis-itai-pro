/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.outpatient.workflow;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.plugin.chs.bridge.settlement.invoker.Op2601Invoker;
import com.zxplat.plugin.chs.domain.invoke.entity.YbInvokeLog;
import com.zxplat.plugin.chs.domain.invoke.service.YbInvokeLogQueryService;
import com.zxplat.plugin.chs.domain.settlement.YbSettlementVoucherStatus;
import com.zxplat.plugin.chs.domain.settlement.command.SettlementCorrectionCommand;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.plugin.chs.domain.settlement.repository.YbSettlementCorrectionRepository;
import com.zxplat.plugin.chs.domain.settlement.service.ManualSettlementCorrectionCommandFactory;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementRecordQueryService;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.domain.share.constants.ChsPlatformCodes;
import com.zxplat.plugin.chs.gateway.support.ChsCurrentOperatorResolver;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * 无本地耐久化 {@code yb_settlement_record} 时，按支付草稿下成功的 2207 invoke_log 发起 2601，
 * 防止平台已扣款、HIS 仍待收费的单边。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrphanOutpatient2207CompensateService {

    private final YbInvokeLogQueryService invokeLogQueryService;
    private final YbSettlementRecordQueryService settlementRecordQueryService;
    private final YbSettlementCorrectionRepository correctionRepository;
    private final ManualSettlementCorrectionCommandFactory correctionCommandFactory;
    private final Op2601Invoker op2601Invoker;
    private final ChsCurrentOperatorResolver currentOperatorResolver;

    /**
     * 扫描支付草稿下成功且未冲正的 2207；跳过仍有 CONFIRMED 回执的（由 2208 路径处理）。
     *
     * @param paymentDraftId 支付草稿/支付单主键
     */
    public void compensateByPaymentDraft(Long paymentDraftId) {
        if (paymentDraftId == null) {
            return;
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId == null) {
            return;
        }
        Long operatorId = currentOperatorResolver.requireOperatorId("AUTH_REQUIRED", "请先登录");
        List<YbInvokeLog> logs = invokeLogQueryService.listByPaymentDraftId(paymentDraftId, tenantId);
        for (YbInvokeLog row : logs) {
            if (!isSuccessful2207(row)) {
                continue;
            }
            String omsgid = row.getMsgid().trim();
            if (correctionRepository.existsByOmsgidAndTenantIdAndIsDeletedFalse(omsgid, tenantId)) {
                continue;
            }
            YbSettlementRecord linked = resolveLinkedRecord(row, tenantId);
            if (linked != null) {
                if (YbSettlementVoucherStatus.CONFIRMED.equals(linked.getStatus())) {
                    // 有耐久回执：留给 listSettlements + 2208
                    continue;
                }
                if (YbSettlementVoucherStatus.REVOKED.equals(linked.getStatus())) {
                    continue;
                }
            }
            SettlementCorrectionCommand command =
                correctionCommandFactory.buildFromInvokeLog(row, operatorId, tenantId);
            log.warn(
                "orphan 2207 compensate via 2601 paymentDraftId={} omsgid={} setlRecordId={}",
                paymentDraftId,
                omsgid,
                command.getSettlementRecordId());
            op2601Invoker.invoke(command);
        }
    }

    private static boolean isSuccessful2207(YbInvokeLog row) {
        if (row == null || isEmpty(row.getInfno()) || isEmpty(row.getMsgid())) {
            return false;
        }
        if (!ChsInfNo.OUTPATIENT_SETTLE.equals(row.getInfno().trim())) {
            return false;
        }
        return row.getInfcode() != null
            && ChsPlatformCodes.INFCODE_SUCCESS.equals(row.getInfcode().trim());
    }

    private YbSettlementRecord resolveLinkedRecord(YbInvokeLog invokeLog, Long tenantId) {
        if (invokeLog.getSettlementRecordId() != null) {
            Optional<YbSettlementRecord> byId = settlementRecordQueryService.findOptionalByIdAndTenant(
                invokeLog.getSettlementRecordId(), tenantId);
            if (byId.isPresent()) {
                return byId.get();
            }
        }
        if (isEmpty(invokeLog.getMsgid())) {
            return null;
        }
        String msgid = invokeLog.getMsgid().trim();
        for (YbSettlementRecord record : settlementRecordQueryService.listByPaymentId(
            invokeLog.getPaymentDraftId(), tenantId)) {
            if (record == null) {
                continue;
            }
            if (isNotEmpty(record.getMsgid2207()) && msgid.equals(record.getMsgid2207().trim())) {
                return record;
            }
            if (isNotEmpty(record.getMedinsSetlId()) && msgid.equals(record.getMedinsSetlId().trim())) {
                return record;
            }
        }
        return null;
    }
}
