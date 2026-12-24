/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.feedetail.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 费用明细候选行按自然日分桶后的结算人次与售价（供工作台经营概览复用）。
 *
 * <p>人次对齐科室维页脚结算人次；售价对齐汇总售价合计（父行、收退符号）。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "费用明细按日结算桶")
public class FeeDetailDailySettlementBucketDto {

    /** 业务自然日（门诊=Payment.bill_date；住院=合成上下文 entered_date）。 */
    @Schema(description = "业务自然日")
    private LocalDate bizDate;

    /** 当日结算人次（净售价&gt;0 去重；待结算不计）。 */
    @Schema(description = "结算人次")
    private Integer settlementPersonTimes;

    /** 当日售价合计（元；结算刻度）。 */
    @Schema(description = "售价合计")
    private BigDecimal saleAmountTotal;
}
