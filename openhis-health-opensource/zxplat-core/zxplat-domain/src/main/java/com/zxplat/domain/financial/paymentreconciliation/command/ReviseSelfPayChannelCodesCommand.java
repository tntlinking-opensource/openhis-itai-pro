/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.financial.paymentreconciliation.command;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 落账后改自付渠道码命令（DM-FIN-002 §6.1.15 / BR-PMR-018）。
 *
 * <p>请求行须与当前可改自付明细一一对应；禁止增删笔数或改金额。</p>
 */
@Getter
@Setter
public class ReviseSelfPayChannelCodesCommand {

    /** 支付主单主键。 */
    private Long paymentId;

    /** 可改自付行的目标渠道映射（detailId + 新 payChannelCode）。 */
    private List<ReviseSelfPayChannelItemCommand> items;
}
