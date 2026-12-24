/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.workbenchops.mapper;

import com.zxplat.application.report.feedetail.dto.FeeDetailDailySettlementBucketDto;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryRowDto;
import com.zxplat.application.report.workbenchops.dto.WorkbenchOpsCompositionSliceDto;
import com.zxplat.application.report.workbenchops.dto.WorkbenchOpsTrendPointDto;
import com.zxplat.application.report.workbenchops.response.LoadWorkbenchOpsOverviewResponse;

import java.time.LocalDate;
import java.util.List;

/**
 * 工作台经营概览 Mapper（AS-RPT-020）。
 */
public interface WorkbenchOpsOverviewMapper {

    /**
     * 装配概览响应（摘要 + 趋势 + 构成）。
     *
     * @param encounterScope 就诊范围
     * @param dateFrom       趋势窗起日
     * @param dateTo         趋势窗止日
     * @param dailyBuckets   按日结算桶
     * @param compositionRows 今日费用大类汇总行
     * @return 概览响应
     */
    LoadWorkbenchOpsOverviewResponse toOverviewResponse(
        String encounterScope,
        LocalDate dateFrom,
        LocalDate dateTo,
        List<FeeDetailDailySettlementBucketDto> dailyBuckets,
        List<FeeDetailReportSummaryRowDto> compositionRows);

    /**
     * 日桶 → 人次趋势点。
     *
     * @param bucket 日桶
     * @return 趋势点
     */
    WorkbenchOpsTrendPointDto toVolumeTrendPoint(FeeDetailDailySettlementBucketDto bucket);

    /**
     * 日桶 → 收入趋势点。
     *
     * @param bucket 日桶
     * @return 趋势点
     */
    WorkbenchOpsTrendPointDto toIncomeTrendPoint(FeeDetailDailySettlementBucketDto bucket);

    /**
     * 费用大类汇总行 → 构成切片。
     *
     * @param row 汇总行
     * @return 构成切片
     */
    WorkbenchOpsCompositionSliceDto toCompositionSlice(FeeDetailReportSummaryRowDto row);
}
