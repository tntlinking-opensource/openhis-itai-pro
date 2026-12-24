/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.returntowarehouse.request;

import io.swagger.v3.oas.annotations.media.Schema;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 科室退库单列表分页查询条件。
 */
@Getter
@Setter
public class PageReturnToWarehousesRequest extends AbstractHealthPageRequest {

    /** 源库位主键。 */
    private Long sourceLocationId;
    /** 单据状态持久化码。 */
    private Integer statusEnum;
    /** 申请时间起（含）。 */
    private LocalDateTime applyTimeFrom;
    /** 申请时间止（含）。 */
    private LocalDateTime applyTimeTo;
    /** 固定为 22（科室退库单 {@link com.zxplat.domain.share.enums.SupplyType#DEPT_RETURN} sortOrder）。 */
    private Integer typeEnum;
    /** 侧栏单货位（行源或目的 OR）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位 locationStoreId")
    private Long locationStoreId;

    /** 侧栏货位筛选：源货位主键；空表示不限（遗留）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位筛选：源货位主键；空表示不限")
    private Long sourceLocationStoreId;
}
