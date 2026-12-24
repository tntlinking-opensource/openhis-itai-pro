/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.workbenchops.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 经营概览按日趋势点（人次或收入）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "经营概览趋势点")
public class WorkbenchOpsTrendPointDto {

    /** 业务自然日。 */
    @Schema(description = "业务自然日")
    private LocalDate bizDate;

    /** 轴标签（MM-dd）。 */
    @Schema(description = "轴标签")
    private String label;

    /** 数值：人次为整数语义；收入为元。 */
    @Schema(description = "趋势值")
    private BigDecimal value;
}
