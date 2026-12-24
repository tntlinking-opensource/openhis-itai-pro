/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.mrms.caserecord.repository;

import com.zxplat.domain.mrms.caserecord.entity.HomepageDiagnosis;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/**
 * 首页诊断行仓储。
 */
public interface HomepageDiagnosisRepository extends JpaRepository<HomepageDiagnosis, Long> {

    /**
     * 按病案主档查全部有效诊断行，按 {@code sort_no} 升序。
     * <p>顺序与病案首页「上移/下移」维护一致；保存后回显不得再按诊断类型重排打断人工序。
     *
     * @param caseRecordId 主档主键
     * @return 诊断行列表（未软删）
     */
    List<HomepageDiagnosis> findByCaseRecordIdAndIsDeletedFalseOrderBySortNoAsc(Long caseRecordId);

    /**
     * 按病案主档主键集合批量加载未软删诊断行（入出明细等报表防 N+1）。
     *
     * <p>规模风险：调用方须控制 {@code caseRecordIds} 体量（典型本页/导出行批），禁止全库 IN。</p>
     *
     * @param caseRecordIds 主档主键集合
     * @return 命中行；无序，由调用方按 sort_no 再排
     */
    List<HomepageDiagnosis> findByCaseRecordIdInAndIsDeletedFalse(Collection<Long> caseRecordIds);

    /**
     * 软删病案下全部诊断行（保存前整表替换用）。
     *
     * @param caseRecordId 主档主键
     * @return 命中行
     */
    List<HomepageDiagnosis> findByCaseRecordIdAndIsDeletedFalse(Long caseRecordId);
}
