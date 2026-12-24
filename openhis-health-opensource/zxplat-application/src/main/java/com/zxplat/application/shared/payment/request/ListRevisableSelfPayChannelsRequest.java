/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.payment.request;

import lombok.Getter;
import lombok.Setter;

/**
 * 查询落账后可改自付渠道行请求（共享 IF）。
 */
@Getter
@Setter
public class ListRevisableSelfPayChannelsRequest {

    /** 支付主单主键（须已 SUCCESS）。 */
    private Long paymentId;
}
