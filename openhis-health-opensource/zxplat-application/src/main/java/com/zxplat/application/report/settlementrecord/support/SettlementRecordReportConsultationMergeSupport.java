/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.support;

import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportAmountBlockDto;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.SettlementRecordLedgerEncounterGroupQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.SettlementRecordLedgerLineQueryModel;
import com.zxplat.domain.share.enums.PaymentStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 同就诊纯诊查费结算并入实质结算，并剔除费用全空行 / 纯挂号收退组（AS-RPT-018 BR-RPT-SSL-012/016/017）。
 *
 * <p>挂号诊查费常单独成单；有实质费用结算时把诊查费金额归入最早实质结算的 fin_type 列，
 * 不再单拎一行。仅收挂号诊查费（无退）保留；组内全是诊查费且含退费则整组不展示。</p>
 *
 * <p>零元挂号等 SUCCESS 且 static/渠道全 0 的流水会占一行并误触小计，须在归并前剔除。</p>
 */
@Component
@RequiredArgsConstructor
public class SettlementRecordReportConsultationMergeSupport {

    /** 金额块判定与合并。 */
    private final SettlementRecordReportAmountAssembler amountAssembler;

    /**
     * 剔除费用/支付全空结算行（零元挂号等）；组被剔空则丢弃整组。
     *
     * @param groups                 工伤排除后的就诊组
     * @param amountBlockByPaymentId paymentId → 金额块；同步 remove 空行 id
     * @return 非空组列表
     */
    public List<SettlementRecordLedgerEncounterGroupQueryModel> stripBlankSettlements(
        List<SettlementRecordLedgerEncounterGroupQueryModel> groups,
        Map<Long, SettlementRecordReportAmountBlockDto> amountBlockByPaymentId) {
        List<SettlementRecordLedgerEncounterGroupQueryModel> result = new ArrayList<>();
        if (groups == null || groups.isEmpty()) {
            return result;
        }
        for (SettlementRecordLedgerEncounterGroupQueryModel group : groups) {
            if (group == null || group.getPayments() == null) {
                continue;
            }
            List<SettlementRecordLedgerLineQueryModel> kept = new ArrayList<>();
            for (SettlementRecordLedgerLineQueryModel line : group.getPayments()) {
                if (line == null || line.getPaymentId() == null) {
                    continue;
                }
                SettlementRecordReportAmountBlockDto block = null;
                if (amountBlockByPaymentId != null) {
                    block = amountBlockByPaymentId.get(line.getPaymentId());
                }
                // 费用与支付全 0：不进台账展示（典型零元挂号 SUCCESS）
                if (this.amountAssembler.isBlankSettlementAmount(block)) {
                    if (amountBlockByPaymentId != null) {
                        amountBlockByPaymentId.remove(line.getPaymentId());
                    }
                    continue;
                }
                kept.add(line);
            }
            // 组内无有效结算：整组丢弃，避免空就诊占分页
            if (kept.isEmpty()) {
                continue;
            }
            group.setPayments(kept);
            result.add(group);
        }
        return result;
    }

    /**
     * 剔除「仅挂号诊查费且含退」的就诊组（纯收退不进台账；只收挂号费保留）。
     *
     * <p>有实质费用的就诊不受影响（诊查费随后并入实质结算）。</p>
     *
     * @param groups                 已剔空行后的就诊组
     * @param amountBlockByPaymentId paymentId → 金额块；同步 remove 被丢弃 id
     * @return 保留组列表
     */
    public List<SettlementRecordLedgerEncounterGroupQueryModel> stripConsultationFeeOnlyRefundGroups(
        List<SettlementRecordLedgerEncounterGroupQueryModel> groups,
        Map<Long, SettlementRecordReportAmountBlockDto> amountBlockByPaymentId) {
        List<SettlementRecordLedgerEncounterGroupQueryModel> result = new ArrayList<>();
        if (groups == null || groups.isEmpty()) {
            return result;
        }
        for (SettlementRecordLedgerEncounterGroupQueryModel group : groups) {
            if (group == null || group.getPayments() == null || group.getPayments().isEmpty()) {
                continue;
            }
            // 组内全是纯诊查费且含退费：整组丢弃（挂号收退净空）
            if (this.isConsultationFeeOnlyRefundGroup(group, amountBlockByPaymentId)) {
                this.removeGroupAmountBlocks(group, amountBlockByPaymentId);
                continue;
            }
            result.add(group);
        }
        return result;
    }

