/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.custom.chargediscountconfig.command;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 创建收费折扣配置命令（DM-CUS-016 §6.1.1）：套餐 + 方案 + 命中键。
 */
@Getter
@Setter
public class CreateChargeDiscountConfigCommand {

    /**
     * 折扣套餐业务编号（必填；同套餐多行共用）。
     */
    private String busNo;

    /**
     * 折扣套餐名称（必填）。
     */
    private String packageName;

    /**
     * 套餐方案 code（固定折扣/自由折扣/固定金额/自由金额）。
     */
    private String schemeEnum;

    /**
     * 产品定义表名（三大目录之一）。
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
     * 院区标识（可空）。
     */
    private Long orgId;

    /**
     * 操作人标识（审计；可空）。
     */
    private Long operatorId;
}
