/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.locationallocation.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 药库货位分配单写模型明细行（IF-WHS-LA-04/05）。
 *
 * <p>{@code allocateQuantity} 映射持久化 {@code item_quantity}（拆零 &gt;0）；源货位只读语义。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "药库货位分配单明细行（写）")
public class LocationAllocationLineDto {

    /** 物品来源表名。 */
    @Schema(description = "物品来源表名", requiredMode = Schema.RequiredMode.REQUIRED)
    private String itemTable;

    /** 物品定义主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "物品定义主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long itemId;

    /** 分配数量（拆零 &gt;0）；映射 {@code item_quantity}。 */
    @Schema(description = "分配数量 allocateQuantity（拆零>0）", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal allocateQuantity;

    /** 计量单位编码。 */
    @Schema(description = "计量单位编码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String unitCode;

    /** 批号（与源库存自然键一致）。 */
    @Schema(description = "批号 lotNumber", requiredMode = Schema.RequiredMode.REQUIRED)
    private String lotNumber;

    /** 供应商主键（与源库存一致；可空）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "供应商 supplierId")
    private Long supplierId;

    /**
     * 选品锚点 {@code wkf_inventory_item.id}。
     * <p>前端从现库选品带回时用于校验行级可用量；可空。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "库存项主键 inventoryItemId（选品，可选）")
    private Long inventoryItemId;

    /** 单价（展示辅助）。 */
    @Schema(description = "单价 price")
    private BigDecimal price;

    /** 原因说明 reason。 */
    @Schema(description = "原因 reason")
    private String reason;

    /** 行备注 remake。 */
    @Schema(description = "行备注 remake")
    private String remake;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    /** 业务发生时间 occurrenceTime。 */
    @Schema(description = "业务发生时间 occurrenceTime")
    private LocalDateTime occurrenceTime;

    /** 源货位主键（选品只读，对应 {@code source_location_store_id}）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "源货位 sourceLocationStoreId（只读）")
    private Long sourceLocationStoreId;

    /** 目的货位主键（用户填写，对应 {@code purpose_location_store_id}）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "目的货位 purposeLocationStoreId")
    private Long purposeLocationStoreId;
}