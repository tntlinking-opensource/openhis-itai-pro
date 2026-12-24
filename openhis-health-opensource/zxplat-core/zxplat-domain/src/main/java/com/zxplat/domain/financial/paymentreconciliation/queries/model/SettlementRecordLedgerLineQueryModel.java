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
 * 门住结算台账单笔结算投影（DM-FIN-002 §6.2.21；AS-RPT-018）。
 *
 * <p>仅支付主表锚点；fin_type 折后与医保桥接由应用层 Enrich。</p>
 */
@Getter
@Setter
public class SettlementRecordLedgerLineQueryModel {

    /** 结算主键。 */
    private Long paymentId;

    /** 结算单号。 */
    private String paymentNo;

    /** 就诊主键。 */
    private Long encounterId;

    /** 患者主键。 */
    private Long patientId;

    /** 支付状态 code（SUCCESS / REFUNDED）。 */
    private String statusEnumCode;

    /** 业务类型 code（OUTPATIENT_CLINIC / INPATIENT_CLINIC）。 */
    private String kindEnumCode;

    /** 结算时间（bill_date）。 */
    private LocalDateTime billDate;

    /** 合同/费用性质业务号。 */
    private String contractNo;

    /** 收费员。 */
    private Long entererId;

    /** 医生。 */
    private Long practitionerId;

    /** 账户。 */
    private Long accountId;

    /** 收费项快照原文。 */
    private String chargeItemIds;

    /** 交款额。 */
    private BigDecimal tenderedAmount;

    /** 退回/找零额。 */
    private BigDecimal returnedAmount;

    /** 展示额。 */
    private BigDecimal displayAmount;

    /** 优惠合计（支付头）。 */
    private BigDecimal cashierDiscountAmount;

    /** 交账头；可空；本读路径不过滤是否已交账。 */
    private Long cashierSettlementId;

    /** 逆向关联原单；正向结算可空。 */
    private Long relationId;
}
