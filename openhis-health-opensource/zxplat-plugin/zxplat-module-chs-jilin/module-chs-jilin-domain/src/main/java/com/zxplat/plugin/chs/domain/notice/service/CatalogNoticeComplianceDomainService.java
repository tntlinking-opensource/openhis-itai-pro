/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.alibaba.fastjson2.JSON;
import com.zxplat.plugin.chs.domain.catalog.entity.YbNationalCatalogItem;
import com.zxplat.plugin.chs.domain.catalog.repository.YbNationalCatalogItemRepository;
import com.zxplat.plugin.chs.domain.notice.command.RunComplianceCommand;
import com.zxplat.plugin.chs.domain.notice.entity.YbCatalogNoticeComplianceReport;
import com.zxplat.plugin.chs.domain.notice.entity.YbCatalogNoticeLine;
import com.zxplat.plugin.chs.domain.notice.entity.YbNationalCatalogNoticeOverlay;
import com.zxplat.plugin.chs.domain.notice.model.ComplianceIssueView;
import com.zxplat.plugin.chs.domain.notice.model.RunComplianceResult;
import com.zxplat.plugin.chs.domain.notice.model.HisMappedProduct;
import com.zxplat.plugin.chs.domain.notice.port.CatalogNoticeHisProductPort;
import com.zxplat.plugin.chs.domain.notice.repository.YbCatalogNoticeComplianceReportRepository;
import com.zxplat.plugin.chs.domain.notice.repository.YbCatalogNoticeLineRepository;
import com.zxplat.plugin.chs.domain.notice.repository.YbNationalCatalogNoticeOverlayRepository;
import com.zxplat.plugin.chs.domain.notice.support.NoticeTodoHisProductMatcher;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.framework.core.application.exception.BusinessException;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 合规校验写服务：生成/覆盖最新报告，并重算 OPEN 待办。
 * <p>聚合边界：写本聚合 compliance_report / todo；读本聚合 overlay；
 * 经 {@link CatalogNoticeHisProductPort} 读院内 lv；
 * 读 catalog 平台镜像 {@code YbNationalCatalogItem} 用于 C-STOP-LAG 对比
 * （跨聚合直读 Repository，待 Port 化前保留并在此标明口径）。</p>
 */
@Service
@RequiredArgsConstructor
public class CatalogNoticeComplianceDomainService {

    private static final String FLAG_STOP = "0";
    private static final String TODO_STOP = "STOP";
    private static final String TODO_PAY_CLASS = "PAY_CLASS";
    private static final String SEV_HIGH = "HIGH";
    private static final String SEV_WARN = "WARN";

    private final YbNationalCatalogNoticeOverlayRepository overlayRepository;
    private final YbCatalogNoticeComplianceReportRepository reportRepository;
    private final YbNationalCatalogItemRepository nationalCatalogItemRepository;
    private final CatalogNoticeHisProductPort hisProductPort;
    private final CatalogNoticeTodoDomainService todoDomainService;
    private final YbCatalogNoticeLineRepository lineRepository;

