/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.workbenchops.response;

import com.zxplat.application.report.workbenchops.dto.WorkbenchOpsCompositionSliceDto;
import com.zxplat.application.report.workbenchops.dto.WorkbenchOpsTrendPointDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 工作台经营概览响应（AS-RPT-020 IF-RPT-WBO-01）。
 *
 * <p>金额单位均为元；前端可自行换算万元展示。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "工作台经营概览响应")
public class LoadWorkbenchOpsOverviewResponse {

    /** 回显就诊范围。 */
    @Schema(description = "就诊范围")
    private String encounterScope;

    /** 趋势窗起日（含）。 */
    @Schema(description = "趋势窗起日")
    private LocalDate dateFrom;

    /** 趋势窗止日（含；通常为今日）。 */
    @Schema(description = "趋势窗止日")
    private LocalDate dateTo;

    /** 今日结算人次。 */
    @Schema(description = "今日结算人次")
    private Integer todayVolume;

    /** 今日售价合计（元）。 */
    @Schema(description = "今日售价合计")
    private BigDecimal todayIncome;

    /** 日窗内结算人次趋势。 */
    @Schema(description = "人次趋势")
    private List<WorkbenchOpsTrendPointDto> volumeTrend = new ArrayList<>();

    /** 日窗内售价趋势（元）。 */
    @Schema(description = "收入趋势")
    private List<WorkbenchOpsTrendPointDto> incomeTrend = new ArrayList<>();

    /** 今日费用大类构成。 */
    @Schema(description = "今日收入构成")
    private List<WorkbenchOpsCompositionSliceDto> composition = new ArrayList<>();
}
