/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.chargediscountconfig.request;

import lombok.Getter;
import lombok.Setter;

/**
 * 按套餐编号加载整包详情（默认仅 ACTIVE 行，供编辑回填）。
 */
@Getter
@Setter
public class GetChargeDiscountPackageRequest {

    /**
     * 套餐业务编号（必填）。
     */
    private String busNo;

    /**
     * 状态过滤；空默认 ACTIVE。
     */
    private String statusEnum;
}
