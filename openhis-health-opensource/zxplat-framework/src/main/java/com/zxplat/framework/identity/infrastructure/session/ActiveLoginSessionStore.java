/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.identity.infrastructure.session;

/**
 * 活跃登录会话白名单：按 JWT {@code loginSessionId} 认定本端是否仍允许访问。
 *
 * <p>与 {@link LoginInstanceScopeStore} 分工：本接口管「会话生死」；ScopeStore 管租户/医院/科室。</p>
 *
 * <p>默认 JDBC（{@code app.jwt.active-session-store=jdbc}，可跨重启）；{@code memory} 仅进程内。</p>
 */
public interface ActiveLoginSessionStore {

    /**
     * 登录/代理签发后登记会话。
     *
     * @param loginSessionId JWT 会话实例
     * @param userId         用户主键
     * @param expireAtEpochMs 过期时刻（epoch ms）；到点后 {@link #contains} 视为无效
     */
    void put(String loginSessionId, Long userId, long expireAtEpochMs);

    /**
     * 会话是否仍在白名单且未过期。
     *
     * @param loginSessionId JWT 会话实例
     * @return 有效为 true
     */
    boolean contains(String loginSessionId);

    /**
     * 退出/结束代理：作废本端会话（不影响同一用户其它 loginSessionId）。
     *
     * @param loginSessionId JWT 会话实例
     */
    void remove(String loginSessionId);

    /**
     * Refresh 成功后延长白名单过期时间（同一 loginSessionId）。
     *
     * @param loginSessionId  会话实例
     * @param expireAtEpochMs 新过期时刻
     */
    void touch(String loginSessionId, long expireAtEpochMs);

    /**
     * 当天首次调用时清理「过期已超过保留期」的行；同日后续调用直接返回。
     *
     * <p>由登录登记触发，避免单独定时任务。</p>
     */
    default void purgeExpiredBeyondRetentionOncePerDay() {
        // 默认无清理（如 memory）
    }
}
