/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.priceadjustment.support.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 物流调价库房+批号快照行（IF-PRC-05，与草稿 {@code details} 同构）。
 */
@Getter
@Setter
public class LogisticsDetailSnapshotRowDto {

    /** 物品定义主键。 */
    private Long itemId;

    /** 库位主键；有可用库存时非空。 */
    private Long locationId;

    /** 库房/药房展示名（读侧 enrich）。 */
    private String locationName;

    /** 批号。 */
    private String lotNumber;

    /** 本库本批影响数量（包装量；库存拆零 ÷ packageUnitRatio）。 */
    private BigDecimal quantity;

    /** 调前进价（每包装）。 */
    private BigDecimal oldPurchaseAmount;

    /** 调前售价（每包装）。 */
    private BigDecimal oldSellingAmount;
}
