/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.support;

import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportAmountBlockDto;
import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportRowDto;
import com.zxplat.domain.share.constants.SettlementRecordReportConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 就诊小计伪行插入（AS-RPT-018 BR-RPT-SSL-008）。
 */
@Component
@RequiredArgsConstructor
public class SettlementRecordReportSubtotalAssembler {

    /** 金额块求和。 */
    private final SettlementRecordReportAmountAssembler amountAssembler;

    /**
     * 同就诊 ≥2 笔结算时在组末插入 SUBTOTAL 行（保持 enrich 就诊顺序）。
     *
     * @param settlementRows 仅 SETTLEMENT 行
     * @return 含小计的行列表
     */
    public List<SettlementRecordReportRowDto> insertSubtotals(
        List<SettlementRecordReportRowDto> settlementRows) {
        List<SettlementRecordReportRowDto> result = new ArrayList<>();
        // 空入参：直接返回
        if (settlementRows == null || settlementRows.isEmpty()) {
            return result;
        }
        List<SettlementRecordReportRowDto> currentGroup = new ArrayList<>();
        Long currentEncounterId = null;
        for (SettlementRecordReportRowDto row : settlementRows) {
            if (row == null) {
                continue;
            }
            Long encounterId = row.getEncounterId();
            // 就诊切换：先收口上一组
            if (currentEncounterId != null && !currentEncounterId.equals(encounterId)) {
                this.appendGroupWithOptionalSubtotal(result, currentGroup);
                currentGroup = new ArrayList<>();
            }
            currentEncounterId = encounterId;
            currentGroup.add(row);
        }
        this.appendGroupWithOptionalSubtotal(result, currentGroup);
        return result;
    }

    /**
     * 追加一组结算行，并在 ≥2 笔时追加小计。
     *
     * @param result 输出列表
     * @param group 单就诊结算行
     */
    private void appendGroupWithOptionalSubtotal(
        List<SettlementRecordReportRowDto> result,
        List<SettlementRecordReportRowDto> group) {
        if (group == null || group.isEmpty()) {
            return;
        }
        for (SettlementRecordReportRowDto row : group) {
            result.add(row);
        }
        // 仅 1 笔：不出小计
        if (group.size() < 2) {
            return;
        }
        List<SettlementRecordReportAmountBlockDto> blocks = new ArrayList<>();
        for (SettlementRecordReportRowDto row : group) {
            if (row.getAmounts() != null) {
                blocks.add(row.getAmounts());
            }
        }
        SettlementRecordReportAmountBlockDto subtotalBlock =
            this.amountAssembler.sumAmountBlocks(blocks);
        SettlementRecordReportRowDto subtotalRow = new SettlementRecordReportRowDto();
        subtotalRow.setRowKind(SettlementRecordReportConstants.ROW_KIND_SUBTOTAL);
        subtotalRow.setEncounterId(group.get(0).getEncounterId());
        subtotalRow.setPatientName("小计");
        // 组内已按结算时间倒序：取首行（最晚）作为小计展示结算时间
        subtotalRow.setSettlementTime(group.get(0).getSettlementTime());
        this.amountAssembler.copyFlatAmountFields(subtotalRow, subtotalBlock);
        result.add(subtotalRow);
    }
}
