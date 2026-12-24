/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.refundapplication.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * IF-DRA-01：可退账单候选行（按支付分组展示）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "门诊医生站-申请退费-可退账单行")
public class RefundableChargeLineItemDto {

    /** 支付锚点。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "支付锚点")
    private Long paymentId;

    /** 支付业务号展示。 */
    @Schema(description = "支付业务号展示")
    private String paymentBusNo;

    /** 支付状态枚举码（PaymentStatus#getCode()）。 */
    @Schema(description = "支付状态枚举码（PaymentStatus#getCode()）")
    private String paymentStatusEnum;

    /** 支付状态展示文案。 */
    @Schema(description = "支付状态展示文案")
    private String paymentStatusEnumText;

    /** 收费明细主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 收费行锚点。 */
    @Schema(description = "收费行锚点")
    private Long chargeItemId;

    /** 就诊主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 就诊主键。 */
    @Schema(description = "就诊主键")
    private Long encounterId;

    /** 业务来源表名（与 adm_charge_item.service_table 一致）。 */
    @Schema(description = "业务来源表名（与 adm_charge_item.service_table 一致）")
    private String serviceTable;

    /** 上游业务主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 业务来源主键。 */
    @Schema(description = "业务来源主键")
    private Long serviceId;

    /** 收费明细状态枚举码（ChargeItemStatus#getCode()）。 */
    @Schema(description = "收费明细状态枚举码（ChargeItemStatus#getCode()）")
    private String chargeItemStatusEnum;

    /** 收费明细状态展示文案。 */
    @Schema(description = "收费明细状态展示文案")
    private String chargeItemStatusEnumText;

    /** 收费项退费状态展示文案（BR-DRA-002）。 */
    @Schema(description = "收费项退费状态展示文案（BR-DRA-002）")
    private String refundStatusText;

    /** 收费项名称摘要。 */
    @Schema(description = "收费项名称摘要")
    private String itemDisplayName;

    /** 计价数量。 */
    @Schema(description = "计价数量")
    private BigDecimal quantity;

    /**
     * 申请退费拟退量（数量半退落库字段）。
     *
     * <p>仅 {@code REFUNDING} 行可能非空：有值且小于原量=数量半退；空=整行拟退。
     * 供撤销态弹窗只读回显「当时退了多少」。</p>
     */
    @Schema(description = "申请拟退量；空=整行拟退")
    private BigDecimal requestedRefundQuantity;

    /** 数量单位展示（如克/盒；由目录单位槽解析，供退费弹窗数量列拼接）。 */
    @Schema(description = "数量单位展示")
    private String quantityUnit;

    /** 行金额（与收费明细总价口径一致）。 */
    @Schema(description = "行金额（与收费明细总价口径一致）")
    private BigDecimal lineTotalAmount;

    /** 分组排序键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 用于前端稳定分组排序（典型取 paymentId）。 */
    @Schema(description = "用于前端稳定分组排序（典型取 paymentId）")
    private Long paymentGroupSortKey;
}
