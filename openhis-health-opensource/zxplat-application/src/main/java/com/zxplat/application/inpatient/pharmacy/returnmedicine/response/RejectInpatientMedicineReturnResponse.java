/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.returnmedicine.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;

/**
 * 住院驳回退药结果。
 */
@Data
@Schema(description = "住院驳回退药结果")
public class RejectInpatientMedicineReturnResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 是否驳回成功。 */
    @Schema(description = "是否成功")
    private Boolean success;

    /** 给药房页面的结果说明。 */
    @Schema(description = "结果说明")
    private String message;
}
