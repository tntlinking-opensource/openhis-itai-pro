/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.financial.paymentreconciliation.command;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 住院支付结算落账命令。 */
@Getter
@Setter
public class SettleInpatientPaymentCommand {
    /** 支付单主键 {@code fin_payment.id}。 */
    private Long paymentId;
    /** 渠道/业务结果枚举编码（与收银台 outcome 一致）。 */
    private String outcomeEnum;
    /** 本轮落账关联的医保结算凭证行。 */
    private List<PaymentYbSettlementItemCommand> ybSettlements;
    /**
     * 正式结算落账明细（对齐门诊）：含医保统筹/个账 + 个人现金；
     * 非空时覆盖草稿占位明细。
     */
    private List<PaymentDetailItemCommand> payReceiptDetails;
    /** 账单业务时间（住院结算日）。 */
    private LocalDateTime billDate;
    /**
     * 本笔折扣套餐编号；未用折扣时可空（与正常结算无区别）。
     */
    private String discountPackageBusNo;
    /**
     * 款员折率快照 (0,1]；金额模式或未打折时可空。
     */
    private BigDecimal cashierDiscountRate;
    /**
     * 本笔优惠合计（两路径均写）；未打折时可空。
     */
    private BigDecimal cashierDiscountAmount;
}
