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

import java.util.List;

/**
 * 医保半退重收准备响应：已重开待收行，供前端走收费同构预结算弹窗。
 */
@Data
@Accessors(chain = true)
@Schema(description = "医保半退重收准备响应")
public class PrepareOutpatientHalfRefundRechargeResponse {

    /** 是否准备成功。 */
    @Schema(description = "是否准备成功")
    private boolean success;

    /** 原支付主单主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "原支付主单主键")
    private Long originalPaymentId;

    /** 自动重开后的待收（或已结）收费明细主键。 */
    @Schema(description = "重开收费明细主键列表")
    private List<Long> rechargedChargeItemIds;

    /**
     * 费用性质合同主键（由原支付 contract_no 解析）；前端读卡/预结算用。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "原支付费用性质合同主键")
    private Long contractId;
}
