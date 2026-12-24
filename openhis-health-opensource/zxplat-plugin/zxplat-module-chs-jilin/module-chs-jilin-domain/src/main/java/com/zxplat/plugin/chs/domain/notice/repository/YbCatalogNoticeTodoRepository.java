/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.repository;

import com.zxplat.plugin.chs.domain.notice.entity.YbCatalogNoticeTodo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 通知待办仓储。
 */
public interface YbCatalogNoticeTodoRepository
    extends JpaRepository<YbCatalogNoticeTodo, Long>, JpaSpecificationExecutor<YbCatalogNoticeTodo> {

    Optional<YbCatalogNoticeTodo> findByIdAndTenantIdAndIsDeletedFalse(Long id, Long tenantId);

    Optional<YbCatalogNoticeTodo>
        findFirstByTenantIdAndTodoTypeAndHilistCodeAndStatusAndIsDeletedFalse(
            Long tenantId, String todoType, String hilistCode, String status);

    Optional<YbCatalogNoticeTodo>
        findFirstByTenantIdAndTodoTypeAndLineIdAndStatusAndIsDeletedFalse(
            Long tenantId, String todoType, Long lineId, String status);

    /**
     * 同一明细多条 OPEN（历史并发 upsert 脏数据）；用于去重保留最早一条。
     *
     * @param tenantId 租户
     * @param todoType 待办类型
     * @param lineId   明细主键
     * @param status   通常 OPEN
     * @return 同 line 下全部未删待办
     */
    List<YbCatalogNoticeTodo>
        findByTenantIdAndTodoTypeAndLineIdAndStatusAndIsDeletedFalse(
            Long tenantId, String todoType, Long lineId, String status);

    Optional<YbCatalogNoticeTodo>
        findFirstByTenantIdAndTodoTypeAndDocIdAndProjectCodeAndStatusAndIsDeletedFalse(
            Long tenantId, String todoType, Long docId, String projectCode, String status);

    List<YbCatalogNoticeTodo> findByTenantIdAndTodoTypeAndStatusAndLineIdIsNullAndIsDeletedFalse(
        Long tenantId, String todoType, String status);

    long countByTenantIdAndTodoTypeAndStatusAndIsDeletedFalse(
        Long tenantId, String todoType, String status);

    List<YbCatalogNoticeTodo> findByTenantIdAndTodoTypeAndStatusAndIsDeletedFalse(
        Long tenantId, String todoType, String status);

    /**
     * 当前过滤条件下全部不重复生效日（下拉，降序）。
     */
    @Query("""
        select distinct t.effectiveDate from YbCatalogNoticeTodo t
        where t.tenantId = :tenantId
          and t.isDeleted = false
          and t.effectiveDate is not null
          and t.status = :status
        order by t.effectiveDate desc
        """)
    List<LocalDate> findDistinctEffectiveDates(
        @Param("tenantId") Long tenantId,
        @Param("status") String status);
}
