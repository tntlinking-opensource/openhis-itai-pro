/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.locationallocation.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogUnitBandDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 药库货位分配选品分页行（IF-WHS-LA-11）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "药库货位分配选品分页行")
public class LocationAllocationProductRowDto {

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

    /** 可用量 availableQuantity。 */
    @Schema(description = "可用量 availableQuantity")
    private BigDecimal availableQuantity;

    /** 库存项主键 inventoryItemId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "库存项主键 inventoryItemId")
    private Long inventoryItemId;

    /** 账面货位 locationStoreId（只读；可空=库房级）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "账面货位 locationStoreId（只读）")
    private Long locationStoreId;

    /** 账面货位名称 locationStoreName（可空=库房级）。 */
    @Schema(description = "账面货位名称 locationStoreName（可空=库房级）")
    private String locationStoreName;

    /** 供应商 supplierId（与库存行一致）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "供应商 supplierId")
    private Long supplierId;

    /** 单位槽 unitBands。 */
    @Schema(description = "单位槽 unitBands")
    private List<ProductDefinitionCatalogUnitBandDto> unitBands;

    /** 进货价（仅批号维 LOT_NUMBER_COST，不回落目录 PURCHASE）。 */
    @Schema(description = "进货价 purchaseUnitPrice")
    private BigDecimal purchaseUnitPrice;

    /** 零售价（货位分配不读售价；接口恒空，兼容旧契约字段）。 */
    @Schema(description = "零售价 retailPrice（货位分配恒空）")
    private BigDecimal retailPrice;

    /** 批准文号（药品目录 approval_number）。 */
    @Schema(description = "批准文号 approvalNumber")
    private String approvalNumber;
}