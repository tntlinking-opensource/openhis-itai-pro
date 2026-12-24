/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.service;

import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportAmountBlockDto;
import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportRowDto;
import com.zxplat.application.report.settlementrecord.mapper.SettlementRecordReportMapper;
import com.zxplat.application.report.settlementrecord.request.ExportSettlementRecordReportRequest;
import com.zxplat.application.report.settlementrecord.request.LoadSettlementRecordReportPageInitRequest;
import com.zxplat.application.report.settlementrecord.request.PageSettlementRecordReportRequest;
import com.zxplat.application.report.settlementrecord.response.ExportSettlementRecordReportResponse;
import com.zxplat.application.report.settlementrecord.response.LoadSettlementRecordReportPageInitResponse;
import com.zxplat.application.report.settlementrecord.response.PageSettlementRecordReportResponse;
import com.zxplat.application.report.settlementrecord.support.SettlementRecordReportAmountAssembler;
import com.zxplat.application.report.settlementrecord.support.SettlementRecordReportConsultationMergeSupport;
import com.zxplat.application.report.settlementrecord.support.SettlementRecordReportEnricher;
import com.zxplat.application.report.settlementrecord.support.SettlementRecordReportQuerySupport;
import com.zxplat.application.report.settlementrecord.support.SettlementRecordReportSubtotalAssembler;
import com.zxplat.application.shared.practitioner.PractitionerRoleScopeLoader;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.financial.paymentreconciliation.queries.SettlementRecordLedgerPageQuery;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.SettlementRecordLedgerEncounterGroupQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.SettlementRecordLedgerLineQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.PlatformRoleCodeConstants;
import com.zxplat.domain.share.constants.SettlementRecordReportConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.util.AnnotatedExcelExporter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 门住结算记录报表只读编排（AS-RPT-018 IF-RPT-SSL-01～03）。
 *
 * <p>接入：AppServiceControllerRegistrar →
 * {@code POST /api/app/settlementRecordReport/{methodName}}。</p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SettlementRecordReportAppService {

    /** 登录 Gate。 */
    private final CurrentOperatorResolver currentOperatorResolver;

    /** 筛选与工伤排除。 */
    private final SettlementRecordReportQuerySupport querySupport;

    /** 展示 enrich。 */
    private final SettlementRecordReportEnricher enricher;

    /** 小计插入。 */
    private final SettlementRecordReportSubtotalAssembler subtotalAssembler;

    /** 金额块装配。 */
    private final SettlementRecordReportAmountAssembler amountAssembler;

    /** 同就诊纯诊查费并入实质结算。 */
    private final SettlementRecordReportConsultationMergeSupport consultationMergeSupport;

    /** 结算台账分页读侧。 */
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    /** 科室下拉。 */
    private final OrganizationQueryService organizationQueryService;

    /** 医生岗下拉。 */
    private final PractitionerRoleScopeLoader practitionerRoleScopeLoader;

    /** Request/Response 映射。 */
    private final SettlementRecordReportMapper mapper;

    /**
     * IF-RPT-SSL-01：页初始化（科室/医生选项；日期非权威）。
     *
     * @param request 含 reportScope
     * @return 初始化响应
     * @throws BusinessException {@link SettlementRecordReportConstants#EX_RPT_SSL_101} 初始化失败
     */
    public LoadSettlementRecordReportPageInitResponse loadSettlementRecordReportPageInit(
        LoadSettlementRecordReportPageInitRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            SettlementRecordReportConstants.EX_RPT_SSL_101,
            "页面初始化失败，请稍后重试");
        String reportScope = null;
        if (request != null) {
            reportScope = request.getReportScope();
        }
        // Gate：报表范围合法
        this.querySupport.assertReportScope(reportScope);
        try {
            List<OptionDto> organizationOptions = this.buildOrganizationOptions();
            List<OptionDto> practitionerOptions = this.buildPractitionerOptions();
            List<OptionDto> contractCategoryOptions = this.querySupport.buildContractCategoryOptions();
            List<OptionDto> insutypeGroupOptions = this.querySupport.buildInsutypeGroupOptions();
            // Asm：下拉 + 页大小；日期置空
            return this.mapper.toPageInitResponse(
                reportScope,
                SettlementRecordReportConstants.DEFAULT_PAGE_SIZE,
                organizationOptions,
                practitionerOptions,
                contractCategoryOptions,
                insutypeGroupOptions);
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("结算记录报表页初始化失败", runtimeException);
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_101,
                "页面初始化失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * IF-RPT-SSL-02：按就诊组分页 + 诊查费归并 + enrich + 小计 + 全窗页脚。
     *
     * @param request 筛选与分页
     * @return 分页响应
     * @throws BusinessException EX-RPT-SSL-102/103/104
     */
    public PageSettlementRecordReportResponse pageSettlementRecordReport(
        PageSettlementRecordReportRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            SettlementRecordReportConstants.EX_RPT_SSL_101,
            "查询失败，请稍后重试");
        // Gate：时间窗/范围/分页
        this.querySupport.assertReportScope(request.getReportScope());
        this.querySupport.assertQueryWindow(request.getDateFrom(), request.getDateTo());
        this.querySupport.assertPageWindow(request.getPageNo(), request.getPageSize());
        try {
            SettlementRecordLedgerPageQuery query = this.mapper.toPageQuery(request);
            this.querySupport.preparePatientKeywordScopes(query, request.getPatientKeyword());
            this.querySupport.prepareContractCategoryFilter(query, request.getContractCategories());
            this.querySupport.prepareInsutypeGroupFilter(query, request.getInsutypeGroups());
            // Pre：关键字/费用性质/人员类别无命中 → 空页（页脚全 0）
            if (this.querySupport.isFilterScopeEmptyHit(query)) {
                return this.mapper.toEmptyPageResponse(
                    request.getPageNo(),
                    request.getPageSize(),
                    this.amountAssembler.sumAmountBlocks(Collections.emptyList()));
            }
            Page<SettlementRecordLedgerEncounterGroupQueryModel> page =
                this.paymentReconciliationQueryService.pageSettlementRecordLedger(query);
            List<SettlementRecordLedgerEncounterGroupQueryModel> filteredGroups =
                this.querySupport.filterWorkInjuryFromGroups(page.getContent());
            List<SettlementRecordLedgerLineQueryModel> lines =
                this.enricher.flattenPaymentLines(filteredGroups);
            Map<Long, SettlementRecordReportAmountBlockDto> amountByPaymentId =
                this.amountAssembler.mapAmountBlocksByLines(lines);
            // Pre：剔除零元挂号等费用/支付全空行，避免同就诊伪多行与空小计
            List<SettlementRecordLedgerEncounterGroupQueryModel> nonBlankGroups =
                this.consultationMergeSupport.stripBlankSettlements(
                    filteredGroups,
                    amountByPaymentId);
            // Pre：仅挂号诊查费收退整组不展示；只收挂号费保留
            List<SettlementRecordLedgerEncounterGroupQueryModel> withoutRegRefundOnly =
                this.consultationMergeSupport.stripConsultationFeeOnlyRefundGroups(
                    nonBlankGroups,
                    amountByPaymentId);
            // Pre：同就诊纯诊查费并入最早实质结算（有开药/检查等实质费用时）
            List<SettlementRecordLedgerEncounterGroupQueryModel> mergedGroups =
                this.consultationMergeSupport.mergeConsultationFeeOnlyPayments(
                    withoutRegRefundOnly,
                    amountByPaymentId);
            List<SettlementRecordReportRowDto> settlementRows = this.enricher.enrichSettlementRows(
                mergedGroups,
                request.getReportScope(),
                amountByPaymentId);
            // Pre：页脚 = 当前筛选全窗结算行代数和（工伤排除后；与翻页无关）
            SettlementRecordReportAmountBlockDto footer = this.sumWindowFooterAmounts(query);
            // Asm：插入就诊小计
            List<SettlementRecordReportRowDto> content =
                this.subtotalAssembler.insertSubtotals(settlementRows);
            return this.mapper.toPageResponse(content, footer, page);
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("结算记录台账分页失败", runtimeException);
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_103,
                "查询失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * IF-RPT-SSL-03：同筛选导出 Excel（仅结算行 + 表尾合计；门诊/住院同口径，不含就诊小计伪行）。
     *
     * @param request 筛选 + exportColumns
     * @return xlsx
     * @throws BusinessException EX-RPT-SSL-102/104/105
     */
    public ExportSettlementRecordReportResponse exportSettlementRecordReport(
        ExportSettlementRecordReportRequest request) {
        // Gate：须已登录
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            SettlementRecordReportConstants.EX_RPT_SSL_101,
            "导出失败，请稍后重试");
        this.querySupport.assertReportScope(request.getReportScope());
        this.querySupport.assertQueryWindow(request.getDateFrom(), request.getDateTo());
        try {
            SettlementRecordLedgerPageQuery query = this.mapper.toExportQuery(request);
            this.querySupport.preparePatientKeywordScopes(query, request.getPatientKeyword());
            this.querySupport.prepareContractCategoryFilter(query, request.getContractCategories());
            this.querySupport.prepareInsutypeGroupFilter(query, request.getInsutypeGroups());
            if (this.querySupport.isFilterScopeEmptyHit(query)) {
                byte[] emptyBody = AnnotatedExcelExporter.exportToXlsxBytes(
                    this.resolveExportSheetName(request.getReportScope()),
                    new ArrayList<>(),
                    SettlementRecordReportRowDto.class,
                    request.getExportColumns());
                return this.mapper.toExportResponse(
                    this.buildExportFileName(request),
                    emptyBody,
                    0,
                    false,
                    SettlementRecordReportConstants.EXPORT_CONTENT_TYPE);
            }
            List<SettlementRecordReportRowDto> allSettlementRows = new ArrayList<>();
            boolean truncated = false;
            int pageNo = 1;
            // Pre：按就诊组分批拉全量直至空或结算行触顶
            while (true) {
                query.setPageNo(pageNo);
                query.setPageSize(SettlementRecordReportConstants.EXPORT_PAGE_SIZE);
                Page<SettlementRecordLedgerEncounterGroupQueryModel> page =
                    this.paymentReconciliationQueryService.pageSettlementRecordLedger(query);
                List<SettlementRecordLedgerEncounterGroupQueryModel> content = page.getContent();
                if (content == null || content.isEmpty()) {
                    break;
                }
                List<SettlementRecordLedgerEncounterGroupQueryModel> filteredGroups =
                    this.querySupport.filterWorkInjuryFromGroups(content);
                List<SettlementRecordLedgerLineQueryModel> lines =
                    this.enricher.flattenPaymentLines(filteredGroups);
                Map<Long, SettlementRecordReportAmountBlockDto> amountByPaymentId =
                    this.amountAssembler.mapAmountBlocksByLines(lines);
                List<SettlementRecordLedgerEncounterGroupQueryModel> nonBlankGroups =
                    this.consultationMergeSupport.stripBlankSettlements(
                        filteredGroups,
                        amountByPaymentId);
                List<SettlementRecordLedgerEncounterGroupQueryModel> withoutRegRefundOnly =
                    this.consultationMergeSupport.stripConsultationFeeOnlyRefundGroups(
                        nonBlankGroups,
                        amountByPaymentId);
                List<SettlementRecordLedgerEncounterGroupQueryModel> mergedGroups =
                    this.consultationMergeSupport.mergeConsultationFeeOnlyPayments(
                        withoutRegRefundOnly,
                        amountByPaymentId);
                List<SettlementRecordReportRowDto> batch = this.enricher.enrichSettlementRows(
                    mergedGroups,
                    request.getReportScope(),
                    amountByPaymentId);
                for (SettlementRecordReportRowDto row : batch) {
                    if (allSettlementRows.size() >= SettlementRecordReportConstants.EXPORT_MAX_ROWS) {
                        truncated = true;
                        break;
                    }
                    allSettlementRows.add(row);
                }
                if (truncated) {
                    break;
                }
                if (content.size() < SettlementRecordReportConstants.EXPORT_PAGE_SIZE) {
                    break;
                }
                pageNo = pageNo + 1;
            }
            List<SettlementRecordReportAmountBlockDto> totalBlocks = new ArrayList<>();
            for (SettlementRecordReportRowDto row : allSettlementRows) {
                if (row.getAmounts() != null) {
                    totalBlocks.add(row.getAmounts());
                }
            }
            SettlementRecordReportAmountBlockDto tableTotal =
                this.amountAssembler.sumAmountBlocks(totalBlocks);
            // Asm：导出行 = 结算行 + 表尾合计；不插就诊小计，避免 Excel 整列求和重复加计
            List<SettlementRecordReportRowDto> exportRows = new ArrayList<>(allSettlementRows);
            exportRows.add(this.amountAssembler.buildTotalRow(tableTotal));
            byte[] body = AnnotatedExcelExporter.exportToXlsxBytes(
                this.resolveExportSheetName(request.getReportScope()),
                exportRows,
                SettlementRecordReportRowDto.class,
                request.getExportColumns());
            log.info(
                "结算记录报表导出成功 operatorId={} settlementRows={} exportRows={} truncated={}",
                operatorId,
                allSettlementRows.size(),
                exportRows.size(),
                truncated);
            return this.mapper.toExportResponse(
                this.buildExportFileName(request),
                body,
                exportRows.size(),
                truncated,
                SettlementRecordReportConstants.EXPORT_CONTENT_TYPE);
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("结算记录报表导出失败", runtimeException);
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_105,
                "导出失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * 当前筛选全窗结算金额代数和（工伤排除后；不含小计伪行）。
     *
     * <p>一次 {@code listSettlementRecordLedgerLines} 拉支付投影（无就诊组 GROUP BY 翻页），
     * 再分片装 static/渠道求和。诊查费归并不改变合计。独立 Query 副本，不改写分页游标。</p>
     *
     * @param sourceQuery 已写好关键字 scope 的筛选 Query
     * @return 全窗合计块
     */
    private SettlementRecordReportAmountBlockDto sumWindowFooterAmounts(
        SettlementRecordLedgerPageQuery sourceQuery) {
        SettlementRecordLedgerPageQuery scanQuery = this.copyLedgerQueryForWindowScan(sourceQuery);
        List<SettlementRecordLedgerLineQueryModel> windowLines =
            this.paymentReconciliationQueryService.listSettlementRecordLedgerLines(scanQuery);
        List<SettlementRecordLedgerLineQueryModel> filteredLines =
            this.querySupport.filterWorkInjuryFromLines(windowLines);
        if (filteredLines.isEmpty()) {
            return this.amountAssembler.sumAmountBlocks(Collections.emptyList());
        }
        List<SettlementRecordReportAmountBlockDto> totalBlocks = new ArrayList<>();
        int chunkSize = SettlementRecordReportConstants.WINDOW_FOOTER_AMOUNT_CHUNK_SIZE;
        int fromIndex = 0;
        while (fromIndex < filteredLines.size()) {
            int toIndex = fromIndex + chunkSize;
            if (toIndex > filteredLines.size()) {
                toIndex = filteredLines.size();
            }
            List<SettlementRecordLedgerLineQueryModel> chunk =
                filteredLines.subList(fromIndex, toIndex);
            Map<Long, SettlementRecordReportAmountBlockDto> amountByPaymentId =
                this.amountAssembler.mapAmountBlocksByLines(chunk);
            for (SettlementRecordLedgerLineQueryModel line : chunk) {
                if (line == null || line.getPaymentId() == null) {
                    continue;
                }
                SettlementRecordReportAmountBlockDto block =
                    amountByPaymentId.get(line.getPaymentId());
                // 费用/支付全空（零元挂号）：不进全窗合计
                if (this.amountAssembler.isBlankSettlementAmount(block)) {
                    continue;
                }
                // 预交金已在金额块（DEPOSIT_OFFSET），与现金分列后一并代数和
                totalBlocks.add(block);
            }
            fromIndex = toIndex;
        }
        return this.amountAssembler.sumAmountBlocks(totalBlocks);
    }

    /**
     * 复制台账筛选条件供全窗合计扫描（不含分页游标）。
     *
     * @param source 源 Query
     * @return 新 Query；source 空则空 Query
     */
    private SettlementRecordLedgerPageQuery copyLedgerQueryForWindowScan(
        SettlementRecordLedgerPageQuery source) {
        SettlementRecordLedgerPageQuery copy = new SettlementRecordLedgerPageQuery();
        if (source == null) {
            return copy;
        }
        copy.setDateFrom(source.getDateFrom());
        copy.setDateTo(source.getDateTo());
        copy.setReportScope(source.getReportScope());
        copy.setOrganizationIds(source.getOrganizationIds());
        copy.setPractitionerId(source.getPractitionerId());
        copy.setResolvedPatientIds(source.getResolvedPatientIds());
        copy.setResolvedEncounterIds(source.getResolvedEncounterIds());
        copy.setContractNosFilter(source.getContractNosFilter());
        copy.setIncludeBlankContractNo(source.getIncludeBlankContractNo());
        copy.setInsutypeEncounterIdsFilter(source.getInsutypeEncounterIdsFilter());
        return copy;
    }

    /**
     * 门诊挂号科室下拉。
     *
     * @return 科室选项
     */
    private List<OptionDto> buildOrganizationOptions() {
        List<OptionDto> options = new ArrayList<>();
        List<Organization> organizations =
            this.organizationQueryService.listOrganizationsForOutpatientRegistration();
        if (organizations == null) {
            return options;
        }
        for (Organization organization : organizations) {
            if (organization == null || organization.getId() == null) {
                continue;
            }
            OptionDto option = new OptionDto();
            option.setValue(String.valueOf(organization.getId()));
            if (organization.getName() != null) {
                option.setLabel(organization.getName().trim());
            }
            options.add(option);
        }
        return options;
    }

    /**
     * 全院医生岗下拉。
     *
     * @return 医生选项
     */
    private List<OptionDto> buildPractitionerOptions() {
        List<OptionDto> options = new ArrayList<>();
        List<Practitioner> doctors = this.practitionerRoleScopeLoader.listActivePractitionersForPlatformRole(
            PlatformRoleCodeConstants.ROLE_DOCTOR,
            null);
        if (doctors == null) {
            return options;
        }
        for (Practitioner doctor : doctors) {
            if (doctor == null || doctor.getId() == null) {
                continue;
            }
            OptionDto option = new OptionDto();
            option.setValue(String.valueOf(doctor.getId()));
            if (doctor.getName() != null) {
                option.setLabel(doctor.getName().trim());
            }
            options.add(option);
        }
        return options;
    }

    /**
     * 导出工作表名。
     *
     * @param reportScope AMB/IMP
     * @return  sheet 名
     */
    private String resolveExportSheetName(String reportScope) {
        if (SettlementRecordReportConstants.REPORT_SCOPE_IMP.equals(reportScope)) {
            return SettlementRecordReportConstants.EXPORT_SHEET_NAME_IMP;
        }
        return SettlementRecordReportConstants.EXPORT_SHEET_NAME_AMB;
    }

    /**
     * 导出文件名。
     *
     * @param request 导出请求
     * @return 文件名
     */
    private String buildExportFileName(ExportSettlementRecordReportRequest request) {
        String prefix = SettlementRecordReportConstants.EXPORT_FILE_PREFIX_AMB;
        if (SettlementRecordReportConstants.REPORT_SCOPE_IMP.equals(request.getReportScope())) {
            prefix = SettlementRecordReportConstants.EXPORT_FILE_PREFIX_IMP;
        }
        return prefix
            + request.getDateFrom().format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER)
            + GeneralSharedConstants.DASH
            + request.getDateTo().format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER)
            + ".xlsx";
    }
}