    /**
     * 跑一遍下载侧/全量合规，覆盖写入最新报告（W-05）。
     *
     * @param command 过滤条件；tenantId 必填
     * @return reportId / issueCount / ranAt
     */
    @Transactional
    public RunComplianceResult runCompliance(RunComplianceCommand command) {
        // 前置校验：无租户则无法落报告
        if (command == null || command.getTenantId() == null) {
            throw new BusinessException(ChsErrorCodes.NOTICE_COMPLIANCE_FAILED, "tenantId 不能为空");
        }
        Long tenantId = command.getTenantId();
        Long contractId = command.getContractId();
        String listType = trimToNull(command.getListType());
        LocalDate asOf = LocalDate.now();
        LocalDateTime ranAt = LocalDateTime.now();

        // 加载/组装：扫描 overlay 并收集下载侧问题
        List<YbNationalCatalogNoticeOverlay> overlays = overlayRepository.findAll(buildOverlaySpec(
            tenantId, contractId, listType));
        List<ComplianceIssueView> issues = new ArrayList<>();
        for (YbNationalCatalogNoticeOverlay overlay : overlays) {
            collectStopLag(overlay, asOf, issues);
            collectPayClass(tenantId, overlay, issues);
            collectPriceUnknown(overlay, issues);
        }

        // 持久化：覆盖写入最新报告（summary/issues 存库 JSON，出参 issues 由 QS 结构化）
        YbCatalogNoticeComplianceReport report = new YbCatalogNoticeComplianceReport();
        report.setTenantId(tenantId);
        report.setContractId(contractId);
        report.setListType(listType);
        report.setIssueCount(issues.size());
        report.setIssuesJson(JSON.toJSONString(issues));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("issueCount", issues.size());
        summary.put("overlayCount", overlays.size());
        summary.put("listType", listType);
        summary.put("contractId", contractId);
        report.setSummaryJson(JSON.toJSONString(summary));
        report.setRanAt(ranAt);
        report.setRanBy(command.getOperatorId());
        report.setIsDeleted(false);
        reportRepository.save(report);

        // 停用待办：仅「已应用 STOP 且本院有对码」落 OPEN；先清同 line 重复
        todoDomainService.closeDuplicateOpenStopTodos(tenantId);
        List<YbCatalogNoticeLine> stopLines = lineRepository.findAppliedStopLinesForTodos(tenantId);
        Set<Long> stopLineIds = syncStopTodosFromAppliedStopLines(tenantId, asOf, stopLines);
        int legacyClosed = todoDomainService.closeLegacyOpenStopTodosWithoutLine(tenantId);
        // orphan：无对码或不在本轮集合的 OPEN STOP 一律关闭
        todoDomainService.closeOrphanOpenStopTodos(tenantId, stopLineIds);
        long stopOpen = todoDomainService.countOpenStopTodos(tenantId);

        // 重算 OPEN 待办：支付类别（合规命中）
        for (ComplianceIssueView issue : issues) {
            if (CatalogNoticeComplianceGate.C_PAY_CLASS.equals(issue.getCode())) {
                todoDomainService.upsertOpenTodo(
                    tenantId,
                    TODO_PAY_CLASS,
                    issue.getHilistCode(),
                    issue.getProjectCode(),
                    issue.getMessage(),
                    asOf,
                    null,
                    null);
            }
        }

        RunComplianceResult result = new RunComplianceResult();
        result.setReportId(report.getId());
        result.setIssueCount(issues.size());
        result.setRanAt(ranAt);
        result.setAppliedStopLineCount(stopLines.size());
        result.setStopOpenCount(stopOpen);
        result.setLegacyStopTodosClosed(legacyClosed);
        return result;
    }

    /**
     * 将已应用 STOP 明细同步为催办：仅当目录/物价码命中院内已启用医保项时 upsert（BR-13）。
     *
     * @param tenantId 租户
     * @param asOf     缺省生效日
     * @param lines    已应用 STOP 明细
     * @return 本轮应保留 OPEN 的 line_id 集合（供 orphan 关闭）
     */
    private Set<Long> syncStopTodosFromAppliedStopLines(
            Long tenantId, LocalDate asOf, List<YbCatalogNoticeLine> lines) {
        Set<Long> lineIds = new HashSet<>();
        if (lines == null || lines.isEmpty()) {
            return lineIds;
        }
        // 院内目录建倒排一次，避免明细×院内项嵌套全扫
        List<HisMappedProduct> products = hisProductPort.listActiveInsuranceProducts();
        NoticeTodoHisProductMatcher.ProductMatchIndex index =
            NoticeTodoHisProductMatcher.buildIndex(products);
        for (YbCatalogNoticeLine line : lines) {
            if (line == null || line.getId() == null) {
                continue;
            }
            String hilist = trimToNull(line.getHilistCode());
            String project = trimToNull(line.getProjectCode());
            // 本院无对码：不落催办（历史脏 OPEN 由 orphan 关闭）
            List<HisMappedProduct> hits = index.match(hilist, project);
            if (hits == null || hits.isEmpty()) {
                continue;
            }
            lineIds.add(line.getId());
            String name = trimToNull(line.getHilistName());
            if (name == null) {
                if (hilist != null) {
                    name = hilist;
                } else {
                    name = project;
                }
            }
            LocalDate ref = line.getEndDate();
            if (ref == null) {
                ref = asOf;
            }
            todoDomainService.upsertOpenTodo(
                tenantId,
                TODO_STOP,
                hilist,
                project,
                name,
                ref,
                line.getDocId(),
                line.getId());
        }
        return lineIds;
    }

    private YbCatalogNoticeLine resolveNoticeLine(Long docId, String hilistCode) {
        if (docId == null || hilistCode == null || hilistCode.isBlank()) {
            return null;
        }
        return lineRepository
            .findFirstByDocIdAndHilistCodeAndIsDeletedFalseOrderByIdDesc(docId, hilistCode)
            .orElse(null);
    }

    private String resolveStopDisplayName(
            Long tenantId, Long contractId, String hilistCode, String fallback) {
        if (tenantId == null || hilistCode == null || hilistCode.isBlank()) {
            return fallback;
        }
        List<YbNationalCatalogItem> items = nationalCatalogItemRepository
            .findByTenantIdAndHilistCodeInAndIsDeletedFalse(tenantId, List.of(hilistCode));
        for (YbNationalCatalogItem item : items) {
            if (contractId != null && item.getContractId() != null
                && !contractId.equals(item.getContractId())) {
                continue;
            }
            String n = trimToNull(item.getHilistName());
            if (n != null) {
                return n;
            }
        }
        return fallback;
    }

