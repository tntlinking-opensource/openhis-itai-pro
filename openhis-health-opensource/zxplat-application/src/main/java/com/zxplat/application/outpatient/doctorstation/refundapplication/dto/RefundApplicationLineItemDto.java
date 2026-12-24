/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.refundapplication.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * IF-DRA-03：提交体单行（支付锚点 + 收费行锚点 + 本单退费标记；数量半退可带拟退量）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "门诊医生站-申请退费-提交行")
public class RefundApplicationLineItemDto {

    /** 支付锚点（与 IF-DRA-01 返回成套）。 */
    @NotNull(message = "支付流水标识不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "支付锚点（与 IF-DRA-01 返回成套）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long paymentId;

    /** 收费行锚点。 */
    @NotNull(message = "收费明细标识不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "收费行锚点", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long chargeItemId;

    /**
     * 本单退费：{@code true}=拟退（整行或数量半退的拟退量）；{@code false}=项目半退整行保留重开。
     */
    @NotNull(message = "本单退费标记不能为空")
    @Schema(description = "本单退费：true 拟退；false 保留并重开账单", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean refundForCurrentBill;

    /**
     * 数量半退拟退数量（正数）；仅 {@code refundForCurrentBill=true} 时有效。
     * 空或等于源行数量=整行拟退；小于源行数量时后端按剩余量重开保留行。
     */
    @Schema(description = "数量半退拟退数量；空=整行拟退")
    private BigDecimal refundQuantity;
}
