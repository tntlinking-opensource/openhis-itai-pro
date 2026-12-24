/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.transferout.dto;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogEditorHintsDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 科室调出单详情明细行（IF-DEPT-TR-03）。
 *
 * <p>与药库调入详情列族对偶；枚举与字典列对外为持久化 {@code code} 及人读文案字段。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "科室调出单详情明细行")
public class TransferOutDetailLineDto {

    /** 供应请求行主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "供应请求行主键")
    private Long id;

    /** 物品来源表名。 */
    @Schema(description = "物品来源表名")
    private String itemTable;

    /** 物品定义主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 物品定义主键。 */
    @Schema(description = "物品定义主键")
    private Long itemId;

    /** 物品名称。 */
    @Schema(description = "物品名称")
    private String productName;

    /** 规格展示。 */
    @Schema(description = "规格展示")
    private String specification;

    /** 厂家合一展示。 */
    @Schema(description = "厂家合一展示")
    private String manufacturer;

    /** 数量。 */
    @Schema(description = "数量")
    private BigDecimal itemQuantity;

    /** 计量单位编码。 */
    @Schema(description = "计量单位编码")
    private String unitCode;

    /** 计量单位展示名。 */
    @Schema(description = "计量单位展示名")
    private String unitCodeDictText;

    /** 批号。 */
    @Schema(description = "批号")
    private String lotNumber;

    /** 效期区间起点。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    /** 效期起点。 */
    @Schema(description = "效期起点")
    private LocalDateTime startTime;

    /** 效期区间止点。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    /** 效期止点。 */
    @Schema(description = "效期止点")
    private LocalDateTime endTime;

    /** 追溯码。 */
    @Schema(description = "追溯码")
    private String traceNo;

    /** 行备注。 */
    @Schema(description = "行备注")
    private String remake;

    /** 单价。 */
    @Schema(description = "单价")
    private BigDecimal price;

    /** 行总价。 */
    @Schema(description = "行总价")
    private BigDecimal totalPrice;

    /**
     * 源库当前可用量（拆零单位）。
     *
     * <p>与选品 {@code availableQuantity} 同口径：可用状态、未过期、未锁定；按物品 + 归一化批号聚合。</p>
     */
    @Schema(description = "源库可用量（拆零）")
    private BigDecimal availableQuantity;

    /** 业务发生时间。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    /** 业务发生时间。 */
    @Schema(description = "业务发生时间")
    private LocalDateTime occurrenceTime;

    /** 多单位目录提示。 */
    @Schema(description = "多单位目录提示")
    private ProductDefinitionCatalogEditorHintsDto productCatalog;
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

}
