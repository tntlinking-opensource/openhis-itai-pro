/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.mapper;

import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportAmountBlockDto;
import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportRowDto;
import com.zxplat.application.report.settlementrecord.request.ExportSettlementRecordReportRequest;
import com.zxplat.application.report.settlementrecord.request.PageSettlementRecordReportRequest;
import com.zxplat.application.report.settlementrecord.response.ExportSettlementRecordReportResponse;
import com.zxplat.application.report.settlementrecord.response.LoadSettlementRecordReportPageInitResponse;
import com.zxplat.application.report.settlementrecord.response.PageSettlementRecordReportResponse;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.domain.financial.paymentreconciliation.queries.SettlementRecordLedgerPageQuery;
import com.zxplat.domain.share.constants.SettlementRecordReportConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 门住结算记录报表 Mapper 实现（AS-RPT-018；仅字段搬运）。
 */
@Component
public class SettlementRecordReportMapperImpl implements SettlementRecordReportMapper {

    /**
     * 分页请求 → 领域 Query。
     *
     * @param request 分页请求；调用方保证非空
     * @return 领域 Query
     */
    @Override
    public SettlementRecordLedgerPageQuery toPageQuery(PageSettlementRecordReportRequest request) {
        SettlementRecordLedgerPageQuery query = new SettlementRecordLedgerPageQuery();
        // 空请求：返回空壳
        if (request == null) {
            return query;
        }
        query.setPageNo(request.getPageNo());
        query.setPageSize(request.getPageSize());
        query.setDateFrom(request.getDateFrom());
        query.setDateTo(request.getDateTo());
        query.setReportScope(request.getReportScope());
        query.setOrganizationIds(request.getOrganizationIds());
        query.setPractitionerId(request.getPractitionerId());
        return query;
    }

    /**
     * 导出请求 → 领域 Query。
     *
     * @param request 导出请求
     * @return 领域 Query
     */
    @Override
    public SettlementRecordLedgerPageQuery toExportQuery(ExportSettlementRecordReportRequest request) {
        SettlementRecordLedgerPageQuery query = new SettlementRecordLedgerPageQuery();
        // 空请求：返回空壳
        if (request == null) {
            return query;
        }
        query.setDateFrom(request.getDateFrom());
        query.setDateTo(request.getDateTo());
        query.setReportScope(request.getReportScope());
        query.setOrganizationIds(request.getOrganizationIds());
        query.setPractitionerId(request.getPractitionerId());
        return query;
    }

    /**
     * 页初始化主数据 → 响应。
     *
     * @param reportScope 报表范围
     * @param defaultPageSize 默认页大小
     * @param organizationOptions 科室选项
     * @param practitionerOptions 医生选项
     * @param contractCategoryOptions 费用性质选项
     * @param insutypeGroupOptions 人员类别选项
     * @return 初始化响应
     */
    @Override
    public LoadSettlementRecordReportPageInitResponse toPageInitResponse(
        String reportScope,
        Integer defaultPageSize,
        List<OptionDto> organizationOptions,
        List<OptionDto> practitionerOptions,
        List<OptionDto> contractCategoryOptions,
        List<OptionDto> insutypeGroupOptions) {
        LoadSettlementRecordReportPageInitResponse response = new LoadSettlementRecordReportPageInitResponse();
        response.setReportScope(reportScope);
        response.setDefaultDateFrom(null);
        response.setDefaultDateTo(null);
        response.setDefaultPageSize(defaultPageSize);
        // 下拉空则落空列表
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
        if (contractCategoryOptions == null) {
            response.setContractCategoryOptions(new ArrayList<>());
        } else {
            response.setContractCategoryOptions(contractCategoryOptions);
        }
        if (insutypeGroupOptions == null) {
            response.setInsutypeGroupOptions(new ArrayList<>());
        } else {
            response.setInsutypeGroupOptions(insutypeGroupOptions);
        }
        return response;
    }

    /**
     * 展示行 + 页脚 + Page → 分页响应。
     *
     * @param rows 当前页行
     * @param footer 页脚
     * @param page Spring 分页
     * @return 分页响应
     */
    @Override
    public PageSettlementRecordReportResponse toPageResponse(
        List<SettlementRecordReportRowDto> rows,
        SettlementRecordReportAmountBlockDto footer,
        Page<?> page) {
        PageSettlementRecordReportResponse response =
            PagedResultBuilder.build(new PageSettlementRecordReportResponse(), rows, page);
        response.setFooter(footer);
        return response;
    }

    /**
     * 空页响应。
     *
     * @param pageNo 页码
     * @param pageSize 页大小
     * @param zeroFooter 全 0 页脚
     * @return 空响应
     */
    @Override
    public PageSettlementRecordReportResponse toEmptyPageResponse(
        Integer pageNo,
        Integer pageSize,
        SettlementRecordReportAmountBlockDto zeroFooter) {
        PageSettlementRecordReportResponse response = new PageSettlementRecordReportResponse();
        int safePageNo = 1;
        if (pageNo != null && pageNo >= 1) {
            safePageNo = pageNo;
        }
        int safePageSize = SettlementRecordReportConstants.DEFAULT_PAGE_SIZE;
        if (pageSize != null && pageSize >= 1) {
            safePageSize = pageSize;
        }
        response.setContent(Collections.emptyList());
        response.setTotalCount(0L);
        response.setPageNo(safePageNo);
        response.setPageSize(safePageSize);
        response.setFooter(zeroFooter);
        return response;
    }

    /**
     * 导出二进制 → 响应。
     *
     * @param fileName 文件名
     * @param body 字节
     * @param rowCount 行数
     * @param truncated 截断标记
     * @param contentType MIME
     * @return 导出响应
     */
    @Override
    public ExportSettlementRecordReportResponse toExportResponse(
        String fileName,
        byte[] body,
        int rowCount,
        boolean truncated,
        String contentType) {
        ExportSettlementRecordReportResponse response = new ExportSettlementRecordReportResponse();
        response.setFileName(fileName);
        response.setBody(body);
        response.setRowCount(rowCount);
        response.setTruncated(truncated);
        response.setContentType(contentType);
        return response;
    }
}
