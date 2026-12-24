/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.dailysettlement.mapper;

import com.zxplat.application.outpatient.financial.dailysettlement.dto.DailySettlementChannelRowDto;
import com.zxplat.application.outpatient.financial.dailysettlement.dto.DailySettlementPaymentItemDto;
import com.zxplat.application.outpatient.financial.dailysettlement.dto.DailySettlementSummaryDto;
import com.zxplat.application.outpatient.financial.dailysettlement.dto.OutpatientDailySettlementPatientExportRowDto;
import com.zxplat.application.outpatient.financial.dailysettlement.dto.OutpatientDailySettlementPatientSummaryDto;
import com.zxplat.application.outpatient.financial.dailysettlement.request.PreviewOutpatientDailySettlementRequest;
import com.zxplat.application.outpatient.financial.dailysettlement.request.SubmitOutpatientDailySettlementRequest;
import com.zxplat.application.outpatient.financial.dailysettlement.response.ExportOutpatientDailySettlementPatientResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.response.ExportOutpatientDailySettlementSummaryResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.response.LoadOutpatientDailySettlementPageInitResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.response.PreviewOutpatientDailySettlementResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.response.SubmitOutpatientDailySettlementResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.support.DailySettlementPaymentDetailLoader;
import com.zxplat.application.shared.financial.ContractExpenseNatureAssembler;
import com.zxplat.application.shared.financial.DailySettlementExpenseNatureDetailAccumulator;
import com.zxplat.application.shared.financial.DailySettlementExpenseNatureSummarySupport;
import com.zxplat.application.shared.financial.DailySettlementExpenseNatureSummarySupport.NatureBucket;
import com.zxplat.application.shared.financial.DailySettlementFinTypeAmountLoader;
import com.zxplat.application.shared.financial.PaymentChannelDisplayAssembler;
import com.zxplat.application.shared.financial.dto.DailySettlementExpenseNatureSummaryDto;
import com.zxplat.application.shared.financial.dto.DailySettlementSummaryRowDto;
import com.zxplat.application.shared.financial.dto.DailySettlementWorkInjurySummaryDto;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientEncounterContextQueryModel;
import com.zxplat.domain.financial.cashiersettlement.command.SubmitCashierSettlementCommand;
import com.zxplat.domain.financial.cashiersettlement.queries.PreviewCashierSettlementQuery;
import com.zxplat.domain.financial.cashiersettlement.queries.model.PreviewCashierSettlementQueryModel;
import com.zxplat.domain.financial.cashiersettlement.queries.model.UnsettledPaymentPreviewItemQueryModel;
import com.zxplat.domain.financial.contract.service.ContractQueryService;
import com.zxplat.domain.financial.paymentreconciliation.PaymentYbSettlementStatus;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentRecDetailQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentReconciliationQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentStaticSnapshotQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentYbSettlementQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.financial.paymentreconciliation.support.PaymentYbSettlementSupport;
import com.zxplat.domain.share.constants.DailySettlementSharedConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.OutpatientDailySettlementConstants;
import com.zxplat.domain.share.enums.PaymentChannel;
import com.zxplat.domain.share.financial.DailySettlementRefundPaymentRules;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.infrastructure.integration.insurance.platformdict.InsurancePlatformDictDisplayExtension;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.InsuranceSettlementRecordLookupExtension;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link OutpatientDailySettlementMapper} 实现（AS-OP-FIN-004-SDD IF-OP-DCL-01～03）。
 *
 * <p>职责：Request/Command/Response 字段映射；候选 payment 行装配；费用性质展示过滤；
 * fin_type 上半区与 summary 下半区汇总（含逆向退费 UN_PAY 带符号净额，**BR-OP-DCL-011**）；
 * 工伤合同独立统计块（**BR-OP-DCL-030**，不入总收入）；
 * 患者分项只读块（**BR-OP-DCL-032**，全窗一次预载，禁按患者 N 次 Extension IO）。
 * 禁止承载 Gate/权限判断与领域写编排。</p>
 */
@Component
@RequiredArgsConstructor
public class OutpatientDailySettlementMapperImpl implements OutpatientDailySettlementMapper {

    /** 自付子明细支付渠道 code → 展示名（微信/现金等）。 */
    private final PaymentChannelDisplayAssembler paymentChannelDisplayAssembler;

    /** payment.contract_no → 是否医保费用性质（fin_contract 口径）。 */
    private final ContractExpenseNatureAssembler contractExpenseNatureAssembler;

    /** 上半区 fin_type_code 金额 enrich（快照优先，回落 charge_item）。 */
    private final DailySettlementFinTypeAmountLoader dailySettlementFinTypeAmountLoader;

    /** 支付统计快照读侧（mapPaymentRecStaticsByReconciliationIds）。 */
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    /** items 项目行与支付方式 enrichment。 */
    private final DailySettlementPaymentDetailLoader dailySettlementPaymentDetailLoader;

    /** 费用性质名称（bus_no → name）。 */
    private final ContractQueryService contractQueryService;

    /** 费用性质按明细账户分桶（混结：自费≠医保现金）。 */
    private final DailySettlementExpenseNatureDetailAccumulator expenseNatureDetailAccumulator;

    /** 结算回执 id → insutype。 */
    private final InsuranceSettlementRecordLookupExtension settlementRecordLookupExtension;

    /** insutype → 展示名。 */
    private final InsurancePlatformDictDisplayExtension platformDictDisplayExtension;

    /**
     * 装配门诊日结页初始化响应（IF-OP-DCL-01）。
     *
     * @param defaultDate            默认结账日
     * @param expensePropertyOptions 费用性质下拉
     * @param cashierOptions         经办人下拉
     * @param currentCashierId       当前经办人 Practitioner 主键
     * @return 初始化响应
     */
    @Override
    public LoadOutpatientDailySettlementPageInitResponse toLoadOutpatientDailySettlementPageInitResponse(
        LocalDate defaultDate,
        List<OptionDto> expensePropertyOptions,
        List<OptionDto> cashierOptions,
        Long currentCashierId) {
        LoadOutpatientDailySettlementPageInitResponse response = new LoadOutpatientDailySettlementPageInitResponse();
        String fromText = defaultDate.atStartOfDay().format(GeneralSharedConstants.DATE_TIME_FORMATTER);
        // DD §8.E 默认窗结束时刻 now
        String toText = LocalDateTime.now().format(GeneralSharedConstants.DATE_TIME_FORMATTER);
        response.setDefaultDateFrom(fromText);
        response.setDefaultDateTo(toText);
        response.setExpensePropertyOptions(expensePropertyOptions);
        response.setCashierOptions(cashierOptions);
        response.setCurrentCashierId(currentCashierId);
        return response;
    }

    /**
     * 预览请求转领域查询条件（IF-OP-DCL-02 Pre）。
     *
     * @param request     HTTP 请求
     * @param typeEnum    交账类型 code
     * @param locationIds 科室下 location 白名单
     * @return 领域预览查询
     */
    @Override
    public PreviewCashierSettlementQuery toPreviewCashierSettlementQuery(
        PreviewOutpatientDailySettlementRequest request,
        String typeEnum,
        List<Long> locationIds) {
        PreviewCashierSettlementQuery query = new PreviewCashierSettlementQuery();
        query.setTypeEnum(typeEnum);
        query.setOrgId(request.getOrgId());
        query.setLocationIds(locationIds);
        query.setDateFrom(request.getDateFrom());
        query.setDateTo(request.getDateTo());
        return query;
    }

        /**
     * 预览结果与 enrichment 数据装配日结查询响应（IF-OP-DCL-02 Asm）。
     *
     * <p>{@code expenseProperty} 仅过滤 rows/summary 展示，{@code paymentCount} 与 {@code items} 保持全量候选
     *（**BR-OP-DCL-009**）。{@code paymentCount} 为待归档 payment 流水条数，含 0 元与收支抵净流水（**BR-OP-DCL-012**）。
     * 汇总净额对逆向退费单取负，一收一退代数和为 0（**BR-OP-DCL-011**）。患者分项见 **BR-OP-DCL-032**。</p>
     *
     * @param previewModel             未交账候选 payment 预览（paymentCount / items）
     * @param summaryPreviewItems      日结展示口径 payment 行（含已交账，供 rows/summary）
     * @param paymentModels            展示口径 payment 读模型（含 ybSettlements）
     * @param recDetailsByPaymentId    paymentId → 自付子明细
     * @param chargeItemsByPaymentId   paymentId → 收费项
     * @param encounterByEncounterId   门诊就诊上下文（患者分项身份）
     * @param hospitalizedPatientIds   有在院住院线的患者主键
     * @param expenseProperty          费用性质展示过滤，可空
     * @param insuranceByContractBusNo 合同 bus_no → 是否医保
     * @param finTypeOptions           fin_type_code 字典项（上半区展示顺序）
     * @param includePatientSummaries  true 才装配患者分项
     * @return 日结查询响应；previewModel 为 null 时返回 null
     */
    @Override
    public PreviewOutpatientDailySettlementResponse toPreviewOutpatientDailySettlementResponse(
        PreviewCashierSettlementQueryModel previewModel,
        List<UnsettledPaymentPreviewItemQueryModel> summaryPreviewItems,
        List<PaymentReconciliationQueryModel> paymentModels,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId,
        Map<Long, OutpatientEncounterContextQueryModel> encounterByEncounterId,
        Set<Long> hospitalizedPatientIds,
        String expenseProperty,
        Map<String, Boolean> insuranceByContractBusNo,
        List<OptionDto> finTypeOptions,
        boolean includePatientSummaries) {
        // 无预览模型则无法装配日结响应
        if (previewModel == null) {
            return null;
        }
        Map<Long, PaymentReconciliationQueryModel> paymentById = this.buildPaymentById(paymentModels);
        // Pre：未交账候选行转 DTO（items / paymentCount 口径）
        List<DailySettlementPaymentItemDto> unsettledItems =
            this.buildPaymentItems(previewModel.getItems(), insuranceByContractBusNo);
        boolean chargeEmpty = chargeItemsByPaymentId == null || chargeItemsByPaymentId.isEmpty();
        if (!chargeEmpty) {
            this.dailySettlementPaymentDetailLoader.enrichOutpatientPaymentItems(
                unsettledItems,
                chargeItemsByPaymentId,
                recDetailsByPaymentId);
        }
        Integer paymentCount = previewModel.getPaymentCount();
        if (paymentCount == null) {
            paymentCount = unsettledItems.size();
        }
        // Pre：展示汇总用全量口径（含已交账）
        boolean sameSource = summaryPreviewItems == previewModel.getItems();
        List<DailySettlementPaymentItemDto> summarySourceItems;
        if (sameSource) {
            summarySourceItems = unsettledItems;
        } else {
            summarySourceItems = this.buildPaymentItems(summaryPreviewItems, insuranceByContractBusNo);
        }
        // Pre：合计源行只收窄一次；fin_type 快照一次装载，合计与患者分项共用（BR-OP-DCL-032）
        List<DailySettlementPaymentItemDto> displayItemsWithPayment =
            this.filterDisplayItemsInPaymentScope(
                this.filterItemsByExpenseProperty(summarySourceItems, expenseProperty),
                paymentById.keySet());
        List<DailySettlementPaymentItemDto> workInjuryItems =
            this.filterWorkInjuryPaymentItems(displayItemsWithPayment);
        List<DailySettlementPaymentItemDto> mainSummaryItems =
            this.excludeWorkInjuryPaymentItems(displayItemsWithPayment);
        Map<Long, List<PaymentStaticSnapshotQueryModel>> mainStaticRowsByPaymentId =
            this.loadStaticRowsForSummaryItems(mainSummaryItems, paymentById);
        // Pre：全窗 charge_item → fin_type 一次解析；患者分项按单禁止重复打定价 IO（月窗性能）
        Map<Long, String> finTypeByChargeItemId =
            this.precomputeFinTypeByChargeItemId(chargeItemsByPaymentId);
        DailySettlementDisplayBundle mainDisplay = this.assembleDisplayFromSummaryItems(
            mainSummaryItems,
            workInjuryItems,
            paymentById,
            recDetailsByPaymentId,
            finTypeOptions,
            mainStaticRowsByPaymentId,
            null,
            chargeItemsByPaymentId,
            finTypeByChargeItemId);
        // 挂载现算 / 同源：main 与 handover 同口径，只算一遍
        DailySettlementDisplayBundle handoverDisplay;
        if (sameSource) {
            handoverDisplay = mainDisplay;
        } else {
            // 复用合计已装 fin_type 快照，禁止未交账子集再扫 static（月窗性能）
            List<DailySettlementPaymentItemDto> handoverDisplayItems =
                this.filterDisplayItemsInPaymentScope(
                    this.filterItemsByExpenseProperty(unsettledItems, expenseProperty),
                    paymentById.keySet());
            List<DailySettlementPaymentItemDto> handoverWorkInjuryItems =
                this.filterWorkInjuryPaymentItems(handoverDisplayItems);
            List<DailySettlementPaymentItemDto> handoverSummaryItems =
                this.excludeWorkInjuryPaymentItems(handoverDisplayItems);
            handoverDisplay = this.assembleDisplayFromSummaryItems(
                handoverSummaryItems,
                handoverWorkInjuryItems,
                paymentById,
                recDetailsByPaymentId,
                finTypeOptions,
                mainStaticRowsByPaymentId,
                null,
                chargeItemsByPaymentId,
                finTypeByChargeItemId);
        }
        // Asm：患者分项仅在显式请求时现算（按结算单 O(N)；月窗默认跳过）
        List<OutpatientDailySettlementPatientSummaryDto> patientSummaries = List.of();
        if (includePatientSummaries) {
            patientSummaries = this.buildPatientSummariesFromResolvedItems(
                mainSummaryItems,
                paymentById,
                recDetailsByPaymentId,
                finTypeOptions,
                mainStaticRowsByPaymentId,
                encounterByEncounterId,
                hospitalizedPatientIds,
                chargeItemsByPaymentId,
                finTypeByChargeItemId);
        }
        PreviewOutpatientDailySettlementResponse response = new PreviewOutpatientDailySettlementResponse();
        response.setPaymentCount(paymentCount);
        response.setItems(unsettledItems);
        response.setRows(mainDisplay.rows());
        response.setSummary(mainDisplay.summary());
        response.setPatientSummaries(patientSummaries);
        response.setHandoverRows(handoverDisplay.rows());
        response.setHandoverSummary(handoverDisplay.summary());
        return response;
    }

    /**
     * 按展示 payment 子集汇总上半区 rows 与下半区 summary（BR-OP-DCL-010/011/017）。
     *
     * @param sourceItems             汇总源 payment 行
     * @param expenseProperty         费用性质展示过滤
     * @param paymentById             payment 读模型索引
     * @param recDetailsByPaymentId   自付子明细
     * @param finTypeOptions          fin_type 字典
     * @param chargeItemsByPaymentId  paymentId → 收费行（折扣合计无旁证时回落行差额）
     * @param finTypeByChargeItemId   全窗预解析 fin_type；可空则本批现算
     * @return rows + summary 组合
     */
    private DailySettlementDisplayBundle buildDisplayBundle(
        List<DailySettlementPaymentItemDto> sourceItems,
        String expenseProperty,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        List<OptionDto> finTypeOptions,
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId,
        Map<Long, String> finTypeByChargeItemId) {
        List<DailySettlementPaymentItemDto> displayItemsWithPayment =
            this.filterDisplayItemsInPaymentScope(
                this.filterItemsByExpenseProperty(sourceItems, expenseProperty),
                paymentById.keySet());
        List<DailySettlementPaymentItemDto> workInjuryItems =
            this.filterWorkInjuryPaymentItems(displayItemsWithPayment);
        List<DailySettlementPaymentItemDto> summaryItems =
            this.excludeWorkInjuryPaymentItems(displayItemsWithPayment);
        Map<Long, List<PaymentStaticSnapshotQueryModel>> staticRowsByPaymentId =
            this.loadStaticRowsForSummaryItems(summaryItems, paymentById);
        return this.assembleDisplayFromSummaryItems(
            summaryItems,
            workInjuryItems,
            paymentById,
            recDetailsByPaymentId,
            finTypeOptions,
            staticRowsByPaymentId,
            null,
            chargeItemsByPaymentId,
            finTypeByChargeItemId);
    }

    /**
     * 为合计口径行批量装载 fin_type 静态快照（一次 IO）。
     *
     * @param summaryItems 已收窄合计行
     * @param paymentById  payment 读模型
     * @return paymentId → 快照行
     */
    private Map<Long, List<PaymentStaticSnapshotQueryModel>> loadStaticRowsForSummaryItems(
        List<DailySettlementPaymentItemDto> summaryItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        List<PaymentReconciliationQueryModel> finTypePaymentModels =
            this.resolveFinTypeAggregationPaymentModels(summaryItems, paymentById);
        return this.paymentReconciliationQueryService.mapPaymentRecStaticsByReconciliationIds(
            this.collectPaymentIdsFromModels(finTypePaymentModels));
    }

