/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.stockout.request;

import com.zxplat.application.inventory.warehouse.stockout.dto.StockOutLineDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 新建药库出库单请求（IF-WHS-SO-04）。
 */
@Getter
@Setter
@Accessors(chain = true)
public class CreateStockOutRequest {

    /** 源药库。 */
    @Schema(description = "源药库", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long sourceLocationId;

    /**
     * 源货位主键（已废弃：货位仅存明细行；保留兼容旧客户端）。
     *
     * @deprecated 请使用明细行 {@link com.zxplat.application.inventory.warehouse.stockout.dto.StockOutLineDto#getSourceLocationStoreId()}
     */
    @Deprecated
    @Schema(description = "（已废弃）单头源货位，请改用明细行 sourceLocationStoreId")
    private Long sourceLocationStoreId;

    /** 目的位置。 */
    @Schema(description = "目的位置", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long purposeLocationId;

    /**
     * 目的货位主键（已废弃：货位仅存明细行）。
     *
     * @deprecated 请使用明细行 {@link com.zxplat.application.inventory.warehouse.stockout.dto.StockOutLineDto#getPurposeLocationStoreId()}
     */
    @Deprecated
    @Schema(description = "（已废弃）单头目的货位，请改用明细行 purposeLocationStoreId")
    private Long purposeLocationStoreId;

    /** 供应类别 SupplyCategory#getCode。 */
    @Schema(description = "供应类别 SupplyCategory#getCode", requiredMode = Schema.RequiredMode.REQUIRED)
    private String categoryEnum;

    /** 关联上游业务单号。 */
    @Schema(description = "关联上游业务单号")
    private String originalBusNo;

    /** 经手人 practitionerId。 */
    @Schema(description = "经手人 practitionerId", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long practitionerId;

    /** 预分配业务单号。 */
    @Schema(description = "预分配业务单号")
    private String busNo;

    /** 明细行。 */
    @Schema(description = "明细行", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<StockOutLineDto> lines;
}
