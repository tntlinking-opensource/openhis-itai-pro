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
import java.util.List;

/**
 * 折扣套餐整包详情（编辑回填 / 列表聚合行）。
 */
@Getter
@Setter
public class ChargeDiscountPackageDetailDto {

    /**
     * 套餐名称（多行共用身份）。
     */
    private String packageName;

    /**
     * 套餐业务编号（列表「编号」；同套餐多行共用）。
     */
    private String busNo;

    /**
     * 套餐内首条有效行主键（JSON 字符串；辅助定位）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long packageId;

    /**
     * 套餐方案 code。
     */
    private String schemeEnum;

    /**
     * 套餐方案展示名。
     */
    private String schemeEnumText;

    /**
     * 折扣率；固定折扣有值。
     */
    private BigDecimal discountRate;

    /**
     * 优惠金额；固定金额有值。
     */
    private BigDecimal discountAmount;

    /**
     * 状态 code（聚合行取 ACTIVE 优先）。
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
     * 范围行数。
     */
    private Integer lineCount;

    /**
     * 范围摘要文案（如「诊疗/检验、药品/西药」）。
     */
    private String scopeSummary;

    /**
     * 明细行（编辑回填勾选；列表可空）。
     */
    private List<ChargeDiscountConfigDto> lines;
}
