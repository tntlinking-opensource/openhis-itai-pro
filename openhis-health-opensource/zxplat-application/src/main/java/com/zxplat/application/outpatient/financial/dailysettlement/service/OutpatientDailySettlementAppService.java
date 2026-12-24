/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.dailysettlement.service;

import com.zxplat.application.outpatient.financial.dailysettlement.dto.OutpatientDailySettlementPatientExportRowDto;
import com.zxplat.application.outpatient.financial.dailysettlement.mapper.OutpatientDailySettlementMapper;
import com.zxplat.application.outpatient.financial.dailysettlement.request.LoadOutpatientCashierSettlementVoucherRequest;
import com.zxplat.application.outpatient.financial.dailysettlement.request.LoadOutpatientDailySettlementPageInitRequest;
import com.zxplat.application.outpatient.financial.dailysettlement.request.PageOutpatientCashierSettlementHistoryRequest;
import com.zxplat.application.outpatient.financial.dailysettlement.request.PreviewOutpatientDailySettlementRequest;
import com.zxplat.application.outpatient.financial.dailysettlement.request.SubmitOutpatientDailySettlementRequest;
import com.zxplat.application.outpatient.financial.dailysettlement.response.ExportOutpatientDailySettlementPatientResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.response.ExportOutpatientDailySettlementSummaryResponse;
import com.zxplat.application.finance.dailysettlement.support.ChargeDailySettlementFormExportAssembler;
import com.zxplat.application.outpatient.financial.dailysettlement.response.LoadOutpatientCashierSettlementVoucherResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.response.LoadOutpatientDailySettlementPageInitResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.response.OutpatientCashierSettlementHistoryItemDto;
import com.zxplat.application.outpatient.financial.dailysettlement.response.PageOutpatientCashierSettlementHistoryResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.response.PreviewOutpatientDailySettlementResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.response.SubmitOutpatientDailySettlementResponse;
import com.zxplat.framework.core.application.util.AnnotatedExcelExporter;
import com.zxplat.framework.core.application.util.ChargeDailySettlementFormExcelExporter;
import com.zxplat.application.outpatient.financial.dailysettlement.request.WithdrawOutpatientDailySettlementRequest;
import com.zxplat.application.outpatient.financial.dailysettlement.response.WithdrawOutpatientDailySettlementResponse;
import com.zxplat.application.outpatient.financial.dailysettlement.support.DailySettlementPaymentDetailLoader;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.financial.cashiersettlement.command.SubmitCashierSettlementCommand;
import com.zxplat.domain.financial.cashiersettlement.command.WithdrawCashierSettlementCommand;
import com.zxplat.domain.financial.cashiersettlement.queries.PreviewCashierSettlementQuery;
import com.zxplat.domain.financial.cashiersettlement.queries.model.CashierSettlementMountedPaymentBundle;
import com.zxplat.domain.financial.cashiersettlement.queries.model.CashierSettlementSummaryPaymentBundle;
import com.zxplat.domain.financial.cashiersettlement.queries.model.PreviewCashierSettlementQueryModel;
import com.zxplat.domain.financial.cashiersettlement.queries.model.UnsettledPaymentPreviewItemQueryModel;
import com.zxplat.domain.financial.cashiersettlement.service.CashierSettlementDomainService;
import com.zxplat.domain.financial.cashiersettlement.service.CashierSettlementQueryService;
import com.zxplat.domain.financial.contract.queries.model.ContractListItemQueryModel;
import com.zxplat.domain.financial.contract.service.ContractQueryService;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentRecDetailQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentReconciliationQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.OutpatientDailySettlementConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.constants.PlatformRoleCodeConstants;
import com.zxplat.domain.share.enums.CashierSettlementStatus;
import com.zxplat.domain.share.enums.CashierSettlementType;
import com.zxplat.application.shared.chargediscount.ChargeDiscountApplySupport;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.application.shared.financial.ContractExpenseNatureAssembler;
import com.zxplat.application.shared.financial.DailySettlementCashierScope;
import com.zxplat.application.shared.financial.DailySettlementCashierScopeResolver;
import com.zxplat.application.shared.financial.DailySettlementOrgLocationScopeSupport;
import com.zxplat.application.shared.financial.PaymentEntererMatchResolver;
import com.zxplat.application.shared.financial.cashiersettlement.CashierSettlementMountedVoucherDto;
import com.zxplat.application.shared.financial.cashiersettlement.CashierSettlementPartyNamesEnricher;
import com.zxplat.application.shared.financial.medicationrevenue.DailySettlementMedicationRevenueAssembler;
import com.zxplat.application.shared.financial.medicationrevenue.PreviewDailySettlementMedicationRevenueResponse;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.financial.cashiersettlement.entity.CashierSettlement;
import com.zxplat.domain.financial.cashiersettlement.queries.model.CashierSettlementHistoryItemQueryModel;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.application.shared.practitioner.PractitionerRoleScopeLoader;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 门诊日结交账应用服务（AS-OP-FIN-004，IF-OP-DCL-01～07）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>Gate：登录、日期窗、款员岗（提交与撤回均须 {@code ROLE_CASHIER}）。</li>
 *   <li>Pre：未交账候选集、医保关联与子明细渠道 enrichment；患者分项就诊/在院预载（**BR-OP-DCL-032**）。</li>
 *   <li>Cmd：提交交账并挂载 payment。</li>
 *   <li>Asm：经 {@link OutpatientDailySettlementMapper} 装配响应（含 {@code patientSummaries}）；
 *       患者分项导出走 {@link AnnotatedExcelExporter}（对齐门诊费用明细）。</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar} →
 * {@code POST /api/app/outpatientDailySettlement/{methodName}}；不另写 RestController。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutpatientDailySettlementAppService {

    /** 写路径操作人门控（用户主键，审计字段）。 */
    private final CurrentOperatorResolver currentOperatorResolver;

    /** 交账候选集读侧（未交账 payment 在 Payment 聚合 QueryService，B.6.4）。 */
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    /** 交账头读侧（busNo 等本聚合字段）。 */
    private final CashierSettlementQueryService cashierSettlementQueryService;

    /** 交账历史展示名 enrich。 */
    private final CashierSettlementPartyNamesEnricher cashierSettlementPartyNamesEnricher;

    /** 交账写侧。 */
    private final CashierSettlementDomainService cashierSettlementDomainService;

    /** 经办人主数据读侧。 */
    private final PractitionerQueryService practitionerQueryService;

    /** 当前登录医务人员（会话 practitionerId）。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;

    /** 费用性质（fin_contract）读侧。 */
    private final ContractQueryService contractQueryService;

    /** 岗位人员预解析（款员提交/撤回与下拉）。 */
    private final PractitionerRoleScopeLoader practitionerRoleScopeLoader;

    /** Request/Response 映射。 */
    private final OutpatientDailySettlementMapper outpatientDailySettlementMapper;
    /** 收费折扣配置探测（日结列显隐；BR-OP-DCL-031）。 */
    private final ChargeDiscountApplySupport chargeDiscountApplySupport;

    /** 费用性质（合同）展示判定。 */
    private final ContractExpenseNatureAssembler contractExpenseNatureAssembler;

    /** 收款人多选可选软筛解析。 */
    private final DailySettlementCashierScopeResolver dailySettlementCashierScopeResolver;

    /** 科室 → location 范围与交账头快照辅助。 */
    private final DailySettlementOrgLocationScopeSupport dailySettlementOrgLocationScopeSupport;

    /** 药品收入 TAB 组装。 */
    private final DailySettlementMedicationRevenueAssembler dailySettlementMedicationRevenueAssembler;

    /** fin_type_code 字典读侧。 */
    private final TerminologyOptionLoader terminologyOptionLoader;

    /** payment.enterer_id ↔ Practitioner 主键归一（窗内收费人下拉）。 */
    private final PaymentEntererMatchResolver paymentEntererMatchResolver;

    /** payment 项目行与支付方式 enrichment。 */
    private final DailySettlementPaymentDetailLoader dailySettlementPaymentDetailLoader;

    /** 门诊就诊上下文批量读（患者分项身份字段）。 */
    private final EncounterContextReader encounterContextReader;

    /** 在院住院线判定（患者分项「是否住院」）。 */
    private final EncounterQueryService encounterQueryService;

    /**
     * IF-OP-DCL-01：门诊日结页初始化。
     *
     * @param request 占位请求
     * @return 默认结账日、费用性质（fin_contract）与收款人筛选项
     * @throws BusinessException 未登录时抛出 EX-OP-DCL-101
     */
    public LoadOutpatientDailySettlementPageInitResponse loadOutpatientDailySettlementPageInit(
        LoadOutpatientDailySettlementPageInitRequest request) {
        // Gate：须已登录；下拉主数据不因未绑定 Practitioner 而整页失败
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            OutpatientDailySettlementConstants.EX_OP_DCL_101,
            "页面初始化失败，请稍后重试");
        // Pre：默认收款人优先会话 practitionerId，回落 userId→Practitioner 映射
        Long currentCashierId = this.resolveCurrentCashierPractitionerId(operatorId);
        List<OptionDto> expensePropertyOptions = this.buildExpensePropertyOptions();
        List<OptionDto> cashierOptions = this.buildCashierOptions();
        LocalDate today = LocalDate.now();
        // Asm：只读初始化数据装配（收款人默认勾选由前端按 preview 窗内有流水人驱动）
        LoadOutpatientDailySettlementPageInitResponse response =
            this.outpatientDailySettlementMapper.toLoadOutpatientDailySettlementPageInitResponse(
                today,
                expensePropertyOptions,
                cashierOptions,
                currentCashierId);
        // Asm：折扣列显隐；未配置有效折扣时 false，前端不展示折扣合计
        response.setDiscountFeatureEnabled(chargeDiscountApplySupport.isDiscountFeatureEnabled());
        return response;
    }

    /**
     * IF-OP-DCL-02：门诊日结查询（未交账预览）。
     *
     * @param request 日期窗、经办人与费用性质展示过滤
     * @return 候选明细、渠道汇总与收入汇总
     * @throws BusinessException 参数非法或查询失败
     */
    public PreviewOutpatientDailySettlementResponse previewOutpatientDailySettlement(
        PreviewOutpatientDailySettlementRequest request) {
        try {
            // Gate：未登录拒绝查询
            Long operatorId = this.currentOperatorResolver.requireOperatorId(
                OutpatientDailySettlementConstants.EX_OP_DCL_103,
                "查询失败，请稍后重试");
            this.assertDateRangeValid(request.getDateFrom(), request.getDateTo());
            this.assertOrgIdRequired(request.getOrgId(), OutpatientDailySettlementConstants.EX_OP_DCL_102);
            // Pre：解析科室 location 白名单并组装预览查询（默认不按人硬筛）
            PreviewCashierSettlementQuery previewQuery = this.buildPreviewQuery(
                request,
                CashierSettlementType.OP_PAYMENT.getCode(),
                operatorId);
            // Pre：漏交扫描与窗内 enterer 自动带出（DD §2.6.5）
            LocalDateTime gapHardBlockEarliestAt =
                this.paymentReconciliationQueryService.findEarliestUnsettledPaymentBillTimeBeforeWindow(previewQuery);
            long gapSoftWarnCount =
                this.paymentReconciliationQueryService.countUnsettledPaymentsAfterWindow(previewQuery);
            // Pre：窗内 enterer_id 为医务人员主键（BR-OPC-016），规范后装配收款人下拉（不按人筛）
            List<Long> practitionerIdsInWindow =
                this.paymentEntererMatchResolver.resolvePractitionerIdsFromEntererIds(
                    this.paymentReconciliationQueryService.listDistinctEntererIdsInCashierSettlementWindow(
                        previewQuery));
            List<OptionDto> practitionerOptions =
                this.buildPractitionerOptions(practitionerIdsInWindow);
            // Pre：空选「全部」收窄到窗内可归一款员，保证 Σ 个人 = 全部（BR-OP-DCL-033）
            this.applyAllCashiersWindowScopeIfNeeded(
                previewQuery,
                request.getCashierIds(),
                practitionerIdsInWindow);
            // Pre：展示窗一次装载（含已交账）；未交账候选由同批内存切分，禁止再扫未交账实体（月窗性能）
            CashierSettlementSummaryPaymentBundle summaryBundle =
                this.paymentReconciliationQueryService.loadPaymentsForCashierSettlementSummary(previewQuery);
            PreviewCashierSettlementQueryModel previewModel =
                this.paymentReconciliationQueryService.toUnsettledPreviewModelFromSummaryBundle(summaryBundle);
            // Pre：展示汇总须含已交账流水，仅 paymentCount/items 保持未交账口径（BR-OP-DCL-014）
            List<UnsettledPaymentPreviewItemQueryModel> summaryPreviewItems = summaryBundle.getPreviewItems();
            List<PaymentReconciliationQueryModel> displayPaymentModels = summaryBundle.getPaymentModels();
            Set<Long> displayPaymentIds = this.collectPaymentIdsFromPreviewItems(summaryPreviewItems);
            Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId =
                this.loadRecDetailsByPaymentIds(displayPaymentIds);
            Map<String, Boolean> insuranceByContractBusNo =
                this.contractExpenseNatureAssembler.mapInsuranceFlagByContractBusNoIn(
                    this.collectContractBusNosFromPreviewItems(summaryPreviewItems));
            List<OptionDto> finTypeOptions =
                this.terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.FIN_TYPE_CODE);
            // Pre：展示窗内 payment 加载 charge_item（交账弹窗 enrichment + 折扣合计回落 BR-OP-DCL-031）
            Map<Long, List<ChargeItem>> chargeItemsByPaymentId =
                this.dailySettlementPaymentDetailLoader.loadChargeItemsByPaymentModels(displayPaymentModels);
            // Pre：患者分项身份与是否住院仅在显式请求时预载（BR-OP-DCL-032；月窗默认跳过）
            boolean includePatientSummaries = Boolean.TRUE.equals(request.getIncludePatientSummaries());
            Map<Long, OutpatientEncounterContextQueryModel> encounterByEncounterId = Map.of();
            Set<Long> hospitalizedPatientIds = Set.of();
            if (includePatientSummaries) {
                List<Long> encounterIdsOrdered = this.collectEncounterIdsOrdered(displayPaymentModels);
                encounterByEncounterId = this.buildOutpatientEncounterIndex(
                    this.encounterContextReader.listOutpatientContextsByEncounterIdsOrdered(encounterIdsOrdered));
                hospitalizedPatientIds = this.encounterQueryService.findPatientIdsWithActiveInpatientStay(
                    this.collectPatientIdsFromPaymentModels(displayPaymentModels));
            }
            // Asm：费用性质仅过滤 rows/summary 展示（按 fin_contract 判定）
            PreviewOutpatientDailySettlementResponse response =
                this.outpatientDailySettlementMapper.toPreviewOutpatientDailySettlementResponse(
                    previewModel,
                    summaryPreviewItems,
                    displayPaymentModels,
                    recDetailsByPaymentId,
                    chargeItemsByPaymentId,
                    encounterByEncounterId,
                    hospitalizedPatientIds,
                    request.getExpenseProperty(),
                    insuranceByContractBusNo,
                    finTypeOptions,
                    includePatientSummaries);
            this.applyDateRangeToSummary(response, request.getDateFrom(), request.getDateTo());
            response.setGapHardBlockEarliestAt(gapHardBlockEarliestAt);
            response.setGapHardBlockMessage(
                this.dailySettlementOrgLocationScopeSupport.buildGapHardBlockMessage(gapHardBlockEarliestAt));
            response.setGapSoftWarnCount(gapSoftWarnCount);
            response.setPractitionerIdsInWindow(practitionerIdsInWindow);
            response.setPractitionerOptions(practitionerOptions);
            return response;
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("门诊日结查询失败", runtimeException);
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_103,
                "查询失败，请稍后重试");
        }
    }

    /**
     * IF-OP-DCL-07：导出门诊日结患者分项 Excel（POI 真 xlsx；与预览同筛选/同口径）。
     *
     * <p>一行一结算单（payment）；含结算单号；药品按西药/中成药/中草药拆列（**BR-OP-DCL-032**）。</p>
     *
     * @param request 与 IF-OP-DCL-02 同筛
     * @return 导出响应（body 为 xlsx 字节）
     */
    public ExportOutpatientDailySettlementPatientResponse exportOutpatientDailySettlementPatientSummaries(
        PreviewOutpatientDailySettlementRequest request) {
        try {
            // Pre：导出必须装配患者分项；复用预览管线保证与页面同口径
            request.setIncludePatientSummaries(Boolean.TRUE);
            PreviewOutpatientDailySettlementResponse preview = this.previewOutpatientDailySettlement(request);
            List<OutpatientDailySettlementPatientExportRowDto> exportRows =
                this.outpatientDailySettlementMapper.toPatientExportRows(preview.getPatientSummaries());
            // Asm：AnnotatedExcelExporter 写真 xlsx（与门诊费用明细同栈；一行一结算单）
            byte[] body = AnnotatedExcelExporter.exportToXlsxBytes(
                OutpatientDailySettlementConstants.EXPORT_SHEET_NAME,
                exportRows,
                OutpatientDailySettlementPatientExportRowDto.class);
            return this.outpatientDailySettlementMapper.toExportPatientResponse(body, exportRows.size());
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("门诊日结患者分项导出失败", runtimeException);
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_108,
                "导出失败，请稍后重试");
        }
    }

    /**
     * IF-OP-DCL-08：导出门诊日结合计 Excel（POI 真 xlsx；四列网格版式；与预览同筛/同口径）。
     *
     * @param request 与 IF-OP-DCL-02 同筛
     * @return 导出响应（body 为 xlsx 字节）
     */
    public ExportOutpatientDailySettlementSummaryResponse exportOutpatientDailySettlementSummary(
        PreviewOutpatientDailySettlementRequest request) {
        try {
            // Pre：复用预览管线，保证导出与页面日结合计一致
            PreviewOutpatientDailySettlementResponse preview = this.previewOutpatientDailySettlement(request);
            boolean discountFeatureEnabled = this.chargeDiscountApplySupport.isDiscountFeatureEnabled();
            String cashierName = this.resolveCashierNamesForExport(request.getCashierIds());
            String dateRangeText = null;
            // 合计为空时导出表头仍可出，日期窗文案置空
            if (preview.getSummary() != null) {
                dateRangeText = preview.getSummary().getDateRange();
            }
            ChargeDailySettlementFormExcelExporter.FormModel formModel =
                ChargeDailySettlementFormExportAssembler.toOutpatientFormModel(
                    OutpatientDailySettlementConstants.SUMMARY_EXPORT_SHEET_NAME,
                    OutpatientDailySettlementConstants.SUMMARY_EXPORT_DOCUMENT_TITLE,
                    cashierName,
                    dateRangeText,
                    preview.getRows(),
                    preview.getSummary(),
                    discountFeatureEnabled);
            // Asm：表单网格 xlsx（与患者分项同 POI 栈，版式对齐日结单）
            byte[] body = ChargeDailySettlementFormExcelExporter.exportToXlsxBytes(formModel);
            int rowCount = ChargeDailySettlementFormExportAssembler.countExportRows(formModel);
            return this.outpatientDailySettlementMapper.toExportSummaryResponse(body, rowCount);
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("门诊日结合计导出失败", runtimeException);
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_109,
                "导出失败，请稍后重试");
        }
    }

    /**
     * IF-OP-DCL-03：确认门诊交账。
     *
     * @param request 与预览相同业务窗与经办人（不含 expenseProperty）
     * @return 交账头标识、单号与挂载条数
     * @throws BusinessException 参数非法、空候选或并发冲突
     */
    public SubmitOutpatientDailySettlementResponse submitOutpatientDailySettlement(
        SubmitOutpatientDailySettlementRequest request) {
        // Gate：登录、日期窗、科室与提交人必填
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            OutpatientDailySettlementConstants.EX_OP_DCL_102,
            "请选择有效的结账日期范围");
        Long submitterId = this.currentPractitionerResolver.requirePractitionerId(
            OutpatientDailySettlementConstants.EX_OP_DCL_102,
            "当前账号未绑定医务人员，无法提交交账");
        // Gate：提交人须为款员岗，财务/管理员不能代交
        if (!this.holdsCashierRole(submitterId)) {
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_102,
                "仅款员可提交交账");
        }
        this.assertDateRangeValid(request.getDateFrom(), request.getDateTo());
        this.assertOrgIdRequired(request.getOrgId(), OutpatientDailySettlementConstants.EX_OP_DCL_102);
        PreviewOutpatientDailySettlementRequest previewRequest = this.toPreviewRequestFromSubmit(request);
        PreviewCashierSettlementQuery previewQuery = this.buildPreviewQuery(
            previewRequest,
            CashierSettlementType.OP_PAYMENT.getCode(),
            operatorId);
        // Gate：漏交硬栏（DD §2.6.5）
        LocalDateTime gapHardBlockEarliestAt =
            this.paymentReconciliationQueryService.findEarliestUnsettledPaymentBillTimeBeforeWindow(previewQuery);
        if (gapHardBlockEarliestAt != null) {
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_106,
                this.dailySettlementOrgLocationScopeSupport.buildGapHardBlockMessage(gapHardBlockEarliestAt));
        }
        long gapSoftWarnCount =
            this.paymentReconciliationQueryService.countUnsettledPaymentsAfterWindow(previewQuery);
        // Pre：提交快照与「全部」收窄共用窗内收费人（须在锁定候选前完成，与预览同域）
        List<Long> practitionerIdsInWindow =
            this.paymentEntererMatchResolver.resolvePractitionerIdsFromEntererIds(
                this.paymentReconciliationQueryService.listDistinctEntererIdsInCashierSettlementWindow(previewQuery));
        // Pre：空选「全部」收窄到窗内可归一款员，与预览/逐人加总同域（BR-OP-DCL-033）
        this.applyAllCashiersWindowScopeIfNeeded(
            previewQuery,
            request.getCashierIds(),
            practitionerIdsInWindow);
        // Pre：提交前重新锁定候选集，paymentIds 须 ⊆ 未交账候选（BR-OP-DCL-018）
        PreviewCashierSettlementQueryModel locked =
            this.paymentReconciliationQueryService.previewUnsettledPaymentsForCashierSettlement(previewQuery);
        List<Long> selectedPaymentIds = request.getPaymentIds();
        this.assertPaymentIdsSubsetOfCandidates(
            selectedPaymentIds,
            locked,
            OutpatientDailySettlementConstants.EX_OP_DCL_105,
            OutpatientDailySettlementConstants.EX_OP_DCL_201);
        // Pre：头表笔数/总收入与日结同口径（不含工伤；挂载仍含工伤 payment）
        Integer paymentCount =
            this.outpatientDailySettlementMapper.resolveSelectedSettlementPaymentCount(
                locked.getItems(),
                selectedPaymentIds);
        BigDecimal totalIncome =
            this.outpatientDailySettlementMapper.resolveSelectedSettlementTotalIncome(
                locked.getItems(),
                selectedPaymentIds);
        String practitionerIds =
            this.dailySettlementOrgLocationScopeSupport.joinPractitionerIds(practitionerIdsInWindow);
        // Pre：请求转领域命令（不写 print_snapshot_json；收款不下推 locationIds）
        SubmitCashierSettlementCommand command = this.outpatientDailySettlementMapper.toSubmitCashierSettlementCommand(
            request,
            CashierSettlementType.OP_PAYMENT.getCode(),
            submitterId,
            operatorId,
            selectedPaymentIds,
            null,
            practitionerIds,
            paymentCount,
            totalIncome);
        this.applyOptionalEntererSoftFilterToCommand(command, previewQuery);
        // Cmd：单事务写交账头并挂载 payment
        Long settlementId = this.cashierSettlementDomainService.submitCashierSettlement(command);
        String busNo = this.cashierSettlementQueryService.findBusNoBySettlementId(settlementId);
        // Asm：返回交账标识与单号
        SubmitOutpatientDailySettlementResponse response =
            this.outpatientDailySettlementMapper.toSubmitOutpatientDailySettlementResponse(
                settlementId,
                busNo,
                paymentCount);
        response.setStatusEnum(CashierSettlementStatus.SUBMITTED.getCode());
        response.setGapSoftWarnCount(gapSoftWarnCount);
        return response;
    }

    /**
     * 门诊日结药品收入 TAB 预览（发药口径汇总 + 收费药品明细 + 未发提醒）。
     *
     * @param request 与日结查询相同筛选
     * @return 药品收入预览
     */
    public PreviewDailySettlementMedicationRevenueResponse previewOutpatientDailySettlementMedicationRevenue(
        PreviewOutpatientDailySettlementRequest request) {
        // Gate：登录、日期窗与科室必填
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            OutpatientDailySettlementConstants.EX_OP_DCL_103,
            "查询失败，请稍后重试");
        this.assertDateRangeValid(request.getDateFrom(), request.getDateTo());
        this.assertOrgIdRequired(request.getOrgId(), OutpatientDailySettlementConstants.EX_OP_DCL_102);
        PreviewCashierSettlementQuery previewQuery = this.buildPreviewQuery(
            request,
            CashierSettlementType.OP_PAYMENT.getCode(),
            operatorId);
        // Pre：加载 payment 与 charge_item 明细
        List<PaymentReconciliationQueryModel> paymentModels =
            this.paymentReconciliationQueryService.findPaymentQueryModelsForCashierSettlementSummary(previewQuery);
        Map<Long, List<ChargeItem>> chargeItemsByPaymentId =
            this.dailySettlementPaymentDetailLoader.loadChargeItemsByPaymentModels(paymentModels);
        List<OptionDto> finTypeOptions =
            this.terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.FIN_TYPE_CODE);
        // Asm：组装药品收入 TAB 响应
        return this.dailySettlementMedicationRevenueAssembler.assemble(
            paymentModels,
            chargeItemsByPaymentId,
            request.getDateFrom(),
            request.getDateTo(),
            finTypeOptions);
    }

    /**
     * 门诊交账历史分页。
     *
     * @param request 交账时刻窗与分页
     * @return 历史页
     */
    public PageOutpatientCashierSettlementHistoryResponse pageOutpatientCashierSettlementHistory(
        PageOutpatientCashierSettlementHistoryRequest request) {
        // Gate：登录与交账时刻窗必填
        this.currentOperatorResolver.requireOperatorId(
            OutpatientDailySettlementConstants.EX_OP_DCL_103,
            "查询失败，请稍后重试");
        this.assertDateRangeValid(request.getSubmittedFrom(), request.getSubmittedTo());
        // Pre：分页缺省与窗口裁剪（禁三元）
        int pageIndex = 0;
        if (request.getPageIndex() != null) {
            pageIndex = Math.max(0, request.getPageIndex());
        }
        int pageSize = 20;
        if (request.getPageSize() != null) {
            pageSize = Math.min(200, Math.max(1, request.getPageSize()));
        }
        // Pre：按交账提交时刻窗分页历史
        Page<CashierSettlementHistoryItemQueryModel> page = this.cashierSettlementQueryService.pageHistory(
            CashierSettlementType.OP_PAYMENT.getCode(),
            request.getSubmittedFrom(),
            request.getSubmittedTo(),
            PageRequest.of(pageIndex, pageSize));
        PageOutpatientCashierSettlementHistoryResponse response = new PageOutpatientCashierSettlementHistoryResponse();
        response.setPageIndex(pageIndex);
        response.setPageSize(pageSize);
        response.setTotal(page.getTotalElements());
        List<OutpatientCashierSettlementHistoryItemDto> items = new ArrayList<>();
        for (CashierSettlementHistoryItemQueryModel model : page.getContent()) {
            if (model == null) {
                continue;
            }
            OutpatientCashierSettlementHistoryItemDto dto = new OutpatientCashierSettlementHistoryItemDto();
            dto.setSettlementId(model.getSettlementId());
            dto.setBusNo(model.getBusNo());
            dto.setSubmittedAt(model.getSubmittedAt());
            dto.setDateFrom(model.getDateFrom());
            dto.setDateTo(model.getDateTo());
            dto.setPractitionerIds(model.getPractitionerIds());
            dto.setSubmitterId(model.getSubmitterId());
            dto.setApproverId(model.getApproverId());
            dto.setApprovedAt(model.getApprovedAt());
            dto.setOrgId(model.getOrgId());
            dto.setLocationId(model.getLocationId());
            dto.setPaymentCount(model.getPaymentCount());
            dto.setTotalIncome(model.getTotalIncome());
            dto.setCanReprintFromMounts(model.isCanReprintFromMounts());
            dto.setStatusEnum(model.getStatusEnum());
            dto.setStatusEnumText(this.resolveCashierSettlementStatusDisplay(model.getStatusEnum()));
            items.add(dto);
        }
        // Asm：回填交账人/审批人/科室名
        this.cashierSettlementPartyNamesEnricher.enrich(items);
        response.setItems(items);
        // Asm：历史分页响应
        return response;
    }

    /**
     * 加载门诊交账原单打印体（历史重打：按挂载 payment 现算，DD §8.G）。
     *
     * @param request 交账头主键
     * @return 现算打印体
     */
    public LoadOutpatientCashierSettlementVoucherResponse loadOutpatientCashierSettlementVoucher(
        LoadOutpatientCashierSettlementVoucherRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            OutpatientDailySettlementConstants.EX_OP_DCL_103,
            "查询失败，请稍后重试");
        // Gate：交账头必填
        if (request == null || request.getSettlementId() == null) {
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_102,
                "交账头不能为空");
        }
        // Pre：校验交账头存在且为门诊收款类型
        CashierSettlement settlement = this.cashierSettlementQueryService.findEntityById(request.getSettlementId());
        if (settlement == null
            || !CashierSettlementType.OP_PAYMENT.getCode().equals(settlement.getTypeEnum())) {
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_103,
                "交账记录不存在");
        }
        // Pre：按挂载 payment 组装与预览同构的 rows/summary
        CashierSettlementMountedVoucherDto mountedVoucher =
            this.rebuildOutpatientMountedVoucherFromMounts(settlement);
        // Asm：返回打印体
        LoadOutpatientCashierSettlementVoucherResponse response = new LoadOutpatientCashierSettlementVoucherResponse();
        response.setSettlementId(settlement.getId());
        response.setBusNo(settlement.getBusNo());
        response.setMountedVoucher(mountedVoucher);
        return response;
    }

    /**
     * 按交账头挂载 payment 现算门诊打印体。
     *
     * @param settlement 交账头实体
     * @return 打印体；无挂载时 summary 为空对象结构仍可打印表头
     */
    private CashierSettlementMountedVoucherDto rebuildOutpatientMountedVoucherFromMounts(
        CashierSettlement settlement) {
        Long settlementId = settlement.getId();
        // Pre：一次装载挂载 payment（避免头表双扫）
        CashierSettlementMountedPaymentBundle mountedBundle =
            this.paymentReconciliationQueryService.loadMountedPaymentsByCashierSettlementId(settlementId);
        List<UnsettledPaymentPreviewItemQueryModel> mountedItems = mountedBundle.getPreviewItems();
        List<PaymentReconciliationQueryModel> paymentModels = mountedBundle.getPaymentModels();
        PreviewCashierSettlementQueryModel previewModel = new PreviewCashierSettlementQueryModel();
        previewModel.setItems(mountedItems);
        previewModel.setPaymentCount(mountedItems.size());
        Set<Long> paymentIds = this.collectPaymentIdsFromPreviewItems(mountedItems);
        Map<Long, List<PaymentRecDetailQueryModel>> recDetailsByPaymentId =
            this.loadRecDetailsByPaymentIds(paymentIds);
        Map<String, Boolean> insuranceByContractBusNo =
            this.contractExpenseNatureAssembler.mapInsuranceFlagByContractBusNoIn(
                this.collectContractBusNosFromPreviewItems(mountedItems));
        List<OptionDto> finTypeOptions =
            this.terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.FIN_TYPE_CODE);
        // Pre：挂载现算同样预载就诊与是否住院，供患者分项重打
        List<Long> encounterIdsOrdered = this.collectEncounterIdsOrdered(paymentModels);
        Map<Long, OutpatientEncounterContextQueryModel> encounterByEncounterId =
            this.buildOutpatientEncounterIndex(
                this.encounterContextReader.listOutpatientContextsByEncounterIdsOrdered(encounterIdsOrdered));
        Set<Long> hospitalizedPatientIds =
            this.encounterQueryService.findPatientIdsWithActiveInpatientStay(
                this.collectPatientIdsFromPaymentModels(paymentModels));
        // 挂载现算取 rows/summary/patientSummaries；不装 charge_item（items enrich 对本路径无贡献）
        PreviewOutpatientDailySettlementResponse preview =
            this.outpatientDailySettlementMapper.toPreviewOutpatientDailySettlementResponse(
                previewModel,
                mountedItems,
                paymentModels,
                recDetailsByPaymentId,
                Map.of(),
                encounterByEncounterId,
                hospitalizedPatientIds,
                null,
                insuranceByContractBusNo,
                finTypeOptions,
                true);
        this.applyDateRangeToSummary(preview, settlement.getDateFrom(), settlement.getDateTo());
        CashierSettlementMountedVoucherDto mountedVoucher = new CashierSettlementMountedVoucherDto();
        mountedVoucher.setSchemaVersion(1);
        mountedVoucher.setCashierName(null);
        mountedVoucher.setSettlementPeriodText(this.formatSettlementPeriodText(settlement));
        // 挂载集合即本批口径；用主区 rows/summary/patientSummaries（与挂载集一致）
        if (preview != null) {
            mountedVoucher.setRows(preview.getRows());
            mountedVoucher.setSummary(preview.getSummary());
            mountedVoucher.setPatientSummaries(preview.getPatientSummaries());
        }
        List<String> paymentIdTexts = new ArrayList<>();
        for (Long paymentId : paymentIds) {
            if (paymentId != null) {
                paymentIdTexts.add(String.valueOf(paymentId));
            }
        }
        mountedVoucher.setPaymentIds(paymentIdTexts);
        return mountedVoucher;
    }

    /**
     * 格式化交账业务窗文案（date_from ～ date_to）。
     *
     * @param settlement 交账头
     * @return 时间窗文案；缺窗时回落 bus_no
     */
    private String formatSettlementPeriodText(CashierSettlement settlement) {
        LocalDateTime dateFrom = settlement.getDateFrom();
        LocalDateTime dateTo = settlement.getDateTo();
        if (dateFrom == null || dateTo == null) {
            return settlement.getBusNo();
        }
        return dateFrom.format(GeneralSharedConstants.DATE_TIME_FORMATTER)
            + " ~ "
            + dateTo.format(GeneralSharedConstants.DATE_TIME_FORMATTER);
    }

    /**
     * 撤回门诊待审交账（仅 SUBMITTED；须为款员岗）。
     *
     * @param request 交账头主键
     * @return 交账标识与单号
     * @throws BusinessException 无权限、状态非法或记录不存在
     */
    public WithdrawOutpatientDailySettlementResponse withdrawOutpatientDailySettlement(
        WithdrawOutpatientDailySettlementRequest request) {
        // Gate：须已登录
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            OutpatientDailySettlementConstants.EX_OP_DCL_102,
            "撤回失败，请稍后重试");
        if (request == null || request.getSettlementId() == null) {
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_102,
                "交账头不能为空");
        }
        CashierSettlement settlement = this.cashierSettlementQueryService.findEntityById(request.getSettlementId());
        if (settlement == null
            || !CashierSettlementType.OP_PAYMENT.getCode().equals(settlement.getTypeEnum())) {
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_103,
                "交账记录不存在");
        }
        // Gate：仅待审可撤回；须为款员岗
        this.assertWithdrawPermission(
            settlement,
            OutpatientDailySettlementConstants.EX_OP_DCL_107);
        WithdrawCashierSettlementCommand command = new WithdrawCashierSettlementCommand();
        command.setSettlementId(request.getSettlementId());
        command.setOperatorId(operatorId);
        // Cmd：清挂载并改态 WITHDRAWN
        this.cashierSettlementDomainService.withdrawCashierSettlement(command);
        WithdrawOutpatientDailySettlementResponse response = new WithdrawOutpatientDailySettlementResponse();
        response.setSettlementId(settlement.getId());
        response.setBusNo(settlement.getBusNo());
        return response;
    }

    /**
     * 当前医务人员是否挂了激活的款员岗（{@code ROLE_CASHIER} / {@code adm_pr_assign}）。
     *
     * @param practitionerId 当前经办人 Practitioner 主键
     * @return 是款员时为 true
     */
    private boolean holdsCashierRole(Long practitionerId) {
        // 未绑定医务人员没有岗位，不能当款员交账
        if (practitionerId == null) {
            return false;
        }
        Set<Long> cashierIds = this.practitionerRoleScopeLoader.resolvePractitionerIdsForActivePlatformRole(
            PlatformRoleCodeConstants.ROLE_CASHIER,
            null);
        return cashierIds.contains(practitionerId);
    }

    /**
     * 构造费用性质下拉：启用中合同 busNo → 展示名。
     *
     * @return 费用性质 OptionDto 列表
     */
    private List<OptionDto> buildExpensePropertyOptions() {
        List<OptionDto> options = new ArrayList<>();
        List<ContractListItemQueryModel> contracts = this.contractQueryService.listAllContracts();
        for (ContractListItemQueryModel contract : contracts) {
            if (contract == null) {
                continue;
            }
            if (Boolean.FALSE.equals(contract.getActiveFlag())) {
                continue;
            }
            if (StringUtils.isEmpty(contract.getBusNo()) || StringUtils.isEmpty(contract.getName())) {
                continue;
            }
            OptionDto option = new OptionDto();
            if (contract.getDisplayOrder() != null) {
                option.setSort(contract.getDisplayOrder().longValue());
            }
            option.setValue(contract.getBusNo().trim());
            option.setLabel(contract.getName().trim());
            options.add(option);
        }
        return options;
    }

    /**
     * 构造收款人下拉岗池：仅款员岗（{@code ROLE_CASHIER} / {@code adm_pr_assign}），供多选软筛。
     *
     * <p>不含管理员岗、不含财务岗：admin 仅当挂了款员岗，或查询后作为窗内实际收费人合并进下拉。
     * 空选表示不按人过滤。岗池直出 Option，不做 identity 用户态二次过滤。</p>
     *
     * @return 收款人 OptionDto 列表；永不为 null
     */
    private List<OptionDto> buildCashierOptions() {
        // Pre：仅款员岗在岗人员（adm_pr_assign + ROLE_CASHIER）；保留挂款员岗的 admin（excludePlatformAdmin=false）
        Page<Practitioner> page = this.practitionerRoleScopeLoader.pageActivePractitionersForPlatformRole(
            PlatformRoleCodeConstants.ROLE_CASHIER,
            null,
            null,
            PageRequest.of(0, OutpatientDailySettlementConstants.CASHIER_OPTION_PAGE_SIZE),
            true,
            false);
        List<OptionDto> options = new ArrayList<>();
        for (Practitioner practitioner : page.getContent()) {
            if (practitioner == null || practitioner.getId() == null) {
                continue;
            }
            OptionDto option = new OptionDto();
            option.setValue(String.valueOf(practitioner.getId()));
            if (practitioner.getName() != null) {
                option.setLabel(practitioner.getName());
            } else {
                option.setLabel(String.valueOf(practitioner.getId()));
            }
            options.add(option);
        }
        return options;
    }

    /**
     * 解析当前登录用户对应的收款人 Practitioner 主键。
     *
     * @param operatorUserId 当前登录用户主键
     * @return Practitioner 主键；无法解析则 null
     */
    private Long resolveCurrentCashierPractitionerId(Long operatorUserId) {
        Long practitionerId = this.currentPractitionerResolver.findPractitionerIdOrNull();
        if (practitionerId != null) {
            return practitionerId;
        }
        if (operatorUserId == null) {
            return null;
        }
        Practitioner practitioner = this.practitionerQueryService.findByUserId(operatorUserId);
        if (practitioner == null || practitioner.getId() == null) {
            return null;
        }
        return practitioner.getId();
    }

    /**
     * 解析收款人可选软筛（仅 cashierIds；空=不按人）。
     *
     * <p>人选软筛不按代交账权限拦截：岗池与窗内收费人均可勾选。</p>
     *
     * @param cashierIds 多选收款人
     * @param operatorId 当前登录用户
     * @return 筛选范围
     */
    private DailySettlementCashierScope resolveCashierScope(
        List<Long> cashierIds,
        Long operatorId) {
        Long currentCashierId = this.resolveCurrentCashierPractitionerId(operatorId);
        return this.dailySettlementCashierScopeResolver.resolve(
            cashierIds,
            currentCashierId,
            operatorId,
            OutpatientDailySettlementConstants.EX_OP_DCL_102);
    }

    /**
     * 组装预览查询：落 orgId（头表范围键）+ 可选 enterer 软筛。
     *
     * <p>收款不绑款台：{@code locationIds} 传 {@code null}，Payment 读侧<strong>不</strong>按
     * {@code location_id IN (科室下地点)} 过滤（payment 无科室列；误用会把候选扫空并把确认按钮灰掉）。</p>
     *
     * @param request    预览请求（含 orgId 与日期窗）
     * @param typeEnum   交账类型 code
     * @param operatorId 当前登录用户主键
     * @return 领域预览查询
     */
    private PreviewCashierSettlementQuery buildPreviewQuery(
        PreviewOutpatientDailySettlementRequest request,
        String typeEnum,
        Long operatorId) {
        // Pre：收款候选仅 type+时间窗（+可选人软筛）；不下推 org→location 白名单
        PreviewCashierSettlementQuery previewQuery = this.outpatientDailySettlementMapper.toPreviewCashierSettlementQuery(
            request,
            typeEnum,
            null);
        DailySettlementCashierScope cashierScope = this.resolveCashierScope(
            request.getCashierIds(),
            operatorId);
        this.applyCashierScopeToPreviewQuery(previewQuery, cashierScope);
        return previewQuery;
    }

    /**
     * 提交请求转预览请求（复用 org/日期窗与可选收款人软筛）。
     *
     * @param request 提交请求
     * @return 预览请求
     */
    private PreviewOutpatientDailySettlementRequest toPreviewRequestFromSubmit(
        SubmitOutpatientDailySettlementRequest request) {
        PreviewOutpatientDailySettlementRequest previewRequest = new PreviewOutpatientDailySettlementRequest();
        previewRequest.setDateFrom(request.getDateFrom());
        previewRequest.setDateTo(request.getDateTo());
        previewRequest.setOrgId(request.getOrgId());
        previewRequest.setCashierIds(request.getCashierIds());
        return previewRequest;
    }

    /**
     * 交账科室 Gate。
     *
     * @param orgId     科室主键
     * @param errorCode 异常码
     */
    private void assertOrgIdRequired(Long orgId, String errorCode) {
        if (orgId == null) {
            throw new BusinessException(errorCode, "请选择交账科室");
        }
    }

    /**
     * 窗内收费人 Practitioner 主键 → OptionDto 下拉（供前端合并进 cashierOptions）。
     *
     * <p>入参须已由 {@link PaymentEntererMatchResolver#resolvePractitionerIdsFromEntererIds} 归一。</p>
     *
     * @param practitionerIdsInWindow 窗内收费人 Practitioner 主键（去重）
     * @return 收费人选项
     */
    private List<OptionDto> buildPractitionerOptions(List<Long> practitionerIdsInWindow) {
        List<OptionDto> options = new ArrayList<>();
        if (practitionerIdsInWindow == null || practitionerIdsInWindow.isEmpty()) {
            return options;
        }
        List<Practitioner> practitioners =
            this.practitionerQueryService.findAllByIds(practitionerIdsInWindow);
        Map<Long, Practitioner> practitionerById = new LinkedHashMap<>();
        for (Practitioner practitioner : practitioners) {
            if (practitioner != null && practitioner.getId() != null) {
                practitionerById.put(practitioner.getId(), practitioner);
            }
        }
        for (Long practitionerId : practitionerIdsInWindow) {
            if (practitionerId == null) {
                continue;
            }
            Practitioner practitioner = practitionerById.get(practitionerId);
            OptionDto option = new OptionDto();
            option.setValue(String.valueOf(practitionerId));
            if (practitioner != null && practitioner.getName() != null) {
                option.setLabel(practitioner.getName());
            } else {
                option.setLabel(String.valueOf(practitionerId));
            }
            options.add(option);
        }
        return options;
    }

    /**
     * 可选软筛 entererMatchIds 写入提交命令（仅 previewQuery 已带软筛时）。
     *
     * @param command      提交命令
     * @param previewQuery 预览查询
     */
    private void applyOptionalEntererSoftFilterToCommand(
        SubmitCashierSettlementCommand command,
        PreviewCashierSettlementQuery previewQuery) {
        if (command == null || previewQuery == null) {
            return;
        }
        List<Long> entererMatchIds = previewQuery.getEntererMatchIds();
        if (entererMatchIds != null && !entererMatchIds.isEmpty()) {
            command.setEntererMatchIds(entererMatchIds);
        }
    }

    /**
     * 撤回权限 Gate：须为款员岗，且头表须为 SUBMITTED。
     *
     * @param settlement 交账头
     * @param errorCode  权限不足异常码
     */
    private void assertWithdrawPermission(CashierSettlement settlement, String errorCode) {
        // 无头不能撤回
        if (settlement == null) {
            throw new BusinessException(errorCode, "交账记录不存在");
        }
        // 已审或已撤回不可再撤，只允许待审
        if (!CashierSettlementStatus.isSubmitted(settlement.getStatusEnum())) {
            throw new BusinessException(errorCode, "仅待审交账可撤回");
        }
        Long currentPractitionerId = this.currentPractitionerResolver.findPractitionerIdOrNull();
        // 撤回只认款员岗，不认提交人、财务或管理员
        if (this.holdsCashierRole(currentPractitionerId)) {
            return;
        }
        throw new BusinessException(errorCode, "仅款员可撤回该交账");
    }

    /**
     * 交账状态 code → 展示名；未知 code 回落原值。
     *
     * @param statusEnum 状态 code
     * @return 展示名
     */
    private String resolveCashierSettlementStatusDisplay(String statusEnum) {
        if (StringUtils.isEmpty(statusEnum)) {
            return statusEnum;
        }
        for (CashierSettlementStatus status : CashierSettlementStatus.values()) {
            if (status.getCode().equals(statusEnum.trim())) {
                return status.getDisplay();
            }
        }
        return statusEnum;
    }

    /**
     * 日结时间范围 Gate：起止均须填写且止不早于起。
     *
     * @param dateFrom 日结时间起
     * @param dateTo   日结时间止
     * @throws BusinessException 范围缺失或不合法时
     */
    private void assertDateRangeValid(LocalDateTime dateFrom, LocalDateTime dateTo) {
        // Gate：日结时间起止均须填写
        if (dateFrom == null || dateTo == null) {
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_102,
                "请选择有效的日结时间范围");
        }
        // Gate：止不得早于起
        if (dateTo.isBefore(dateFrom)) {
            throw new BusinessException(
                OutpatientDailySettlementConstants.EX_OP_DCL_102,
                "请选择有效的日结时间范围");
        }
    }

    /**
     * 从 payment 读模型按出现顺序收集 encounterId（去重）。
     *
     * @param paymentModels payment 列表
     * @return 有序 encounterId
     */
    private List<Long> collectEncounterIdsOrdered(List<PaymentReconciliationQueryModel> paymentModels) {
        List<Long> encounterIds = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        // 无 payment 则无就诊可挂患者分项身份
        if (paymentModels == null) {
            return encounterIds;
        }
        for (PaymentReconciliationQueryModel paymentModel : paymentModels) {
            // 缺 encounter 的流水不能进患者分项就诊键
            if (paymentModel == null || paymentModel.getEncounterId() == null) {
                continue;
            }
            // 保序去重：首次出现的就诊优先
            if (!seen.contains(paymentModel.getEncounterId())) {
                seen.add(paymentModel.getEncounterId());
                encounterIds.add(paymentModel.getEncounterId());
            }
        }
        return encounterIds;
    }

    /**
     * 从 payment 读模型收集患者主键（去重），供「是否住院」批量判定。
     *
     * @param paymentModels payment 列表
     * @return 患者主键集合
     */
    private Set<Long> collectPatientIdsFromPaymentModels(List<PaymentReconciliationQueryModel> paymentModels) {
        Set<Long> patientIds = new LinkedHashSet<>();
        // 无流水则无需打在院查询
        if (paymentModels == null) {
            return patientIds;
        }
        for (PaymentReconciliationQueryModel paymentModel : paymentModels) {
            // 无患者主键无法判定是否住院
            if (paymentModel != null && paymentModel.getPatientId() != null) {
                patientIds.add(paymentModel.getPatientId());
            }
        }
        return patientIds;
    }

    /**
     * 门诊就诊上下文列表 → encounterId 索引（患者分项姓名/门诊号）。
     *
     * @param encounterContexts 就诊快照
     * @return encounterId → 上下文
     */
    private Map<Long, OutpatientEncounterContextQueryModel> buildOutpatientEncounterIndex(
        List<OutpatientEncounterContextQueryModel> encounterContexts) {
        Map<Long, OutpatientEncounterContextQueryModel> index = new LinkedHashMap<>();
        // 空列表时分项块回落「未知患者」
        if (encounterContexts == null) {
            return index;
        }
        for (OutpatientEncounterContextQueryModel context : encounterContexts) {
            // 无 encounterId 无法挂到 payment 分组
            if (context != null && context.getEncounterId() != null) {
                index.put(context.getEncounterId(), context);
            }
        }
        return index;
    }

    /**
     * 从交账预览行收集 payment 主键（去重保序）。
     *
     * @param previewItems 预览行列表
     * @return payment id 集合
     */
    private Set<Long> collectPaymentIdsFromPreviewItems(List<UnsettledPaymentPreviewItemQueryModel> previewItems) {
        Set<Long> paymentIds = new LinkedHashSet<>();
        // 空预览行：无 payment 可挂载/勾选
        if (previewItems == null) {
            return paymentIds;
        }
        for (UnsettledPaymentPreviewItemQueryModel item : previewItems) {
            // 跳过无主键行，避免候选集污染
            if (item != null && item.getPaymentId() != null) {
                paymentIds.add(item.getPaymentId());
            }
        }
        return paymentIds;
    }

    /**
     * 从交账预览行收集合同 busNo（去重保序）。
     *
     * @param previewItems 预览行列表
     * @return 合同 busNo 集合
     */
    private Set<String> collectContractBusNosFromPreviewItems(List<UnsettledPaymentPreviewItemQueryModel> previewItems) {
        Set<String> contractBusNos = new LinkedHashSet<>();
        if (previewItems == null) {
            return contractBusNos;
        }
        for (UnsettledPaymentPreviewItemQueryModel item : previewItems) {
            if (item == null || item.getContractNo() == null) {
                continue;
            }
            String busNo = item.getContractNo().trim();
            if (!busNo.isEmpty()) {
                contractBusNos.add(busNo);
            }
        }
        return contractBusNos;
    }

    /**
     * 按 payment id 批量加载支付明细读模型（分批 IN，避免 N+1）。
     *
     * @param paymentIds payment 主键集合
     * @return paymentId → 明细列表
     */
    private Map<Long, List<PaymentRecDetailQueryModel>> loadRecDetailsByPaymentIds(Set<Long> paymentIds) {
        return this.paymentReconciliationQueryService.mapPaymentRecDetailsByPaymentIds(paymentIds);
    }

    /**
     * 将日结时间起止写入预览响应汇总块的 dateRange 展示文案。
     *
     * @param response 预览响应
     * @param dateFrom 日结时间起
     * @param dateTo   日结时间止
     */
    private void applyDateRangeToSummary(
        PreviewOutpatientDailySettlementResponse response,
        LocalDateTime dateFrom,
        LocalDateTime dateTo) {
        if (response == null || response.getSummary() == null) {
            // 无汇总块时不改写 dateRange
            return;
        }
        String rangeText = dateFrom.format(GeneralSharedConstants.DATE_TIME_FORMATTER)
            + " ~ " + dateTo.format(GeneralSharedConstants.DATE_TIME_FORMATTER);
        response.getSummary().setDateRange(rangeText);
    }

    /**
     * 校验勾选 payment 主键均属于当前未交账候选集。
     *
     * @param paymentIds       请求勾选列表
     * @param lockedPreview    提交前锁定的未交账预览
     * @param invalidExCode    越权 ID 异常码
     * @param emptyExCode      空列表异常码
     */
    private void assertPaymentIdsSubsetOfCandidates(
        List<Long> paymentIds,
        PreviewCashierSettlementQueryModel lockedPreview,
        String invalidExCode,
        String emptyExCode) {
        if (paymentIds == null || paymentIds.isEmpty()) {
            throw new BusinessException(emptyExCode, "请至少选择一笔待交账流水");
        }
        Set<Long> candidateIds;
        // 无锁定预览则按空候选集校验勾选
        if (lockedPreview == null) {
            candidateIds = this.collectPaymentIdsFromPreviewItems(null);
        } else {
            candidateIds = this.collectPaymentIdsFromPreviewItems(lockedPreview.getItems());
        }
        for (Long paymentId : paymentIds) {
            // 勾选须 ⊆ 未交账候选，防并发交账越权
            if (paymentId == null || !candidateIds.contains(paymentId)) {
                throw new BusinessException(
                    invalidExCode,
                    "所选流水不在待交账范围内或已变更，请刷新后重试");
            }
        }
    }

    /**
     * 按 payment 主键过滤读模型（保序）。
     *
     * @param paymentModels 展示窗 payment 读模型
     * @param paymentIds    目标主键集合
     * @return 命中子集
     */
    private List<PaymentReconciliationQueryModel> filterPaymentModelsByIds(
        List<PaymentReconciliationQueryModel> paymentModels,
        Set<Long> paymentIds) {
        List<PaymentReconciliationQueryModel> result = new ArrayList<>();
        if (paymentModels == null || paymentIds == null || paymentIds.isEmpty()) {
            return result;
        }
        for (PaymentReconciliationQueryModel paymentModel : paymentModels) {
            if (paymentModel != null
                && paymentModel.getId() != null
                && paymentIds.contains(paymentModel.getId())) {
                result.add(paymentModel);
            }
        }
        return result;
    }

    /**
     * 将收款人筛选范围写入预览查询（entererMatchIds）。
     *
     * @param previewQuery 日结预览/提交共用查询
     * @param cashierScope 已解析范围
     */
    private void applyCashierScopeToPreviewQuery(
        PreviewCashierSettlementQuery previewQuery,
        DailySettlementCashierScope cashierScope) {
        if (previewQuery == null || cashierScope == null) {
            return;
        }
        List<Long> entererMatchIds = cashierScope.entererMatchIds();
        if (entererMatchIds == null || entererMatchIds.isEmpty()) {
            return;
        }
        previewQuery.setEntererMatchIds(entererMatchIds);
    }

    /**
     * 空选「全部款员」时把汇总域收窄为窗内可归一收费人（**BR-OP-DCL-033**）。
     *
     * <p>未传 {@code cashierIds} 时，若已解析出窗内 Practitioner，则写入与逐人软筛相同的
     * {@code entererMatchIds}，排除无主/不可归一 enterer，保证「全部」金额 = 各收费人金额代数和。
     * 已按人软筛或窗内无人时不改写。</p>
     *
     * @param previewQuery            日结预览/提交共用查询（可写 entererMatchIds）
     * @param requestCashierIds       请求多选收款人；空=全部
     * @param practitionerIdsInWindow 窗内已归一 Practitioner 主键（不按人筛扫出）
     */
    private void applyAllCashiersWindowScopeIfNeeded(
        PreviewCashierSettlementQuery previewQuery,
        List<Long> requestCashierIds,
        List<Long> practitionerIdsInWindow) {
        if (previewQuery == null) {
            return;
        }
        // 已勾选具体款员：沿用软筛，不收窄为「全部」
        if (requestCashierIds != null && !requestCashierIds.isEmpty()) {
            return;
        }
        // 窗内无收费人：保持不按人过滤（本窗无流水时汇总本就为空）
        if (practitionerIdsInWindow == null || practitionerIdsInWindow.isEmpty()) {
            return;
        }
        List<Long> existingMatchIds = previewQuery.getEntererMatchIds();
        // 已有 enterer 软筛时不覆盖（防御：buildPreviewQuery 已写入人选）
        if (existingMatchIds != null && !existingMatchIds.isEmpty()) {
            return;
        }
        // 全部 ≡ 窗内每个可归一收费人：与逐人查询并集同域，钱不差
        List<Long> windowEntererMatchIds =
            this.paymentEntererMatchResolver.resolveEntererMatchIds(practitionerIdsInWindow, null);
        previewQuery.setEntererMatchIds(windowEntererMatchIds);
    }

    /**
     * 导出走款员展示名：按请求 cashierIds 批量查 Practitioner.name，顿号拼接。
     *
     * <p>空选（全部款员，**BR-OP-DCL-033**）返回「全部」，与国基 FE 哨兵文案一致。</p>
     *
     * @param cashierIds 收款人主键；可空
     * @return 款员展示文案
     */
    private String resolveCashierNamesForExport(List<Long> cashierIds) {
        // 空选=全部款员：导出抬头写「全部」，避免空白与页面不一致
        if (cashierIds == null || cashierIds.isEmpty()) {
            return "全部";
        }
        List<Practitioner> practitioners = this.practitionerQueryService.findAllByIds(cashierIds);
        if (practitioners == null || practitioners.isEmpty()) {
            return "";
        }
        List<String> names = new ArrayList<>();
        for (Practitioner practitioner : practitioners) {
            if (practitioner == null || StringUtils.isEmpty(practitioner.getName())) {
                continue;
            }
            names.add(practitioner.getName().trim());
        }
        if (names.isEmpty()) {
            return "";
        }
        return String.join("、", names);
    }
}
