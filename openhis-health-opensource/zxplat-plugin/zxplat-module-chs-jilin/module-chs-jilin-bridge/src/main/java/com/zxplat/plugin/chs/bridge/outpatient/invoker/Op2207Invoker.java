/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.outpatient.invoker;

import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.plugin.chs.bridge.outpatient.mapper.SetlinfoIntegrationMapper;
import com.zxplat.plugin.chs.bridge.outpatient.assembler.OutpatientSettleCommandAssembler;
import com.zxplat.plugin.chs.domain.invoke.command.LinkYbInvokeLogSettlementCommand;
import com.zxplat.plugin.chs.domain.invoke.service.YbInvokeLogDomainService;
import com.zxplat.plugin.chs.domain.outpatient.command.OpConfirmSettleCommand;
import com.zxplat.plugin.chs.domain.outpatient.result.OpConfirmSettleResult;
import com.zxplat.plugin.chs.domain.outpatient.command.OpPreSettleCommand;
import com.zxplat.plugin.chs.domain.outpatient.entity.YbClinicPreSettle;
import com.zxplat.plugin.chs.domain.outpatient.service.YbClinicPreSettleDomainService;
import com.zxplat.plugin.chs.domain.outpatient.service.YbOutpatient2207ConfirmPersistService;
import com.zxplat.plugin.chs.domain.settlement.model.PlatformSetlinfoFields;
import com.zxplat.plugin.chs.domain.settlement.SettlementAmountValidator;
import com.zxplat.plugin.chs.domain.settlement.SettlementInvariantException;
import com.zxplat.plugin.chs.domain.settlement.command.SettlementCorrectionCommand;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.plugin.chs.domain.settlement.model.ChargeBatch;
import com.zxplat.plugin.chs.domain.settlement.model.SettlementAmounts;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementCorrectionDomainService;
import com.zxplat.plugin.chs.domain.settlement.support.SetlinfoFieldSupport;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContextHolder;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContextSupport;
import com.zxplat.plugin.chs.gateway.client.InsuranceGatewayClient;
import com.zxplat.plugin.chs.gateway.client.InvokeContext;
import com.zxplat.plugin.chs.gateway.client.ResultBody;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.gateway.scheme.common.model.ChsSetlinfoOutput;
import com.zxplat.plugin.chs.gateway.scheme.outpatient.model.Op2207Input;
import com.zxplat.plugin.chs.gateway.scheme.outpatient.model.Op2208Input;
import com.zxplat.plugin.chs.gateway.scheme.outpatient.assembler.Op2207InputAssembler;
import com.zxplat.plugin.chs.gateway.scheme.outpatient.assembler.Op2208InputAssembler;
import com.zxplat.plugin.chs.gateway.scheme.outpatient.parser.Op2207OutputParser;
import com.zxplat.plugin.chs.gateway.support.ChargeBatchInvokeLogSupport;
import com.zxplat.plugin.chs.gateway.support.ChsCurrentOperatorResolver;
import com.zxplat.plugin.chs.gateway.support.ChsPlatformResponseSupport;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 【2207】门诊医保正式结算 Invoker。
 *
 * <p>出站：{@link InsuranceGatewayClient}。平台成功后以独立事务落
 * {@code yb_settlement_record} 等；外层收银回滚时回执仍在，补偿可 2208。
 * 若独立落库失败，立即尝试平台 2208 防止单边扣款。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Op2207Invoker {

    private final InsuranceGatewayClient gatewayClient;
    private final YbClinicPreSettleDomainService clinicPreSettleDomainService;
    private final YbOutpatient2207ConfirmPersistService confirmPersistService;
    private final YbSettlementCorrectionDomainService settlementCorrectionDomainService;
    private final YbInvokeLogDomainService invokeLogDomainService;
    private final ChsCurrentOperatorResolver currentOperatorResolver;

    /**
     * 发起门诊医保正式结算并落库回执与基金分项。
     *
     * @param command 含 chrgBchno、paymentDraftId、operatorId 及可选金额校验字段
     * @return 正式结算结果（setlId、结算金额及回执 ID）
     */
    public OpConfirmSettleResult invoke(OpConfirmSettleCommand command) {
        if (command.getOperatorId() == null) {
            command.setOperatorId(currentOperatorResolver.requireOperatorId("AUTH_REQUIRED", "请先登录"));
        }
        if (command.getTenantId() == null) {
            command.setTenantId(TenantUtils.getCurrentTenantId());
        }
        Long tenantId = OutpatientSettleCommandAssembler.resolveTenantId(command.getTenantId());
        YbClinicPreSettle pre = clinicPreSettleDomainService.requireForConfirm(command, tenantId);
        ChargeBatch batch = ChargeBatch.fromClinicPreSettle(pre);
        ChsInvokeLogContextHolder.set(ChargeBatchInvokeLogSupport.contextFromBatch(batch, tenantId)
            .setContractId(pre.getContractId())
            .setEncounterId(pre.getEncounterId())
            .setPaymentDraftId(command.getPaymentDraftId()));
        try {
            return doInvoke(command, pre, batch, tenantId);
        } finally {
            ChsInvokeLogContextHolder.clear();
        }
    }

    /**
     * 执行 2207 门诊医保正式结算并落库回执与基金分项。
     *
     * @param command 正式结算命令
     * @param pre 预结算快照
     * @param batch 收费批次
     * @param tenantId 租户 ID
     * @return 正式结算结果
     */
    private OpConfirmSettleResult doInvoke(
            OpConfirmSettleCommand command,
            YbClinicPreSettle pre,
            ChargeBatch batch,
            Long tenantId) {
        if (!YbClinicPreSettle.STATUS_ACTIVE.equals(pre.getStatus())) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "预结算快照状态非法，请重新预结算");
        }
        PlatformSetlinfoFields setlinfo2206Fields = SetlinfoFieldSupport.build2206SetlinfoFor2207(pre);
        ChsSetlinfoOutput setlinfo2206 = SetlinfoIntegrationMapper.fromPlatformFields(setlinfo2206Fields);

        OpPreSettleCommand ctx = OutpatientSettleCommandAssembler.rebuildContextFromPreSettle(pre);
        OutpatientSettleCommandAssembler.requireContractConfig(ctx.getContractBusNo());
        InvokeContext invokeContext = OutpatientSettleCommandAssembler.buildInvokeContext(ctx);

        Op2207Input input2207 = Op2207InputAssembler.assemble(
            ctx,
            batch.mdtrtId().value(),
            batch.batchKey(),
            pre.getMedfeeSumamt(),
            setlinfo2206);
        ResultBody body2207 = gatewayClient.invoke(
            ctx.getContractBusNo(), ChsInfNo.OUTPATIENT_SETTLE, input2207, invokeContext);
        ChsSetlinfoOutput setlinfo2207 = Op2207OutputParser.requireSetlinfo(body2207);
        PlatformSetlinfoFields platformSetlinfo2207 = SetlinfoIntegrationMapper.toPlatformFields(setlinfo2207);
        String setldetailJson = SetlinfoFieldSupport.extractSetldetailJson(body2207.getOutput());
        validateSettlementAmounts(platformSetlinfo2207, pre);

        String msgid2207 = ChsInvokeLogContextSupport.currentMsgid();
        YbSettlementRecord record;
        try {
            // Pre：独立事务落回执，外层收银失败仍可自动/人工冲正
            record = confirmPersistService.persistConfirmedInNewTx(
                pre.getId(),
                platformSetlinfo2207,
                setldetailJson,
                command.getPaymentDraftId(),
                msgid2207,
                batch.batchKey(),
                tenantId);
        } catch (RuntimeException persistEx) {
            log.error(
                "2207 平台成功但本地落库失败，尝试紧急 2208 encounterId={} msgid={} setlId={}: {}",
                pre.getEncounterId(),
                msgid2207,
                platformSetlinfo2207 != null ? platformSetlinfo2207.getSetlId() : null,
                persistEx.getMessage());
            this.emergencyRevoke2208(ctx, platformSetlinfo2207, invokeContext, msgid2207, tenantId);
            throw persistEx;
        }
        invokeLogDomainService.linkSettlementRecord(new LinkYbInvokeLogSettlementCommand()
            .setInvokeLogId(ChsInvokeLogContextSupport.currentInvokeLogId())
            .setSettlementRecordId(record.getId()));
        ChsInvokeLogContextHolder.merge(logCtx -> logCtx.setSettlementRecordId(record.getId()));

        return new OpConfirmSettleResult()
            .setSettlementRecordId(record.getId())
            .setAccountId(record.getAccountId())
            .setSetlId(record.getSetlId())
            .setChrgBchno(batch.batchKey())
            .setMdtrtId(batch.mdtrtId().value())
            .setMedfeeSumamt(record.getMedfeeSumamt())
            .setFundPaySumamt(record.getFundPaySumamt())
            .setAcctPay(record.getAcctPay())
            .setPsnCashPay(record.getPsnCashPay());
    }

    /**
     * 本地耐久化失败时尽力撤销平台 2207，避免单边扣款；成功后落冲正标记，防止补偿再发 2601。
     */
    private void emergencyRevoke2208(
            OpPreSettleCommand ctx,
            PlatformSetlinfoFields setlinfo,
            InvokeContext invokeContext,
            String msgid2207,
            Long tenantId) {
        if (ctx == null || setlinfo == null) {
            return;
        }
        String setlId = setlinfo.getSetlId();
        String mdtrtId = setlinfo.getMdtrtId();
        String psnNo = setlinfo.getPsnNo();
        if (!isNotEmpty(setlId) || !isNotEmpty(mdtrtId) || !isNotEmpty(psnNo) || !isNotEmpty(ctx.getContractBusNo())) {
            log.error("紧急 2208 缺少 setlId/mdtrtId/psnNo/contractBusNo，无法自动回滚平台结算");
            return;
        }
        try {
            Op2208Input input2208 = Op2208InputAssembler.assemble(mdtrtId.trim(), setlId.trim(), psnNo.trim());
            ResultBody body2208 = gatewayClient.invoke(
                ctx.getContractBusNo().trim(),
                ChsInfNo.OUTPATIENT_SETTLE_REVOKE,
                input2208,
                invokeContext);
            ChsPlatformResponseSupport.requireSuccess(body2208, ChsInfNo.OUTPATIENT_SETTLE_REVOKE);
            log.warn("紧急 2208 已回滚平台结算 setlId={} mdtrtId={}", setlId, mdtrtId);
            markEmergencyRevokeAsCorrected(msgid2207, psnNo, tenantId);
        } catch (RuntimeException revokeEx) {
            log.error(
                "紧急 2208 失败，平台可能仍扣款 setlId={} mdtrtId={}: {}",
                setlId,
                mdtrtId,
                revokeEx.getMessage());
        }
    }

    /**
     * 紧急 2208 成功后独立事务写入 correction（omsgid=2207 msgid），供孤儿补偿幂等跳过。
     */
    private void markEmergencyRevokeAsCorrected(String msgid2207, String psnNo, Long tenantId) {
        if (!isNotEmpty(msgid2207) || !isNotEmpty(psnNo)) {
            return;
        }
        try {
            SettlementCorrectionCommand marker = new SettlementCorrectionCommand()
                .setOmsgid(msgid2207.trim())
                .setOinfno(ChsInfNo.OUTPATIENT_SETTLE)
                .setPsnNo(psnNo.trim())
                .setTenantId(tenantId)
                .setOperatorId(currentOperatorResolver.findOperatorIdOrNull());
            settlementCorrectionDomainService.persistLocalAfterPlatformSuccess(
                marker,
                ChsInvokeLogContextSupport.currentInvokeLogId(),
                tenantId);
        } catch (RuntimeException ex) {
            log.error("紧急 2208 冲正标记落库失败 omsgid={}: {}", msgid2207, ex.getMessage());
        }
    }

    /**
     * 校验平台结算金额与预结算快照的一致性。
     *
     * @param setlinfo 平台结算信息
     * @param pre 预结算快照
     */
    private static void validateSettlementAmounts(PlatformSetlinfoFields setlinfo, YbClinicPreSettle pre) {
        if (setlinfo == null) {
            return;
        }
        try {
            SettlementAmounts amounts = SettlementAmountValidator.fromPlatformFields(setlinfo);
            amounts.assertMedfeeBalanced();
            if (pre != null) {
                amounts.assert2207PassthroughFrom(pre);
            }
        } catch (SettlementInvariantException ex) {
            throw new BusinessException(ex.getErrorCode(), ex.getMessage());
        }
    }
}
