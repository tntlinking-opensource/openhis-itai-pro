/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inpatient.workflow;

import com.zxplat.plugin.chs.bridge.inpatient.assembler.InpatientSettleCommandAssembler;
import com.zxplat.plugin.chs.bridge.inpatient.invoker.Ip2301Invoker;
import com.zxplat.plugin.chs.bridge.inpatient.invoker.Ip2302Invoker;
import com.zxplat.plugin.chs.bridge.inpatient.invoker.Ip2303Invoker;
import com.zxplat.plugin.chs.bridge.inpatient.invoker.Ip2401Invoker;
import com.zxplat.plugin.chs.bridge.inpatient.support.IpMedfeeMismatchPlatformResyncSupport;
import com.zxplat.plugin.chs.bridge.inpatient.support.IpOrphanUploadedFeeRevokeSupport;
import com.zxplat.plugin.chs.bridge.inpatient.support.IpPlatformMdtrtFailureSupport;
import com.zxplat.plugin.chs.bridge.inpatient.support.IpPlatformReadmitForSettleSupport;
import com.zxplat.plugin.chs.domain.outpatient.entity.YbEncounterPlatformMap;
import com.zxplat.plugin.chs.domain.outpatient.service.YbEncounterPlatformMapQueryService;
import com.zxplat.plugin.chs.bridge.outpatient.mapper.SetlinfoIntegrationMapper;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsFeeDetailBatchSupport;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsFeeUploadNettingSupport;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsIp2301DuplicateRecoverySupport;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsMutualAidAcctFallbackSupport;
import com.zxplat.plugin.chs.domain.medicalinfo.access.Med5204QueryInvoker;
import com.zxplat.plugin.chs.domain.medicalinfo.command.QueryFee5204Command;
import com.zxplat.plugin.chs.domain.medicalinfo.result.MedicalInfoQueryResult;
import com.zxplat.plugin.chs.domain.share.enums.AcctUsedFlag;
import com.zxplat.plugin.chs.domain.share.enums.MedType;
import com.zxplat.plugin.chs.domain.share.support.AcctUsedFlagPolicy;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleChargeLine;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleContext;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientFeeUpload;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientPreSettle;
import com.zxplat.plugin.chs.domain.inpatient.result.IpFeeLineCutResult;
import com.zxplat.plugin.chs.domain.inpatient.result.IpFeeUploadBatchResult;
import com.zxplat.plugin.chs.domain.inpatient.result.IpPreSettleResult;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadDomainService;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadQueryService;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientPreSettleDomainService;
import com.zxplat.plugin.chs.domain.settlement.model.ChargeBatch;
import com.zxplat.plugin.chs.domain.settlement.model.PlatformSetlinfoFields;
import com.zxplat.plugin.chs.domain.settlement.support.ChargeItemIdsSupport;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.gateway.client.InvokeContext;
import com.zxplat.plugin.chs.gateway.client.ResultBody;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContext;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContextHolder;
import com.zxplat.plugin.chs.gateway.scheme.common.model.ChsSetlinfoOutput;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.assembler.IpInpatientSettleInputAssembler;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.model.Ip2301Input;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.model.Ip2303Input;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.parser.Ip2303OutputParser;
import com.zxplat.plugin.chs.gateway.scheme.inpatient.parser.IpFeeUploadResultIndexer;
import com.zxplat.plugin.chs.gateway.support.ChargeBatchInvokeLogSupport;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 【2401→2301→2303】住院医保预结算编排（吉林产品能力）。
 *
 * <p><strong>底线</strong>：院内待结账单（与护士站查费同源）是唯一费用真源；
 * {@code yb_inpatient_fee_upload} 只是上传缓存。结果标准：<strong>必须准、必须过</strong>。</p>
 *
 * <p><strong>清平台策略</strong>：本地尚无 UPLOADED → 跳过 2302 直接 2301；
 * 已有 UPLOADED 且与账单（流水+金额）指纹一致 → 跳过清理只补待传；
 * 指纹不一致 → <strong>差量 2302</strong>（只撤多余/变价流水）再补 2301，避免长住院全量重传；
 * 仅 2303 明细≠医疗费强制对齐时才 2302(0000) 全撤重传。平台脏明细由对账兜底，不得以空撤文案挡首传。</p>
 *
 * <p><strong>共济兜底</strong>：2303 若报 {@code iptPsnSetlMgtBO_3305} 共济账户查询失败，
 * 关 {@code acct_used_flag} 再试一次（见 {@link ChsMutualAidAcctFallbackSupport}）。</p>
 *
 * <p>推荐调用序：{@link #uploadPendingFeeBatch} 分批 2301 → {@link #invoke} 做 2303。
 * 出站由 {@link Ip2401Invoker}、{@link Ip2301Invoker}、{@link Ip2303Invoker} 完成；
 * 落库短事务见 fee_upload / pre_settle DomainService 的 {@code REQUIRES_NEW}。</p>
 *
 * <p><strong>死就诊换号</strong>：2303 对齐环换号后必须把最终 {@code mdtrt_id} 写入预结算快照；
 * 人员号与现行 map 不一致时拒绝预结算（防串卡）。</p>
 */
@Component
@RequiredArgsConstructor
public class IpInpatientPreSettleOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(IpInpatientPreSettleOrchestrator.class);

    private final Ip2401Invoker ip2401Invoker;
    private final Ip2301Invoker ip2301Invoker;
    private final Ip2302Invoker ip2302Invoker;
    private final Ip2303Invoker ip2303Invoker;
    private final IpPlatformReadmitForSettleSupport platformReadmitForSettleSupport;
    private final IpOrphanUploadedFeeRevokeSupport orphanUploadedFeeRevokeSupport;
    private final IpMedfeeMismatchPlatformResyncSupport medfeeMismatchPlatformResyncSupport;
    private final ChsMutualAidAcctFallbackSupport mutualAidAcctFallbackSupport;
    private final YbInpatientFeeUploadQueryService feeUploadQueryService;
    private final YbInpatientFeeUploadDomainService inpatientFeeUploadDomainService;
    private final YbInpatientPreSettleDomainService inpatientPreSettleDomainService;
    private final YbEncounterPlatformMapQueryService encounterPlatformMapQueryService;
    /** 2301 撞重复后用 5204 拉平台已有流水，避免二分打满。 */
    private final Med5204QueryInvoker med5204QueryInvoker;
    /** 预结算回执后反推正式结算 {@code acct_used_flag}。 */
    private final AcctUsedFlagPolicy acctUsedFlagPolicy;

    /**
     * 单笔住院医保预结算：对齐平台费用后出站 2303。
     *
     * <p>大额待传仍应先走 {@link #uploadPendingFeeBatch}；本方法在 2303 明细≠医疗费时
     * 会按院内账单全撤重传直至对账通过（熔断见 {@link ChsFeeDetailBatchSupport#IP_MEDFEE_ALIGN_MAX_ROUNDS}）。</p>
     *
     * @param context 已 enrich 的住院结算上下文
     * @return 预结算快照结果
     */
    public IpPreSettleResult invoke(IpSettleContext context) {
        InpatientSettleCommandAssembler.validatePreSettleContext(context);
        Long tenantId = InpatientSettleCommandAssembler.resolveTenantId(context.getTenantId());
        ChsInvokeLogContextHolder.set(new ChsInvokeLogContext()
            .setContractId(context.getContractId())
            .setEncounterId(context.getEncounterId())
            .setPaymentDraftId(context.getPaymentDraftId())
            .setTenantId(tenantId));
        try {
            return doInvoke(context, tenantId);
        } finally {
            ChsInvokeLogContextHolder.clear();
        }
    }

    /**
     * 上传一批待传住院费用明细（2301，最多 {@link ChsFeeDetailBatchSupport#PLATFORM_MAX_FEEDTAIL_ROWS} 行）。
     *
     * <p>首批（{@code preferredMdtrtId} 空）：解析/注册 mdtrt；本地无 UPLOADED 或指纹一致则跳过全清只传/补传，
     * 指纹不一致才 2302(0000) 全清后再传。后续批带上批 mdtrt，只传剩余行。</p>
     *
     * @param context           已 enrich 的结算上下文
     * @param preferredMdtrtId  上批返回的 mdtrtId；空表示本会话首批
     * @return 本批进度
     */
    public IpFeeUploadBatchResult uploadPendingFeeBatch(IpSettleContext context, String preferredMdtrtId) {
        InpatientSettleCommandAssembler.validatePreSettleContext(context);
        Long tenantId = InpatientSettleCommandAssembler.resolveTenantId(context.getTenantId());
        ChsInvokeLogContextHolder.set(new ChsInvokeLogContext()
            .setContractId(context.getContractId())
            .setEncounterId(context.getEncounterId())
            .setPaymentDraftId(context.getPaymentDraftId())
            .setTenantId(tenantId));
        try {
            InpatientSettleCommandAssembler.requireContractConfig(context.getContractBusNo());
            InvokeContext invokeContext = InpatientSettleCommandAssembler.buildInvokeContext(context);
            // Pre：无上批就诊号 → 本会话首批，须解析/注册 mdtrt，并按指纹决定差量撤或跳过
            boolean firstBatchOfSession = StringUtils.isEmpty(preferredMdtrtId);
            String mdtrtId;
            if (firstBatchOfSession) {
                mdtrtId = ip2401Invoker.resolveOrRegister(
                    context.getContractBusNo(), context, invokeContext, tenantId);
                List<YbInpatientFeeUpload> uploadedRows =
                    feeUploadQueryService.listUploadedByEncounter(context.getEncounterId(), tenantId);
                // Cmd：指纹一致跳过；不一致则差量 2302（force=false；全撤时内部升级 0000）
                boolean revokedThisRound = this.syncPlatformFeesToBill(
                    context, mdtrtId, invokeContext, tenantId, uploadedRows, false);
                // Pre：本拍刚撤过则禁 5204 仅凭流水标已传（金额可能已变，平台或仍残旧额）
                if (!revokedThisRound) {
                    this.alignPendingUploadLinesVia5204(context, mdtrtId, tenantId);
                }
            } else {
                mdtrtId = preferredMdtrtId.trim();
            }
            return this.uploadOnePendingFeeBatch(context, mdtrtId, invokeContext, tenantId);
        } finally {
            ChsInvokeLogContextHolder.clear();
        }
    }

    /**
     * 执行住院医保预结算：按院内账单对齐平台费用后 2303。
     *
     * <p>未分批且待传超过单批上限时直接拒绝，迫使走短请求分批上传。
     * 2303 明细≠医疗费时按账单全撤重传直至通过对账（熔断轮次见常量）。</p>
     *
     * @param context  住院结算上下文
     * @param tenantId 租户 ID
     * @return 预结算结果
     */
    private IpPreSettleResult doInvoke(IpSettleContext context, Long tenantId) {
        // Pre：同就诊历史 ACTIVE 一律取消，避免叠多条试算读到陈旧统筹/现金
        inpatientPreSettleDomainService.cancelActivePreSettlesForEncounter(
            context.getEncounterId(), tenantId);
        InpatientSettleCommandAssembler.requireContractConfig(context.getContractBusNo());
        // Gate：读卡人员号须与本就诊现行 map 一致，防止串用他人医保身份触发死就诊换号风暴
        this.assertPsnMatchesActivePlatformMap(context, tenantId);
        InvokeContext invokeContext = InpatientSettleCommandAssembler.buildInvokeContext(context);
        String mdtrtId = ip2401Invoker.resolveOrRegister(
            context.getContractBusNo(), context, invokeContext, tenantId);
        BigDecimal medfeeSumamt = context.getMedfeeSumamt();
        // Pre：本请求一次拉 UPLOADED，供「未分批硬扛」门禁
        List<YbInpatientFeeUpload> uploadedRows =
            feeUploadQueryService.listUploadedByEncounter(context.getEncounterId(), tenantId);
        Set<String> uploadedFeedetlSns = this.toFeedetlSnSet(uploadedRows);
        // Pre：尚无任何已上传流水 → 本请求可能承载「清平台+首传」；超单批则禁止占线程硬扛
        this.assertPendingFitsSingleRequestOrAlreadyUploaded(context, uploadedFeedetlSns);
        // Cmd：指纹一致则跳过只补待传；不一致则差量撤后再由上传/2303 对齐环补传
        this.syncPlatformFeesToBill(
            context, mdtrtId, invokeContext, tenantId, uploadedRows, false);
        // Cmd：2303 对齐；死就诊换号后必须带回最终 mdtrt，禁止外层仍用旧号落预结算
        Aligned2303Outcome aligned2303 = this.invoke2303AlignedToBill(
            context, mdtrtId, invokeContext, tenantId, medfeeSumamt);
        mdtrtId = aligned2303.mdtrtId();
        ResultBody body2303 = aligned2303.body();
        ChsSetlinfoOutput setlinfo = Ip2303OutputParser.requireSetlinfo(body2303);
        PlatformSetlinfoFields platformSetlinfo = SetlinfoIntegrationMapper.toPlatformFields(setlinfo);
        // Cmd：按预结算回执反推正式结算 acct_used_flag，并写回上下文供落库
        this.refineAcctUsedFlagAfterPreSettle(context, platformSetlinfo);

        YbInpatientPreSettle row = inpatientPreSettleDomainService.saveActiveFrom2303(
            context, mdtrtId, platformSetlinfo, toChargeItemIdsJson(context), tenantId);
        ChargeBatchInvokeLogSupport.mergeBatch(ChargeBatch.fromInpatientPreSettle(row));

        IpPreSettleResult result = new IpPreSettleResult()
            .setPreSettleId(row.getId())
            .setMdtrtId(mdtrtId)
            .setSettleMode(context.getSettleMode())
            .setMidSetlFlag(row.getMidSetlFlag())
            .setMedfeeSumamt(decimalOr(setlinfo.getMedfeeSumamt(), medfeeSumamt))
            .setFundPaySumamt(decimalOr(setlinfo.getFundPaySumamt(), BigDecimal.ZERO))
            .setAcctPay(decimalOr(setlinfo.getAcctPay(), BigDecimal.ZERO))
            // Asm：共济/试算后余额只读透传，供预结弹窗与「支付」区分
            .setAcctMulaidPay(setlinfo.getAcctMulaidPay())
            .setBalc(setlinfo.getBalc())
            .setPsnCashPay(decimalOr(setlinfo.getPsnCashPay(), medfeeSumamt))
            .setActPayDedc(setlinfo.getActPayDedc())
            .setCvlservFlag(setlinfo.getCvlservFlag())
            .setCvlservPay(setlinfo.getCvlservPay())
            .setHifpPay(setlinfo.getHifpPay())
            .setOthPay(setlinfo.getOthPay())
            // Asm：2303 setlinfo 基金分项/政策口径只读透传，供住院结算报销详情；不参与本地应收重算
            .setHifesPay(setlinfo.getHifesPay())
            .setHifmiPay(setlinfo.getHifmiPay())
            .setHifobPay(setlinfo.getHifobPay())
            .setMafPay(setlinfo.getMafPay())
            .setHifdmPay(setlinfo.getHifdmPay())
            .setFulamtOwnpayAmt(setlinfo.getFulamtOwnpayAmt())
            .setPreselfpayAmt(setlinfo.getPreselfpayAmt())
            .setInscpScpAmt(setlinfo.getInscpScpAmt())
            .setOverlmtSelfpay(setlinfo.getOverlmtSelfpay())
            .setPsnPartAmt(setlinfo.getPsnPartAmt())
            .setHospPartAmt(setlinfo.getHospPartAmt());
        // Asm：基金为 0 时跳过分割查库；有基金仅拉本批 chargeItemIds，禁止就诊全量
        result.setFeeLineCuts(this.resolveFeeLineCutsForEstimate(result, context, tenantId));
        return result;
    }

    /**
     * 解析预结算行分割：无基金则空列表；有基金按本批收费项批量查 UPLOADED 分割。
     *
     * @param result   已填 2303 金额的预结算结果
     * @param context  住院结算上下文
     * @param tenantId 租户 ID
     * @return 本批行分割；无基金或无明细时为空列表
     */
    private List<IpFeeLineCutResult> resolveFeeLineCutsForEstimate(
        IpPreSettleResult result, IpSettleContext context, Long tenantId) {
        BigDecimal fund = result.getFundPaySumamt();
        if (fund == null || fund.compareTo(BigDecimal.ZERO) <= 0) {
            return List.of();
        }
        List<Long> chargeItemIds = this.collectChargeItemIds(context);
        if (chargeItemIds.isEmpty()) {
            return List.of();
        }
        return inpatientFeeUploadDomainService.listFeeLineCutsByChargeItemIds(chargeItemIds, tenantId);
    }

    /**
     * 收集本批收费项主键（与快照 charge_item_ids 同口径）。
     *
     * @param context 住院结算上下文
     * @return 本批 chargeItemId；无明细为空列表
     */
    private List<Long> collectChargeItemIds(IpSettleContext context) {
        if (context.getChargeLines() == null || context.getChargeLines().isEmpty()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>(context.getChargeLines().size());
        for (IpSettleChargeLine line : context.getChargeLines()) {
            if (line == null || line.getChargeItemId() == null) {
                continue;
            }
            ids.add(line.getChargeItemId());
        }
        return ids;
    }

    /**
     * 出站 2303；共济个账查询失败时关个账重试一次。
     *
     * @param context       结算上下文（成功关个账重试后会写回 {@code acctUsedFlag=0}）
     * @param mdtrtId       平台就诊号
     * @param medfeeSumamt  院内医疗费总额
     * @param invokeContext 出站上下文
     * @return 成功的 2303 报文
     */
    private ResultBody invoke2303WithMutualAidFallback(
            IpSettleContext context,
            String mdtrtId,
            BigDecimal medfeeSumamt,
            InvokeContext invokeContext) {
        Ip2303Input input2303 = IpInpatientSettleInputAssembler.assemble2303(
            context, mdtrtId, medfeeSumamt);
        try {
            return ip2303Invoker.invoke(context.getContractBusNo(), input2303, invokeContext);
        } catch (RuntimeException firstEx) {
            // Gate：非共济个账失败或本已关个账 → 原样抛给外层对账/死就诊处理
            if (!mutualAidAcctFallbackSupport.shouldRetryWithoutAcct(
                    context.getAcctUsedFlag(), firstEx)) {
                throw firstEx;
            }
            // Cmd：关个账后重装 2303，避开平台共济余额查询
            context.setAcctUsedFlag(AcctUsedFlag.NO.getCode());
            log.warn(
                "CHS ip 2303 mutual-aid acct fail → retry acct_used_flag=0: encounterId={} msg={}",
                context.getEncounterId(),
                firstEx.getMessage());
            Ip2303Input retryInput = IpInpatientSettleInputAssembler.assemble2303(
                context, mdtrtId, medfeeSumamt);
            return ip2303Invoker.invoke(context.getContractBusNo(), retryInput, invokeContext);
        }
    }

    /**
     * 出站 2303；明细≠医疗费或死就诊时按院内账单对齐后继续，直到对账通过或熔断。
     *
     * <p>死就诊换号后 {@code currentMdtrtId} 会被改写；返回值必须携带最终号，
     * 供 {@code saveActiveFrom2303} 落库，禁止外层继续使用换号前旧号。</p>
     *
     * @param context       结算上下文
     * @param mdtrtId       当前平台就诊号（死就诊换号后可能被改写）
     * @param invokeContext 出站上下文
     * @param tenantId      租户
     * @param medfeeSumamt  院内医疗费总额（真源）
     * @return 成功的 2303 报文 + 最终平台就诊号
     */
    private Aligned2303Outcome invoke2303AlignedToBill(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            Long tenantId,
            BigDecimal medfeeSumamt) {
        String currentMdtrtId = mdtrtId;
        int alignRound = 0;
        while (true) {
            try {
                // Pre：清扫院内已删/非待结但仍 UPLOADED 的孤儿
                orphanUploadedFeeRevokeSupport.revokeOrphansBeforePreSettle(
                    context, currentMdtrtId, invokeContext, tenantId);
                // Pre：按当前账单补传仍待传行（含全清后的全量重传）
                uploadFeeDetailsIfNeeded(context, currentMdtrtId, invokeContext, tenantId);
                ResultBody body2303 = this.invoke2303WithMutualAidFallback(
                    context, currentMdtrtId, medfeeSumamt, invokeContext);
                // Asm：带回最终 mdtrt，确保预结算快照与 2303/费用上传同号
                return new Aligned2303Outcome(body2303, currentMdtrtId);
            } catch (RuntimeException ex) {
                // Gate：死就诊 → 换号后按新就诊号继续对齐，不占用明细对账轮次
                if (IpPlatformMdtrtFailureSupport.isInvalidMdtrtOnPlatform(ex)) {
                    try {
                        currentMdtrtId = platformReadmitForSettleSupport.readmitAndReupload(
                            context, tenantId);
                    } catch (RuntimeException readmitEx) {
                        // Asm：换号失败文案优先用 readmit 原因
                        String readmitCause = readmitEx.getMessage();
                        if (readmitCause == null) {
                            readmitCause = ex.getMessage();
                        }
                        throw new BusinessException(
                            ChsErrorCodes.PLATFORM_FAILED,
                            "【死就诊】本地平台就诊号已失效且自动换号失败；请打开「平台在院对齐」软删死映射后重试预结算。原因："
                                + readmitCause,
                            readmitEx);
                    }
                    continue;
                }
                // Gate：非明细/医疗费对账类 → 原样抛出（真正意外）
                if (!medfeeMismatchPlatformResyncSupport.isMedfeeSumMismatch(ex)) {
                    throw ex;
                }
                alignRound++;
                // Gate：平台持续抖动 → 熔断，避免无限占线程
                if (alignRound > ChsFeeDetailBatchSupport.IP_MEDFEE_ALIGN_MAX_ROUNDS) {
                    throw new BusinessException(
                        ChsErrorCodes.PLATFORM_FAILED,
                        "住院预结算费用明细与医疗费总额连续 "
                            + ChsFeeDetailBatchSupport.IP_MEDFEE_ALIGN_MAX_ROUNDS
                            + " 轮仍无法按院内账单对齐平台；请检查医保平台后重试。原因："
                            + ex.getMessage(),
                        ex);
                }
                log.warn(
                    "CHS ip 2303 medfee mismatch → full resync from bill: encounterId={} round={} msg={}",
                    context.getEncounterId(),
                    alignRound,
                    ex.getMessage());
                // Cmd：对账失败 → 强制全清，不信任指纹
                List<YbInpatientFeeUpload> latestUploaded =
                    feeUploadQueryService.listUploadedByEncounter(context.getEncounterId(), tenantId);
                this.syncPlatformFeesToBill(
                    context, currentMdtrtId, invokeContext, tenantId, latestUploaded, true);
            }
        }
    }

    /**
     * 把平台费用明细对齐到当前院内待结账单。
     *
     * <p>{@code forceFullResync=true}：一律 2302(0000)+本地 REVOKED（2303 对账失败兜底，正确性优先）。
     * 否则：本地尚无 UPLOADED 时<strong>不</strong>预清；指纹一致跳过；不一致则差量 2302
     * （若须撤覆盖全部已传则内部升级为 0000 全清）。平台幽灵明细仍靠 2303 强制全清兜底，
     * <strong>不以性能优化绕过对账失败路径</strong>。</p>
     *
     * @param context         结算上下文
     * @param mdtrtId         平台就诊号
     * @param invokeContext   出站上下文
     * @param tenantId        租户
     * @param uploadedRows    预加载 UPLOADED；可空
     * @param forceFullResync 为 true 时无视指纹强制全清
     * @return true 本拍发生过撤费（差量或全清），调用方应跳过紧随其后的 5204「仅凭流水标已传」
     */
    private boolean syncPlatformFeesToBill(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            Long tenantId,
            List<YbInpatientFeeUpload> uploadedRows,
            boolean forceFullResync) {
        // Gate：缺关键上下文无法对账/清平台
        if (context == null || context.getEncounterId() == null || tenantId == null) {
            return false;
        }
        // Pre：强制对齐（2303 对账失败）→ 直接全清
        if (forceFullResync) {
            log.info(
                "CHS ip fee upload full resync from bill: encounterId={} force=true settleMode={}",
                context.getEncounterId(),
                context.getSettleMode());
            medfeeMismatchPlatformResyncSupport.wipePlatformFeesAndRevokeLocalUploaded(
                context, mdtrtId, invokeContext, tenantId);
            return true;
        }
        // Pre：指纹一致 → 跳过清理，只补待传（性能）
        boolean mismatch = this.isBillFingerprintMismatchWithLocalUploaded(context, uploadedRows);
        if (!mismatch) {
            log.info(
                "CHS ip fee upload skip wipe: bill fingerprint matches local UPLOADED, encounterId={}",
                context.getEncounterId());
            return false;
        }
        // Cmd：指纹不一致 → 差量撤多余/变价流水（全撤场景内部升级 0000）
        log.info(
            "CHS ip fee upload diff resync from bill: encounterId={} force=false settleMode={}",
            context.getEncounterId(),
            context.getSettleMode());
        int revoked = medfeeMismatchPlatformResyncSupport.diffRevokeFeesNotMatchingBill(
            context, mdtrtId, invokeContext, tenantId, uploadedRows);
        return revoked > 0;
    }

    /**
     * 判断本地 {@code UPLOADED} 是否与当前待结账单指纹不一致。
     *
     * <p>不一致：已传流水不在当前账单；同流水金额不等。
     * 本地尚无已传 → 视为一致（跳过 2302(0000) 空撤，直接 2301）；
     * 账单多出的待传行不算不一致（增量 2301）。平台比本地更脏时由 2303 对账后强制全清兜底。</p>
     *
     * @param context      结算上下文
     * @param uploadedRows 预加载 UPLOADED；可空
     * @return true 须清平台；false 可增量/可首传
     */
    private boolean isBillFingerprintMismatchWithLocalUploaded(
            IpSettleContext context,
            List<YbInpatientFeeUpload> uploadedRows) {
        // Gate：本地尚无已传 → 不预打 0000 空撤（空就诊曾挡死首传）；脏平台靠 2303 强制全清
        if (uploadedRows == null || uploadedRows.isEmpty()) {
            return false;
        }
        // Pre：当前账单 feedetl_sn → 明细金额
        Map<String, BigDecimal> billAmtByFeedetl = this.mapBillDetAmtByFeedetlSn(context);
        for (YbInpatientFeeUpload row : uploadedRows) {
            // 跳过空行
            if (row == null || StringUtils.isEmpty(row.getFeedetlSn())) {
                continue;
            }
            String feedetlSn = row.getFeedetlSn().trim();
            BigDecimal billAmt = billAmtByFeedetl.get(feedetlSn);
            // Gate：本地已传不在当前账单 → 须全清
            if (billAmt == null) {
                return true;
            }
            BigDecimal uploadedAmt = row.getDetItemFeeSumamt();
            // Gate：本地已传缺金额无法比对 → 保守清平台
            if (uploadedAmt == null) {
                return true;
            }
            // Gate：同流水金额变了 → 须全清
            if (uploadedAmt.compareTo(billAmt) != 0) {
                return true;
            }
        }
        // Asm：已传均在账单内且金额一致 → 增量补待传
        return false;
    }

    /**
     * 组装当前待结账单 {@code feedetl_sn → detItemFeeSumamt}。
     *
     * @param context 结算上下文
     * @return 流水号到金额
     */
    private Map<String, BigDecimal> mapBillDetAmtByFeedetlSn(IpSettleContext context) {
        Map<String, BigDecimal> billAmtByFeedetl = new HashMap<>();
        if (context.getChargeLines() == null || context.getChargeLines().isEmpty()) {
            return billAmtByFeedetl;
        }
        for (IpSettleChargeLine line : context.getChargeLines()) {
            // 跳过空行/无流水
            if (line == null || StringUtils.isEmpty(line.getFeedetlSn())) {
                continue;
            }
            // Asm：后写覆盖同流水
            billAmtByFeedetl.put(line.getFeedetlSn().trim(), line.getDetItemFeeSumamt());
        }
        return billAmtByFeedetl;
    }

    /**
     * 轧差本地关闭行出站前，仅撤「本地曾 UPLOADED、平台可能仍挂」的流水。
     *
     * <p>从未上传的正负对冲行禁止空撤（平台 {@code HospFeeDtlBO_168} 曾挡死预结）；
     * 全清后本地已无 UPLOADED 时本方法直接跳过。仍出站时允许平台已无。</p>
     *
     * @param context            结算上下文
     * @param mdtrtId            平台就诊号
     * @param invokeContext      出站上下文
     * @param locallyClosedLines 轧差净零/被吃掉的行
     * @param tenantId           租户
     */
    private void revokeLocallyClosedFeedetlOnPlatform(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            List<IpSettleChargeLine> locallyClosedLines,
            Long tenantId) {
        // Gate：无关闭行则不必出站
        if (locallyClosedLines == null || locallyClosedLines.isEmpty()) {
            return;
        }
        // Gate：缺契约/就诊号/人员编号/租户则无法 2302
        if (context == null
            || context.getEncounterId() == null
            || tenantId == null
            || StringUtils.isEmpty(context.getContractBusNo())
            || StringUtils.isEmpty(mdtrtId)
            || StringUtils.isEmpty(context.getPsnNo())) {
            return;
        }
        // Pre：仅保留本地仍为 UPLOADED 的流水（从未上传 → 平台无残留）
        Set<String> uploadedSnSet = this.toFeedetlSnSet(
            feeUploadQueryService.listUploadedByEncounter(context.getEncounterId(), tenantId));
        // Gate：全清后无 UPLOADED → 轧差关闭行无需 2302
        if (uploadedSnSet.isEmpty()) {
            return;
        }
        List<String> feedetlSns = new ArrayList<>(locallyClosedLines.size());
        for (IpSettleChargeLine line : locallyClosedLines) {
            // 跳过空行/无流水
            if (line == null || StringUtils.isEmpty(line.getFeedetlSn())) {
                continue;
            }
            String feedetlSn = line.getFeedetlSn().trim();
            // 从未上传：禁止空撤挡预结
            if (!uploadedSnSet.contains(feedetlSn)) {
                continue;
            }
            feedetlSns.add(feedetlSn);
        }
        // Gate：过滤后无有效流水
        if (feedetlSns.isEmpty()) {
            return;
        }
        // Cmd：按流水撤平台残留；已无不视为失败
        ip2302Invoker.revokeFeedetlSnsAllowingAbsent(
            context.getContractBusNo().trim(),
            mdtrtId.trim(),
            context.getPsnNo().trim(),
            feedetlSns,
            invokeContext);
    }

    /**
     * 当前账单是否已有任一行费用流水在预加载的 UPLOADED 集合中。
     *
     * @param context             结算上下文
     * @param uploadedFeedetlSns  预加载流水集合
     * @return 存在交集时 true
     */
    private boolean hasAnyUploadedFeedetl(IpSettleContext context, Set<String> uploadedFeedetlSns) {
        // Gate：无明细行或无已传集合
        if (context.getChargeLines() == null || context.getChargeLines().isEmpty()) {
            return false;
        }
        if (uploadedFeedetlSns == null || uploadedFeedetlSns.isEmpty()) {
            return false;
        }
        for (IpSettleChargeLine line : context.getChargeLines()) {
            // 跳过空行/无流水
            if (line == null || StringUtils.isEmpty(line.getFeedetlSn())) {
                continue;
            }
            // Pre：当前账单命中任一已上传流水即视为本会话已分批过
            if (uploadedFeedetlSns.contains(line.getFeedetlSn().trim())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 一次查出就诊下仍为 UPLOADED 的费用流水号集合。
     *
     * @param encounterId 就诊主键
     * @param tenantId    租户
     * @return 流水号集合；无则空 Set
     */
    private Set<String> loadUploadedFeedetlSnSet(Long encounterId, Long tenantId) {
        // Gate：缺键无法查
        if (encounterId == null || tenantId == null) {
            return Set.of();
        }
        return this.toFeedetlSnSet(
            feeUploadQueryService.listUploadedByEncounter(encounterId, tenantId));
    }

    /**
     * UPLOADED 行列表 → 流水号集合。
     *
     * @param uploadedRows 上传行；可空
     * @return 流水号集合；无则空 Set
     */
    private Set<String> toFeedetlSnSet(List<YbInpatientFeeUpload> uploadedRows) {
        Set<String> uploadedFeedetlSns = new HashSet<>();
        if (uploadedRows == null || uploadedRows.isEmpty()) {
            return uploadedFeedetlSns;
        }
        for (YbInpatientFeeUpload row : uploadedRows) {
            // 跳过空行/无流水
            if (row == null || StringUtils.isEmpty(row.getFeedetlSn())) {
                continue;
            }
            uploadedFeedetlSns.add(row.getFeedetlSn().trim());
        }
        return uploadedFeedetlSns;
    }

    /**
     * 未分批且待传超过平台单批上限时拒绝，避免一次预结算占线程全量 2301。
     *
     * @param context            结算上下文
     * @param uploadedFeedetlSns 本请求预加载的 UPLOADED 流水集合
     */
    private void assertPendingFitsSingleRequestOrAlreadyUploaded(
            IpSettleContext context,
            Set<String> uploadedFeedetlSns) {
        // Gate：已有上传痕迹 → 本请求只补尾巴/2303，允许
        if (this.hasAnyUploadedFeedetl(context, uploadedFeedetlSns)) {
            return;
        }
        List<IpSettleChargeLine> pending = this.filterPendingUploadLines(context, uploadedFeedetlSns);
        int maxRows = ChsFeeDetailBatchSupport.PLATFORM_MAX_FEEDTAIL_ROWS;
        // Gate：待传超过单批 → 迫使前端/调用方走分批短请求
        if (pending.size() > maxRows) {
            throw new BusinessException(
                ChsErrorCodes.PLATFORM_FAILED,
                "待上传费用明细超过单批上限（"
                    + maxRows
                    + " 行），请先分批上传费用明细后再预结算，避免长时间占用服务连接");
        }
    }

    /**
     * 读卡/上下文人员号须与本就诊现行平台映射一致。
     *
     * <p>无活跃 map 时放行（懒加载 2401 路径）；有 map 且双方人员号均非空却不一致则拒绝，
     * 避免串用他人医保身份把本单推进死就诊换号死循环。</p>
     *
     * @param context  住院结算上下文
     * @param tenantId 租户 ID
     */
    private void assertPsnMatchesActivePlatformMap(IpSettleContext context, Long tenantId) {
        // Gate：缺上下文关键键则无法校验
        if (context == null || context.getEncounterId() == null || context.getContractId() == null) {
            return;
        }
        String contextPsn = context.getPsnNo();
        // Gate：本次尚未解析到人员号则跳过（由后续 1101/回补兜底）
        if (contextPsn == null || contextPsn.isBlank()) {
            return;
        }
        String medType = context.getMedType();
        // Pre：上下文未带 med_type 时按普通住院兜底，与 2401 map 键一致
        if (medType == null || medType.isBlank()) {
            medType = MedType.GENERAL_HOSPITALIZATION.getCode();
        }
        java.util.Optional<YbEncounterPlatformMap> mappedOpt = encounterPlatformMapQueryService
            .findOptionalByEncounterContractMedType(
                context.getEncounterId(), context.getContractId(), medType.trim(), tenantId);
        // Pre：尚无 map（登记后首次预结算懒加载）→ 不拦
        if (mappedOpt.isEmpty()) {
            return;
        }
        String mapPsn = mappedOpt.get().getPsnNo();
        // Pre：历史 map 无人员号 → 不拦，避免挡合法恢复
        if (mapPsn == null || mapPsn.isBlank()) {
            return;
        }
        // Gate：人员号不一致 → 拒绝，要求用本就诊入院人员重新读卡
        if (!mapPsn.trim().equals(contextPsn.trim())) {
            throw new BusinessException(
                ChsErrorCodes.PLATFORM_FAILED,
                "本就诊医保人员编号与当前读卡不一致（map="
                    + mapPsn.trim()
                    + "，读卡="
                    + contextPsn.trim()
                    + "）；请使用本患者本人医保凭证重新读卡后再预结算，禁止串用他人身份。");
        }
    }

    /**
     * 2303 对齐成功结果：报文 + 最终平台就诊号（含死就诊换号后的新号）。
     *
     * @param body    成功的 2303 出站报文
     * @param mdtrtId 与该 2303/费用上传一致的平台就诊号
     */
    private static final class Aligned2303Outcome {
        private final ResultBody body;
        private final String mdtrtId;

        /**
         * @param body    2303 报文
         * @param mdtrtId 最终 mdtrt_id
         */
        private Aligned2303Outcome(ResultBody body, String mdtrtId) {
            this.body = body;
            this.mdtrtId = mdtrtId;
        }

        /**
         * @return 2303 报文
         */
        private ResultBody body() {
            return body;
        }

        /**
         * @return 最终平台就诊号
         */
        private String mdtrtId() {
            return mdtrtId;
        }
    }

    /**
     * 上传尚未提交的住院费用明细（2301）。
     *
     * <p>平台已成功而本地因外层回滚丢失上传态时，重试会撞 feeListDBO_41；
     * 单行批幂等对齐本地 UPLOADED，多行批改为逐行重传后再预结算。</p>
     *
     * @param context 住院结算上下文
     * @param mdtrtId 医保就诊 ID
     * @param invokeContext 出站调用上下文
     * @param tenantId 租户 ID
     */
    private void uploadFeeDetailsIfNeeded(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            Long tenantId) {
        // Pre：待传非空时先 5204 一次对齐「本地漏标、平台已有」，避免每批先 2301 撞重再查（拖死卡密时效）
        this.alignPendingUploadLinesVia5204(context, mdtrtId, tenantId);
        // Pre：预结算路径内部分批直到传完（前端未预传时兜底）
        while (true) {
            IpFeeUploadBatchResult batch =
                this.uploadOnePendingFeeBatch(context, mdtrtId, invokeContext, tenantId);
            if (batch.isDone() || batch.getBatchUploaded() <= 0) {
                break;
            }
        }
    }

    /**
     * 上传前用 5204 把「本地待传但平台已有」的流水直接标 UPLOADED，减少无意义 2301。
     *
     * <p>史羡秋类脏单：平台费用已齐、本地态丢失时，若仍按批 2301→撞重→5204，会耗数分钟卡密，
     * 随后 2303 必「卡串超时」。本方法一次 5204 拉齐后只对真正缺失行出站。</p>
     *
     * @param context  住院结算上下文
     * @param mdtrtId  平台就诊号
     * @param tenantId 租户 ID
     */
    private void alignPendingUploadLinesVia5204(
            IpSettleContext context,
            String mdtrtId,
            Long tenantId) {
        // Gate：缺上下文无法查 5204
        if (context == null
            || StringUtils.isEmpty(mdtrtId)
            || StringUtils.isEmpty(context.getPsnNo())
            || StringUtils.isEmpty(context.getContractBusNo())) {
            return;
        }
        List<IpSettleChargeLine> pendingLines = filterPendingUploadLines(context, tenantId);
        // Gate：无待传 → 无需对齐
        if (pendingLines.isEmpty()) {
            return;
        }
        Set<String> platformSns;
        try {
            QueryFee5204Command query = new QueryFee5204Command();
            query.setContractBusNo(context.getContractBusNo().trim());
            query.setContractId(context.getContractId());
            query.setPsnNo(context.getPsnNo().trim());
            query.setInsuplcAdmdvs(context.getInsuplcAdmdvs());
            query.setMdtrtId(mdtrtId.trim());
            MedicalInfoQueryResult feeRows = med5204QueryInvoker.invoke(query);
            platformSns = ChsIp2301DuplicateRecoverySupport.extractFeedetlSns(feeRows);
        } catch (RuntimeException ex) {
            log.warn(
                "CHS fee upload pre-align 5204 failed, continue 2301: encounterId={} msg={}",
                context.getEncounterId(),
                ex.getMessage());
            return;
        }
        // Gate：5204 空集 → 保持原待传，交给 2301
        if (platformSns.isEmpty()) {
            return;
        }
        ChsIp2301DuplicateRecoverySupport.Partition part =
            ChsIp2301DuplicateRecoverySupport.partitionByPlatformFeedetlSns(pendingLines, platformSns);
        // Gate：无一在平台 → 无需落库
        if (part.onPlatform().isEmpty()) {
            return;
        }
        log.info(
            "CHS fee upload pre-align via 5204: encounterId={} pending={} onPlatform={} stillMissing={}",
            context.getEncounterId(),
            pendingLines.size(),
            part.onPlatform().size(),
            part.missing().size());
        // Cmd：平台已有 → 本地 UPLOADED，后续分批只传 missing
        this.persistUploadedWithoutPlatformOutput(context, mdtrtId, part.onPlatform(), tenantId);
    }

    /**
     * 上传一批待传明细并返回进度；无待传时 {@code done=true, batchUploaded=0}。
     *
     * <p>先轧差本地关闭正负对冲行，再按平台单批上限切分后出站 2301。</p>
     *
     * @param context       住院结算上下文
     * @param mdtrtId       平台就诊号
     * @param invokeContext 出站上下文
     * @param tenantId      租户 ID
     * @return 本批上传进度（含剩余待传行数）
     */
    private IpFeeUploadBatchResult uploadOnePendingFeeBatch(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            Long tenantId) {
        List<IpSettleChargeLine> pendingLines = filterPendingUploadLines(context, tenantId);
        // Pre：未上平台的冲销对轧差为净量，避免长春「未查询到原费用流水号」
        ChsFeeUploadNettingSupport.IpNetUploadPlan netPlan =
            ChsFeeUploadNettingSupport.planIpPendingUploadLines(pendingLines);
        List<IpSettleChargeLine> uploadLines = netPlan.uploadLines();
        // Pre：净零/被吃掉的冲销行 — 仅撤曾 UPLOADED 的平台残留，再本地记已传
        if (!netPlan.locallyClosedLines().isEmpty()) {
            this.revokeLocallyClosedFeedetlOnPlatform(
                context, mdtrtId, invokeContext, netPlan.locallyClosedLines(), tenantId);
            inpatientFeeUploadDomainService.persistFrom2301(
                context.getEncounterId(),
                mdtrtId,
                netPlan.locallyClosedLines(),
                Map.of(),
                null,
                tenantId);
        }
        // Gate：无出站行 → 本批完成
        if (uploadLines.isEmpty()) {
            return new IpFeeUploadBatchResult()
                .setBatchUploaded(0)
                .setRemainingAfter(0)
                .setDone(true)
                .setMdtrtId(mdtrtId);
        }
        // Pre：平台单次 feedetail 有行数上限，只传第一分片；撞重恢复可能顺带对齐更多待传
        int pendingBefore = uploadLines.size();
        List<List<IpSettleChargeLine>> partitions = ChsFeeDetailBatchSupport.partition(
            uploadLines, ChsFeeDetailBatchSupport.PLATFORM_MAX_FEEDTAIL_ROWS);
        List<IpSettleChargeLine> batch = partitions.get(0);
        this.invoke2301AndPersist(context, mdtrtId, invokeContext, tenantId, batch, true);
        // Asm：按真实剩余待传回写进度（5204 可能一次清掉远超本批的已齐流水）
        int remaining = this.countNetPendingUploadLines(context, tenantId);
        int batchUploaded = Math.max(0, pendingBefore - remaining);
        return new IpFeeUploadBatchResult()
            .setBatchUploaded(batchUploaded)
            .setRemainingAfter(remaining)
            .setDone(remaining == 0)
            .setMdtrtId(mdtrtId);
    }

    /**
     * 统计轧差后仍须出站 2301 的待传行数。
     *
     * @param context  住院结算上下文
     * @param tenantId 租户 ID
     * @return 净待传行数
     */
    private int countNetPendingUploadLines(IpSettleContext context, Long tenantId) {
        List<IpSettleChargeLine> pendingLines = filterPendingUploadLines(context, tenantId);
        ChsFeeUploadNettingSupport.IpNetUploadPlan netPlan =
            ChsFeeUploadNettingSupport.planIpPendingUploadLines(pendingLines);
        return netPlan.uploadLines().size();
    }

    /**
     * 单批 2301 出站并落本地上传态。
     *
     * <p>平台 feeListDBO_41（同 feedetl_sn 已存在）时：单行批幂等标 UPLOADED；
     * 多行批优先 {@code 5204} 一次拉齐<strong>全部</strong>待传中已在平台的流水再只补缺失；
     * 5204 失败则逐行重试（禁止二分打满近 2N 次出站）。
     * 禁止多行批整批假成功。</p>
     *
     * @param context              住院结算上下文
     * @param mdtrtId              平台就诊号
     * @param invokeContext        出站上下文
     * @param tenantId             租户 ID
     * @param batchLines           本批待上传行
     * @param allow5204Recovery    是否允许 5204 快速恢复（嵌套补传时关，防环）
     */
    private void invoke2301AndPersist(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            Long tenantId,
            List<IpSettleChargeLine> batchLines,
            boolean allow5204Recovery) {
        // Gate：空批不调平台
        if (batchLines == null || batchLines.isEmpty()) {
            return;
        }
        Ip2301Input input2301 = IpInpatientSettleInputAssembler.assemble2301(context, mdtrtId, batchLines);
        try {
            // Cmd：整批出站 2301，成功则按回执落 UPLOADED
            ResultBody body2301 = ip2301Invoker.invoke(
                context.getContractBusNo(), input2301, invokeContext);
            inpatientFeeUploadDomainService.persistFrom2301(
                context.getEncounterId(),
                mdtrtId,
                batchLines,
                IpFeeUploadResultIndexer.indexByFeedetlSn(body2301),
                body2301.getOutput(),
                tenantId);
        } catch (RuntimeException ex) {
            // Gate：非重复主键 → 原样抛出，由上层展示/重试
            if (!isPlatformDuplicateFeeUpload(ex)) {
                throw ex;
            }
            // Pre：单行批重复 = 平台确有此流水（本地态曾丢失），对齐 UPLOADED 即可
            if (batchLines.size() == 1) {
                this.persistUploadedWithoutPlatformOutput(context, mdtrtId, batchLines, tenantId);
                return;
            }
            // Pre：多行批优先 5204 对齐全部待传，避免后续每批再 2301 撞重
            if (allow5204Recovery
                && this.recoverDuplicateBatchVia5204(
                    context, mdtrtId, invokeContext, tenantId, batchLines)) {
                return;
            }
            // Pre：5204 不可用 → 逐行重试（上界 N，禁止二分近 2N）
            this.retry2301LineByLineAfterDuplicate(
                context, mdtrtId, invokeContext, tenantId, batchLines);
        }
    }

    /**
     * 多行 2301 撞重复后：一次 5204 对齐全部待传中已在平台的流水，本批缺失再 2301。
     *
     * <p>旧逻辑只清当前批，下一批仍先 2301 失败再查，近千行会拖到数分钟。
     * 同一次 5204 结果必须吃干全部待传。</p>
     *
     * @param context       住院结算上下文
     * @param mdtrtId       平台就诊号
     * @param invokeContext 出站上下文
     * @param tenantId      租户 ID
     * @param batchLines    撞重复的整批
     * @return true 已按 5204 处理完；false 须逐行兜底
     */
    private boolean recoverDuplicateBatchVia5204(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            Long tenantId,
            List<IpSettleChargeLine> batchLines) {
        // Gate：缺人员号/就诊号/合同无法 5204
        if (context == null
            || StringUtils.isEmpty(context.getPsnNo())
            || StringUtils.isEmpty(mdtrtId)
            || StringUtils.isEmpty(context.getContractBusNo())) {
            return false;
        }
        Set<String> platformSns;
        try {
            QueryFee5204Command query = new QueryFee5204Command();
            query.setContractBusNo(context.getContractBusNo().trim());
            query.setContractId(context.getContractId());
            query.setPsnNo(context.getPsnNo().trim());
            query.setInsuplcAdmdvs(context.getInsuplcAdmdvs());
            query.setMdtrtId(mdtrtId.trim());
            // Cmd：一次 5204 拉平台费用明细流水
            MedicalInfoQueryResult feeRows = med5204QueryInvoker.invoke(query);
            platformSns = ChsIp2301DuplicateRecoverySupport.extractFeedetlSns(feeRows);
        } catch (RuntimeException ex) {
            log.warn(
                "CHS 2301 duplicate recovery 5204 failed, fallback line-by-line: encounterId={} msg={}",
                context.getEncounterId(),
                ex.getMessage());
            return false;
        }
        // Gate：5204 空集但平台报重复 → 解析/权限异常，交逐行
        if (platformSns.isEmpty()) {
            log.warn(
                "CHS 2301 duplicate recovery 5204 empty, fallback line-by-line: encounterId={}",
                context.getEncounterId());
            return false;
        }
        // Pre：同一次 5204 对齐「全部待传」已在平台行，避免后续批继续撞重风暴
        List<IpSettleChargeLine> allPending = filterPendingUploadLines(context, tenantId);
        ChsIp2301DuplicateRecoverySupport.Partition allPart =
            ChsIp2301DuplicateRecoverySupport.partitionByPlatformFeedetlSns(allPending, platformSns);
        int batchSize = 0;
        if (batchLines != null) {
            batchSize = batchLines.size();
        }
        log.info(
            "CHS 2301 feeListDBO_41 via 5204: encounterId={} pending={} onPlatform={} stillMissing={} batch={}",
            context.getEncounterId(),
            allPending.size(),
            allPart.onPlatform().size(),
            allPart.missing().size(),
            batchSize);
        // Cmd：平台已有 → 本地 UPLOADED（禁止再出站）
        if (!allPart.onPlatform().isEmpty()) {
            this.persistUploadedWithoutPlatformOutput(context, mdtrtId, allPart.onPlatform(), tenantId);
        }
        // Cmd：本批仍缺失的才补传；关闭 5204 恢复防嵌套环
        ChsIp2301DuplicateRecoverySupport.Partition batchPart =
            ChsIp2301DuplicateRecoverySupport.partitionByPlatformFeedetlSns(batchLines, platformSns);
        if (!batchPart.missing().isEmpty()) {
            List<List<IpSettleChargeLine>> partitions = ChsFeeDetailBatchSupport.partition(
                batchPart.missing(), ChsFeeDetailBatchSupport.PLATFORM_MAX_FEEDTAIL_ROWS);
            for (List<IpSettleChargeLine> piece : partitions) {
                this.invoke2301AndPersist(context, mdtrtId, invokeContext, tenantId, piece, false);
            }
        }
        return true;
    }

    /**
     * 多行 2301 因重复主键整批失败且 5204 不可用时，逐行重传。
     *
     * <p>单行重复则本地对齐 UPLOADED；真正缺失行一次成功。
     * 上界为 N 次出站，禁止旧二分近 2N 次打满平台。</p>
     *
     * @param context       住院结算上下文
     * @param mdtrtId       平台就诊号
     * @param invokeContext 出站上下文
     * @param tenantId      租户 ID
     * @param batchLines    原失败批次的行（可含 null，调用前已非空）
     */
    private void retry2301LineByLineAfterDuplicate(
            IpSettleContext context,
            String mdtrtId,
            InvokeContext invokeContext,
            Long tenantId,
            List<IpSettleChargeLine> batchLines) {
        List<IpSettleChargeLine> compact = new ArrayList<>(batchLines.size());
        for (IpSettleChargeLine line : batchLines) {
            // Gate：跳过空行
            if (line != null) {
                compact.add(line);
            }
        }
        // Gate：压实后为空
        if (compact.isEmpty()) {
            return;
        }
        log.info(
            "CHS 2301 feeListDBO_41 line-by-line: encounterId={} size={}",
            context.getEncounterId(),
            compact.size());
        // Cmd：逐行重试（重复则幂等对齐；不再套 5204）
        for (IpSettleChargeLine line : compact) {
            this.invoke2301AndPersist(
                context, mdtrtId, invokeContext, tenantId, List.of(line), false);
        }
    }

    /**
     * 无平台回执时按幂等落本地 UPLOADED（仅用于确认已在平台的 feedetl_sn）。
     *
     * @param context    住院结算上下文
     * @param mdtrtId    平台就诊号
     * @param batchLines 待对齐行
     * @param tenantId   租户 ID
     */
    private void persistUploadedWithoutPlatformOutput(
            IpSettleContext context,
            String mdtrtId,
            List<IpSettleChargeLine> batchLines,
            Long tenantId) {
        inpatientFeeUploadDomainService.persistFrom2301(
            context.getEncounterId(),
            mdtrtId,
            batchLines,
            Map.of(),
            null,
            tenantId);
    }

    /**
     * 平台 2301 是否因费用流水主键重复失败（本地上传态丢失后的重试典型态）。
     *
     * @param ex 平台调用异常
     * @return 命中重复主键文案或 feeListDBO_41 时为 true
     */
    private static boolean isPlatformDuplicateFeeUpload(RuntimeException ex) {
        String msg = ex.getMessage();
        // Gate：无文案无法判定重复主键
        if (msg == null || msg.isEmpty()) {
            return false;
        }
        // Pre：国家平台 feeListDBO_41 / 吉林「请勿插入重复的主键」均视为同 feedetl_sn 已存在
        if (msg.contains("feeListDBO_41")) {
            return true;
        }
        return msg.contains("请勿插入重复的主键");
    }

    /**
     * 筛选尚未上传平台的住院收费明细行（本方法内查一次 UPLOADED）。
     *
     * @param context  住院结算上下文
     * @param tenantId 租户 ID
     * @return 待上传的收费明细行列表
     */
    private List<IpSettleChargeLine> filterPendingUploadLines(IpSettleContext context, Long tenantId) {
        Set<String> uploadedFeedetlSns =
            this.loadUploadedFeedetlSnSet(context.getEncounterId(), tenantId);
        return this.filterPendingUploadLines(context, uploadedFeedetlSns);
    }

    /**
     * 用预加载 UPLOADED 流水集合筛选尚未上传的收费明细行。
     *
     * @param context            住院结算上下文
     * @param uploadedFeedetlSns 已上传流水集合；可空
     * @return 待上传行
     */
    private List<IpSettleChargeLine> filterPendingUploadLines(
            IpSettleContext context,
            Set<String> uploadedFeedetlSns) {
        List<IpSettleChargeLine> pending = new ArrayList<>();
        // Gate：无明细
        if (context.getChargeLines() == null || context.getChargeLines().isEmpty()) {
            return pending;
        }
        Set<String> uploaded = uploadedFeedetlSns;
        if (uploaded == null) {
            uploaded = Set.of();
        }
        for (IpSettleChargeLine line : context.getChargeLines()) {
            // 跳过空行/无流水
            if (line == null || StringUtils.isEmpty(line.getFeedetlSn())) {
                continue;
            }
            // 套餐子项各有子账单 id；按本行流水号判断，避免兄弟行被当成已上传跳过
            if (uploaded.contains(line.getFeedetlSn().trim())) {
                continue;
            }
            pending.add(line);
        }
        return pending;
    }

    /**
     * 将收费明细行的 chargeItemId 序列化为 JSON 数组字符串。
     *
     * @param context 住院结算上下文
     * @return JSON 数组字符串；无明细时返回 null
     */
    private static String toChargeItemIdsJson(IpSettleContext context) {
        if (context.getChargeLines() == null || context.getChargeLines().isEmpty()) {
            return null;
        }
        List<Long> ids = new ArrayList<>(context.getChargeLines().size());
        for (IpSettleChargeLine line : context.getChargeLines()) {
            ids.add(line.getChargeItemId());
        }
        return ChargeItemIdsSupport.toJsonArray(ids);
    }

    /**
     * 取非空金额，否则回退默认值。
     *
     * @param value 首选金额
     * @param fallback 回退金额
     * @return 非空金额
     */
    private static BigDecimal decimalOr(BigDecimal value, BigDecimal fallback) {
        if (value != null) {
            return value;
        }
        return fallback;
    }

    /**
     * 预结算回执后反推 {@code acct_used_flag}，写回上下文供快照与正式结算共用。
     *
     * @param context          住院结算上下文（出站标志已在内）
     * @param platformSetlinfo 2303 setlinfo 映射
     */
    private void refineAcctUsedFlagAfterPreSettle(
            IpSettleContext context, PlatformSetlinfoFields platformSetlinfo) {
        String refined = acctUsedFlagPolicy.refineAfterPreSettle(
            context.getAcctUsedFlag(),
            context.getInsuplcAdmdvs(),
            context.getMdtrtareaAdmvs(),
            platformSetlinfo.getAcctPay(),
            platformSetlinfo.getOthPay(),
            platformSetlinfo.getExpContent());
        context.setAcctUsedFlag(refined);
    }
}
