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
 * 删除货位分配单响应（IF-DEP-LA-10）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "删除货位分配 IF-DEP-LA-10")
public class RemoveLocationAllocationResponse {

    /** 是否删除成功 success。 */
    @Schema(description = "是否删除成功 success")
    private Boolean success;
}