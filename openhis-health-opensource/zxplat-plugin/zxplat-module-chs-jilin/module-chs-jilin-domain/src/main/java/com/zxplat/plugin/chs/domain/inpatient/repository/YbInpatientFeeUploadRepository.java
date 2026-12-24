/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.inpatient.repository;

import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientFeeUpload;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** 2301 住院费用上传行 {@code yb_inpatient_fee_upload} 仓储 */
public interface YbInpatientFeeUploadRepository extends JpaRepository<YbInpatientFeeUpload, Long> {

    /**
     * 按收费项 ID 查找费用上传行。
     *
     * @param chargeItemId 收费项 ID
     * @param tenantId     租户 ID
     * @return 费用上传行
     */
    Optional<YbInpatientFeeUpload> findFirstByChargeItemIdAndTenantIdAndIsDeletedFalse(
        Long chargeItemId, Long tenantId);

    /**
     * 按收费项列出全部未软删上传行。
     *
     * <p>现口径一行一 {@code charge_item_id}（套餐为子账单）；保留 list 形态兼容历史同键多行。</p>
     *
     * @param chargeItemId 收费项 ID
     * @param tenantId     租户 ID
     * @return 该收费项下的上传行；无则空列表
     */
    List<YbInpatientFeeUpload> findAllByChargeItemIdAndTenantIdAndIsDeletedFalse(
        Long chargeItemId, Long tenantId);

    /**
     * 按收费项主键批量查找未软删上传行（2301 落库与流水号预取成对，避免按行查库）。
     *
     * <p>现网 {@code uk_yb_ip_fee_upload_charge_item} 一行一收费项；同键多历史行时调用方取首条。</p>
     *
     * @param chargeItemIds 收费项主键集合
     * @param tenantId      租户 ID
     * @return 命中行；无则空列表
     */
    List<YbInpatientFeeUpload> findAllByChargeItemIdInAndTenantIdAndIsDeletedFalse(
        Collection<Long> chargeItemIds, Long tenantId);

    /**
     * 按平台费用流水号查找上传行。
     *
     * @param feedetlSn 费用明细流水号
     * @param tenantId  租户 ID
     * @return 上传行
     */
    Optional<YbInpatientFeeUpload> findFirstByFeedetlSnAndTenantIdAndIsDeletedFalse(
        String feedetlSn, Long tenantId);

    /**
     * 按平台费用流水号批量查找未软删上传行（2301 落库 upsert 预取，避免按行查库）。
     *
     * @param feedetlSns 费用明细流水号集合
     * @param tenantId   租户 ID
     * @return 命中行；无则空列表
     */
    List<YbInpatientFeeUpload> findAllByFeedetlSnInAndTenantIdAndIsDeletedFalse(
        Collection<String> feedetlSns, Long tenantId);

    /**
     * 列出指定就诊与上传状态下的费用上传行。
     *
     * @param encounterId  就诊 ID
     * @param uploadStatus 上传状态
     * @param tenantId     租户 ID
     * @return 费用上传行列表
     */
    List<YbInpatientFeeUpload> findAllByEncounterIdAndUploadStatusAndTenantIdAndIsDeletedFalse(
        Long encounterId, String uploadStatus, Long tenantId);

    /**
     * 列出就诊下全部未软删上传行（含 {@code REVOKED}；供套餐流水粘性一次预取）。
     *
     * <p>按就诊单次拉齐，避免展开前再按子账单 id 大 {@code IN} + 子树扫描。</p>
     *
     * @param encounterId 就诊 ID
     * @param tenantId    租户 ID
     * @return 上传行；无则空列表
     */
    List<YbInpatientFeeUpload> findAllByEncounterIdAndTenantIdAndIsDeletedFalse(
        Long encounterId, Long tenantId);
}
