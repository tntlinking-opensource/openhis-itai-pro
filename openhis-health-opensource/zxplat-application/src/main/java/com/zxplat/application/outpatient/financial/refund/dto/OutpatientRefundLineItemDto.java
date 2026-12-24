/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.refund.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 待执行退费明细行（IF-REF-03）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "待执行退费明细行")
public class OutpatientRefundLineItemDto {

    /** 收费明细主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "收费明细主键")
    private Long chargeItemId;

    /** 原支付主单主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "原支付主单主键")
    private Long paymentId;

    /** 收费明细状态 code。 */
    @Schema(description = "收费明细状态编码")
    private String chargeItemStatusEnum;

    /** 收费明细状态展示文案。 */
    @Schema(description = "收费明细状态展示文案")
    private String chargeItemStatusEnumText;

    /** 项目名称展示。 */
    @Schema(description = "项目名称展示")
    private String itemDisplayName;

    /** 行金额（拟退行为拟退额；待重收行为重收额；数量半退已按量拆开）。 */
    @Schema(description = "行金额（角色语义：拟退额或重收额）")
    private BigDecimal lineTotalAmount;

    /**
     * 行角色：{@code REFUNDING}=拟退；{@code RECHARGE}=半退保留待重收（执行侧再生后再结）。
     */
    @Schema(description = "行角色：REFUNDING 拟退 / RECHARGE 待重收")
    private String lineRoleEnum;

    /**
     * 本行展示数量（拟退=拟退量；待重收=保留量；项目半退整行时等于源数量）。
     */
    @Schema(description = "本行展示数量")
    private BigDecimal quantityValue;

    /**
     * 数量单位展示文案（目录单位槽优先，否则回落收费行 quantity_unit 原码；与医生站可退行同口径）。
     */
    @Schema(description = "数量单位展示文案")
    private String quantityUnit;
}
