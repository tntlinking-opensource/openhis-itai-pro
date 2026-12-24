/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.web;

import com.zxplat.domain.share.constants.CqsHookConstants;
import com.zxplat.framework.core.application.dto.Result;
import com.zxplat.plugin.cqs.bridge.decision.CqsHookPendingCompleteRegistry;
import com.zxplat.plugin.cqs.bridge.decision.CqsHookPendingCompleteSession;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookDecisionAwaitRequestBody;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookDecisionAwaitResponseBody;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookDecisionTokenRequestBody;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;

/**
 * 完诊合规确认伴侣 API。
 *
 * <ul>
 *   <li>{@code confirm}/{@code decline}：WPF 环回令牌调用（Security permitAll）</li>
 *   <li>{@code awaitDecision}：医生站 DeferredResult 长等待（permitAll + awaitToken；避 ASYNC 丢 JWT）</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/app/cqsHookCompleteDecision")
@RequiredArgsConstructor
public class CqsHookCompleteDecisionController {

    private final CqsHookPendingCompleteRegistry registry;

    /**
     * WPF「继续完诊」：Waiting → Continue，唤醒医生站 await（不写 HIS）。
     *
     * @param body 会话主键 + 明文令牌
     * @return 业务 Result
     */
    @PostMapping("/confirm")
    public Result<Void> confirm(@RequestBody CqsHookDecisionTokenRequestBody body) {
        if (body == null) {
            return Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "请求体为空");
        }
        return registry.markContinue(body.getDecisionRequestId(), body.getToken());
    }

    /**
     * WPF「返回调整」：Waiting → Declined，唤醒医生站 await。
     *
     * @param body 会话主键 + 明文令牌
     * @return 业务 Result
     */
    @PostMapping("/decline")
    public Result<Void> decline(@RequestBody CqsHookDecisionTokenRequestBody body) {
        if (body == null) {
            return Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "请求体为空");
        }
        return registry.markDeclined(body.getDecisionRequestId(), body.getToken());
    }

    /**
     * 医生站单次长等待：挂起至 WPF 决策或令牌到期（DeferredResult 推送终态）。
     *
     * <p>入参须带完诊首包的 {@code awaitToken}；本接口 permitAll，不依赖 ASYNC 派发时的 JWT/租户。</p>
     *
     * @param body 待确认会话主键 + await 令牌
     * @return DeferredResult；超时返回 Expired 文案
     */
    @PostMapping("/awaitDecision")
    public DeferredResult<Result<CqsHookDecisionAwaitResponseBody>> awaitDecision(
            @RequestBody CqsHookDecisionAwaitRequestBody body) {
        if (body == null || !StringUtils.hasText(body.getDecisionRequestId())) {
            DeferredResult<Result<CqsHookDecisionAwaitResponseBody>> bad = new DeferredResult<>(1L);
            bad.setResult(Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "decisionRequestId 不能为空"));
            return bad;
        }
        if (!StringUtils.hasText(body.getAwaitToken())) {
            DeferredResult<Result<CqsHookDecisionAwaitResponseBody>> bad = new DeferredResult<>(1L);
            bad.setResult(Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "awaitToken 不能为空"));
            return bad;
        }
        String decisionRequestId = body.getDecisionRequestId().trim();
        CqsHookPendingCompleteSession session =
                registry.requireValidAwaitTokenSession(decisionRequestId, body.getAwaitToken());
        if (session == null) {
            DeferredResult<Result<CqsHookDecisionAwaitResponseBody>> missing = new DeferredResult<>(1L);
            missing.setResult(Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "合规确认会话不存在或令牌无效"));
            return missing;
        }

        long remainingMs = session.getExpiresAtEpochMs() - System.currentTimeMillis()
                + CqsHookConstants.DECISION_AWAIT_SKEW_MS;
        if (remainingMs < 1_000L) {
            remainingMs = 1_000L;
        }

        // 业务：超时与 WPF 未点选对齐为 Expired，医生站可展示明确文案
        CqsHookDecisionAwaitResponseBody expiredBody = new CqsHookDecisionAwaitResponseBody();
        expiredBody.setDecisionRequestId(decisionRequestId);
        expiredBody.setStatus(CqsHookConstants.PENDING_STATUS_EXPIRED);
        expiredBody.setGateAdvice(session.getGateAdvice());
        expiredBody.setReportId(session.getReportId());
        expiredBody.setMessage("合规确认超时，未完诊，请重新完诊");
        DeferredResult<Result<CqsHookDecisionAwaitResponseBody>> deferred =
                new DeferredResult<>(remainingMs, Result.success(expiredBody));

        boolean attached = registry.attachAwait(decisionRequestId, deferred);
        if (!attached) {
            deferred.setResult(Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "合规确认会话不存在或已结束"));
        }
        return deferred;
    }
}
