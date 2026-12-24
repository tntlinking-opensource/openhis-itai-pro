/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.workbenchops.support;

import com.zxplat.application.outpatient.financial.feedetail.support.OutpatientFeeDetailLoader;
import com.zxplat.application.report.feedetail.inpatient.support.InpatientFeeDetailReportQuerySupport;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailChargeRowQueryModel;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailPageQuery;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.share.constants.OutpatientFeeDetailConstants;
import com.zxplat.domain.share.constants.PractitionerWorkloadConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 工作台经营概览读侧支持：日窗解析、费用明细 scope 装载（对齐 AS-RPT-008/009）。
 *
 * <p>本类只读、不写库。门诊走 Payment {@code bill_date}；住院走 ChargeItem {@code entered_date}。</p>
 */
@Component
@RequiredArgsConstructor
public class WorkbenchOpsOverviewQuerySupport {

    /** 单次查询闭区间最长自然日数；超则拒绝，不是默认展示天数。 */
    private static final int MAX_RANGE_DAYS = 31;

    /** 门诊费用明细 scope（Payment 轴）。 */
    private final OutpatientFeeDetailLoader outpatientFeeDetailLoader;

    /** 住院费用明细 scope（entered_date 轴 + 反结源剔除）。 */
    private final InpatientFeeDetailReportQuerySupport inpatientFeeDetailReportQuerySupport;

    /** 物化费用明细候选行。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /**
     * 校验并规范化就诊范围码。
     *
     * @param encounterScope 入参范围
     * @return 规范化码
     * @throws BusinessException {@code EX-RPT-WBO-102} 非法或空
     */
    public String normalizeEncounterScope(String encounterScope) {
        // 空范围拒绝：禁止默认混查
        if (encounterScope == null || encounterScope.isBlank()) {
            throw new BusinessException("EX-RPT-WBO-102", "请选择门诊或住院");
        }
        String normalized = encounterScope.trim();
        // 仅允许门诊/住院两码
        if (PractitionerWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT.equals(normalized)) {
            return normalized;
        }
        if (PractitionerWorkloadConstants.ENCOUNTER_SCOPE_INPATIENT.equals(normalized)) {
            return normalized;
        }
        throw new BusinessException("EX-RPT-WBO-102", "就诊范围仅支持门诊或住院");
    }

    /**
     * 校验前端传入的趋势日窗：必填、起≤止、闭区间天数不超过安全上限。
     *
     * <p>不补默认近 N 日；超上限拒绝而非静默截断，避免界面选了长窗实际只查一部分。</p>
     *
     * @param dateFrom 起日（含）
     * @param dateTo   止日（含）
     * @return [dateFrom, dateTo]
     * @throws BusinessException {@code EX-RPT-WBO-102} 缺日、起晚于止或超长
     */
    public LocalDate[] resolveDateWindow(LocalDate dateFrom, LocalDate dateTo) {
        // Gate：日窗由前端组装，缺一即拒绝，禁止后端 LocalDate.now() 冒充默认
        if (dateFrom == null || dateTo == null) {
            throw new BusinessException("EX-RPT-WBO-102", "请选择起止日期");
        }
        // Gate：起晚于止无法构成闭区间
        if (dateFrom.isAfter(dateTo)) {
            throw new BusinessException("EX-RPT-WBO-102", "开始日期不能晚于结束日期");
        }
        long inclusiveDays = ChronoUnit.DAYS.between(dateFrom, dateTo) + 1L;
        // Gate：超长窗一次全量装载会拖垮工作台，拒绝而非截断
        if (inclusiveDays > MAX_RANGE_DAYS) {
            throw new BusinessException(
                "EX-RPT-WBO-102",
                "查询区间最多 " + MAX_RANGE_DAYS + " 天");
        }
        return new LocalDate[] {dateFrom, dateTo};
    }

    /**
     * 按就诊范围装载费用明细候选行（一次扫窗，供按日分桶与今日构成复用）。
     *
     * @param encounterScope 已规范化范围
     * @param dateFrom       起日
     * @param dateTo         止日
     * @return 候选行；无命中为空列表（非 null）
     */
    public List<OutpatientFeeDetailChargeRowQueryModel> loadFeeDetailChargeRows(
        String encounterScope,
        LocalDate dateFrom,
        LocalDate dateTo) {
        OutpatientFeeDetailPageQuery query = this.buildFeeDetailQuery(dateFrom, dateTo);
        // Pre：门诊 Payment 轴；住院 entered_date 轴（含反结源剔除）
        if (PractitionerWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT.equals(encounterScope)) {
            this.outpatientFeeDetailLoader.prepareOutpatientFeeDetailSummarizeScopesFromChargeBill(query);
        } else {
            this.inpatientFeeDetailReportQuerySupport
                .prepareInpatientFeeDetailSummarizeScopesFromChargeBill(query);
        }
        List<OutpatientFeeDetailChargeRowQueryModel> rows =
            this.chargeItemQueryService.listOutpatientFeeDetailChargeRows(query);
        // 无命中统一空列表，禁止返回 null
        if (rows == null) {
            return new ArrayList<>();
        }
        return rows;
    }

    /**
     * 构造费用明细 Query（全日时刻闭区间、收退 ALL、跳过医保分摊）。
     *
     * @param dateFrom 起日
     * @param dateTo   止日
     * @return Query
     */
    public OutpatientFeeDetailPageQuery buildFeeDetailQuery(LocalDate dateFrom, LocalDate dateTo) {
        OutpatientFeeDetailPageQuery query = new OutpatientFeeDetailPageQuery();
        // 自然日扩成全日时刻，对齐费用明细 LocalDateTime 窗
        query.setBillDateFrom(dateFrom.atStartOfDay());
        query.setBillDateTo(dateTo.atTime(23, 59, 59));
        query.setTradeDirection(OutpatientFeeDetailConstants.TRADE_DIRECTION_ALL);
        query.setSkipYbFundAmountAttach(Boolean.TRUE);
        return query;
    }

    /**
     * 从全窗行中切出指定自然日的行（按 paymentContext.billDate）。
     *
     * @param allRows 全窗候选行
     * @param bizDate 目标自然日
     * @return 当日行；无命中为空列表
     */
    public List<OutpatientFeeDetailChargeRowQueryModel> filterRowsByBizDate(
        List<OutpatientFeeDetailChargeRowQueryModel> allRows,
        LocalDate bizDate) {
        List<OutpatientFeeDetailChargeRowQueryModel> dayRows = new ArrayList<>();
        // 无源或无目标日 → 空
        if (allRows == null || allRows.isEmpty() || bizDate == null) {
            return dayRows;
        }
        for (OutpatientFeeDetailChargeRowQueryModel row : allRows) {
            // 缺上下文跳过
            if (row == null || row.getPaymentContext() == null
                || row.getPaymentContext().getBillDate() == null) {
                continue;
            }
            // 自然日相等才入当日切片
            if (bizDate.equals(row.getPaymentContext().getBillDate().toLocalDate())) {
                dayRows.add(row);
            }
        }
        return dayRows;
    }
}
