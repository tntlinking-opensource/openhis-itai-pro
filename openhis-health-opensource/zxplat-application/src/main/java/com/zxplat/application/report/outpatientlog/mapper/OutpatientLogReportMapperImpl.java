/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.outpatientlog.mapper;

import com.zxplat.application.report.outpatientlog.dto.OutpatientLogReportRowDto;
import com.zxplat.application.report.outpatientlog.request.ExportOutpatientLogReportRequest;
import com.zxplat.application.report.outpatientlog.request.PageOutpatientLogReportRequest;
import com.zxplat.application.report.outpatientlog.response.ExportOutpatientLogReportResponse;
import com.zxplat.application.report.outpatientlog.response.LoadOutpatientLogReportPageInitResponse;
import com.zxplat.application.report.outpatientlog.response.PageOutpatientLogReportResponse;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.domain.administration.encounter.queries.OutpatientLogReportPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientLogReportLineQueryModel;
import com.zxplat.domain.share.constants.EncounterConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.OutpatientLogReportConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 门诊日志报表 Mapper 实现（AS-RPT-016；仅字段搬运）。
 */
@Component
public class OutpatientLogReportMapperImpl implements OutpatientLogReportMapper {

    /**
     * 明细分页请求 → 领域分页 Query（不含医生筛 resolvedEncounterIds）。
     *
     * @param request 分页请求；调用方保证非空
     * @return 领域 Query
     */
    @Override
    public OutpatientLogReportPageQuery toPageQuery(PageOutpatientLogReportRequest request) {
        OutpatientLogReportPageQuery query = new OutpatientLogReportPageQuery();
        // 空请求：返回空壳，由 Gate 保证非空
        if (request == null) {
            return query;
        }
        query.setOrganizationId(request.getOrganizationId());
        query.setPatientNameKeyword(StringUtils.trimToNull(request.getPatientNameKeyword()));
        query.setIdCardLike(StringUtils.trimToNull(request.getIdCardLike()));
        query.setFirstEnum(StringUtils.trimToNull(request.getFirstEnum()));
        query.setPageNo(request.getPageNo());
        query.setPageSize(request.getPageSize());
        return query;
    }

    /**
     * 导出请求 → 领域 Query（不含分页；scope 由 Support 写入）。
     *
     * @param request 导出请求；调用方保证非空
     * @return 领域 Query
     */
    @Override
    public OutpatientLogReportPageQuery toExportQuery(ExportOutpatientLogReportRequest request) {
        OutpatientLogReportPageQuery query = new OutpatientLogReportPageQuery();
        // 空请求：返回空壳
        if (request == null) {
            return query;
        }
        query.setOrganizationId(request.getOrganizationId());
        query.setPatientNameKeyword(StringUtils.trimToNull(request.getPatientNameKeyword()));
        query.setIdCardLike(StringUtils.trimToNull(request.getIdCardLike()));
        query.setFirstEnum(StringUtils.trimToNull(request.getFirstEnum()));
        return query;
    }

