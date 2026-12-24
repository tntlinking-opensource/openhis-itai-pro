/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.locationallocation.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 药库货位分配单分页列表请求（IF-WHS-LA-02）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "药库货位分配单分页列表 IF-WHS-LA-02")
public class PageLocationAllocationsRequest extends AbstractHealthPageRequest {

    /** 分配药库 purposeLocationId；0 表示可见全部药库。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "分配药库 purposeLocationId，0 表示全部可见药库")
    private Long purposeLocationId;

    /** 单据状态 SupplyStatus#getCode。 */
    @Schema(description = "单据状态 SupplyStatus#getCode")
    private String statusEnum;

    /** 申请时间起 applyTimeFrom。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "申请时间起")
    private LocalDateTime applyTimeFrom;

    /** 申请时间止 applyTimeTo。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "申请时间止")
    private LocalDateTime applyTimeTo;

    /** 侧栏单货位 locationStoreId（行源或目的 OR）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位 locationStoreId")
    private Long locationStoreId;

    /** 侧栏目的货位筛选 purposeLocationStoreId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏目的货位 purposeLocationStoreId")
    private Long purposeLocationStoreId;
}