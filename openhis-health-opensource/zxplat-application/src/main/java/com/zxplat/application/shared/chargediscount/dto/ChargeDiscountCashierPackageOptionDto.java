/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.chargediscount.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 收银台折扣套餐选项（ACTIVE；含折率类与金额类）。
 */
@Getter
@Setter
public class ChargeDiscountCashierPackageOptionDto {

    /** 套餐业务编号。 */
    private String busNo;

    /** 套餐名称。 */
    private String packageName;

    /** 方案 code：FIXED_RATE / FREE_RATE / FIXED_AMOUNT / FREE_AMOUNT。 */
    private String schemeEnum;

    /** 方案展示文案。 */
    private String schemeEnumText;

    /**
     * 固定折扣率 (0,1]；仅 FIXED_RATE 有值。
     */
    private BigDecimal discountRate;

    /**
     * 固定优惠额（元）；仅 FIXED_AMOUNT 有值。
     */
    private BigDecimal discountAmount;
}
