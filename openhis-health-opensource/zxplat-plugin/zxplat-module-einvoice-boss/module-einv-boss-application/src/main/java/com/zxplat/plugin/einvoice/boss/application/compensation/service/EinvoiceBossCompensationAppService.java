/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.einvoice.boss.application.compensation.service;

import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.plugin.einvoice.boss.application.compensation.response.BatchCompensateResult;
import com.zxplat.plugin.einvoice.boss.application.compensation.response.BossPendingCompensationStats;
import com.zxplat.plugin.einvoice.boss.application.compensation.response.ListPendingCompensationResponse;
import com.zxplat.plugin.einvoice.boss.application.compensation.request.BatchInvoiceIdsRequest;
import com.zxplat.plugin.einvoice.boss.application.compensation.request.ListPendingCompensationRequest;
import com.zxplat.plugin.einvoice.boss.application.internal.compensation.BossCompensationQuerySupport;
import com.zxplat.plugin.einvoice.boss.application.internal.issue.EinvoiceBossIssueService;
import com.zxplat.plugin.einvoice.boss.domain.share.EinvBossErrorCodes;
import com.zxplat.plugin.einvoice.boss.domain.reconcile.result.BossCompensationRow;
import com.zxplat.plugin.einvoice.boss.domain.issue.result.BossInvoiceIssueResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * 待补偿开票页（HTTP：{@code /api/app/einvoiceBossCompensation/*}）。
 *
 * <p>扫描 DRAFT/失败任务、批量重新入队/立即开具、按 busNo 查票补偿。</p>
 */
@Service
@RequiredArgsConstructor
public class EinvoiceBossCompensationAppService {

    private final BossCompensationQuerySupport compensationQuerySupport;
    private final EinvoiceBossIssueService issueAppService;

    /**
     * 待补偿统计（角标/铃铛/菜单徽标）。
     *
     * <p>走轻量聚合 {@link BossCompensationQuerySupport#loadCompensationStats}，禁止为角标逐张
     * {@code loadForInvoice}；明细完整 hydrate 仅由 {@link #listPendingCompensation} 承担。</p>
     *
     * @return 分类计数与扫描截断标记
     */
    public BossPendingCompensationStats getPendingCompensationStats() {
        // Gate：只读统计，不触发开票/入队写路径
        // Pre：候选扫描 + 批量分类事实（invoice 状态/时间锚点 + 任务），禁止 N 次完整快照
        // Asm：直接返回 support 汇总结果（含 scanTruncated）
        return compensationQuerySupport.loadCompensationStats();
    }

    /**
     * 待补偿数量（兼容旧接口；内部复用轻量统计）。
     *
     * @return 待处理总数
     */
    public long getPendingCount() {
        // Gate/Pre/Asm：与 getPendingCompensationStats 同源，仅取 pendingCount
        return getPendingCompensationStats().getPendingCount();
    }

    /**
     * 待补偿列表（含统计摘要）；补偿工作台进页使用，允许完整开票快照 hydrate。
     *
     * @param request 查询条件；null 时按默认分页
     * @return 分页结果
     */
    public ListPendingCompensationResponse listPendingCompensation(ListPendingCompensationRequest request) {
        // Gate：列表允许完整扫描；空请求按默认页参数处理
        ListPendingCompensationRequest safe = request;
        if (safe == null) {
            safe = new ListPendingCompensationRequest();
        }
        // Pre：按筛选装载明细行（内部仍逐张 loadForInvoice，仅进页触发）
        List<BossCompensationRow> filtered = compensationQuerySupport.loadCompensationRows(safe);
        ListPendingCompensationResponse response = new ListPendingCompensationResponse();
        // Asm：行集合摘要 + 截断标记 + 内存分页切片
        response.setStats(compensationQuerySupport.toStats(filtered));
        response.getStats().setScanTruncated(compensationQuerySupport.isLastScanTruncated());

        int pageNo = 1;
        if (safe.getPageNo() != null && safe.getPageNo() >= 1) {
            pageNo = safe.getPageNo();
        }
        int pageSize = 20;
        if (safe.getPageSize() != null && safe.getPageSize() >= 1) {
            pageSize = safe.getPageSize();
        }
        int from = (pageNo - 1) * pageSize;
        response.setTotal(filtered.size());
        // 起始下标超出总数：返回空页
        if (from >= filtered.size()) {
            response.setRows(List.of());
            return response;
        }
        int to = Math.min(from + pageSize, filtered.size());
        response.setRows(filtered.subList(from, to));
        return response;
    }

    /**
     * 待补偿「重新入队」。
     *
     * @param invoiceId 票据主键
     */
    public void compensateRequeue(Long invoiceId) {
        issueAppService.compensateRequeue(invoiceId);
    }

    /**
     * 立即同步开具一次。
     *
     * @param invoiceId 票据主键
     * @return 开具结果
     */
    public BossInvoiceIssueResult issueNow(Long invoiceId) {
        return issueAppService.issueNow(invoiceId);
    }

    /**
     * 按 busNo 查票补偿。
     *
     * @param invoiceId 票据主键
     * @return 查票结果
     */
    public Optional<BossInvoiceIssueResult> recoverByBusNo(Long invoiceId) {
        return issueAppService.recoverByBusNo(invoiceId);
    }

    /**
     * 批量重新入队。
     *
     * @param request 票据主键列表
     * @return 批量结果
     */
    public BatchCompensateResult batchCompensateRequeue(BatchInvoiceIdsRequest request) {
        BatchCompensateResult result = new BatchCompensateResult();
        if (request == null || request.getInvoiceIds() == null || request.getInvoiceIds().isEmpty()) {
            throw new BusinessException(EinvBossErrorCodes.EINV_TASK_NOT_FOUND, "请选择待补开票据");
        }
        for (Long invoiceId : request.getInvoiceIds()) {
            BatchCompensateResult.BatchCompensateItemDto item = new BatchCompensateResult.BatchCompensateItemDto();
            item.setInvoiceId(invoiceId);
            try {
                issueAppService.compensateRequeue(invoiceId);
                item.setSuccess(true);
                result.setSuccessCount(result.getSuccessCount() + 1);
            } catch (Exception ex) {
                item.setSuccess(false);
                item.setMessage(ex.getMessage());
                result.setFailCount(result.getFailCount() + 1);
            }
            result.getItems().add(item);
        }
        return result;
    }

    /**
     * 批量立即开具。
     *
     * @param request 票据主键列表
     * @return 批量结果
     */
    public BatchCompensateResult batchIssueNow(BatchInvoiceIdsRequest request) {
        BatchCompensateResult result = new BatchCompensateResult();
        if (request == null || request.getInvoiceIds() == null || request.getInvoiceIds().isEmpty()) {
            throw new BusinessException(EinvBossErrorCodes.EINV_TASK_NOT_FOUND, "请选择待补开票据");
        }
        for (Long invoiceId : request.getInvoiceIds()) {
            BatchCompensateResult.BatchCompensateItemDto item = new BatchCompensateResult.BatchCompensateItemDto();
            item.setInvoiceId(invoiceId);
            try {
                BossInvoiceIssueResult issueResult = issueAppService.issueNow(invoiceId);
                item.setSuccess(true);
                if (issueResult != null) {
                    item.setBillNo(issueResult.getBillNo());
                }
                result.setSuccessCount(result.getSuccessCount() + 1);
            } catch (Exception ex) {
                item.setSuccess(false);
                item.setMessage(ex.getMessage());
                result.setFailCount(result.getFailCount() + 1);
            }
            result.getItems().add(item);
        }
        return result;
    }
}