    /**
     * 就地合并各组纯诊查费行到最早实质结算，并回写金额 Map。
     *
     * @param groups                 工伤排除且已剔空行/纯挂号收退后的就诊组；就地改 payments
     * @param amountBlockByPaymentId paymentId → 金额块；就地改 survivor、移除被并入 id
     * @return 合并后的组列表（与入参同一引用顺序）
     */
    public List<SettlementRecordLedgerEncounterGroupQueryModel> mergeConsultationFeeOnlyPayments(
        List<SettlementRecordLedgerEncounterGroupQueryModel> groups,
        Map<Long, SettlementRecordReportAmountBlockDto> amountBlockByPaymentId) {
        List<SettlementRecordLedgerEncounterGroupQueryModel> result = new ArrayList<>();
        if (groups == null || groups.isEmpty()) {
            return result;
        }
        for (SettlementRecordLedgerEncounterGroupQueryModel group : groups) {
            if (group == null) {
                continue;
            }
            this.mergeGroup(group, amountBlockByPaymentId);
            result.add(group);
        }
        return result;
    }

    /**
     * 是否「仅挂号诊查费且含退」组：无实质费用、行均为纯诊查费、且至少一笔退费。
     *
     * @param group                  就诊组
     * @param amountBlockByPaymentId 金额 Map
     * @return true=应整组剔除
     */
    private boolean isConsultationFeeOnlyRefundGroup(
        SettlementRecordLedgerEncounterGroupQueryModel group,
        Map<Long, SettlementRecordReportAmountBlockDto> amountBlockByPaymentId) {
        boolean hasRefund = false;
        for (SettlementRecordLedgerLineQueryModel line : group.getPayments()) {
            if (line == null || line.getPaymentId() == null) {
                continue;
            }
            SettlementRecordReportAmountBlockDto block = null;
            if (amountBlockByPaymentId != null) {
                block = amountBlockByPaymentId.get(line.getPaymentId());
            }
            // 空白行按剔空后不应残留；防御当实质处理以免误丢
            if (this.amountAssembler.isBlankSettlementAmount(block)) {
                return false;
            }
            // 任一非纯诊查费 → 有开药/检查等实质费用，保留整组
            if (!this.amountAssembler.isConsultationFeeOnly(block)) {
                return false;
            }
            if (this.isRefundLedgerLine(line)) {
                hasRefund = true;
            }
        }
        // 全是诊查费且含退：纯挂号收退
        return hasRefund;
    }

    /**
     * 台账行是否退费（状态 REFUNDED，或有关联原单）。
     *
     * @param line 结算行
     * @return true=退费行
     */
    private boolean isRefundLedgerLine(SettlementRecordLedgerLineQueryModel line) {
        if (line == null) {
            return false;
        }
        if (PaymentStatus.REFUNDED.getCode().equals(line.getStatusEnumCode())) {
            return true;
        }
        // 部分存量退费以 relationId 锚定原单
        return line.getRelationId() != null;
    }

    /**
     * 从金额 Map 移除整组 paymentId。
     *
     * @param group                  就诊组
     * @param amountBlockByPaymentId 金额 Map
     */
    private void removeGroupAmountBlocks(
        SettlementRecordLedgerEncounterGroupQueryModel group,
        Map<Long, SettlementRecordReportAmountBlockDto> amountBlockByPaymentId) {
        if (group == null || group.getPayments() == null || amountBlockByPaymentId == null) {
            return;
        }
        for (SettlementRecordLedgerLineQueryModel line : group.getPayments()) {
            if (line != null && line.getPaymentId() != null) {
                amountBlockByPaymentId.remove(line.getPaymentId());
            }
        }
    }

