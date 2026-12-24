/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.registration.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 医生列表请求。
 */
@Data
@Accessors(chain = true)
@Schema(description = "医生列表请求")
public class ListPractitionersRequest {

    /** 科室ID（业务字段）。 */
    @Schema(description = "科室ID")
    private Long organizationId;

    /**
     * 号源类型主键；传入时仅返回可接诊该号源的医师（改科室/医生弹窗与 BR-REG-014 同口径）。
     */
    @Schema(description = "号源类型ID（可选；传入则按医师可接诊号源收窄）")
    private Long healthcareServiceId;

    /** 检索关键字。 */
    @Schema(description = "关键字")
    private String keyword;
}
