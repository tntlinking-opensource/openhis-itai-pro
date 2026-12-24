/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.stocktake.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.inventory.warehouse.stocktake.dto.StocktakeLineDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 新建药库盘点单入参（IF-WHS-ST-04）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "新建盘点单 IF-WHS-ST-04")
public class CreateStocktakeRequest {

    /** 盘点药库 purposeLocationId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "盘点药库 purposeLocationId", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long purposeLocationId;

    /**
     * 盘点货位主键（盘点库房可空；未启用货位须为空，已启用时可空（挂库房级）或填该库启用态货位）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "盘点货位主键 purposeLocationStoreId")
    private Long purposeLocationStoreId;

    /** 经手人 practitionerId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "经手人 practitionerId", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long practitionerId;

    /** 供应类别 categoryEnum。 */
    @Schema(description = "供应类别 categoryEnum")
    private String categoryEnum;

    /** 明细行 lines。 */
    @Schema(description = "明细行 lines", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<StocktakeLineDto> lines;
}
