/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.locationallocation.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 货位分配选品分页请求（IF-DEP-LA-11）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(
    description = "货位分配选品分页 IF-DEP-LA-11",
    requiredProperties = {"purposeLocationId", "productTableName"}
)
public class PageProductsForLocationAllocationRequest extends AbstractHealthPageRequest {

    @NotNull(message = "purposeLocationId 不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    /** 分配科室药房 purposeLocationId。 */
    @Schema(description = "分配科室药房 purposeLocationId", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long purposeLocationId;

  /** 物品表 productTableName。 */
    @NotNull(message = "productTableName 不能为空")
    @Schema(description = "物品表 productTableName", requiredMode = Schema.RequiredMode.REQUIRED)
    private String productTableName;

    /** 仅返回账面量>0 批号行。 */
    @Schema(description = "positiveQuantityOnly")
    private Boolean positiveQuantityOnly;
}