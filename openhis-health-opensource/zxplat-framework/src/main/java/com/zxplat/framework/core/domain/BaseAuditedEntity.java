/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

/**
 * 带行级 {@code tenant_id} 的审计基类，用于业务实体多租户隔离。
 *
 * <p>读侧：{@code TenantFilterAspect} 在 Repository 调用前启用 {@code tenantFilter}
 * （当前租户行 + 系统行 {@code tenant_id IS NULL}）；写入由 {@code AuditingEntityListener} 填租户。</p>
 *
 * @see AuditedEntityBase 无租户列（如 {@code zxplat_users}）
 */
@MappedSuperclass
@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "tenantId", type = long.class))
@Filter(name = "tenantFilter", condition = "(tenant_id = :tenantId OR tenant_id IS NULL)")
@Getter
@Setter
public abstract class BaseAuditedEntity extends AuditedEntityBase {

    @Column(name = "tenant_id")
    private Long tenantId;
}
