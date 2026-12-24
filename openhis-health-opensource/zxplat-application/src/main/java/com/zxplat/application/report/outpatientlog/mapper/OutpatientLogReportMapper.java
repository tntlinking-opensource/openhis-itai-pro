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
import com.zxplat.domain.administration.encounter.queries.OutpatientLogReportPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientLogReportLineQueryModel;
import com.zxplat.framework.core.application.dto.OptionDto;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * 门诊日志报表 Request/Response 映射（AS-RPT-016）。
 *
 * <p>禁止承载医生筛 scope、患者/险种/主诊 enrich 等业务判断。</p>
 */
public interface OutpatientLogReportMapper {

    /**
     * 明细分页请求 → 领域分页 Query（不含医生筛 resolvedEncounterIds）。
     *
     * @param request 分页请求；调用方保证非空
     * @return 领域 Query
     */
    OutpatientLogReportPageQuery toPageQuery(PageOutpatientLogReportRequest request);

    /**
     * 导出请求 → 领域 Query（不含分页；scope 由 Support 写入）。
     *
     * @param request 导出请求；调用方保证非空
     * @return 领域 Query
     */
    OutpatientLogReportPageQuery toExportQuery(ExportOutpatientLogReportRequest request);

    /**
     * 领域明细行 → 展示行骨架（仅 Encounter 侧已有字段；跨聚合 enrich 由 Enricher 补全）。
     *
     * @param model 领域投影行；可空
     * @return 展示行；model 空时返回 null
     */
    OutpatientLogReportRowDto toRowDto(OutpatientLogReportLineQueryModel model);

    /**
     * 页初始化主数据 → 响应。
     *
     * @param defaultDateFrom      默认日起
     * @param defaultDateTo        默认日止
     * @param defaultPageSize      默认页大小
     * @param organizationOptions  科室下拉
     * @param practitionerOptions  医生下拉
     * @return 初始化响应
     */
    LoadOutpatientLogReportPageInitResponse toLoadPageInitResponse(
        String defaultDateFrom,
        String defaultDateTo,
        int defaultPageSize,
        List<OptionDto> organizationOptions,
        List<OptionDto> practitionerOptions);

    /**
     * 明细展示行 + Spring Page → 分页响应。
     *
     * @param rows 当前页展示行
     * @param page 领域分页壳
     * @return 分页响应
     */
    PageOutpatientLogReportResponse toPageResponse(
        List<OutpatientLogReportRowDto> rows,
        Page<?> page);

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
    ExportOutpatientLogReportResponse toExportResponse(
        String fileName,
        byte[] body,
        int rowCount,
        boolean truncated,
        String contentType);
}
