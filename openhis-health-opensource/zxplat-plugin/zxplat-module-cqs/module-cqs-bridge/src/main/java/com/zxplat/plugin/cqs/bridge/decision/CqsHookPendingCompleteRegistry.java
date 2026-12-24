/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.decision;

import com.zxplat.domain.share.constants.CqsHookConstants;
import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookDecisionPort;
import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookSummary;
import com.zxplat.framework.core.application.dto.Result;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import com.zxplat.plugin.cqs.bridge.config.CqsHookProperties;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookDecisionAwaitResponseBody;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.async.DeferredResult;

/**
 * 门诊完诊合规确认内存仓 + 决策令牌 Port 实现。
 *
 * <p>单机进程内 ConcurrentHashMap；院内部署 OpenHIS 与 WPF 同机联调场景足够。
 * 多实例需外置存储（本切片不做）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CqsHookPendingCompleteRegistry implements OutpatientCompleteHookDecisionPort {

    private final CqsHookProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentHashMap<String, CqsHookPendingCompleteSession> sessions =
            new ConcurrentHashMap<>();

    /**
     * 签发 Waiting 会话，供 notify WPF 与医生站 await。
     *
     * @param encounterId 就诊主键
     * @param operatorId  操作人
     * @param summary     Hook 摘要（取 reportId / gateAdvice）
     * @return 新会话（含明文 token）；入参不全时 null
     */
    public CqsHookPendingCompleteSession createWaiting(
            Long encounterId, Long operatorId, OutpatientCompleteHookSummary summary) {
        // Gate：缺就诊或摘要无法关联报告则不发令牌
        if (encounterId == null || summary == null || summary.getReportId() == null) {
            return null;
        }
        this.purgeExpiredQuietly();

        CqsHookPendingCompleteSession session = new CqsHookPendingCompleteSession();
        session.setDecisionRequestId(UUID.randomUUID().toString().replace("-", ""));
        String tokenPlain = this.newTokenPlain();
        session.setTokenPlain(tokenPlain);
        session.setTokenHash(sha256Hex(tokenPlain));
        // 业务：医生站 await 与 WPF 环回令牌分离，ASYNC 派发不依赖 JWT
        String awaitTokenPlain = this.newTokenPlain();
        session.setAwaitTokenPlain(awaitTokenPlain);
        session.setAwaitTokenHash(sha256Hex(awaitTokenPlain));
        session.setEncounterId(encounterId);
        session.setOperatorId(operatorId);
        session.setTenantId(TenantUtils.getCurrentTenantId());
        session.setReportId(summary.getReportId());
        session.setGateAdvice(summary.getGateAdvice());
        long ttl = properties.getWpfDecisionTimeoutMs();
        if (ttl < 5_000L) {
            ttl = CqsHookConstants.DEFAULT_DECISION_TIMEOUT_MS;
        }
        session.setExpiresAtEpochMs(System.currentTimeMillis() + ttl);
        session.setStatus(CqsHookConstants.PENDING_STATUS_WAITING);
        sessions.put(session.getDecisionRequestId(), session);
        log.info(
                "签发完诊合规确认会话 decisionRequestId={} encounterId={} expiresAt={}",
                session.getDecisionRequestId(),
                encounterId,
                session.getExpiresAtEpochMs());
        return session;
    }

    /**
     * 丢弃尚未被 await 的会话（例如 notify WPF 失败后回退放行完诊）。
     *
     * @param decisionRequestId 会话主键
     */
    public void discard(String decisionRequestId) {
        if (!StringUtils.hasText(decisionRequestId)) {
            return;
        }
        CqsHookPendingCompleteSession removed = sessions.remove(decisionRequestId.trim());
        if (removed != null) {
            log.info("丢弃完诊合规确认会话 decisionRequestId={}", decisionRequestId);
        }
    }

    /**
     * 按主键取会话（不改变状态）。
     *
     * @param decisionRequestId 会话主键
     * @return 会话；不存在则 null
     */
    public CqsHookPendingCompleteSession get(String decisionRequestId) {
        if (!StringUtils.hasText(decisionRequestId)) {
            return null;
        }
        return sessions.get(decisionRequestId.trim());
    }

    /**
     * WPF「继续完诊」：Waiting → Continue，并唤醒 await。
     *
     * @param decisionRequestId 会话主键
     * @param tokenPlain        明文令牌
     * @return 业务 Result
     */
    public Result<Void> markContinue(String decisionRequestId, String tokenPlain) {
        CqsHookPendingCompleteSession session = this.requireValidTokenSession(decisionRequestId, tokenPlain);
        if (session == null) {
            return Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "合规确认令牌无效或已过期");
        }
        synchronized (session) {
            this.refreshExpiredLocked(session);
            if (!CqsHookConstants.PENDING_STATUS_WAITING.equals(session.getStatus())) {
                return Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "合规确认已结束，请回医生站查看");
            }
            session.setStatus(CqsHookConstants.PENDING_STATUS_CONTINUE);
        }
        this.wakeAwait(
                session,
                CqsHookConstants.PENDING_STATUS_CONTINUE,
                "已选择继续完诊，请医生站完成写库");
        return Result.success();
    }

    /**
     * WPF「返回调整」：Waiting → Declined，并唤醒 await。
     *
     * @param decisionRequestId 会话主键
     * @param tokenPlain        明文令牌
     * @return 业务 Result
     */
    public Result<Void> markDeclined(String decisionRequestId, String tokenPlain) {
        CqsHookPendingCompleteSession session = this.requireValidTokenSession(decisionRequestId, tokenPlain);
        if (session == null) {
            return Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "合规确认令牌无效或已过期");
        }
        synchronized (session) {
            this.refreshExpiredLocked(session);
            if (!CqsHookConstants.PENDING_STATUS_WAITING.equals(session.getStatus())) {
                return Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "合规确认已结束，请回医生站查看");
            }
            session.setStatus(CqsHookConstants.PENDING_STATUS_DECLINED);
        }
        this.wakeAwait(
                session,
                CqsHookConstants.PENDING_STATUS_DECLINED,
                "已返回调整，未完诊");
        return Result.success();
    }

    /**
     * 校验医生站 await 令牌；失败返回 null。
     *
     * @param decisionRequestId 会话主键
     * @param awaitTokenPlain   完诊首包下发的 await 明文
     * @return 会话或 null
     */
    public CqsHookPendingCompleteSession requireValidAwaitTokenSession(
            String decisionRequestId, String awaitTokenPlain) {
        CqsHookPendingCompleteSession session = this.get(decisionRequestId);
        if (session == null || !StringUtils.hasText(awaitTokenPlain)) {
            return null;
        }
        if (!StringUtils.hasText(session.getAwaitTokenHash())) {
            return null;
        }
        String hash = sha256Hex(awaitTokenPlain.trim());
        if (!hash.equals(session.getAwaitTokenHash())) {
            return null;
        }
        return session;
    }

    /**
     * 医生站注册 DeferredResult；若已是终态则立即 setResult。
     *
     * @param decisionRequestId 会话主键
     * @param deferred          挂起句柄
     * @return false 表示会话不存在
     */
    public boolean attachAwait(
            String decisionRequestId, DeferredResult<Result<CqsHookDecisionAwaitResponseBody>> deferred) {
        CqsHookPendingCompleteSession session = this.get(decisionRequestId);
        if (session == null) {
            return false;
        }
        synchronized (session) {
            this.refreshExpiredLocked(session);
            String status = session.getStatus();
            // 业务：已有终态则不必挂起，直接推送
            if (!CqsHookConstants.PENDING_STATUS_WAITING.equals(status)) {
                deferred.setResult(Result.success(this.toAwaitBody(session, status, messageFor(status))));
                return true;
            }
            DeferredResult<Result<CqsHookDecisionAwaitResponseBody>> previous =
                    session.getAwaiter().getAndSet(deferred);
            if (previous != null && !previous.isSetOrExpired()) {
                // 业务：同会话重复 await，取消旧挂起，避免双连接
                previous.setResult(
                        Result.error(CqsHookConstants.ERROR_HOOK_DECISION_INVALID, "合规确认等待已被新的请求取代"));
            }
            // 业务：超时时长由 Controller 构造 DeferredResult 时传入；此处登记 Expired 状态与清理
            deferred.onTimeout(
                    () -> {
                        synchronized (session) {
                            if (CqsHookConstants.PENDING_STATUS_WAITING.equals(session.getStatus())) {
                                session.setStatus(CqsHookConstants.PENDING_STATUS_EXPIRED);
                            }
                        }
                        session.getAwaiter().compareAndSet(deferred, null);
                    });
            deferred.onCompletion(() -> session.getAwaiter().compareAndSet(deferred, null));
            log.info(
                    "医生站挂起合规确认 await decisionRequestId={} expiresAt={}",
                    decisionRequestId,
                    session.getExpiresAtEpochMs());
            return true;
        }
    }

    /**
     * 二次完诊：消费 Continue 令牌（一次性）。
     *
     * @param decisionRequestId 会话主键
     * @param encounterId       就诊主键
     * @param operatorId        操作人
     * @return true 表示可跳过 Hook 写库
     */
    @Override
    public boolean consumeApprovedContinue(String decisionRequestId, Long encounterId, Long operatorId) {
        CqsHookPendingCompleteSession session = this.get(decisionRequestId);
        if (session == null) {
            return false;
        }
        synchronized (session) {
            this.refreshExpiredLocked(session);
            if (!CqsHookConstants.PENDING_STATUS_CONTINUE.equals(session.getStatus())) {
                return false;
            }
            if (encounterId == null || !encounterId.equals(session.getEncounterId())) {
                return false;
            }
            if (operatorId == null || !operatorId.equals(session.getOperatorId())) {
                return false;
            }
            session.setStatus(CqsHookConstants.PENDING_STATUS_CONSUMED);
            sessions.remove(session.getDecisionRequestId(), session);
            log.info(
                    "消费完诊合规 Continue 令牌 decisionRequestId={} encounterId={}",
                    decisionRequestId,
                    encounterId);
            return true;
        }
    }

    /**
     * 校验令牌并返回会话；失败返回 null。
     *
     * @param decisionRequestId 会话主键
     * @param tokenPlain        明文令牌
     * @return 会话或 null
     */
    private CqsHookPendingCompleteSession requireValidTokenSession(
            String decisionRequestId, String tokenPlain) {
        CqsHookPendingCompleteSession session = this.get(decisionRequestId);
        if (session == null || !StringUtils.hasText(tokenPlain)) {
            return null;
        }
        String hash = sha256Hex(tokenPlain.trim());
        if (!hash.equals(session.getTokenHash())) {
            return null;
        }
        return session;
    }

    /**
     * 到期则标 Expired（调用方已持 session 锁）。
     *
     * @param session 会话
     */
    private void refreshExpiredLocked(CqsHookPendingCompleteSession session) {
        if (!CqsHookConstants.PENDING_STATUS_WAITING.equals(session.getStatus())) {
            return;
        }
        if (System.currentTimeMillis() >= session.getExpiresAtEpochMs()) {
            session.setStatus(CqsHookConstants.PENDING_STATUS_EXPIRED);
        }
    }

    /**
     * 唤醒医生站 DeferredResult（至多一次）。
     *
     * @param session 会话
     * @param status  终态
     * @param message 文案
     */
    private void wakeAwait(CqsHookPendingCompleteSession session, String status, String message) {
        DeferredResult<Result<CqsHookDecisionAwaitResponseBody>> deferred =
                session.getAwaiter().getAndSet(null);
        if (deferred == null || deferred.isSetOrExpired()) {
            return;
        }
        deferred.setResult(Result.success(this.toAwaitBody(session, status, message)));
    }

    private CqsHookDecisionAwaitResponseBody toAwaitBody(
            CqsHookPendingCompleteSession session, String status, String message) {
        CqsHookDecisionAwaitResponseBody body = new CqsHookDecisionAwaitResponseBody();
        body.setDecisionRequestId(session.getDecisionRequestId());
        body.setStatus(status);
        body.setGateAdvice(session.getGateAdvice());
        body.setReportId(session.getReportId());
        body.setMessage(message);
        return body;
    }

    private static String messageFor(String status) {
        if (CqsHookConstants.PENDING_STATUS_CONTINUE.equals(status)) {
            return "已选择继续完诊，请医生站完成写库";
        }
        if (CqsHookConstants.PENDING_STATUS_DECLINED.equals(status)) {
            return "已返回调整，未完诊";
        }
        if (CqsHookConstants.PENDING_STATUS_EXPIRED.equals(status)) {
            return "合规确认超时，未完诊，请重新完诊";
        }
        return status;
    }

    private void purgeExpiredQuietly() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, CqsHookPendingCompleteSession>> it = sessions.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, CqsHookPendingCompleteSession> entry = it.next();
            CqsHookPendingCompleteSession session = entry.getValue();
            if (session == null) {
                it.remove();
                continue;
            }
            // 业务：终态且过期超过 10 分钟的会话可清，避免 Map 膨胀
            if (now - session.getExpiresAtEpochMs() > 600_000L
                    && !CqsHookConstants.PENDING_STATUS_WAITING.equals(session.getStatus())) {
                it.remove();
            }
        }
    }

    private String newTokenPlain() {
        byte[] raw = new byte[24];
        secureRandom.nextBytes(raw);
        return HexFormat.of().formatHex(raw);
    }

    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
