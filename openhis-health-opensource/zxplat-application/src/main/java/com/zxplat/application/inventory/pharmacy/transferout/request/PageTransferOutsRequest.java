/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.pharmacy.transferout.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 药房调出单分页列表请求（IF-PHA-TR-02）。
 *
 * <p>分页与关键字字段继承 {@link AbstractHealthPageRequest}（B.10.11：对外 {@code pageNo} 为 1-based）。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
public class PageTransferOutsRequest extends AbstractHealthPageRequest {

    /** 源药房主键，0 表示机构内全部可见药库。 */
    @Schema(description = "源药房主键，0 表示机构内全部可见药库")
    private Long sourceLocationId;

    /** 目的位置筛选。 */
    @Schema(description = "目的位置筛选")
    private Long purposeLocationId;

    /** 状态 SupplyStatus#getCode。 */
    @Schema(description = "状态 SupplyStatus#getCode")
    private String statusEnum;

    /** 申请时间起。 */
    @Schema(description = "申请时间起")
    private LocalDateTime applyTimeFrom;

    /** 申请时间止。 */
    @Schema(description = "申请时间止")
    private LocalDateTime applyTimeTo;

    /**
     * 供应类型持久化身份筛选；若传入则须为药房调出 {@link com.zxplat.domain.share.enums.SupplyType#PHARMACY_TRANSFER_OUT} 的
     * {@code getCode()}，否则参数门禁拒绝。
     */
    @Schema(description = "单据类型，须为 PHARMACY_TRANSFER_OUT")
    /** 单据类型，须为 PHARMACY_TRANSFER_OUT。 */
    private String typeEnum;
    /** 侧栏单货位（行源或目的 OR）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位 locationStoreId")
    private Long locationStoreId;

    /** 侧栏货位筛选：目的货位主键；空表示不限（遗留）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位筛选：目的货位主键；空表示不限")
    private Long purposeLocationStoreId;
    /** 侧栏货位筛选：源货位主键；空表示不限。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "侧栏货位筛选：源货位主键；空表示不限")
    private Long sourceLocationStoreId;
}
