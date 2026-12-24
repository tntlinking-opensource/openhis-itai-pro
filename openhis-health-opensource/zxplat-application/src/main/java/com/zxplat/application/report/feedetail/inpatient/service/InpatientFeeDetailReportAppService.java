/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package com.zxplat.application.report.feedetail.inpatient.service;

import com.zxplat.application.shared.chargediscount.ChargeDiscountApplySupport;
import com.zxplat.application.shared.practitioner.PractitionerCashierOptionProvider;
import com.zxplat.application.outpatient.financial.feedetail.assembler.OutpatientFeeDetailAssembler;
import com.zxplat.application.outpatient.financial.feedetail.dto.OutpatientFeeDetailAmountSummaryDto;
import com.zxplat.application.outpatient.financial.feedetail.dto.OutpatientFeeDetailEncounterBlockDto;
import com.zxplat.application.outpatient.financial.feedetail.dto.OutpatientFeeDetailExportRowDto;
import com.zxplat.application.outpatient.financial.feedetail.dto.OutpatientFeeDetailLineDto;
import com.zxplat.application.outpatient.financial.feedetail.mapper.OutpatientFeeDetailMapper;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryFooterDto;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryRowDto;
import com.zxplat.application.report.feedetail.inpatient.assembler.InpatientFeeDetailReportBlockAssembler;
import com.zxplat.application.report.feedetail.inpatient.mapper.InpatientFeeDetailReportMapper;
import com.zxplat.application.report.feedetail.inpatient.request.ExportInpatientFeeDetailReportRequest;
import com.zxplat.application.report.feedetail.inpatient.request.LoadInpatientFeeDetailReportPageInitRequest;
import com.zxplat.application.report.feedetail.inpatient.request.PageInpatientFeeDetailReportRequest;
import com.zxplat.application.report.feedetail.inpatient.request.SummarizeInpatientFeeDetailReportRequest;
import com.zxplat.application.report.feedetail.inpatient.response.ExportInpatientFeeDetailReportResponse;
import com.zxplat.application.report.feedetail.inpatient.response.LoadInpatientFeeDetailReportPageInitResponse;
import com.zxplat.application.report.feedetail.inpatient.response.PageInpatientFeeDetailReportResponse;
import com.zxplat.application.report.feedetail.inpatient.response.SummarizeInpatientFeeDetailPurchaseCornerResponse;
import com.zxplat.application.report.feedetail.inpatient.response.SummarizeInpatientFeeDetailReportResponse;
import com.zxplat.application.report.feedetail.inpatient.support.InpatientFeeDetailReportQuerySupport;
import com.zxplat.application.report.feedetail.support.FeeDetailReportFinTypeSummaryAssembler;
import com.zxplat.application.shared.financial.PaymentEntererMatchResolver;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.report.FeeDetailMatchedScopePurchaseTotalSupport;
import com.zxplat.application.shared.report.ReportDateTimeWindowSupport;
import com.zxplat.application.shared.report.ReportExportSaleAmountAlignSupport;
import com.zxplat.application.shared.report.ReportPatientSettlementContextAssembler;
import com.zxplat.domain.administration.chargeitem.query.FeeDetailFinTypeSummaryQueryModel;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailChargeRowQueryModel;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailEncounterBlockQueryModel;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailPageQuery;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.share.constants.FeeDetailReportConstants;
import com.zxplat.domain.share.constants.InpatientFeeDetailReportConstants;
import com.zxplat.domain.share.constants.OutpatientFeeDetailConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.util.AnnotatedExcelExporter;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 住院费用明细报表应用服务（AS-RPT-009，IF-RPT-IFD-01～05）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>Gate：登录、日期窗、收退 Tab、呈现模式、汇总维度白名单与分页参数。</li>
 *   <li>Pre：{@link InpatientFeeDetailReportQuerySupport} scope 预解析与跨聚合 enrichment；
 *       进价列角 IF-05 独立异步回填。</li>
 *   <li>Cmd：无写库。</li>
 *   <li>Asm：多维净汇总（{@link FeeDetailReportFinTypeSummaryAssembler#assembleSummaryRows}）、就诊块明细与导出。</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar} →
 * {@code POST /api/app/inpatientFeeDetailReport/{methodName}}；不另写 RestController。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InpatientFeeDetailReportAppService {

    /** 读路径登录门禁。 */
    private final CurrentOperatorResolver currentOperatorResolver;

    /** 收费明细事实读侧。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /** 住院科室主数据读侧。 */
    private final OrganizationQueryService organizationQueryService;

    /** 收费员读侧。 */
    private final PractitionerQueryService practitionerQueryService;

    /** payment enterer_id 匹配。 */
    private final PaymentEntererMatchResolver paymentEntererMatchResolver;

    /** 术语下拉与 fin_type 译文。 */
    private final TerminologyOptionLoader terminologyOptionLoader;

    /** 收费员下拉过滤。 */
    private final PractitionerCashierOptionProvider practitionerCashierOptionProvider;

    /** 住院费用明细 scope 预解析。 */
    private final InpatientFeeDetailReportQuerySupport inpatientFeeDetailReportQuerySupport;

    /** definition → fin_type 合并装配。 */
    private final FeeDetailReportFinTypeSummaryAssembler feeDetailReportFinTypeSummaryAssembler;

    /** 就诊块 enrichment 装配。 */
    private final InpatientFeeDetailReportBlockAssembler inpatientFeeDetailReportBlockAssembler;

    /** 复用门诊费用明细导出行映射。 */
    private final OutpatientFeeDetailMapper outpatientFeeDetailMapper;

    /** 复用门诊金额装配（导出「优惠抹零」独立行）。 */
    private final OutpatientFeeDetailAssembler outpatientFeeDetailAssembler;

    /** Request/Response 映射。 */
    private final InpatientFeeDetailReportMapper inpatientFeeDetailReportMapper;

    /** 费用性质下拉（fin_contract.bus_no）。 */
    private final ReportPatientSettlementContextAssembler reportPatientSettlementContextAssembler;

    /** 收费折扣配置探测（ACTIVE 配置 &gt; 0）。 */
    private final ChargeDiscountApplySupport chargeDiscountApplySupport;

    /** 明细分页页脚：命中 scope 历史进价合计。 */
    private final FeeDetailMatchedScopePurchaseTotalSupport feeDetailMatchedScopePurchaseTotalSupport;

    /**
     * IF-RPT-IFD-01：住院费用明细报表页初始化。
     *
     * @param request 空体占位
     * @return 默认日期、筛选项、汇总/明细 Tab
     * @throws BusinessException 未登录或主数据失败时抛出 {@code EX-RPT-IFD-101}
     */
    public LoadInpatientFeeDetailReportPageInitResponse loadInpatientFeeDetailReportPageInit(
        LoadInpatientFeeDetailReportPageInitRequest request) {
        // Gate：须已登录方可加载租户内主数据，拒绝匿名拉下拉
        this.currentOperatorResolver.requireOperatorId(
            InpatientFeeDetailReportConstants.EX_RPT_IFD_101,
            "页面配置加载失败，请稍后重试");
        try {
            LocalDate today = LocalDate.now();
            String defaultFrom = ReportDateTimeWindowSupport.formatDayStart(today);
            String defaultTo = ReportDateTimeWindowSupport.formatDayEnd(today);
            // Pre：住院入院科室下拉（入院科室口径，供科室筛选）
            List<OptionDto> departmentOptions = this.buildDepartmentOptions();
            // Pre：收费员下拉（在职且绑定系统用户）
            List<OptionDto> cashierOptions = this.buildCashierOptions();
            // Pre：收退 Tab / 费用大类 / fin_type 细分类术语
            List<OptionDto> tradeDirectionOptions = this.buildTradeDirectionOptions();
            List<OptionDto> feeCategoryOptions = this.buildFeeCategoryOptions();
            List<OptionDto> finTypeSubCategoryOptions =
                this.terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.FIN_TYPE_CODE);
            List<OptionDto> feeNatureOptions = this.reportPatientSettlementContextAssembler.loadFeeNatureOptions();
            List<OptionDto> settlementStatusOptions = this.buildSettlementStatusOptions();
            // Asm：装配 init 响应（默认今日 00:00:00～23:59:59、呈现模式、汇总维度与默认汇总 Tab）
            LoadInpatientFeeDetailReportPageInitResponse response =
                this.inpatientFeeDetailReportMapper.toLoadPageInitResponse(
                    defaultFrom,
                    defaultTo,
                    InpatientFeeDetailReportConstants.DEFAULT_PAGE_SIZE,
                    tradeDirectionOptions,
                    feeCategoryOptions,
                    finTypeSubCategoryOptions,
                    finTypeSubCategoryOptions,
                    finTypeSubCategoryOptions,
                    departmentOptions,
                    cashierOptions,
                    this.buildPresentationModeOptions(),
                    InpatientFeeDetailReportConstants.DEFAULT_ACTIVE_TAB,
                    feeNatureOptions,
                    settlementStatusOptions,
                    this.buildSummaryDimensionOptions());
            // Asm：是否已配置有效折扣，供明细 Tab 优惠/实收列
            response.setDiscountFeatureEnabled(this.chargeDiscountApplySupport.isDiscountFeatureEnabled());
            return response;
        } catch (BusinessException businessException) {
            // 业务码原样上抛，避免二次包装丢失语义
            throw businessException;
        } catch (RuntimeException runtimeException) {
            // Gate：主数据异常映射报表初始化失败码
            log.error("住院费用明细报表页初始化失败", runtimeException);
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_101,
                "页面配置加载失败，请稍后重试");
        }
    }

    /**
     * IF-RPT-IFD-02：费用明细多维净汇总。
     *
     * <p>收退 Tab 强制 ALL（净视角）；与明细同日期/科室等筛选。
     * 汇总维度默认 FIN_TYPE；亦可 DEPARTMENT / FEE_CATEGORY / ITEM。</p>
     *
     * @param request 筛选条件（收退方向强制 ALL）+ 可选 summaryDimension
     * @return 汇总行 + 页脚
     * @throws BusinessException 未登录 {@code EX-RPT-IFD-101}；日期/维度非法 {@code EX-RPT-IFD-102}；
     *     查询/数据不完整 {@code EX-RPT-IFD-103}
     */
    public SummarizeInpatientFeeDetailReportResponse summarizeInpatientFeeDetailReport(
        SummarizeInpatientFeeDetailReportRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            InpatientFeeDetailReportConstants.EX_RPT_IFD_101,
            "费用明细汇总失败，请稍后重试");
        // Gate：日期闭区间必填且止日不早于起日；汇总不校验收退/分页
        this.validateQueryWindow(request.getDateFrom(), request.getDateTo(), null, null, null);
        // Gate：汇总维度白名单；空回落 FIN_TYPE，非法码 → EX-RPT-IFD-102
        String summaryDimension = this.normalizeAndValidateSummaryDimension(request.getSummaryDimension());
        try {
            // Asm：Request → Query（Mapper 内强制 tradeDirection=ALL）
            OutpatientFeeDetailPageQuery query = this.inpatientFeeDetailReportMapper.toSummarizeQuery(request);
            this.applyEntererMatchToFeeDetailQuery(query);
            // Pre：汇总不展示医保分摊列；按账单日窗取 scope（仅一次轻量查反结 REFUNDED 快照剔源 SETTLED）
            query.setSkipYbFundAmountAttach(Boolean.TRUE);
            this.inpatientFeeDetailReportQuerySupport.prepareInpatientFeeDetailSummarizeScopesFromChargeBill(query);
            // Pre：仅 FIN_TYPE 走 definition 域汇总；科室/大类/品规直接物化行分桶，禁止先全窗 definition 再丢弃
            List<FeeDetailFinTypeSummaryQueryModel> domainRows = List.of();
            Map<String, String> finTypeLabelByCode = Map.of();
            if (FeeDetailReportConstants.SUMMARY_DIMENSION_FIN_TYPE.equals(summaryDimension)) {
                domainRows = this.chargeItemQueryService.summarizeInpatientFeeDetailByFinType(query);
                finTypeLabelByCode =
                    this.terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.FIN_TYPE_CODE);
            }
            // Asm：按汇总维度合并（含行级进价；禁止为提速清空进价列）
            List<FeeDetailReportSummaryRowDto> rows =
                this.feeDetailReportFinTypeSummaryAssembler.assembleSummaryRows(
                    summaryDimension,
                    query,
                    domainRows,
                    finTypeLabelByCode,
                    InpatientFeeDetailReportConstants.EX_RPT_IFD_103,
                    "统计数据不完整，请联系管理员核对收费项目配置");
            // Pre：支付头优惠去重合计（叠 Payment 后链路去重；禁摊到维度行）
            BigDecimal discountAmountTotal;
            if (query.getResolvedDiscountAmountTotal() != null) {
                discountAmountTotal = query.getResolvedDiscountAmountTotal();
            } else {
                discountAmountTotal =
                    this.chargeItemQueryService.summarizeOutpatientFeeDetailCashierDiscountFromPreloadedScope(query);
            }
            // Asm：页脚金额行加总（进价=各汇总行进价加总）；科室维人次全窗去重
            FeeDetailReportSummaryFooterDto footer =
                this.feeDetailReportFinTypeSummaryAssembler.assembleFooter(
                    rows, discountAmountTotal, summaryDimension, query);
            return this.inpatientFeeDetailReportMapper.toSummarizeResponse(rows, footer);
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("住院费用明细报表汇总失败", runtimeException);
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_103,
                "费用明细汇总失败，请稍后重试");
        }
    }

    /**
     * IF-RPT-IFD-03：住院就诊块明细分页。
     *
     * <p>默认 {@code lineMergeMode=BY_DEFINITION}（空亦同）：仅对本页各就诊块装配后的行按
     * 产品品规 {@code product_table+product_id+quantityUnit}（无产品回落定价行 definitionId）净合并
     * （退费数量取负）；显式 {@code LINE} 才逐条展示。页脚全量 summary / 进价列角不受影响。</p>
     *
     * @param request 筛选与分页（含可选 lineMergeMode）
     * @return 就诊块分页 + 全量 summary
     * @throws BusinessException 未登录 {@code EX-RPT-IFD-101}；日期/Tab/分页/合并模式非法 {@code EX-RPT-IFD-102}；
     *     查询/数据不完整 {@code EX-RPT-IFD-103}
     */
    public PageInpatientFeeDetailReportResponse pageInpatientFeeDetailReport(
        PageInpatientFeeDetailReportRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            InpatientFeeDetailReportConstants.EX_RPT_IFD_101,
            "费用明细查询失败，请稍后重试");
        // Gate：日期闭区间、收退 Tab 与分页窗口合法
        this.validateQueryWindow(
            request.getDateFrom(),
            request.getDateTo(),
            request.getTradeDirection(),
            request.getPageNo(),
            request.getPageSize());
        // Gate：明细行合并模式白名单；空默认 BY_DEFINITION，LINE=不并
        boolean mergeByDefinition = this.isMergeByDefinition(request.getLineMergeMode());
        try {
            // Asm：Request → Query
            OutpatientFeeDetailPageQuery query = this.inpatientFeeDetailReportMapper.toPageQuery(request);
            this.applyEntererMatchToFeeDetailQuery(query);
            // Pre：明细分页专路径（禁止满月已结实体预载；无待结时回落已结 DB 分页）
            this.inpatientFeeDetailReportQuerySupport.prepareInpatientFeeDetailPageScopes(query);
            // Pre：域层按就诊块分页（本页块）
            Page<OutpatientFeeDetailEncounterBlockQueryModel> blockPage =
                this.chargeItemQueryService.pageInpatientFeeDetailEncounterBlocks(query);
            // Asm：就诊块 enrichment；可选块内按产品品规合并（不影响页脚 summary）
            List<OutpatientFeeDetailEncounterBlockDto> blockDtos =
                this.inpatientFeeDetailReportBlockAssembler.assembleEncounterBlockDtos(
                    blockPage.getContent(), query, mergeByDefinition);
            // Asm：页脚售价（投影合计或 SQL SUM），禁止全日窗实体；与 lineMergeMode 无关
            OutpatientFeeDetailAmountSummaryDto summary = this.buildGlobalSummary(query);
            // Asm：包装分页响应；pageNo 回写钳制后的实际页
            PageInpatientFeeDetailReportResponse response =
                this.inpatientFeeDetailReportMapper.toPageResponse(
                    blockDtos, blockPage.getTotalElements(), summary, request);
            response.setPageNo(blockPage.getNumber() + 1);
            // Asm：分页同步折扣显隐（BR-RPT-IFD-008），与 init 同真源
            response.setDiscountFeatureEnabled(this.chargeDiscountApplySupport.isDiscountFeatureEnabled());
            return response;
        } catch (IllegalArgumentException illegalArgumentException) {
            // 配置/定价缺口映射数据不完整码，引导财务核对收费项目
            log.warn("住院费用明细数据不完整: {}", illegalArgumentException.getMessage());
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_103,
                "费用数据不完整，请联系管理员核对收费项目配置");
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("住院费用明细报表明细分页失败", runtimeException);
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_103,
                "费用明细查询失败，请稍后重试");
        }
    }

    /**
     * IF-RPT-IFD-05：明细分页进价列角（异步回填页脚「进价合计」）。
     *
     * <p>与 IF-03 筛选同口径（日期/科室/收退/结算状态等；分页字段忽略）；不返回就诊块。
     * 列表首屏应先调 IF-03（售价列角已出），再调本 IF。正确性：全命中 scope 进价代数和，
     * 与导出全窗行进价同管线（DD §2.4 Type A / BR-RPT-PUR-CORNER-001～002）；
     * 须剔反结源 SETTLED（**BR-RPT-IFD-013** / **BR-IP-RVS-011**），与页脚售价、汇总进价对平。</p>
     *
     * @param request 与明细分页同筛选（分页字段忽略）
     * @return 进价合计
     * @throws BusinessException 未登录 {@code EX-RPT-IFD-101}；日期非法 {@code EX-RPT-IFD-102}；
     *     查询失败 {@code EX-RPT-IFD-103}
     */
    public SummarizeInpatientFeeDetailPurchaseCornerResponse summarizeInpatientFeeDetailPurchaseCorner(
        PageInpatientFeeDetailReportRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            InpatientFeeDetailReportConstants.EX_RPT_IFD_101,
            "费用明细查询失败，请稍后重试");
        // Gate：日期/收退合法；分页占位避免校验拒
        this.validateQueryWindow(
            request.getDateFrom(),
            request.getDateTo(),
            request.getTradeDirection(),
            1,
            InpatientFeeDetailReportConstants.DEFAULT_PAGE_SIZE);
        try {
            // Asm：Request → Query（与 IF-03 同筛选）
            OutpatientFeeDetailPageQuery query = this.inpatientFeeDetailReportMapper.toPageQuery(request);
            this.applyEntererMatchToFeeDetailQuery(query);
            // Pre：明细分页专路径预解析命中 scope（与 IF-03 同口径）
            this.inpatientFeeDetailReportQuerySupport.prepareInpatientFeeDetailPageScopes(query);
            // Asm：仅历史进价代数和
            BigDecimal purchaseAmountTotal =
                this.feeDetailMatchedScopePurchaseTotalSupport.sumPurchaseAmountForMatchedScope(query);
            SummarizeInpatientFeeDetailPurchaseCornerResponse response =
                new SummarizeInpatientFeeDetailPurchaseCornerResponse();
            response.setPurchaseAmountTotal(purchaseAmountTotal);
            return response;
        } catch (IllegalArgumentException illegalArgumentException) {
            log.warn("住院费用明细进价列角数据不完整: {}", illegalArgumentException.getMessage());
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_103,
                "费用数据不完整，请联系管理员核对收费项目配置");
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("住院费用明细进价列角失败", runtimeException);
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_103,
                "费用明细查询失败，请稍后重试");
        }
    }

    /**
     * IF-RPT-IFD-04：导出当前 Tab（仅 SUMMARY 或 DETAIL）。
     *
     * <p>DETAIL 且 {@code lineMergeMode=BY_DEFINITION} 时，各扫描批块内按产品品规合并后再展平行；
     * SUMMARY 忽略合并模式。</p>
     *
     * @param request 筛选 + presentationMode + 可选 lineMergeMode
     * @return xlsx 字节流与行数
     * @throws BusinessException 未登录 {@code EX-RPT-IFD-101}；日期/呈现模式/合并模式非法 {@code EX-RPT-IFD-102}；
     *     数据不完整 {@code EX-RPT-IFD-103}；导出失败 {@code EX-RPT-IFD-104}
     */
    public ExportInpatientFeeDetailReportResponse exportInpatientFeeDetailReport(
        ExportInpatientFeeDetailReportRequest request) {
        // Gate：须已登录
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            InpatientFeeDetailReportConstants.EX_RPT_IFD_101,
            "导出失败，请稍后重试");
        // Gate：日期闭区间与收退 Tab（导出不校验分页）
        this.validateQueryWindow(request.getDateFrom(), request.getDateTo(), request.getTradeDirection(), null, null);
        String presentationMode = trimPresentationMode(request.getPresentationMode());
        // Gate：导出必须指定当前 Tab，禁止空/非法 mode 默导全量
        if (!this.isAllowedPresentationMode(presentationMode)) {
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_102,
                "请选择有效的查询日期");
        }
        // Gate：明细行合并模式（SUMMARY 忽略；DETAIL 在块装配时生效）
        boolean mergeByDefinition = this.isMergeByDefinition(request.getLineMergeMode());
        try {
            // 汇总 Tab：复用 IF-02 净汇总后再落 Excel
            if (InpatientFeeDetailReportConstants.PRESENTATION_MODE_SUMMARY.equals(presentationMode)) {
                SummarizeInpatientFeeDetailReportRequest summarizeRequest =
                    this.toSummarizeRequestFromExport(request);
                SummarizeInpatientFeeDetailReportResponse summarizeResponse =
                    this.summarizeInpatientFeeDetailReport(summarizeRequest);
                List<FeeDetailReportSummaryRowDto> exportRows = new ArrayList<>();
                // 无命中时仍导出表头空表，便于财务对账
                if (summarizeResponse.getRows() != null) {
                    exportRows.addAll(summarizeResponse.getRows());
                }
                boolean truncated = false;
                // 触顶截断：保留前 N 行并标记 truncated，避免 OOM
                if (exportRows.size() > InpatientFeeDetailReportConstants.EXPORT_MAX_ROWS) {
                    truncated = true;
                    exportRows = new ArrayList<>(
                        exportRows.subList(0, InpatientFeeDetailReportConstants.EXPORT_MAX_ROWS));
                }
                // 按患者：优惠已在各就诊行。其它维不摊行，未截断时末行抄页面页脚优惠/实收
                if (!truncated) {
                    this.feeDetailReportFinTypeSummaryAssembler.appendNonPatientSummaryFooterExportRow(
                        exportRows, summarizeResponse.getFooter());
                }
                // Asm：AnnotatedExcelExporter 按 @Excel 列导出汇总 sheet（前端 exportColumns 裁剪）
                byte[] body = AnnotatedExcelExporter.exportToXlsxBytes(
                    InpatientFeeDetailReportConstants.EXPORT_SHEET_NAME_SUMMARY,
                    exportRows,
                    FeeDetailReportSummaryRowDto.class,
                    request.getExportColumns());
                log.info("住院费用明细报表汇总导出成功 operatorId={} rowCount={} truncated={}",
                    operatorId, exportRows.size(), truncated);
                return this.inpatientFeeDetailReportMapper.toSummaryExportResponse(
                    body, exportRows.size(), truncated);
            }
            // 明细 Tab：全量扫描就诊块后展平行
            // Pre：明细导出行查询与 scope 预解析
            OutpatientFeeDetailPageQuery query = this.inpatientFeeDetailReportMapper.toExportQuery(request);
            this.applyEntererMatchToFeeDetailQuery(query);
            this.inpatientFeeDetailReportQuerySupport.prepareInpatientFeeDetailQueryScopes(query);
            // Asm：按页扫描装配；BY_DEFINITION 时每批块内合并后再展平
            List<OutpatientFeeDetailEncounterBlockDto> allBlocks =
                this.loadAllEncounterBlocks(query, mergeByDefinition);
            List<OutpatientFeeDetailExportRowDto> exportRows = new ArrayList<>();
            boolean truncated = false;
            // 逐就诊块展平行，直至触顶或扫完
            for (OutpatientFeeDetailEncounterBlockDto block : allBlocks) {
                // 空块或无线跳过，避免 NPE 与空行污染
                if (block == null || block.getLines() == null) {
                    continue;
                }
                // 块内明细行写入导出行
                for (OutpatientFeeDetailLineDto line : block.getLines()) {
                    // 触顶截断：不再追加后续行，标记 truncated 提示缩小范围
                    if (exportRows.size() >= InpatientFeeDetailReportConstants.EXPORT_MAX_ROWS) {
                        truncated = true;
                        break;
                    }
                    exportRows.add(this.outpatientFeeDetailMapper.toExportRowDto(line, block));
                }
                // 已触顶则停止扫描后续就诊块
                if (truncated) {
                    break;
                }
                // Asm：本就诊支付头抹零差额单独成「优惠抹零」行，禁止怼进普通项目
                OutpatientFeeDetailExportRowDto discountGapRow =
                    this.outpatientFeeDetailAssembler.buildCashierDiscountGapExportRowIfPresent(block);
                if (discountGapRow != null) {
                    if (exportRows.size() >= InpatientFeeDetailReportConstants.EXPORT_MAX_ROWS) {
                        truncated = true;
                        break;
                    }
                    exportRows.add(discountGapRow);
                }
            }
            // Asm：未截断时售价对齐后抄页脚；优惠/实收由「优惠抹零」行补齐
            if (!truncated) {
                OutpatientFeeDetailAmountSummaryDto pageFooter = this.buildGlobalSummary(query);
                this.alignExportSaleAmountsToPageFooter(exportRows, pageFooter);
                // Asm：末行抄页面售价/优惠/实收；进价仍走页面异步列角
                exportRows.add(this.toPageFooterExportRow(pageFooter));
            } else {
                // 截断：无全窗页脚，仅售价长尾对齐
                ReportExportSaleAmountAlignSupport.alignDetailSaleAmounts(
                    exportRows,
                    OutpatientFeeDetailExportRowDto::getSaleAmount,
                    OutpatientFeeDetailExportRowDto::setSaleAmount);
            }
            // Asm：落明细 sheet（无命中时仍导出空表头）
            byte[] body = AnnotatedExcelExporter.exportToXlsxBytes(
                InpatientFeeDetailReportConstants.EXPORT_SHEET_NAME_DETAIL,
                exportRows,
                OutpatientFeeDetailExportRowDto.class,
                request.getExportColumns());
            log.info("住院费用明细报表明细导出成功 operatorId={} rowCount={} truncated={}",
                operatorId, exportRows.size(), truncated);
            return this.inpatientFeeDetailReportMapper.toDetailExportResponse(
                body, exportRows.size(), truncated);
        } catch (IllegalArgumentException illegalArgumentException) {
            // 配置/定价缺口映射数据不完整码
            log.warn("住院费用明细导出数据不完整: {}", illegalArgumentException.getMessage());
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_103,
                "费用数据不完整，请联系管理员核对收费项目配置");
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("住院费用明细报表导出失败", runtimeException);
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_104,
                "导出失败，请稍后重试或缩小查询范围");
        }
    }

    /**
     * Gate：结算日期/时刻闭区间、收退 Tab 与分页参数合法。
     *
     * <p>允许 {@code yyyy-MM-dd} 或 {@code yyyy-MM-dd HH:mm:ss}；仅日期时起补 00:00:00、止补 23:59:59。</p>
     *
     * @param dateFrom       结算日起或日起时刻
     * @param dateTo         结算日止或日止时刻
     * @param tradeDirection 收退 Tab（汇总可 null）
     * @param pageNo         页码
     * @param pageSize       页大小
     */
    private void validateQueryWindow(
        String dateFrom,
        String dateTo,
        String tradeDirection,
        Integer pageNo,
        Integer pageSize) {
        // 起止均须填写，否则前端未选日期即可空跑全库
        if (StringUtils.isEmpty(dateFrom) || StringUtils.isEmpty(dateTo)) {
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_102,
                "请选择有效的查询日期");
        }
        LocalDateTime from;
        LocalDateTime to;
        try {
            from = ReportDateTimeWindowSupport.parseInclusiveStart(dateFrom);
            to = ReportDateTimeWindowSupport.parseInclusiveEnd(dateTo);
        } catch (DateTimeParseException ex) {
            // 格式非法按查询条件错误拒绝，避免半解析窗口
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_102,
                "请选择有效的查询日期");
        }
        // 止时刻早于起时刻拒绝，避免负区间
        if (to.isBefore(from)) {
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_102,
                "请选择有效的查询日期");
        }
        // 调用方传入收退 Tab 时须校验白名单（汇总传 null 跳过）
        if (tradeDirection != null) {
            String resolvedTradeDirection = tradeDirection;
            // 空串按 ALL 净视角，与前端默认 Tab 对齐
            if (StringUtils.isEmpty(resolvedTradeDirection)) {
                resolvedTradeDirection = OutpatientFeeDetailConstants.TRADE_DIRECTION_ALL;
            }
            // 非法 Tab code 拒绝，防止未知方向漏筛或错筛
            if (!this.isAllowedTradeDirection(resolvedTradeDirection.trim())) {
                throw new BusinessException(
                    InpatientFeeDetailReportConstants.EX_RPT_IFD_102,
                    "请选择有效的查询日期");
            }
        }
        // 页码须 ≥1，拒绝 0/负数导致偏移错乱
        if (pageNo != null && pageNo < 1) {
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_102,
                "请选择有效的查询日期");
        }
        // 页大小须 ≥1，拒绝空页请求
        if (pageSize != null && pageSize < 1) {
            throw new BusinessException(
                InpatientFeeDetailReportConstants.EX_RPT_IFD_102,
                "请选择有效的查询日期");
        }
    }

    /**
     * 全量就诊块扫描装配（导出用）。
     *
     * <p>先物化候选行缓存，再按页切片 enrichment，避免每页重复 IN ChargeItem。
     * {@code mergeByDefinition} 仅作用于各扫描批块内行合并，不做全窗再并。</p>
     *
     * @param baseQuery         已预解析 scope 的查询
     * @param mergeByDefinition 是否按产品品规合并块内行
     * @return 全部就诊块 DTO
     */
    private List<OutpatientFeeDetailEncounterBlockDto> loadAllEncounterBlocks(
        OutpatientFeeDetailPageQuery baseQuery,
        boolean mergeByDefinition) {
        // Pre：同请求先物化候选行，后续翻页仅内存切片
        this.chargeItemQueryService.listOutpatientFeeDetailChargeRows(baseQuery);
        List<OutpatientFeeDetailEncounterBlockDto> allBlocks = new ArrayList<>();
        int pageNo = 1;
        int pageSize = InpatientFeeDetailReportConstants.ENCOUNTER_BLOCK_SCAN_PAGE_SIZE;
        // 分页扫描全部就诊块，供导出使用
        while (true) {
            OutpatientFeeDetailPageQuery pageQuery = this.copyPageQuery(baseQuery);
            pageQuery.setPageNo(pageNo);
            pageQuery.setPageSize(pageSize);
            Page<OutpatientFeeDetailEncounterBlockQueryModel> blockPage =
                this.chargeItemQueryService.pageInpatientFeeDetailEncounterBlocks(pageQuery);
            // 本页无数据则结束扫描
            if (blockPage.isEmpty()) {
                break;
            }
            // Asm：本扫描批块内 enrichment；可选 BY_DEFINITION 合并
            allBlocks.addAll(
                this.inpatientFeeDetailReportBlockAssembler.assembleEncounterBlockDtos(
                    blockPage.getContent(), pageQuery, mergeByDefinition));
            long total = blockPage.getTotalElements();
            // 已覆盖 total 则停止翻页
            if ((long) pageNo * pageSize >= total) {
                break;
            }
            pageNo = pageNo + 1;
        }
        return allBlocks;
    }

    /**
     * 导出售价列对齐到页面页脚：长尾 + 分位拨挂（仅售价）。
     *
     * <p>优惠/实收不拨进普通项目；支付头抹零已按就诊拆「优惠抹零」独立行。</p>
     *
     * @param exportRows 明细导出行（尚无「合计」末行）
     * @param pageFooter 页面页脚；null 时仅做售价长尾对齐
     */
    private void alignExportSaleAmountsToPageFooter(
        List<OutpatientFeeDetailExportRowDto> exportRows,
        OutpatientFeeDetailAmountSummaryDto pageFooter) {
        // Asm：售价长尾对齐 sumThenSettle
        ReportExportSaleAmountAlignSupport.alignDetailSaleAmounts(
            exportRows,
            OutpatientFeeDetailExportRowDto::getSaleAmount,
            OutpatientFeeDetailExportRowDto::setSaleAmount);
        // 无页脚：无法拨到权威合计
        if (pageFooter == null) {
            return;
        }
        // Asm：售价分位拨到页脚；跳过「优惠抹零」行
        ReportExportSaleAmountAlignSupport.dialColumnSumToTarget(
            exportRows,
            OutpatientFeeDetailExportRowDto::getSaleAmount,
            OutpatientFeeDetailExportRowDto::setSaleAmount,
            pageFooter.getSaleAmountTotal(),
            this::isChargeExportRowEligibleForSaleDial);
    }

    /**
     * 售价分位拨挂是否可落在该导出行：排除「优惠抹零」独立行。
     *
     * @param row 导出行
     * @return true=可拨售价分位
     */
    private boolean isChargeExportRowEligibleForSaleDial(OutpatientFeeDetailExportRowDto row) {
        if (row == null) {
            return false;
        }
        // 「优惠抹零」只承载支付头差额，不吃售价分位
        if (OutpatientFeeDetailConstants.EXPORT_CASHIER_DISCOUNT_GAP_PRODUCT_NAME.equals(row.getProductName())) {
            return false;
        }
        return true;
    }

    /**
     * 页面页脚抄成导出行末行（姓名列写「合计」）。
     *
     * <p>售价/优惠/实收/进价与明细分页页脚同一对象；明细侧抹零已拆「优惠抹零」行。</p>
     *
     * @param summary 页面页脚；空则各金额为空
     * @return 合计行
     */
    private OutpatientFeeDetailExportRowDto toPageFooterExportRow(
        OutpatientFeeDetailAmountSummaryDto summary) {
        OutpatientFeeDetailExportRowDto row = new OutpatientFeeDetailExportRowDto();
        row.setPatientName("合计");
        if (summary == null) {
            return row;
        }
        row.setSaleAmount(summary.getSaleAmountTotal());
        row.setDiscountAmount(summary.getDiscountAmountTotal());
        row.setActualReceivedAmount(summary.getActualReceivedAmountTotal());
        row.setPurchaseAmount(summary.getPurchaseAmountTotal());
        return row;
    }

    /**
     * 全量命中 summary：明细分页页脚仅售价合计；进价列角由独立 IF 异步回填。
     *
     * <p>优先 Loader 写入的 {@code resolvedSaleAmountTotal}；仅已结 pageScope 时对命中就诊全集 SQL SUM。
     * 进价：本方法刻意不跑 {@link FeeDetailMatchedScopePurchaseTotalSupport}（全窗历史进价是列角瓶颈）。</p>
     *
     * @param query 已预解析 scope 的查询
     * @return 全量金额 summary（purchaseAmountTotal 为 null 表示待刷）
     */
    private OutpatientFeeDetailAmountSummaryDto buildGlobalSummary(OutpatientFeeDetailPageQuery query) {
        BigDecimal saleAmountTotal;
        if (query.getResolvedSaleAmountTotal() != null) {
            saleAmountTotal = query.getResolvedSaleAmountTotal();
        } else if (Boolean.TRUE.equals(query.getPageScopeOnly())
            && query.getBillDateFrom() != null
            && query.getBillDateTo() != null) {
            LocalDateTime enteredFrom = query.getBillDateFrom();
            LocalDateTime enteredToExclusive =
                ReportDateTimeWindowSupport.toExclusiveEnd(query.getBillDateTo());
            List<String> statusCodes = query.getAllowedChargeItemStatusCodes();
            if (statusCodes == null || statusCodes.isEmpty()) {
                statusCodes = List.of(ChargeItemStatus.SETTLED.getCode());
            }
            List<String> serviceTables =
                this.chargeItemQueryService.resolveServiceTablesForFeeCategories(query.getFeeCategoryCodes());
            List<String> serviceTableFilter = null;
            if (serviceTables != null && !serviceTables.isEmpty()) {
                serviceTableFilter = serviceTables;
            }
            // Pre：页脚 SQL SUM 同步剔反结源（与 Support 预计算口径一致；无反结列表为空不二次查）
            saleAmountTotal = this.chargeItemQueryService.sumFeeDetailSaleTotalPriceByEnteredDateWindow(
                enteredFrom,
                enteredToExclusive,
                statusCodes,
                query.getEntererMatchIds(),
                query.resolveRequestingOrgIdsForFilter(),
                query.getResolvedFeeDetailMatchedEncounterIds(),
                serviceTableFilter,
                query.getInpatientReverseSettledSourceChargeItemIds());
        } else {
            saleAmountTotal =
                this.chargeItemQueryService.summarizeOutpatientFeeDetailSaleAmountFromPreloadedScope(query);
        }
        // Pre：优先 Loader 写入的全窗优惠（pageScope 本页 links 不得冒充）；否则链路去重
        BigDecimal discountAmountTotal;
        if (query.getResolvedDiscountAmountTotal() != null) {
            discountAmountTotal = query.getResolvedDiscountAmountTotal();
        } else {
            discountAmountTotal =
                this.chargeItemQueryService.summarizeOutpatientFeeDetailCashierDiscountFromPreloadedScope(query);
        }
        // Asm：售价+优惠+实收；进价列角延后到 summarizeInpatientFeeDetailPurchaseCorner
        return this.inpatientFeeDetailReportBlockAssembler.assembleDetailPageFooterSaleSummary(
            saleAmountTotal, null, discountAmountTotal);
    }

    /**
     * 复制 Query 分页窗口与 scope 字段。
     *
     * @param source 源 Query
     * @return 新 Query
     */
    private OutpatientFeeDetailPageQuery copyPageQuery(OutpatientFeeDetailPageQuery source) {
        OutpatientFeeDetailPageQuery target = new OutpatientFeeDetailPageQuery();
        target.setBillDateFrom(source.getBillDateFrom());
        target.setBillDateTo(source.getBillDateTo());
        target.setRegistrationDepartmentId(source.getRegistrationDepartmentId());
        target.setRequestingOrgId(source.getRequestingOrgId());
        target.setRequestingOrgIds(source.getRequestingOrgIds());
        target.setFeeCategoryCodes(source.getFeeCategoryCodes());
        target.setSubCategoryCodes(source.getSubCategoryCodes());
        target.setPatientKeyword(source.getPatientKeyword());
        target.setProductNameKeyword(source.getProductNameKeyword());
        target.setProductCodeKeyword(source.getProductCodeKeyword());
        target.setCashierId(source.getCashierId());
        target.setEntererMatchIds(source.getEntererMatchIds());
        target.setTradeDirection(source.getTradeDirection());
        target.setFeeNatureContractNo(source.getFeeNatureContractNo());
        target.setAllowedChargeItemStatusCodes(source.getAllowedChargeItemStatusCodes());
        target.setResolvedChargeItemScope(source.getResolvedChargeItemScope());
        target.setResolvedEncounterScope(source.getResolvedEncounterScope());
        target.setPaymentChargeItemLinks(source.getPaymentChargeItemLinks());
        target.setResolvedPaymentChargeItemLinks(source.getResolvedPaymentChargeItemLinks());
        target.setPaymentContextByChargeItemId(source.getPaymentContextByChargeItemId());
        target.setPaymentsInScope(source.getPaymentsInScope());
        target.setSkipYbFundAmountAttach(source.getSkipYbFundAmountAttach());
        target.setResolvedDiscountAmountTotal(source.getResolvedDiscountAmountTotal());
        target.setResolvedSaleAmountTotal(source.getResolvedSaleAmountTotal());
        target.setPageScopeOnly(source.getPageScopeOnly());
        target.setResolvedEncounterPageTotal(source.getResolvedEncounterPageTotal());
        target.setResolvedFeeDetailMatchedEncounterIds(source.getResolvedFeeDetailMatchedEncounterIds());
        target.setResolvedFeeDetailMatchedChargeItemIds(source.getResolvedFeeDetailMatchedChargeItemIds());
        target.setInpatientReverseSettledSourceChargeItemIds(
            source.getInpatientReverseSettledSourceChargeItemIds());
        // Pre：导出翻页复用同请求候选行/预加载 ChargeItem，避免每页重复 IN
        target.setPreloadedChargeItemsById(source.getPreloadedChargeItemsById());
        target.setCachedChargeRows(source.getCachedChargeRows());
        return target;
    }

    /**
     * 收费人筛选写入账单 {@code enterer_id} 白名单（仅 Practitioner 主键，**BR-OPC-016**；不查 Payment）。
     *
     * @param query 费用明细 Query
     */
    private void applyEntererMatchToFeeDetailQuery(OutpatientFeeDetailPageQuery query) {
        // 未选收费人时不过滤 enterer，避免误收窄
        if (query == null || query.getCashierId() == null) {
            return;
        }
        query.setEntererMatchIds(
            this.paymentEntererMatchResolver.resolveEntererMatchIds(query.getCashierId()));
    }

    /**
     * 构造住院科室下拉。
     *
     * @return 科室选项
     */
    private List<OptionDto> buildDepartmentOptions() {
        List<OptionDto> options = new ArrayList<>();
        List<Organization> organizations = this.organizationQueryService.listOrganizationsForInpatientAdmission();
        // 入院科室主数据 → 筛选项
        for (Organization organization : organizations) {
            // 缺主键的脏数据不入下拉，避免前端传无效科室 id
            if (organization == null || organization.getId() == null) {
                continue;
            }
            OptionDto option = new OptionDto();
            option.setValue(String.valueOf(organization.getId()));
            option.setLabel(organization.getName());
            options.add(option);
        }
        return options;
    }

    /**
     * 构造收费员下拉。
     *
     * @return 收费员选项
     */
    private List<OptionDto> buildCashierOptions() {
        Page<Practitioner> page = this.practitionerQueryService.pageActivePractitionersForPosition(
            null,
            null,
            PageRequest.of(0, InpatientFeeDetailReportConstants.CASHIER_OPTION_PAGE_SIZE),
            true);
        List<Practitioner> eligiblePractitioners =
            this.practitionerCashierOptionProvider.filterWithActiveBoundSystemUser(page.getContent());
        return this.practitionerCashierOptionProvider.toCashierOptions(eligiblePractitioners);
    }

    /**
     * 构造收退 Tab 选项。
     *
     * @return ALL/CHARGE/REFUND
     */
    private List<OptionDto> buildTradeDirectionOptions() {
        List<OptionDto> options = new ArrayList<>();
        options.add(this.buildOption(
            OutpatientFeeDetailConstants.TRADE_DIRECTION_ALL,
            OutpatientFeeDetailConstants.TRADE_DIRECTION_ALL_LABEL));
        options.add(this.buildOption(
            OutpatientFeeDetailConstants.TRADE_DIRECTION_CHARGE,
            OutpatientFeeDetailConstants.TRADE_DIRECTION_CHARGE_LABEL));
        options.add(this.buildOption(
            OutpatientFeeDetailConstants.TRADE_DIRECTION_REFUND,
            OutpatientFeeDetailConstants.TRADE_DIRECTION_REFUND_LABEL));
        return options;
    }

    /**
     * 构造结算状态筛选项。
     *
     * @return ALL / SETTLED / PENDING_SETTLEMENT（已结算置首作空筛默认；「全部」可选手动）
     */
    private List<OptionDto> buildSettlementStatusOptions() {
        List<OptionDto> options = new ArrayList<>();
        // 已结算置首：前端空筛/init 默认取首项或显式 SETTLED；全部为已结+待结并集
        options.add(this.buildOption(
            InpatientFeeDetailReportConstants.SETTLEMENT_STATUS_SETTLED,
            InpatientFeeDetailReportConstants.SETTLEMENT_STATUS_SETTLED_LABEL));
        options.add(this.buildOption(
            InpatientFeeDetailReportConstants.SETTLEMENT_STATUS_PENDING,
            InpatientFeeDetailReportConstants.SETTLEMENT_STATUS_PENDING_LABEL));
        options.add(this.buildOption(
            InpatientFeeDetailReportConstants.SETTLEMENT_STATUS_ALL,
            InpatientFeeDetailReportConstants.SETTLEMENT_STATUS_ALL_LABEL));
        return options;
    }

    /**
     * 构造费用大类选项。
     *
     * @return 大类选项
     */
    private List<OptionDto> buildFeeCategoryOptions() {
        List<OptionDto> options = new ArrayList<>();
        options.add(this.buildOption(
            OutpatientFeeDetailConstants.FEE_CATEGORY_MEDICATION,
            OutpatientFeeDetailConstants.FEE_CATEGORY_MEDICATION_LABEL));
        options.add(this.buildOption(
            OutpatientFeeDetailConstants.FEE_CATEGORY_ACTIVITY,
            OutpatientFeeDetailConstants.FEE_CATEGORY_ACTIVITY_LABEL));
        options.add(this.buildOption(
            OutpatientFeeDetailConstants.FEE_CATEGORY_DEVICE,
            OutpatientFeeDetailConstants.FEE_CATEGORY_DEVICE_LABEL));
        options.add(this.buildOption(
            OutpatientFeeDetailConstants.FEE_CATEGORY_REGISTER,
            OutpatientFeeDetailConstants.FEE_CATEGORY_REGISTER_LABEL));
        return options;
    }

    /**
     * 构造汇总/明细 Tab 选项。
     *
     * @return 呈现模式选项
     */
    private List<OptionDto> buildPresentationModeOptions() {
        List<OptionDto> options = new ArrayList<>();
        options.add(this.buildOption(
            InpatientFeeDetailReportConstants.PRESENTATION_MODE_SUMMARY,
            InpatientFeeDetailReportConstants.PRESENTATION_MODE_SUMMARY_LABEL));
        options.add(this.buildOption(
            InpatientFeeDetailReportConstants.PRESENTATION_MODE_DETAIL,
            InpatientFeeDetailReportConstants.PRESENTATION_MODE_DETAIL_LABEL));
        return options;
    }

    /**
     * 构造单个 OptionDto。
     *
     * @param value 选项值
     * @param label 展示文案
     * @return OptionDto
     */
    private OptionDto buildOption(String value, String label) {
        OptionDto option = new OptionDto();
        option.setValue(value);
        option.setLabel(label);
        return option;
    }

    /**
     * 收退 Tab 白名单。
     *
     * @param tradeDirection Tab code
     * @return 是否允许
     */
    private boolean isAllowedTradeDirection(String tradeDirection) {
        // ALL：收退净视角
        if (OutpatientFeeDetailConstants.TRADE_DIRECTION_ALL.equals(tradeDirection)) {
            return true;
        }
        // CHARGE：仅收费方向
        if (OutpatientFeeDetailConstants.TRADE_DIRECTION_CHARGE.equals(tradeDirection)) {
            return true;
        }
        // REFUND：仅退费方向
        if (OutpatientFeeDetailConstants.TRADE_DIRECTION_REFUND.equals(tradeDirection)) {
            return true;
        }
        return false;
    }

    /**
     * 呈现模式白名单。
     *
     * @param presentationMode SUMMARY / DETAIL
     * @return 是否允许
     */
    private boolean isAllowedPresentationMode(String presentationMode) {
        // SUMMARY：费用类型净汇总 Tab
        if (InpatientFeeDetailReportConstants.PRESENTATION_MODE_SUMMARY.equals(presentationMode)) {
            return true;
        }
        // DETAIL：就诊块明细 Tab
        if (InpatientFeeDetailReportConstants.PRESENTATION_MODE_DETAIL.equals(presentationMode)) {
            return true;
        }
        return false;
    }

    /**
     * 导出请求 → 汇总请求。
     *
     * @param request 导出请求
     * @return 汇总请求
     */
    private SummarizeInpatientFeeDetailReportRequest toSummarizeRequestFromExport(
        ExportInpatientFeeDetailReportRequest request) {
        SummarizeInpatientFeeDetailReportRequest summarizeRequest =
            new SummarizeInpatientFeeDetailReportRequest();
        summarizeRequest.setDateFrom(request.getDateFrom());
        summarizeRequest.setDateTo(request.getDateTo());
        summarizeRequest.setRegistrationDepartmentId(request.getRegistrationDepartmentId());
        summarizeRequest.setRequestingOrgId(request.getRequestingOrgId());
        summarizeRequest.setRequestingOrgIds(request.getRequestingOrgIds());
        summarizeRequest.setFeeCategoryCodes(request.getFeeCategoryCodes());
        summarizeRequest.setSubCategoryCodes(request.getSubCategoryCodes());
        summarizeRequest.setPatientKeyword(request.getPatientKeyword());
        summarizeRequest.setProductNameKeyword(request.getProductNameKeyword());
        summarizeRequest.setProductCodeKeyword(request.getProductCodeKeyword());
        summarizeRequest.setCashierId(request.getCashierId());
        summarizeRequest.setSettlementStatus(request.getSettlementStatus());
        summarizeRequest.setFeeNatureContractNo(request.getFeeNatureContractNo());
        summarizeRequest.setSummaryDimension(request.getSummaryDimension());
        return summarizeRequest;
    }

    /**
     * 构造汇总维度下拉（默认 PATIENT 为首项；其余 FIN_TYPE / DEPARTMENT / FEE_CATEGORY / ITEM）。
     *
     * @return 汇总维度选项
     */
    private List<OptionDto> buildSummaryDimensionOptions() {
        List<OptionDto> options = new ArrayList<>();
        // 默认按患者（就诊分桶）；前端 init 取首项
        options.add(this.buildOption(
            FeeDetailReportConstants.SUMMARY_DIMENSION_PATIENT,
            FeeDetailReportConstants.SUMMARY_DIMENSION_PATIENT_LABEL));
        options.add(this.buildOption(
            FeeDetailReportConstants.SUMMARY_DIMENSION_FIN_TYPE,
            FeeDetailReportConstants.SUMMARY_DIMENSION_FIN_TYPE_LABEL));
        options.add(this.buildOption(
            FeeDetailReportConstants.SUMMARY_DIMENSION_DEPARTMENT,
            FeeDetailReportConstants.SUMMARY_DIMENSION_DEPARTMENT_LABEL));
        options.add(this.buildOption(
            FeeDetailReportConstants.SUMMARY_DIMENSION_FEE_CATEGORY,
            FeeDetailReportConstants.SUMMARY_DIMENSION_FEE_CATEGORY_LABEL));
        options.add(this.buildOption(
            FeeDetailReportConstants.SUMMARY_DIMENSION_ITEM,
            FeeDetailReportConstants.SUMMARY_DIMENSION_ITEM_LABEL));
        return options;
    }

    /**
     * 汇总维度规范化与白名单校验；空回落 PATIENT，非法码拒绝。
     *
     * @param summaryDimension 请求维度
     * @return 规范化维度 code
     */
    private String normalizeAndValidateSummaryDimension(String summaryDimension) {
        // 未传汇总维时回落 PATIENT（与 init 首项一致）
        if (StringUtils.isEmpty(summaryDimension)) {
            return FeeDetailReportConstants.DEFAULT_SUMMARY_DIMENSION;
        }
        String normalized = summaryDimension.trim();
        // 白名单命中则放行；否则拒绝对齐 EX-RPT-IFD-102
        if (this.isAllowedSummaryDimension(normalized)) {
            return normalized;
        }
        throw new BusinessException(
            InpatientFeeDetailReportConstants.EX_RPT_IFD_102,
            "汇总维度无效，请重新选择");
    }

    /**
     * 汇总维度白名单。
     *
     * @param summaryDimension 维度 code
     * @return 是否允许
     */
    private boolean isAllowedSummaryDimension(String summaryDimension) {
        // 费用类型（默认维）
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_FIN_TYPE.equals(summaryDimension)) {
            return true;
        }
        // 开立科室
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_DEPARTMENT.equals(summaryDimension)) {
            return true;
        }
        // 费用大类（药品/诊疗/耗材/挂号）
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_FEE_CATEGORY.equals(summaryDimension)) {
            return true;
        }
        // 品规/项目（definition）
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_ITEM.equals(summaryDimension)) {
            return true;
        }
        // 患者（同患者净进价/净售价）
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_PATIENT.equals(summaryDimension)) {
            return true;
        }
        return false;
    }

    /**
     * 呈现模式去空白。
     *
     * @param presentationMode 原始值
     * @return trim 后值
     */
    private static String trimPresentationMode(String presentationMode) {
        // 空输入返回 null，由呈现模式白名单拒绝
        if (StringUtils.isEmpty(presentationMode)) {
            return null;
        }
        return presentationMode.trim();
    }

    /**
     * 解析明细行是否按产品品规合并（API 码 {@code BY_DEFINITION}）。
     *
     * <p>空/null/空白 → 默认 {@code BY_DEFINITION}（BR-RPT-IFD-007）；
     * 显式 {@code LINE} → false；{@code BY_DEFINITION} → true；
     * 其它非空非法值抛 {@code EX-RPT-IFD-102}。</p>
     *
     * @param lineMergeMode 请求合并模式
     * @return true 时块内按产品品规（回落定价行）合并
     * @throws BusinessException 非法合并模式
     */
    private boolean isMergeByDefinition(String lineMergeMode) {
        // 未传或空串：默认按患者就诊块内同品规合并，避免住院逐条铺开拖垮列表
        if (StringUtils.isEmpty(lineMergeMode)) {
            return true;
        }
        String normalized = lineMergeMode.trim();
        // trim 后仍空：同未传，默认合并
        if (StringUtils.isEmpty(normalized)) {
            return true;
        }
        // BY_DEFINITION：同就诊块内按产品品规净合计（见 Assembler 分桶键）
        if (InpatientFeeDetailReportConstants.LINE_MERGE_MODE_BY_DEFINITION.equals(normalized)) {
            return true;
        }
        // LINE：调用方显式要求逐条展示落库行
        if (InpatientFeeDetailReportConstants.LINE_MERGE_MODE_LINE.equals(normalized)) {
            return false;
        }
        // 非法 mode 拒绝，避免静默忽略导致对账口径漂移
        throw new BusinessException(
            InpatientFeeDetailReportConstants.EX_RPT_IFD_102,
            "明细合并模式无效，请重新选择");
    }
}
