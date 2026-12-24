/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.custom.chargediscountconfig.command;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 修改收费折扣配置命令（DM-CUS-016）：语义为停用旧行后按本命令新建 ACTIVE 行。
 */
@Getter
@Setter
public class ModifyChargeDiscountConfigCommand {

    /**
     * 被停用的旧配置主键。
     */
    private Long id;

    /**
     * 折扣套餐业务编号（必填；编辑时沿用旧号）。
     */
    private String busNo;

    /**
     * 折扣套餐名称（必填）。
     */
    private String packageName;

    /**
     * 套餐方案 code。
     */
    private String schemeEnum;

    /**
     * 产品定义表名。
     */
    private String productTable;

    /**
     * 大类编码（与 productId 互斥）。
     */
    private String categoryCode;

    /**
     * 产品定义主键（与 categoryCode 互斥）。
     */
    private Long productId;

    /**
     * 折扣率；仅固定折扣必填。
     */
    private BigDecimal discountRate;

    /**
     * 优惠金额；仅固定金额必填。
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
