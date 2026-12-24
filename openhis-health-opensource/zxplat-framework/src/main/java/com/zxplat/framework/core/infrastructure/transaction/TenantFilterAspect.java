/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.core.infrastructure.transaction;

import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.hibernate.Filter;
import org.hibernate.Session;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

/**
 * 租户硬隔离切面：在 {@link org.springframework.data.jpa.repository.JpaRepository} 调用前
 * 启用 {@code tenantFilter}（定义见 {@link com.zxplat.framework.core.domain.BaseAuditedEntity}）。
 *
 * <p>仅当会话已选租户时启用；宿主未选租户不启用（可见全库，仍靠权限门禁）。</p>
 */
@Aspect
@Component
public class TenantFilterAspect {

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Repository 调用前按会话租户启用/关闭过滤器。
     *
     * @param joinPoint Repository 切点
     */
    @Before("execution(* org.springframework.data.jpa.repository.JpaRepository+.*(..))")
    public void enableTenantFilter(JoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        Session session = entityManager.unwrap(Session.class);
        if (method.isAnnotationPresent(SkipTenantFilter.class)
            || method.getDeclaringClass().isAnnotationPresent(SkipTenantFilter.class)) {
            session.disableFilter("tenantFilter");
            return;
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId == null) {
            session.disableFilter("tenantFilter");
            return;
        }
        Filter filter = session.getEnabledFilter("tenantFilter");
        if (filter == null) {
            filter = session.enableFilter("tenantFilter");
        }
        filter.setParameter("tenantId", tenantId);
    }
}