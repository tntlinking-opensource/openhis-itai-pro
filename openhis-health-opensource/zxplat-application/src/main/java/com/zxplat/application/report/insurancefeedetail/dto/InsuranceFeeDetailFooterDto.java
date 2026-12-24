/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.insurancefeedetail.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 医保费用明细报表页脚四列合计（同筛选全量，非当前页；与列表/导出行同口径）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "医保费用明细报表页脚")
public class InsuranceFeeDetailFooterDto {

    /** 同筛选命中笔数。 */
    @Schema(description = "命中笔数")
    private Long lineCount;

    /**
     * 医疗费总额合计：平台回执 SUM + 本院全程自费（个人现金户已结 ROOT）。
     */
    @Schema(description = "医疗费总额合计（含院内全程自费）")
    private BigDecimal medfeeSumamtTotal;

    /** 基金支付总额合计（平台回执 SUM）。 */
    @Schema(description = "基金支付总额合计")
    private BigDecimal fundPaySumamtTotal;

    /** 个人账户支付合计（医保个账；不含院内现金自费）。 */
    @Schema(description = "个人账户支付合计（医保个账）")
    private BigDecimal acctPayTotal;

    /**
     * 现金支付合计：平台 {@code psn_cash_pay} SUM + 本院全程自费。
     */
    @Schema(description = "现金支付合计（含院内全程自费）")
    private BigDecimal psnCashPayTotal;
}
