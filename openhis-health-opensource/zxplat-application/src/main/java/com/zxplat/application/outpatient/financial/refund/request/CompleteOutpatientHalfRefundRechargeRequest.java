/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.refund.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 医保半退第二步·收口：收费窗正式结算成功后，自动再发并清待重收标记（IF-REF-07 complete）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "医保半退重收收口请求")
public class CompleteOutpatientHalfRefundRechargeRequest {

    /** 就诊主键。 */
    @NotNull(message = "encounterId 不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long encounterId;

    /** 原支付主单主键。 */
    @NotNull(message = "originalPaymentId 不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "原支付主单主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long originalPaymentId;

    /** 已正式结算的重开收费明细主键（须 SETTLED）。 */
    @NotEmpty(message = "rechargedChargeItemIds 不能为空")
    @Schema(description = "已重收收费明细主键列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Long> rechargedChargeItemIds;
}
