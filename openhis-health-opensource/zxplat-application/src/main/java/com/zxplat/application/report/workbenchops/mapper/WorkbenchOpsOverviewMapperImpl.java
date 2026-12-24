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
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 工作台经营概览 Mapper 实现（AS-RPT-020）。
 *
 * <p>仅字段搬运与轴标签格式化；按日分桶与大类汇总在 Assembler / AppService。</p>
 */
@Component
public class WorkbenchOpsOverviewMapperImpl implements WorkbenchOpsOverviewMapper {

    /** 趋势轴标签：MM-dd。 */
    private static final DateTimeFormatter AXIS_LABEL_FORMATTER = DateTimeFormatter.ofPattern("MM-dd");

    /**
     * 装配概览响应：取止日为今日摘要；趋势与构成一并回填。
     *
     * @param encounterScope  就诊范围
     * @param dateFrom        趋势窗起日
     * @param dateTo          趋势窗止日
     * @param dailyBuckets    按日结算桶
     * @param compositionRows 今日费用大类汇总行
     * @return 概览响应
     */
    @Override
    public LoadWorkbenchOpsOverviewResponse toOverviewResponse(
        String encounterScope,
        LocalDate dateFrom,
        LocalDate dateTo,
        List<FeeDetailDailySettlementBucketDto> dailyBuckets,
        List<FeeDetailReportSummaryRowDto> compositionRows) {
        LoadWorkbenchOpsOverviewResponse response = new LoadWorkbenchOpsOverviewResponse();
        response.setEncounterScope(encounterScope);
        response.setDateFrom(dateFrom);
        response.setDateTo(dateTo);
        List<WorkbenchOpsTrendPointDto> volumeTrend = new ArrayList<>();
        List<WorkbenchOpsTrendPointDto> incomeTrend = new ArrayList<>();
        Integer todayVolume = 0;
        BigDecimal todayIncome = MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO);
        // Asm：逐日填趋势；止日桶同时作为今日摘要
        if (dailyBuckets != null) {
            for (FeeDetailDailySettlementBucketDto bucket : dailyBuckets) {
                // 空桶跳过，避免 NPE
                if (bucket == null) {
                    continue;
                }
                volumeTrend.add(this.toVolumeTrendPoint(bucket));
                incomeTrend.add(this.toIncomeTrendPoint(bucket));
                // 止日=今日摘要来源
                if (dateTo != null && dateTo.equals(bucket.getBizDate())) {
                    todayVolume = bucket.getSettlementPersonTimes();
                    // 人次空回落 0
                    if (todayVolume == null) {
                        todayVolume = 0;
                    }
                    todayIncome = MonetaryAmountSupport.nullToZero(bucket.getSaleAmountTotal());
                    todayIncome = MonetaryAmountSupport.scaleSettle(todayIncome);
                }
            }
        }
        response.setTodayVolume(todayVolume);
        response.setTodayIncome(todayIncome);
        response.setVolumeTrend(volumeTrend);
        response.setIncomeTrend(incomeTrend);
        List<WorkbenchOpsCompositionSliceDto> composition = new ArrayList<>();
        // Asm：费用大类行转构成切片；跳过全 0 行由上游已过滤
        if (compositionRows != null) {
            for (FeeDetailReportSummaryRowDto row : compositionRows) {
                // 空行跳过
                if (row == null) {
                    continue;
                }
                composition.add(this.toCompositionSlice(row));
            }
        }
        response.setComposition(composition);
        return response;
    }

    /**
     * 日桶 → 人次趋势点（值为结算人次）。
     *
     * @param bucket 日桶
     * @return 趋势点
     */
    @Override
    public WorkbenchOpsTrendPointDto toVolumeTrendPoint(FeeDetailDailySettlementBucketDto bucket) {
        WorkbenchOpsTrendPointDto point = new WorkbenchOpsTrendPointDto();
        // 无桶 → 空点
        if (bucket == null) {
            return point;
        }
        point.setBizDate(bucket.getBizDate());
        point.setLabel(this.formatAxisLabel(bucket.getBizDate()));
        Integer personTimes = bucket.getSettlementPersonTimes();
        // 人次空按 0
        if (personTimes == null) {
            personTimes = 0;
        }
        point.setValue(BigDecimal.valueOf(personTimes));
        return point;
    }

    /**
     * 日桶 → 收入趋势点（值为售价元）。
     *
     * @param bucket 日桶
     * @return 趋势点
     */
    @Override
    public WorkbenchOpsTrendPointDto toIncomeTrendPoint(FeeDetailDailySettlementBucketDto bucket) {
        WorkbenchOpsTrendPointDto point = new WorkbenchOpsTrendPointDto();
        // 无桶 → 空点
        if (bucket == null) {
            return point;
        }
        point.setBizDate(bucket.getBizDate());
        point.setLabel(this.formatAxisLabel(bucket.getBizDate()));
        BigDecimal sale = MonetaryAmountSupport.nullToZero(bucket.getSaleAmountTotal());
        point.setValue(MonetaryAmountSupport.scaleSettle(sale));
        return point;
    }

    /**
     * 费用大类汇总行 → 构成切片。
     *
     * @param row 汇总行
     * @return 构成切片
     */
    @Override
    public WorkbenchOpsCompositionSliceDto toCompositionSlice(FeeDetailReportSummaryRowDto row) {
        WorkbenchOpsCompositionSliceDto slice = new WorkbenchOpsCompositionSliceDto();
        // 无行 → 空切片
        if (row == null) {
            return slice;
        }
        slice.setCategoryCode(row.getDimensionKey());
        slice.setCategoryName(row.getDimensionName());
        BigDecimal sale = MonetaryAmountSupport.nullToZero(row.getSaleAmountTotal());
        slice.setSaleAmount(MonetaryAmountSupport.scaleSettle(sale));
        return slice;
    }

    /**
     * 格式化趋势轴标签为 MM-dd。
     *
     * @param bizDate 业务日
     * @return 标签；空日返回空串
     */
    private String formatAxisLabel(LocalDate bizDate) {
        // 无日期 → 空标签
        if (bizDate == null) {
            return "";
        }
        return bizDate.format(AXIS_LABEL_FORMATTER);
    }
}
