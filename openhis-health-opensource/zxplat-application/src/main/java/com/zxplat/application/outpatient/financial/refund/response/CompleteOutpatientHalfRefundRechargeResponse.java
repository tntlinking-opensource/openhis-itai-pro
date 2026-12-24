/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.refund.response;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 医保半退重收收口响应。
 */
@Data
@Accessors(chain = true)
@Schema(description = "医保半退重收收口响应")
public class CompleteOutpatientHalfRefundRechargeResponse {

    /** 是否收口成功。 */
    @Schema(description = "是否收口成功")
    private boolean success;

    /** 原支付主单主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "原支付主单主键")
    private Long originalPaymentId;
}
