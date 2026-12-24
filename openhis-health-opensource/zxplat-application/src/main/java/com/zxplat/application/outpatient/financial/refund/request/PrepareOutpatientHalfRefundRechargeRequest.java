/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.refund.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 医保半退第二步·准备：仅系统自动重开保留项为待收（IF-REF-07 prepare）。
 *
 * <p>读卡预结算/正式结算走收费同构 IF-OPC-06/07 与确认收费弹窗；禁止本请求内嵌收费。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "医保半退重收准备请求（仅自动重开）")
public class PrepareOutpatientHalfRefundRechargeRequest {

    /** 就诊主键。 */
    @NotNull(message = "encounterId 不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long encounterId;

    /** 原支付主单主键（半退第一步冲退的原单）。 */
    @NotNull(message = "originalPaymentId 不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "原支付主单主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long originalPaymentId;
}
