/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.registration.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 银联失败后整单撤销挂号响应。
 */
@Data
@Accessors(chain = true)
@Schema(description = "银联失败后整单撤销挂号响应")
public class AbortRegisterAfterUnionPayFailureResponse {

    /** 撤销后的就诊状态（应为 {@code ENTERED_IN_ERROR}）。 */
    @Schema(description = "就诊状态")
    private String encounterStatus;

    /** 是否已向医保平台撤销挂号登记（2202）。 */
    @Schema(description = "是否已撤销医保平台挂号（2202）")
    private Boolean insurancePlatformRevoked;

    /** 窗口提示文案。 */
    @Schema(description = "提示文案")
    private String message;
}
