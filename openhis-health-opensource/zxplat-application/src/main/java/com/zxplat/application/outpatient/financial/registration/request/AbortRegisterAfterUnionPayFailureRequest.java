/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.registration.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 医保 2207 后银联明确失败：冲正医保并整单撤销待挂号。
 */
@Data
@Accessors(chain = true)
@Schema(description = "银联失败后整单撤销挂号请求")
public class AbortRegisterAfterUnionPayFailureRequest {

    /** 待撤销的门诊就诊 ID。 */
    @Schema(description = "就诊ID")
    private Long encounterId;

    /** 支付草稿主键（扫码前 2207 所挂草稿）。 */
    @Schema(description = "支付草稿ID")
    private Long paymentDraftId;

    /** 撤销原因（审计）；空则用默认文案。 */
    @Schema(description = "撤销原因")
    private String cancelReason;
}
