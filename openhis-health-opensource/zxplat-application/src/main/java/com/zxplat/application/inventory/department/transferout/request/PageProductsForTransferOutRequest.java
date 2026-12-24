/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.transferout.request;

import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 科室调出选品分页请求（IF-DEPT-TR-11）。
 *
 * <p>继承 {@link AbstractHealthPageRequest}（B.10.11）；{@code productTableName} 须落在药品/耗材定义表白名单内。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
public class PageProductsForTransferOutRequest extends AbstractHealthPageRequest {

    /** 源科室药房位置。 */
    @Schema(description = "源科室药房位置", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long sourceLocationId;

    /** 目的库房（默认目的货位解析用，可选）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "目的库房 purposeLocationId")
    private Long purposeLocationId;


    /** 物品表名白名单。 */
    @Schema(description = "物品表名白名单", requiredMode = Schema.RequiredMode.REQUIRED)
    private String productTableName;
    /**
     * 是否仅查选品库位账面数量大于 0 的批号行；可选，非必传。
     * <p>{@code true}：仅返回 {@code quantity > 0}；{@code false} 或未传：不按数量过滤，零库存行一并返回。</p>
     * <p>下推 {@code InventoryItemPageQuery#positiveQuantityOnly}，与库存明细「有库存」列表口径一致。</p>
     */
    @Schema(description = "true=仅返回选品库位账面量>0的批号行；false/未传=不过滤数量")
    private Boolean positiveQuantityOnly;
}
