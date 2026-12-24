/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.returnmedicine.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 住院驳回退药请求。药房对待退药填写原因并驳回，不确认实物退回。
 */
@Data
@Schema(description = "住院驳回退药请求", requiredProperties = {"items", "rejectReasonText"})
public class RejectInpatientMedicineReturnRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 待驳回的退药发放行，须仍为待退药。 */
    @Schema(description = "待驳回退药发放行列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "请选择要驳回的药品")
    @Valid
    private List<InpatientReturnMedicineItemRequest> items;

    /** 驳回原因，回显到护士站退药列表。 */
    @Schema(description = "驳回原因", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "请填写驳回原因")
    private String rejectReasonText;
}
