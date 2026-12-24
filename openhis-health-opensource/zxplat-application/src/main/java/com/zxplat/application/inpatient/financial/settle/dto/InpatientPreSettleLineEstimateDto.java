/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.settle.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 住院预结算行级基金报销估算（IF-IP-STL-05；仅参考）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院预结算行级基金报销估算")
public class InpatientPreSettleLineEstimateDto {

    /** 收费明细主键。 */
    @Schema(description = "收费明细 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long chargeItemId;

    /** 2301 自付比例（聚合后展示用；套餐多行可为空）。 */
    @Schema(description = "2301 自付比例（只读）")
    private BigDecimal ybSelfpayProp;

    /** 2301 符合政策范围金额合计（同 chargeItemId 多 feedetl 求和）。 */
    @Schema(description = "2301 符合政策范围金额（只读）")
    private BigDecimal ybInscpScpAmt;

    /** 2301 全自费金额合计。 */
    @Schema(description = "2301 全自费金额（只读）")
    private BigDecimal ybFulamtOwnpayAmt;

    /** 2301 先行自付合计。 */
    @Schema(description = "2301 先行自付金额（只读）")
    private BigDecimal ybPreselfpayAmt;

    /** 2301 超限价合计。 */
    @Schema(description = "2301 超限价金额（只读）")
    private BigDecimal ybOverlmtAmt;

    /** 行级基金报销估算金额：按权重分摊 fund_pay；仅参考。 */
    @Schema(description = "行级基金报销估算金额（参考）")
    private BigDecimal estimatedFundPay;

    /** 行级基金报销估算比例 = estimatedFundPay / 行金额；仅参考。 */
    @Schema(description = "行级基金报销估算比例（参考）")
    private BigDecimal estimatedFundRatio;
}