    private void collectStopLag(
            YbNationalCatalogNoticeOverlay overlay,
            LocalDate asOf,
            List<ComplianceIssueView> issues) {
        // 未停用：不产停用类问题
        if (!FLAG_STOP.equals(trimToNull(overlay.getNoticeAvaliFlag()))) {
            return;
        }
        LocalDate end = overlay.getNoticeEndDate();
        // 停用日未到：尚未生效
        if (end != null && asOf.isBefore(end)) {
            return;
        }
        boolean stillAvailable = false;
        if (overlay.getListType() != null && overlay.getHilistCode() != null) {
            // B.6.4：跨聚合读 catalog 镜像 vali_flag，判定通知停用是否已落到平台侧
            stillAvailable = nationalCatalogItemRepository
                .findByContractIdAndListTypeAndHilistCodeAndTenantIdAndIsDeletedFalse(
                    overlay.getContractId(),
                    overlay.getListType(),
                    overlay.getHilistCode(),
                    overlay.getTenantId())
                .map(this::isPlatformAvailable)
                .orElse(false);
        }
        ComplianceIssueView issue = new ComplianceIssueView();
        // 镜像仍可用 → 滞后告警；已不可用 → 停用已生效
        if (stillAvailable) {
            issue.setCode(CatalogNoticeComplianceGate.C_STOP_LAG);
            issue.setMessage("通知已停用但平台镜像仍显示可用：" + overlay.getHilistCode());
        } else {
            issue.setCode(CatalogNoticeComplianceGate.C_STOP_ACTIVE);
            issue.setMessage("通知已停用并已生效：" + overlay.getHilistCode());
        }
        issue.setHilistCode(overlay.getHilistCode());
        issue.setSeverity(SEV_HIGH);
        issues.add(issue);
    }

    private void collectPayClass(
            Long tenantId,
            YbNationalCatalogNoticeOverlay overlay,
            List<ComplianceIssueView> issues) {
        String expected = readPatch(overlay.getNoticePatchJson(), "chrgitm_lv");
        if (expected == null) {
            return;
        }
        String actual = hisProductPort.findProductChrgitmLv(
            tenantId, overlay.getHilistCode(), null);
        if (actual == null || expected.equals(actual)) {
            return;
        }
        ComplianceIssueView issue = new ComplianceIssueView();
        issue.setCode(CatalogNoticeComplianceGate.C_PAY_CLASS);
        issue.setHilistCode(overlay.getHilistCode());
        issue.setMessage("甲乙类不一致：通知=" + expected + "，院内=" + actual);
        issue.setSeverity(SEV_HIGH);
        issues.add(issue);
    }

    private void collectPriceUnknown(
            YbNationalCatalogNoticeOverlay overlay,
            List<ComplianceIssueView> issues) {
        String limitRaw = readPatch(overlay.getNoticePatchJson(), "hilist_pric_uplmt_amt");
        if (limitRaw != null) {
            try {
                BigDecimal limit = new BigDecimal(limitRaw);
                // 有正限价则不产 UNKNOWN
                if (limit.compareTo(BigDecimal.ZERO) > 0) {
                    return;
                }
            } catch (NumberFormatException ignored) {
                // 限价无法解析：按无限价抽查标记
            }
        }
        ComplianceIssueView issue = new ComplianceIssueView();
        issue.setCode(CatalogNoticeComplianceGate.C_PRICE_UNKNOWN);
        issue.setHilistCode(overlay.getHilistCode());
        issue.setMessage("无限价，仅抽查标记：" + overlay.getHilistCode());
        issue.setSeverity(SEV_WARN);
        issues.add(issue);
    }

    private boolean isPlatformAvailable(YbNationalCatalogItem item) {
        if (item == null) {
            return false;
        }
        String flag = item.getValiFlag();
        return flag == null || "1".equals(flag.trim());
    }

    private Specification<YbNationalCatalogNoticeOverlay> buildOverlaySpec(
            Long tenantId, Long contractId, String listType) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            predicates.add(cb.isFalse(root.get("isDeleted")));
            if (contractId != null) {
                predicates.add(cb.equal(root.get("contractId"), contractId));
            }
            if (listType != null) {
                predicates.add(cb.equal(root.get("listType"), listType));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static String readPatch(String patchJson, String key) {
        if (patchJson == null || patchJson.isBlank()) {
            return null;
        }
        var obj = com.alibaba.fastjson2.JSON.parseObject(patchJson);
        if (obj == null) {
            return null;
        }
        String v = obj.getString(key);
        if (v == null || v.isBlank()) {
            return null;
        }
        return v.trim();
    }
}
