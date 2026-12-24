/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.gainloss.dto;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogUnitBandDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 药库损益选品分页行（IF-WHS-GL-11）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "药库损益选品分页行")
public class ProductDefinitionItemDto {

    /** 产品表 productTableName。 */
    @Schema(description = "产品表 productTableName")
    private String productTableName;

    /** 产品主键 productDefinitionId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "产品主键 productDefinitionId")
    private Long productDefinitionId;

    /** 目录业务编号 productBusNo。 */
    @Schema(description = "目录业务编号 productBusNo")
    private String productBusNo;

    /** 产品名称 productName。 */
    @Schema(description = "产品名称 productName")
    private String productName;

    /** 规格 specification。 */
    @Schema(description = "规格 specification")
    private String specification;

    /** 厂家 manufacturer。 */
    @Schema(description = "厂家 manufacturer")
    private String manufacturer;

    /** 批号 lotNumber。 */
    @Schema(description = "批号 lotNumber")
    private String lotNumber;

    /** 效期 expirationDate。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "效期 expirationDate")
    private LocalDateTime expirationDate;

    /** 可用量/账面量 availableQuantity。 */
    @Schema(description = "可用量/账面量 availableQuantity")
    private BigDecimal availableQuantity;

    /** 单位槽 unitBands。 */
    @Schema(description = "单位槽 unitBands")
    private List<ProductDefinitionCatalogUnitBandDto> unitBands;

    /** 采购单价 purchaseUnitPrice。 */
    @Schema(description = "采购单价 purchaseUnitPrice")
    private BigDecimal purchaseUnitPrice;

    /** 批号维零售价展示（LOT_NUMBER_PRICE，随 lotNumber；无命中为 null）。 */
    @Schema(description = "批号维零售价 retailPrice")
    private BigDecimal retailPrice;

    /** 批准文号（产品定义）。 */
    @Schema(description = "批准文号 approvalNumber")
    private String approvalNumber;

    /** 库存项主键 inventoryItemId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "库存项主键 inventoryItemId")
    private Long inventoryItemId;

    /** 账面货位 purposeLocationStoreId（只读回填）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "账面货位 purposeLocationStoreId")
    private Long purposeLocationStoreId;

    /** 库存行货位主键（可空=库房级）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "库存行货位 locationStoreId")
    private Long locationStoreId;

    /** 货位名称；空货位为「库房级」。 */
    @Schema(description = "货位名称 locationStoreName")
    private String locationStoreName;
}
