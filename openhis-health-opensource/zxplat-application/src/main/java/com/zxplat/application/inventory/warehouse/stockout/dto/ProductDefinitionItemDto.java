/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.stockout.dto;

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
 * 药库出库选品分页行（IF-WHS-SO-11）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "药库出库选品分页行")
public class ProductDefinitionItemDto {

    /** 物品来源物理表名。 */
    @Schema(description = "物品来源物理表名")
    private String productTableName;

    @JsonSerialize(using = ToStringSerializer.class)
    /** 产品定义主键。 */
    @Schema(description = "产品定义主键")
    private Long productDefinitionId;

    /** 目录业务编号 productBusNo。 */
    @Schema(description = "目录业务编号 productBusNo")
    private String productBusNo;

    /** 物品名称。 */
    @Schema(description = "物品名称")
    private String productName;

    /** 规格。 */
    @Schema(description = "规格")
    private String specification;

    /** 厂家合一。 */
    @Schema(description = "厂家合一")
    private String manufacturer;

    /** 批号。 */
    @Schema(description = "批号")
    private String lotNumber;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    /** 效期。 */
    @Schema(description = "效期")
    private LocalDateTime expirationDate;

    /** 来源药库可用量。 */
    @Schema(description = "来源药库可用量")
    private BigDecimal availableQuantity;

    /** 单位四槽。 */
    @Schema(description = "单位四槽")
    private List<ProductDefinitionCatalogUnitBandDto> unitBands;

    /** 批号维进价展示单价（LOT_NUMBER_COST，随 lotNumber；无命中为 null）。 */
    @Schema(description = "批号维进价展示单价（LOT_NUMBER_COST，随 lotNumber；无命中为 null）")
    private BigDecimal purchaseUnitPrice;

    /** 批号维零售价展示（LOT_NUMBER_PRICE，随 lotNumber；无命中为 null）。 */
    @Schema(description = "批号维零售价 retailPrice")
    private BigDecimal retailPrice;

    /** 批准文号（产品定义）。 */
    @Schema(description = "批准文号 approvalNumber")
    private String approvalNumber;

    @JsonSerialize(using = ToStringSerializer.class)
    /** 库存行主键。 */
    @Schema(description = "库存行主键")
    private Long inventoryItemId;

    /**
     * 源货位（库存行 {@code location_store_id}，选品只读）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "源货位 sourceLocationStoreId")
    private Long sourceLocationStoreId;

    /** 目的货位默认解析结果。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "目的货位 purposeLocationStoreId")
    private Long purposeLocationStoreId;

    /** 库存行货位主键（可空=库房级）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "库存行货位 locationStoreId")
    private Long locationStoreId;

    /** 货位名称；空货位为「库房级」。 */
    @Schema(description = "货位名称 locationStoreName")
    private String locationStoreName;
}