    /**
     * 领域明细行 → 展示行骨架（Encounter 侧字段；患者/险种/主诊等由 Enricher 补全）。
     *
     * @param model 领域投影行；可空
     * @return 展示行；model 空时返回 null
     */
    @Override
    public OutpatientLogReportRowDto toRowDto(OutpatientLogReportLineQueryModel model) {
        // 空投影：无法装配
        if (model == null) {
            return null;
        }
        OutpatientLogReportRowDto row = new OutpatientLogReportRowDto();
        // 雪花 ID 出参统一 String，避免前端 Number 精度丢失
        if (model.getEncounterId() != null) {
            row.setEncounterId(String.valueOf(model.getEncounterId()));
        }
        // 业务日 → yyyy-MM-dd；无时刻则空
        String visitDateText = null;
        if (model.getVisitTime() != null) {
            visitDateText = model.getVisitTime().format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER);
            row.setVisitDate(visitDateText);
        }
        // 发病日期空：回落就诊日（与医生站国基「空则当天」展示口径一致；只读不写库）
        String onsetText = StringUtils.trimToNull(model.getOnsetText());
        if (onsetText == null) {
            onsetText = visitDateText;
        }
        row.setOnsetText(onsetText);
        row.setFirstEnumText(this.resolveFirstEnumText(model.getFirstEnum()));
        row.setTreatmentMethod(StringUtils.trimToNull(model.getTreatmentMethod()));
        row.setHealthGuidance(StringUtils.trimToNull(model.getHealthGuidance()));
        // 主诊描述作回落；目录名由 Enricher 优先覆盖
        row.setPreliminaryDiagnosis(StringUtils.trimToNull(model.getPrimaryDiagnosisDescription()));
        return row;
    }

    /**
     * 页初始化主数据 → 响应。
     *
     * @param defaultDateFrom     默认日起
     * @param defaultDateTo       默认日止
     * @param defaultPageSize     默认页大小
     * @param organizationOptions 科室下拉
     * @param practitionerOptions 医生下拉
     * @return 初始化响应
     */
    @Override
    public LoadOutpatientLogReportPageInitResponse toLoadPageInitResponse(
        String defaultDateFrom,
        String defaultDateTo,
        int defaultPageSize,
        List<OptionDto> organizationOptions,
        List<OptionDto> practitionerOptions) {
        LoadOutpatientLogReportPageInitResponse response = new LoadOutpatientLogReportPageInitResponse();
        response.setDefaultDateFrom(defaultDateFrom);
        response.setDefaultDateTo(defaultDateTo);
        response.setDefaultPageSize(defaultPageSize);
        // 下拉空则落空列表，避免前端 NPE
        if (organizationOptions == null) {
            response.setOrganizationOptions(new ArrayList<>());
        } else {
            response.setOrganizationOptions(organizationOptions);
        }
        if (practitionerOptions == null) {
            response.setPractitionerOptions(new ArrayList<>());
        } else {
            response.setPractitionerOptions(practitionerOptions);
        }
        return response;
    }

    /**
     * 明细展示行 + Spring Page → 分页响应（分页元数据走 {@link PagedResultBuilder}）。
     *
     * @param rows 当前页展示行
     * @param page 领域分页壳
     * @return 分页响应
     */
    @Override
    public PageOutpatientLogReportResponse toPageResponse(
        List<OutpatientLogReportRowDto> rows,
        Page<?> page) {
        return PagedResultBuilder.build(new PageOutpatientLogReportResponse(), rows, page);
    }

    /**
     * 导出元数据 → 响应。
     *
     * @param fileName    文件名
     * @param body        字节
     * @param rowCount    行数
     * @param truncated   是否截断
     * @param contentType MIME
     * @return 导出响应
     */
    @Override
    public ExportOutpatientLogReportResponse toExportResponse(
        String fileName,
        byte[] body,
        int rowCount,
        boolean truncated,
        String contentType) {
        ExportOutpatientLogReportResponse response = new ExportOutpatientLogReportResponse();
        response.setFileName(fileName);
        response.setContent(body);
        response.setRowCount(rowCount);
        response.setTruncated(truncated);
        response.setContentType(contentType);
        return response;
    }

    /**
     * 初复诊码 → 展示文案；空按初诊展示（与医生站空值默认口径一致；报表只读不写库）。
     *
     * @param firstEnum 初复诊存储码
     * @return 初诊/复诊；未知码回落初诊
     */
    private String resolveFirstEnumText(String firstEnum) {
        String code = StringUtils.trimToNull(firstEnum);
        // 复诊
        if (EncounterConstants.FIRST_ENUM_FOLLOW_UP.equals(code)) {
            return OutpatientLogReportConstants.FIRST_ENUM_TEXT_FOLLOW_UP;
        }
        // 初诊码、未落库、未知码：统一展示初诊（禁止写库）
        return OutpatientLogReportConstants.FIRST_ENUM_TEXT_FIRST_VISIT;
    }
}
