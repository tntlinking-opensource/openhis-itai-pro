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
 * 折扣配置选大类/选品下拉行（IF-CDC-07）。
 *
 * <p>大类模式：{@code value}=categoryCode；单项模式：{@code value}=productId 字符串，{@code id}=产品主键，
 * 并附带规格/包装单位/包装单价便于下拉辨认。</p>
 */
@Getter
@Setter
public class DiscountCatalogOptionDto {

    /**
     * 单项模式下的产品主键；大类模式为空。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /**
     * 选项值：大类码或产品 id 字符串。
     */
    private String value;

    /**
     * 展示文案（含规格、包装价等摘要）。
     */
    private String label;

    /**
     * 项目名称（不含编码前缀）。
     */
    private String name;

    /**
     * 业务编码（单项时可带 busNo；大类可空）。
     */
    private String busNo;

    /**
     * 规格/型号文案（药品 totalVolume、耗材规格等；诊疗可空）。
     */
    private String specText;

    /**
     * 包装单位 code。
     */
    private String packageUnitCode;

    /**
     * 包装单位展示名。
     */
    private String packageUnitText;

    /**
     * 包装单位售价（定价 SALE，每包装单位）。
     */
    private BigDecimal packageUnitPrice;

    /**
     * 大类模式下：本院基础目录中该大类下的项目数；单项模式可空。
     */
    private Integer itemCount;
}
