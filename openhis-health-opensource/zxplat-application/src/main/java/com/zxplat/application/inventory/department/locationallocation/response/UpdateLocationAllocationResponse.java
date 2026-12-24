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
 * 编辑货位分配单响应（IF-DEP-LA-05）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "编辑货位分配单 IF-DEP-LA-05")
public class UpdateLocationAllocationResponse {

    /** 业务单号 busNo。 */
    @Schema(description = "业务单号 busNo")
    private String busNo;
}