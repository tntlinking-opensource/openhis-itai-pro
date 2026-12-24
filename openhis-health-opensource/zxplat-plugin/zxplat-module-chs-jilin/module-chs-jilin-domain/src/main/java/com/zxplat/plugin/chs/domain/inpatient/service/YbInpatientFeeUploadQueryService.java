/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.inpatient.service;

import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientFeeUpload;
import com.zxplat.plugin.chs.domain.inpatient.repository.YbInpatientFeeUploadRepository;
import com.zxplat.plugin.chs.domain.settlement.YbFeeUploadStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 2301 住院费用上传行只读查询 */
@Service
@RequiredArgsConstructor
public class YbInpatientFeeUploadQueryService {

    private final YbInpatientFeeUploadRepository feeUploadRepository;

    /**
     * 按收费项 ID 查找住院费用上传行。
     *
     * @param chargeItemId 收费项 ID
     * @param tenantId     租户 ID
     * @return 费用上传行；参数无效或未找到时返回空
     */
    public Optional<YbInpatientFeeUpload> findOptionalByChargeItemId(Long chargeItemId, Long tenantId) {
        if (chargeItemId == null || tenantId == null) {
            return Optional.empty();
        }
        return feeUploadRepository.findFirstByChargeItemIdAndTenantIdAndIsDeletedFalse(chargeItemId, tenantId);
    }

    /**
     * 列出收费项下全部未软删上传行（套餐子流水各一行）。
     *
     * @param chargeItemId 收费项 ID
     * @param tenantId     租户 ID
     * @return 上传行；参数无效或无记录时空列表
     */
    public List<YbInpatientFeeUpload> listByChargeItemId(Long chargeItemId, Long tenantId) {
        if (chargeItemId == null || tenantId == null) {
            return Collections.emptyList();
        }
        List<YbInpatientFeeUpload> rows = feeUploadRepository
            .findAllByChargeItemIdAndTenantIdAndIsDeletedFalse(chargeItemId, tenantId);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        return rows;
    }

