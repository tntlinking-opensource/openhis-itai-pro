/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.feedetail.outpatient.mapper;

import com.zxplat.application.outpatient.financial.feedetail.request.ExportOutpatientFeeDetailRequest;
import com.zxplat.application.outpatient.financial.feedetail.request.PageOutpatientFeeDetailRequest;
import com.zxplat.application.outpatient.financial.feedetail.response.ExportOutpatientFeeDetailResponse;
import com.zxplat.application.outpatient.financial.feedetail.response.LoadOutpatientFeeDetailPageInitResponse;
import com.zxplat.application.outpatient.financial.feedetail.response.PageOutpatientFeeDetailResponse;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryFooterDto;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryRowDto;
import com.zxplat.application.report.feedetail.outpatient.request.ExportOutpatientFeeDetailReportRequest;
import com.zxplat.application.report.feedetail.outpatient.request.PageOutpatientFeeDetailReportRequest;
import com.zxplat.application.report.feedetail.outpatient.request.SummarizeOutpatientFeeDetailReportRequest;
import com.zxplat.application.report.feedetail.outpatient.response.ExportOutpatientFeeDetailReportResponse;
import com.zxplat.application.report.feedetail.outpatient.response.LoadOutpatientFeeDetailReportPageInitResponse;
import com.zxplat.application.report.feedetail.outpatient.response.PageOutpatientFeeDetailReportResponse;
import com.zxplat.application.report.feedetail.outpatient.response.SummarizeOutpatientFeeDetailReportResponse;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailPageQuery;
import com.zxplat.domain.share.constants.OutpatientFeeDetailConstants;
import com.zxplat.domain.share.constants.OutpatientFeeDetailReportConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.application.shared.report.ReportDateTimeWindowSupport;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * {@link OutpatientFeeDetailReportMapper} 实现（AS-RPT-008）。
 */
@Component
@RequiredArgsConstructor
public class OutpatientFeeDetailReportMapperImpl implements OutpatientFeeDetailReportMapper {

    /**
     * 前身初始化响应 → 报表初始化响应（补呈现模式与汇总维度）。
     *
     * @param source                  前身 init 响应
     * @param presentationModeOptions 汇总/明细 Tab
     * @param defaultActiveTab        默认激活 Tab
     * @param summaryDimensionOptions 汇总维度下拉
     * @return 报表 init 响应；source 为 null 时返回 null
     */
    @Override
    public LoadOutpatientFeeDetailReportPageInitResponse toLoadPageInitResponse(
        LoadOutpatientFeeDetailPageInitResponse source,
        List<OptionDto> presentationModeOptions,
        String defaultActiveTab,
        List<OptionDto> summaryDimensionOptions) {
        // 前身 init 失败返回 null 时透传，避免空壳下拉
        if (source == null) {
            return null;
        }
        LoadOutpatientFeeDetailReportPageInitResponse response = new LoadOutpatientFeeDetailReportPageInitResponse();
        // 前身默认多为 yyyy-MM-dd；报表筛改为时刻窗，日仅文案扩成 00:00:00～23:59:59
        if (StringUtils.isNotEmpty(source.getDefaultDateFrom())) {
            response.setDefaultDateFrom(
                ReportDateTimeWindowSupport.parseInclusiveStart(source.getDefaultDateFrom())
                    .format(GeneralSharedConstants.DATE_TIME_FORMATTER));
        } else {
            response.setDefaultDateFrom(source.getDefaultDateFrom());
        }
        if (StringUtils.isNotEmpty(source.getDefaultDateTo())) {
            response.setDefaultDateTo(
                ReportDateTimeWindowSupport.parseInclusiveEnd(source.getDefaultDateTo())
                    .format(GeneralSharedConstants.DATE_TIME_FORMATTER));
        } else {
            response.setDefaultDateTo(source.getDefaultDateTo());
        }
        response.setDefaultPageSize(source.getDefaultPageSize());
        response.setTradeDirectionOptions(source.getTradeDirectionOptions());
        response.setFeeCategoryOptions(source.getFeeCategoryOptions());
        response.setMedicationSubCategoryOptions(source.getMedicationSubCategoryOptions());
        response.setActivitySubCategoryOptions(source.getActivitySubCategoryOptions());
        response.setDeviceSubCategoryOptions(source.getDeviceSubCategoryOptions());
        response.setRegistrationDepartmentOptions(source.getRegistrationDepartmentOptions());
        response.setCashierOptions(source.getCashierOptions());
        response.setPresentationModeOptions(presentationModeOptions);
        response.setDefaultActiveTab(defaultActiveTab);
        response.setFeeNatureOptions(source.getFeeNatureOptions());
        response.setSummaryDimensionOptions(summaryDimensionOptions);
        return response;
    }

