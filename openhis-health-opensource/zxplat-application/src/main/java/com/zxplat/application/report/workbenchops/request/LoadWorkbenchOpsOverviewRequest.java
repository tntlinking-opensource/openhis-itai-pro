/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.workbenchops.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * 工作台经营概览查询请求（AS-RPT-020 IF-RPT-WBO-01）。
 *
 * <p>日窗由前端传入，后端不计算默认近 N 日。</p>
 */
@Data
@Schema(description = "工作台经营概览查询请求")
public class LoadWorkbenchOpsOverviewRequest {

    /**
     * 就诊范围：{@code OUTPATIENT} / {@code INPATIENT}；必填；禁止跨域混查。
     */
    @Schema(description = "就诊范围 OUTPATIENT/INPATIENT", requiredMode = Schema.RequiredMode.REQUIRED)
    private String encounterScope;

    /**
     * 趋势窗起日（含）；必填；由前端日期控件组装。
     */
    @Schema(description = "起日 YYYY-MM-DD", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate dateFrom;

    /**
     * 趋势窗止日（含）；必填；摘要卡与构成按该日切片（默认即今日）。
     */
    @Schema(description = "止日 YYYY-MM-DD", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate dateTo;
}
