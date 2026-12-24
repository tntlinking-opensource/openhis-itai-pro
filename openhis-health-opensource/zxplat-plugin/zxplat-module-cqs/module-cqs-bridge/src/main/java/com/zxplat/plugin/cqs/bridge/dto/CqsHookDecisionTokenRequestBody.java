/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * WPF confirm / decline 入参（环回令牌，无需医生 JWT）。
 */
@Getter
@Setter
public class CqsHookDecisionTokenRequestBody {

    /** 待确认会话主键。 */
    private String decisionRequestId;

    /** notify 下发的明文令牌。 */
    private String token;
}