    /**
     * 汇总请求 → 领域 Query（强制 tradeDirection=ALL）。
     *
     * @param request 汇总请求
     * @return 领域查询；request 为 null 时返回 null
     */
    @Override
    public OutpatientFeeDetailPageQuery toSummarizeQuery(SummarizeOutpatientFeeDetailReportRequest request) {
        if (request == null) {
            return null;
        }
        OutpatientFeeDetailPageQuery query = new OutpatientFeeDetailPageQuery();
        query.setPageNo(1);
        query.setPageSize(OutpatientFeeDetailReportConstants.DEFAULT_PAGE_SIZE);
        if (StringUtils.isNotEmpty(request.getDateFrom())) {
            query.setBillDateFrom(ReportDateTimeWindowSupport.parseInclusiveStart(request.getDateFrom()));
        }
        if (StringUtils.isNotEmpty(request.getDateTo())) {
            query.setBillDateTo(ReportDateTimeWindowSupport.parseInclusiveEnd(request.getDateTo()));
        }
        query.setRegistrationDepartmentId(request.getRegistrationDepartmentId());
        query.setRequestingOrgId(request.getRequestingOrgId());
        query.setRequestingOrgIds(request.getRequestingOrgIds());
        query.setFeeCategoryCodes(request.getFeeCategoryCodes());
        query.setSubCategoryCodes(request.getSubCategoryCodes());
        query.setPatientKeyword(trimToNull(request.getPatientKeyword()));
        query.setProductNameKeyword(trimToNull(request.getProductNameKeyword()));
        query.setProductCodeKeyword(trimToNull(request.getProductCodeKeyword()));
        query.setCashierId(request.getCashierId());
        // BR-RPT-OFD-003：汇总强制净视角 ALL
        query.setTradeDirection(OutpatientFeeDetailConstants.TRADE_DIRECTION_ALL);
        query.setFeeNatureContractNo(trimToNull(request.getFeeNatureContractNo()));
        return query;
    }

    /**
     * 汇总行 + 页脚 → 汇总响应。
     *
     * @param rows   汇总行
     * @param footer 页脚
     * @return 汇总响应
     */
    @Override
    public SummarizeOutpatientFeeDetailReportResponse toSummarizeResponse(
        List<FeeDetailReportSummaryRowDto> rows,
        FeeDetailReportSummaryFooterDto footer) {
        SummarizeOutpatientFeeDetailReportResponse response = new SummarizeOutpatientFeeDetailReportResponse();
        if (rows == null) {
            response.setRows(List.of());
        } else {
            response.setRows(rows);
        }
        response.setFooter(footer);
        return response;
    }

    /**
     * 报表明细分页请求 → 前身明细分页请求。
     *
     * @param request 报表分页请求
     * @return 前身分页请求；request 为 null 时返回 null
     */
    @Override
    public PageOutpatientFeeDetailRequest toPageOutpatientFeeDetailRequest(
        PageOutpatientFeeDetailReportRequest request) {
        if (request == null) {
            return null;
        }
        PageOutpatientFeeDetailRequest target = new PageOutpatientFeeDetailRequest();
        target.setPageNo(request.getPageNo());
        target.setPageSize(request.getPageSize());
        target.setDateFrom(request.getDateFrom());
        target.setDateTo(request.getDateTo());
        target.setRegistrationDepartmentId(request.getRegistrationDepartmentId());
        target.setRequestingOrgId(request.getRequestingOrgId());
        target.setRequestingOrgIds(request.getRequestingOrgIds());
        target.setFeeCategoryCodes(request.getFeeCategoryCodes());
        target.setSubCategoryCodes(request.getSubCategoryCodes());
        target.setPatientKeyword(request.getPatientKeyword());
        target.setProductNameKeyword(request.getProductNameKeyword());
        target.setProductCodeKeyword(request.getProductCodeKeyword());
        target.setCashierId(request.getCashierId());
        target.setTradeDirection(request.getTradeDirection());
        target.setFeeNatureContractNo(request.getFeeNatureContractNo());
        return target;
    }

