/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.payment.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 落账后可改自付渠道行（金额只读；仅允许换渠道码）。
 */
@Getter
@Setter
public class RevisableSelfPayChannelRowDto {

    /** 支付明细主键。 */
    private Long detailId;

    /** 当前支付渠道 code。 */
    private String payChannelCode;

    /** 当前支付渠道展示名。 */
    private String payChannelDisplay;

    /** 明细金额（元；只读，禁止前端改）。 */
    private BigDecimal amount;
}