    /**
     * 由已收窄的 summaryItems 装配上半区/下半区（可复用预载 enrichment）。
     *
     * @param summaryItems              已剔除工伤的合计口径行
     * @param workInjuryItems           工伤独立块源行；患者分项传空列表
     * @param paymentById               payment 读模型索引
     * @param recDetailsByPaymentId     自付子明细
     * @param finTypeOptions            fin_type 字典
     * @param staticRowsByPaymentIdAll  预加载快照
     * @param enrichment                费用性质/险种等预载；null 时 buildSummary 自行装载
     * @param chargeItemsByPaymentId    paymentId → 收费行
     * @param finTypeByChargeItemId     全窗预解析 fin_type；可空则本批现算
     * @return rows + summary
     */
    private DailySettlementDisplayBundle assembleDisplayFromSummaryItems(
        List<DailySettlementPaymentItemDto> summaryItems,
        List<DailySettlementPaymentItemDto> workInjuryItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        List<OptionDto> finTypeOptions,
        Map<Long, List<PaymentStaticSnapshotQueryModel>> staticRowsByPaymentIdAll,
        OutpatientSummaryEnrichmentCache enrichment,
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId,
        Map<Long, String> finTypeByChargeItemId) {
        List<PaymentReconciliationQueryModel> finTypePaymentModels =
            this.resolveFinTypeAggregationPaymentModels(summaryItems, paymentById);
        Map<Long, List<PaymentStaticSnapshotQueryModel>> staticRowsByPaymentId =
            this.sliceStaticRowsByPaymentIds(
                staticRowsByPaymentIdAll,
                this.collectPaymentIdsFromModels(finTypePaymentModels));
        Map<String, BigDecimal> finTypeAmounts =
            this.dailySettlementFinTypeAmountLoader.aggregateFinTypeAmounts(
                finTypePaymentModels,
                staticRowsByPaymentId);
        this.mergeDeprecatedRegistrationIntoConsultation(finTypeAmounts);
        this.removePhysicalExamFinTypeAmount(finTypeAmounts);
        // Asm：上半区/总收入改为折后（行差额 + 抹零支付头剩余；BR-OP-DCL-010/031）
        this.applyDiscountedFinTypeAmounts(
            finTypeAmounts,
            summaryItems,
            chargeItemsByPaymentId,
            recDetailsByPaymentId,
            paymentById,
            finTypeByChargeItemId);
        Map<String, BigDecimal> channelAmounts =
            this.aggregateChannelAmounts(summaryItems, recDetailsByPaymentId);
        List<DailySettlementChannelRowDto> rows =
            this.toFinTypeRows(finTypeOptions, finTypeAmounts);
        DailySettlementSummaryDto summary = this.buildSummary(
            summaryItems,
            paymentById,
            channelAmounts,
            recDetailsByPaymentId,
            finTypeAmounts,
            enrichment,
            chargeItemsByPaymentId);
        // 患者分项传空工伤列表：不重复装工伤独立块
        if (workInjuryItems != null && !workInjuryItems.isEmpty()) {
            summary.setWorkInjurySummary(
                this.buildWorkInjurySummary(workInjuryItems, paymentById, recDetailsByPaymentId));
        }
        return new DailySettlementDisplayBundle(rows, summary);
    }

    /**
     * 按 payment 主键裁剪快照 Map。
     *
     * @param staticRowsByPaymentIdAll 全窗快照
     * @param paymentIds               本批 payment 主键
     * @return 子集；无命中为空 Map
     */
    private Map<Long, List<PaymentStaticSnapshotQueryModel>> sliceStaticRowsByPaymentIds(
        Map<Long, List<PaymentStaticSnapshotQueryModel>> staticRowsByPaymentIdAll,
        List<Long> paymentIds) {
        Map<Long, List<PaymentStaticSnapshotQueryModel>> sliced = new HashMap<>();
        // 全窗或本批为空则无法裁剪
        if (staticRowsByPaymentIdAll == null || staticRowsByPaymentIdAll.isEmpty()
            || paymentIds == null || paymentIds.isEmpty()) {
            return sliced;
        }
        for (Long paymentId : paymentIds) {
            if (paymentId == null) {
                continue;
            }
            List<PaymentStaticSnapshotQueryModel> rows = staticRowsByPaymentIdAll.get(paymentId);
            // 仅挂本批 payment，供患者块复用全窗快照而不重打 IO
            if (rows != null) {
                sliced.put(paymentId, rows);
            }
        }
        return sliced;
    }

    /**
     * 对已收窄合计行按结算单（payment）拆块；enrichment / 快照全窗一次复用（**BR-OP-DCL-032**）。
     *
     * <p>出参按就诊 busNo 倒序，同就诊内结算单号倒序后重编号。</p>
     *
     * @param summaryItems              已与合计同源过滤的行
     * @param paymentById               payment 读模型
     * @param recDetailsByPaymentId     子明细
     * @param finTypeOptions            fin_type 字典
     * @param staticRowsByPaymentIdAll  与合计共用的快照
     * @param encounterByEncounterId    就诊上下文
     * @param hospitalizedPatientIds    在院患者主键
     * @param chargeItemsByPaymentId    paymentId → 收费行
     * @param finTypeByChargeItemId     全窗预解析 fin_type；可空则本批现算
     * @return 患者分项块（一行一结算单）；无流水时为空列表
     */
    private List<OutpatientDailySettlementPatientSummaryDto> buildPatientSummariesFromResolvedItems(
        List<DailySettlementPaymentItemDto> summaryItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        List<OptionDto> finTypeOptions,
        Map<Long, List<PaymentStaticSnapshotQueryModel>> staticRowsByPaymentIdAll,
        Map<Long, OutpatientEncounterContextQueryModel> encounterByEncounterId,
        Set<Long> hospitalizedPatientIds,
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId,
        Map<Long, String> finTypeByChargeItemId) {
        List<OutpatientDailySettlementPatientSummaryDto> result = new ArrayList<>();
        // 无合计口径流水则不下发患者分项（与合计空窗同构）
        if (summaryItems == null || summaryItems.isEmpty()) {
            return result;
        }
        // Pre：账户/合同/险种全窗一次预载；患者分项不装上传差额
        OutpatientSummaryEnrichmentCache enrichment =
            this.loadSummaryEnrichmentCache(summaryItems, paymentById, recDetailsByPaymentId, true);
        Map<String, List<DailySettlementPaymentItemDto>> grouped =
            this.groupSummaryItemsByPatient(summaryItems);
        int seqNo = 1;
        for (Map.Entry<String, List<DailySettlementPaymentItemDto>> entry : grouped.entrySet()) {
            List<DailySettlementPaymentItemDto> groupItems = entry.getValue();
            // 空桶不占分块序号，避免 FE 空白卡
            if (groupItems == null || groupItems.isEmpty()) {
                continue;
            }
            // 患者分项按单笔 payment 现算：索引收窄到本组，避免窗内对冲退费把本行统筹抹成 0
            Map<Long, PaymentReconciliationQueryModel> scopedPaymentById =
                this.slicePaymentByIdForPatientGroup(groupItems, paymentById);
            DailySettlementDisplayBundle bundle = this.assembleDisplayFromSummaryItems(
                groupItems,
                List.of(),
                scopedPaymentById,
                recDetailsByPaymentId,
                finTypeOptions,
                staticRowsByPaymentIdAll,
                enrichment,
                chargeItemsByPaymentId,
                finTypeByChargeItemId);
            DailySettlementSummaryDto patientSummary = bundle.summary();
            this.stripRetailUploadDiffForPatientView(patientSummary);
            OutpatientDailySettlementPatientSummaryDto block =
                this.toPatientSummaryBlock(
                    seqNo,
                    groupItems,
                    paymentById,
                    encounterByEncounterId,
                    hospitalizedPatientIds,
                    patientSummary);
            result.add(block);
            seqNo++;
        }
        // Asm：按就诊 busNo 倒序；同就诊内按结算单号倒序；重排后重编号
        this.sortPatientSummariesByEncounterBusNoDesc(result);
        this.renumberPatientSummarySeqNo(result);
        return result;
    }

    /**
     * 患者分项按就诊 busNo 倒序；同就诊内按结算单号（paymentBusNo）倒序；空串置后。
     *
     * @param blocks 待排序分项块；可空（就地修改）
     */
    private void sortPatientSummariesByEncounterBusNoDesc(
        List<OutpatientDailySettlementPatientSummaryDto> blocks) {
        // 空列表无需排序
        if (blocks == null || blocks.size() <= 1) {
            return;
        }
        blocks.sort((left, right) -> {
            String leftEncounterBusNo = null;
            String rightEncounterBusNo = null;
            String leftPaymentBusNo = null;
            String rightPaymentBusNo = null;
            // 空块按空单号置后，避免 NPE
            if (left != null) {
                leftEncounterBusNo = left.getEncounterBusNo();
                leftPaymentBusNo = left.getPaymentBusNo();
            }
            if (right != null) {
                rightEncounterBusNo = right.getEncounterBusNo();
                rightPaymentBusNo = right.getPaymentBusNo();
            }
            // 主序：门诊号倒序，同就诊行聚在一起
            int encounterCmp = this.compareBusNoDescending(leftEncounterBusNo, rightEncounterBusNo);
            // 门诊号已分出先后则直接返回
            if (encounterCmp != 0) {
                return encounterCmp;
            }
            // 次序：同就诊多结算按结算单号倒序（新单在前）
            return this.compareBusNoDescending(leftPaymentBusNo, rightPaymentBusNo);
        });
    }

    /**
     * 业务单号倒序比较：非空按字典序降序；空/空白置后。
     *
     * @param leftBusNo  左单号
     * @param rightBusNo 右单号
     * @return 负=左在前；正=右在前；0=相等
     */
    private int compareBusNoDescending(String leftBusNo, String rightBusNo) {
        boolean leftEmpty = StringUtils.isEmpty(leftBusNo);
        boolean rightEmpty = StringUtils.isEmpty(rightBusNo);
        // 双空视为相等
        if (leftEmpty && rightEmpty) {
            return 0;
        }
        // 左空置后
        if (leftEmpty) {
            return 1;
        }
        // 右空置后
        if (rightEmpty) {
            return -1;
        }
        // 非空：字典序降序（门诊号同前缀时数值越大越靠前）
        return rightBusNo.trim().compareTo(leftBusNo.trim());
    }

    /**
     * 按当前列表顺序重写患者分项 {@code seqNo}（从 1 起）。
     *
     * @param blocks 已排序分项块；可空
     */
    private void renumberPatientSummarySeqNo(List<OutpatientDailySettlementPatientSummaryDto> blocks) {
        // 空列表无需编号
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        int seqNo = 1;
        for (OutpatientDailySettlementPatientSummaryDto block : blocks) {
            // 跳过空块，不占用序号
            if (block == null) {
                continue;
            }
            block.setSeqNo(seqNo);
            seqNo++;
        }
    }

    /**
     * 全窗一次装载 buildSummary 所需账户/险种等映射，供多患者块复用。
     *
     * @param summaryItems          合计口径全量行
     * @param paymentById           读模型
     * @param recDetailsByPaymentId 子明细
     * @param omitRetailUploadDiff  true=不打上传差额 Extension（患者分项）
     * @return 非空预载缓存
     */
    private OutpatientSummaryEnrichmentCache loadSummaryEnrichmentCache(
        List<DailySettlementPaymentItemDto> summaryItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        boolean omitRetailUploadDiff) {
        Set<String> contractBusNos = this.collectContractBusNosFromPaymentItems(summaryItems);
        Map<Long, List<PaymentRecDetailQueryModel>> scopedRecDetails =
            this.sliceRecDetailsByPaymentItems(summaryItems, recDetailsByPaymentId);
        DailySettlementExpenseNatureDetailAccumulator.PreparedMaps natureMaps =
            this.expenseNatureDetailAccumulator.prepare(contractBusNos, scopedRecDetails);
        Map<Long, String> insutypeBySettlementRecordId =
            this.loadInsutypeBySettlementRecordId(summaryItems, paymentById);
        Map<Long, String> insutypeByPaymentId =
            this.loadInsutypeByPaymentId(summaryItems, paymentById);
        Map<Long, BigDecimal> retailUploadDiffBySettlementRecordId;
        Map<Long, BigDecimal> retailUploadDiffByPaymentId;
        // 患者分项不展示上传差额：跳过 Extension IO，避免按患者放大调用
        if (omitRetailUploadDiff) {
            retailUploadDiffBySettlementRecordId = Map.of();
            retailUploadDiffByPaymentId = Map.of();
        } else {
            // 合计主路径仍装上传差额勾稽
            retailUploadDiffBySettlementRecordId =
                this.loadRetailUploadDiffBySettlementRecordId(summaryItems, paymentById);
            retailUploadDiffByPaymentId =
                this.loadRetailUploadDiffByPaymentId(summaryItems, paymentById);
        }
        Map<String, String> insutypeLabelByCode = this.loadInsutypeLabels(
            this.mergeInsutypeCodes(insutypeBySettlementRecordId.values(), insutypeByPaymentId.values()));
        return new OutpatientSummaryEnrichmentCache(
            natureMaps,
            insutypeBySettlementRecordId,
            insutypeByPaymentId,
            retailUploadDiffBySettlementRecordId,
            retailUploadDiffByPaymentId,
            insutypeLabelByCode);
    }

    /**
     * 按 payment 行裁剪子明细 Map（供 prepare 只扫本批账户）。
     *
     * @param summaryItems          本批行
     * @param recDetailsByPaymentId 全量子明细
     * @return 子集；无命中为空 Map
     */
    private Map<Long, List<PaymentRecDetailQueryModel>> sliceRecDetailsByPaymentItems(
        List<DailySettlementPaymentItemDto> summaryItems,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId) {
        Map<Long, List<PaymentRecDetailQueryModel>> sliced = new HashMap<>();
        if (summaryItems == null || recDetailsByPaymentId == null || recDetailsByPaymentId.isEmpty()) {
            return sliced;
        }
        for (DailySettlementPaymentItemDto item : summaryItems) {
            // 无 paymentId 无法挂子明细
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            List<PaymentRecDetailQueryModel> details = recDetailsByPaymentId.get(item.getPaymentId());
            // 仅保留本批命中，避免 prepare 误扫窗外账户
            if (details != null) {
                sliced.put(item.getPaymentId(), details);
            }
        }
        return sliced;
    }

    /**
     * buildSummary 预载缓存（账户合同桶 + 险种 + 可选上传差额）。
     *
     * @param natureMaps                           费用性质 prepare 结果
     * @param insutypeBySettlementRecordId         回执 → 险种
     * @param insutypeByPaymentId                  payment → 险种
     * @param retailUploadDiffBySettlementRecordId 回执 → 上传差额；患者分项可为空 Map
     * @param retailUploadDiffByPaymentId          payment → 上传差额；患者分项可为空 Map
     * @param insutypeLabelByCode                  险种展示名
     */
    private record OutpatientSummaryEnrichmentCache(
        DailySettlementExpenseNatureDetailAccumulator.PreparedMaps natureMaps,
        Map<Long, String> insutypeBySettlementRecordId,
        Map<Long, String> insutypeByPaymentId,
        Map<Long, BigDecimal> retailUploadDiffBySettlementRecordId,
        Map<Long, BigDecimal> retailUploadDiffByPaymentId,
        Map<String, String> insutypeLabelByCode) {
    }

