/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.financial.paymentreconciliation.queries.model;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 门诊费用明细：单条 chargeItem 关联的 payment 读上下文（DM-FIN-002 §6.2.17～6.2.18；AS-OP-FIN-005 **BR-OP-FDT-011**）。
 */
@Getter
@Setter
public class OutpatientFeeDetailPaymentContextQueryModel {

    /** 收费明细主键。 */
    private Long chargeItemId;

    /** 支付流水主键。 */
    private Long paymentId;

    /** 就诊主键（payment.encounter_id）。 */
    private Long encounterId;

    /** 结算业务时间（payment.bill_date）。 */
    private LocalDateTime billDate;

    /** 收费人（payment.enterer_id）。 */
    private Long cashierId;

    /** 是否退费 payment（status=REFUNDED）。 */
    private Boolean refundPayment;

    /**
     * 本 payment 快照内各 chargeItem {@code |total_price|} 之和（医保占比分母）。
     */
    private BigDecimal paymentSnapshotAbsAmountTotal;

    /**
     * 已确认医保结算的基金+个账合计（无医保时为 0）。
     */
    private BigDecimal ybFundAndAcctTotal;

    /**
     * 本笔优惠合计（读侧已解析：优先 Σ DISCOUNT 旁证，否则支付头 {@code cashier_discount_amount}）。
     *
     * <p>与日结 {@code BR-OP-DCL-031} 同口径。折率路径=行优惠之和；金额/抹零路径=整单抹零额
     * （行价不改、**禁止摊行**，见 BR-OPC-029）。报表仅用于页脚/就诊块优惠合计：按 paymentId 去重加总；
     * 禁止拆到明细行。</p>
     */
    private BigDecimal cashierDiscountAmount;
}