    /**
     * 按收费项主键批量列出未软删上传行（2302 解析等，禁止按 id 逐条查）。
     *
     * @param chargeItemIds 收费项主键集合（套餐为子账单 id）
     * @param tenantId      租户 ID
     * @return 上传行；参数无效或无命中时空列表
     */
    public List<YbInpatientFeeUpload> listByChargeItemIds(Collection<Long> chargeItemIds, Long tenantId) {
        // Gate：无 id 或租户则无行
        if (chargeItemIds == null || chargeItemIds.isEmpty() || tenantId == null) {
            return Collections.emptyList();
        }
        // Pre：去 null，避免 IN 含空主键
        LinkedHashSet<Long> distinctIds = new LinkedHashSet<>();
        for (Long chargeItemId : chargeItemIds) {
            // 跳过空主键
            if (chargeItemId == null) {
                continue;
            }
            distinctIds.add(chargeItemId);
        }
        // Gate：去空后无主键
        if (distinctIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<YbInpatientFeeUpload> rows = feeUploadRepository
            .findAllByChargeItemIdInAndTenantIdAndIsDeletedFalse(distinctIds, tenantId);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        return rows;
    }

    /**
     * 按就诊一次解析收费项已绑定的费用流水号（粘性映射，供套餐展开复用历史 {@code feedetl_sn}）。
     *
     * <p>单次按 {@code encounter_id} 拉未软删行（含 {@code REVOKED}），避免展开前再扫子账单树
     * + 大 {@code IN}。同收费项多历史行时取首条非空流水。</p>
     *
     * @param encounterId 就诊主键
     * @param tenantId    租户 ID
     * @return charge_item_id → feedetl_sn；无绑定则空 Map
     */
    public Map<Long, String> mapFeedetlSnByEncounterId(Long encounterId, Long tenantId) {
        // Gate：无就诊或租户则无粘性可回填
        if (encounterId == null || tenantId == null) {
            return Map.of();
        }
        List<YbInpatientFeeUpload> rows = feeUploadRepository
            .findAllByEncounterIdAndTenantIdAndIsDeletedFalse(encounterId, tenantId);
        // Gate：库中无上传行
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        return this.toStickyFeedetlMap(rows);
    }

    /**
     * 批量解析收费项已绑定的费用流水号（粘性映射；小集合补查用）。
     *
     * <p>展开装载优先 {@link #mapFeedetlSnByEncounterId}；本方法保留给已知子账单 id 的窄查询。</p>
     *
     * @param chargeItemIds 收费项主键（套餐为子账单 id）
     * @param tenantId      租户 ID
     * @return charge_item_id → feedetl_sn；无绑定则不含该键
     */
    public Map<Long, String> mapFeedetlSnByChargeItemIds(Collection<Long> chargeItemIds, Long tenantId) {
        // Gate：无 id 或租户则无粘性可回填
        if (chargeItemIds == null || chargeItemIds.isEmpty() || tenantId == null) {
            return Map.of();
        }
        List<YbInpatientFeeUpload> rows = feeUploadRepository
            .findAllByChargeItemIdInAndTenantIdAndIsDeletedFalse(chargeItemIds, tenantId);
        // Gate：库中无上传行
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        return this.toStickyFeedetlMap(rows);
    }

    /**
     * 上传行列表 → 收费项粘性流水 Map（同键首条非空）。
     *
     * @param rows 未软删上传行
     * @return charge_item_id → feedetl_sn
     */
    private Map<Long, String> toStickyFeedetlMap(List<YbInpatientFeeUpload> rows) {
        Map<Long, String> sticky = new HashMap<>();
        for (YbInpatientFeeUpload row : rows) {
            // 跳过空行/无收费项/无流水；同键保留首条
            if (row == null || row.getChargeItemId() == null) {
                continue;
            }
            if (row.getFeedetlSn() == null || row.getFeedetlSn().isBlank()) {
                continue;
            }
            sticky.putIfAbsent(row.getChargeItemId(), row.getFeedetlSn().trim());
        }
        return sticky;
    }

    /**
     * 判断该费用流水是否已成功上传且尚未撤销。
     *
     * <p>套餐子项各挂子账单 id、各有流水号；待传判断须按 {@code feedetl_sn}，
     * 不能用「同父下任意一行已传」代替本行。</p>
     *
     * @param feedetlSn 费用明细流水号
     * @param tenantId  租户 ID
     * @return 状态为 UPLOADED 时返回 {@code true}
     */
    public boolean isUploadedFeedetl(String feedetlSn, Long tenantId) {
        if (feedetlSn == null || feedetlSn.isBlank() || tenantId == null) {
            return false;
        }
        return feeUploadRepository
            .findFirstByFeedetlSnAndTenantIdAndIsDeletedFalse(feedetlSn.trim(), tenantId)
            .filter(row -> YbFeeUploadStatus.UPLOADED.equals(row.getUploadStatus()))
            .isPresent();
    }

    /**
     * 列出就诊下仍为 {@code UPLOADED} 的住院费用上传行。
     *
     * <p>供预结算前清扫：院内已软删/非待结但平台仍留底的孤儿明细。</p>
     *
     * @param encounterId 就诊 ID
     * @param tenantId    租户 ID
     * @return 已上传未撤销行；参数无效时空列表
     */
    public List<YbInpatientFeeUpload> listUploadedByEncounter(Long encounterId, Long tenantId) {
        if (encounterId == null || tenantId == null) {
            return Collections.emptyList();
        }
        List<YbInpatientFeeUpload> rows = feeUploadRepository
            .findAllByEncounterIdAndUploadStatusAndTenantIdAndIsDeletedFalse(
                encounterId, YbFeeUploadStatus.UPLOADED, tenantId);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        return rows;
    }
}
