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
import com.zxplat.domain.financial.paymentreconciliation.queries.SettlementRecordLedgerPageQuery;
import com.zxplat.framework.core.application.dto.OptionDto;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * 门住结算记录报表 Request/Response 映射（AS-RPT-018）。
 */
public interface SettlementRecordReportMapper {

    /**
     * 分页请求 → 领域 Query（关键字 scope 由 Support 写入）。
     *
     * @param request 分页请求
     * @return 领域 Query
     */
    SettlementRecordLedgerPageQuery toPageQuery(PageSettlementRecordReportRequest request);

    /**
     * 导出请求 → 领域 Query 空壳（分页字段由 AppService 循环写入）。
     *
     * @param request 导出请求
     * @return 领域 Query
     */
    SettlementRecordLedgerPageQuery toExportQuery(ExportSettlementRecordReportRequest request);

    /**
     * 页初始化 → 响应。
     *
     * @param reportScope 报表范围
     * @param defaultPageSize 默认页大小
     * @param organizationOptions 科室选项
     * @param practitionerOptions 医生选项
     * @param contractCategoryOptions 费用性质选项
     * @param insutypeGroupOptions 人员类别选项
     * @return 初始化响应
     */
    LoadSettlementRecordReportPageInitResponse toPageInitResponse(
        String reportScope,
        Integer defaultPageSize,
        List<OptionDto> organizationOptions,
        List<OptionDto> practitionerOptions,
        List<OptionDto> contractCategoryOptions,
        List<OptionDto> insutypeGroupOptions);

    /**
     * 展示行 + 页脚 + Spring Page → 分页响应。
     *
     * @param rows 当前页行（含小计）
     * @param footer 页脚合计
     * @param page 领域分页壳
     * @return 分页响应
     */
    PageSettlementRecordReportResponse toPageResponse(
        List<SettlementRecordReportRowDto> rows,
        SettlementRecordReportAmountBlockDto footer,
        Page<?> page);

    /**
     * 空页响应（关键字无命中等）。
     *
     * @param pageNo 页码
     * @param pageSize 页大小
     * @param zeroFooter 全 0 页脚（由 AmountAssembler 提供，禁止空 DTO）
     * @return 空分页响应
     */
    PageSettlementRecordReportResponse toEmptyPageResponse(
        Integer pageNo,
        Integer pageSize,
        SettlementRecordReportAmountBlockDto zeroFooter);

    /**
     * 导出二进制 → 响应。
     *
     * @param fileName 文件名
     * @param body 字节
     * @param rowCount 行数
     * @param truncated 是否截断
     * @param contentType MIME
     * @return 导出响应
     */
    ExportSettlementRecordReportResponse toExportResponse(
        String fileName,
        byte[] body,
        int rowCount,
        boolean truncated,
        String contentType);
}
