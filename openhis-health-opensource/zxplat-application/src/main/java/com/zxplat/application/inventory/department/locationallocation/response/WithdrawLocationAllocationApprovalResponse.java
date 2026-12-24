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
 * 撤回货位分配审批响应（IF-DEP-LA-07）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "撤回货位分配审批 IF-DEP-LA-07")
public class WithdrawLocationAllocationApprovalResponse {

    /** 是否成功 success。 */
    @Schema(description = "是否成功 success")
    private Boolean success;

    /** 撤回后状态 statusEnum。 */
    @Schema(description = "撤回后状态 statusEnum")
    private String statusEnum;
}