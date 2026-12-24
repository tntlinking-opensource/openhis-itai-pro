/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.workbenchops.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 经营概览今日收入构成切片（费用大类）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "经营概览收入构成切片")
public class WorkbenchOpsCompositionSliceDto {

    /** 费用大类 code（MEDICATION/ACTIVITY/DEVICE/REGISTER 等）。 */
    @Schema(description = "费用大类 code")
    private String categoryCode;

    /** 费用大类展示名（药品/诊疗/耗材/挂号）。 */
    @Schema(description = "费用大类展示名")
    private String categoryName;

    /** 售价合计（元）。 */
    @Schema(description = "售价合计")
    private BigDecimal saleAmount;
}
