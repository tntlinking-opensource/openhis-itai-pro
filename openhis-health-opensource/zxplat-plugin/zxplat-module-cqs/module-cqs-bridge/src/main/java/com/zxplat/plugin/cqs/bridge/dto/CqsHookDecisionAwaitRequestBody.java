/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 医生站 awaitDecision 入参。
 *
 * <p>Security 对该接口 permitAll：DeferredResult ASYNC 派发时常无 JWT/租户，
 * 故用完诊首包下发的 {@code awaitToken} 校验身份，勿依赖登录态 ThreadLocal。</p>
 */
@Getter
@Setter
public class CqsHookDecisionAwaitRequestBody {

    /** 完诊首包返回的待确认会话主键。 */
    private String decisionRequestId;

    /** 完诊首包返回的医生站 await 一次性令牌。 */
    private String awaitToken;
}
