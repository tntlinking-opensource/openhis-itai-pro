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
import java.util.List;

/**
 * 按原支付分组的待执行退费明细（IF-REF-03）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "按原支付分组的待执行退费明细")
public class OutpatientRefundPaymentGroupDto {

    /** 原支付主单主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "原支付主单主键")
    private Long paymentId;

    /** 支付业务号。 */
    @Schema(description = "支付业务号")
    private String paymentBusNo;

    /** 支付状态 code。 */
    @Schema(description = "支付状态编码")
    private String paymentStatusEnum;

    /** 支付状态展示文案。 */
    @Schema(description = "支付状态展示文案")
    private String paymentStatusEnumText;

    /**
     * 原支付收款人（收费员）医务人员主键，对应 {@code fin_payment_reconciliation.enterer_id}
     *（**BR-OPC-016**；JSON 字段名 {@code entererUserId} 为历史命名，值非 zxplat_users.id）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "原支付收款人医务人员主键（enterer_id）")
    private Long entererUserId;

    /** 原支付收款人姓名（经医务人员主档解析，无法关联时为空）。 */
    @Schema(description = "原支付收款人姓名")
    private String collectorName;

    /**
     * 半退标记：待执行时同支付既有拟退又有保留源；已退费页签有半退再生叶（已重收/待再收）时亦为 true。
     */
    @Schema(description = "是否半退（含已退费页签已重收叶）")
    private boolean halfRefundOnPayment;

    /**
     * 拟退/已退行。
     *
     * <p>待执行：{@code REFUNDING}；已退费：快照内全部 {@code REFUNDED} 源行（含半退保留源，
     * 便于回看当时冲退项目；保留再生叶另见 {@link #preservedLines}）。</p>
     */
    @Schema(description = "拟退/已退行列表")
    private List<OutpatientRefundLineItemDto> refundingLines;

    /**
     * 半退保留/已重收行。
     *
     * <p>待执行：保留源 {@code SETTLED}（或历史脏数据 {@code PLANNED}）；
     * 已退费：再生叶再结后多为 {@code SETTLED}（文案「已重收」）。</p>
     */
    @Schema(description = "保留/已重收行列表")
    private List<OutpatientRefundLineItemDto> preservedLines;

    /**
     * 拟退/已退合计（{@link #refundingLines} 金额之和；数量半退待执行口径为拟退量对应金额）。
     *
     * <p>已退费半退：等于原支付冲退全额（含保留源）；净退由前端用本字段减 {@link #rechargeAmount}。
     * 半退资金侧仍整单冲退原支付，见渠道分桶字段。</p>
     */
    @Schema(description = "拟退/已退合计金额")
    private BigDecimal refundableAmount;

    /**
     * 待重收/已重收合计（{@link #preservedLines} 金额之和；无半退时为 0）。
     */
    @Schema(description = "待重收/已重收合计金额")
    private BigDecimal rechargeAmount;

    /**
     * 原支付落库渠道码（{@code fin_payment_rec_detail.pay_enum} 去重）；
     * 供前端判定是否可能银联原路退，现金等仅含 {@code CASH} 时不查 BPC。
     */
    @Schema(description = "原支付落库渠道码列表")
    private List<String> originalPayChannelCodes;

    /**
     * 原支付方式展示文案（由 {@link #originalPayChannelCodes} 经 {@code PaymentChannel#getDisplay()} 拼装，
     * 顿号分隔；不含 {@code DISCOUNT} 旁证；无渠道时为空）。
     * 供退费明细表「支付方式」列只读展示。
     */
    @Schema(description = "原支付方式展示文案")
    private String originalPayChannelDisplayText;

    /** 原支付医保统筹金额（{@code INSURANCE_FUND} 分桶合计；无则为 0）。 */
    @Schema(description = "原支付医保统筹金额")
    private BigDecimal ybFundPaySumamt;

    /** 原支付医保个账金额（{@code INSURANCE_ACCT} 分桶合计；无则为 0）。 */
    @Schema(description = "原支付医保个账金额")
    private BigDecimal ybAcctPay;

    /** 原支付自付渠道合计（现金/微信等用户可选渠道；无则为 0）。 */
    @Schema(description = "原支付自付渠道合计")
    private BigDecimal selfPayAmount;

    /**
     * 原支付是否存在医保正式结算桥表事实（与 IF-REF-05 {@code hadInsuranceSettlement} 同源）。
     *
     * <p>半退时前端据此区分「医保拆两步全退」与「自费同事务再结」进度文案；禁止仅用统筹/个账金额猜测。</p>
     */
    @Schema(description = "原支付是否存在医保结算事实")
    private Boolean hadInsuranceSettlement;

    /**
     * 医保半退第一步已完成、第二步重收未做：款台应展示「重收」并带出待重收保留源。
     *
     * <p>真源为对应逆向单 {@code issuer_enum} 待重收标记；与 {@link #hadInsuranceSettlement} 同时为真时才点重收。</p>
     */
    @Schema(description = "是否医保半退待重收（款台第二步）")
    private Boolean pendingHalfRefundRecharge;

    /**
     * 原支付费用性质合同主键（由 {@code contract_no} 解析）；医保半退重收读卡/1101 用。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "原支付费用性质合同主键")
    private Long insuranceContractId;
}
