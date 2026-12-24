/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.locationallocation.response;

import com.zxplat.framework.core.application.dto.OptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 药库货位分配页初始化响应（IF-WHS-LA-01）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "药库货位分配页初始化 IF-WHS-LA-01")
public class LoadLocationAllocationFormInitResponse {

    /** 药库下拉（须已启用货位）warehouseLocationOptions。 */
    @Schema(description = "药库下拉 warehouseLocationOptions")
    private List<OptionDto> warehouseLocationOptions;

    /** 入库项目类型 inboundItemTableTypeOptions。 */
    @Schema(description = "入库项目类型 inboundItemTableTypeOptions")
    private List<OptionDto> inboundItemTableTypeOptions;

    /** 状态下拉 statusOptions。 */
    @Schema(description = "状态下拉 statusOptions")
    private List<OptionDto> statusOptions;

    /** 药师下拉 pharmacistOptions。 */
    @Schema(description = "药师下拉 pharmacistOptions")
    private List<OptionDto> pharmacistOptions;

    /** 库管下拉 warehouseKeeperOptions。 */
    @Schema(description = "库管下拉 warehouseKeeperOptions")
    private List<OptionDto> warehouseKeeperOptions;
}