/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 2304/2207 {@code setldetail} 一行基金分项。
 *
 * <p>{@code oth_pay} 只给合计；具体名称以本行 {@code fund_pay_type_name} 为准。</p>
 */
@Data
@Accessors(chain = true)
public class InsuranceSettlementFundDetailLineExtensionOut {

    /** 基金支付类型码。 */
    private String fundPayType;

    /** 基金支付类型名称（平台原文）。 */
    private String fundPayTypeName;

    /** 基金支付金额。 */
    private BigDecimal fundPayamt;
}
