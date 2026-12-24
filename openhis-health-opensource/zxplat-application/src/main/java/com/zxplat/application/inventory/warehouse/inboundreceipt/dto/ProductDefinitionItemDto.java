/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.inboundreceipt.dto;

import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogUnitBandDto;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

/**
 * 药库入库选品分页行（IF-WHS-IN-11）。
 *
 * <p>与前端选品表、明细行 {@code itemTable}/{@code itemId} 对齐；编码类字段均为字典或计量体系下的
 * <strong>持久化字符串</strong>（B.10.8.1），与枚举/字典 {@code getCode()} 同义。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "药库入库选品分页行")
public class ProductDefinitionItemDto {

    /** 产品定义主键。 */
    @Schema(description = "产品定义主键")
    private Long productDefinitionId;

    /** 物品来源物理表名。 */
    @Schema(description = "物品来源物理表名")
    private String productTableName;

    /** 目录业务编号 productBusNo。 */
    @Schema(description = "目录业务编号 productBusNo")
    private String productBusNo;

    /** 物品名称。 */
    @Schema(description = "物品名称")
    private String productName;

    /** 商品名 merchandiseName。 */
    @Schema(description = "商品名 merchandiseName")
    private String merchandiseName;

    /** 计量单位编码。 */
    @Schema(description = "计量单位编码")
    private String unitCode;

    /** 拆零单位 minUnitCode。 */
    @Schema(description = "拆零单位 minUnitCode")
    private String minUnitCode;

    /** 物资分类编码。 */
    @Schema(description = "物资分类编码")
    private String categoryCode;

    /** 物资分类展示名。 */
    @Schema(description = "物资分类展示名")
    private String categoryCodeDictText;

    /** 基础标价。 */
    @Schema(description = "基础标价")
    private BigDecimal price;

    /** 采购进价。 */
    @Schema(description = "采购进价")
    private BigDecimal purchasePrice;

    /**
     * 默认加价倍率（药品）；空或 1=不加价。同意后批号售价=进价×本值（院点规则可覆盖）。
     */
    @Schema(description = "默认加价倍率")
    private BigDecimal defaultMarkupRate;

    /** 可用库存量。 */
    @Schema(description = "可用库存量")
    private BigDecimal availableQuantity;

    /** 单位四槽。 */
    @Schema(description = "单位四槽")
    private List<ProductDefinitionCatalogUnitBandDto> unitBands;

    /** 厂家合一。 */
    @Schema(description = "厂家合一")
    private String manufacturer;

    /** 规格 totalVolume。 */
    @Schema(description = "规格 totalVolume")
    private String totalVolume;

    /** 拼音 pyStr。 */
    @Schema(description = "拼音 pyStr")
    private String pyStr;

    /** 五笔 wbStr。 */
    @Schema(description = "五笔 wbStr")
    private String wbStr;

    /**
     * 追溯码贴码单位（药典；可游离于五类业务单位）。
     */
    @Schema(description = "追溯码贴码单位")
    private String traceUnitCode;

    /**
     * 1 个追溯码单位对应的拆零数量。
     */
    @Schema(description = "追溯码单位→拆零倍数")
    private BigDecimal traceUnitRatio;

    /**
     * 门诊拆分属性（OrderCalcRule：1/3=拆零单位可拆，2/4=包装单位）。
     * <p>码上放心确认生成时：拆零属性须小码入库；包装属性允许中大码按包装单位入库。</p>
     */
    @Schema(description = "门诊拆分属性编码")
    private String partAttributeEnum;

    /** 门诊拆分属性展示名。 */
    @Schema(description = "门诊拆分属性展示名")
    private String partAttributeEnumDictText;

    /**
     * 采购最小单位换算比展示（服务端拼装），形如 {@code 1箱/3桶}。
     *
     * <p>口径：1 采购单位 = ratio 拆零（最小）单位；与库存明细 {@code packageSplitRatioText}
     * （包装↔拆零）同族展示算法，单位取采购槽 / 拆零槽。同单位且倍数为 1 时为 {@code 1个}。</p>
     */
    @Schema(description = "采购最小单位换算比展示，如 1箱/3桶")
    private String purchaseSplitRatioText;
    /** 源货位（库存行只读）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "源货位 sourceLocationStoreId")
    private Long sourceLocationStoreId;

    /** 目的货位默认/手选。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "目的货位 purposeLocationStoreId")
    private Long purposeLocationStoreId;

}
