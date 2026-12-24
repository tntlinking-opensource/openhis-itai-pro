/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.repository;

import com.zxplat.plugin.elep.domain.prescription.entity.YbElepPrescription;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface YbElepPrescriptionRepository
        extends JpaRepository<YbElepPrescription, Long>, JpaSpecificationExecutor<YbElepPrescription> {

    Optional<YbElepPrescription> findByPrescriptionNoAndIsDeletedFalse(String prescriptionNo);

    Optional<YbElepPrescription> findByPrescriptionNoAndLocalStatusAndIsDeletedFalse(
            String prescriptionNo, String localStatus);

    List<YbElepPrescription> findByEncounterIdAndIsDeletedFalseOrderByUpdatedAtDesc(Long encounterId);

    Optional<YbElepPrescription> findByTenantIdAndContractBusNoAndHospRxnoAndIsDeletedFalse(
            Long tenantId, String contractBusNo, String hospRxno);

    Page<YbElepPrescription> findByPatientIdAndLocalStatusAndIsDeletedFalseOrderByPrscTimeDesc(
            Long patientId, String localStatus, Pageable pageable);

    /**
     * 药房电子处方管理分页。
     *
     * @param tenantId          租户
     * @param keywordBlank      true 时忽略关键字
     * @param keyword           院内号/医保号/医师模糊
     * @param localStatusBlank  true 时忽略本地状态
     * @param localStatus       本地状态
     * @param reviewScope       PENDING / REVIEWED / ALL
     * @param pageable          分页
     * @return 页
     */
    @Query("""
            SELECT r FROM YbElepPrescription r
            WHERE r.tenantId = :tenantId
              AND r.isDeleted = false
              AND r.localStatus <> 'REVOKED'
              AND (
                    :keywordBlank = true
                 OR lower(r.hospRxno) LIKE lower(concat('%', :keyword, '%'))
                 OR lower(coalesce(r.hiRxno, '')) LIKE lower(concat('%', :keyword, '%'))
                 OR lower(coalesce(r.prscDrName, '')) LIKE lower(concat('%', :keyword, '%'))
              )
              AND (:localStatusBlank = true OR r.localStatus = :localStatus)
              AND (
                    :reviewScope = 'ALL'
                 OR (:reviewScope = 'PENDING'
                     AND (r.pharCode IS NULL OR r.pharCode = ''))
                 OR (:reviewScope = 'REVIEWED'
                     AND r.pharCode IS NOT NULL AND r.pharCode <> '')
              )
            """)
    Page<YbElepPrescription> pageForPharmacy(
            @Param("tenantId") Long tenantId,
            @Param("keywordBlank") boolean keywordBlank,
            @Param("keyword") String keyword,
            @Param("localStatusBlank") boolean localStatusBlank,
            @Param("localStatus") String localStatus,
            @Param("reviewScope") String reviewScope,
            Pageable pageable);

    Optional<YbElepPrescription> findFirstByHiRxnoAndIsDeletedFalseOrderByUpdatedAtDesc(String hiRxno);

    /**
     * 药房看板：按本地状态计数（不含已撤销）。
     *
     * @param tenantId 租户
     * @return [localStatus, count]
     */
    @Query("""
            SELECT r.localStatus, COUNT(r)
            FROM YbElepPrescription r
            WHERE r.tenantId = :tenantId
              AND r.isDeleted = false
              AND r.localStatus <> 'REVOKED'
            GROUP BY r.localStatus
            """)
    List<Object[]> countActiveByLocalStatus(@Param("tenantId") Long tenantId);

    /**
     * 待审方数量（无药师码）。
     *
     * @param tenantId 租户
     * @return 数量
     */
    @Query("""
            SELECT COUNT(r)
            FROM YbElepPrescription r
            WHERE r.tenantId = :tenantId
              AND r.isDeleted = false
              AND r.localStatus <> 'REVOKED'
              AND (r.pharCode IS NULL OR r.pharCode = '')
            """)
    long countPendingReview(@Param("tenantId") Long tenantId);
}
