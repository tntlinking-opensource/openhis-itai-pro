/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.support;

import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 按药品申请主键汇总住院发药数量（含退药冲减）。
 *
 * <p>口径对齐住院发药报表：退药行数量取负后按 {@code med_req_id} 求和。</p>
 */
@Component
@RequiredArgsConstructor
public class OrderDispenseAggregateSupport {

    private final MedicationDispenseQueryService medicationDispenseQueryService;

    /**
     * 按药品申请主键批量汇总发药量。
     *
     * @param medReqIds 药品申请主键集合
     * @return medReqId → 汇总结果；无发药记录时不含该键
     */
    public Map<Long, Aggregate> aggregate(Collection<Long> medReqIds) {
        Map<Long, Aggregate> result = new HashMap<>();
        if (medReqIds == null || medReqIds.isEmpty()) {
            return result;
        }
        List<MedicationDispense> dispenses = medicationDispenseQueryService.listMedicationDispensesByMedReqIds(medReqIds);
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null || dispense.getMedReqId() == null) {
                continue;
            }
            // 仅计入已发/已退终态；草稿配药不进 4402 发药量
            if (!isCountableDispense(dispense)) {
                continue;
            }
            BigDecimal quantity = dispense.getDispenseQuantity();
            if (quantity == null) {
                quantity = dispense.getQuantity();
            }
            if (quantity == null) {
                quantity = BigDecimal.ZERO;
            }
            // 退药行：数量取负后计入汇总
            if (isRefundDispense(dispense) && quantity.signum() > 0) {
                quantity = quantity.negate();
            }
            Aggregate bucket = result.get(dispense.getMedReqId());
            if (bucket == null) {
                bucket = new Aggregate();
                bucket.setQuantity(BigDecimal.ZERO);
                result.put(dispense.getMedReqId(), bucket);
            }
            bucket.setQuantity(bucket.getQuantity().add(quantity));
            String unitCode = dispense.getUnitCode();
            if (unitCode != null && bucket.getUnitCode() == null) {
                bucket.setUnitCode(unitCode);
            }
        }
        return result;
    }

    /**
     * 是否计入发药汇总（已发完成或退药相关终态）。
     *
     * @param dispense 发药记录
     * @return true 计入
     */
    private boolean isCountableDispense(MedicationDispense dispense) {
        // 退药类型一律计入（冲减）
        if (dispense.getDispenseEnum() == MedicationDispenseType.REFUND) {
            return true;
        }
        DispenseStatus status = dispense.getStatusEnum();
        if (status == null) {
            return false;
        }
        if (DispenseStatus.COMPLETED.equals(status)) {
            return true;
        }
        if (DispenseStatus.PART_COMPLETED.equals(status)) {
            return true;
        }
        if (DispenseStatus.REFUNDED.equals(status)) {
            return true;
        }
        if (DispenseStatus.PART_REFUND.equals(status)) {
            return true;
        }
        return false;
    }

    /**
     * 判定发药事实是否为退药（类型或状态）。
     *
     * @param dispense 发药记录
     * @return true 表示退药冲减行
     */
    private boolean isRefundDispense(MedicationDispense dispense) {
        if (dispense.getDispenseEnum() == MedicationDispenseType.REFUND) {
            return true;
        }
        return DispenseStatus.REFUNDED.equals(dispense.getStatusEnum())
                || DispenseStatus.PART_REFUND.equals(dispense.getStatusEnum());
    }

    /**
     * 单个药品申请的发药汇总结果。
     */
    @Getter
    @Setter
    public static class Aggregate {

        /** 汇总数量（可负）。 */
        private BigDecimal quantity;

        /** 汇总单位编码（首个非空发药单位）。 */
        private String unitCode;
    }
}