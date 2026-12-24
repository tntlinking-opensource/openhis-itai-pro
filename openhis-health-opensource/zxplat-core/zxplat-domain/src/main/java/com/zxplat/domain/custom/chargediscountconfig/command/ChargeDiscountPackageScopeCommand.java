/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.custom.chargediscountconfig.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 折扣套餐范围内一行命中键（大类或单项互斥；同属一个套餐）。
 */
@Getter
@Setter
public class ChargeDiscountPackageScopeCommand {

    /**
     * 产品定义表名（三大目录之一）。
     */
    private String productTable;

    /**
     * 大类编码；与 {@link #productId} 互斥。
     */
    private String categoryCode;

    /**
     * 产品定义主键；与 {@link #categoryCode} 互斥。
     */
    private Long productId;
}
