/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.priceadjustment.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 调价批号明细 DTO。
 *
 * <p>物流（药品/耗材）：库房+批号多行，可含 {@code locationId}/{@code locationName}。
 * 诊疗：一对一调前价行，库位字段恒空。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "调价批号明细")
public class PriceAdjustmentDetailDto {

    /** 子表主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "子表主键")
    private Long id;

    /**
     * 库位主键。
     *
     * <p>仅物流药/耗有值；诊疗恒 {@code null}。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "库位主键（仅药/耗；诊疗为空）")
    private Long locationId;

    /**
     * 库房/药房展示名。
     *
     * <p>仅物流药/耗 enrich；诊疗恒空。</p>
     */
    @Schema(description = "库房名称（仅药/耗；诊疗为空）")
    private String locationName;

    /** 批号。 */
    @Schema(description = "批号")
    private String lotNumber;

    /** 本库本批快照数量（包装量）。 */
    @Schema(description = "本库本批快照数量（包装量）")
    private BigDecimal quantity;

    /** 调前进价。 */
    @Schema(description = "调前进价")
    private BigDecimal oldPurchaseAmount;

    /** 调前售价。 */
    @Schema(description = "调前售价")
    private BigDecimal oldSellingAmount;

    /** 进价盈亏。 */
    @Schema(description = "进价盈亏")
    private BigDecimal purchaseImpact;

    /** 售价盈亏。 */
    @Schema(description = "售价盈亏")
    private BigDecimal sellingImpact;
}
