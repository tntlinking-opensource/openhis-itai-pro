/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.einvoice.boss.application.internal.compensation;

import com.zxplat.plugin.einvoice.boss.application.compensation.request.ListPendingCompensationRequest;
import com.zxplat.plugin.einvoice.boss.application.compensation.response.BossPendingCompensationStats;
import com.zxplat.plugin.einvoice.boss.domain.document.entity.EinvBossDocument;
import com.zxplat.plugin.einvoice.boss.domain.document.repository.EinvBossDocumentRepository;
import com.zxplat.plugin.einvoice.boss.domain.enums.CompensationExceptionType;
import com.zxplat.plugin.einvoice.boss.domain.enums.IssueKind;
import com.zxplat.plugin.einvoice.boss.domain.enums.TaskStatus;
import com.zxplat.plugin.einvoice.boss.domain.issue.entity.EinvBossIssueTask;
import com.zxplat.plugin.einvoice.boss.domain.issue.loader.EinvoiceIssueSnapshotContextLoader;
import com.zxplat.plugin.einvoice.boss.domain.issue.repository.EinvBossIssueTaskRepository;
import com.zxplat.plugin.einvoice.boss.domain.issue.result.BossIssueSnapshot;
import com.zxplat.plugin.einvoice.boss.domain.reconcile.result.BossCompensationRow;
import com.zxplat.plugin.einvoice.boss.gateway.config.EinvoiceBossGatewayProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 待补偿列表/统计查询支撑（供 {@link com.zxplat.plugin.einvoice.boss.application.compensation.service.EinvoiceBossCompensationAppService} 使用）。
 *
 * <p>角标统计走 {@link #loadCompensationStats}（批量轻量事实）；工作台明细走 {@link #loadCompensationRows}
 *（逐张完整快照，仅进页时调用）。</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BossCompensationQuerySupport {

    private final EinvoiceIssueSnapshotContextLoader issueSnapshotContextLoader;
    private final EinvBossDocumentRepository documentRepository;
    private final EinvBossIssueTaskRepository taskRepository;
    private final EinvoiceBossGatewayProperties properties;

    /** 最近一次候选扫描是否因 scanLimit 截断（列表与统计共用）。 */
    private boolean lastScanTruncated;

    /**
     * 角标/铃铛轻量统计：批量候选 + 分类事实，禁止逐张 {@code loadForInvoice}。
     *
     * @return 待补偿分类计数与截断标记
     */
    public BossPendingCompensationStats loadCompensationStats() {
        LocalDateTime now = LocalDateTime.now();
        int staleMinutes = properties.getCompensation().getStaleMinutes();
        // Pre：与列表同源候选集合，保证角标与进页口径一致（同受 scanLimit 约束）
        Set<Long> invoiceIds = collectCandidateInvoiceIds(now.minusMinutes(staleMinutes));
        BossPendingCompensationStats stats = new BossPendingCompensationStats();
        stats.setScanTruncated(lastScanTruncated);
        // 无候选则直接返回零计数，避免空 in 查询
        if (invoiceIds.isEmpty()) {
            return stats;
        }

        Map<Long, EinvBossIssueTask> taskByInvoiceId = loadTaskMap(invoiceIds);
        Map<Long, BossIssueSnapshot> factByInvoiceId = new HashMap<>();
        for (BossIssueSnapshot fact : issueSnapshotContextLoader.loadClassifyFacts(invoiceIds)) {
            factByInvoiceId.put(fact.getInvoiceId(), fact);
        }

        long pendingCount = 0L;
        long lostCount = 0L;
        long amountCount = 0L;
        long failedCount = 0L;
        long staleCount = 0L;
        for (Long invoiceId : invoiceIds) {
            BossIssueSnapshot fact = factByInvoiceId.get(invoiceId);
            // 票据已不存在或软删：不计入角标，避免幽灵计数
            if (fact == null) {
                continue;
            }
            Optional<EinvBossIssueTask> task = Optional.ofNullable(taskByInvoiceId.get(invoiceId));
            Optional<CompensationExceptionType> type =
                    BossCompensationClassifier.classify(fact, task, staleMinutes, now);
            // 非待补偿（如 PENDING 未超时）跳过
            if (type.isEmpty()) {
                continue;
            }
            pendingCount++;
            CompensationExceptionType exceptionType = type.get();
            // 按分类累加，供铃铛文案与菜单角标拆分展示
            if (CompensationExceptionType.LOST.equals(exceptionType)) {
                lostCount++;
            } else if (CompensationExceptionType.AMOUNT.equals(exceptionType)) {
                amountCount++;
            } else if (CompensationExceptionType.FAILED.equals(exceptionType)) {
                failedCount++;
            } else if (CompensationExceptionType.STALE.equals(exceptionType)) {
                staleCount++;
            }
        }
        stats.setPendingCount(pendingCount);
        stats.setLostCount(lostCount);
        stats.setAmountCount(amountCount);
        stats.setFailedCount(failedCount);
        stats.setStaleCount(staleCount);
        return stats;
    }

    /**
     * 加载待补偿明细行（含筛选）；进补偿工作台时使用，允许完整 hydrate。
     *
     * @param filter 筛选条件；null 表示不过滤
     * @return 待补偿行（按等待分钟倒序）
     */
    public List<BossCompensationRow> loadCompensationRows(ListPendingCompensationRequest filter) {
        LocalDateTime now = LocalDateTime.now();
        int staleMinutes = properties.getCompensation().getStaleMinutes();
        Set<Long> invoiceIds = collectCandidateInvoiceIds(now.minusMinutes(staleMinutes));
        List<BossCompensationRow> rows = new ArrayList<>();
        for (Long invoiceId : invoiceIds) {
            try {
                BossIssueSnapshot snapshot = issueSnapshotContextLoader.loadForInvoice(invoiceId);
                Optional<EinvBossIssueTask> task = taskRepository.findByInvoiceIdAndIsDeletedFalse(invoiceId);
                Optional<CompensationExceptionType> type = BossCompensationClassifier.classify(
                        snapshot, task, staleMinutes, now);
                // 分类为空表示当前不必进补偿页
                if (type.isEmpty()) {
                    continue;
                }
                BossCompensationRow row = toRow(
                        snapshot,
                        task,
                        documentRepository.findFirstByInvoiceIdAndIsDeletedFalseOrderByIdAsc(invoiceId),
                        type.get(),
                        now);
                // 不满足筛选条件的行不进入表格
                if (!matchesFilter(row, filter)) {
                    continue;
                }
                rows.add(row);
            } catch (Exception ignored) {
                log.debug("Compensation row skipped, invoiceId={}", invoiceId);
            }
        }
        rows.sort(Comparator.comparingLong(BossCompensationRow::getWaitingMinutes).reversed());
        return rows;
    }

    /**
     * 最近一次候选扫描是否因上限截断。
     *
     * @return 截断标记
     */
    public boolean isLastScanTruncated() {
        return lastScanTruncated;
    }

    /**
     * 由明细行汇总待补偿统计（列表页摘要复用）。
     *
     * @param rows 待补偿行
     * @return 统计
     */
    public BossPendingCompensationStats toStats(List<BossCompensationRow> rows) {
        BossPendingCompensationStats stats = new BossPendingCompensationStats();
        stats.setPendingCount(rows.size());
        for (BossCompensationRow row : rows) {
            switch (CompensationExceptionType.valueOf(row.getExceptionType())) {
                case LOST -> stats.setLostCount(stats.getLostCount() + 1);
                case AMOUNT -> stats.setAmountCount(stats.getAmountCount() + 1);
                case FAILED -> stats.setFailedCount(stats.getFailedCount() + 1);
                case STALE -> stats.setStaleCount(stats.getStaleCount() + 1);
                default -> {
                }
            }
        }
        return stats;
    }

    /**
     * 汇总 orphan DRAFT、超时 DRAFT、FAILED/PENDING 任务的候选 invoiceId（受 scanLimit 约束）。
     *
     * @param staleThreshold 超时阈值（now - staleMinutes）
     * @return 去重后的候选集合；达上限时 {@link #lastScanTruncated}=true
     */
    private Set<Long> collectCandidateInvoiceIds(LocalDateTime staleThreshold) {
        int scanLimit = properties.getCompensation().getScanLimit();
        Set<Long> invoiceIds = new LinkedHashSet<>();
        invoiceIds.addAll(issueSnapshotContextLoader.findOrphanDraftInvoiceIds(scanLimit));
        invoiceIds.addAll(issueSnapshotContextLoader.findDraftInvoiceIdsBefore(staleThreshold, scanLimit));
        // FAILED/PENDING：分页翻找直到凑满 scanLimit，语义对齐旧版「遍历全表直到 Set 满」，但不一次装入全表
        appendTasksUntilScanLimit(invoiceIds, TaskStatus.FAILED.getCode(), scanLimit);
        appendTasksUntilScanLimit(invoiceIds, TaskStatus.PENDING.getCode(), scanLimit);
        lastScanTruncated = invoiceIds.size() >= scanLimit;
        return invoiceIds;
    }

    /**
     * 按状态分页追加任务对应的 invoiceId，直到候选集达到 scanLimit 或无更多页。
     *
     * @param invoiceIds 候选集合（就地追加）
     * @param status     任务状态 code
     * @param scanLimit  扫描上限
     */
    private void appendTasksUntilScanLimit(Set<Long> invoiceIds, String status, int scanLimit) {
        int pageSize = Math.max(scanLimit, 1);
        int pageNo = 0;
        while (invoiceIds.size() < scanLimit) {
            List<EinvBossIssueTask> page = taskRepository.findByStatusAndIsDeletedFalse(
                    status, PageRequest.of(pageNo, pageSize));
            // 无更多任务：结束该状态扫描
            if (page.isEmpty()) {
                return;
            }
            for (EinvBossIssueTask task : page) {
                // 已凑满上限：停止（与旧版 for+break 一致）
                if (invoiceIds.size() >= scanLimit) {
                    return;
                }
                invoiceIds.add(task.getInvoiceId());
            }
            // 末页不足 pageSize：没有下一页
            if (page.size() < pageSize) {
                return;
            }
            pageNo++;
        }
    }

    /**
     * 批量装载候选票据对应的活跃任务。
     *
     * @param invoiceIds 候选票据主键
     * @return invoiceId → 任务
     */
    private Map<Long, EinvBossIssueTask> loadTaskMap(Set<Long> invoiceIds) {
        Map<Long, EinvBossIssueTask> taskByInvoiceId = new HashMap<>();
        for (EinvBossIssueTask task : taskRepository.findByInvoiceIdInAndIsDeletedFalse(invoiceIds)) {
            taskByInvoiceId.put(task.getInvoiceId(), task);
        }
        return taskByInvoiceId;
    }

    /**
     * 按异常类型、业务线、关键词过滤补偿行。
     *
     * @param row    补偿行
     * @param filter 筛选条件；null 表示全部通过
     * @return true 表示保留
     */
    private boolean matchesFilter(BossCompensationRow row, ListPendingCompensationRequest filter) {
        if (filter == null) {
            return true;
        }
        // 异常类型不匹配则剔除
        if (StringUtils.hasText(filter.getExceptionType())
                && !filter.getExceptionType().equalsIgnoreCase(row.getExceptionType())) {
            return false;
        }
        // 业务线不匹配则剔除
        if (StringUtils.hasText(filter.getIssueKind())
                && !filter.getIssueKind().equalsIgnoreCase(row.getIssueKind())) {
            return false;
        }
        if (StringUtils.hasText(filter.getKeyword())) {
            String keyword = filter.getKeyword().trim().toLowerCase(Locale.ROOT);
            String patient = "";
            if (row.getPatientName() != null) {
                patient = row.getPatientName().toLowerCase(Locale.ROOT);
            }
            String encounter = "";
            if (row.getEncounterBusNo() != null) {
                encounter = row.getEncounterBusNo().toLowerCase(Locale.ROOT);
            }
            // 患者名与就诊号均不包含关键字则剔除
            if (!patient.contains(keyword) && !encounter.contains(keyword)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 快照 + 分类结果 → 补偿列表行（含可操作按钮标志）。
     *
     * @param snapshot 完整开票快照
     * @param task     活跃任务
     * @param document boss 单据
     * @param type     异常类型
     * @param now      当前时间
     * @return 列表行
     */
    private BossCompensationRow toRow(
            BossIssueSnapshot snapshot,
            Optional<EinvBossIssueTask> task,
            Optional<EinvBossDocument> document,
            CompensationExceptionType type,
            LocalDateTime now) {
        BossCompensationRow row = new BossCompensationRow();
        row.setInvoiceId(snapshot.getInvoiceId());
        row.setPaymentId(snapshot.getPaymentId());
        document.ifPresent(doc -> row.setDocumentId(doc.getId()));
        row.setPatientName(snapshot.getPatientName());
        row.setEncounterBusNo(snapshot.getEncounterBusNo());
        row.setIssueKind(resolveIssueKind(snapshot));
        row.setIssueKindLabel(resolveIssueKindLabel(row.getIssueKind()));
        row.setTotalAmt(snapshot.getTotalAmt());
        row.setPaymentAmt(snapshot.getPaymentAmt());
        row.setBusNo(snapshot.getBusNo());
        row.setExceptionType(type.getCode());
        row.setExceptionTypeLabel(resolveExceptionLabel(type));
        row.setWaitingMinutes(BossCompensationClassifier.waitingMinutes(snapshot, now));
        task.ifPresent(active -> {
            row.setTaskStatus(active.getStatus());
            row.setLastErrorCode(active.getLastErrorCode());
            row.setLastErrorMsg(active.getLastErrorMsg());
        });
        fillActions(row, type, snapshot, document);
        return row;
    }

    /**
     * 按异常类型设置前端可执行动作（重新入队/立即开/查票/调额）。
     *
     * @param row      列表行
     * @param type     异常类型
     * @param snapshot 快照
     * @param document 单据
     */
    private void fillActions(
            BossCompensationRow row,
            CompensationExceptionType type,
            BossIssueSnapshot snapshot,
            Optional<EinvBossDocument> document) {
        switch (type) {
            case LOST -> {
                row.setCanRequeue(true);
                row.setCanRecoverByBusNo(true);
            }
            case AMOUNT -> {
                // 金额不符且仍可调额时开放调额入口
                if (isAdjustable(snapshot, document)) {
                    row.setCanAdjustAmount(true);
                }
                row.setCanIssueNow(true);
                row.setCanRequeue(true);
            }
            case FAILED -> {
                row.setCanIssueNow(true);
                row.setCanRequeue(true);
                row.setCanRecoverByBusNo(true);
            }
            case STALE -> {
                row.setCanRecoverByBusNo(true);
                row.setCanRequeue(true);
            }
            default -> {
            }
        }
    }

    /**
     * 与单据调额门控一致：仅草稿（未成功开出）允许调额。
     *
     * @param snapshot 快照
     * @param document 单据
     * @return true 允许调额
     */
    private boolean isAdjustable(BossIssueSnapshot snapshot, Optional<EinvBossDocument> document) {
        // 通用票：已成功开出博思票号则禁止调额
        if (document.isPresent() && IssueKind.COM.getCode().equals(document.get().getIssueKind())) {
            return !StringUtils.hasText(document.get().getBossBillNo());
        }
        return "DRAFT".equals(snapshot.getInvoiceStatus());
    }

    /**
     * 由 health invoiceTypeCode 推断 REG/AMB/IMP。
     *
     * @param snapshot 快照
     * @return 业务线 code
     */
    private String resolveIssueKind(BossIssueSnapshot snapshot) {
        String typeCode = snapshot.getInvoiceTypeCode();
        // 住院类型码
        if (typeCode != null && typeCode.toUpperCase(Locale.ROOT).contains("INPATIENT")) {
            return IssueKind.IMP.getCode();
        }
        // 挂号类型码
        if (typeCode != null && typeCode.toUpperCase(Locale.ROOT).contains("REG")) {
            return IssueKind.REG.getCode();
        }
        return IssueKind.AMB.getCode();
    }

    /**
     * 业务线 code → 列表展示文案。
     *
     * @param issueKind 业务线 code
     * @return 中文标签
     */
    private String resolveIssueKindLabel(String issueKind) {
        if (IssueKind.REG.getCode().equals(issueKind)) {
            return "挂号";
        }
        if (IssueKind.IMP.getCode().equals(issueKind)) {
            return "住院";
        }
        if (IssueKind.COM.getCode().equals(issueKind)) {
            return "通用票";
        }
        return "门诊";
    }

    /**
     * 异常类型枚举 → 列表展示文案。
     *
     * @param type 异常类型
     * @return 中文标签
     */
    private String resolveExceptionLabel(CompensationExceptionType type) {
        return switch (type) {
            case LOST -> "事件丢失";
            case AMOUNT -> "金额待调整";
            case FAILED -> "开票失败";
            case STALE -> "超时待查";
        };
    }
}
