/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 医生站 awaitDecision 唤醒体。
 */
@Getter
@Setter
public class CqsHookDecisionAwaitResponseBody {

    /** 会话主键。 */
    private String decisionRequestId;

    /**
     * 终态：Continue / Declined / Expired（见 {@code CqsHookConstants.PENDING_STATUS_*}）。
     */
    private String status;

    /** 放行建议快照。 */
    private String gateAdvice;

    /** 报告号。 */
    private Long reportId;

    /** 给人看的说明（超时/返回调整）。 */
    private String message;
}
