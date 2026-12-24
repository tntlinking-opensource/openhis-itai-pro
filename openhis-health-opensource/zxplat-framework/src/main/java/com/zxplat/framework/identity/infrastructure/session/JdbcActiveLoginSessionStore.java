/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.identity.infrastructure.session;

import com.zxplat.framework.identity.domain.ActiveLoginSession;
import com.zxplat.framework.identity.infrastructure.repository.ActiveLoginSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 数据库活跃会话白名单（默认）：重启后仍有效；本地缓存减轻过滤器每请求打库。
 */
@Component
@ConditionalOnProperty(
        prefix = "app.jwt",
        name = "active-session-store",
        havingValue = "jdbc",
        matchIfMissing = true)
public class JdbcActiveLoginSessionStore implements ActiveLoginSessionStore {

    private static final Logger log = LoggerFactory.getLogger(JdbcActiveLoginSessionStore.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final ActiveLoginSessionRepository repository;
    /** 进程内写穿缓存：重启后空，contains 未命中再读库 */
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
    /** 本进程已做过日清理的日期；多实例各自最多清一次/天（幂等 DELETE） */
    private final AtomicReference<LocalDate> lastPurgeDay = new AtomicReference<>();
    private final int retentionDays;

    public JdbcActiveLoginSessionStore(
            ActiveLoginSessionRepository repository,
            @Value("${app.jwt.active-session-cleanup-retention-days:7}") int retentionDays) {
        this.repository = repository;
        this.retentionDays = Math.max(1, retentionDays);
    }

    @Override
    @Transactional
    public void put(String loginSessionId, Long userId, long expireAtEpochMs) {
        if (loginSessionId == null || loginSessionId.isBlank() || userId == null) {
            return;
        }
        if (loginSessionId.startsWith("u:")) {
            return;
        }
        String key = loginSessionId.trim();
        ActiveLoginSession row = repository.findById(key).orElseGet(ActiveLoginSession::new);
        row.setLoginSessionId(key);
        row.setUserId(userId);
        row.setExpireAtEpochMs(expireAtEpochMs);
        row.setUpdatedAt(LocalDateTime.now());
        repository.save(row);
        cache.put(key, new CacheEntry(userId, expireAtEpochMs));
    }

    @Override
    @Transactional
    public boolean contains(String loginSessionId) {
        if (loginSessionId == null || loginSessionId.isBlank()) {
            return false;
        }
        String key = loginSessionId.trim();
        long now = System.currentTimeMillis();

        CacheEntry cached = cache.get(key);
        if (cached != null) {
            if (isExpired(cached.expireAtEpochMs(), now)) {
                cache.remove(key, cached);
                repository.deleteById(key);
                return false;
            }
            return true;
        }

        Optional<ActiveLoginSession> found = repository.findById(key);
        if (found.isEmpty()) {
            return false;
        }
        ActiveLoginSession row = found.get();
        if (isExpired(row.getExpireAtEpochMs(), now)) {
            repository.deleteById(key);
            return false;
        }
        cache.put(key, new CacheEntry(row.getUserId(), row.getExpireAtEpochMs()));
        return true;
    }

    @Override
    @Transactional
    public void remove(String loginSessionId) {
        if (loginSessionId == null || loginSessionId.isBlank()) {
            return;
        }
        String key = loginSessionId.trim();
        cache.remove(key);
        repository.deleteById(key);
    }

    @Override
    @Transactional
    public void touch(String loginSessionId, long expireAtEpochMs) {
        if (loginSessionId == null || loginSessionId.isBlank()) {
            return;
        }
        String key = loginSessionId.trim();
        Optional<ActiveLoginSession> found = repository.findById(key);
        if (found.isEmpty()) {
            cache.remove(key);
            return;
        }
        ActiveLoginSession row = found.get();
        row.setExpireAtEpochMs(expireAtEpochMs);
        row.setUpdatedAt(LocalDateTime.now());
        repository.save(row);
        cache.put(key, new CacheEntry(row.getUserId(), expireAtEpochMs));
    }

    @Override
    @Transactional
    public void purgeExpiredBeyondRetentionOncePerDay() {
        LocalDate today = LocalDate.now(ZONE);
        while (true) {
            LocalDate previous = lastPurgeDay.get();
            if (today.equals(previous)) {
                return;
            }
            if (lastPurgeDay.compareAndSet(previous, today)) {
                break;
            }
        }
        long cutoff = System.currentTimeMillis() - Duration.ofDays(retentionDays).toMillis();
        int deleted = repository.deleteExpiredBefore(cutoff);
        if (deleted > 0) {
            log.info("登录触发清理活跃会话白名单：删除过期超过 {} 天的 {} 行", retentionDays, deleted);
        }
    }

    private static boolean isExpired(long expireAtEpochMs, long now) {
        return expireAtEpochMs > 0 && now >= expireAtEpochMs;
    }

    private record CacheEntry(Long userId, long expireAtEpochMs) {
    }
}
