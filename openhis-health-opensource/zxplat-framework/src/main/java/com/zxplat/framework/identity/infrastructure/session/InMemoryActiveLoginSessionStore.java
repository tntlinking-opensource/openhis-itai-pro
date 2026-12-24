/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.identity.infrastructure.session;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内活跃会话白名单（{@code app.jwt.active-session-store=memory}）。
 *
 * <p>进程重启后清空，须重新登录；多实例不共享。默认请用 JDBC 实现。</p>
 */
@Component
@ConditionalOnProperty(
        prefix = "app.jwt",
        name = "active-session-store",
        havingValue = "memory")
public class InMemoryActiveLoginSessionStore implements ActiveLoginSessionStore {

    private final ConcurrentHashMap<String, ActiveSession> store = new ConcurrentHashMap<>();

    @Override
    public void put(String loginSessionId, Long userId, long expireAtEpochMs) {
        if (loginSessionId == null || loginSessionId.isBlank() || userId == null) {
            return;
        }
        // 历史回落键 u:{userId} 不进白名单（旧票兼容由过滤器放行）
        if (loginSessionId.startsWith("u:")) {
            return;
        }
        store.put(loginSessionId.trim(), new ActiveSession(userId, expireAtEpochMs));
    }

    @Override
    public boolean contains(String loginSessionId) {
        if (loginSessionId == null || loginSessionId.isBlank()) {
            return false;
        }
        String key = loginSessionId.trim();
        ActiveSession session = store.get(key);
        if (session == null) {
            return false;
        }
        if (session.expireAtEpochMs() > 0 && System.currentTimeMillis() >= session.expireAtEpochMs()) {
            store.remove(key, session);
            return false;
        }
        return true;
    }

    @Override
    public void remove(String loginSessionId) {
        if (loginSessionId == null || loginSessionId.isBlank()) {
            return;
        }
        store.remove(loginSessionId.trim());
    }

    @Override
    public void touch(String loginSessionId, long expireAtEpochMs) {
        if (loginSessionId == null || loginSessionId.isBlank()) {
            return;
        }
        String key = loginSessionId.trim();
        store.computeIfPresent(key, (ignored, previous) ->
            new ActiveSession(previous.userId(), expireAtEpochMs));
    }

    /**
     * 白名单条目。
     *
     * @param userId          用户主键
     * @param expireAtEpochMs 过期时刻；≤0 表示不按本字段过期（仍可 remove）
     */
    private record ActiveSession(Long userId, long expireAtEpochMs) {
    }
}
