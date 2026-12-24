/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * POST 本机 WPF {@code /hook-notify} 载荷。
 */
@Getter
@Setter
public class CqsWpfHookNotifyBody {

    /** CQS 院点主键。 */
    private Long siteId;

    /** 预检报告号。 */
    private Long reportId;

    /** 放行建议。 */
    private String gateAdvice;

    /** 幂等键回显。 */
    private String idempotencyKey;

    /**
     * 待确认会话主键；非空表示决策模式（继续完诊 / 返回调整）。
     *
     * <p>空则兼容旧「知道了」火后提示（本切片 SuggestUpload 不再 notify）。</p>
     */
    private String decisionRequestId;

    /** 一次性明文令牌（仅本通道下发）。 */
    private String decisionToken;

    /** 确认截止 epoch 毫秒。 */
    private Long decisionExpiresAt;

    /**
     * OpenHIS 环回 BaseURL，WPF 拼 {@code /api/app/cqsHookCompleteDecision/confirm|decline}。
     */
    private String confirmBaseUrl;
}
