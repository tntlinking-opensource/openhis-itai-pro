/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.identity.infrastructure.repository;

import com.zxplat.framework.identity.domain.ActiveLoginSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 活跃登录会话白名单仓储。
 */
public interface ActiveLoginSessionRepository extends JpaRepository<ActiveLoginSession, String> {

    /**
     * 删除 {@code expireAtEpochMs} 不晚于 cutoff 的行（用于清「过期已超过保留期」的垃圾行）。
     *
     * @param cutoffEpochMs 截止时刻（epoch ms）；通常为 now − 保留天数
     * @return 删除行数
     */
    @Modifying(clearAutomatically = true)
    @Query("delete from ActiveLoginSession s where s.expireAtEpochMs > 0 and s.expireAtEpochMs <= :cutoff")
    int deleteExpiredBefore(@Param("cutoff") long cutoffEpochMs);
}
