/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.chargediscountconfig.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 收费折扣配置列表/详情行（IF-CDC-02；含目录与方案展示 enrich）。
 */
@Getter
@Setter
public class ChargeDiscountConfigDto {

    /**
     * 配置主键（JSON 字符串，避免前端 Long 精度丢失）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /**
     * 折扣套餐业务编号（同套餐多行共用）。
     */
    private String busNo;

    /**
     * 折扣套餐名称。
     */
    private String packageName;

    /**
     * 套餐方案 code。
     */
    private String schemeEnum;

    /**
     * 套餐方案展示名。
     */
    private String schemeEnumText;

    /**
     * 产品定义表名（三大目录之一）。
     */
    private String productTable;

    /**
     * 产品表展示名（药品/诊疗/耗材）。
     */
    private String productTableName;

    /**
     * 大类编码（大类行非空）。
     */
    private String categoryCode;

    /**
     * 大类展示名（术语 enrich）。
     */
    private String categoryName;

    /**
     * 产品定义主键（单项行非空；JSON 字符串）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long productId;

    /**
     * 产品名称（目录 enrich）。
     */
    private String productName;

    /**
     * 折扣率；固定折扣有值。
     */
    private BigDecimal discountRate;

    /**
     * 优惠金额；固定金额有值。
     */
    private BigDecimal discountAmount;

    /**
     * 状态 code（ACTIVE/INACTIVE）。
     */
    private String statusEnum;

    /**
     * 状态展示名。
     */
    private String statusEnumText;

    /**
     * 备注。
     */
    private String remark;

    /**
     * 院区标识（可空；JSON 字符串）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long orgId;
}
