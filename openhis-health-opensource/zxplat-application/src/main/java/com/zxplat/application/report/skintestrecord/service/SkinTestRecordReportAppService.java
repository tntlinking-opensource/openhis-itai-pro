/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.skintestrecord.service;

import com.zxplat.application.report.skintestrecord.dto.SkinTestRecordReportRowDto;
import com.zxplat.application.report.skintestrecord.mapper.SkinTestRecordReportMapper;
import com.zxplat.application.report.skintestrecord.request.ExportSkinTestRecordReportRequest;
import com.zxplat.application.report.skintestrecord.request.LoadSkinTestRecordReportPageInitRequest;
import com.zxplat.application.report.skintestrecord.request.PageSkinTestRecordReportRequest;
import com.zxplat.application.report.skintestrecord.response.ExportSkinTestRecordReportResponse;
import com.zxplat.application.report.skintestrecord.response.LoadSkinTestRecordReportPageInitResponse;
import com.zxplat.application.report.skintestrecord.response.PageSkinTestRecordReportResponse;
import com.zxplat.application.report.skintestrecord.support.SkinTestRecordReportEnricher;
import com.zxplat.application.report.skintestrecord.support.SkinTestRecordReportQuerySupport;
import com.zxplat.domain.clinical.allergyintolerance.queries.SkinTestRecordReportPageQuery;
import com.zxplat.domain.clinical.allergyintolerance.queries.model.SkinTestRecordReportLineQueryModel;
import com.zxplat.domain.clinical.allergyintolerance.service.AllergyIntoleranceQueryService;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.SkinTestRecordReportConstants;
import com.zxplat.domain.share.enums.ClinicalStatus;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.util.AnnotatedExcelExporter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 皮试记录报表只读编排（AS-RPT-017 IF-RPT-STR-01～03）。
 *
 * <p>接入：AppServiceControllerRegistrar →
 * {@code POST /api/app/skinTestRecordReport/{methodName}}；不另写 RestController。</p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SkinTestRecordReportAppService {

    /** 登录 Gate。 */
    private final CurrentOperatorResolver currentOperatorResolver;

    /** 筛选校验与关键字 scope。 */
    private final SkinTestRecordReportQuerySupport querySupport;

    /** 展示 enrich。 */
    private final SkinTestRecordReportEnricher enricher;

    /** 皮试登记事实分页读侧。 */
    private final AllergyIntoleranceQueryService allergyIntoleranceQueryService;

    /** Request/Response 映射。 */
    private final SkinTestRecordReportMapper mapper;

    /**
     * IF-RPT-STR-01：页面初始化（门诊住院/阴阳性选项；默认时间窗由前端组装，本接口不下发权威日期）。
     *
     * @param request 空体占位
     * @return 初始化响应
     * @throws BusinessException {@link SkinTestRecordReportConstants#EX_RPT_STR_101} 初始化失败
     */
    public LoadSkinTestRecordReportPageInitResponse loadSkinTestRecordReportPageInit(
        LoadSkinTestRecordReportPageInitRequest request) {
        // Gate：须已登录方可加载下拉
        this.currentOperatorResolver.requireOperatorId(
            SkinTestRecordReportConstants.EX_RPT_STR_101,
            "页面初始化失败，请稍后重试");
        try {
            List<OptionDto> encounterScopeOptions = this.buildEncounterScopeOptions();
            List<OptionDto> clinicalStatusOptions = this.buildClinicalStatusOptions();
            // Asm：仅下拉 + 页大小；defaultDate* 置空（日期筛选前端控制）
            return this.mapper.toPageInitResponse(
                null,
                null,
                SkinTestRecordReportConstants.DEFAULT_PAGE_SIZE,
                encounterScopeOptions,
                clinicalStatusOptions);
        } catch (BusinessException businessException) {
            // Gate：业务异常原样抛出
            throw businessException;
        } catch (RuntimeException runtimeException) {
            // Gate：初始化运行时失败映射 101
            log.error("皮试记录报表页初始化失败", runtimeException);
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_101,
                "页面初始化失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * IF-RPT-STR-02：皮试记录明细分页 + enrich。
     *
     * @param request 筛选与分页
     * @return 分页响应
     * @throws BusinessException {@link SkinTestRecordReportConstants#EX_RPT_STR_102} 参数非法；
     *         {@link SkinTestRecordReportConstants#EX_RPT_STR_103} 查询失败
     */
    public PageSkinTestRecordReportResponse pageSkinTestRecordReport(
        PageSkinTestRecordReportRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            SkinTestRecordReportConstants.EX_RPT_STR_101,
            "查询失败，请稍后重试");
        // Gate：日期/范围/阴阳性/分页校验（EX-RPT-STR-102）
        this.querySupport.assertDateWindow(request.getDateFrom(), request.getDateTo());
        this.querySupport.assertEncounterScope(request.getEncounterScope());
        this.querySupport.assertClinicalStatusCode(request.getClinicalStatusCode());
        this.querySupport.assertPageWindow(request.getPageNo(), request.getPageSize());
        try {
            // Pre：Request → Query + scope 预写
            SkinTestRecordReportPageQuery query = this.mapper.toPageQuery(request);
            this.querySupport.prepareQueryScopes(
                query,
                request.getDateFrom(),
                request.getDateTo(),
                request.getEncounterScope(),
                request.getClinicalStatusCode(),
                request.getPatientKeyword());
            // Pre：领域皮试明细分页
            Page<SkinTestRecordReportLineQueryModel> page =
                this.allergyIntoleranceQueryService.pageSkinTestRecordReport(query);
            // Asm：批量 enrich → 分页壳
            List<SkinTestRecordReportRowDto> rows = this.enricher.enrichRows(page.getContent());
            return this.mapper.toPageResponse(rows, page);
        } catch (BusinessException businessException) {
            // Gate：业务异常原样抛出
            throw businessException;
        } catch (RuntimeException runtimeException) {
            // Gate：查询失败映射 103
            log.error("皮试记录报表明细分页失败", runtimeException);
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_103,
                "查询失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * IF-RPT-STR-03：同筛选导出皮试记录 Excel。
     *
     * @param request 筛选 + exportColumns
     * @return xlsx 响应
     * @throws BusinessException {@link SkinTestRecordReportConstants#EX_RPT_STR_102} 参数非法；
     *         {@link SkinTestRecordReportConstants#EX_RPT_STR_104} 导出失败
     */
    public ExportSkinTestRecordReportResponse exportSkinTestRecordReport(
        ExportSkinTestRecordReportRequest request) {
        // Gate：须已登录
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            SkinTestRecordReportConstants.EX_RPT_STR_101,
            "导出失败，请稍后重试");
        // Gate：日期与筛选项校验（无分页校验）
        this.querySupport.assertDateWindow(request.getDateFrom(), request.getDateTo());
        this.querySupport.assertEncounterScope(request.getEncounterScope());
        this.querySupport.assertClinicalStatusCode(request.getClinicalStatusCode());
        try {
            // Pre：与 IF-02 同 scope
            SkinTestRecordReportPageQuery query = this.mapper.toExportQuery(request);
            this.querySupport.prepareQueryScopes(
                query,
                request.getDateFrom(),
                request.getDateTo(),
                request.getEncounterScope(),
                request.getClinicalStatusCode(),
                request.getPatientKeyword());
            List<SkinTestRecordReportRowDto> exportRows = new ArrayList<>();
            boolean truncated = false;
            int pageNo = 1;
            // Pre：分页循环拉全量直至空页或触顶 EXPORT_MAX_ROWS
            while (true) {
                query.setPageNo(pageNo);
                query.setPageSize(SkinTestRecordReportConstants.EXPORT_PAGE_SIZE);
                Page<SkinTestRecordReportLineQueryModel> page =
                    this.allergyIntoleranceQueryService.pageSkinTestRecordReport(query);
                List<SkinTestRecordReportLineQueryModel> content = page.getContent();
                // 空页：结束循环
                if (content == null || content.isEmpty()) {
                    break;
                }
                List<SkinTestRecordReportRowDto> batch = this.enricher.enrichRows(content);
                for (SkinTestRecordReportRowDto row : batch) {
                    // 触顶导出行上限：截断并结束（不抛 104）
                    if (exportRows.size() >= SkinTestRecordReportConstants.EXPORT_MAX_ROWS) {
                        truncated = true;
                        break;
                    }
                    exportRows.add(row);
                }
                // 已截断：不再翻页
                if (truncated) {
                    break;
                }
                // 本批未满页：已无后续
                if (content.size() < SkinTestRecordReportConstants.EXPORT_PAGE_SIZE) {
                    break;
                }
                pageNo = pageNo + 1;
            }
            // Asm：写 xlsx（列裁剪走 exportColumns）
            byte[] body = AnnotatedExcelExporter.exportToXlsxBytes(
                SkinTestRecordReportConstants.EXPORT_SHEET_NAME,
                exportRows,
                SkinTestRecordReportRowDto.class,
                request.getExportColumns());
            String fileName = SkinTestRecordReportConstants.EXPORT_FILE_PREFIX
                + request.getDateFrom().format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER)
                + GeneralSharedConstants.DASH
                + request.getDateTo().format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER)
                + ".xlsx";
            log.info(
                "皮试记录报表导出成功 operatorId={} rowCount={} truncated={}",
                operatorId,
                exportRows.size(),
                truncated);
            // Asm：导出响应
            return this.mapper.toExportResponse(
                fileName,
                body,
                exportRows.size(),
                truncated,
                SkinTestRecordReportConstants.EXPORT_CONTENT_TYPE);
        } catch (BusinessException businessException) {
            // Gate：业务异常原样抛出
            throw businessException;
        } catch (RuntimeException runtimeException) {
            // Gate：导出失败映射 104
            log.error("皮试记录报表导出失败", runtimeException);
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_104,
                "导出失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * 门诊/住院范围下拉（全部/门诊/住院）。
     *
     * @return 选项列表
     */
    private List<OptionDto> buildEncounterScopeOptions() {
        List<OptionDto> options = new ArrayList<>();
        options.add(new OptionDto(
            1L,
            SkinTestRecordReportConstants.ENCOUNTER_SCOPE_ALL,
            "全部"));
        options.add(new OptionDto(
            2L,
            SkinTestRecordReportConstants.ENCOUNTER_SCOPE_AMB,
            "门诊"));
        options.add(new OptionDto(
            3L,
            SkinTestRecordReportConstants.ENCOUNTER_SCOPE_IMP,
            "住院"));
        return options;
    }

    /**
     * 阴阳性下拉（全部/阳性/阴性）。
     *
     * @return 选项列表
     */
    private List<OptionDto> buildClinicalStatusOptions() {
        List<OptionDto> options = new ArrayList<>();
        options.add(new OptionDto(
            1L,
            SkinTestRecordReportConstants.CLINICAL_STATUS_ALL,
            "全部"));
        options.add(new OptionDto(
            2L,
            ClinicalStatus.ACTIVE.getCode(),
            ClinicalStatus.ACTIVE.getDisplay()));
        options.add(new OptionDto(
            3L,
            ClinicalStatus.INACTIVE.getCode(),
            ClinicalStatus.INACTIVE.getDisplay()));
        return options;
    }
}
