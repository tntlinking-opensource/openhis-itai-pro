/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.chargediscountconfig.request;

import lombok.Getter;
import lombok.Setter;

/**
 * 停用整包请求：将该编号下全部 ACTIVE 行置为 INACTIVE。
 */
@Getter
@Setter
public class DeactivateChargeDiscountPackageRequest {

    /**
     * 套餐业务编号（必填）。
     */
    private String busNo;
}
