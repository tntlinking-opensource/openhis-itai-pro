/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.outpatient.invoker;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.plugin.chs.bridge.outpatient.mapper.SetlinfoIntegrationMapper;
import com.zxplat.plugin.chs.bridge.outpatient.assembler.OutpatientSettleCommandAssembler;
import com.zxplat.plugin.chs.bridge.outpatient.support.Op2208LocalCommitSupport;
import com.zxplat.plugin.chs.domain.invoke.entity.YbInvokeLog;
import com.zxplat.plugin.chs.domain.invoke.repository.YbInvokeLogRepository;
import com.zxplat.plugin.chs.domain.outpatient.command.OpPreSettleCommand;
import com.zxplat.plugin.chs.domain.outpatient.command.OpRevokeFeeDetailCommand;
import com.zxplat.plugin.chs.domain.outpatient.command.OpRevokeSettleCommand;
import com.zxplat.plugin.chs.domain.outpatient.result.OpRevokeSettleResult;
import com.zxplat.plugin.chs.domain.outpatient.entity.YbClinicPreSettle;
import com.zxplat.plugin.chs.domain.outpatient.service.YbClinicPreSettleDomainService;
import com.zxplat.plugin.chs.domain.outpatient.service.YbClinicPreSettleQueryService;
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
import com.zxplat.plugin.chs.gateway.scheme.outpatient.model.Op2208Input;
import com.zxplat.plugin.chs.gateway.scheme.outpatient.assembler.Op2208InputAssembler;
import com.zxplat.plugin.chs.gateway.scheme.outpatient.parser.Op2208OutputParser;
import com.zxplat.plugin.chs.gateway.support.ChsCurrentOperatorResolver;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 【2208】撤销门诊正式结算 Invoker。
 *
 * <p>出站：{@link InsuranceGatewayClient}；平台成功后经 {@link Op2208LocalCommitSupport}
 * {@code REQUIRES_NEW} 写 yb_settlement_reversal / 回执 REVOKED / 预结算与费用行 / 支付桥表，
 * 防外层收银回滚造成「中心已退、本地仍 CONFIRMED」单边。2208 成功后尽力 2205；2205 失败不回滚已退费。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class Op2208Invoker {

    private final InsuranceGatewayClient gatewayClient;
    private final YbSettlementRecordQueryService settlementRecordQueryService;
    private final YbClinicPreSettleDomainService clinicPreSettleDomainService;
    private final YbClinicPreSettleQueryService clinicPreSettleQueryService;
    private final Op2208LocalCommitSupport localCommitSupport;
    private final YbInvokeLogRepository invokeLogRepository;
    private final Op2205Invoker op2205Invoker;
    private final ChsCurrentOperatorResolver currentOperatorResolver;

    /**
     * 撤销门诊正式结算并回写回执与预结算状态。
     *
     * @param command 含 settlementRecordId 或 paymentId/setlId、operatorId
     * @return 撤销结果（setlId、是否已撤销）
     */
    public OpRevokeSettleResult invoke(OpRevokeSettleCommand command) {
        if (command.getOperatorId() == null) {
            command.setOperatorId(currentOperatorResolver.requireOperatorId("AUTH_REQUIRED", "请先登录"));
        }
        if (command.getTenantId() == null) {
            command.setTenantId(TenantUtils.getCurrentTenantId());
        }
        Long tenantId = OutpatientSettleCommandAssembler.resolveTenantId(command.getTenantId());
        // Pre：撤销允许命中已 REVOKED（requireOne 会拒已撤，导致幂等短路失效、退号误报「请勿重复」）
        YbSettlementRecord record = settlementRecordQueryService.requireOneAllowRevoked(
            command.getSettlementRecordId(),
            command.getPaymentId(),
            command.getSetlId(),
            tenantId);
        // 幂等：本地已 REVOKED（含上次 2208 已成功、后续 2202/退费失败后的重试）时直接成功，禁止再打平台。
        if (YbSettlementVoucherStatus.REVOKED.equals(record.getStatus())) {
            return new OpRevokeSettleResult()
                .setSettlementRecordId(record.getId())
                .setSetlId(record.getSetlId())
                .setMdtrtId(record.getMdtrtId());
        }
        // Pre：平台已 2208 成功但本地仍 CONFIRMED → 只补本地同态，禁止再打平台
        YbInvokeLog prior2208 = findSuccessful2208Log(record.getId(), tenantId);
        if (prior2208 != null) {
            log.warn(
                "检测到平台已成功 2208 而本地仍 CONFIRMED，补齐本地同态 settlementRecordId={} setlId={} invokeLogId={}",
                record.getId(),
                record.getSetlId(),
                prior2208.getId());
            YbClinicPreSettle pre = resolvePreSettleForRevoke(record, command, tenantId);
            Long preSettleId = pre != null ? pre.getId() : record.getPreSettleId();
            localCommitSupport.commitAfterPlatformSuccess(
                record.getId(),
                tenantId,
                null,
                null,
                command.getOperatorId(),
                prior2208.getId(),
                preSettleId,
                record.getChrgBchno());
            return new OpRevokeSettleResult()
                .setSettlementRecordId(record.getId())
                .setSetlId(record.getSetlId())
                .setMdtrtId(record.getMdtrtId());
        }
        ChsInvokeLogContextHolder.set(new ChsInvokeLogContext()
            .setContractId(record.getContractId())
            .setEncounterId(record.getEncounterId())
            .setChrgBchno(record.getChrgBchno())
            .setSettlementRecordId(record.getId())
            .setTenantId(tenantId));
        try {
            return doInvoke(command, record, tenantId);
        } finally {
            ChsInvokeLogContextHolder.clear();
        }
    }

    /**
     * 执行 2208 撤销门诊正式结算并回写回执与预结算状态。
     *
     * @param command 撤销命令
     * @param record 结算回执实体
     * @param tenantId 租户 ID
     * @return 撤销结果（setlId、mdtrtId）
     */
    private OpRevokeSettleResult doInvoke(
            OpRevokeSettleCommand command,
            YbSettlementRecord record,
            Long tenantId) {
        YbClinicPreSettle pre = resolvePreSettleForRevoke(record, command, tenantId);
        String contractBusNo = resolveContractBusNoForRevoke(record, pre, tenantId);
        OpPreSettleCommand ctx;
        if (pre != null) {
            ctx = OutpatientSettleCommandAssembler.rebuildContextFromPreSettle(pre);
        } else {
            ctx = OutpatientSettleCommandAssembler.buildMinimalContext(record);
        }
        ctx.setContractBusNo(contractBusNo);
        InvokeContext invokeContext = OutpatientSettleCommandAssembler.buildInvokeContext(ctx);

        Op2208Input input2208 = Op2208InputAssembler.assemble(
            record.getMdtrtId(), record.getSetlId(), record.getPsnNo());
        ResultBody body2208 = gatewayClient.invoke(
            contractBusNo, ChsInfNo.OUTPATIENT_SETTLE_REVOKE, input2208, invokeContext);
        ChsSetlinfoOutput revokeSetlinfo = Op2208OutputParser.requireSetlinfo(body2208);
        String setldetailJson = SetlinfoFieldSupport.extractSetldetailJson(body2208.getOutput());

        Long preSettleId = pre != null ? pre.getId() : record.getPreSettleId();
        // Cmd：平台已撤 → 本地 REQUIRES_NEW 同态提交，防外层收银/补偿回滚成单边
        try {
            localCommitSupport.commitAfterPlatformSuccess(
                record.getId(),
                tenantId,
                SetlinfoIntegrationMapper.toPlatformFields(revokeSetlinfo),
                setldetailJson,
                command.getOperatorId(),
                ChsInvokeLogContextSupport.currentInvokeLogId(),
                preSettleId,
                record.getChrgBchno());
        } catch (RuntimeException ex) {
            log.error(
                "2208 平台成功但本地同态落库失败，须运维核对；settlementRecordId={} setlId={}",
                record.getId(),
                record.getSetlId(),
                ex);
            throw ex;
        }
        // Asm：内存实体与独立事务对齐，供调用方读状态
        record.setStatus(YbSettlementVoucherStatus.REVOKED);

        // Pre：2208 只撤结算，平台费用明细常回落到未结态；尽力 2205，失败不挡已退费
        this.bestEffortRevokeFeeDetailsAfterSettleRevoke(
            record, ctx, contractBusNo, tenantId, command.getOperatorId());

        return new OpRevokeSettleResult()
            .setSettlementRecordId(record.getId())
            .setSetlId(record.getSetlId())
            .setMdtrtId(record.getMdtrtId());
    }

    /**
     * 查找该回执上已成功的 2208 调用日志（平台已退、本地可能仍 CONFIRMED）。
     *
     * @param settlementRecordId 结算回执 ID
     * @param tenantId           租户
     * @return 最近一条成功 2208；无则 null
     */
    private YbInvokeLog findSuccessful2208Log(Long settlementRecordId, Long tenantId) {
        if (settlementRecordId == null || tenantId == null) {
            return null;
        }
        List<YbInvokeLog> rows = invokeLogRepository
            .findAllBySettlementRecordIdAndTenantIdAndIsDeletedFalseOrderByCreatedAtDesc(
                settlementRecordId, tenantId);
        for (YbInvokeLog row : rows) {
            if (row == null || !ChsInfNo.OUTPATIENT_SETTLE_REVOKE.equals(row.getInfno())) {
                continue;
            }
            String code = row.getInfcode();
            if (code == null || code.isBlank() || "0".equals(code.trim())) {
                return row;
            }
        }
        return null;
    }

    /**
     * 2208 成功后尽力撤销同批次未结费用明细（2205）。
     *
     * <p>不抛错：个账/统筹已随 2208 退回，2205 仅清明细；失败由预结算前孤儿回收兜底。</p>
     *
     * @param record         已撤销的结算回执
     * @param ctx            预结算上下文（取参保地）
     * @param contractBusNo  契约 bus_no
     * @param tenantId       租户 ID
     * @param operatorId     操作人
     */
    private void bestEffortRevokeFeeDetailsAfterSettleRevoke(
        YbSettlementRecord record,
        OpPreSettleCommand ctx,
        String contractBusNo,
        Long tenantId,
        Long operatorId) {
        if (record == null
            || isEmpty(record.getChrgBchno())
            || isEmpty(record.getMdtrtId())
            || isEmpty(record.getPsnNo())
            || isEmpty(contractBusNo)) {
            return;
        }
        try {
            String insuplcAdmdvs = null;
            if (ctx != null && isNotEmpty(ctx.getInsuplcAdmdvs())) {
                insuplcAdmdvs = ctx.getInsuplcAdmdvs().trim();
            }
            op2205Invoker.invoke(new OpRevokeFeeDetailCommand()
                .setChrgBchno(record.getChrgBchno().trim())
                .setMdtrtId(record.getMdtrtId().trim())
                .setPsnNo(record.getPsnNo().trim())
                .setContractBusNo(contractBusNo.trim())
                .setInsuplcAdmdvs(insuplcAdmdvs)
                .setOperatorId(operatorId)
                .setTenantId(tenantId));
        } catch (RuntimeException ex) {
            log.warn(
                "2208后清理费用明细(2205)失败，不影响已退费；下次预结算将尝试回收 encounterId={} chrgBchno={}: {}",
                record.getEncounterId(),
                record.getChrgBchno(),
                ex.getMessage());
        }
    }

    /**
     * 解析撤销结算关联的门诊预结算快照。
     *
     * @param record 结算回执实体
     * @param command 撤销命令（可含 preSettleId）
     * @param tenantId 租户 ID
     * @return 预结算快照；未找到时返回 null
     */
    private YbClinicPreSettle resolvePreSettleForRevoke(
            YbSettlementRecord record,
            OpRevokeSettleCommand command,
            Long tenantId) {
        if (command.getPreSettleId() != null) {
            return clinicPreSettleDomainService.findById(command.getPreSettleId());
        }
        if (record.getPreSettleId() != null) {
            return clinicPreSettleDomainService.findById(record.getPreSettleId());
        }
        if (record.getPaymentId() != null) {
            return clinicPreSettleDomainService.findLatestByPaymentDraftId(record.getPaymentId(), tenantId);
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
            YbClinicPreSettle pre,
            Long tenantId) {
        if (pre != null && isNotEmpty(pre.getContractBusNo())) {
            return pre.getContractBusNo().trim();
        }
        if (record.getPreSettleId() != null) {
            return clinicPreSettleQueryService.findOptionalContractBusNoById(record.getPreSettleId())
                .filter(busNo -> isNotEmpty(busNo))
                .map(String::trim)
                .orElseThrow(() -> new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "无法解析 contractBusNo"));
        }
        throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "无法解析 contractBusNo");
    }
}
