/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.returnstockin.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 退库入库壳单分页列表请求（IF-WHS-RSI-02 · W-05）。
 *
 * <p>分页字段继承 {@link AbstractHealthPageRequest}；{@code purposeLocationId} 为接收退库的药库位置，与前端对齐。</p>
 */
@Getter
@Setter
@Schema(description = "退库入库壳单分页列表 IF-WHS-RSI-02")
public class PageReturnStockInsRequest extends AbstractHealthPageRequest {

    /** 目的药库 purposeLocationId。 */
    @Schema(description = "目的药库 purposeLocationId")
    private Long purposeLocationId;

    /** 单据状态 statusEnum（SupplyStatus 排序号）。 */
    @Schema(description = "单据状态 statusEnum（SupplyStatus 排序号）")
    private Integer statusEnum;

    /** 申请时间起 applyTimeFrom。 */
    @Schema(description = "申请时间起 applyTimeFrom")
    private LocalDateTime applyTimeFrom;

    /** 申请时间止 applyTimeTo。 */
    @Schema(description = "申请时间止 applyTimeTo")
    private LocalDateTime applyTimeTo;

    /** 供应类型 typeEnum，固定为 5（退库入库壳单）。 */
    @Schema(description = "供应类型 typeEnum，固定为 5（退库入库壳单）")
    private Integer typeEnum;
    /** 侧栏单货位（行源或目的 OR）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位 locationStoreId")
    private Long locationStoreId;

    /** 侧栏货位筛选：目的货位主键；空表示不限（遗留）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位筛选：目的货位主键；空表示不限")
    private Long purposeLocationStoreId;
}
