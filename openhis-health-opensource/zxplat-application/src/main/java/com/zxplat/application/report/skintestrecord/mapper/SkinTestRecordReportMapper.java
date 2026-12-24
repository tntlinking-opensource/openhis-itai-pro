/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.skintestrecord.mapper;

import com.zxplat.application.report.skintestrecord.dto.SkinTestRecordReportRowDto;
import com.zxplat.application.report.skintestrecord.request.ExportSkinTestRecordReportRequest;
import com.zxplat.application.report.skintestrecord.request.PageSkinTestRecordReportRequest;
import com.zxplat.application.report.skintestrecord.response.ExportSkinTestRecordReportResponse;
import com.zxplat.application.report.skintestrecord.response.LoadSkinTestRecordReportPageInitResponse;
import com.zxplat.application.report.skintestrecord.response.PageSkinTestRecordReportResponse;
import com.zxplat.domain.clinical.allergyintolerance.queries.SkinTestRecordReportPageQuery;
import com.zxplat.framework.core.application.dto.OptionDto;
import org.springframework.data.domain.Page;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 皮试记录报表 Request/Response 与领域 Query 映射（AS-RPT-017）。
 *
 * <p>禁止承载关键字 scope 预解析与 enrich 业务判断。</p>
 */
public interface SkinTestRecordReportMapper {

    /**
     * 明细分页请求 → 领域分页 Query（scope 由 Support 写入）。
     *
     * @param request 分页请求；调用方保证非空
     * @return 领域 Query
     */
    SkinTestRecordReportPageQuery toPageQuery(PageSkinTestRecordReportRequest request);

    /**
     * 导出请求 → 领域 Query（不含分页；scope 由 Support 写入）。
     *
     * @param request 导出请求；调用方保证非空
     * @return 领域 Query
     */
    SkinTestRecordReportPageQuery toExportQuery(ExportSkinTestRecordReportRequest request);

    /**
     * 页初始化主数据 → 响应。
     *
     * @param defaultDateFrom 默认月起
     * @param defaultDateTo 默认月止
     * @param defaultPageSize 默认页大小
     * @param encounterScopeOptions 门诊住院选项
     * @param clinicalStatusOptions 阴阳性选项
     * @return 初始化响应
     */
    LoadSkinTestRecordReportPageInitResponse toPageInitResponse(
        LocalDateTime defaultDateFrom,
        LocalDateTime defaultDateTo,
        Integer defaultPageSize,
        List<OptionDto> encounterScopeOptions,
        List<OptionDto> clinicalStatusOptions);

    /**
     * 展示行 + Spring Page → 分页响应。
     *
     * @param rows 当前页展示行
     * @param page 领域分页壳
     * @return 分页响应
     */
    PageSkinTestRecordReportResponse toPageResponse(
        List<SkinTestRecordReportRowDto> rows,
        Page<?> page);

    /**
     * 导出二进制 → 导出响应。
     *
     * @param fileName 文件名
     * @param body 字节
     * @param rowCount 行数
     * @param truncated 是否截断
     * @param contentType MIME
     * @return 导出响应
     */
    ExportSkinTestRecordReportResponse toExportResponse(
        String fileName,
        byte[] body,
        int rowCount,
        boolean truncated,
        String contentType);
}
