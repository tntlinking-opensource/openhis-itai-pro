/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.financial.contract.repository;

import com.zxplat.domain.financial.contract.entity.Contract;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 费用性质仓储。
 */
public interface ContractRepository extends JpaRepository<Contract, Long> {
    /**
     * 按主键查询。
     * @param id 条件
     * @return 查询结果
     */
    Optional<Contract> findById(Long id);

    /**
     * 按业务号查询。
     * @param busNo 条件
     * @return 查询结果
     */
    Optional<Contract> findByBusNo(String busNo);

    /**
     * 按业务号批量查询费用性质。
     *
     * @param busNos 业务号集合
     * @return 合同列表
     */
    List<Contract> findAllByBusNoIn(Collection<String> busNos);

    /**
     * 按业务号查询。
     * @param busNo 条件
     * @param id 条件
     * @return 查询结果
     */
    Optional<Contract> findByBusNoAndIdNot(String busNo, Long id);

    /**
     * 按机构查费用性质下拉。
     *
     * <p>{@code orgId} 为空：仅院级（{@code org_id IS NULL}），与历史派生查询一致。
     * {@code orgId} 有值：本院级（{@code org_id IS NULL}）+ 本科室合同，避免通辽等院点
     * 院级「自费/国家医保」因科室过滤被整表漏掉。</p>
     *
     * @param orgId    科室/机构；可空
     * @param pageable 分页
     * @return 查询结果
     */
    @Query("""
        SELECT c FROM Contract c
        WHERE (:orgId IS NULL AND c.orgId IS NULL)
           OR (:orgId IS NOT NULL AND (c.orgId IS NULL OR c.orgId = :orgId))
        ORDER BY c.displayOrder ASC
        """)
    Page<Contract> findAllByOrgIdOrderByDisplayOrderAsc(@Param("orgId") Long orgId, Pageable pageable);

    /**
     * 按机构列出全部费用性质（主数据规模受控；排序与分页列表接口一致并增加主键稳定序）。
     *
     * <p>有 {@code orgId} 时同样带上院级（{@code org_id IS NULL}）合同。</p>
     *
     * @param orgId 机构标识
     * @return 合同实体列表，可能为空
     */
    @Query("""
        SELECT c FROM Contract c
        WHERE (:orgId IS NULL AND c.orgId IS NULL)
           OR (:orgId IS NOT NULL AND (c.orgId IS NULL OR c.orgId = :orgId))
        ORDER BY c.displayOrder ASC, c.id ASC
        """)
    List<Contract> findAllByOrgIdOrderByDisplayOrderAscIdAsc(@Param("orgId") Long orgId);
}
