/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.document.dockind.repository;

import com.zxplat.domain.document.dockind.entity.DocKindOrgEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

/**
 * 单据种类组织配置仓储（表 {@code cus_kind_def_org}）。
 *
 * <p>唯一性与 init 清单均带 {@code IsDeletedFalse}；禁止 {@code @Query}。</p>
 */
public interface DocKindOrgRepository
    extends JpaRepository<DocKindOrgEntity, Long>, JpaSpecificationExecutor<DocKindOrgEntity> {

    /**
     * 按主键点查未删配置行。
     *
     * @param id 主键
     * @return 配置行；不存在为空
     */
    Optional<DocKindOrgEntity> findByIdAndIsDeletedFalse(Long id);

    /**
     * 同组织同种类是否已存在（未删，BR-DOC-KIND-003）。
     *
     * @param tenantId    租户
     * @param orgId       组织
     * @param docKindCode 种类编码
     * @return true 表示冲突
     */
    boolean existsByTenantIdAndOrgIdAndDocKindCodeAndIsDeletedFalse(
        Long tenantId, Long orgId, String docKindCode);

    /**
     * 更新场景：同组织同种类是否被其他行占用。
     *
     * @param tenantId    租户
     * @param orgId       组织
     * @param docKindCode 种类编码
     * @param id          排除自身主键
     * @return true 表示冲突
     */
    boolean existsByTenantIdAndOrgIdAndDocKindCodeAndIsDeletedFalseAndIdNot(
        Long tenantId, Long orgId, String docKindCode, Long id);

    /**
     * 组织下已启用未删行，按 sortNo、id 升序（init options 主查询）。
     *
     * @param tenantId 租户
     * @param orgId    组织
     * @return 启用行列表
     */
    List<DocKindOrgEntity> findAllByTenantIdAndOrgIdAndEnabledTrueAndIsDeletedFalseOrderBySortNoAscIdAsc(
        Long tenantId, Long orgId);

    /**
     * 组织下全部默认标记为 true 的未删行（切换默认前批量清旗）。
     *
     * @param tenantId 租户
     * @param orgId    组织
     * @return 默认行列表
     */
    List<DocKindOrgEntity> findAllByTenantIdAndOrgIdAndIsDefaultTrueAndIsDeletedFalse(
        Long tenantId, Long orgId);
}
