/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * JWT {@code loginSessionId} 活跃会话白名单行（跨进程重启）。
 */
@Entity
@Table(name = "zxplat_active_login_session")
@Getter
@Setter
public class ActiveLoginSession {

    @Id
    @Column(name = "login_session_id", length = 64, nullable = false)
    private String loginSessionId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "expire_at_epoch_ms", nullable = false)
    private Long expireAtEpochMs;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
}
