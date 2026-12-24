/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.returntowarehouse.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogEditorHintsDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 科室退库单详情明细行。
 */
@Getter
@Setter
public class ReturnToWarehouseDetailLineDto {

    /** 供应请求明细主键 {@code wkf_supply_request.id}。 */
    private Long id;
    /** 物品来源表名。 */
    private String itemTable;
    /** 物品定义主键。 */
    private Long itemId;
    /** 退库数量（拆零量）。 */
    private BigDecimal itemQuantity;
    /** 计量单位编码。 */
    private String unitCode;
    /** 计量单位展示名（术语/产品槽字典文案；禁止回落裸 unitCode）。 */
    private String unitCodeDictText;
    /** 批号。 */
    private String lotNumber;
    /** 效期起。 */
    private LocalDateTime startTime;
    /** 效期止。 */
    private LocalDateTime endTime;
    /** 追溯码（逗号分隔多码）。 */
    private String traceNo;
    /** 业务发生/制单时间。 */
    private LocalDateTime occurrenceTime;
    /** 退库原因说明。 */
    private String reason;
    /** 备注。 */
    private String remake;
    /** 行单价（供应请求落库价；打印单价列）。 */
    private BigDecimal price;
    /** 行金额（供应请求落库总额；打印金额列）。 */
    private BigDecimal totalPrice;
    /** 产品展示名称（读模型富化）。 */
    private String productName;
    /** 规格展示文本（来自产品定义 {@code totalVolume}）。 */
    private String specification;
    /** 生产厂家名称（读模型富化）。 */
    private String manufacturer;
    /** 源货位主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "源货位 sourceLocationStoreId")
    private Long sourceLocationStoreId;

    /** 源货位名称（详情 enrich，供前端只读展示）。 */
    @Schema(description = "源货位名称 sourceLocationStoreName")
    private String sourceLocationStoreName;

    /** 目的货位主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "目的货位 purposeLocationStoreId")
    private Long purposeLocationStoreId;

    /** 目的货位名称（详情 enrich，供前端只读展示）。 */
    @Schema(description = "目的货位名称 purposeLocationStoreName")
    private String purposeLocationStoreName;

    /** 产品目录编辑提示（单位档/换算等，供前端回显编辑器）。 */
    private ProductDefinitionCatalogEditorHintsDto productCatalog;
}
