/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.workbenchops.service;

import com.zxplat.application.report.feedetail.dto.FeeDetailDailySettlementBucketDto;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryRowDto;
import com.zxplat.application.report.feedetail.support.FeeDetailReportFinTypeSummaryAssembler;
import com.zxplat.application.report.workbenchops.mapper.WorkbenchOpsOverviewMapper;
import com.zxplat.application.report.workbenchops.request.LoadWorkbenchOpsOverviewRequest;
import com.zxplat.application.report.workbenchops.response.LoadWorkbenchOpsOverviewResponse;
import com.zxplat.application.report.workbenchops.support.WorkbenchOpsOverviewQuerySupport;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailChargeRowQueryModel;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailPageQuery;
import com.zxplat.domain.share.constants.FeeDetailReportConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 工作台经营概览只读编排（AS-RPT-020 IF-RPT-WBO-01）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>{@link CurrentOperatorResolver}：登录 Gate</li>
 *   <li>{@link WorkbenchOpsOverviewQuerySupport}：日窗、费用明细 scope 装载与按日切片</li>
 *   <li>{@link FeeDetailReportFinTypeSummaryAssembler}：按日结算桶 + 今日费用大类构成（对齐 AS-RPT-008/009）</li>
 *   <li>{@link WorkbenchOpsOverviewMapper}：Response 装配</li>
 * </ul>
 * <p>接入：AppServiceControllerRegistrar →
 * {@code POST /api/app/workbenchOpsOverview/{methodName}}；不另写 RestController。</p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class WorkbenchOpsOverviewAppService {

    /** 登录 Gate。 */
    private final CurrentOperatorResolver currentOperatorResolver;

    /** 日窗与费用明细装载。 */
    private final WorkbenchOpsOverviewQuerySupport querySupport;

    /** 按日分桶与费用大类汇总（与费用明细报表同 Assembler）。 */
    private final FeeDetailReportFinTypeSummaryAssembler feeDetailReportFinTypeSummaryAssembler;

    /** Request/Response 映射。 */
    private final WorkbenchOpsOverviewMapper workbenchOpsOverviewMapper;

    /**
     * IF-RPT-WBO-01：加载经营概览（止日摘要 + 日窗人次/收入趋势 + 止日费用大类构成）。
     *
     * <p>一次装载前端日窗内费用明细候选行，内存按日分桶；构成仅切止日行再走 {@code FEE_CATEGORY}。
     * 金额单位元；人次=结算人次（BR-RPT-OFD-009）。日窗权威在前端。</p>
     *
     * @param request 就诊范围 + 起止日
     * @return 概览数据包
     * @throws BusinessException {@code EX-RPT-WBO-101} 未登录；{@code EX-RPT-WBO-102} 范围非法；
     *         {@code EX-RPT-WBO-103} 查询失败
     */
    public LoadWorkbenchOpsOverviewResponse loadWorkbenchOpsOverview(
        LoadWorkbenchOpsOverviewRequest request) {
        // Gate：须已登录
        this.currentOperatorResolver.requireOperatorId(
            "EX-RPT-WBO-101",
            "经营概览加载失败，请稍后重试");
        // Gate：request 空体按空字段处理
        LoadWorkbenchOpsOverviewRequest safeRequest = request;
        if (safeRequest == null) {
            safeRequest = new LoadWorkbenchOpsOverviewRequest();
        }
        try {
            // Gate：就诊范围必填且仅门诊/住院
            String encounterScope = this.querySupport.normalizeEncounterScope(safeRequest.getEncounterScope());
            // Gate：日窗以前端 dateFrom/dateTo 为准，缺日或超长拒绝
            LocalDate[] window = this.querySupport.resolveDateWindow(
                safeRequest.getDateFrom(), safeRequest.getDateTo());
            LocalDate dateFrom = window[0];
            LocalDate dateTo = window[1];
            // Pre：一次装载日窗费用明细候选行（门诊 bill_date / 住院 entered_date）
            List<OutpatientFeeDetailChargeRowQueryModel> chargeRows =
                this.querySupport.loadFeeDetailChargeRows(encounterScope, dateFrom, dateTo);
            // Asm：按自然日分桶结算人次与售价；缺日补 0
            List<FeeDetailDailySettlementBucketDto> dailyBuckets =
                this.feeDetailReportFinTypeSummaryAssembler.assembleDailySettlementBuckets(
                    chargeRows, dateFrom, dateTo);
            // Pre：切出今日行供费用大类构成；无命中则构成空列表
            List<OutpatientFeeDetailChargeRowQueryModel> todayRows =
                this.querySupport.filterRowsByBizDate(chargeRows, dateTo);
            List<FeeDetailReportSummaryRowDto> compositionRows =
                this.assembleTodayFeeCategoryRows(todayRows, dateTo);
            // Asm：映射概览响应
            return this.workbenchOpsOverviewMapper.toOverviewResponse(
                encounterScope, dateFrom, dateTo, dailyBuckets, compositionRows);
        } catch (BusinessException businessException) {
            // Gate：业务异常原样上抛
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("工作台经营概览加载失败", runtimeException);
            throw new BusinessException(
                "EX-RPT-WBO-103",
                "经营概览加载失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * 今日候选行按费用大类汇总（跳过进价；空日不查库）。
     *
     * @param todayRows 今日切片行
     * @param today     今日日期（写入 Query 日窗占位）
     * @return 费用大类汇总行；无命中为空列表
     */
    private List<FeeDetailReportSummaryRowDto> assembleTodayFeeCategoryRows(
        List<OutpatientFeeDetailChargeRowQueryModel> todayRows,
        LocalDate today) {
        // 今日无结算 → 构成空，禁止空缓存触发 Assembler 再扫 Payment
        if (todayRows == null || todayRows.isEmpty()) {
            return Collections.emptyList();
        }
        OutpatientFeeDetailPageQuery todayQuery = this.querySupport.buildFeeDetailQuery(today, today);
        // Pre：写入已切片缓存，assembleSummaryRows 非空缓存不再 list 全窗
        todayQuery.setCachedChargeRows(todayRows);
        // Asm：FEE_CATEGORY 分桶；跳过进价以降低工作台耗时
        return this.feeDetailReportFinTypeSummaryAssembler.assembleSummaryRows(
            FeeDetailReportConstants.SUMMARY_DIMENSION_FEE_CATEGORY,
            todayQuery,
            List.of(),
            Map.of(),
            "EX-RPT-WBO-103",
            "经营概览构成统计失败，请稍后重试",
            false);
    }
}
