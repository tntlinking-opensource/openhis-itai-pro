/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.payment.request;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 落账后改自付渠道码请求（共享 IF；委托 DM-FIN-002 {@code reviseSelfPayChannelCodes}）。
 */
@Getter
@Setter
public class ReviseSelfPayChannelCodesRequest {

    /** 支付主单主键。 */
    private Long paymentId;

    /** 可改自付行的目标渠道映射（须与当前可改行一一对应）。 */
    private List<ReviseSelfPayChannelItemRequest> items;
}