    /**
     * 前身明细分页响应 → 报表明细分页响应。
     *
     * @param source 前身分页响应
     * @return 报表分页响应；source 为 null 时返回 null
     */
    @Override
    public PageOutpatientFeeDetailReportResponse toPageReportResponse(PageOutpatientFeeDetailResponse source) {
        if (source == null) {
            return null;
        }
        PageOutpatientFeeDetailReportResponse response = new PageOutpatientFeeDetailReportResponse();
        response.setContent(source.getContent());
        response.setTotalCount(source.getTotalCount());
        response.setPageNo(source.getPageNo());
        response.setPageSize(source.getPageSize());
        response.setSummary(source.getSummary());
        return response;
    }

    /**
     * 报表导出请求 → 前身明细导出请求。
     *
     * @param request 报表导出请求
     * @return 前身导出请求；request 为 null 时返回 null
     */
    @Override
    public ExportOutpatientFeeDetailRequest toExportOutpatientFeeDetailRequest(
        ExportOutpatientFeeDetailReportRequest request) {
        if (request == null) {
            return null;
        }
        ExportOutpatientFeeDetailRequest target = new ExportOutpatientFeeDetailRequest();
        target.setDateFrom(request.getDateFrom());
        target.setDateTo(request.getDateTo());
        target.setRegistrationDepartmentId(request.getRegistrationDepartmentId());
        target.setRequestingOrgId(request.getRequestingOrgId());
        target.setRequestingOrgIds(request.getRequestingOrgIds());
        target.setFeeCategoryCodes(request.getFeeCategoryCodes());
        target.setSubCategoryCodes(request.getSubCategoryCodes());
        target.setPatientKeyword(request.getPatientKeyword());
        target.setProductNameKeyword(request.getProductNameKeyword());
        target.setProductCodeKeyword(request.getProductCodeKeyword());
        target.setCashierId(request.getCashierId());
        target.setTradeDirection(request.getTradeDirection());
        target.setFeeNatureContractNo(request.getFeeNatureContractNo());
        // 透传前端自选列，明细委托前身导出时裁剪列头
        target.setExportColumns(request.getExportColumns());
        return target;
    }

    /**
     * 前身导出响应 → 报表导出响应。
     *
     * @param source 前身导出响应
     * @return 报表导出响应；source 为 null 时返回 null
     */
    @Override
    public ExportOutpatientFeeDetailReportResponse toExportReportResponse(ExportOutpatientFeeDetailResponse source) {
        if (source == null) {
            return null;
        }
        ExportOutpatientFeeDetailReportResponse response = new ExportOutpatientFeeDetailReportResponse();
        response.setFileName(source.getFileName());
        response.setContentType(source.getContentType());
        response.setBody(source.getBody());
        response.setRowCount(source.getRowCount());
        response.setTruncated(source.getTruncated());
        return response;
    }

    /**
     * 汇总导出 xlsx → 导出响应。
     *
     * @param body      xlsx 字节
     * @param rowCount  行数
     * @param truncated 是否截断
     * @return 导出响应
     */
    @Override
    public ExportOutpatientFeeDetailReportResponse toSummaryExportResponse(
        byte[] body,
        int rowCount,
        boolean truncated) {
        ExportOutpatientFeeDetailReportResponse response = new ExportOutpatientFeeDetailReportResponse();
        String timestamp = LocalDateTime.now().format(GeneralSharedConstants.EXPORT_FILE_TIMESTAMP_FORMATTER);
        response.setFileName("门诊费用类型汇总_" + timestamp + ".xlsx");
        response.setContentType(OutpatientFeeDetailReportConstants.EXPORT_CONTENT_TYPE);
        response.setBody(body);
        response.setRowCount(rowCount);
        response.setTruncated(truncated);
        return response;
    }
}
