/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.returntowarehouse.response;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.inventory.department.returntowarehouse.dto.ReturnableStockInLineDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 从已同意科室入库单拉取的退库新建/编辑预填数据（IF-DEP-RTW-13）。
 *
 * <p>{@code originalBusNo} 与 {@code stockInBusNo} 均指向来源入库单号。
 * 库位语义：{@code sourceLocationId}=入库目的科室药房；{@code purposeLocationId}=入库来源药库（退入药库）。</p>
 */
@Getter
@Setter
public class GetLinkableStockInDetailResponse {

    /** 来源单号 originalBusNo。 */
    @Schema(description = "来源单号 originalBusNo")
    private String originalBusNo;

    /** 入库单号 stockInBusNo。 */
    @Schema(description = "入库单号 stockInBusNo")
    private String stockInBusNo;

    /**
     * 退库源科室药房：取入库单头行 {@code purposeLocationId}。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "源科室药房 sourceLocationId")
    private Long sourceLocationId;

    /**
     * 退入药库：取入库单头行 {@code sourceLocationId}；为空时前端留空由用户选择。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "目的药库 purposeLocationId")
    private Long purposeLocationId;

    /**
     * 退库源科室药房货位：取入库单头 {@code purpose_location_store_id}，未启用货位时为空。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "源货位主键 sourceLocationStoreId")
    private Long sourceLocationStoreId;

    /**
     * 退入药库货位：取入库单头 {@code source_location_store_id}，未启用货位时为空。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "目的货位主键 purposeLocationStoreId")
    private Long purposeLocationStoreId;

    /** 供应商 supplierId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "供应商 supplierId")
    private Long supplierId;

    /** 供应类别 categoryEnum。 */
    @Schema(description = "供应类别 categoryEnum")
    private String categoryEnum;

    /** 经手人 practitionerId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "经手人 practitionerId")
    private Long practitionerId;

    /** 可退明细 lines。 */
    @Schema(description = "可退明细 lines")
    private List<ReturnableStockInLineDto> lines;
}
