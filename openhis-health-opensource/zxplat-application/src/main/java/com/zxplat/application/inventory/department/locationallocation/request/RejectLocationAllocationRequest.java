/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.locationallocation.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 驳回货位分配单请求（IF-DEP-LA-09）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "驳回货位分配 IF-DEP-LA-09", requiredProperties = {"busNo", "rejectReason"})
public class RejectLocationAllocationRequest {

    /** 业务单号 busNo。 */
    @NotBlank(message = "busNo 不能为空")
    @Schema(description = "业务单号 busNo", requiredMode = Schema.RequiredMode.REQUIRED)
    private String busNo;

    /** 驳回原因 rejectReason。 */
    @NotBlank(message = "驳回原因不能为空")
    @Schema(description = "驳回原因 rejectReason", requiredMode = Schema.RequiredMode.REQUIRED)
    private String rejectReason;
}