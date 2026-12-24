/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.locationallocation.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 审批同意货位分配单响应（IF-DEP-LA-08）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "审批同意货位分配 IF-DEP-LA-08")
public class AgreeLocationAllocationResponse {

    /** 业务单号 busNo。 */
    @Schema(description = "业务单号 busNo")
    private String busNo;

    /** 同意后状态 SupplyStatus#getCode。 */
    @Schema(description = "同意后状态 statusEnum")
    private String statusEnum;
}