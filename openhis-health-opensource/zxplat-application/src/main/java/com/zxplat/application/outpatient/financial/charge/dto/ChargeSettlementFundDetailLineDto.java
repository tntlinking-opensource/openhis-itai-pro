/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.charge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 已结支付 setldetail 基金分项（报销详情细项；慢病常拆成大病/救助等具名行）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "医保结算基金分项（setldetail）")
public class ChargeSettlementFundDetailLineDto {

    /** 基金支付类型代码（如 390101 / 390201 / 610101）。 */
    @Schema(description = "基金支付类型")
    private String fundPayType;

    /** 基金支付类型名称（平台回执）。 */
    @Schema(description = "基金支付类型名称")
    private String fundPayTypeName;

    /** 基金支付金额。 */
    @Schema(description = "基金支付金额")
    private BigDecimal fundPayamt;
}
