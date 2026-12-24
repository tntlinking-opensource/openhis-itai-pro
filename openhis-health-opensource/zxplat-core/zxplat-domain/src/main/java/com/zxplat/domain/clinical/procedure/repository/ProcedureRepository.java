/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.clinical.procedure.repository;

import com.zxplat.domain.clinical.procedure.entity.Procedure;
import com.zxplat.framework.core.infrastructure.transaction.SkipSoftDeleteFilter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 执行记录仓储。
 */
public interface ProcedureRepository extends JpaRepository<Procedure, Long>, JpaSpecificationExecutor<Procedure> {
    /**
     * 按主键查询。
     * @param id 条件
     * @return 查询结果
     */
    Optional<Procedure> findById(Long id);

    /**
     * 按条件查询。
     * @param requestId 条件
     * @param requestTable 条件
     * @return 查询结果
     */
    List<Procedure> findByRequestIdAndRequestTable(Long requestId, String requestTable);

    /**
     * 按就诊主键查询该就诊下全部执行记录（护士站净剩列表等场景）。
     *
     * @param encounterId 就诊主键
     * @return 执行记录列表；无命中时返回空集合
     */
    List<Procedure> findByEncounterId(Long encounterId);

    /**
     * 按就诊与来源请求缩窄查询执行记录。
     *
     * @param encounterId  就诊主键
     * @param requestId    来源请求主键
     * @param requestTable 来源请求表持久化名
     * @return 执行记录列表；无命中时返回空集合
     */
    List<Procedure> findByEncounterIdAndRequestIdAndRequestTable(Long encounterId, Long requestId, String requestTable);

    /**
     * 按就诊主键集合批量查询执行记录（护士站当日净执行统计）。
     *
     * @param encounterIds 就诊主键集合
     * @return 执行记录列表
     */
    List<Procedure> findByEncounterIdIn(Collection<Long> encounterIds);

    /**
     * 按主键集合批量查询执行记录（DM-CLN-004 §6.2.8；AS-IP-NUR-006）。
     *
     * @param ids 主键集合
     * @return 执行记录列表
     */
    List<Procedure> findAllByIdIn(Collection<Long> ids);

    /**
     * 护士工作量：按就诊集合、来源表与执行时刻窗批量查询（DM-CLN-004 §6.2.10～6.2.11；AS-RPT-002）。
     *
     * @param encounterIds  就诊主键集合
     * @param requestTable  来源表持久化名
     * @param recordedFrom  执行时刻下界（含）
     * @param recordedTo    执行时刻上界（含）
     * @return 执行记录列表
     */
    List<Procedure> findByEncounterIdInAndRequestTableAndRecordedTimeBetweenAndIsDeletedFalse(
        Collection<Long> encounterIds,
        String requestTable,
        LocalDateTime recordedFrom,
        LocalDateTime recordedTo);

    /**
     * 按来源表 + {@code recorded_time} 左闭右开窗查询（住院费用明细待结业务日轴）。
     *
     * @param requestTable             来源表持久化名
     * @param recordedFromInclusive    recorded 起（含）
     * @param recordedToExclusive      recorded 止（不含）
     * @return 执行记录列表
     */
    List<Procedure> findByRequestTableAndRecordedTimeGreaterThanEqualAndRecordedTimeLessThanAndIsDeletedFalse(
        String requestTable,
        LocalDateTime recordedFromInclusive,
        LocalDateTime recordedToExclusive);

    /**
     * 护士工作量：按 {@code refund_id} 批量加载取消行（DM-CLN-004 §6.2.6 对冲口径；AS-RPT-002）。
     *
     * @param refundIds     被对冲 COMPLETED 主键集合
     * @param requestTable  来源表持久化名
     * @return CANCEL 行列表
     */
    List<Procedure> findByRefundIdInAndRequestTableAndIsDeletedFalse(
        Collection<Long> refundIds,
        String requestTable);

    /**
     * 是否存在仍占用计划点的终态执行记录（GAP-EXE-002 域层门禁）。
     */
    boolean existsByRequestIdAndRequestTableAndOccurrenceTimeAndOccurrenceSlotActiveTrueAndStatusEnumInAndIsDeletedFalse(
        Long requestId,
        String requestTable,
        LocalDateTime occurrenceTime,
        Collection<String> statusEnums);

    /**
     * 按主键加载执行记录，包含已逻辑删除行。
     *
     * <p>退药驳回后取消记录已软删，护士站退药回显取消人与时段仍需读到原 CANCEL。
     * 默认软删过滤会把这些行挡掉，本方法显式跳过过滤。调用方须自行限制主键规模。</p>
     *
     * @param ids 执行记录主键
     * @return 含软删的执行记录；无命中为空列表
     */
    @SkipSoftDeleteFilter
    List<Procedure> findByIdIn(Collection<Long> ids);
}
