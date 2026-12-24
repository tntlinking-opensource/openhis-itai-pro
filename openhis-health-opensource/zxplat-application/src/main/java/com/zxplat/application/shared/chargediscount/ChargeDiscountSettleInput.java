/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.chargediscount;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 结算/试算折扣入参：一单一套餐；折率与优惠额互斥。
 */
@Getter
@Setter
public class ChargeDiscountSettleInput {

    /**
     * 所选套餐 busNo；有折扣时必填。
     */
    private String packageBusNo;

    /**
     * 款员折率 (0,1]；折率类有值。
     */
    private BigDecimal cashierDiscountRate;

    /**
     * 款员优惠额（元）；金额类有值，须 &gt;0 且不超过命中自费行原价合计。
     */
    private BigDecimal cashierDiscountAmount;
}
