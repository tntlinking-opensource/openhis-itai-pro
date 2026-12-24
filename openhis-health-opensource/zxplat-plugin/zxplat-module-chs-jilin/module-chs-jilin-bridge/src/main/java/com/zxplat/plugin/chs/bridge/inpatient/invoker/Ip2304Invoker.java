/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inpatient.invoker;


import com.zxplat.plugin.chs.bridge.inpatient.assembler.InpatientSettleCommandAssembler;
import com.zxplat.plugin.chs.bridge.inpatient.support.IpPlatformDischargeRevokeSupport;
import com.zxplat.plugin.chs.bridge.inpatient.support.IpPlatformMdtrtFailureSupport;
import com.zxplat.plugin.chs.bridge.inpatient.support.IpPlatformReadmitForSettleSupport;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsActivityPackageFeeExpandSupport;
import com.zxplat.plugin.chs.domain.inpatient.command.IpConfirmSettleCommand;
import com.zxplat.plugin.chs.domain.inpatient.result.IpConfirmSettleResult;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleContext;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientPreSettle;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadDomainService;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientPreSettleDomainService;
import com.zxplat.plugin.chs.domain.outpatient.entity.YbEncounterPlatformMap;
import com.zxplat.plugin.chs.domain.outpatient.service.YbEncounterPlatformMapQueryService;
import com.zxplat.plugin.chs.domain.share.enums.MedType;
import com.zxplat.plugin.chs.domain.settlement.support.ChargeItemIdsSupport;
import com.zxplat.plugin.chs.domain.invoke.command.LinkYbInvokeLogSettlementCommand;
import com.zxplat.plugin.chs.domain.invoke.service.YbInvokeLogDomainService;
import com.zxplat.plugin.chs.domain.settlement.model.PlatformSetlinfoFields;
import com.zxplat.plugin.chs.domain.settlement.SettlementAmountValidator;
import com.zxplat.plugin.chs.domain.settlement.SettlementInvariantException;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.plugin.chs.domain.settlement.model.ChargeBatch;
import com.zxplat.plugin.chs.domain.settlement.model.SettlementAmounts;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementFundDetailDomainService;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementRecordDomainService;
import com.zxplat.plugin.chs.domain.settlement.support.SetlinfoFieldSupport;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContextHolder;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContextSupport;
import com.zxplat.plugin.chs.gateway.client.InsuranceGatewayClient;
import com.zxplat.plugin.chs.gateway.client.InvokeContext;
import com.zxplat.plugin.chs.gateway.client.ResultBody;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.gateway.scheme.common.model.ChsSetlinfoOutput;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.model.Ip2304Input;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.parser.Ip2304OutputParser;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.assembler.IpInpatientSettleInputAssembler;
import com.zxplat.plugin.chs.gateway.support.ChargeBatchInvokeLogSupport;
import com.zxplat.plugin.chs.bridge.outpatient.mapper.SetlinfoIntegrationMapper;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 【2304】住院医保正式结算 Invoker。
 *
 * <p>出站：{@link InsuranceGatewayClient}；副作用：读 yb_inpatient_pre_settle，写 yb_settlement_record、yb_settlement_fund_detail、yb_inpatient_fee_upload、yb_inpatient_pre_settle、yb_invoke_log。
 * 出院全结：确认前经 {@link IpPlatformDischargeRevokeSupport#ensureDischargedForSettle} 先 2402 离院再 2304；
 * 若旧就诊无法恢复则 {@link IpPlatformReadmitForSettleSupport} 重新 2401，再 2402→2304；
 * <strong>2304 未成功出站前失败须 2405 回滚出院</strong>，禁止留下「平台已出院、院内未结」脏态。
 * 2402/2405 只用出院上下文，不装收费明细；2304 成功后不再补打 2402。</p>
 */
@Component
@RequiredArgsConstructor
public class Ip2304Invoker {

    private static final Logger log = LoggerFactory.getLogger(Ip2304Invoker.class);

    private final InsuranceGatewayClient gatewayClient;
    private final IpPlatformDischargeRevokeSupport platformDischargeRevokeSupport;
    private final IpPlatformReadmitForSettleSupport platformReadmitForSettleSupport;
    private final YbInpatientPreSettleDomainService inpatientPreSettleDomainService;
    private final YbEncounterPlatformMapQueryService encounterPlatformMapQueryService;
    private final YbSettlementRecordDomainService settlementRecordDomainService;
    private final YbSettlementFundDetailDomainService fundDetailDomainService;
    private final YbInpatientFeeUploadDomainService inpatientFeeUploadDomainService;
    private final ChsActivityPackageFeeExpandSupport activityPackageFeeExpandSupport;
    private final YbInvokeLogDomainService invokeLogDomainService;

    /**
     * 发起住院医保正式结算并落库回执与基金分项。
     *
     * @param command 含 chrgBchno、paymentDraftId、operatorId 及可选金额校验字段
     * @return 正式结算结果（setlId、结算金额及回执 ID）
     */
    public IpConfirmSettleResult invoke(IpConfirmSettleCommand command) {
        Long tenantId = InpatientSettleCommandAssembler.resolveTenantId(command.getTenantId());
        YbInpatientPreSettle pre = inpatientPreSettleDomainService.requireForConfirm(command, tenantId);
        ChargeBatch batch = ChargeBatch.fromInpatientPreSettle(pre);
        ChsInvokeLogContextHolder.set(ChargeBatchInvokeLogSupport.contextFromBatch(batch, tenantId)
            .setContractId(pre.getContractId())
            .setEncounterId(pre.getEncounterId())
            .setPaymentDraftId(command.getPaymentDraftId()));
        try {
            return doInvoke(command, pre);
        } finally {
            ChsInvokeLogContextHolder.clear();
        }
    }

    /**
     * 执行 2304 住院医保正式结算并落库回执与基金分项。
     *
     * @param command 正式结算命令
     * @param pre 预结算快照
     * @return 正式结算结果
     */
    private IpConfirmSettleResult doInvoke(
            IpConfirmSettleCommand command,
            YbInpatientPreSettle pre) {
        if (!YbInpatientPreSettle.STATUS_ACTIVE.equals(pre.getStatus())) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "预结算快照状态非法，请重新预结算");
        }
        // Pre：确认前刷新卡密（吉林 FMI 短时效）→ 覆盖快照后再组 2304
        if (StringUtils.isNotEmpty(command.getMdtrtCertNo())) {
            pre = inpatientPreSettleDomainService.refreshCredentialAndSave(
                pre, command.getMdtrtCertType(), command.getMdtrtCertNo());
        }

        // Pre：出院全结路径一旦 2402，2304 未成功出站前失败必须 2405 回滚
        boolean rollbackDischargeOnFail = false;
        try {
            this.preparePlatformVisitOrReadmit(command, pre);
            if (IpSettleContext.SETTLE_MODE_DISCHARGE_FULL.equals(pre.getSettleMode())) {
                rollbackDischargeOnFail = true;
            }

            String mdtrtId = pre.getMdtrtId();
            IpSettleContext ctx = InpatientSettleCommandAssembler.rebuildContextFromPreSettle(pre);
            ctx.setOperatorId(command.getOperatorId());
            InvokeContext invokeContext = InpatientSettleCommandAssembler.buildInvokeContext(ctx);

            PlatformSetlinfoFields setlinfo2303Fields = SetlinfoFieldSupport.build2303SetlinfoFor2304(pre);
            ChsSetlinfoOutput setlinfo2303 = SetlinfoIntegrationMapper.fromPlatformFields(setlinfo2303Fields);
            Ip2304Input input2304 = IpInpatientSettleInputAssembler.assemble2304(
                ctx, mdtrtId, pre.getMedfeeSumamt(), setlinfo2303);

            ResultBody body2304;
            try {
                // Cmd：首轮 2304 出站（解析 setlinfo 放在出站成功之后，避免「已结成功却因解析失败误 2405」）
                body2304 = gatewayClient.invoke(
                    ctx.getContractBusNo(), ChsInfNo.INPATIENT_SETTLE, input2304, invokeContext);
            } catch (RuntimeException firstEx) {
                if (isInHospitalBlockingSettle(firstEx)) {
                    // Pre：长春出院全结要求已离院；仍在院则补 2402 后再结
                    IpSettleContext fullCtx = platformReadmitForSettleSupport
                        .buildDischargeContextFromPre(pre, command.getOperatorId());
                    platformDischargeRevokeSupport.ensureDischargedForSettle(fullCtx, pre.getMdtrtId());
                    rollbackDischargeOnFail = true;
                    mdtrtId = pre.getMdtrtId();
                    ctx = InpatientSettleCommandAssembler.rebuildContextFromPreSettle(pre);
                    ctx.setOperatorId(command.getOperatorId());
                    invokeContext = InpatientSettleCommandAssembler.buildInvokeContext(ctx);
                    setlinfo2303Fields = SetlinfoFieldSupport.build2303SetlinfoFor2304(pre);
                    setlinfo2303 = SetlinfoIntegrationMapper.fromPlatformFields(setlinfo2303Fields);
                    input2304 = IpInpatientSettleInputAssembler.assemble2304(
                        ctx, mdtrtId, pre.getMedfeeSumamt(), setlinfo2303);
                    body2304 = gatewayClient.invoke(
                        ctx.getContractBusNo(), ChsInfNo.INPATIENT_SETTLE, input2304, invokeContext);
                } else if (isDischargedBlockingSettle(firstEx)) {
                    // Pre：就诊不可用/离院死锁 → 重新入院后立刻 2402，再 2304
                    platformReadmitForSettleSupport.readmitAndRefreshPreSettle(pre, command.getOperatorId());
                    IpSettleContext fullCtx = platformReadmitForSettleSupport
                        .buildDischargeContextFromPre(pre, command.getOperatorId());
                    platformDischargeRevokeSupport.ensureDischargedForSettle(fullCtx, pre.getMdtrtId());
                    rollbackDischargeOnFail = true;
                    mdtrtId = pre.getMdtrtId();
                    ctx = InpatientSettleCommandAssembler.rebuildContextFromPreSettle(pre);
                    ctx.setOperatorId(command.getOperatorId());
                    invokeContext = InpatientSettleCommandAssembler.buildInvokeContext(ctx);
                    setlinfo2303Fields = SetlinfoFieldSupport.build2303SetlinfoFor2304(pre);
                    setlinfo2303 = SetlinfoIntegrationMapper.fromPlatformFields(setlinfo2303Fields);
                    input2304 = IpInpatientSettleInputAssembler.assemble2304(
                        ctx, mdtrtId, pre.getMedfeeSumamt(), setlinfo2303);
                    body2304 = gatewayClient.invoke(
                        ctx.getContractBusNo(), ChsInfNo.INPATIENT_SETTLE, input2304, invokeContext);
                } else {
                    // Gate：卡串超时等 → 外层 catch 回滚出院
                    throw firstEx;
                }
            }
            // Pre：2304 HTTP 出站已成功 → 立即禁止 2405（解析/本地落库失败另案，绝不能撤已成结算）
            rollbackDischargeOnFail = false;

            ChsSetlinfoOutput setlinfo2304 = Ip2304OutputParser.requireSetlinfo(body2304);
            PlatformSetlinfoFields platformSetlinfo2304 = SetlinfoIntegrationMapper.toPlatformFields(setlinfo2304);
            String setldetailJson = SetlinfoFieldSupport.extractSetldetailJson(body2304.getOutput());
            validateSettlementAmounts(platformSetlinfo2304, pre);

            ChargeBatch batch = ChargeBatch.fromInpatientPreSettle(pre);
            String chrgBchno = batch.batchKey();
            String msgid2304 = ChsInvokeLogContextSupport.currentMsgid();
            YbSettlementRecord record = settlementRecordDomainService.saveInpatientConfirmed(
                pre, chrgBchno, platformSetlinfo2304, setldetailJson, command.getPaymentDraftId(), msgid2304);
            invokeLogDomainService.linkSettlementRecord(new LinkYbInvokeLogSettlementCommand()
                .setInvokeLogId(ChsInvokeLogContextSupport.currentInvokeLogId())
                .setSettlementRecordId(record.getId()));
            fundDetailDomainService.persistFromSetldetail(record.getId(), setldetailJson, record.getTenantId());
            // Pre：快照可能仍记父账单 id；上传行按子 id 唯一，先展开再标 SETTLED
            inpatientFeeUploadDomainService.markSettledByChargeItemIds(
                activityPackageFeeExpandSupport.expandToFeeUploadChargeItemIds(
                    ChargeItemIdsSupport.parseIds(pre.getChargeItemIds())),
                pre.getTenantId());
            ChsInvokeLogContextHolder.merge(logCtx -> {
                logCtx.setChrgBchno(chrgBchno);
                logCtx.setSettlementRecordId(record.getId());
            });
            pre.setSetlId(setlinfo2304.getSetlId());
            inpatientPreSettleDomainService.markSettledAndSave(pre);

            return new IpConfirmSettleResult()
                .setSettlementRecordId(record.getId())
                .setPreSettleId(pre.getId())
                .setSetlId(setlinfo2304.getSetlId())
                .setChrgBchno(chrgBchno)
                .setMdtrtId(mdtrtId)
                .setMedfeeSumamt(decimalOr(setlinfo2304.getMedfeeSumamt(), pre.getMedfeeSumamt()))
                .setFundPaySumamt(decimalOr(setlinfo2304.getFundPaySumamt(), pre.getFundPaySumamt()))
                .setAcctPay(decimalOr(setlinfo2304.getAcctPay(), pre.getAcctPay()))
                .setPsnCashPay(decimalOr(setlinfo2304.getPsnCashPay(), pre.getPsnCashPay()));
        } catch (RuntimeException ex) {
            // Cmd：2402 已办、2304 未成 → 2405 回到在院，避免脏半成功
            if (rollbackDischargeOnFail) {
                this.safeRollbackDischargeAfter2304Failure(pre, command.getOperatorId(), ex);
            }
            throw ex;
        }
    }

    /**
     * 2304 失败后尽力 2405 撤销出院；回滚失败只记日志，不掩盖原失败。
     *
     * @param pre        预结算快照
     * @param operatorId 操作人
     * @param settleEx   原 2304/确认失败
     */
    private void safeRollbackDischargeAfter2304Failure(
            YbInpatientPreSettle pre,
            Long operatorId,
            RuntimeException settleEx) {
        // Gate：无快照无法撤
        if (pre == null || StringUtils.isEmpty(pre.getMdtrtId())) {
            return;
        }
        try {
            IpSettleContext fullCtx = platformReadmitForSettleSupport
                .buildDischargeContextFromPre(pre, operatorId);
            // Cmd：2405 回到在院（平台本就在院则幂等忽略）
            platformDischargeRevokeSupport.revokeDischargeForSettle(fullCtx, pre.getMdtrtId());
            log.warn(
                "CHS 2304 failed after discharge, rolled back via 2405: encounterId={} mdtrtId={} cause={}",
                pre.getEncounterId(),
                pre.getMdtrtId(),
                settleEx.getMessage());
        } catch (RuntimeException rollbackEx) {
            log.error(
                "CHS 2304 failed and 2405 rollback also failed: encounterId={} mdtrtId={} settleMsg={} rollbackMsg={}",
                pre.getEncounterId(),
                pre.getMdtrtId(),
                settleEx.getMessage(),
                rollbackEx.getMessage(),
                rollbackEx);
            settleEx.addSuppressed(rollbackEx);
        }
    }

    /**
     * 出院全结确认前先 2402 离院；就诊失效时重新入院后再离院。
     *
     * <p>确认前先把预结算快照 mdtrt 对齐到本就诊现行 map，避免 keep 用旧号时
     * {@code revokeOtherInHospitalAdmissions} 误 2404 掉本单费用所在新号。</p>
     *
     * @param command 确认命令
     * @param pre     预结算快照（可能被刷新 mdtrt）
     */
    private void preparePlatformVisitOrReadmit(
            IpConfirmSettleCommand command,
            YbInpatientPreSettle pre) {
        // Pre：快照旧号 / map 新号不一致时先对齐 keep，再清其它在院+2402
        this.alignPreSettleMdtrtWithActiveMap(pre);
        IpSettleContext fullCtx = platformReadmitForSettleSupport
            .buildDischargeContextFromPre(pre, command.getOperatorId());
        try {
            platformDischargeRevokeSupport.ensureDischargedForSettle(fullCtx, pre.getMdtrtId());
        } catch (RuntimeException ex) {
            // Gate：非换号/死就诊类失败原样抛出
            if (!isReadmitHint(ex) && !IpPlatformMdtrtFailureSupport.isInvalidMdtrtOnPlatform(ex)) {
                throw ex;
            }
            platformReadmitForSettleSupport.readmitAndRefreshPreSettle(pre, command.getOperatorId());
            fullCtx = platformReadmitForSettleSupport
                .buildDischargeContextFromPre(pre, command.getOperatorId());
            platformDischargeRevokeSupport.ensureDischargedForSettle(fullCtx, pre.getMdtrtId());
        }
    }

    /**
     * 将 ACTIVE 预结算快照的 mdtrt 对齐到本就诊现行平台映射。
     *
     * @param pre 预结算快照（就地更新 mdtrt）
     */
    private void alignPreSettleMdtrtWithActiveMap(YbInpatientPreSettle pre) {
        // Gate：缺快照关键键则无法查 map
        if (pre == null || pre.getEncounterId() == null || pre.getContractId() == null) {
            return;
        }
        String medType = pre.getMedType();
        // Pre：快照未带 med_type 时按普通住院与 2401 map 键对齐
        if (StringUtils.isEmpty(medType)) {
            medType = MedType.GENERAL_HOSPITALIZATION.getCode();
        }
        Optional<YbEncounterPlatformMap> mappedOpt = encounterPlatformMapQueryService
            .findOptionalByEncounterContractMedType(
                pre.getEncounterId(), pre.getContractId(), medType.trim(), pre.getTenantId());
        // Pre：无活跃 map 则保持快照号，交由后续换号路径处理
        if (mappedOpt.isEmpty()) {
            return;
        }
        String mapMdtrtId = mappedOpt.get().getMdtrtId();
        // Gate：map 无号则无法对齐
        if (StringUtils.isEmpty(mapMdtrtId)) {
            return;
        }
        // Cmd：仅当快照与 map 不一致时写回，金额字段不动
        if (!mapMdtrtId.trim().equals(pre.getMdtrtId())) {
            inpatientPreSettleDomainService.alignMdtrtIdAndSave(pre, mapMdtrtId.trim());
        }
    }

    /**
     * 是否提示需要重新入院的业务异常。
     *
     * @param ex 异常
     * @return 命中时为 true
     */
    private static boolean isReadmitHint(RuntimeException ex) {
        String msg = ex.getMessage();
        if (msg == null || msg.isEmpty()) {
            return false;
        }
        return msg.contains("无法撤销本就诊出院")
            || msg.contains("自动撤销多余在院")
            || msg.contains("重新入院前无法撤销")
            || msg.contains("无法办理出院");
    }

    /**
     * 2304 是否因人员仍在院被平台拒绝（出院全结须先 2402）。
     *
     * @param ex 平台调用异常
     * @return 命中在院拦截文案时为 true
     */
    private static boolean isInHospitalBlockingSettle(RuntimeException ex) {
        String msg = ex.getMessage();
        if (msg == null || msg.isEmpty()) {
            return false;
        }
        if (msg.contains("该人员是在院状态")) {
            return true;
        }
        return msg.contains("是在院状态");
    }

    /**
     * 2304 是否因人员已离院且就诊不可结被平台拒绝。
     *
     * <p>注意：勿用笼统 {@code iptPsnSetlMgtBO_3021}——同错误码也会返回「在院状态」。</p>
     *
     * @param ex 平台调用异常
     * @return 命中离院拦截文案时为 true
     */
    private static boolean isDischargedBlockingSettle(RuntimeException ex) {
        String msg = ex.getMessage();
        if (msg == null || msg.isEmpty()) {
            return false;
        }
        if (msg.contains("该人员是离院状态")) {
            return true;
        }
        if (msg.contains("是离院状态")) {
            return true;
        }
        // Pre：仅「离院」语义，避免把「在院」3021 误判为离院后反复读入
        return msg.contains("离院状态") && !msg.contains("在院状态");
    }

    /**
     * 校验平台结算金额与预结算快照的一致性。
     *
     * @param setlinfo 平台结算信息
     * @param pre 预结算快照
     */
    private static void validateSettlementAmounts(PlatformSetlinfoFields setlinfo, YbInpatientPreSettle pre) {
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

    /**
     * 取非空金额，否则回退默认值。
     *
     * @param value 首选金额
     * @param fallback 回退金额
     * @return 非空金额
     */
    private static java.math.BigDecimal decimalOr(java.math.BigDecimal value, java.math.BigDecimal fallback) {
        if (value != null) {
            return value;
        }
        return fallback;
    }
}
