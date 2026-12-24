/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.financial.paymentreconciliation.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 落账后改自付渠道：单行目标（仅换 {@code pay_enum}，金额不动）。
 */
@Getter
@Setter
public class ReviseSelfPayChannelItemCommand {

    /** 支付明细主键 {@code fin_payment_rec_detail.id}。 */
    private Long detailId;

    /**
     * 目标支付渠道 code（可落库用户可选：CASH/WECHAT/ALIPAY/BANK_CARD；禁止 SCAN_PAY）。
     */
    private String payChannelCode;
}
