/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.outpatientlog.service;

import com.zxplat.application.report.outpatientlog.dto.OutpatientLogReportRowDto;
import com.zxplat.application.report.outpatientlog.mapper.OutpatientLogReportMapper;
import com.zxplat.application.report.outpatientlog.request.ExportOutpatientLogReportRequest;
import com.zxplat.application.report.outpatientlog.request.LoadOutpatientLogReportPageInitRequest;
import com.zxplat.application.report.outpatientlog.request.PageOutpatientLogReportRequest;
import com.zxplat.application.report.outpatientlog.response.ExportOutpatientLogReportResponse;
import com.zxplat.application.report.outpatientlog.response.LoadOutpatientLogReportPageInitResponse;
import com.zxplat.application.report.outpatientlog.response.PageOutpatientLogReportResponse;
import com.zxplat.application.report.outpatientlog.support.OutpatientLogReportEnricher;
import com.zxplat.application.report.outpatientlog.support.OutpatientLogReportQuerySupport;
import com.zxplat.application.shared.practitioner.PractitionerRoleScopeLoader;
import com.zxplat.domain.administration.encounter.queries.OutpatientLogReportPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientLogReportLineQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.OutpatientLogReportConstants;
import com.zxplat.domain.share.constants.PlatformRoleCodeConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.util.AnnotatedExcelExporter;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 门诊日志报表只读编排（AS-RPT-016 IF-RPT-OPL-01～03）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>{@link CurrentOperatorResolver}：登录 Gate</li>
 *   <li>{@link OutpatientLogReportQuerySupport}：日期窗与接诊医生 → resolvedEncounterIds</li>
 *   <li>{@link EncounterQueryService#pageOutpatientLogReport}：明细分页白名单</li>
 *   <li>{@link OutpatientLogReportEnricher}：患者/险种/主诊/医生/科室 Asm</li>
 *   <li>{@link OutpatientLogReportMapper}：Request/Response 映射</li>
 * </ul>
 * <p>接入：AppServiceControllerRegistrar →
 * {@code POST /api/app/outpatientLogReport/{methodName}}；不另写 RestController。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutpatientLogReportAppService {

    /** 登录 Gate。 */
    private final CurrentOperatorResolver currentOperatorResolver;

    /** 日期窗与医生筛预解析。 */
    private final OutpatientLogReportQuerySupport querySupport;

    /** 跨聚合展示 enrich。 */
    private final OutpatientLogReportEnricher enricher;

    /** Encounter 报表读侧。 */
    private final EncounterQueryService encounterQueryService;

    /** 门诊挂号科室下拉。 */
    private final OrganizationQueryService organizationQueryService;

    /** 医生岗人员加载。 */
    private final PractitionerRoleScopeLoader practitionerRoleScopeLoader;

    /** Request/Response 映射。 */
    private final OutpatientLogReportMapper mapper;

    /**
     * IF-RPT-OPL-01：页面初始化（默认当日、科室/医生下拉）。
     *
     * @param request 空体占位
     * @return 默认日期窗与下拉
     * @throws BusinessException {@link OutpatientLogReportConstants#EX_RPT_OPL_101} 初始化失败
     */
    public LoadOutpatientLogReportPageInitResponse loadOutpatientLogReportPageInit(
        LoadOutpatientLogReportPageInitRequest request) {
        // Gate：须已登录方可加载租户内主数据（request 为空体占位）
        this.currentOperatorResolver.requireOperatorId(
            OutpatientLogReportConstants.EX_RPT_OPL_101,
            "页面初始化失败，请稍后重试");
        try {
            LocalDate today = LocalDate.now();
            String todayText = today.format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER);
            // Pre：门诊挂号科室 / 医生岗选项
            List<OptionDto> organizationOptions = this.buildOrganizationOptions();
            List<OptionDto> practitionerOptions = this.buildPractitionerOptions();
            // Asm：默认当日窗 + 下拉（BR-RPT-OPL-001）
            return this.mapper.toLoadPageInitResponse(
                todayText,
                todayText,
                OutpatientLogReportConstants.DEFAULT_PAGE_SIZE,
                organizationOptions,
                practitionerOptions);
        } catch (BusinessException businessException) {
            // Gate：业务异常原样抛出，不包装为 101
            throw businessException;
        } catch (RuntimeException runtimeException) {
            // Gate：主数据加载异常映射 EX-RPT-OPL-101
            log.error("门诊日志报表页初始化失败", runtimeException);
            throw new BusinessException(
                OutpatientLogReportConstants.EX_RPT_OPL_101,
                "页面初始化失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * IF-RPT-OPL-02：门诊日志明细分页（产品全集；只读不写初复诊）。
     *
     * @param request 日期/科室/医生与分页
     * @return 明细分页
     * @throws BusinessException {@link OutpatientLogReportConstants#EX_RPT_OPL_102} 参数非法；
     *         {@link OutpatientLogReportConstants#EX_RPT_OPL_103} 查询失败
     */
    public PageOutpatientLogReportResponse pageOutpatientLogReport(PageOutpatientLogReportRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            OutpatientLogReportConstants.EX_RPT_OPL_101,
            "查询失败，请稍后重试");
        // Gate：日期必填且合法；分页窗口合法（EX-RPT-OPL-102）
        LocalDate dateFrom = this.parseRequiredDate(request.getDateFrom());
        LocalDate dateTo = this.parseRequiredDate(request.getDateTo());
        this.assertDateRange(dateFrom, dateTo);
        this.assertPageWindow(request.getPageNo(), request.getPageSize());
        try {
            // Pre：Request → Query + 医生筛 scope
            OutpatientLogReportPageQuery query = this.mapper.toPageQuery(request);
            this.querySupport.prepareQueryScopes(
                query,
                dateFrom,
                dateTo,
                request.getOrganizationId(),
                request.getPractitionerId());
            // Pre：领域明细分页（仅 AMB；不写 first_enum）
            Page<OutpatientLogReportLineQueryModel> page =
                this.encounterQueryService.pageOutpatientLogReport(query);
            // Asm：患者/险种/主诊/医生/科室 enrich → 分页响应
            List<OutpatientLogReportRowDto> rows = this.enricher.enrichRows(page.getContent());
            return this.mapper.toPageResponse(rows, page);
        } catch (BusinessException businessException) {
            // Gate：业务异常原样抛出
            throw businessException;
        } catch (RuntimeException runtimeException) {
            // Gate：查询失败映射 EX-RPT-OPL-103
            log.error("门诊日志报表明细分页失败", runtimeException);
            throw new BusinessException(
                OutpatientLogReportConstants.EX_RPT_OPL_103,
                "查询失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * IF-RPT-OPL-03：导出当前筛选明细 Excel（BR-RPT-OPL-004）。
     *
     * @param request 同筛选 + exportColumns
     * @return xlsx 元数据与字节
     * @throws BusinessException {@link OutpatientLogReportConstants#EX_RPT_OPL_102} 参数非法；
     *         {@link OutpatientLogReportConstants#EX_RPT_OPL_104} 导出失败
     */
    public ExportOutpatientLogReportResponse exportOutpatientLogReport(
        ExportOutpatientLogReportRequest request) {
        // Gate：须已登录
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            OutpatientLogReportConstants.EX_RPT_OPL_101,
            "导出失败，请稍后重试");
        LocalDate dateFrom = this.parseRequiredDate(request.getDateFrom());
        LocalDate dateTo = this.parseRequiredDate(request.getDateTo());
        this.assertDateRange(dateFrom, dateTo);
        try {
            // Pre：与 IF-02 同筛选 scope
            OutpatientLogReportPageQuery query = this.mapper.toExportQuery(request);
            this.querySupport.prepareQueryScopes(
                query,
                dateFrom,
                dateTo,
                request.getOrganizationId(),
                request.getPractitionerId());
            // Pre：循环分页收集至上限
            List<OutpatientLogReportRowDto> exportRows = new ArrayList<>();
            boolean truncated = false;
            int pageNo = 1;
            int pageSize = OutpatientLogReportConstants.EXPORT_PAGE_SIZE;
            // 循环拉取明细分页直至空页或触顶 EXPORT_MAX_ROWS
            while (exportRows.size() < OutpatientLogReportConstants.EXPORT_MAX_ROWS) {
                query.setPageNo(pageNo);
                query.setPageSize(pageSize);
                Page<OutpatientLogReportLineQueryModel> page =
                    this.encounterQueryService.pageOutpatientLogReport(query);
                List<OutpatientLogReportLineQueryModel> content = page.getContent();
                // 空页：已无更多明细，结束循环
                if (content == null || content.isEmpty()) {
                    break;
                }
                List<OutpatientLogReportRowDto> pageRows = this.enricher.enrichRows(content);
                // 将本页行追加到导出缓冲，触顶则标记 truncated
                for (OutpatientLogReportRowDto row : pageRows) {
                    if (exportRows.size() >= OutpatientLogReportConstants.EXPORT_MAX_ROWS) {
                        truncated = true;
                        break;
                    }
                    exportRows.add(row);
                }
                // 已触顶：停止翻页
                if (truncated) {
                    break;
                }
                // 末页不足一页：无下一页
                if (content.size() < pageSize) {
                    break;
                }
                pageNo = pageNo + 1;
            }
            // Asm：明细行写 Excel（列裁剪走 exportColumns）
            byte[] body = AnnotatedExcelExporter.exportToXlsxBytes(
                OutpatientLogReportConstants.EXPORT_SHEET,
                exportRows,
                OutpatientLogReportRowDto.class,
                request.getExportColumns());
            String fileName = OutpatientLogReportConstants.EXPORT_FILE_PREFIX
                + dateFrom.format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER)
                + GeneralSharedConstants.DASH
                + dateTo.format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER)
                + ".xlsx";
            log.info("门诊日志报表导出成功 operatorId={} rowCount={} truncated={}",
                operatorId, exportRows.size(), truncated);
            return this.mapper.toExportResponse(
                fileName,
                body,
                exportRows.size(),
                truncated,
                OutpatientLogReportConstants.EXPORT_CONTENT_TYPE);
        } catch (BusinessException businessException) {
            // Gate：业务异常原样抛出
            throw businessException;
        } catch (RuntimeException runtimeException) {
            // Gate：导出失败映射 EX-RPT-OPL-104
            log.error("门诊日志报表导出失败", runtimeException);
            throw new BusinessException(
                OutpatientLogReportConstants.EX_RPT_OPL_104,
                "导出失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * 解析必填业务日；空白或格式非法则 EX-RPT-OPL-102。
     *
     * @param dateText yyyy-MM-dd 文本
     * @return 业务日
     */
    private LocalDate parseRequiredDate(String dateText) {
        // Gate：日期必填（BR-RPT-OPL-001）
        if (StringUtils.isEmpty(dateText)) {
            throw new BusinessException(
                OutpatientLogReportConstants.EX_RPT_OPL_102,
                "请选择有效日期");
        }
        try {
            return LocalDate.parse(dateText.trim(), GeneralSharedConstants.DATE_DISPLAY_FORMATTER);
        } catch (RuntimeException runtimeException) {
            // Gate：无法解析为业务日
            throw new BusinessException(
                OutpatientLogReportConstants.EX_RPT_OPL_102,
                "请选择有效日期",
                runtimeException);
        }
    }

    /**
     * 止日不得早于起日（闭区间合法）。
     *
     * @param dateFrom 起日
     * @param dateTo   止日
     */
    private void assertDateRange(LocalDate dateFrom, LocalDate dateTo) {
        // Gate：倒挂日期窗拒绝查询
        if (dateTo.isBefore(dateFrom)) {
            throw new BusinessException(
                OutpatientLogReportConstants.EX_RPT_OPL_102,
                "请选择有效日期");
        }
    }

    /**
     * 分页窗口须为正整数；页大小不得超过 MAX_PAGE_SIZE。
     *
     * @param pageNo   页码（1-based）
     * @param pageSize 页大小
     */
    private void assertPageWindow(Integer pageNo, Integer pageSize) {
        // Gate：页码非法
        if (pageNo == null || pageNo < 1) {
            throw new BusinessException(
                OutpatientLogReportConstants.EX_RPT_OPL_102,
                "请选择有效的分页参数");
        }
        // Gate：页大小非法
        if (pageSize == null || pageSize < 1) {
            throw new BusinessException(
                OutpatientLogReportConstants.EX_RPT_OPL_102,
                "请选择有效的分页参数");
        }
        // Gate：页大小触顶拒绝（防超大页拖垮查询）
        if (pageSize > OutpatientLogReportConstants.MAX_PAGE_SIZE) {
            throw new BusinessException(
                OutpatientLogReportConstants.EX_RPT_OPL_102,
                "请选择有效的分页参数");
        }
    }

    /**
     * 门诊挂号科室 OptionDto（IF-01 科室下拉）。
     *
     * @return 科室选项；无主数据时为空列表
     */
    private List<OptionDto> buildOrganizationOptions() {
        List<OptionDto> options = new ArrayList<>();
        List<Organization> organizations =
            this.organizationQueryService.listOrganizationsForOutpatientRegistration();
        // 无科室主数据：返回空下拉，前端仍可开页
        if (organizations == null) {
            return options;
        }
        // 逐条装配 value=id、label=名称
        for (Organization organization : organizations) {
            // 跳过无主键脏行
            if (organization == null || organization.getId() == null) {
                continue;
            }
            OptionDto option = new OptionDto();
            option.setValue(String.valueOf(organization.getId()));
            // 名称为空时仅回填 value，避免 NPE
            if (organization.getName() != null) {
                option.setLabel(organization.getName().trim());
            }
            options.add(option);
        }
        return options;
    }

    /**
     * 全院医生岗 OptionDto（orgId=null 不按科室收窄；前端可再按科级联）。
     *
     * @return 医生选项
     */
    private List<OptionDto> buildPractitionerOptions() {
        List<OptionDto> options = new ArrayList<>();
        List<Practitioner> doctors = this.practitionerRoleScopeLoader.listActivePractitionersForPlatformRole(
            PlatformRoleCodeConstants.ROLE_DOCTOR,
            null);
        // 无医生岗：空下拉
        if (doctors == null) {
            return options;
        }
        for (Practitioner doctor : doctors) {
            // 跳过无主键脏行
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
}
