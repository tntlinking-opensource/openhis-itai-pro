/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inpatient.invoker;

import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.plugin.chs.bridge.inpatient.assembler.InpatientSettleCommandAssembler;
import com.zxplat.plugin.chs.bridge.inpatient.support.Ip2305LocalCommitSupport;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsActivityPackageFeeExpandSupport;
import com.zxplat.plugin.chs.domain.inpatient.command.IpRevokeSettleCommand;
import com.zxplat.plugin.chs.domain.inpatient.result.IpRevokeSettleResult;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleContext;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientPreSettle;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientPreSettleDomainService;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientPreSettleQueryService;
import com.zxplat.plugin.chs.domain.settlement.support.ChargeItemIdsSupport;
import com.zxplat.plugin.chs.domain.settlement.YbSettlementVoucherStatus;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementRecordQueryService;
import com.zxplat.plugin.chs.domain.settlement.support.SetlinfoFieldSupport;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContext;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContextHolder;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContextSupport;
import com.zxplat.plugin.chs.gateway.client.InsuranceGatewayClient;
import com.zxplat.plugin.chs.gateway.client.InvokeContext;
import com.zxplat.plugin.chs.gateway.client.ResultBody;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.gateway.scheme.common.model.ChsSetlinfoOutput;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.model.Ip2305Input;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.parser.Ip2305OutputParser;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.assembler.IpInpatientSettleInputAssembler;
import com.zxplat.plugin.chs.bridge.outpatient.mapper.SetlinfoIntegrationMapper;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * 【2305】撤销住院正式结算 Invoker。
 *
 * <p>出站：{@link InsuranceGatewayClient}；副作用：读 yb_settlement_record、yb_inpatient_pre_settle，
 * 经 {@link Ip2305LocalCommitSupport} {@code REQUIRES_NEW} 写 yb_settlement_reversal /
 * yb_settlement_record / 预结算与费用上传 / 支付桥表，避免后续 2405 失败回滚造成单边。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Ip2305Invoker {

    private final InsuranceGatewayClient gatewayClient;
    private final YbSettlementRecordQueryService settlementRecordQueryService;
    private final YbInpatientPreSettleDomainService inpatientPreSettleDomainService;
    private final YbInpatientPreSettleQueryService inpatientPreSettleQueryService;
    private final ChsActivityPackageFeeExpandSupport activityPackageFeeExpandSupport;
    private final Ip2305LocalCommitSupport localCommitSupport;

    /**
     * 撤销住院正式结算并回写回执与预结算状态。
     *
     * @param command 含 settlementRecordId 或 paymentId/setlId、operatorId
     * @return 撤销结果（setlId、是否已撤销）
     */
    public IpRevokeSettleResult invoke(IpRevokeSettleCommand command) {
        Long tenantId = InpatientSettleCommandAssembler.resolveTenantId(command.getTenantId());
        YbSettlementRecord record = settlementRecordQueryService.requireOne(
            command.getSettlementRecordId(),
            command.getPaymentId(),
            command.getSetlId(),
            tenantId);
        if (YbSettlementVoucherStatus.REVOKED.equals(record.getStatus())) {
            // Pre：本地已撤销则幂等返回，供反结/召回重试
            return new IpRevokeSettleResult()
                .setSettlementRecordId(record.getId())
                .setSetlId(record.getSetlId())
                .setMdtrtId(record.getMdtrtId());
        }
        ChsInvokeLogContextHolder.set(new ChsInvokeLogContext()
            .setContractId(record.getContractId())
            .setEncounterId(record.getEncounterId())
            .setChrgBchno(record.getChrgBchno())
            .setPreSettleId(record.getPreSettleId())
            .setSettlementRecordId(record.getId())
            .setTenantId(tenantId));
        try {
            return doInvoke(command, record, tenantId);
        } finally {
            ChsInvokeLogContextHolder.clear();
        }
    }

    /**
     * 执行 2305 撤销住院正式结算并回写回执与预结算状态。
     *
     * @param command 撤销命令
     * @param record 结算回执实体
     * @param tenantId 租户 ID
     * @return 撤销结果（setlId、mdtrtId）
     */
    private IpRevokeSettleResult doInvoke(
            IpRevokeSettleCommand command,
            YbSettlementRecord record,
            Long tenantId) {
        YbInpatientPreSettle pre = resolvePreSettleForRevoke(record, command, tenantId);
        String contractBusNo = resolveContractBusNoForRevoke(record, pre, tenantId);
        IpSettleContext ctx;
        if (pre != null) {
            ctx = InpatientSettleCommandAssembler.rebuildContextFromPreSettle(pre);
        } else {
            ctx = InpatientSettleCommandAssembler.buildMinimalContext(record);
        }
        ctx.setContractBusNo(contractBusNo);
        InvokeContext invokeContext = InpatientSettleCommandAssembler.buildInvokeContext(ctx);

        Ip2305Input input2305 = IpInpatientSettleInputAssembler.assemble2305(
            record.getMdtrtId(), record.getSetlId(), record.getPsnNo());
        ResultBody body2305 = gatewayClient.invoke(
            contractBusNo, ChsInfNo.INPATIENT_SETTLE_REVOKE, input2305, invokeContext);
        ChsSetlinfoOutput revokeSetlinfo = Ip2305OutputParser.requireSetlinfo(body2305);
        String setldetailJson = SetlinfoFieldSupport.extractSetldetailJson(body2305.getOutput());

        // Pre：快照可能仍记父账单 id；上传行按子 id 唯一，先展开再进独立事务
        List<Long> feeUploadChargeItemIds = Collections.emptyList();
        Long preSettleId = null;
        if (pre != null) {
            preSettleId = pre.getId();
            feeUploadChargeItemIds = activityPackageFeeExpandSupport.expandToFeeUploadChargeItemIds(
                ChargeItemIdsSupport.parseIds(pre.getChargeItemIds()));
        }
        // Cmd：平台已撤 → 本地 REQUIRES_NEW 同态提交，防外层 2405 失败回滚成单边
        try {
            localCommitSupport.commitAfterPlatformSuccess(
                record.getId(),
                tenantId,
                SetlinfoIntegrationMapper.toPlatformFields(revokeSetlinfo),
                setldetailJson,
                command.getOperatorId(),
                ChsInvokeLogContextSupport.currentInvokeLogId(),
                preSettleId,
                feeUploadChargeItemIds);
        } catch (RuntimeException ex) {
            log.error(
                "2305 平台成功但本地同态落库失败，须运维核对；settlementRecordId={} setlId={}",
                record.getId(),
                record.getSetlId(),
                ex);
            throw ex;
        }
        // Asm：内存实体与独立事务对齐，供调用方读状态
        record.setStatus(YbSettlementVoucherStatus.REVOKED);

        return new IpRevokeSettleResult()
            .setSettlementRecordId(record.getId())
            .setSetlId(record.getSetlId())
            .setMdtrtId(record.getMdtrtId());
    }

    /**
     * 解析撤销结算关联的住院预结算快照。
     *
     * @param record 结算回执实体
     * @param command 撤销命令（可含 preSettleId）
     * @param tenantId 租户 ID
     * @return 预结算快照；未找到时返回 null
     */
    private YbInpatientPreSettle resolvePreSettleForRevoke(
            YbSettlementRecord record,
            IpRevokeSettleCommand command,
            Long tenantId) {
        if (command.getPreSettleId() != null) {
            return inpatientPreSettleDomainService.findOptionalByIdAndTenant(
                command.getPreSettleId(), tenantId).orElse(null);
        }
        if (record.getPreSettleId() != null) {
            return inpatientPreSettleDomainService.findOptionalByIdAndTenant(
                record.getPreSettleId(), tenantId).orElse(null);
        }
        if (record.getPaymentId() != null) {
            return inpatientPreSettleQueryService
                .findOptionalSettledByPaymentDraftId(record.getPaymentId(), tenantId)
                .orElse(null);
        }
        return null;
    }

    /**
     * 解析撤销结算所需的契约业务编号。
     *
     * @param record 结算回执实体
     * @param pre 关联的预结算快照（可为 null）
     * @param tenantId 租户 ID
     * @return contractBusNo
     */
    private String resolveContractBusNoForRevoke(
            YbSettlementRecord record,
            YbInpatientPreSettle pre,
            Long tenantId) {
        if (pre != null && isNotEmpty(pre.getContractBusNo())) {
            return pre.getContractBusNo().trim();
        }
        if (record.getPreSettleId() != null) {
            Optional<YbInpatientPreSettle> linked = inpatientPreSettleDomainService
                .findOptionalByIdAndTenant(record.getPreSettleId(), tenantId);
            if (linked.isPresent() && isNotEmpty(linked.get().getContractBusNo())) {
                return linked.get().getContractBusNo().trim();
            }
        }
        throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "无法解析 contractBusNo");
    }
}
