/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.stockout.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 药库出库单分页列表请求（IF-WHS-SO-02）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "药库出库单分页列表 IF-WHS-SO-02")
public class PageStockOutsRequest extends AbstractHealthPageRequest {

    /** 目的药库主键，0 表示可见范围内全部药库。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "目的药库主键，0 表示可见范围内全部药库")
    private Long purposeLocationId;

    /** 来源药库主键，可选筛选。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "来源药库主键，可选筛选")
    private Long sourceLocationId;

    /** 单据状态 SupplyStatus#getCode。 */
    @Schema(description = "单据状态 SupplyStatus#getCode")
    private String statusEnum;

    /** 申请时间起。 */
    @Schema(description = "申请时间起")
    private LocalDateTime applyTimeFrom;

    /** 申请时间止。 */
    @Schema(description = "申请时间止")
    private LocalDateTime applyTimeTo;

    /** 单据类型 typeEnum。 */
    @Schema(description = "单据类型 typeEnum")
    private String typeEnum;

    /**
     * 侧栏单货位（源或目的 OR）；优先于 {@link #sourceLocationStoreId}、{@link #purposeLocationStoreId}。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位（行源或目的任一匹配）")
    private Long locationStoreId;

    /** 侧栏货位筛选：目的货位主键；空表示不限（遗留，等同 {@link #locationStoreId}）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位筛选：目的货位主键；空表示不限")
    private Long purposeLocationStoreId;
    /** 侧栏货位筛选：源货位主键；空表示不限（遗留）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位筛选：源货位主键；空表示不限")
    private Long sourceLocationStoreId;
}
