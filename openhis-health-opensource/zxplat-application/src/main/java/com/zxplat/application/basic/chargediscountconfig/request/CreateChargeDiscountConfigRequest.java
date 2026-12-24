/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.chargediscountconfig.request;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 新增收费折扣配置请求（IF-CDC-03）：套餐 + 方案 + 大类/单项命中键。
 */
@Getter
@Setter
public class CreateChargeDiscountConfigRequest {

    /**
     * 折扣套餐业务编号；空则应用层按 CDC 序号生成。
     */
    private String busNo;

    /**
     * 折扣套餐名称（必填）。
     */
    private String packageName;

    /**
     * 套餐方案 code（FIXED_RATE / FREE_RATE / FIXED_AMOUNT / FREE_AMOUNT）。
     */
    private String schemeEnum;

    /**
     * 产品定义表名（三大目录之一，必填）。
     */
    private String productTable;

    /**
     * 大类编码；与 {@link #productId} 互斥，大类行必填。
     */
    private String categoryCode;

    /**
     * 产品定义主键；与 {@link #categoryCode} 互斥，单项行必填。
     */
    private Long productId;

    /**
     * 折扣率 (0,1]；仅固定折扣必填。
     */
    private BigDecimal discountRate;

    /**
     * 优惠金额；仅固定金额必填且 &gt;0。
     */
    private BigDecimal discountAmount;

    /**
     * 备注。
     */
    private String remark;

    /**
     * 院区标识（可空=租户全院）。
     */
    private Long orgId;
}
