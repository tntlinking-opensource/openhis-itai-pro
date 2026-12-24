/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.audit.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 实体变更审计专用异步线程池（产品级默认）。
 *
 * <p>裸 {@code @Async} 默认会无界开线程并与业务共用 Hikari 连接池，业务高峰易把整站（含登录）拖到
 * {@code connection-timeout}。审计写库允许丢弃、不可拖垮主业务，故队列满时丢弃最旧任务。</p>
 *
 * <p>必须 {@link EnableAsync}：否则 {@code AuditLogService#save} 的 {@code @Async} 不生效，
 * 会在 Hibernate {@code PostPersist} flush 同会话同步插审计行，触发
 * {@code ConcurrentModificationException}（Could not commit JPA transaction）。</p>
 */
@Configuration
@EnableAsync
public class FrameworkAuditAsyncConfiguration {

    /** {@link com.zxplat.framework.audit.infrastructure.AuditLogService} 绑定的执行器 Bean 名。 */
    public static final String EXECUTOR_BEAN_NAME = "frameworkAuditExecutor";

    /**
     * 有界审计写库线程池：限制并发占用主库连接数，避免审计风暴饿死业务连接。
     *
     * @return 审计专用 Executor
     */
    @Bean(name = EXECUTOR_BEAN_NAME)
    public Executor frameworkAuditExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // 审计写库允许少量并行；过高会与业务抢 Hikari
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(2000);
        executor.setThreadNamePrefix("fw-audit-");
        // 队列满：丢弃最旧审计任务，保证业务线程不被 CallerRuns 拖死
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardOldestPolicy());
        executor.initialize();
        return executor;
    }
}
