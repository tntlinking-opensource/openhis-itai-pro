/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.mrms.upload.repository;

import com.zxplat.domain.mrms.upload.entity.UploadLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 病案医保上传日志仓储（按 {@code infno} 区分 4401/4402/4101A 等）。
 */
public interface UploadLogRepository
        extends JpaRepository<UploadLog, Long>, JpaSpecificationExecutor<UploadLog> {

    /**
     * 按主键加载未软删上传日志。
     *
     * @param id 上传日志主键
     * @return 存在则含实体，否则 empty
     */
    Optional<UploadLog> findByIdAndIsDeletedFalse(Long id);

    /**
     * 按病案列出上传日志，创建时间倒序。
     *
     * @param caseRecordId 病案主档主键
     * @return 上传日志列表
     */
    List<UploadLog> findByCaseRecordIdAndIsDeletedFalseOrderByCreatedAtDesc(Long caseRecordId);

    /**
     * 按病案 + 交易号取最近一条日志（创建时间倒序取首条即可）。
     *
     * @param caseRecordId 病案主档主键
     * @param infno        交易号（如 4402）
     * @return 最近一条；无则 empty
     */
    Optional<UploadLog> findFirstByCaseRecordIdAndInfnoAndIsDeletedFalseOrderByCreatedAtDesc(
            Long caseRecordId, String infno);

    /**
     * 批量按病案 + 交易号加载日志（创建时间倒序；调用方再按病案折叠最新）。
     *
     * <p>列表页规模：主键集合宜控制在一页量级，避免全表扫。</p>
     *
     * @param caseRecordIds 病案主键集合
     * @param infno         交易号
     * @return 匹配日志，创建时间倒序
     */
    List<UploadLog> findByCaseRecordIdInAndInfnoAndIsDeletedFalseOrderByCreatedAtDesc(
            Collection<Long> caseRecordIds, String infno);
}
