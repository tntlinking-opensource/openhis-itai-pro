/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.payment.response;

import lombok.Getter;
import lombok.Setter;

/**
 * 落账后改自付渠道码响应。
 */
@Getter
@Setter
public class ReviseSelfPayChannelCodesResponse {

    /** 支付主单主键。 */
    private Long paymentId;

    /** 实际更新的明细行数。 */
    private Integer revisedCount;
}
