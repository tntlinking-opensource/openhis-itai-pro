/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.decision;

import com.zxplat.domain.share.constants.CqsHookConstants;
import com.zxplat.framework.core.application.dto.Result;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookDecisionAwaitResponseBody;
import java.util.concurrent.atomic.AtomicReference;
import lombok.Getter;
import lombok.Setter;
import org.springframework.web.context.request.async.DeferredResult;

/**
 * 门诊完诊「等 WPF 决策」内存会话。
 *
 * <p>生命周期：签发 Waiting → WPF Continue/Declined 或到期 Expired →
 * 医生站二次完诊消费 Continue → Consumed。</p>
 */
@Getter
@Setter
public class CqsHookPendingCompleteSession {

    /** 会话主键（对外 decisionRequestId）。 */
    private String decisionRequestId;

    /** 明文一次性令牌（仅经 hook-notify 发给 WPF；仓内另存 hash）。 */
    private String tokenPlain;

    /** 令牌 SHA-256 hex，供 confirm/decline 校验。 */
    private String tokenHash;

    /**
     * 医生站 await 明文令牌（仅经完诊首包回传前端一次；仓内另存 hash）。
     *
     * <p>与 WPF 环回令牌分离：awaitDecision 走 DeferredResult ASYNC 派发时
     * JWT/租户上下文常丢失，故用本令牌 + Security permitAll，避免 401/TENANT_REQUIRED 把 Vue 踢回登录。</p>
     */
    private String awaitTokenPlain;

    /** 医生站 await 令牌 SHA-256 hex。 */
    private String awaitTokenHash;

    /** 就诊主键。 */
    private Long encounterId;

    /** 操作人主键。 */
    private Long operatorId;

    /** 租户主键（签发时快照；二次完诊走医生登录态，本字段仅审计）。 */
    private Long tenantId;

    /** CQS 报告号。 */
    private Long reportId;

    /** 放行建议快照。 */
    private String gateAdvice;

    /** 截止 epoch 毫秒。 */
    private long expiresAtEpochMs;

    /** 会话状态，见 {@link CqsHookConstants} PENDING_STATUS_*。 */
    private volatile String status = CqsHookConstants.PENDING_STATUS_WAITING;

    /**
     * 医生站 awaitDecision 挂起句柄；WPF 回写或超时时 setResult 唤醒。
     *
     * <p>使用 AtomicReference 保证「注册 await」与「confirm 唤醒」竞态下至多一次 setResult。</p>
     */
    private final AtomicReference<DeferredResult<Result<CqsHookDecisionAwaitResponseBody>>> awaiter =
            new AtomicReference<>();
}
