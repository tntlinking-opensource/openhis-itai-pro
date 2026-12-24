/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.settle.support.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/** 已结算医保 setldetail 一行，用来把「其他支出」拆成具体基金名称。 */
@Data
@Schema(description = "医保基金分项")
public class SettledInsuranceFundLineDto {

    /** 基金支付类型码。 */
    @Schema(description = "基金支付类型码")
    private String fundPayType;

    /** 基金支付类型名称。 */
    @Schema(description = "基金支付类型名称")
    private String fundPayTypeName;

    /** 基金支付金额。 */
    @Schema(description = "基金支付金额")
    private BigDecimal fundPayamt;
}
