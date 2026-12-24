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
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.domain.clinical.allergyintolerance.queries.SkinTestRecordReportPageQuery;
import com.zxplat.domain.share.constants.SkinTestRecordReportConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 皮试记录报表 Mapper 实现（AS-RPT-017；仅字段搬运）。
 */
@Component
public class SkinTestRecordReportMapperImpl implements SkinTestRecordReportMapper {

    /**
     * 明细分页请求 → 领域分页 Query（scope 由 Support 写入）。
     *
     * @param request 分页请求；调用方保证非空
     * @return 领域 Query
     */
    @Override
    public SkinTestRecordReportPageQuery toPageQuery(PageSkinTestRecordReportRequest request) {
        SkinTestRecordReportPageQuery query = new SkinTestRecordReportPageQuery();
        // 空请求：返回空壳，由 Gate 保证非空
        if (request == null) {
            return query;
        }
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
    public SkinTestRecordReportPageQuery toExportQuery(ExportSkinTestRecordReportRequest request) {
        // 导出与分页共用 Query 类型；分页字段由 AppService 循环写入
        return new SkinTestRecordReportPageQuery();
    }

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
    @Override
    public LoadSkinTestRecordReportPageInitResponse toPageInitResponse(
        LocalDateTime defaultDateFrom,
        LocalDateTime defaultDateTo,
        Integer defaultPageSize,
        List<OptionDto> encounterScopeOptions,
        List<OptionDto> clinicalStatusOptions) {
        LoadSkinTestRecordReportPageInitResponse response = new LoadSkinTestRecordReportPageInitResponse();
        response.setDefaultDateFrom(defaultDateFrom);
        response.setDefaultDateTo(defaultDateTo);
        response.setDefaultPageSize(defaultPageSize);
        response.setDefaultEncounterScope(SkinTestRecordReportConstants.ENCOUNTER_SCOPE_ALL);
        response.setDefaultClinicalStatusCode(SkinTestRecordReportConstants.CLINICAL_STATUS_ALL);
        // 下拉空则落空列表，避免前端 NPE
        if (encounterScopeOptions == null) {
            response.setEncounterScopeOptions(new ArrayList<>());
        } else {
            response.setEncounterScopeOptions(encounterScopeOptions);
        }
        if (clinicalStatusOptions == null) {
            response.setClinicalStatusOptions(new ArrayList<>());
        } else {
            response.setClinicalStatusOptions(clinicalStatusOptions);
        }
        return response;
    }

    /**
     * 展示行 + Spring Page → 分页响应。
     *
     * @param rows 当前页展示行
     * @param page 领域分页壳
     * @return 分页响应
     */
    @Override
    public PageSkinTestRecordReportResponse toPageResponse(
        List<SkinTestRecordReportRowDto> rows,
        Page<?> page) {
        return PagedResultBuilder.build(new PageSkinTestRecordReportResponse(), rows, page);
    }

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
    @Override
    public ExportSkinTestRecordReportResponse toExportResponse(
        String fileName,
        byte[] body,
        int rowCount,
        boolean truncated,
        String contentType) {
        ExportSkinTestRecordReportResponse response = new ExportSkinTestRecordReportResponse();
        response.setFileName(fileName);
        response.setBody(body);
        response.setRowCount(rowCount);
        response.setTruncated(truncated);
        response.setContentType(contentType);
        return response;
    }
}