    /**
     * 单就诊组：有实质结算时吞并纯诊查费行；否则保持原样（仅收挂号费）。
     *
     * @param group                  就诊组
     * @param amountBlockByPaymentId 金额 Map
     */
    private void mergeGroup(
        SettlementRecordLedgerEncounterGroupQueryModel group,
        Map<Long, SettlementRecordReportAmountBlockDto> amountBlockByPaymentId) {
        if (group.getPayments() == null || group.getPayments().isEmpty()) {
            return;
        }
        List<SettlementRecordLedgerLineQueryModel> consultationOnly = new ArrayList<>();
        List<SettlementRecordLedgerLineQueryModel> substantive = new ArrayList<>();
        for (SettlementRecordLedgerLineQueryModel line : group.getPayments()) {
            if (line == null || line.getPaymentId() == null) {
                continue;
            }
            SettlementRecordReportAmountBlockDto block = null;
            if (amountBlockByPaymentId != null) {
                block = amountBlockByPaymentId.get(line.getPaymentId());
            }
            // 防御：空白行不应进入归并（stripBlank 已剔，此处再挡）
            if (this.amountAssembler.isBlankSettlementAmount(block)) {
                continue;
            }
            // 纯诊查费 → 待并入队列；其余 → 实质结算
            if (this.amountAssembler.isConsultationFeeOnly(block)) {
                consultationOnly.add(line);
                continue;
            }
            substantive.add(line);
        }
        // 无实质结算：只收挂号费组已在上游保留；含退组已剔除
        if (substantive.isEmpty()) {
            return;
        }
        // 无纯诊查费：无需合并
        if (consultationOnly.isEmpty()) {
            return;
        }
        SettlementRecordLedgerLineQueryModel survivor = this.pickEarliestLine(substantive);
        if (survivor == null || survivor.getPaymentId() == null) {
            return;
        }
        SettlementRecordReportAmountBlockDto survivorBlock = null;
        if (amountBlockByPaymentId != null) {
            survivorBlock = amountBlockByPaymentId.get(survivor.getPaymentId());
        }
        // 缺 survivor 金额块时无法归类，放弃合并以免丢行
        if (survivorBlock == null) {
            return;
        }
        for (SettlementRecordLedgerLineQueryModel consultationLine : consultationOnly) {
            if (consultationLine == null || consultationLine.getPaymentId() == null) {
                continue;
            }
            SettlementRecordReportAmountBlockDto consultationBlock =
                amountBlockByPaymentId.get(consultationLine.getPaymentId());
            // Pre：诊查费金额归入实质结算的 fin_type/支付列
            this.amountAssembler.mergeAmountBlockInto(survivorBlock, consultationBlock);
            amountBlockByPaymentId.remove(consultationLine.getPaymentId());
        }
        // Asm：组内只保留实质结算行（诊查费已并入 survivor）
        group.setPayments(substantive);
    }

    /**
     * 取结算时间最早的一行（同时间取较小 paymentId），作为诊查费归并宿主。
     *
     * @param lines 实质结算行
     * @return 最早行；空列表 null
     */
    private SettlementRecordLedgerLineQueryModel pickEarliestLine(
        List<SettlementRecordLedgerLineQueryModel> lines) {
        SettlementRecordLedgerLineQueryModel earliest = null;
        for (SettlementRecordLedgerLineQueryModel line : lines) {
            if (line == null) {
                continue;
            }
            if (earliest == null) {
                earliest = line;
                continue;
            }
            int compared = this.compareBillDateThenId(line, earliest);
            // line 更早 → 替换宿主
            if (compared < 0) {
                earliest = line;
            }
        }
        return earliest;
    }

    /**
     * 按 billDate 升序、同刻按 paymentId 升序比较。
     *
     * @param left  左行
     * @param right 右行
     * @return 负=left 更早
     */
    private int compareBillDateThenId(
        SettlementRecordLedgerLineQueryModel left,
        SettlementRecordLedgerLineQueryModel right) {
        LocalDateTime leftBill = left.getBillDate();
        LocalDateTime rightBill = right.getBillDate();
        if (leftBill == null && rightBill == null) {
            return this.comparePaymentId(left.getPaymentId(), right.getPaymentId());
        }
        // 空结算时间视为更晚，避免抢宿主
        if (leftBill == null) {
            return 1;
        }
        if (rightBill == null) {
            return -1;
        }
        int byTime = leftBill.compareTo(rightBill);
        if (byTime != 0) {
            return byTime;
        }
        return this.comparePaymentId(left.getPaymentId(), right.getPaymentId());
    }

    /**
     * paymentId 升序；null 视为更大。
     *
     * @param leftId  左 id
     * @param rightId 右 id
     * @return 比较结果
     */
    private int comparePaymentId(Long leftId, Long rightId) {
        if (leftId == null && rightId == null) {
            return 0;
        }
        if (leftId == null) {
            return 1;
        }
        if (rightId == null) {
            return -1;
        }
        return leftId.compareTo(rightId);
    }
}
