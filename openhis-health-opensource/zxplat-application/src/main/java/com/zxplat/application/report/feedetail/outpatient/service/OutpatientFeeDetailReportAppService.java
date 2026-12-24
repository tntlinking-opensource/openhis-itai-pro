/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.feedetail.outpatient.service;

import com.zxplat.application.outpatient.financial.feedetail.request.ExportOutpatientFeeDetailRequest;
import com.zxplat.application.outpatient.financial.feedetail.request.LoadOutpatientFeeDetailPageInitRequest;
import com.zxplat.application.outpatient.financial.feedetail.request.PageOutpatientFeeDetailRequest;
import com.zxplat.application.outpatient.financial.feedetail.response.ExportOutpatientFeeDetailResponse;
import com.zxplat.application.outpatient.financial.feedetail.response.LoadOutpatientFeeDetailPageInitResponse;
import com.zxplat.application.outpatient.financial.feedetail.response.PageOutpatientFeeDetailResponse;
import com.zxplat.application.outpatient.financial.feedetail.service.OutpatientFeeDetailAppService;
import com.zxplat.application.outpatient.financial.feedetail.support.OutpatientFeeDetailLoader;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryFooterDto;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryRowDto;
import com.zxplat.application.report.feedetail.outpatient.mapper.OutpatientFeeDetailReportMapper;
import com.zxplat.application.report.feedetail.outpatient.request.ExportOutpatientFeeDetailReportRequest;
import com.zxplat.application.report.feedetail.outpatient.request.LoadOutpatientFeeDetailReportPageInitRequest;
import com.zxplat.application.report.feedetail.outpatient.request.PageOutpatientFeeDetailReportRequest;
import com.zxplat.application.report.feedetail.outpatient.request.SummarizeOutpatientFeeDetailReportRequest;
import com.zxplat.application.report.feedetail.outpatient.response.ExportOutpatientFeeDetailReportResponse;
import com.zxplat.application.report.feedetail.outpatient.response.LoadOutpatientFeeDetailReportPageInitResponse;
import com.zxplat.application.report.feedetail.outpatient.response.PageOutpatientFeeDetailReportResponse;
import com.zxplat.application.report.feedetail.outpatient.response.SummarizeOutpatientFeeDetailPurchaseCornerResponse;
import com.zxplat.application.report.feedetail.outpatient.response.SummarizeOutpatientFeeDetailReportResponse;
import com.zxplat.application.report.feedetail.support.FeeDetailReportFinTypeSummaryAssembler;
import com.zxplat.application.shared.chargediscount.ChargeDiscountApplySupport;
import com.zxplat.application.shared.financial.PaymentEntererMatchResolver;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.report.ReportDateTimeWindowSupport;
import com.zxplat.domain.administration.chargeitem.query.FeeDetailFinTypeSummaryQueryModel;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailPageQuery;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.share.constants.FeeDetailReportConstants;
import com.zxplat.domain.share.constants.OutpatientFeeDetailReportConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.util.AnnotatedExcelExporter;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 门诊费用明细报表应用服务（AS-RPT-008，IF-RPT-OFD-01～05）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>Gate：登录、日期窗、呈现模式（SUMMARY/DETAIL）、汇总维度白名单。</li>
 *   <li>Pre：明细 IF 门面委托 {@link OutpatientFeeDetailAppService}；汇总走
 *       {@link OutpatientFeeDetailLoader} + {@link ChargeItemQueryService#summarizeOutpatientFeeDetailByFinType}
 *      （缓存 chargeRows 供多维分桶）；进价列角 IF-05 独立异步回填。</li>
 *   <li>Cmd：无写库（只读报表）。</li>
 *   <li>Asm：{@link FeeDetailReportFinTypeSummaryAssembler#assembleSummaryRows} 按
 *       {@code summaryDimension}（FIN_TYPE / DEPARTMENT / FEE_CATEGORY / ITEM / PATIENT）分桶与页脚结算刻度。</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar} →
 * {@code POST /api/app/outpatientFeeDetailReport/{methodName}}；不另写 RestController。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutpatientFeeDetailReportAppService {

    /** 读路径登录门禁。 */
    private final CurrentOperatorResolver currentOperatorResolver;

    /** 前身门诊费用明细 IF（明细分页/导出/初始化门面）。 */
    private final OutpatientFeeDetailAppService outpatientFeeDetailAppService;

    /** 收费明细事实读侧（fin_type 汇总）。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /** 跨聚合 scope 预解析（payment → chargeItem）。 */
    private final OutpatientFeeDetailLoader outpatientFeeDetailLoader;

    /** payment enterer_id 匹配（仅 Practitioner 主键，**BR-OPC-016**）。 */
    private final PaymentEntererMatchResolver paymentEntererMatchResolver;

    /** 术语下拉与 fin_type 译文。 */
    private final TerminologyOptionLoader terminologyOptionLoader;

    /** definition → fin_type 合并装配。 */
    private final FeeDetailReportFinTypeSummaryAssembler feeDetailReportFinTypeSummaryAssembler;

    /** Request/Response 映射。 */
    private final OutpatientFeeDetailReportMapper outpatientFeeDetailReportMapper;

    /** 收费折扣配置探测（ACTIVE 配置 &gt; 0）。 */
    private final ChargeDiscountApplySupport chargeDiscountApplySupport;

    /**
     * IF-RPT-OFD-01：门诊费用明细报表页初始化。
     *
     * @param request 空体占位
     * @return 默认日期、筛选项、汇总/明细 Tab
     * @throws BusinessException 未登录或主数据失败时抛出 {@code EX-RPT-OFD-101}
     */
    public LoadOutpatientFeeDetailReportPageInitResponse loadOutpatientFeeDetailReportPageInit(
        LoadOutpatientFeeDetailReportPageInitRequest request) {
        // Gate：须已登录方可加载租户内主数据，拒绝匿名拉下拉
        this.currentOperatorResolver.requireOperatorId(
            OutpatientFeeDetailReportConstants.EX_RPT_OFD_101,
            "页面配置加载失败，请稍后重试");
        try {
            // Pre：门面委托前身 init，复用科室/收费员/大类细分类口径（AS-OP-FIN-005）
            LoadOutpatientFeeDetailPageInitResponse source =
                this.outpatientFeeDetailAppService.loadOutpatientFeeDetailPageInit(
                    new LoadOutpatientFeeDetailPageInitRequest());
            // Asm：在前身选项上补呈现模式、汇总维度与默认汇总 Tab（BR-RPT-OFD-004/005）
            LoadOutpatientFeeDetailReportPageInitResponse response =
                this.outpatientFeeDetailReportMapper.toLoadPageInitResponse(
                    source,
                    this.buildPresentationModeOptions(),
                    OutpatientFeeDetailReportConstants.DEFAULT_ACTIVE_TAB,
                    this.buildSummaryDimensionOptions());
            // Asm：默认窗改写为当日 00:00:00～23:59:59（与其它报表 init 同口径）
            LocalDate today = LocalDate.now();
            response.setDefaultDateFrom(ReportDateTimeWindowSupport.formatDayStart(today));
            response.setDefaultDateTo(ReportDateTimeWindowSupport.formatDayEnd(today));
            // Asm：是否已配置有效折扣，供明细 Tab 优惠/实收列（BR-RPT-OFD-008）
            response.setDiscountFeatureEnabled(this.chargeDiscountApplySupport.isDiscountFeatureEnabled());
            return response;
        } catch (BusinessException businessException) {
            // 前身业务码原样上抛，避免二次包装丢失语义
            throw businessException;
        } catch (RuntimeException runtimeException) {
            // Gate：主数据/门面异常映射报表初始化失败码
            log.error("门诊费用明细报表页初始化失败", runtimeException);
            throw new BusinessException(
                OutpatientFeeDetailReportConstants.EX_RPT_OFD_101,
                "页面配置加载失败，请稍后重试");
        }
    }

    /**
     * IF-RPT-OFD-02：费用明细多维净汇总。
     *
     * <p>收退 Tab 强制 ALL（净视角，BR-RPT-OFD-003）；与明细同日期/科室等筛选。
     * 汇总维度默认 FIN_TYPE；亦可 DEPARTMENT / FEE_CATEGORY / ITEM / PATIENT。</p>
     *
     * @param request 筛选条件（收退方向忽略，强制 ALL）+ 可选 summaryDimension
     * @return 汇总行 + 页脚
     * @throws BusinessException 日期/维度非法 {@code EX-RPT-OFD-102}；查询/数据不完整 {@code EX-RPT-OFD-103}
     */
    public SummarizeOutpatientFeeDetailReportResponse summarizeOutpatientFeeDetailReport(
        SummarizeOutpatientFeeDetailReportRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            OutpatientFeeDetailReportConstants.EX_RPT_OFD_101,
            "费用明细汇总失败，请稍后重试");
        // Gate：日期闭区间必填且止日不早于起日（BR-RPT-OFD-005）
        this.validateDateWindow(request.getDateFrom(), request.getDateTo());
        // Gate：汇总维度白名单；空回落 FIN_TYPE，非法码 → EX-RPT-OFD-102
        String summaryDimension = this.normalizeAndValidateSummaryDimension(request.getSummaryDimension());
        try {
            // Asm：Request → Query，Mapper 内强制 tradeDirection=ALL
            OutpatientFeeDetailPageQuery query = this.outpatientFeeDetailReportMapper.toSummarizeQuery(request);
            this.applyEntererMatchToFeeDetailQuery(query);
            // Pre：汇总不展示医保分摊列；按 Payment bill_date 窗取 scope（与日结同轴；退费冲减）
            query.setSkipYbFundAmountAttach(Boolean.TRUE);
            this.outpatientFeeDetailLoader.prepareOutpatientFeeDetailSummarizeScopesFromChargeBill(query);
            // Pre：域层按 definition_id 代数净汇总（含退负号；同时缓存 chargeRows 供多维分桶）
            List<FeeDetailFinTypeSummaryQueryModel> domainRows =
                this.chargeItemQueryService.summarizeOutpatientFeeDetailByFinType(query);
            Map<String, String> finTypeLabelByCode =
                this.terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.FIN_TYPE_CODE);
            // Asm：按汇总维度合并（FIN_TYPE / 科室 / 大类 / 品规）
            List<FeeDetailReportSummaryRowDto> rows =
                this.feeDetailReportFinTypeSummaryAssembler.assembleSummaryRows(
                    summaryDimension,
                    query,
                    domainRows,
                    finTypeLabelByCode,
                    OutpatientFeeDetailReportConstants.EX_RPT_OFD_103,
                    "统计数据不完整，请联系管理员核对收费项目配置");
            // Pre：支付头优惠去重合计（禁摊到维度行；与明细页脚同口径）
            BigDecimal discountAmountTotal =
                this.chargeItemQueryService.summarizeOutpatientFeeDetailCashierDiscountFromPreloadedScope(query);
            // Asm：页脚金额行加总；科室维人次全窗患者去重（禁各科加总虚高）
            FeeDetailReportSummaryFooterDto footer =
                this.feeDetailReportFinTypeSummaryAssembler.assembleFooter(
                    rows, discountAmountTotal, summaryDimension, query);
            return this.outpatientFeeDetailReportMapper.toSummarizeResponse(rows, footer);
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("门诊费用明细报表汇总失败", runtimeException);
            throw new BusinessException(
                OutpatientFeeDetailReportConstants.EX_RPT_OFD_103,
                "费用明细汇总失败，请稍后重试");
        }
    }

    /**
     * IF-RPT-OFD-03：就诊块明细分页（门面委托前身 AS-OP-FIN-005）。
     *
     * @param request 筛选与分页
     * @return 就诊块分页 + 全量 summary
     * @throws BusinessException 前身校验失败原样上抛；其它运行时映射 {@code EX-RPT-OFD-103}
     */
    public PageOutpatientFeeDetailReportResponse pageOutpatientFeeDetailReport(
        PageOutpatientFeeDetailReportRequest request) {
        // Gate：登录入口统一报表码；日期/Tab/分页由前身二次校验
        this.currentOperatorResolver.requireOperatorId(
            OutpatientFeeDetailReportConstants.EX_RPT_OFD_101,
            "费用明细查询失败，请稍后重试");
        try {
            // Asm：报表 Request → 前身分页 Request（字段同构）
            PageOutpatientFeeDetailRequest detailRequest =
                this.outpatientFeeDetailReportMapper.toPageOutpatientFeeDetailRequest(request);
            // Pre：门面委托前身明细分页（就诊块 + 财务金额列）
            PageOutpatientFeeDetailResponse detailResponse =
                this.outpatientFeeDetailAppService.pageOutpatientFeeDetail(detailRequest);
            // Asm：包装为报表 Response（复用前身 DTO）
            PageOutpatientFeeDetailReportResponse response =
                this.outpatientFeeDetailReportMapper.toPageReportResponse(detailResponse);
            // Asm：分页同步折扣显隐（BR-RPT-OFD-008），与 init 同真源
            response.setDiscountFeatureEnabled(this.chargeDiscountApplySupport.isDiscountFeatureEnabled());
            return response;
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("门诊费用明细报表明细分页失败", runtimeException);
            throw new BusinessException(
                OutpatientFeeDetailReportConstants.EX_RPT_OFD_103,
                "费用明细查询失败，请稍后重试");
        }
    }

    /**
     * IF-RPT-OFD-05：明细分页进价列角（异步回填页脚「进价合计」）。
     *
     * <p>与 IF-03 筛选同口径（日期/科室/收退/大类等；分页字段忽略）；不返回就诊块。
     * 列表首屏应先调 IF-03（售价列角已出），再调本 IF。正确性：全命中 scope 进价代数和，
     * 与导出全窗行进价同管线（DD §2.4 Type A / BR-RPT-PUR-CORNER-001～002）。</p>
     *
     * @param request 与明细分页同筛选（分页字段忽略）
     * @return 进价合计
     * @throws BusinessException 前身校验失败原样上抛；其它运行时映射 {@code EX-RPT-OFD-103}
     */
    public SummarizeOutpatientFeeDetailPurchaseCornerResponse summarizeOutpatientFeeDetailPurchaseCorner(
        PageOutpatientFeeDetailReportRequest request) {
        // Gate：登录入口统一报表码
        this.currentOperatorResolver.requireOperatorId(
            OutpatientFeeDetailReportConstants.EX_RPT_OFD_101,
            "费用明细查询失败，请稍后重试");
        try {
            // Asm：报表 Request → 前身分页 Request（筛选同构；分页占位由前身校验）
            PageOutpatientFeeDetailRequest detailRequest =
                this.outpatientFeeDetailReportMapper.toPageOutpatientFeeDetailRequest(request);
            // Pre：列角不依赖分页页码，补默认避免空 page 校验拒
            if (detailRequest.getPageNo() == null || detailRequest.getPageNo() < 1) {
                detailRequest.setPageNo(1);
            }
            if (detailRequest.getPageSize() == null || detailRequest.getPageSize() < 1) {
                detailRequest.setPageSize(OutpatientFeeDetailReportConstants.DEFAULT_PAGE_SIZE);
            }
            // Pre：委托前身仅算历史进价合计
            BigDecimal purchaseAmountTotal =
                this.outpatientFeeDetailAppService.summarizeOutpatientFeeDetailPurchaseCorner(detailRequest);
            // Asm：包装列角响应
            SummarizeOutpatientFeeDetailPurchaseCornerResponse response =
                new SummarizeOutpatientFeeDetailPurchaseCornerResponse();
            response.setPurchaseAmountTotal(purchaseAmountTotal);
            return response;
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("门诊费用明细进价列角失败", runtimeException);
            throw new BusinessException(
                OutpatientFeeDetailReportConstants.EX_RPT_OFD_103,
                "费用明细查询失败，请稍后重试");
        }
    }

    /**
     * IF-RPT-OFD-04：导出当前 Tab（仅 SUMMARY 或 DETAIL，BR-RPT-OFD-004）。
     *
     * @param request 筛选 + presentationMode
     * @return xlsx 字节流与行数
     * @throws BusinessException 呈现模式非法 {@code EX-RPT-OFD-102}；导出失败 {@code EX-RPT-OFD-104}
     */
    public ExportOutpatientFeeDetailReportResponse exportOutpatientFeeDetailReport(
        ExportOutpatientFeeDetailReportRequest request) {
        // Gate：须已登录
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            OutpatientFeeDetailReportConstants.EX_RPT_OFD_101,
            "导出失败，请稍后重试");
        // Gate：日期窗
        this.validateDateWindow(request.getDateFrom(), request.getDateTo());
        String presentationMode = trimPresentationMode(request.getPresentationMode());
        // Gate：导出必须指定当前 Tab，禁止空/非法 mode 默导全量
        if (!this.isAllowedPresentationMode(presentationMode)) {
            throw new BusinessException(
                OutpatientFeeDetailReportConstants.EX_RPT_OFD_102,
                "请选择有效的查询日期");
        }
        try {
            // 明细 Tab：委托前身导出行与列集，保证与 IF-03 口径一致
            if (OutpatientFeeDetailReportConstants.PRESENTATION_MODE_DETAIL.equals(presentationMode)) {
                // Pre：明细导出门面委托前身
                ExportOutpatientFeeDetailRequest detailRequest =
                    this.outpatientFeeDetailReportMapper.toExportOutpatientFeeDetailRequest(request);
                ExportOutpatientFeeDetailResponse detailResponse =
                    this.outpatientFeeDetailAppService.exportOutpatientFeeDetail(detailRequest);
                // Asm：包装导出响应（contentType/body/rowCount）
                return this.outpatientFeeDetailReportMapper.toExportReportResponse(detailResponse);
            }
            // 汇总 Tab：复用 IF-02 净汇总后再落 Excel
            SummarizeOutpatientFeeDetailReportRequest summarizeRequest =
                this.toSummarizeRequestFromExport(request);
            SummarizeOutpatientFeeDetailReportResponse summarizeResponse =
                this.summarizeOutpatientFeeDetailReport(summarizeRequest);
            List<FeeDetailReportSummaryRowDto> exportRows = new ArrayList<>();
            // 无命中时仍导出表头空表，便于财务对账
            if (summarizeResponse.getRows() != null) {
                exportRows.addAll(summarizeResponse.getRows());
            }
            boolean truncated = false;
            // 触顶截断：保留前 N 行并标记 truncated，避免 OOM
            if (exportRows.size() > OutpatientFeeDetailReportConstants.EXPORT_MAX_ROWS) {
                truncated = true;
                exportRows = new ArrayList<>(
                    exportRows.subList(0, OutpatientFeeDetailReportConstants.EXPORT_MAX_ROWS));
            }
            // 按患者：优惠已在各就诊行。其它维不摊行，未截断时末行抄页面页脚优惠/实收
            if (!truncated) {
                this.feeDetailReportFinTypeSummaryAssembler.appendNonPatientSummaryFooterExportRow(
                    exportRows, summarizeResponse.getFooter());
            }
            // Asm：AnnotatedExcelExporter 按 @Excel 列导出（前端 exportColumns 裁剪）
            byte[] body = AnnotatedExcelExporter.exportToXlsxBytes(
                OutpatientFeeDetailReportConstants.EXPORT_SHEET_NAME_SUMMARY,
                exportRows,
                FeeDetailReportSummaryRowDto.class,
                request.getExportColumns());
            log.info("门诊费用明细报表汇总导出成功 operatorId={} rowCount={} truncated={}",
                operatorId, exportRows.size(), truncated);
            return this.outpatientFeeDetailReportMapper.toSummaryExportResponse(
                body, exportRows.size(), truncated);
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("门诊费用明细报表导出失败", runtimeException);
            throw new BusinessException(
                OutpatientFeeDetailReportConstants.EX_RPT_OFD_104,
                "导出失败，请稍后重试或缩小查询范围");
        }
    }

    /**
     * Gate：结算日期/时刻闭区间合法（BR-RPT-OFD-005）。
     *
     * <p>允许 {@code yyyy-MM-dd} 或 {@code yyyy-MM-dd HH:mm:ss}；仅日期时起补 00:00:00、止补 23:59:59。</p>
     *
     * @param dateFrom 结算日起或日起时刻
     * @param dateTo   结算日止或日止时刻
     */
    private void validateDateWindow(String dateFrom, String dateTo) {
        // 起止均须填写，否则前端未选日期即可空跑全库
        if (StringUtils.isEmpty(dateFrom) || StringUtils.isEmpty(dateTo)) {
            throw new BusinessException(
                OutpatientFeeDetailReportConstants.EX_RPT_OFD_102,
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
                OutpatientFeeDetailReportConstants.EX_RPT_OFD_102,
                "请选择有效的查询日期");
        }
        // 止时刻早于起时刻拒绝，避免负区间
        if (to.isBefore(from)) {
            throw new BusinessException(
                OutpatientFeeDetailReportConstants.EX_RPT_OFD_102,
                "请选择有效的查询日期");
        }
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
     * 构造汇总/明细 Tab 选项。
     *
     * @return 呈现模式选项
     */
    private List<OptionDto> buildPresentationModeOptions() {
        List<OptionDto> options = new ArrayList<>();
        options.add(this.buildOption(
            OutpatientFeeDetailReportConstants.PRESENTATION_MODE_SUMMARY,
            OutpatientFeeDetailReportConstants.PRESENTATION_MODE_SUMMARY_LABEL));
        options.add(this.buildOption(
            OutpatientFeeDetailReportConstants.PRESENTATION_MODE_DETAIL,
            OutpatientFeeDetailReportConstants.PRESENTATION_MODE_DETAIL_LABEL));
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
     * 呈现模式白名单（SUMMARY / DETAIL）。
     *
     * @param presentationMode 呈现模式 code
     * @return 是否允许
     */
    private boolean isAllowedPresentationMode(String presentationMode) {
        if (OutpatientFeeDetailReportConstants.PRESENTATION_MODE_SUMMARY.equals(presentationMode)) {
            return true;
        }
        if (OutpatientFeeDetailReportConstants.PRESENTATION_MODE_DETAIL.equals(presentationMode)) {
            return true;
        }
        return false;
    }

    /**
     * 导出请求筛选字段 → 汇总请求（不含 presentationMode / tradeDirection）。
     *
     * @param request 导出请求
     * @return 汇总请求
     */
    private SummarizeOutpatientFeeDetailReportRequest toSummarizeRequestFromExport(
        ExportOutpatientFeeDetailReportRequest request) {
        SummarizeOutpatientFeeDetailReportRequest summarizeRequest =
            new SummarizeOutpatientFeeDetailReportRequest();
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
        // 白名单命中则放行；否则拒绝对齐 EX-RPT-OFD-102
        if (this.isAllowedSummaryDimension(normalized)) {
            return normalized;
        }
        throw new BusinessException(
            OutpatientFeeDetailReportConstants.EX_RPT_OFD_102,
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
     * 呈现模式去空白；空则 null（由白名单校验拒绝）。
     *
     * @param presentationMode 原始值
     * @return trim 后值；空输入为 null
     */
    private static String trimPresentationMode(String presentationMode) {
        if (StringUtils.isEmpty(presentationMode)) {
            return null;
        }
        return presentationMode.trim();
    }
}