    /**
     * 按首次出现顺序将合计口径行分到结算单桶（一行一 payment；同患者多结算多块，**BR-OP-DCL-032**）。
     *
     * @param summaryItems 合计口径行
     * @return 保序分组
     */
    private Map<String, List<DailySettlementPaymentItemDto>> groupSummaryItemsByPatient(
        List<DailySettlementPaymentItemDto> summaryItems) {
        Map<String, List<DailySettlementPaymentItemDto>> grouped = new LinkedHashMap<>();
        for (DailySettlementPaymentItemDto item : summaryItems) {
            // 空行不进分项桶
            if (item == null) {
                continue;
            }
            String groupKey = this.resolvePatientGroupKey(item);
            List<DailySettlementPaymentItemDto> bucket = grouped.get(groupKey);
            // 首次出现该结算单时建桶，保序
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(groupKey, bucket);
            }
            bucket.add(item);
        }
        return grouped;
    }

    /**
     * 解析患者分项分组键：固定按 paymentId（结算一次一块；导出/展示同口径）。
     *
     * @param item 候选行
     * @return 非空分组键
     */
    private String resolvePatientGroupKey(DailySettlementPaymentItemDto item) {
        Long paymentId = null;
        // 取行上 paymentId；缺失占位 0，单笔成块防 NPE
        if (item != null) {
            paymentId = item.getPaymentId();
        }
        if (paymentId == null) {
            paymentId = 0L;
        }
        return OutpatientDailySettlementConstants.PATIENT_GROUP_KEY_PAYMENT_PREFIX + paymentId;
    }

    /**
     * 患者分项现算用 payment 索引：仅含本块结算单，故意不含窗内对冲退费。
     *
     * <p>合计区仍用全窗索引做「窗内成对跳过」净额 0；分项一行一单须展示该 payment 自身统筹/个账，
     * 否则会出现总收入有值而医保统筹列为 0（**BR-OP-DCL-032** / **BR-OP-DCL-034**）。</p>
     *
     * @param groupItems  本块结算行（通常一笔）
     * @param paymentById 全窗读模型；可空
     * @return 收窄后的索引；入参空时返回空 Map
     */
    private Map<Long, PaymentReconciliationQueryModel> slicePaymentByIdForPatientGroup(
        List<DailySettlementPaymentItemDto> groupItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        Map<Long, PaymentReconciliationQueryModel> scoped = new LinkedHashMap<>();
        // 无组或无全窗索引则无法收窄
        if (groupItems == null || groupItems.isEmpty() || paymentById == null || paymentById.isEmpty()) {
            return scoped;
        }
        for (DailySettlementPaymentItemDto item : groupItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            PaymentReconciliationQueryModel model = paymentById.get(item.getPaymentId());
            // 本组 payment 读模型缺失则跳过，避免 NPE
            if (model == null) {
                continue;
            }
            scoped.put(item.getPaymentId(), model);
        }
        return scoped;
    }

    /**
     * 装配单结算单分项块身份字段 + 汇总（一行一 payment）。
     *
     * @param seqNo                  分块序号
     * @param groupItems             该结算单窗内流水（通常仅一笔）
     * @param paymentById            读模型
     * @param encounterByEncounterId 就诊上下文
     * @param hospitalizedPatientIds 在院患者主键
     * @param patientSummary         已剔除上传差额的下半区汇总
     * @return 患者分项 DTO
     */
    private OutpatientDailySettlementPatientSummaryDto toPatientSummaryBlock(
        int seqNo,
        List<DailySettlementPaymentItemDto> groupItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, OutpatientEncounterContextQueryModel> encounterByEncounterId,
        Set<Long> hospitalizedPatientIds,
        DailySettlementSummaryDto patientSummary) {
        OutpatientDailySettlementPatientSummaryDto block = new OutpatientDailySettlementPatientSummaryDto();
        block.setSeqNo(seqNo);
        block.setSummary(patientSummary);
        DailySettlementPaymentItemDto first = groupItems.get(0);
        PaymentReconciliationQueryModel paymentModel = null;
        if (paymentById != null && first != null && first.getPaymentId() != null) {
            paymentModel = paymentById.get(first.getPaymentId());
        }
        Long encounterId = null;
        Long patientId = null;
        // 身份字段取该结算单流水（与按 payment 分组一致）
        if (paymentModel != null) {
            encounterId = paymentModel.getEncounterId();
            patientId = paymentModel.getPatientId();
        }
        block.setEncounterId(encounterId);
        block.setPatientId(patientId);
        // 结算单号：优先行上 paymentNo，回落读模型 paymentNo（即 payment busNo）
        String paymentBusNo = null;
        if (first != null && StringUtils.isNotEmpty(first.getPaymentNo())) {
            paymentBusNo = first.getPaymentNo().trim();
        }
        if (StringUtils.isEmpty(paymentBusNo) && paymentModel != null
            && StringUtils.isNotEmpty(paymentModel.getPaymentNo())) {
            paymentBusNo = paymentModel.getPaymentNo().trim();
        }
        block.setPaymentBusNo(paymentBusNo);
        OutpatientEncounterContextQueryModel encounter = null;
        if (encounterByEncounterId != null && encounterId != null) {
            encounter = encounterByEncounterId.get(encounterId);
        }
        // 有门诊上下文则回填姓名/门诊号；缺 patientId 时用上下文补齐
        if (encounter != null) {
            block.setPatientName(encounter.getPatientName());
            block.setEncounterBusNo(encounter.getEncounterBusNo());
            if (block.getPatientId() == null) {
                block.setPatientId(encounter.getPatientId());
            }
        }
        // 无姓名时降级文案，避免空白标题
        if (StringUtils.isEmpty(block.getPatientName())) {
            block.setPatientName(OutpatientDailySettlementConstants.PATIENT_NAME_FALLBACK);
        }
        // 收费日期：该结算单 billDate 的年月日
        block.setChargeDate(this.resolvePatientChargeDate(groupItems));
        Long resolvedPatientId = block.getPatientId();
        boolean hospitalized = false;
        // 命中在院患者集 → 是否住院=是（门诊特有字段）
        if (hospitalizedPatientIds != null && resolvedPatientId != null
            && hospitalizedPatientIds.contains(resolvedPatientId)) {
            hospitalized = true;
        }
        block.setHospitalized(hospitalized);
        if (hospitalized) {
            block.setHospitalizedText(OutpatientDailySettlementConstants.HOSPITALIZED_TEXT_YES);
        } else {
            block.setHospitalizedText(OutpatientDailySettlementConstants.HOSPITALIZED_TEXT_NO);
        }
        return block;
    }

    /**
     * 解析患者分项收费日期（年月日）：取桶内首笔非空 {@code billDate} 的本地日。
     *
     * @param groupItems 该患者窗内流水；可空
     * @return {@code yyyy-MM-dd}；无有效 billDate 时为空串
     */
    private String resolvePatientChargeDate(List<DailySettlementPaymentItemDto> groupItems) {
        // 无流水则无法展示收费日
        if (groupItems == null || groupItems.isEmpty()) {
            return "";
        }
        for (DailySettlementPaymentItemDto item : groupItems) {
            // 跳过空行或缺 billDate，取保序首笔有效收费时刻
            if (item == null || item.getBillDate() == null) {
                continue;
            }
            LocalDate chargeDay = item.getBillDate().toLocalDate();
            return chargeDay.toString();
        }
        return "";
    }

    /**
     * 患者分项剔除医保上传差额（字段置空并从 summaryRows 移除）。
     *
     * @param summary 患者下半区汇总；null 忽略
     */
    private void stripRetailUploadDiffForPatientView(DailySettlementSummaryDto summary) {
        // 空 summary 无需处理
        if (summary == null) {
            return;
        }
        summary.setChsRetailUploadDiffAmount(null);
        List<DailySettlementSummaryRowDto> rows = summary.getSummaryRows();
        // 无扁平行则仅清专用字段即可
        if (rows == null || rows.isEmpty()) {
            return;
        }
        List<DailySettlementSummaryRowDto> kept = new ArrayList<>();
        for (DailySettlementSummaryRowDto row : rows) {
            if (row == null) {
                continue;
            }
            String key = row.getKey();
            // 产品：患者分项不展示上传差额勾稽项
            if (OutpatientDailySettlementConstants.SUMMARY_ROW_KEY_CHS_RETAIL_UPLOAD_DIFF.equals(key)) {
                continue;
            }
            kept.add(row);
        }
        summary.setSummaryRows(kept);
    }
    /**
     * 日结展示汇总结果（上半区 + 下半区）。
     *
     * @param rows    财务类别行
     * @param summary 固定汇总项
     */
    private record DailySettlementDisplayBundle(
        List<DailySettlementChannelRowDto> rows,
        DailySettlementSummaryDto summary) {
    }

    /**
     * 提交请求转领域命令（IF-OP-DCL-03 Pre）。
     *
     * @param request            HTTP 请求
     * @param typeEnum           交账类型 code
     * @param submitterId        提交人 Practitioner 主键
     * @param operatorId         当前操作员用户主键
     * @param selectedPaymentIds 勾选挂载 payment 主键
     * @param locationIds        科室下 location 白名单
     * @param practitionerIds    窗内 enterer 快照
     * @param paymentCount       计入总收入笔数（不含工伤）
     * @param totalIncome        勾选集合日结「总收入」（与预览 handoverSummary 同管线）
     * @return 提交命令
     */
    @Override
    public SubmitCashierSettlementCommand toSubmitCashierSettlementCommand(
        SubmitOutpatientDailySettlementRequest request,
        String typeEnum,
        Long submitterId,
        Long operatorId,
        List<Long> selectedPaymentIds,
        List<Long> locationIds,
        String practitionerIds,
        Integer paymentCount,
        BigDecimal totalIncome) {
        SubmitCashierSettlementCommand command = new SubmitCashierSettlementCommand();
        command.setTypeEnum(typeEnum);
        command.setOrgId(request.getOrgId());
        command.setLocationIds(locationIds);
        command.setLocationId(request.getLocationId());
        command.setSubmitterId(submitterId);
        command.setDateFrom(request.getDateFrom());
        command.setDateTo(request.getDateTo());
        command.setOperatorId(operatorId);
        command.setSelectedPaymentIds(selectedPaymentIds);
        command.setPractitionerIds(practitionerIds);
        command.setPaymentCount(paymentCount);
        command.setTotalIncome(totalIncome);
        return command;
    }

    /**
     * 按勾选 payment 现算日结「总收入」（与 IF-OP-DCL-02 {@code handoverSummary.totalIncome} 同管线）。
     *
     * <p>无费用性质筛、无自付渠道明细：仅复用 {@link #buildDisplayBundle} 产出 summary.totalIncome，
     * 保证交账头表与日结预览「总收入」口径一致（**BR-OP-DCL-011**）。</p>
     *
     * @param lockedItems        提交前锁定的未交账预览行
     * @param selectedPaymentIds 本次勾选挂载 payment 主键
     * @return 展示刻度总收入；空选为 0
     */
    @Override
    public BigDecimal resolveSelectedSettlementTotalIncome(
        List<UnsettledPaymentPreviewItemQueryModel> lockedItems,
        List<Long> selectedPaymentIds) {
        if (selectedPaymentIds == null || selectedPaymentIds.isEmpty()) {
            return MonetaryAmountSupport.scaleDisplay(BigDecimal.ZERO);
        }
        // Pre：仅保留勾选行，与弹窗分批交账集合一致
        List<UnsettledPaymentPreviewItemQueryModel> selectedPreviewItems =
            this.filterLockedItemsBySelectedPaymentIds(lockedItems, selectedPaymentIds);
        List<DailySettlementPaymentItemDto> selectedItems =
            this.buildPaymentItems(selectedPreviewItems, Map.of());
        List<PaymentReconciliationQueryModel> paymentModels =
            this.paymentReconciliationQueryService.findPaymentQueryModelsByIds(selectedPaymentIds);
        Map<Long, PaymentReconciliationQueryModel> paymentById = this.buildPaymentById(paymentModels);
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId =
            this.dailySettlementPaymentDetailLoader.loadChargeItemsByPaymentModels(paymentModels);
        // Pre：expenseProperty=null、finTypeOptions 空列表——总收入不依赖字典行展示，仍走 fin_type 代数和/净额回落
        Map<Long, String> finTypeByChargeItemId =
            this.precomputeFinTypeByChargeItemId(chargeItemsByPaymentId);
        DailySettlementDisplayBundle displayBundle = this.buildDisplayBundle(
            selectedItems,
            null,
            paymentById,
            Map.of(),
            List.of(),
            chargeItemsByPaymentId,
            finTypeByChargeItemId);
        return this.parseSummaryTotalIncome(displayBundle.summary().getTotalIncome());
    }

    /**
     * 全窗一次解析收费父行 fin_type（供合计与患者分项折后扣减复用）。
     *
     * @param chargeItemsByPaymentId paymentId → 收费行；可空
     * @return chargeItemId → fin_type_code；无可解析行时为空 Map
     */
    private Map<Long, String> precomputeFinTypeByChargeItemId(
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId) {
        List<ChargeItem> parentChargeItems = new ArrayList<>();
        // 无收费批则跳过定价解析
        if (chargeItemsByPaymentId == null || chargeItemsByPaymentId.isEmpty()) {
            return Map.of();
        }
        for (List<ChargeItem> chargeItems : chargeItemsByPaymentId.values()) {
            if (chargeItems == null || chargeItems.isEmpty()) {
                continue;
            }
            for (ChargeItem chargeItem : chargeItems) {
                if (chargeItem == null || chargeItem.getId() == null) {
                    continue;
                }
                // 折后扣减只认父行，与 applyDiscountedFinTypeAmounts 同口径
                if (chargeItem.getParentId() != null) {
                    continue;
                }
                parentChargeItems.add(chargeItem);
            }
        }
        if (parentChargeItems.isEmpty()) {
            return Map.of();
        }
        return this.dailySettlementFinTypeAmountLoader.mapFinTypeCodeByChargeItemId(parentChargeItems);
    }

    /**
     * 按勾选 payment 现算头表笔数（不含工伤，与总收入同口径）。
     *
     * @param lockedItems        提交前锁定的未交账预览行
     * @param selectedPaymentIds 本次勾选挂载 payment 主键
     * @return 不含工伤的勾选笔数；空选为 0
     */
    @Override
    public Integer resolveSelectedSettlementPaymentCount(
        List<UnsettledPaymentPreviewItemQueryModel> lockedItems,
        List<Long> selectedPaymentIds) {
        if (selectedPaymentIds == null || selectedPaymentIds.isEmpty()) {
            return 0;
        }
        List<UnsettledPaymentPreviewItemQueryModel> selectedPreviewItems =
            this.filterLockedItemsBySelectedPaymentIds(lockedItems, selectedPaymentIds);
        List<DailySettlementPaymentItemDto> selectedItems =
            this.buildPaymentItems(selectedPreviewItems, Map.of());
        return this.excludeWorkInjuryPaymentItems(selectedItems).size();
    }

    /**
     * 提交结果装配响应（IF-OP-DCL-03 Asm）。
     *
     * @param settlementId 交账头主键
     * @param busNo        交账单号
     * @param paymentCount 计入总收入笔数（不含工伤）
     * @return 提交响应
     */
    @Override
    public SubmitOutpatientDailySettlementResponse toSubmitOutpatientDailySettlementResponse(
        Long settlementId,
        String busNo,
        Integer paymentCount) {
        SubmitOutpatientDailySettlementResponse response = new SubmitOutpatientDailySettlementResponse();
        response.setSettlementId(settlementId);
        response.setBusNo(busNo);
        response.setPaymentCount(paymentCount);
        return response;
    }

    /**
     * 患者分项展示块 → Excel 导出行（一行一结算单；金额展示串转 BigDecimal）。
     *
     * @param patientSummaries 患者分项块（已按 payment 拆）
     * @return 导出行；空入参返回空列表
     */
    @Override
    public List<OutpatientDailySettlementPatientExportRowDto> toPatientExportRows(
        List<OutpatientDailySettlementPatientSummaryDto> patientSummaries) {
        List<OutpatientDailySettlementPatientExportRowDto> rows = new ArrayList<>();
        // 无分项则仅表头，与门诊费用明细空窗同构
        if (patientSummaries == null || patientSummaries.isEmpty()) {
            return rows;
        }
        for (OutpatientDailySettlementPatientSummaryDto block : patientSummaries) {
            // 跳过空块，避免导出行污染
            if (block == null) {
                continue;
            }
            DailySettlementSummaryDto summary = block.getSummary();
            OutpatientDailySettlementPatientExportRowDto row = new OutpatientDailySettlementPatientExportRowDto();
            row.setSeqNo(block.getSeqNo());
            row.setPatientName(block.getPatientName());
            row.setEncounterBusNo(block.getEncounterBusNo());
            row.setPaymentBusNo(block.getPaymentBusNo());
            row.setChargeDate(block.getChargeDate());
            row.setHospitalizedText(block.getHospitalizedText());
            // 金额字段：展示字符串 → BigDecimal，供 POI 写 Number 格；药品按类型拆三列
            if (summary != null) {
                row.setTotalIncome(this.parseExportAmount(summary.getTotalIncome()));
                row.setWechatAmount(this.parseExportAmount(summary.getWechatAmount()));
                row.setAlipayAmount(this.parseExportAmount(summary.getAlipayAmount()));
                row.setOnlineBankAmount(this.parseExportAmount(summary.getOnlineBankAmount()));
                String cashDue = summary.getCashDueAmount();
                // 应交现金缺省回落现金渠道
                if (StringUtils.isEmpty(cashDue)) {
                    cashDue = summary.getCashAmount();
                }
                row.setCashDueAmount(this.parseExportAmount(cashDue));
                row.setWesternMedicineAmount(this.parseExportAmount(summary.getWesternMedicineAmount()));
                row.setChinesePatentMedicineAmount(
                    this.parseExportAmount(summary.getChinesePatentMedicineAmount()));
                row.setChineseHerbalMedicineAmount(
                    this.parseExportAmount(summary.getChineseHerbalMedicineAmount()));
                row.setDiscountAmount(this.parseExportAmount(summary.getDiscountAmount()));
                row.setReceivableAmount(this.parseExportAmount(summary.getReceivableAmount()));
                row.setInsuranceCompensationAmount(
                    this.parseExportAmount(summary.getInsuranceCompensationAmount()));
                row.setInsuranceAccountAmount(this.parseExportAmount(summary.getInsuranceAccountAmount()));
            }
            rows.add(row);
        }
        return rows;
    }

    /**
     * 装配门诊日结患者分项导出响应（文件名+二进制）。
     *
     * @param body     Excel 字节
     * @param rowCount 导出行数
     * @return 导出响应
     */
    @Override
    public ExportOutpatientDailySettlementPatientResponse toExportPatientResponse(byte[] body, int rowCount) {
        ExportOutpatientDailySettlementPatientResponse response =
            new ExportOutpatientDailySettlementPatientResponse();
        String timestamp =
            LocalDateTime.now().format(GeneralSharedConstants.EXPORT_FILE_TIMESTAMP_FORMATTER);
        response.setFileName(OutpatientDailySettlementConstants.EXPORT_FILE_PREFIX + timestamp + ".xlsx");
        response.setContentType(OutpatientDailySettlementConstants.EXPORT_CONTENT_TYPE);
        response.setBody(body);
        response.setRowCount(rowCount);
        return response;
    }

    /**
     * 装配门诊日结汇总导出响应（文件名+二进制）。
     *
     * @param body     Excel 字节
     * @param rowCount 导出行数
     * @return 导出响应
     */
    @Override
    public ExportOutpatientDailySettlementSummaryResponse toExportSummaryResponse(byte[] body, int rowCount) {
        ExportOutpatientDailySettlementSummaryResponse response =
            new ExportOutpatientDailySettlementSummaryResponse();
        String timestamp =
            LocalDateTime.now().format(GeneralSharedConstants.EXPORT_FILE_TIMESTAMP_FORMATTER);
        response.setFileName(
            OutpatientDailySettlementConstants.SUMMARY_EXPORT_FILE_PREFIX + timestamp + ".xlsx");
        response.setContentType(OutpatientDailySettlementConstants.EXPORT_CONTENT_TYPE);
        response.setBody(body);
        response.setRowCount(rowCount);
        return response;
    }

    /**
     * 日结展示金额字符串 → 导出行 BigDecimal；空/「—」→ null（Excel 空格）。
     *
     * @param amountText 展示金额
     * @return 可写数字格的金额；无法解析时为 null
     */
    private BigDecimal parseExportAmount(String amountText) {
        // 空或破折号占位不写 0，避免误导合计
        if (StringUtils.isEmpty(amountText)) {
            return null;
        }
        String cleaned = amountText.trim().replace("元", "").replace(",", "").trim();
        if (StringUtils.isEmpty(cleaned) || "—".equals(cleaned) || "-".equals(cleaned)) {
            return null;
        }
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException ignored) {
            // 非数字原文丢弃，单元格留空
            return null;
        }
    }

    /**
     * 从锁定预览行中筛出本次勾选的 payment 行（保序）。
     *
     * @param lockedItems        提交前锁定的未交账预览行
     * @param selectedPaymentIds 勾选主键
     * @return 勾选子集；入参空时返回空列表
     */
    private List<UnsettledPaymentPreviewItemQueryModel> filterLockedItemsBySelectedPaymentIds(
        List<UnsettledPaymentPreviewItemQueryModel> lockedItems,
        List<Long> selectedPaymentIds) {
        List<UnsettledPaymentPreviewItemQueryModel> selected = new ArrayList<>();
        if (lockedItems == null || selectedPaymentIds == null || selectedPaymentIds.isEmpty()) {
            return selected;
        }
        Set<Long> selectedSet = new LinkedHashSet<>(selectedPaymentIds);
        for (UnsettledPaymentPreviewItemQueryModel item : lockedItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            if (!selectedSet.contains(item.getPaymentId())) {
                continue;
            }
            selected.add(item);
        }
        return selected;
    }

    /**
     * 解析日结 summary 总收入展示串为落库 BigDecimal（展示 2 位刻度）。
     *
     * @param totalIncomeText {@link DailySettlementSummaryDto#getTotalIncome()} 两位小数字符串
     * @return 展示刻度金额；空串为 0
     */
    private BigDecimal parseSummaryTotalIncome(String totalIncomeText) {
        if (StringUtils.isEmpty(totalIncomeText)) {
            return MonetaryAmountSupport.scaleDisplay(BigDecimal.ZERO);
        }
        return MonetaryAmountSupport.scaleDisplay(new BigDecimal(totalIncomeText.trim()));
    }

    /**
     * 未交账预览行转日结候选 DTO，并解析医保费用性质标记。
     *
     * @param previewItems               领域预览行
     * @param insuranceByContractBusNo   合同 bus_no → 是否医保
     * @return 候选 payment 行；previewItems 为 null 时返回空列表
     */
    private List<DailySettlementPaymentItemDto> buildPaymentItems(
        List<UnsettledPaymentPreviewItemQueryModel> previewItems,
        Map<String, Boolean> insuranceByContractBusNo) {
        List<DailySettlementPaymentItemDto> items = new ArrayList<>();
        if (previewItems == null) {
            return items;
        }
        for (UnsettledPaymentPreviewItemQueryModel previewItem : previewItems) {
            if (previewItem == null) {
                continue;
            }
            DailySettlementPaymentItemDto item = new DailySettlementPaymentItemDto();
            item.setPaymentId(previewItem.getPaymentId());
            item.setPaymentNo(previewItem.getPaymentNo());
            item.setKindEnum(previewItem.getKindEnum());
            item.setStatusEnum(previewItem.getStatusEnum());
            item.setBillDate(previewItem.getBillDate());
            item.setPaymentEnum(previewItem.getPaymentEnum());
            item.setRelationId(previewItem.getRelationId());
            item.setTenderedAmount(previewItem.getTenderedAmount());
            item.setReturnedAmount(previewItem.getReturnedAmount());
            item.setNetAmount(previewItem.getNetAmount());
            item.setContractNo(previewItem.getContractNo());
            boolean hasInsurance = this.resolveInsuranceFlag(previewItem.getContractNo(), insuranceByContractBusNo);
            item.setHasInsurance(hasInsurance);
            items.add(item);
        }
        return items;
    }

    /**
     * 解析 payment 是否医保费用性质：优先批量预载 map，否则回落 fin_contract 判定。
     *
     * @param contractBusNo              payment.contract_no
     * @param insuranceByContractBusNo   合同 bus_no → 是否医保
     * @return 是否医保口径
     */
    private boolean resolveInsuranceFlag(String contractBusNo, Map<String, Boolean> insuranceByContractBusNo) {
        if (insuranceByContractBusNo != null && StringUtils.isNotEmpty(contractBusNo)) {
            Boolean flag = insuranceByContractBusNo.get(contractBusNo.trim());
            if (flag != null) {
                return flag;
            }
        }
        return this.contractExpenseNatureAssembler.isInsuranceContractBusNo(contractBusNo);
    }

    /**
     * 按费用性质展示过滤 payment 行（BR-OP-DCL-009；仅影响 rows/summary，不改 paymentCount）。
     *
     * <p>下拉值为 {@code fin_contract.bus_no} 时：自费类合同展示全部非医保判定流水（含 {@code contract_no} 为空）；
     * 医保类合同仍按 payment {@code contract_no} 与所选 bus_no 精确匹配。</p>
     *
     * @param items            候选 payment 行
     * @param expenseProperty  费用性质筛选项（{@code selfPay}/{@code insurance} 或 fin_contract.bus_no）
     * @return 展示用子集
     */
    private List<DailySettlementPaymentItemDto> filterItemsByExpenseProperty(
        List<DailySettlementPaymentItemDto> items,
        String expenseProperty) {
        if (StringUtils.isEmpty(expenseProperty)) {
            // 未选费用性质：展示全量候选，与交账提交口径一致
            return items;
        }
        String normalizedExpenseProperty = expenseProperty.trim();
        List<DailySettlementPaymentItemDto> filtered = new ArrayList<>();
        boolean selectedContractIsInsurance = false;
        boolean selectedContractResolved = false;
        if (!OutpatientDailySettlementConstants.EXPENSE_SELF_PAY.equals(normalizedExpenseProperty)
            && !OutpatientDailySettlementConstants.EXPENSE_INSURANCE.equals(normalizedExpenseProperty)) {
            // 下拉选中 fin_contract.bus_no 时，先解析该合同是否医保口径
            selectedContractIsInsurance =
                this.contractExpenseNatureAssembler.isInsuranceContractBusNo(normalizedExpenseProperty);
            selectedContractResolved = true;
        }
        for (DailySettlementPaymentItemDto item : items) {
            if (item == null) {
                continue;
            }
            boolean hasInsurance = false;
            if (item.getHasInsurance() != null) {
                hasInsurance = item.getHasInsurance();
            }
            if (OutpatientDailySettlementConstants.EXPENSE_SELF_PAY.equals(normalizedExpenseProperty)) {
                // 自费筛选项：排除 fin_contract 判定为医保的 payment
                if (!hasInsurance) {
                    filtered.add(item);
                }
                continue;
            }
            if (OutpatientDailySettlementConstants.EXPENSE_INSURANCE.equals(normalizedExpenseProperty)) {
                // 医保筛选项：仅保留 fin_contract 判定为医保的 payment
                if (hasInsurance) {
                    filtered.add(item);
                }
                continue;
            }
            if (selectedContractResolved && !selectedContractIsInsurance) {
                // 自费类 fin_contract：展示全部非医保流水，避免 contract_no 为空时被误排除
                if (!hasInsurance) {
                    filtered.add(item);
                }
                continue;
            }
            String contractBusNo = item.getContractNo();
            if (contractBusNo != null && normalizedExpenseProperty.equals(contractBusNo.trim())) {
                // 医保类 fin_contract：payment.contract_no 须与所选 bus_no 一致
                filtered.add(item);
            }
        }
        return filtered;
    }

    /**
     * 按自付子明细汇总业务渠道金额（BR-OP-DCL-008）；逆向 UN_PAY 明细取负。
     *
     * @param displayItems            展示过滤后的候选行
     * @param recDetailsByPaymentId   paymentId → 自付子明细
     * @return 渠道展示名 → 带符号净额
     */
    private Map<String, BigDecimal> aggregateChannelAmounts(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId) {
        Map<String, BigDecimal> channelAmounts = new LinkedHashMap<>();
        if (displayItems == null || recDetailsByPaymentId == null) {
            return channelAmounts;
        }
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            List<PaymentRecDetailQueryModel> details = recDetailsByPaymentId.get(item.getPaymentId());
            if (details == null) {
                continue;
            }
            for (PaymentRecDetailQueryModel detail : details) {
                if (detail == null || this.isInsurancePayChannel(detail.getPayEnum())) {
                    // 医保 fund/acct 渠道不在自付渠道区汇总，避免与 fin_contract 口径重复
                    continue;
                }
                // 折扣旁证不进自付渠道小计（BR-OP-DCL-031）
                String detailPayEnum = detail.getPayEnum();
                if (detailPayEnum != null) {
                    detailPayEnum = detailPayEnum.trim();
                }
                if (PaymentChannel.DISCOUNT.getCode().equals(detailPayEnum)) {
                    continue;
                }
                String category =
                    this.paymentChannelDisplayAssembler.resolveDailySettlementSelfPayCategory(detail.getPayEnum());
                if (StringUtils.isEmpty(category)) {
                    // 展示名缺失时回落原始 pay_enum，避免金额丢失
                    category = detail.getPayEnum();
                }
                BigDecimal lineAmount = this.resolveSignedDetailNetAmount(detail, item);
                BigDecimal existing = channelAmounts.get(category);
                if (existing == null) {
                    existing = BigDecimal.ZERO;
                }
                channelAmounts.put(category, existing.add(lineAmount));
            }
        }
        return channelAmounts;
    }

    /**
     * 汇总收费折扣旁证净额（BR-OP-DCL-031）：Σ {@code pay_enum=DISCOUNT}；无旁证时为 0。
     *
     * @param displayItems          展示过滤后的候选行
     * @param recDetailsByPaymentId paymentId → 子明细
     * @return 折扣合计（带符号）
     */
    private BigDecimal sumDiscountChannelAmount(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId
    ) {
        BigDecimal total = BigDecimal.ZERO;
        if (displayItems == null || recDetailsByPaymentId == null) {
            return total;
        }
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            List<PaymentRecDetailQueryModel> details = recDetailsByPaymentId.get(item.getPaymentId());
            if (details == null) {
                continue;
            }
            for (PaymentRecDetailQueryModel detail : details) {
                if (detail == null || StringUtils.isEmpty(detail.getPayEnum())) {
                    continue;
                }
                // 仅累加 DISCOUNT 旁证
                if (!PaymentChannel.DISCOUNT.getCode().equals(detail.getPayEnum().trim())) {
                    continue;
                }
                total = total.add(this.resolveSignedDetailNetAmount(detail, item));
            }
        }
        return total;
    }

    /**
     * 日结折扣合计（**BR-OP-DCL-031**）：优先 Σ DISCOUNT 旁证，否则支付头
     * {@code cashier_discount_amount}；二者均为 0 时再回落收费行优惠差额（折率旧数）。
     *
     * <p>与费用明细页脚 {@code BR-OP-FDT-018} / {@code resolvePaymentCashierDiscountAbs} 同向，
     * 避免抹零单头有优惠、旁证未落时日结折扣为 0、费用明细实收对不上。</p>
     *
     * @param displayItems           展示过滤后的候选行
     * @param recDetailsByPaymentId  paymentId → 子明细
     * @param chargeItemsByPaymentId paymentId → 收费行
     * @param paymentById            paymentId → 支付头（头优惠回落）
     * @return 折扣合计（带符号）
     */
    private BigDecimal resolveDiscountTotalAmount(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId,
        Map<Long, PaymentReconciliationQueryModel> paymentById
    ) {
        // Pre：旁证优先（与改前同路径，不增 IO）
        BigDecimal recTotal = this.sumDiscountChannelAmount(displayItems, recDetailsByPaymentId);
        if (recTotal.compareTo(BigDecimal.ZERO) != 0) {
            return recTotal;
        }
        // Pre：旁证为 0 时仅读已装载支付头（内存），禁止再扫明细/打库
        BigDecimal headTotal = this.sumPaymentCashierDiscountHeadOnly(displayItems, paymentById);
        if (headTotal.compareTo(BigDecimal.ZERO) != 0) {
            return headTotal;
        }
        // 历史折率且头/旁证皆空：回落行差额
        return this.sumChargeItemDiscountGapAmount(displayItems, chargeItemsByPaymentId);
    }

    /**
     * 按支付去重汇总支付头 {@code cashier_discount_amount}（不读 DISCOUNT 明细；退费取负）。
     *
     * @param displayItems 展示过滤后的候选行
     * @param paymentById  paymentId → 支付头（须已预载）
     * @return 带符号头优惠合计
     */
    private BigDecimal sumPaymentCashierDiscountHeadOnly(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById
    ) {
        BigDecimal total = BigDecimal.ZERO;
        if (displayItems == null || paymentById == null) {
            return total;
        }
        LinkedHashSet<Long> seenPaymentIds = new LinkedHashSet<>();
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            if (!seenPaymentIds.add(item.getPaymentId())) {
                continue;
            }
            PaymentReconciliationQueryModel payment = paymentById.get(item.getPaymentId());
            if (payment == null || payment.getCashierDiscountAmount() == null) {
                continue;
            }
            BigDecimal absDiscount =
                MonetaryAmountSupport.scaleSettle(payment.getCashierDiscountAmount().abs());
            if (absDiscount.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (this.isReversePayment(item)) {
                total = total.add(absDiscount.negate());
            } else {
                total = total.add(absDiscount);
            }
        }
        return total;
    }

    /**
     * 按收费行汇总优惠差额：{@code |售价| − |折后应收|}；未命中折扣配置的行差额为 0。
     *
     * @param displayItems           展示过滤后的候选行
     * @param chargeItemsByPaymentId paymentId → 收费行
     * @return 优惠差额合计（带符号）
     */
    private BigDecimal sumChargeItemDiscountGapAmount(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId
    ) {
        BigDecimal total = BigDecimal.ZERO;
        if (displayItems == null || chargeItemsByPaymentId == null) {
            // 无展示行或未装载收费项：优惠合计按 0
            return total;
        }
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            List<ChargeItem> chargeItems = chargeItemsByPaymentId.get(item.getPaymentId());
            if (chargeItems == null) {
                continue;
            }
            for (ChargeItem chargeItem : chargeItems) {
                if (chargeItem == null) {
                    continue;
                }
                if (chargeItem.getParentId() != null) {
                    // 子项不单独计优惠，只认父行
                    continue;
                }
                BigDecimal gap = this.resolveChargeItemDiscountGap(chargeItem);
                if (gap.compareTo(BigDecimal.ZERO) <= 0) {
                    // 未配折扣或未落折后应收：本行不计入
                    continue;
                }
                if (this.isReversePayment(item)) {
                    // 逆向退费：优惠冲减取负，与 DISCOUNT 旁证符号一致
                    total = total.add(gap.negate());
                } else {
                    total = total.add(gap);
                }
            }
        }
        return total;
    }

    /**
     * 单行优惠差额（非负）：配了折扣则折后应收小于售价；未配则两值相同、差额 0。
     *
     * @param chargeItem 收费明细
     * @return 非负优惠差额
     */
    private BigDecimal resolveChargeItemDiscountGap(ChargeItem chargeItem) {
        BigDecimal originalAbs = MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice()).abs();
        BigDecimal receivableAbs = originalAbs;
        if (chargeItem.getDiscountAmount() != null) {
            // 折后应收已落库：未配折扣时与售价相同，配了才小于售价
            receivableAbs = chargeItem.getDiscountAmount().abs();
        }
        BigDecimal gap = originalAbs.subtract(receivableAbs);
        if (gap.compareTo(BigDecimal.ZERO) > 0) {
            // 仅命中折扣配置的行产生优惠
            return gap;
        }
        return BigDecimal.ZERO;
    }

    /**
     * 将上半区 fin_type 从快照原价扣成折后（**BR-OP-DCL-010 / 031**）。
     *
     * <p>折率路径：按行 {@code |total_price|−|discount_amount|} 扣对应 fin_type。
     * 金额/抹零：行价不改、行差额为 0，须再按支付头/DISCOUNT 旁证超出行差额的部分扣上半区，
     * 否则总收入仍为原价却又 {@code 应收=总收入+折扣} 算多（如 220+10=230）。
     * 支付头剩余按本笔父行 {@code |total_price|} 占比扣到 fin_type（仅日结上半区勾稽，不改账单行）。</p>
     *
     * @param finTypeAmounts              上半区累加器（就地改为折后）
     * @param displayItems                展示过滤后的候选行
     * @param chargeItemsByPaymentId      paymentId → 收费行
     * @param recDetailsByPaymentId       paymentId → 子明细（DISCOUNT 旁证）
     * @param paymentById                 payment 读模型（cashier_discount_amount 回落）
     * @param finTypeByChargeItemIdShared 全窗预解析 fin_type；空则本批现算定价锚点
     */
    private void applyDiscountedFinTypeAmounts(
        Map<String, BigDecimal> finTypeAmounts,
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, String> finTypeByChargeItemIdShared
    ) {
        if (finTypeAmounts == null || finTypeAmounts.isEmpty()) {
            // 无上半区则无需扣减
            return;
        }
        if (displayItems == null || chargeItemsByPaymentId == null || chargeItemsByPaymentId.isEmpty()) {
            // 未装载收费行时保持快照原价，避免误把上半区扣成 0
            return;
        }
        List<ChargeItem> allChargeItems = new ArrayList<>();
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            List<ChargeItem> chargeItems = chargeItemsByPaymentId.get(item.getPaymentId());
            if (chargeItems == null) {
                continue;
            }
            for (ChargeItem chargeItem : chargeItems) {
                if (chargeItem == null || chargeItem.getId() == null) {
                    continue;
                }
                if (chargeItem.getParentId() != null) {
                    // 收集 fin_type 映射只认父行
                    continue;
                }
                allChargeItems.add(chargeItem);
            }
        }
        if (allChargeItems.isEmpty()) {
            // 窗内无父行收费项：上半区保持快照
            return;
        }
        Map<Long, String> finTypeByChargeItemId;
        // 有全窗预解析则复用，避免患者分项按单反复打定价表
        if (finTypeByChargeItemIdShared != null && !finTypeByChargeItemIdShared.isEmpty()) {
            finTypeByChargeItemId = finTypeByChargeItemIdShared;
        } else {
            finTypeByChargeItemId =
                this.dailySettlementFinTypeAmountLoader.mapFinTypeCodeByChargeItemId(allChargeItems);
        }
        // Pre：逐支付累计已按行扣掉的优惠绝对值，供抹零剩余扣减防双重扣
        Map<Long, BigDecimal> lineGapAbsByPaymentId = new HashMap<>();
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            List<ChargeItem> chargeItems = chargeItemsByPaymentId.get(item.getPaymentId());
            if (chargeItems == null) {
                continue;
            }
            for (ChargeItem chargeItem : chargeItems) {
                if (chargeItem == null || chargeItem.getId() == null) {
                    continue;
                }
                if (chargeItem.getParentId() != null) {
                    // 子项优惠已含在父行，避免重复扣减上半区
                    continue;
                }
                BigDecimal gap = this.resolveChargeItemDiscountGap(chargeItem);
                if (gap.compareTo(BigDecimal.ZERO) <= 0) {
                    // 未配折扣的行不扣上半区
                    continue;
                }
                String finTypeCode = finTypeByChargeItemId.get(chargeItem.getId());
                if (StringUtils.isEmpty(finTypeCode)) {
                    // 无法归类则不扣，避免误伤其它 fin_type
                    continue;
                }
                BigDecimal signedGap = gap;
                if (this.isReversePayment(item)) {
                    // 逆向退费：优惠冲减取负，与快照退费符号一致
                    signedGap = gap.negate();
                }
                BigDecimal existing = finTypeAmounts.get(finTypeCode);
                if (existing == null) {
                    // 快照未出现该分类时从 0 扣，避免丢差额
                    existing = BigDecimal.ZERO;
                }
                // 原价快照减去优惠差额得到折后分项
                finTypeAmounts.put(finTypeCode, existing.subtract(signedGap));
                BigDecimal gapAbsAccumulated = lineGapAbsByPaymentId.get(item.getPaymentId());
                if (gapAbsAccumulated == null) {
                    lineGapAbsByPaymentId.put(item.getPaymentId(), gap);
                } else {
                    lineGapAbsByPaymentId.put(item.getPaymentId(), gapAbsAccumulated.add(gap));
                }
            }
        }
        // Asm：抹零/金额路径行差额为 0，补扣支付头/DISCOUNT 超出行差额的部分
        this.applyPaymentHeadDiscountRemainderToFinTypes(
            finTypeAmounts,
            displayItems,
            chargeItemsByPaymentId,
            recDetailsByPaymentId,
            paymentById,
            finTypeByChargeItemId,
            lineGapAbsByPaymentId);
    }

    /**
     * 支付头/DISCOUNT 优惠超出行差额的部分扣入上半区 fin_type（金额/抹零勾稽，**BR-OP-DCL-031**）。
     *
     * <p>折率单行差额已≈支付头，剩余≈0 不改数。抹零单行差额为 0，剩余=整笔优惠，
     * 按本笔父行售价占比扣到各 fin_type，使总收入=折后、应收=总收入+折扣=原价。
     * 此为<strong>日结展示勾稽</strong>分摊：不改收费行价，亦非收费侧「摊行」
     * （收费金额/抹零仍只落支付头，见 **BR-OPC-029**）；上半区药/耗等分类数字可能被占比扣到。</p>
     *
     * <p><strong>末行尾差</strong>：前行 HALF_UP 后已分摊之和可超过 remainder，末行 share 为负；
     * 负向份额必须回写入账（对对应 fin_type 加回），禁止因 {@code share≤0} 跳过导致上半区多扣、
     * 总收入少于渠道+医保（现场曾见差 0.02）。仅跳过恰好为 0 的份额。</p>
     *
     * @param finTypeAmounts         上半区累加器
     * @param displayItems           展示行
     * @param chargeItemsByPaymentId 收费行
     * @param recDetailsByPaymentId  子明细
     * @param paymentById            支付头
     * @param finTypeByChargeItemId  收费行 → fin_type
     * @param lineGapAbsByPaymentId  本支付已按行扣掉的优惠绝对值
     */
    private void applyPaymentHeadDiscountRemainderToFinTypes(
        Map<String, BigDecimal> finTypeAmounts,
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, String> finTypeByChargeItemId,
        Map<Long, BigDecimal> lineGapAbsByPaymentId
    ) {
        if (displayItems == null || displayItems.isEmpty()) {
            return;
        }
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            Long paymentId = item.getPaymentId();
            BigDecimal headAbs = this.resolvePaymentDiscountHeadAbs(
                paymentId, recDetailsByPaymentId, paymentById);
            // 本支付无支付头/旁证优惠：跳过
            if (headAbs.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal lineGapAbs = BigDecimal.ZERO;
            if (lineGapAbsByPaymentId != null && lineGapAbsByPaymentId.get(paymentId) != null) {
                lineGapAbs = lineGapAbsByPaymentId.get(paymentId);
            }
            BigDecimal remainder = MonetaryAmountSupport.scaleSettle(headAbs.subtract(lineGapAbs));
            // 折率路径行差额已覆盖支付头：无需再扣
            if (remainder.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            List<ChargeItem> chargeItems = null;
            if (chargeItemsByPaymentId != null) {
                chargeItems = chargeItemsByPaymentId.get(paymentId);
            }
            if (chargeItems == null || chargeItems.isEmpty()) {
                continue;
            }
            List<ChargeItem> parentRows = new ArrayList<>();
            BigDecimal originalCap = BigDecimal.ZERO;
            for (ChargeItem chargeItem : chargeItems) {
                if (chargeItem == null || chargeItem.getId() == null || chargeItem.getParentId() != null) {
                    continue;
                }
                String finTypeCode = null;
                if (finTypeByChargeItemId != null) {
                    finTypeCode = finTypeByChargeItemId.get(chargeItem.getId());
                }
                // 无法归 fin_type 的行不参与占比，避免扣到未知桶
                if (StringUtils.isEmpty(finTypeCode)) {
                    continue;
                }
                parentRows.add(chargeItem);
                originalCap = originalCap.add(
                    MonetaryAmountSupport.scaleSettle(
                        MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice()).abs()));
            }
            if (parentRows.isEmpty() || originalCap.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            // 防御：剩余优惠超过可参与原价时封顶
            if (remainder.compareTo(originalCap) > 0) {
                remainder = originalCap;
            }
            BigDecimal allocated = BigDecimal.ZERO;
            for (int i = 0; i < parentRows.size(); i++) {
                ChargeItem chargeItem = parentRows.get(i);
                BigDecimal originalAbs = MonetaryAmountSupport.scaleSettle(
                    MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice()).abs());
                BigDecimal share;
                // 末行吃剩余（可为负）：对冲前行 HALF_UP 溢出，保证 Σshare=remainder
                if (i == parentRows.size() - 1) {
                    share = MonetaryAmountSupport.scaleSettle(remainder.subtract(allocated));
                } else {
                    share = MonetaryAmountSupport.scaleSettle(
                        remainder.multiply(originalAbs).divide(originalCap, 6, RoundingMode.HALF_UP));
                    allocated = allocated.add(share);
                }
                // 仅跳过 0；负向末行尾差必须扣入（加回对应 fin_type），否则总收入少分
                if (share.compareTo(BigDecimal.ZERO) == 0) {
                    continue;
                }
                String finTypeCode = finTypeByChargeItemId.get(chargeItem.getId());
                BigDecimal signedShare = share;
                // 逆向 UN_PAY：优惠冲减取负，与快照退费符号同向
                if (this.isReversePayment(item)) {
                    signedShare = share.negate();
                }
                BigDecimal existing = finTypeAmounts.get(finTypeCode);
                if (existing == null) {
                    existing = BigDecimal.ZERO;
                }
                finTypeAmounts.put(finTypeCode, existing.subtract(signedShare));
            }
        }
    }

    /**
     * 解析单笔支付优惠绝对值：优先 Σ DISCOUNT 旁证，否则支付头 {@code cashier_discount_amount}。
     *
     * @param paymentId             支付主键
     * @param recDetailsByPaymentId 子明细
     * @param paymentById           支付头
     * @return 非负优惠额；无则为 0
     */
    private BigDecimal resolvePaymentDiscountHeadAbs(
        Long paymentId,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        Map<Long, PaymentReconciliationQueryModel> paymentById
    ) {
        BigDecimal detailSum = BigDecimal.ZERO;
        if (recDetailsByPaymentId != null && paymentId != null) {
            List<PaymentRecDetailQueryModel> details = recDetailsByPaymentId.get(paymentId);
            if (details != null) {
                for (PaymentRecDetailQueryModel detail : details) {
                    if (detail == null || StringUtils.isEmpty(detail.getPayEnum())) {
                        continue;
                    }
                    if (!PaymentChannel.DISCOUNT.getCode().equals(detail.getPayEnum().trim())) {
                        continue;
                    }
                    // 旁证净额取绝对值累加（退费符号由上半区扣减时统一处理）
                    detailSum = detailSum.add(this.resolveDetailNetAmount(detail).abs());
                }
            }
        }
        if (detailSum.compareTo(BigDecimal.ZERO) > 0) {
            return MonetaryAmountSupport.scaleSettle(detailSum);
        }
        if (paymentById == null || paymentId == null) {
            return BigDecimal.ZERO;
        }
        PaymentReconciliationQueryModel payment = paymentById.get(paymentId);
        if (payment == null || payment.getCashierDiscountAmount() == null) {
            return BigDecimal.ZERO;
        }
        return MonetaryAmountSupport.scaleSettle(payment.getCashierDiscountAmount().abs());
    }

    /**
     * 判定 pay_enum 是否为医保基金/个账渠道（须从自付渠道汇总中排除）。
     *
     * @param payEnum 子明细支付渠道 code
     * @return 是否医保枚举渠道
     */
    private boolean isInsurancePayChannel(String payEnum) {
        if (StringUtils.isEmpty(payEnum)) {
            return false;
        }
        PaymentChannel channel = PaymentChannel.fromCode(payEnum.trim());
        if (channel == null) {
            return false;
        }
        if (PaymentChannel.INSURANCE_FUND.equals(channel)) {
            return true;
        }
        return PaymentChannel.INSURANCE_ACCT.equals(channel);
    }

    /**
     * 子明细净额：实收减已退（同条明细内的部分退还）。
     *
     * @param detail 自付子明细
     * @return 非负或部分退还后的净额
     */
    private BigDecimal resolveDetailNetAmount(PaymentRecDetailQueryModel detail) {
        BigDecimal amount = detail.getAmount();
        if (amount == null) {
            amount = BigDecimal.ZERO;
        }
        BigDecimal returnAmount = detail.getReturnAmount();
        if (returnAmount == null) {
            returnAmount = BigDecimal.ZERO;
        }
        return amount.subtract(returnAmount);
    }

    /**
     * 子明细带符号净额：逆向退费单（UN_PAY）在渠道/现金汇总中取负（BR-OP-DCL-011）。
     *
     * @param detail 自付子明细
     * @param item   所属 payment 候选行
     * @return 带符号行净额
     */
    private BigDecimal resolveSignedDetailNetAmount(
        PaymentRecDetailQueryModel detail,
        DailySettlementPaymentItemDto item) {
        BigDecimal lineAmount = this.resolveDetailNetAmount(detail);
        if (this.isReversePayment(item)) {
            // 逆向退费：现金/渠道流出，与正向收费代数和抵净
            return lineAmount.abs().negate();
        }
        return lineAmount;
    }

    /**
     * 是否逆向退费 payment（relationId / UN_PAY / REFUNDED；与费用明细 **BR-OP-FDT-012** 一致）。
     *
     * @param item 候选 payment 行
     * @return 是否逆向退费单
     */
    private boolean isReversePayment(DailySettlementPaymentItemDto item) {
        if (item == null) {
            return false;
        }
        return DailySettlementRefundPaymentRules.isRefundPaymentForSettlement(
            item.getPaymentEnum(),
            item.getRelationId(),
            item.getStatusEnum());
    }

    /**
     * fin_type 字典顺序装配上半区展示行（排除已废止挂号费 1011，号源金额已归并诊察费 1012）。
     *
     * @param finTypeOptions  fin_type_code 字典项
     * @param finTypeAmounts  typeCode → 带符号合计
     * @return 上半区行；finTypeOptions 为 null 时返回空列表
     */
    private List<DailySettlementChannelRowDto> toFinTypeRows(
        List<OptionDto> finTypeOptions,
        Map<String, BigDecimal> finTypeAmounts) {
        List<DailySettlementChannelRowDto> rows = new ArrayList<>();
        if (finTypeOptions == null) {
            return rows;
        }
        for (OptionDto option : finTypeOptions) {
            if (option == null || StringUtils.isEmpty(option.getValue())) {
                continue;
            }
            String typeCode = option.getValue().trim();
            if (DailySettlementSharedConstants.DEPRECATED_REGISTRATION_FEE_FIN_TYPE_CODE.equals(typeCode)) {
                continue;
            }
            if (DailySettlementSharedConstants.PHYSICAL_EXAM_FIN_TYPE_CODE.equals(typeCode)) {
                continue;
            }
            BigDecimal amount = BigDecimal.ZERO;
            if (finTypeAmounts != null) {
                BigDecimal resolved = finTypeAmounts.get(typeCode);
                if (resolved != null) {
                    amount = resolved;
                }
            }
            DailySettlementChannelRowDto row = new DailySettlementChannelRowDto();
            row.setCategoryCode(typeCode);
            row.setCategory(option.getLabel());
            row.setAmount(this.formatAmount(amount));
            row.setUnit(OutpatientDailySettlementConstants.AMOUNT_UNIT_YUAN);
            rows.add(row);
        }
        return rows;
    }

    /**
     * 历史挂号费 fin_type（1011）归并至诊察费（1012），并从 map 移除废止码（BR-OP-DCL-010）。
     *
     * @param finTypeAmounts fin_type_code → 合计（原地修改）
     */
    private void mergeDeprecatedRegistrationIntoConsultation(Map<String, BigDecimal> finTypeAmounts) {
        if (finTypeAmounts == null || finTypeAmounts.isEmpty()) {
            return;
        }
        BigDecimal legacyRegistrationAmount =
            finTypeAmounts.remove(DailySettlementSharedConstants.DEPRECATED_REGISTRATION_FEE_FIN_TYPE_CODE);
        if (legacyRegistrationAmount == null) {
            return;
        }
        BigDecimal consultationAmount =
            finTypeAmounts.get(DailySettlementSharedConstants.CONSULTATION_FEE_FIN_TYPE_CODE);
        if (consultationAmount == null) {
            consultationAmount = BigDecimal.ZERO;
        }
        finTypeAmounts.put(
            DailySettlementSharedConstants.CONSULTATION_FEE_FIN_TYPE_CODE,
            consultationAmount.add(legacyRegistrationAmount));
    }

    /**
     * 体检 fin_type（9999）不计入门诊日结总收入与上半区。
     *
     * @param finTypeAmounts fin_type_code → 合计（原地修改）
     */
    private void removePhysicalExamFinTypeAmount(Map<String, BigDecimal> finTypeAmounts) {
        if (finTypeAmounts == null || finTypeAmounts.isEmpty()) {
            return;
        }
        finTypeAmounts.remove(DailySettlementSharedConstants.PHYSICAL_EXAM_FIN_TYPE_CODE);
    }

    /**
     * payment 读模型列表转 id 索引，供展示子集与 enrichment 对齐。
     *
     * @param paymentModels 同日窗 payment 读模型
     * @return paymentId → 读模型
     */
    private Map<Long, PaymentReconciliationQueryModel> buildPaymentById(List<PaymentReconciliationQueryModel> paymentModels) {
        Map<Long, PaymentReconciliationQueryModel> result = new HashMap<>();
        if (paymentModels == null) {
            return result;
        }
        for (PaymentReconciliationQueryModel paymentModel : paymentModels) {
            if (paymentModel != null && paymentModel.getId() != null) {
                result.put(paymentModel.getId(), paymentModel);
            }
        }
        return result;
    }

    /**
     * 将费用性质过滤后的行收窄至同日窗 payment 读模型范围内，避免 enrichment 脏 id。
     *
     * @param displayItems 费用性质过滤后的候选行
     * @param paymentIds   同日窗 payment 主键集合
     * @return 可 enrich 的展示行
     */
    private List<DailySettlementPaymentItemDto> filterDisplayItemsInPaymentScope(
        List<DailySettlementPaymentItemDto> displayItems,
        Set<Long> paymentIds) {
        List<DailySettlementPaymentItemDto> filtered = new ArrayList<>();
        if (displayItems == null || paymentIds == null || paymentIds.isEmpty()) {
            return filtered;
        }
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            if (paymentIds.contains(item.getPaymentId())) {
                filtered.add(item);
            }
        }
        return filtered;
    }

    /**
     * 按展示行顺序提取去重后的 payment 读模型，供 fin_type enrich 与快照批量加载。
     *
     * @param displayItems 展示用候选行
     * @param paymentById  paymentId → 读模型
     * @return 与展示行对应的读模型列表（顺序与首次出现一致）
     */
    private List<PaymentReconciliationQueryModel> filterPaymentModelsForDisplayItems(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        List<PaymentReconciliationQueryModel> result = new ArrayList<>();
        if (displayItems == null || paymentById == null) {
            return result;
        }
        Set<Long> added = new LinkedHashSet<>();
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            if (added.contains(item.getPaymentId())) {
                continue;
            }
            PaymentReconciliationQueryModel paymentModel = paymentById.get(item.getPaymentId());
            if (paymentModel != null) {
                result.add(paymentModel);
                added.add(item.getPaymentId());
            }
        }
        return result;
    }

    /**
     * 日结汇总排除工伤合同 payment（总收入 / fin_type / 渠道 / 费用性质均不含）。
     *
     * @param items 展示行
     * @return 剔除工伤后的列表；入参空时原样或空列表
     */
    private List<DailySettlementPaymentItemDto> excludeWorkInjuryPaymentItems(
        List<DailySettlementPaymentItemDto> items) {
        if (items == null) {
            return List.of();
        }
        if (items.isEmpty()) {
            return items;
        }
        Set<String> contractBusNos = this.collectContractBusNosFromPaymentItems(items);
        Map<String, Boolean> workInjuryByBusNo =
            this.contractExpenseNatureAssembler.mapWorkInjuryFlagByContractBusNoIn(contractBusNos);
        if (workInjuryByBusNo == null || workInjuryByBusNo.isEmpty()) {
            return items;
        }
        List<DailySettlementPaymentItemDto> filtered = new ArrayList<>(items.size());
        for (DailySettlementPaymentItemDto item : items) {
            if (item == null) {
                continue;
            }
            String contractBusNo = item.getContractNo();
            if (contractBusNo != null) {
                contractBusNo = contractBusNo.trim();
            }
            // 工伤合同整笔剔除主汇总
            if (StringUtils.isNotEmpty(contractBusNo)
                && Boolean.TRUE.equals(workInjuryByBusNo.get(contractBusNo))) {
                continue;
            }
            filtered.add(item);
        }
        return filtered;
    }

    /**
     * 仅保留工伤合同 payment（供独立统计块；与 {@link #excludeWorkInjuryPaymentItems} 互为补集）。
     *
     * @param items 展示行
     * @return 工伤 payment 列表；无则空列表
     */
    private List<DailySettlementPaymentItemDto> filterWorkInjuryPaymentItems(
        List<DailySettlementPaymentItemDto> items) {
        if (items == null || items.isEmpty()) {
            return List.of();
        }
        Set<String> contractBusNos = this.collectContractBusNosFromPaymentItems(items);
        Map<String, Boolean> workInjuryByBusNo =
            this.contractExpenseNatureAssembler.mapWorkInjuryFlagByContractBusNoIn(contractBusNos);
        if (workInjuryByBusNo == null || workInjuryByBusNo.isEmpty()) {
            return List.of();
        }
        List<DailySettlementPaymentItemDto> filtered = new ArrayList<>();
        for (DailySettlementPaymentItemDto item : items) {
            if (item == null) {
                continue;
            }
            String contractBusNo = item.getContractNo();
            if (contractBusNo != null) {
                contractBusNo = contractBusNo.trim();
            }
            // 仅收集工伤合同 payment
            if (StringUtils.isNotEmpty(contractBusNo)
                && Boolean.TRUE.equals(workInjuryByBusNo.get(contractBusNo))) {
                filtered.add(item);
            }
        }
        return filtered;
    }

    /**
     * 装配工伤独立统计：fin_type 归并四类+诊察费 + 统筹/个人自付行；无工伤 payment 时返回 null。
     *
     * <p>落点：IF-OP-DCL-02 / **BR-OP-DCL-030**；不入 totalIncome / 上半区 / 主费用性质块。</p>
     *
     * @param workInjuryItems       工伤合同 payment 行
     * @param paymentById           payment 读模型
     * @param recDetailsByPaymentId 自付子明细
     * @return 工伤统计 DTO；无数据为 null
     */
    private DailySettlementWorkInjurySummaryDto buildWorkInjurySummary(
        List<DailySettlementPaymentItemDto> workInjuryItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId) {
        if (workInjuryItems == null || workInjuryItems.isEmpty()) {
            return null;
        }
        // Pre：工伤 payment 的 fin_type 快照汇总（与主上半区同 loader，集合互斥）
        List<PaymentReconciliationQueryModel> finTypePaymentModels =
            this.resolveFinTypeAggregationPaymentModels(workInjuryItems, paymentById);
        Map<Long, List<PaymentStaticSnapshotQueryModel>> staticRowsByPaymentId =
            this.paymentReconciliationQueryService.mapPaymentRecStaticsByReconciliationIds(
                this.collectPaymentIdsFromModels(finTypePaymentModels));
        Map<String, BigDecimal> finTypeAmounts =
            this.dailySettlementFinTypeAmountLoader.aggregateFinTypeAmounts(
                finTypePaymentModels,
                staticRowsByPaymentId);
        this.mergeDeprecatedRegistrationIntoConsultation(finTypeAmounts);
        this.removePhysicalExamFinTypeAmount(finTypeAmounts);

        Set<String> contractBusNos = this.collectContractBusNosFromPaymentItems(workInjuryItems);
        DailySettlementExpenseNatureDetailAccumulator.PreparedMaps natureMaps =
            this.expenseNatureDetailAccumulator.prepare(contractBusNos, recDetailsByPaymentId);
        Map<String, NatureBucket> natureByContractNo = new LinkedHashMap<>();
        for (DailySettlementPaymentItemDto item : workInjuryItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            PaymentReconciliationQueryModel paymentModel = null;
            if (paymentById != null) {
                paymentModel = paymentById.get(item.getPaymentId());
            }
            Long personKey = this.resolveSettlementPersonKey(item, paymentById);
            List<PaymentRecDetailQueryModel> details = null;
            if (recDetailsByPaymentId != null) {
                details = recDetailsByPaymentId.get(item.getPaymentId());
            }
            Map<Long, BigDecimal> signedByDetailId = new HashMap<>();
            if (details != null) {
                for (PaymentRecDetailQueryModel detail : details) {
                    if (detail == null || detail.getId() == null) {
                        continue;
                    }
                    signedByDetailId.put(detail.getId(), this.resolveSignedDetailNetAmount(detail, item));
                }
            }
            String contractBusNo = item.getContractNo();
            if (contractBusNo != null) {
                contractBusNo = contractBusNo.trim();
            }
            // Pre：工伤统筹/个账计入规则与医保同桥表口径（shouldCountInsuranceDetail）
            PaymentReconciliationQueryModel finalPaymentModel = paymentModel;
            this.expenseNatureDetailAccumulator.accumulateWorkInjuryNaturePayment(
                natureByContractNo,
                natureMaps,
                contractBusNo,
                personKey,
                details,
                signedByDetailId,
                detail -> this.shouldCountInsuranceDetail(detail, finalPaymentModel, paymentById));
        }
        // Asm：fin_type 归并 + 统筹/自付行 → 响应 DTO
        return this.toWorkInjurySummaryDto(finTypeAmounts, natureByContractNo);
    }

    /**
     * fin_type 归并 + 费用性质桶 → 工伤独立统计 DTO。
     *
     * @param finTypeAmounts     工伤 payment 的 fin_type 代数和
     * @param natureByContractNo 工伤统筹/自付桶
     * @return 展示 DTO
     */
    private DailySettlementWorkInjurySummaryDto toWorkInjurySummaryDto(
        Map<String, BigDecimal> finTypeAmounts,
        Map<String, NatureBucket> natureByContractNo) {
        BigDecimal westernPatent = BigDecimal.ZERO;
        BigDecimal herbal = BigDecimal.ZERO;
        BigDecimal consumable = BigDecimal.ZERO;
        BigDecimal consultation = BigDecimal.ZERO;
        BigDecimal treatment = BigDecimal.ZERO;
        if (finTypeAmounts != null) {
            for (Map.Entry<String, BigDecimal> entry : finTypeAmounts.entrySet()) {
                if (entry == null || StringUtils.isEmpty(entry.getKey())) {
                    continue;
                }
                String code = entry.getKey().trim();
                BigDecimal amount = entry.getValue();
                if (amount == null) {
                    amount = BigDecimal.ZERO;
                }
                if (DailySettlementSharedConstants.WESTERN_MEDICINE_FIN_TYPE_CODE.equals(code)
                    || DailySettlementSharedConstants.CHINESE_PATENT_MEDICINE_FIN_TYPE_CODE.equals(code)
                    || DailySettlementSharedConstants.PURCHASED_MEDICINE_FIN_TYPE_CODE.equals(code)) {
                    // 西药 + 中成药 + 外购 →「西药中成药」
                    westernPatent = westernPatent.add(amount);
                    continue;
                }
                if (DailySettlementSharedConstants.CHINESE_HERBAL_MEDICINE_FIN_TYPE_CODE.equals(code)) {
                    herbal = herbal.add(amount);
                    continue;
                }
                if (DailySettlementSharedConstants.MEDICAL_CONSUMABLE_FIN_TYPE_CODE.equals(code)) {
                    consumable = consumable.add(amount);
                    continue;
                }
                if (DailySettlementSharedConstants.CONSULTATION_FEE_FIN_TYPE_CODE.equals(code)) {
                    consultation = consultation.add(amount);
                    continue;
                }
                // 其余 fin_type（检查/检验/治疗等）归并「诊疗」
                treatment = treatment.add(amount);
            }
        }
        DailySettlementWorkInjurySummaryDto dto = new DailySettlementWorkInjurySummaryDto();
        dto.setWesternPatentMedicineAmount(this.formatAmount(westernPatent));
        dto.setTreatmentAmount(this.formatAmount(treatment));
        dto.setConsumableAmount(this.formatAmount(consumable));
        dto.setHerbalMedicineAmount(this.formatAmount(herbal));
        dto.setConsultationFeeAmount(this.formatAmount(consultation));
        dto.setContractName(DailySettlementSharedConstants.WORK_INJURY_NATURE_DISPLAY_NAME);
        dto.setPersonCount(0);
        dto.setCashAmount(this.formatAmount(BigDecimal.ZERO));
        dto.setFundAmount(this.formatAmount(BigDecimal.ZERO));
        dto.setAccountAmount(this.formatAmount(BigDecimal.ZERO));
        dto.setTotalAmount(this.formatAmount(BigDecimal.ZERO));
        if (natureByContractNo == null || natureByContractNo.isEmpty()) {
            return dto;
        }
        NatureBucket bucket = natureByContractNo.get(
            DailySettlementSharedConstants.WORK_INJURY_NATURE_BUCKET_KEY);
        if (bucket == null) {
            return dto;
        }
        if (StringUtils.isNotEmpty(bucket.getContractName())) {
            dto.setContractName(bucket.getContractName());
        }
        dto.setPersonCount(bucket.getPersonKeys().size());
        dto.setCashAmount(this.formatAmount(bucket.getCashAmount()));
        dto.setFundAmount(this.formatAmount(bucket.getFundAmount()));
        dto.setAccountAmount(this.formatAmount(bucket.getAccountAmount()));
        // 总额与医保费用性质行同口径：统筹 + 个人账户（个人自付单列）
        dto.setTotalAmount(this.formatAmount(bucket.getFundAmount().add(bucket.getAccountAmount())));
        return dto;
    }

    /**
     * 解析 fin_type 汇总用 payment 读模型：仅日窗内展示行本身（正负各自带快照，禁止跨窗拉逆向单）。
     *
     * @param displayItems 费用性质过滤后的展示行
     * @param paymentById  同日窗 payment 读模型索引
     * @return fin_type enrich 用 payment 列表
     */
    private List<PaymentReconciliationQueryModel> resolveFinTypeAggregationPaymentModels(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        LinkedHashMap<Long, PaymentReconciliationQueryModel> merged = new LinkedHashMap<>();
        if (displayItems != null) {
            for (DailySettlementPaymentItemDto item : displayItems) {
                if (item == null || item.getPaymentId() == null) {
                    continue;
                }
                PaymentReconciliationQueryModel paymentModel = paymentById.get(item.getPaymentId());
                if (paymentModel != null && paymentModel.getId() != null) {
                    merged.put(paymentModel.getId(), paymentModel);
                }
            }
        }
        return new ArrayList<>(merged.values());
    }

    /**
     * 从 payment 读模型列表收集主键，供统计快照批量查询。
     *
     * @param paymentModels 展示范围内的读模型
     * @return payment 主键列表
     */
    private List<Long> collectPaymentIdsFromModels(List<PaymentReconciliationQueryModel> paymentModels) {
        List<Long> paymentIds = new ArrayList<>();
        if (paymentModels == null) {
            return paymentIds;
        }
        for (PaymentReconciliationQueryModel paymentModel : paymentModels) {
            if (paymentModel != null && paymentModel.getId() != null) {
                paymentIds.add(paymentModel.getId());
            }
        }
        return paymentIds;
    }

    /**
     * 装配下半区汇总（公共头 + 费用性质动态块；BR-OP-DCL-010/011）。
     *
     * @param displayItems            展示过滤后的候选行（已剔除工伤）
     * @param paymentById             paymentId → 支付读模型（人次去重取 patientId）
     * @param channelAmounts          自付渠道带符号合计
     * @param recDetailsByPaymentId   paymentId → 自付子明细
     * @param finTypeAmounts          fin_type_code → 带符号合计
     * @param enrichment              预载账户/险种等；null 时本方法自行装载（合计主路径）
     * @param chargeItemsByPaymentId  paymentId → 收费行（无 DISCOUNT 旁证时按行差额回落）
     * @return 下半区汇总 DTO
     */
    private DailySettlementSummaryDto buildSummary(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<String, BigDecimal> channelAmounts,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        Map<String, BigDecimal> finTypeAmounts,
        OutpatientSummaryEnrichmentCache enrichment,
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId) {
        DailySettlementSummaryDto summary = new DailySettlementSummaryDto();
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal refundTotal = BigDecimal.ZERO;
        DailySettlementExpenseNatureDetailAccumulator.PreparedMaps natureMaps;
        Map<Long, String> insutypeBySettlementRecordId;
        Map<Long, String> insutypeByPaymentId;
        Map<Long, BigDecimal> retailUploadDiffBySettlementRecordId;
        Map<Long, BigDecimal> retailUploadDiffByPaymentId;
        Map<String, String> insutypeLabelByCode;
        if (enrichment != null) {
            // 患者分项：复用全窗一次预载，禁止按患者重复 Extension/账户 IO
            natureMaps = enrichment.natureMaps();
            insutypeBySettlementRecordId = enrichment.insutypeBySettlementRecordId();
            insutypeByPaymentId = enrichment.insutypeByPaymentId();
            retailUploadDiffBySettlementRecordId = enrichment.retailUploadDiffBySettlementRecordId();
            retailUploadDiffByPaymentId = enrichment.retailUploadDiffByPaymentId();
            insutypeLabelByCode = enrichment.insutypeLabelByCode();
        } else {
            Set<String> contractBusNos = this.collectContractBusNosFromPaymentItems(displayItems);
            Map<Long, List<PaymentRecDetailQueryModel>> scopedRecDetails =
                this.sliceRecDetailsByPaymentItems(displayItems, recDetailsByPaymentId);
            natureMaps = this.expenseNatureDetailAccumulator.prepare(contractBusNos, scopedRecDetails);
            insutypeBySettlementRecordId =
                this.loadInsutypeBySettlementRecordId(displayItems, paymentById);
            insutypeByPaymentId = this.loadInsutypeByPaymentId(displayItems, paymentById);
            retailUploadDiffBySettlementRecordId =
                this.loadRetailUploadDiffBySettlementRecordId(displayItems, paymentById);
            retailUploadDiffByPaymentId =
                this.loadRetailUploadDiffByPaymentId(displayItems, paymentById);
            insutypeLabelByCode = this.loadInsutypeLabels(
                this.mergeInsutypeCodes(insutypeBySettlementRecordId.values(), insutypeByPaymentId.values()));
        }
        Map<String, NatureBucket> natureByContractNo = new LinkedHashMap<>();
        BigDecimal retailUploadDiffTotal = BigDecimal.ZERO;
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null) {
                continue;
            }
            BigDecimal netAmount = item.getNetAmount();
            if (netAmount == null) {
                netAmount = BigDecimal.ZERO;
            }
            totalIncome = totalIncome.add(netAmount);
            BigDecimal returned = item.getReturnedAmount();
            if (returned == null) {
                returned = BigDecimal.ZERO;
            }
            if (this.isReversePayment(item)) {
                // 逆向 UN_PAY/REFUNDED 流水：退费合计取绝对值（returnedAmount 对逆向单通常为 0）
                refundTotal = refundTotal.add(netAmount.abs());
            } else {
                refundTotal = refundTotal.add(returned);
            }
            boolean hasInsurance = false;
            if (item.getHasInsurance() != null) {
                hasInsurance = item.getHasInsurance();
            }
            List<PaymentRecDetailQueryModel> paymentDetails = null;
            if (recDetailsByPaymentId != null && item.getPaymentId() != null) {
                paymentDetails = recDetailsByPaymentId.get(item.getPaymentId());
            }
            // 合同主数据未命中时，凭统筹/个账明细仍按医保计入公共头（BR-OP-DCL-027/034）
            if (!hasInsurance
                && DailySettlementExpenseNatureDetailAccumulator.hasInsuranceFundOrAcctDetails(
                paymentDetails)) {
                hasInsurance = true;
            }
            PaymentReconciliationQueryModel paymentModel = null;
            if (paymentById != null && item.getPaymentId() != null) {
                paymentModel = paymentById.get(item.getPaymentId());
            }
            boolean activeInsuranceSettlement = this.hasActiveInsuranceSettlement(paymentModel, paymentById);
            Long personKey = this.resolveSettlementPersonKey(item, paymentById);
            String contractBusNo = item.getContractNo();
            if (contractBusNo != null) {
                contractBusNo = contractBusNo.trim();
            }
            boolean workInjuryContract = natureMaps.isWorkInjuryContractNo(contractBusNo);
            String insutype = this.resolvePaymentInsutype(
                paymentModel, paymentById, insutypeBySettlementRecordId, insutypeByPaymentId);
            String insutypeName = DailySettlementExpenseNatureSummarySupport.resolveInsutypeDisplayName(
                insutype, insutypeLabelByCode);
            // Pre：零售−上传分差带符号累加（逆向 UN_PAY 取负，与 BR-OP-DCL-011 同精神）；工伤不计入
            if (hasInsurance && !workInjuryContract) {
                BigDecimal lineDiff = this.resolvePaymentRetailUploadDiff(
                    paymentModel,
                    paymentById,
                    retailUploadDiffBySettlementRecordId,
                    retailUploadDiffByPaymentId);
                if (lineDiff != null) {
                    if (this.isReversePayment(item)) {
                        retailUploadDiffTotal = retailUploadDiffTotal.add(lineDiff.negate());
                    } else {
                        retailUploadDiffTotal = retailUploadDiffTotal.add(lineDiff);
                    }
                }
            }
            // 费用性质：工伤合同整笔跳过（不进块、不进医保统筹）
            if (workInjuryContract) {
                continue;
            }
            // 费用性质：按明细账户分桶（混结自费→自费；医保账户 CASH→医保现金）
            this.accumulateExpenseNatureForPayment(
                natureByContractNo,
                natureMaps,
                item,
                paymentModel,
                paymentById,
                recDetailsByPaymentId,
                contractBusNo,
                hasInsurance,
                personKey,
                activeInsuranceSettlement,
                insutype,
                insutypeName,
                netAmount);
        }
        BigDecimal finTypeTotal = this.sumFinTypeAmounts(finTypeAmounts);
        if (finTypeAmounts != null && !finTypeAmounts.isEmpty()) {
            // 有财务分类汇总时，总收入与上半区折后代数和一致（含 0/负值，一收一退抵净）
            totalIncome = finTypeTotal;
        }
        String totalIncomeText = this.formatAmount(totalIncome);
        String wechatText = this.formatAmount(this.resolveChannelAmount(channelAmounts, PaymentChannel.WECHAT.getDisplay()));
        String alipayText = this.formatAmount(this.resolveChannelAmount(channelAmounts, PaymentChannel.ALIPAY.getDisplay()));
        String onlineBankText = this.formatAmount(this.resolveChannelAmount(channelAmounts, PaymentChannel.BANK_CARD.getDisplay()));
        String cashText = this.formatAmount(this.resolveChannelAmount(channelAmounts, PaymentChannel.CASH.getDisplay()));
        BigDecimal discountTotal =
            this.resolveDiscountTotalAmount(
                displayItems, recDetailsByPaymentId, chargeItemsByPaymentId, paymentById);
        summary.setTotalIncome(totalIncomeText);
        // Asm：药品合计（西药/外购/中草药/中成药折后代数和；不入 totalIncome 重算）
        String medicationTotalText = this.formatAmount(
            DailySettlementExpenseNatureSummarySupport.sumMedicationFinTypeAmounts(finTypeAmounts));
        summary.setMedicationTotalAmount(medicationTotalText);
        // Asm：药品按类型拆列（导出行西药/中成药/中草药；外购并入西药）
        summary.setWesternMedicineAmount(this.formatAmount(
            DailySettlementExpenseNatureSummarySupport.sumWesternMedicineFinTypeAmounts(finTypeAmounts)));
        summary.setChinesePatentMedicineAmount(this.formatAmount(
            DailySettlementExpenseNatureSummarySupport.sumChinesePatentMedicineFinTypeAmounts(finTypeAmounts)));
        summary.setChineseHerbalMedicineAmount(this.formatAmount(
            DailySettlementExpenseNatureSummarySupport.sumChineseHerbalMedicineFinTypeAmounts(finTypeAmounts)));
        // 应收 = 折后总收入 + 折扣（BR-OP-DCL-010 / BR-OP-DCL-031）
        summary.setReceivableAmount(this.formatAmount(totalIncome.add(discountTotal)));
        summary.setActualAmount(totalIncomeText);
        summary.setDiscountAmount(this.formatAmount(discountTotal));
        summary.setWechatAmount(wechatText);
        summary.setAlipayAmount(alipayText);
        summary.setOnlineBankAmount(onlineBankText);
        summary.setCashAmount(cashText);
        String insuranceCompensationText =
            DailySettlementExpenseNatureSummarySupport.sumInsuranceCompensationAmount(natureByContractNo);
        String insuranceAccountText =
            DailySettlementExpenseNatureSummarySupport.sumInsuranceAccountAmount(natureByContractNo);
        summary.setCashDueAmount(cashText);
        summary.setInsuranceCompensationAmount(insuranceCompensationText);
        summary.setInsuranceAccountAmount(insuranceAccountText);
        String retailUploadDiffText = this.formatAmount(retailUploadDiffTotal);
        summary.setChsRetailUploadDiffAmount(retailUploadDiffText);
        Integer physicalExamCount = this.resolvePhysicalExamCount(finTypeAmounts);
        summary.setPhysicalExamCount(physicalExamCount);
        summary.setRefundTotal(this.formatAmount(refundTotal));
        List<DailySettlementExpenseNatureSummaryDto> expenseNatureSummaries =
            DailySettlementExpenseNatureSummarySupport.toExpenseNatureSummaries(natureByContractNo);
        summary.setExpenseNatureSummaries(expenseNatureSummaries);
        // 住院专有预交金/出院人员预交金/多退少补：门诊传 null 跳过扁平行
        summary.setSummaryRows(DailySettlementExpenseNatureSummarySupport.buildSummaryRows(
            totalIncomeText,
            wechatText,
            alipayText,
            onlineBankText,
            cashText,
            insuranceCompensationText,
            insuranceAccountText,
            retailUploadDiffText,
            null,
            null,
            null,
            null,
            medicationTotalText,
            expenseNatureSummaries,
            physicalExamCount));
        return summary;
    }

    /**
     * 解析日结人次去重键：优先 patientId，其次 encounterId，最后回落 paymentId。
     *
     * @param item          候选 payment 行
     * @param paymentById   paymentId → 支付读模型
     * @return 去重键；无法解析时返回 null
     */
    private Long resolveSettlementPersonKey(
        DailySettlementPaymentItemDto item,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        if (item == null || item.getPaymentId() == null) {
            return null;
        }
        PaymentReconciliationQueryModel paymentModel = null;
        if (paymentById != null) {
            paymentModel = paymentById.get(item.getPaymentId());
        }
        if (paymentModel != null && paymentModel.getPatientId() != null) {
            return paymentModel.getPatientId();
        }
        if (paymentModel != null && paymentModel.getEncounterId() != null) {
            return paymentModel.getEncounterId();
        }
        return item.getPaymentId();
    }

    /**
     * 是否存在有效（非全部撤销）的支付侧医保桥表行。
     *
     * <p>逆向单以原单桥表为准；逆向自身空桥表不再兼容为「可计」（避免成对退费虚增人次/个账）。
     * 全 REVOKED 时：窗内无对冲的正向 / 跨窗逆向仍按<strong>交账时刻口径</strong>视为有效
     * （交账后跨窗退费打成事后 REVOKED，不改已挂载交账单现算）。</p>
     *
     * @param paymentModel 支付读模型
     * @param paymentById  同日窗 / 挂载集合 payment 索引（解析 relation_id）
     * @return 有 CONFIRMED，或交账时刻口径仍应计时 true
     */
    private boolean hasActiveInsuranceSettlement(
        PaymentReconciliationQueryModel paymentModel,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        PaymentReconciliationQueryModel authority =
            this.resolveInsuranceAuthorityPayment(paymentModel, paymentById);
        if (authority == null) {
            return false;
        }
        List<PaymentYbSettlementQueryModel> ybRows = authority.getYbSettlements();
        if (ybRows == null || ybRows.isEmpty()) {
            // 空桥表：仅正向历史兼容为可计；逆向空桥表不计
            return !this.isReversePaymentModel(paymentModel);
        }
        if (PaymentYbSettlementSupport.hasConfirmed(ybRows)) {
            return true;
        }
        boolean reverse = this.isReversePaymentModel(paymentModel);
        boolean originalOutside = this.isOriginalPaymentOutsideSettlementWindow(paymentModel, paymentById);
        return this.shouldCountWhenYbRevoked(reverse, originalOutside, paymentModel, paymentById);
    }

    /**
     * 医保基金/个账明细是否计入日结桶。
     *
     * <p>窗内原单 setl 已全 REVOKED 且存在对冲退费：正逆向成对跳过（净额 0）。
     * <b>原单不在本窗的 UN_PAY</b>：须计入负向统筹/个账（**BR-OP-DCL-011**）。
     * <b>正向本窗、退费他窗</b>（交账后跨窗退费致回执事后 REVOKED）：本窗仍按<strong>交账时刻口径</strong>计入，
     * 禁止跟事后 REVOKED 把已挂载交账单统筹/个账抹掉，否则与头表/fin_type 总收入勾稽不上。</p>
     *
     * @param detail       支付子明细
     * @param paymentModel 支付读模型
     * @param paymentById  同日窗 / 挂载集合 payment 索引
     * @return false=窗内成对撤销跳过；跨窗逆向、或交账时刻正向仍为 true
     */
    private boolean shouldCountInsuranceDetail(
        PaymentRecDetailQueryModel detail,
        PaymentReconciliationQueryModel paymentModel,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        boolean reverse = this.isReversePaymentModel(paymentModel);
        boolean originalOutside = this.isOriginalPaymentOutsideSettlementWindow(paymentModel, paymentById);
        PaymentReconciliationQueryModel authority =
            this.resolveInsuranceAuthorityPayment(paymentModel, paymentById);
        if (authority == null) {
            // 无桥表权威：历史正向兼容计入；跨窗逆向须计入负向统筹/个账
            return !reverse || originalOutside;
        }
        List<PaymentYbSettlementQueryModel> ybRows = authority.getYbSettlements();
        if (ybRows == null || ybRows.isEmpty()) {
            // 空桥表：历史正向兼容；跨窗逆向须计入
            return !reverse || originalOutside;
        }
        if (!PaymentYbSettlementSupport.hasConfirmed(ybRows)) {
            // 全 REVOKED：窗内成对跳过；跨窗逆向计负；正向无窗内对冲则交账时刻仍计
            return this.shouldCountWhenYbRevoked(reverse, originalOutside, paymentModel, paymentById);
        }
        if (detail == null || StringUtils.isEmpty(detail.getPayTransNo())) {
            return true;
        }
        String transNo = detail.getPayTransNo().trim();
        boolean matchedRevoked = false;
        boolean matchedActive = false;
        // Loop：本行交易号若仅对应已撤销 setl，则按交账时刻/跨窗规则判定
        for (PaymentYbSettlementQueryModel ybRow : ybRows) {
            if (ybRow == null || StringUtils.isEmpty(ybRow.getSetlId())) {
                continue;
            }
            if (!transNo.equals(ybRow.getSetlId().trim())) {
                continue;
            }
            if (PaymentYbSettlementStatus.REVOKED.equals(ybRow.getStatus())) {
                matchedRevoked = true;
            } else {
                matchedActive = true;
            }
        }
        if (matchedRevoked && !matchedActive) {
            return this.shouldCountWhenYbRevoked(reverse, originalOutside, paymentModel, paymentById);
        }
        return true;
    }

    /**
     * 桥表已无 CONFIRMED（或本行 setl 仅 REVOKED）时，是否仍计入医保统筹/个账。
     *
     * @param reverse          当前是否逆向退费单
     * @param originalOutside  逆向原单是否不在本窗索引
     * @param paymentModel     当前 payment
     * @param paymentById      本窗 / 挂载集合索引
     * @return true=计入（跨窗负向，或交账时刻正向）
     */
    private boolean shouldCountWhenYbRevoked(
        boolean reverse,
        boolean originalOutside,
        PaymentReconciliationQueryModel paymentModel,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        if (reverse) {
            // 跨窗退费：本窗计负向统筹/个账
            return originalOutside;
        }
        // 正向：窗内无对冲退费 → 交账后跨窗退费导致事后 REVOKED，仍按交账时刻计
        return !this.hasInWindowRefundForPayment(paymentModel, paymentById);
    }

    /**
     * 本窗 / 挂载集合内是否存在指向该正向 payment 的逆向退费单。
     *
     * @param paymentModel 正向 payment
     * @param paymentById  索引
     * @return true=窗内成对，正逆向医保明细均应跳过
     */
    private boolean hasInWindowRefundForPayment(
        PaymentReconciliationQueryModel paymentModel,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        if (paymentModel == null || paymentModel.getId() == null
            || paymentById == null || paymentById.isEmpty()) {
            return false;
        }
        Long paymentId = paymentModel.getId();
        for (PaymentReconciliationQueryModel candidate : paymentById.values()) {
            if (candidate == null || !this.isReversePaymentModel(candidate)) {
                continue;
            }
            if (paymentId.equals(candidate.getRelationId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 逆向单的原支付是否不在本窗 payment 索引中（跨日/跨交账退费）。
     *
     * @param paymentModel 当前 payment（多为 UN_PAY）
     * @param paymentById  本窗 payment 索引
     * @return true=原单不在本窗或无 relationId，须本窗自计负向医保明细
     */
    private boolean isOriginalPaymentOutsideSettlementWindow(
        PaymentReconciliationQueryModel paymentModel,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        if (paymentModel == null || !this.isReversePaymentModel(paymentModel)) {
            return false;
        }
        Long relationId = paymentModel.getRelationId();
        if (relationId == null) {
            return true;
        }
        if (paymentById == null) {
            return true;
        }
        return !paymentById.containsKey(relationId);
    }

    /**
     * 批量加载 settlementRecordId → insutype。
     */
    private Map<Long, String> loadInsutypeBySettlementRecordId(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        Set<Long> recordIds = new LinkedHashSet<>();
        if (displayItems == null || paymentById == null) {
            return this.settlementRecordLookupExtension.mapInsutypeBySettlementRecordIds(recordIds);
        }
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            PaymentReconciliationQueryModel paymentModel = paymentById.get(item.getPaymentId());
            PaymentReconciliationQueryModel authority =
                this.resolveInsuranceAuthorityPayment(paymentModel, paymentById);
            if (authority == null || authority.getYbSettlements() == null) {
                continue;
            }
            for (PaymentYbSettlementQueryModel ybRow : authority.getYbSettlements()) {
                if (ybRow == null || ybRow.getSettlementRecordId() == null) {
                    continue;
                }
                // 含 REVOKED：交账时刻口径现算仍可能读已撤销回执险种
                recordIds.add(ybRow.getSettlementRecordId());
            }
        }
        return this.settlementRecordLookupExtension.mapInsutypeBySettlementRecordIds(recordIds);
    }

    /**
     * 批量加载 paymentId → insutype（桥表缺 settlement_record_id 时回落）。
     */
    private Map<Long, String> loadInsutypeByPaymentId(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        Set<Long> paymentIds = new LinkedHashSet<>();
        if (displayItems == null) {
            return this.settlementRecordLookupExtension.mapInsutypeByPaymentIds(paymentIds);
        }
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            paymentIds.add(item.getPaymentId());
            // 逆向单以原单权威 payment 再试一次
            if (paymentById != null) {
                PaymentReconciliationQueryModel paymentModel = paymentById.get(item.getPaymentId());
                PaymentReconciliationQueryModel authority =
                    this.resolveInsuranceAuthorityPayment(paymentModel, paymentById);
                if (authority != null && authority.getId() != null) {
                    paymentIds.add(authority.getId());
                }
            }
        }
        return this.settlementRecordLookupExtension.mapInsutypeByPaymentIds(paymentIds);
    }

    /**
     * 批量加载结算回执零售−上传分差（按桥表 settlement_record_id）。
     *
     * @param displayItems 日结展示行
     * @param paymentById  paymentId → 支付读模型
     * @return settlementRecordId → 分差
     */
    private Map<Long, BigDecimal> loadRetailUploadDiffBySettlementRecordId(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        Set<Long> recordIds = new LinkedHashSet<>();
        if (displayItems == null) {
            return this.settlementRecordLookupExtension.mapRetailUploadDiffBySettlementRecordIds(recordIds);
        }
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null || paymentById == null) {
                continue;
            }
            PaymentReconciliationQueryModel paymentModel = paymentById.get(item.getPaymentId());
            PaymentReconciliationQueryModel authority =
                this.resolveInsuranceAuthorityPayment(paymentModel, paymentById);
            if (authority == null || authority.getYbSettlements() == null) {
                continue;
            }
            for (PaymentYbSettlementQueryModel ybRow : authority.getYbSettlements()) {
                if (ybRow == null || ybRow.getSettlementRecordId() == null) {
                    continue;
                }
                recordIds.add(ybRow.getSettlementRecordId());
            }
        }
        return this.settlementRecordLookupExtension.mapRetailUploadDiffBySettlementRecordIds(recordIds);
    }

    /**
     * 批量加载结算回执零售−上传分差（按 paymentId 回落）。
     *
     * @param displayItems 日结展示行
     * @param paymentById  paymentId → 支付读模型
     * @return paymentId → 分差
     */
    private Map<Long, BigDecimal> loadRetailUploadDiffByPaymentId(
        List<DailySettlementPaymentItemDto> displayItems,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        Set<Long> paymentIds = new LinkedHashSet<>();
        if (displayItems == null) {
            return this.settlementRecordLookupExtension.mapRetailUploadDiffByPaymentIds(paymentIds);
        }
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || item.getPaymentId() == null) {
                continue;
            }
            paymentIds.add(item.getPaymentId());
            if (paymentById != null) {
                PaymentReconciliationQueryModel paymentModel = paymentById.get(item.getPaymentId());
                PaymentReconciliationQueryModel authority =
                    this.resolveInsuranceAuthorityPayment(paymentModel, paymentById);
                if (authority != null && authority.getId() != null) {
                    paymentIds.add(authority.getId());
                }
            }
        }
        return this.settlementRecordLookupExtension.mapRetailUploadDiffByPaymentIds(paymentIds);
    }

    /**
     * 解析 payment 零售−上传分差：桥表 settlement_record_id 全部非撤销回执代数和 → 回落 paymentId。
     *
     * <p>一笔 payment 可挂多条 CONFIRMED 回执（如拆单结算）；**BR-OP-DCL-028** 要求带符号代数和，
     * 禁止只取首条导致上传差额与渠道勾稽差一截（本单典型漏计 0.27）。</p>
     *
     * @param paymentModel                          当前支付读模型
     * @param paymentById                           paymentId → 支付读模型
     * @param retailUploadDiffBySettlementRecordId  回执分差表
     * @param retailUploadDiffByPaymentId           支付分差表
     * @return 分差；未命中 null
     */
    private BigDecimal resolvePaymentRetailUploadDiff(
        PaymentReconciliationQueryModel paymentModel,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, BigDecimal> retailUploadDiffBySettlementRecordId,
        Map<Long, BigDecimal> retailUploadDiffByPaymentId) {
        PaymentReconciliationQueryModel authority =
            this.resolveInsuranceAuthorityPayment(paymentModel, paymentById);
        // 交账后跨窗退费致桥表事后 REVOKED：仍按交账时刻计入上传差额（与 shouldCountInsuranceDetail 同口径）
        boolean includeRevokedUploadDiff = false;
        if (authority != null && authority.getYbSettlements() != null
            && !PaymentYbSettlementSupport.hasConfirmed(authority.getYbSettlements())) {
            boolean reverse = this.isReversePaymentModel(paymentModel);
            boolean originalOutside = this.isOriginalPaymentOutsideSettlementWindow(paymentModel, paymentById);
            includeRevokedUploadDiff =
                this.shouldCountWhenYbRevoked(reverse, originalOutside, paymentModel, paymentById);
        }
        if (authority != null && authority.getYbSettlements() != null
            && retailUploadDiffBySettlementRecordId != null) {
            BigDecimal sum = null;
            for (PaymentYbSettlementQueryModel ybRow : authority.getYbSettlements()) {
                if (ybRow == null || ybRow.getSettlementRecordId() == null) {
                    continue;
                }
                if (PaymentYbSettlementStatus.REVOKED.equals(ybRow.getStatus())
                    && !includeRevokedUploadDiff) {
                    continue;
                }
                BigDecimal diff = retailUploadDiffBySettlementRecordId.get(ybRow.getSettlementRecordId());
                if (diff == null) {
                    continue;
                }
                if (sum == null) {
                    sum = diff;
                } else {
                    sum = sum.add(diff);
                }
            }
            if (sum != null) {
                return sum;
            }
        }
        if (retailUploadDiffByPaymentId != null) {
            if (authority != null && authority.getId() != null) {
                BigDecimal byAuthority = retailUploadDiffByPaymentId.get(authority.getId());
                if (byAuthority != null) {
                    return byAuthority;
                }
            }
            if (paymentModel != null && paymentModel.getId() != null) {
                return retailUploadDiffByPaymentId.get(paymentModel.getId());
            }
        }
        return null;
    }

    /**
     * 合并多路险种码集合，供字典批量翻译。
     */
    private Iterable<String> mergeInsutypeCodes(Iterable<String> first, Iterable<String> second) {
        LinkedHashSet<String> codes = new LinkedHashSet<>();
        if (first != null) {
            for (String code : first) {
                if (StringUtils.isNotEmpty(code)) {
                    codes.add(code.trim());
                }
            }
        }
        if (second != null) {
            for (String code : second) {
                if (StringUtils.isNotEmpty(code)) {
                    codes.add(code.trim());
                }
            }
        }
        return codes;
    }

    /**
     * 批量解析险种展示名。
     */
    private Map<String, String> loadInsutypeLabels(Iterable<String> insutypeCodes) {
        Set<String> codes = new LinkedHashSet<>();
        if (insutypeCodes != null) {
            for (String code : insutypeCodes) {
                if (StringUtils.isNotEmpty(code)) {
                    codes.add(code.trim());
                }
            }
        }
        if (codes.isEmpty()) {
            return Map.of();
        }
        Map<String, String> labels = this.platformDictDisplayExtension.lookupInsutypeLabels(codes);
        if (labels == null) {
            return Map.of();
        }
        return labels;
    }

    /**
     * 解析 payment 主险种：桥表 settlement_record_id → 回落 paymentId 查回执。
     */
    private String resolvePaymentInsutype(
        PaymentReconciliationQueryModel paymentModel,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, String> insutypeBySettlementRecordId,
        Map<Long, String> insutypeByPaymentId) {
        PaymentReconciliationQueryModel authority =
            this.resolveInsuranceAuthorityPayment(paymentModel, paymentById);
        // 交账时刻口径：全 REVOKED 且仍应计时，允许从已撤销回执读险种（否则仅能靠 paymentId 回落）
        boolean includeRevokedInsutype = false;
        if (authority != null && authority.getYbSettlements() != null
            && !PaymentYbSettlementSupport.hasConfirmed(authority.getYbSettlements())) {
            boolean reverse = this.isReversePaymentModel(paymentModel);
            boolean originalOutside = this.isOriginalPaymentOutsideSettlementWindow(paymentModel, paymentById);
            includeRevokedInsutype =
                this.shouldCountWhenYbRevoked(reverse, originalOutside, paymentModel, paymentById);
        }
        if (authority != null && authority.getYbSettlements() != null
            && insutypeBySettlementRecordId != null) {
            for (PaymentYbSettlementQueryModel ybRow : authority.getYbSettlements()) {
                if (ybRow == null || ybRow.getSettlementRecordId() == null) {
                    continue;
                }
                if (PaymentYbSettlementStatus.REVOKED.equals(ybRow.getStatus())
                    && !includeRevokedInsutype) {
                    continue;
                }
                String insutype = insutypeBySettlementRecordId.get(ybRow.getSettlementRecordId());
                // 本行未命中：继续试后续桥表行，禁止首 miss 即放弃
                if (StringUtils.isNotEmpty(insutype)) {
                    return insutype.trim();
                }
            }
        }
        // 桥表缺 settlement_record_id / 未命中：按支付单回落 yb_settlement_record
        if (insutypeByPaymentId != null) {
            if (authority != null && authority.getId() != null) {
                String byAuthority = insutypeByPaymentId.get(authority.getId());
                if (StringUtils.isNotEmpty(byAuthority)) {
                    return byAuthority.trim();
                }
            }
            if (paymentModel != null && paymentModel.getId() != null) {
                String byPayment = insutypeByPaymentId.get(paymentModel.getId());
                if (StringUtils.isNotEmpty(byPayment)) {
                    return byPayment.trim();
                }
            }
        }
        return "";
    }

    /**
     * 一笔 payment 的费用性质累加。
     *
     * <p>纯自费/纯医保：payment.contract_no 整笔归集（原医保现金不动）。
     * 自费+医保混结：按明细账户分桶（挂自费户→自费，挂医保户的现金补差→医保现金）。</p>
     *
     * @param natureByContractNo        费用性质桶
     * @param natureMaps                账户/合同预载
     * @param item                      展示行
     * @param paymentModel              支付读模型
     * @param paymentById               payment 索引
     * @param recDetailsByPaymentId     子明细
     * @param paymentContractNo         payment.contract_no
     * @param paymentHasInsurance       payment 级医保标记
     * @param personKey                 人次键
     * @param activeInsuranceSettlement 有效医保结算
     * @param insutype                  险种码
     * @param insutypeName              险种名
     * @param netAmount                 payment 净额
     */
    private void accumulateExpenseNatureForPayment(
        Map<String, NatureBucket> natureByContractNo,
        DailySettlementExpenseNatureDetailAccumulator.PreparedMaps natureMaps,
        DailySettlementPaymentItemDto item,
        PaymentReconciliationQueryModel paymentModel,
        Map<Long, PaymentReconciliationQueryModel> paymentById,
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId,
        String paymentContractNo,
        boolean paymentHasInsurance,
        Long personKey,
        boolean activeInsuranceSettlement,
        String insutype,
        String insutypeName,
        BigDecimal netAmount
    ) {
        if (item == null || item.getPaymentId() == null) {
            return;
        }
        List<PaymentRecDetailQueryModel> details = null;
        if (recDetailsByPaymentId != null) {
            details = recDetailsByPaymentId.get(item.getPaymentId());
        }
        Map<Long, BigDecimal> signedByDetailId = new HashMap<>();
        if (details != null) {
            for (PaymentRecDetailQueryModel detail : details) {
                if (detail == null || detail.getId() == null) {
                    continue;
                }
                signedByDetailId.put(detail.getId(), this.resolveSignedDetailNetAmount(detail, item));
            }
        }
        // 仅混结按账户拆；非混结保持原 payment 级医保现金口径
        if (this.expenseNatureDetailAccumulator.isMixedSelfPayAndInsurancePayment(
            details, natureMaps, paymentContractNo)
        ) {
            boolean accumulated = this.expenseNatureDetailAccumulator.accumulateMixedPaymentByDetailAccounts(
                natureByContractNo,
                natureMaps,
                details,
                signedByDetailId,
                paymentContractNo,
                personKey,
                activeInsuranceSettlement,
                insutype,
                insutypeName,
                detail -> this.shouldCountInsuranceDetail(detail, paymentModel, paymentById));
            if (accumulated) {
                return;
            }
        }
        this.expenseNatureDetailAccumulator.accumulateSingleNaturePayment(
            natureByContractNo,
            natureMaps,
            paymentContractNo,
            paymentHasInsurance,
            netAmount,
            personKey,
            activeInsuranceSettlement,
            insutype,
            insutypeName,
            details,
            signedByDetailId,
            detail -> this.shouldCountInsuranceDetail(detail, paymentModel, paymentById));
    }

    /**
     * 解析医保桥表权威 payment：逆向取原单；原单不在索引时回落自身。
     */
    private PaymentReconciliationQueryModel resolveInsuranceAuthorityPayment(
        PaymentReconciliationQueryModel paymentModel,
        Map<Long, PaymentReconciliationQueryModel> paymentById) {
        if (paymentModel == null) {
            return null;
        }
        if (this.isReversePaymentModel(paymentModel) && paymentModel.getRelationId() != null
            && paymentById != null) {
            PaymentReconciliationQueryModel original = paymentById.get(paymentModel.getRelationId());
            if (original != null) {
                return original;
            }
        }
        return paymentModel;
    }

    /**
     * 读模型是否逆向退费单。
     */
    private boolean isReversePaymentModel(PaymentReconciliationQueryModel paymentModel) {
        if (paymentModel == null) {
            return false;
        }
        return DailySettlementRefundPaymentRules.isRefundPaymentForSettlement(
            paymentModel.getPaymentEnum(),
            paymentModel.getRelationId(),
            paymentModel.getStatusEnum());
    }

    /**
     * 从展示 payment 行收集合同业务号（供费用性质名称批量解析）。
     *
     * @param displayItems 日结展示行
     * @return 去重后的 contract_no
     */
    private Set<String> collectContractBusNosFromPaymentItems(List<DailySettlementPaymentItemDto> displayItems) {
        Set<String> busNos = new LinkedHashSet<>();
        if (displayItems == null) {
            return busNos;
        }
        // Loop：收集非空 contract_no
        for (DailySettlementPaymentItemDto item : displayItems) {
            if (item == null || StringUtils.isEmpty(item.getContractNo())) {
                continue;
            }
            busNos.add(item.getContractNo().trim());
        }
        return busNos;
    }

    /**
     * fin_type 各字典码金额代数和。
     *
     * @param finTypeAmounts typeCode → 金额
     * @return 合计；map 为 null 时返回 0
     */
    private BigDecimal sumFinTypeAmounts(Map<String, BigDecimal> finTypeAmounts) {
        BigDecimal total = BigDecimal.ZERO;
        if (finTypeAmounts == null) {
            return total;
        }
        for (BigDecimal amount : finTypeAmounts.values()) {
            if (amount == null) {
                continue;
            }
            total = total.add(amount);
        }
        return total;
    }

    /**
     * 体检人次：取 fin_type 体检码对应金额的正整数部分（无金额或≤0 时为 0）。
     *
     * @param finTypeAmounts fin_type 汇总
     * @return 体检人次
     */
    private Integer resolvePhysicalExamCount(Map<String, BigDecimal> finTypeAmounts) {
        if (finTypeAmounts == null) {
            return 0;
        }
        BigDecimal amount = finTypeAmounts.get(DailySettlementSharedConstants.PHYSICAL_EXAM_FIN_TYPE_CODE);
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        return amount.intValue();
    }

    /**
     * 从渠道汇总 map 取指定展示名的金额。
     *
     * @param channelAmounts 渠道展示名 → 金额
     * @param displayName    渠道展示名
     * @return 金额；缺失时返回 0
     */
    private BigDecimal resolveChannelAmount(Map<String, BigDecimal> channelAmounts, String displayName) {
        if (channelAmounts == null || StringUtils.isEmpty(displayName)) {
            return BigDecimal.ZERO;
        }
        BigDecimal amount = channelAmounts.get(displayName);
        if (amount == null) {
            return BigDecimal.ZERO;
        }
        return amount;
    }

    /**
     * 金额格式化为两位小数字符串（日结单展示口径）。
     *
     * @param amount 金额
     * @return 两位小数字符串
     */
    private String formatAmount(BigDecimal amount) {
        if (amount == null) {
            amount = BigDecimal.ZERO;
        }
        return MonetaryAmountSupport.scaleDisplay(amount).toPlainString();
    }
}
