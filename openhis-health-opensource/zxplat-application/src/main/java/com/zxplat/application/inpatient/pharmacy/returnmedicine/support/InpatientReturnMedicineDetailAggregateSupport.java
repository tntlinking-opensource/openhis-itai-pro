/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.returnmedicine.support;

import com.zxplat.application.inpatient.pharmacy.returnmedicine.dto.InpatientReturnMedicineDetailRowDto;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 住院退药明细汇总：按<strong>申请退药自然日</strong> + 药品 id + 批号 + 账单单价合并应退数量（AS-IP-PHA-003 IF-IPR-03）。
 *
 * <p>不同申请日不跨日合并，供前端按日分块展示；单价经原正向 ChargeItem 回落；
 * 确认退药须展开汇总行的 {@code dispenseIds}。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientReturnMedicineDetailAggregateSupport {

    private final MedicationDispenseQueryService medicationDispenseQueryService;
    private final ChargeItemQueryService chargeItemQueryService;

    /**
     * 为明细行回填账单单价，并按药品 id + 批号 + 单价汇总应退数量。
     *
     * @param encounterId 就诊主键；空则仅做无单价汇总键合并
     * @param rows        逐发放行 DTO；允许为空
     * @return 汇总后的展示行；空入参返回空列表
     */
    public List<InpatientReturnMedicineDetailRowDto> enrichUnitPriceAndAggregate(
        Long encounterId,
        List<InpatientReturnMedicineDetailRowDto> rows
    ) {
        if (rows == null || rows.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, BigDecimal> unitPriceByMedReqAndLot =
            this.mapOriginUnitPriceByMedReqAndLot(encounterId, rows);
        for (InpatientReturnMedicineDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            // Pre：无代表 dispenseId 时跳过单价回填，仍参与后续汇总键（空价）
            if (row.getDispenseId() == null) {
                continue;
            }
            String priceKey = this.buildMedReqLotKey(row.getRequestId(), row.getLotNumber());
            BigDecimal unitPrice = unitPriceByMedReqAndLot.get(priceKey);
            row.setUnitPrice(unitPrice);
            // Asm：应退总价 = 单价 × 应退数量（与汇总后展示同阶）
            row.setTotalPrice(this.resolveLineTotalPrice(unitPrice, row.getQuantity()));
            // Asm：单行时 dispenseIds 与代表 id 对齐，确认退药可统一展开
            if (row.getDispenseIds() == null || row.getDispenseIds().isEmpty()) {
                List<Long> single = new ArrayList<>(1);
                single.add(row.getDispenseId());
                row.setDispenseIds(single);
            }
        }
        return this.aggregateByItemLotPrice(rows);
    }

    /**
     * 行级应退总价：单价×数量；任一侧空则返回 null。
     *
     * @param unitPrice 账单单价
     * @param quantity  应退数量（绝对值）
     * @return 总价；无法计算时为 null
     */
    private BigDecimal resolveLineTotalPrice(BigDecimal unitPrice, BigDecimal quantity) {
        if (unitPrice == null || quantity == null) {
            return null;
        }
        return unitPrice.multiply(quantity).setScale(6, RoundingMode.HALF_UP);
    }

    /**
     * 按原药嘱 + 批号解析原正向发放行账单单价（取消执行后 Charge 多为 REFUNDING/REFUNDED）。
     *
     * @param encounterId 就诊主键
     * @param rows        退药明细行
     * @return medReqId|lot → unitPrice
     */
    private Map<String, BigDecimal> mapOriginUnitPriceByMedReqAndLot(
        Long encounterId,
        List<InpatientReturnMedicineDetailRowDto> rows
    ) {
        Map<String, BigDecimal> unitPriceByKey = new HashMap<>();
        if (encounterId == null || rows == null || rows.isEmpty()) {
            return unitPriceByKey;
        }
        Set<Long> medReqIds = new LinkedHashSet<>();
        for (InpatientReturnMedicineDetailRowDto row : rows) {
            if (row != null && row.getRequestId() != null) {
                medReqIds.add(row.getRequestId());
            }
        }
        // 无原药嘱无法对齐正向发放与账单
        if (medReqIds.isEmpty()) {
            return unitPriceByKey;
        }
        List<MedicationDispense> siblings =
            this.medicationDispenseQueryService.listMedicationDispensesByMedReqIds(medReqIds);
        List<Long> originDispenseIds = new ArrayList<>();
        Map<Long, String> medReqLotKeyByOriginDispenseId = new HashMap<>();
        for (MedicationDispense sibling : siblings) {
            if (sibling == null || sibling.getId() == null) {
                continue;
            }
            if (Boolean.TRUE.equals(sibling.getIsDeleted())) {
                continue;
            }
            // 仅正向发放承载原账单锚点；REFUND 待退/已退行本身不写 ChargeItem
            if (MedicationDispenseType.REFUND.equals(sibling.getDispenseEnum())) {
                continue;
            }
            if (sibling.getMedReqId() == null) {
                continue;
            }
            String lot = sibling.getLotNumber();
            if (lot == null) {
                lot = GeneralSharedConstants.EMPTY_STRING;
            } else {
                lot = lot.trim();
            }
            String key = this.buildMedReqLotKey(sibling.getMedReqId(), lot);
            originDispenseIds.add(sibling.getId());
            medReqLotKeyByOriginDispenseId.put(sibling.getId(), key);
        }
        if (originDispenseIds.isEmpty()) {
            return unitPriceByKey;
        }
        // 含 PENDING_SETTLEMENT：在院待结算与取消执行后 REFUNDING/REFUNDED 均可回落单价
        List<ChargeItem> charges =
            this.chargeItemQueryService.listChargeItemsForMedicationDispensePricingByDispenseIds(
                originDispenseIds, true);
        for (ChargeItem charge : charges) {
            if (charge == null || charge.getDispenseId() == null) {
                continue;
            }
            // 跨就诊账单按本页 encounter 收窄，避免同药嘱历史串价
            if (charge.getEncounterId() != null && !encounterId.equals(charge.getEncounterId())) {
                continue;
            }
            if (!this.isReturnMedicinePricingChargeStatus(charge.getStatusEnum())) {
                continue;
            }
            if (charge.getUnitPrice() == null) {
                continue;
            }
            String key = medReqLotKeyByOriginDispenseId.get(charge.getDispenseId());
            if (key == null) {
                continue;
            }
            // 同键多账单取首个非空单价（同药同批同价预期一致）
            if (!unitPriceByKey.containsKey(key)) {
                unitPriceByKey.put(key, charge.getUnitPrice());
            }
        }
        return unitPriceByKey;
    }

    /**
     * 退药明细定价所采纳的收费状态（与门诊退药/发药定价子集一致，含已退费态以便取消执行后仍可读单价）。
     *
     * @param statusEnum 收费明细 status_enum code
     * @return true 表示可纳入单价回落
     */
    private boolean isReturnMedicinePricingChargeStatus(String statusEnum) {
        if (statusEnum == null) {
            return false;
        }
        if (ChargeItemStatus.DRAFT.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.PLANNED.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.SETTLED.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.REFUNDING.getCode().equals(statusEnum)) {
            return true;
        }
        return ChargeItemStatus.REFUNDED.getCode().equals(statusEnum);
    }

    /**
     * 按药品 id + 批号 + 规范化单价合并应退数量与发放主键。
     *
     * @param rows 已回填单价的逐行 DTO
     * @return 汇总展示行（保持首次出现顺序）
     */
    private List<InpatientReturnMedicineDetailRowDto> aggregateByItemLotPrice(
        List<InpatientReturnMedicineDetailRowDto> rows
    ) {
        LinkedHashMap<String, InpatientReturnMedicineDetailRowDto> mergedByKey = new LinkedHashMap<>();
        for (InpatientReturnMedicineDetailRowDto row : rows) {
            if (row == null || row.getDispenseId() == null) {
                continue;
            }
            String groupKey = this.buildAggregateKey(
                row.getApplyTime(), row.getItemId(), row.getLotNumber(), row.getUnitPrice());
            InpatientReturnMedicineDetailRowDto existed = mergedByKey.get(groupKey);
            // 首条：拷贝为汇总桶，后续同键累加数量并收集 dispenseIds
            if (existed == null) {
                InpatientReturnMedicineDetailRowDto bucket = this.copyAsAggregateSeed(row);
                mergedByKey.put(groupKey, bucket);
                continue;
            }
            this.mergeIntoAggregateBucket(existed, row);
        }
        return new ArrayList<>(mergedByKey.values());
    }

    /**
     * 以首条明细为汇总桶种子（数量/追溯/可勾选等后续可累加改写）。
     *
     * @param row 组内首条
     * @return 新汇总行
     */
    private InpatientReturnMedicineDetailRowDto copyAsAggregateSeed(InpatientReturnMedicineDetailRowDto row) {
        InpatientReturnMedicineDetailRowDto bucket = new InpatientReturnMedicineDetailRowDto();
        bucket.setDispenseId(row.getDispenseId());
        List<Long> ids = new ArrayList<>();
        if (row.getDispenseIds() != null && !row.getDispenseIds().isEmpty()) {
            ids.addAll(row.getDispenseIds());
        } else {
            ids.add(row.getDispenseId());
        }
        bucket.setDispenseIds(ids);
        bucket.setRequestId(row.getRequestId());
        bucket.setItemId(row.getItemId());
        bucket.setItemBusNo(row.getItemBusNo());
        bucket.setItemName(row.getItemName());
        bucket.setLotNumber(row.getLotNumber());
        bucket.setUnitPrice(row.getUnitPrice());
        bucket.setTotalPrice(row.getTotalPrice());
        bucket.setQuantity(row.getQuantity());
        bucket.setUnitCode(row.getUnitCode());
        bucket.setUnitCodeText(row.getUnitCodeText());
        bucket.setDoctorName(row.getDoctorName());
        bucket.setApplicantName(row.getApplicantName());
        bucket.setApplyTime(row.getApplyTime());
        bucket.setRefundEnum(row.getRefundEnum());
        bucket.setRefundEnumText(row.getRefundEnumText());
        bucket.setRejectReasonText(row.getRejectReasonText());
        bucket.setServiceTable(row.getServiceTable());
        bucket.setTraceNo(row.getTraceNo());
        bucket.setBusNo(row.getBusNo());
        bucket.setSelectable(row.getSelectable());
        return bucket;
    }

    /**
     * 将同键明细并入汇总桶：数量求和、发放 id 去重追加、追溯去重拼接、可勾选取交集。
     *
     * @param bucket 汇总桶
     * @param row    待并入行
     */
    private void mergeIntoAggregateBucket(
        InpatientReturnMedicineDetailRowDto bucket,
        InpatientReturnMedicineDetailRowDto row
    ) {
        BigDecimal baseQty = bucket.getQuantity();
        if (baseQty == null) {
            baseQty = BigDecimal.ZERO;
        }
        BigDecimal addQty = row.getQuantity();
        if (addQty == null) {
            addQty = BigDecimal.ZERO;
        }
        bucket.setQuantity(baseQty.add(addQty));
        // 总价随数量累加（各行已按单价×数量算好）
        BigDecimal baseTotal = bucket.getTotalPrice();
        BigDecimal addTotal = row.getTotalPrice();
        if (baseTotal == null) {
            bucket.setTotalPrice(addTotal);
        } else if (addTotal != null) {
            bucket.setTotalPrice(baseTotal.add(addTotal));
        }
        List<Long> ids = bucket.getDispenseIds();
        if (ids == null) {
            ids = new ArrayList<>();
            bucket.setDispenseIds(ids);
        }
        if (row.getDispenseIds() != null) {
            for (Long id : row.getDispenseIds()) {
                if (id != null && !ids.contains(id)) {
                    ids.add(id);
                }
            }
        } else if (row.getDispenseId() != null && !ids.contains(row.getDispenseId())) {
            ids.add(row.getDispenseId());
        }
        bucket.setTraceNo(this.mergeTraceNos(bucket.getTraceNo(), row.getTraceNo()));
        bucket.setApplicantName(this.mergeApplicantNames(bucket.getApplicantName(), row.getApplicantName()));
        bucket.setRejectReasonText(this.mergeApplicantNames(bucket.getRejectReasonText(), row.getRejectReasonText()));
        // 组内任一非待退则整组不可勾选确认（避免半选误确认）
        if (!Boolean.TRUE.equals(row.getSelectable())) {
            bucket.setSelectable(Boolean.FALSE);
        }
        if (StringUtils.isEmpty(bucket.getDoctorName()) && StringUtils.isNotEmpty(row.getDoctorName())) {
            bucket.setDoctorName(row.getDoctorName());
        }
        if (StringUtils.isEmpty(bucket.getItemBusNo()) && StringUtils.isNotEmpty(row.getItemBusNo())) {
            bucket.setItemBusNo(row.getItemBusNo());
        }
        if (StringUtils.isEmpty(bucket.getBusNo()) && StringUtils.isNotEmpty(row.getBusNo())) {
            bucket.setBusNo(row.getBusNo());
        }
        // 同日块内保留最早申请时刻，便于前端排序
        if (row.getApplyTime() != null) {
            if (bucket.getApplyTime() == null || row.getApplyTime().isBefore(bucket.getApplyTime())) {
                bucket.setApplyTime(row.getApplyTime());
            }
        }
        // 状态展示：组内不全 PENDING 时以非待退为准（已退药 Tab 常见）
        if (DispenseStatus.PENDING_REFUND.getCode().equals(bucket.getRefundEnum())
            && row.getRefundEnum() != null
            && !DispenseStatus.PENDING_REFUND.getCode().equals(row.getRefundEnum())) {
            bucket.setRefundEnum(row.getRefundEnum());
            bucket.setRefundEnumText(row.getRefundEnumText());
        }
    }

    /**
     * 申请退药人去重拼接（顿号分隔）。
     *
     * @param left  已有
     * @param right 追加
     * @return 合并名
     */
    private String mergeApplicantNames(String left, String right) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        this.splitApplicantInto(names, left);
        this.splitApplicantInto(names, right);
        if (names.isEmpty()) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        return String.join("、", names);
    }

    /**
     * 将申请退药人串按顿号/逗号拆入集合。
     *
     * @param names 目标
     * @param raw   原始
     */
    private void splitApplicantInto(Set<String> names, String raw) {
        if (StringUtils.isEmpty(raw)) {
            return;
        }
        String[] tokens = raw.split("[、,]");
        for (String token : tokens) {
            if (token == null) {
                continue;
            }
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                names.add(trimmed);
            }
        }
    }

    /**
     * 追溯码去重拼接（逗号分隔）。
     *
     * @param left  已有
     * @param right 追加
     * @return 合并结果；皆空则空串
     */
    private String mergeTraceNos(String left, String right) {
        LinkedHashSet<String> parts = new LinkedHashSet<>();
        this.splitTraceInto(parts, left);
        this.splitTraceInto(parts, right);
        if (parts.isEmpty()) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        return String.join(",", parts);
    }

    /**
     * 将逗号分隔追溯码拆入集合（去空白）。
     *
     * @param parts 目标集合
     * @param raw   原始串
     */
    private void splitTraceInto(Set<String> parts, String raw) {
        if (StringUtils.isEmpty(raw)) {
            return;
        }
        String[] tokens = raw.split(",");
        for (String token : tokens) {
            if (token == null) {
                continue;
            }
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                parts.add(trimmed);
            }
        }
    }

    /**
     * 原药嘱 + 批号键（用于账单单价回落）。
     *
     * @param medReqId 原药嘱 id
     * @param lot      批号
     * @return 键
     */
    private String buildMedReqLotKey(Long medReqId, String lot) {
        String lotPart = GeneralSharedConstants.EMPTY_STRING;
        if (lot != null) {
            lotPart = lot.trim();
        }
        return String.valueOf(medReqId) + "|" + lotPart;
    }

    /**
     * 汇总键：申请自然日 + 药品 id + 批号 + 规范化单价（stripTrailingZeros）。
     *
     * @param applyTime 申请退药时间；空日键为 {@code -}
     * @param itemId    药品定义 id
     * @param lotNumber 批号
     * @param unitPrice 账单单价；可空
     * @return 汇总键
     */
    private String buildAggregateKey(
        LocalDateTime applyTime,
        Long itemId,
        String lotNumber,
        BigDecimal unitPrice
    ) {
        String dayPart = "-";
        if (applyTime != null) {
            LocalDate day = applyTime.toLocalDate();
            dayPart = day.toString();
        }
        String lotPart = GeneralSharedConstants.EMPTY_STRING;
        if (lotNumber != null) {
            lotPart = lotNumber.trim();
        }
        String pricePart = GeneralSharedConstants.EMPTY_STRING;
        if (unitPrice != null) {
            pricePart = unitPrice.stripTrailingZeros().toPlainString();
        }
        return dayPart + "|" + String.valueOf(itemId) + "|" + lotPart + "|" + pricePart;
    }
}
