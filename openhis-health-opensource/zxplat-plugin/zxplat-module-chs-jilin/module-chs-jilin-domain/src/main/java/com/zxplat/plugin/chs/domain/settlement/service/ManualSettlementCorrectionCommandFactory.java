/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.settlement.service;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.plugin.chs.domain.invoke.entity.YbInvokeLog;
import com.zxplat.plugin.chs.domain.outpatient.entity.YbClinicPreSettle;
import com.zxplat.plugin.chs.domain.outpatient.service.YbClinicPreSettleQueryService;
import com.zxplat.plugin.chs.domain.settlement.YbSettlementVoucherStatus;
import com.zxplat.plugin.chs.domain.settlement.command.SettlementCorrectionCommand;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.plugin.chs.domain.settlement.repository.YbSettlementCorrectionRepository;
import com.zxplat.plugin.chs.domain.settlement.support.ChsRequestPsnNoSupport;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 人工冲正：由调用日志组装 {@link SettlementCorrectionCommand}。
 */
@Service
@RequiredArgsConstructor
public class ManualSettlementCorrectionCommandFactory {

    private final YbSettlementRecordQueryService settlementRecordQueryService;
    private final YbClinicPreSettleQueryService clinicPreSettleQueryService;
    private final YbSettlementCorrectionRepository correctionRepository;

    /**
     * 将可冲正 invoke 日志转为 2601 命令；已冲正或参数不全时抛业务异常。
     *
     * @param invokeLog  原交易调用日志
     * @param operatorId 操作员
     * @param tenantId   租户
     */
    public SettlementCorrectionCommand buildFromInvokeLog(
        YbInvokeLog invokeLog, Long operatorId, Long tenantId) {
        if (invokeLog == null) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "调用日志不存在");
        }
        if (!ChsInfNo.isCorrectableInfno(invokeLog.getInfno())) {
            throw new BusinessException(
                ChsErrorCodes.CONTRACT_INVALID,
                "该交易不支持冲正：" + invokeLog.getInfno());
        }
        if (isEmpty(invokeLog.getMsgid())) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "原报文 msgid 为空，无法冲正");
        }
        String omsgid = invokeLog.getMsgid().trim();
        if (tenantId != null
            && correctionRepository.existsByOmsgidAndTenantIdAndIsDeletedFalse(omsgid, tenantId)) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "该报文已冲正，请勿重复操作");
        }
        if (isEmpty(invokeLog.getContractBusNo())) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "缺少契约号 contractBusNo");
        }

        YbSettlementRecord record = resolveSettlementRecord(invokeLog, tenantId);
        if (record != null && YbSettlementVoucherStatus.REVOKED.equals(record.getStatus())) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "关联结算回执已撤销，无需冲正");
        }

        String psnNo = resolvePsnNo(invokeLog, record, tenantId);
        if (isEmpty(psnNo)) {
            throw new BusinessException(
                ChsErrorCodes.CONTRACT_INVALID,
                "无法解析人员编号 psn_no，请核对原交易报文");
        }

        // 仅挂已解析到的有效回执；勿回落 invoke 上的孤儿 settlementRecordId
        //（失败 2207 / 已软删时 resolve 为空，否则 Op2601 会在出站前报「结算回执不存在」）
        Long settlementRecordId = record != null ? record.getId() : null;
        return new SettlementCorrectionCommand()
            .setSettlementRecordId(settlementRecordId)
            .setContractBusNo(invokeLog.getContractBusNo().trim())
            .setPsnNo(psnNo.trim())
            .setOmsgid(omsgid)
            .setOinfno(invokeLog.getInfno().trim())
            .setOperatorId(operatorId)
            .setTenantId(tenantId);
    }

    private YbSettlementRecord resolveSettlementRecord(YbInvokeLog invokeLog, Long tenantId) {
        if (invokeLog.getSettlementRecordId() != null && tenantId != null) {
            Optional<YbSettlementRecord> byId = settlementRecordQueryService.findOptionalByIdAndTenant(
                invokeLog.getSettlementRecordId(), tenantId);
            if (byId.isPresent()) {
                return byId.get();
            }
        }
        if (invokeLog.getPaymentDraftId() == null || tenantId == null || isEmpty(invokeLog.getMsgid())) {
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

    private String resolvePsnNo(YbInvokeLog invokeLog, YbSettlementRecord record, Long tenantId) {
        if (record != null && isNotEmpty(record.getPsnNo())) {
            return record.getPsnNo().trim();
        }
        String fromRequest = ChsRequestPsnNoSupport.extractPsnNo(invokeLog.getRequestJson());
        if (isNotEmpty(fromRequest)) {
            return fromRequest;
        }
        if (invokeLog.getPaymentDraftId() != null && tenantId != null) {
            Optional<YbClinicPreSettle> pre = clinicPreSettleQueryService.findOptionalLatestByPaymentDraftId(
                invokeLog.getPaymentDraftId(), tenantId);
            if (pre.isPresent() && isNotEmpty(pre.get().getPsnNo())) {
                return pre.get().getPsnNo().trim();
            }
        }
        return null;
    }
}
