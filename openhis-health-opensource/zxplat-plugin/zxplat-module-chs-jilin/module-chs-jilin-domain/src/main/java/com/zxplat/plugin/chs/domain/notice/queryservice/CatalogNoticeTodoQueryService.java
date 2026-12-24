/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.queryservice;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.plugin.chs.domain.notice.entity.YbCatalogNoticeLine;
import com.zxplat.plugin.chs.domain.notice.entity.YbCatalogNoticeTodo;
import com.zxplat.plugin.chs.domain.notice.model.HisMappedProduct;
import com.zxplat.plugin.chs.domain.notice.model.NoticePageResult;
import com.zxplat.plugin.chs.domain.notice.model.NoticeTodoSummaryView;
import com.zxplat.plugin.chs.domain.notice.model.NoticeTodoView;
import com.zxplat.plugin.chs.domain.notice.model.PageNoticeTodoQuery;
import com.zxplat.plugin.chs.domain.notice.port.CatalogNoticeHisProductPort;
import com.zxplat.plugin.chs.domain.notice.repository.YbCatalogNoticeLineRepository;
import com.zxplat.plugin.chs.domain.notice.repository.YbCatalogNoticeTodoRepository;
import com.zxplat.plugin.chs.domain.notice.support.NoticeTodoHisProductMatcher;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 催办待办只读查询（R-04）。
 * <p>读本聚合 Repository；经 {@link CatalogNoticeHisProductPort} 回填院内对码项展示。</p>
 */
@Service
@RequiredArgsConstructor
public class CatalogNoticeTodoQueryService {

    private static final String STATUS_OPEN = "OPEN";
    private static final String TODO_STOP = "STOP";
    private static final String TODO_PAY_CLASS = "PAY_CLASS";

    private final YbCatalogNoticeTodoRepository todoRepository;
    private final YbCatalogNoticeLineRepository lineRepository;
    private final CatalogNoticeHisProductPort hisProductPort;

    /**
     * 首页 OPEN 待办汇总（STOP / PAY_CLASS 分计）。
     *
     * @param tenantId 租户；空则返回零计数
     * @return 汇总视图
     */
    public NoticeTodoSummaryView summarizeTodos(Long tenantId) {
        NoticeTodoSummaryView summary = new NoticeTodoSummaryView();
        if (tenantId == null) {
            return summary;
        }
        summary.setStopOpenCount(todoRepository.countByTenantIdAndTodoTypeAndStatusAndIsDeletedFalse(
            tenantId, TODO_STOP, STATUS_OPEN));
        summary.setPayClassOpenCount(todoRepository.countByTenantIdAndTodoTypeAndStatusAndIsDeletedFalse(
            tenantId, TODO_PAY_CLASS, STATUS_OPEN));
        return summary;
    }

    /**
     * 待办分页；status 空时默认 OPEN。
     *
     * @param query 分页与过滤；tenantId 必填
     * @return total + records
     */
    public NoticePageResult<NoticeTodoView> pageTodos(PageNoticeTodoQuery query) {
        if (query == null || query.getTenantId() == null) {
            return NoticePageResult.of(0L, List.of());
        }
        if (query.getStatus() == null || query.getStatus().isBlank()) {
            query.setStatus(STATUS_OPEN);
        }
        PageRequest pageable = PageRequest.of(
            query.springPageIndex(),
            query.boundedPageSize(),
            Sort.by(Sort.Direction.DESC, "effectiveDate", "id"));
        Page<YbCatalogNoticeTodo> page = todoRepository.findAll(buildSpec(query), pageable);
        List<YbCatalogNoticeTodo> content = page.getContent();
        Map<Long, YbCatalogNoticeLine> linesById = loadLinesById(content);
        List<NoticeTodoView> records = new ArrayList<>(content.size());
        for (YbCatalogNoticeTodo todo : content) {
            records.add(toEnrichedView(todo, linesById));
        }
        enrichHisProducts(records);
        return NoticePageResult.of(page.getTotalElements(), records);
    }

    /**
     * 租户下待办全部不重复生效日（与 R-04 同 status / todoType 口径）。
     */
    public List<LocalDate> listDistinctEffectiveDates(Long tenantId, String status, String todoType) {
        if (tenantId == null) {
            return List.of();
        }
        String st = status;
        if (st == null || st.isBlank()) {
            st = STATUS_OPEN;
        }
        return todoRepository.findDistinctEffectiveDates(tenantId, st);
    }

    /**
     * 当前筛选条件下，待办通过目录/项目码命中院内已启用医保项的去重数量。
     * <p>院内项先建倒排索引再扫待办，避免 OPEN 待办数万级时嵌套全表扫描拖垮 {@code pageNoticeTodos}。</p>
     *
     * @param query 与分页同口径的筛选；tenantId 空则 0
     * @return 去重后的院内项目数（table:id）
     */
    public long countDistinctMatchedHisProducts(PageNoticeTodoQuery query) {
        if (query == null || query.getTenantId() == null) {
            return 0L;
        }
        // 与 pageTodos 一致：未传 status 时只统计 OPEN
        if (query.getStatus() == null || query.getStatus().isBlank()) {
            query.setStatus(STATUS_OPEN);
        }
        List<YbCatalogNoticeTodo> todos = todoRepository.findAll(buildSpec(query));
        if (todos.isEmpty()) {
            return 0L;
        }
        List<HisMappedProduct> products = hisProductPort.listActiveInsuranceProducts();
        if (products == null || products.isEmpty()) {
            return 0L;
        }
        // 先索引院内 yb_no，再逐条待办 O(1) 命中
        NoticeTodoHisProductMatcher.ProductMatchIndex index =
            NoticeTodoHisProductMatcher.buildIndex(products);
        Set<String> keys = new HashSet<>();
        for (YbCatalogNoticeTodo todo : todos) {
            if (todo == null) {
                continue;
            }
            List<HisMappedProduct> hits = index.match(todo.getHilistCode(), todo.getProjectCode());
            for (HisMappedProduct hit : hits) {
                if (hit == null || hit.getProductId() == null) {
                    continue;
                }
                String table = "";
                if (hit.getProductTable() != null) {
                    table = hit.getProductTable();
                }
                keys.add(table + ":" + hit.getProductId());
            }
        }
        return keys.size();
    }

    private Map<Long, YbCatalogNoticeLine> loadLinesById(List<YbCatalogNoticeTodo> todos) {
        if (todos == null || todos.isEmpty()) {
            return Map.of();
        }
        Set<Long> ids = new HashSet<>();
        for (YbCatalogNoticeTodo todo : todos) {
            if (todo != null && todo.getLineId() != null) {
                ids.add(todo.getLineId());
            }
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, YbCatalogNoticeLine> byId = new HashMap<>();
        for (YbCatalogNoticeLine line : lineRepository.findAllById(ids)) {
            if (line != null && line.getId() != null && !Boolean.TRUE.equals(line.getIsDeleted())) {
                byId.put(line.getId(), line);
            }
        }
        return byId;
    }

    /**
     * 为当前页待办回填院内对码展示（busNo / 名称）；院内项只加载并建索引一次。
     *
     * @param records 分页视图；空则跳过
     */
    private void enrichHisProducts(List<NoticeTodoView> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        List<HisMappedProduct> products = hisProductPort.listActiveInsuranceProducts();
        if (products == null || products.isEmpty()) {
            return;
        }
        NoticeTodoHisProductMatcher.ProductMatchIndex index =
            NoticeTodoHisProductMatcher.buildIndex(products);
        for (NoticeTodoView view : records) {
            List<HisMappedProduct> hits = index.match(view.getHilistCode(), view.getProjectCode());
            if (hits.isEmpty()) {
                continue;
            }
            view.setHisBusNo(NoticeTodoHisProductMatcher.joinBusNos(hits));
            view.setHisProductName(NoticeTodoHisProductMatcher.joinNames(hits));
        }
    }

    private Specification<YbCatalogNoticeTodo> buildSpec(PageNoticeTodoQuery query) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), query.getTenantId()));
            predicates.add(cb.isFalse(root.get("isDeleted")));
            if (query.getStatus() != null && !query.getStatus().isBlank()) {
                predicates.add(cb.equal(root.get("status"), query.getStatus()));
            }
            if (query.getTodoType() != null && !query.getTodoType().isBlank()) {
                predicates.add(cb.equal(root.get("todoType"), query.getTodoType()));
            }
            if (query.getEffectiveDates() != null && !query.getEffectiveDates().isEmpty()) {
                predicates.add(root.get("effectiveDate").in(query.getEffectiveDates()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private NoticeTodoView toEnrichedView(
            YbCatalogNoticeTodo todo, Map<Long, YbCatalogNoticeLine> linesById) {
        NoticeTodoView view = new NoticeTodoView();
        view.setId(todo.getId());
        view.setTodoType(todo.getTodoType());
        view.setHilistCode(todo.getHilistCode());
        view.setProjectCode(todo.getProjectCode());
        view.setEffectiveDate(todo.getEffectiveDate());
        view.setDocId(todo.getDocId());
        view.setStatus(todo.getStatus());

        String storedName = trimToNull(todo.getProductName());
        boolean legacyHint = isLegacyStopHint(storedName);

        YbCatalogNoticeLine line = resolveLine(todo, linesById);
        String displayName = storedName;
        if (line != null) {
            String lineName = trimToNull(line.getHilistName());
            if (lineName != null) {
                displayName = lineName;
            }
            String lineProject = trimToNull(line.getProjectCode());
            if (lineProject != null) {
                view.setProjectCode(lineProject);
            }
        } else if (legacyHint) {
            displayName = trimToNull(todo.getHilistCode());
        }
        view.setProductName(displayName);

        if (TODO_STOP.equals(todo.getTodoType())) {
            view.setTodoHint(legacyHint ? storedName : buildStopTodoHint(todo.getEffectiveDate()));
        } else if (TODO_PAY_CLASS.equals(todo.getTodoType()) && storedName != null) {
            view.setTodoHint(storedName);
            if (legacyHint) {
                view.setProductName(trimToNull(todo.getHilistCode()));
            }
        }
        return view;
    }

    private YbCatalogNoticeLine resolveLine(
            YbCatalogNoticeTodo todo, Map<Long, YbCatalogNoticeLine> linesById) {
        if (todo.getLineId() != null) {
            YbCatalogNoticeLine cached = linesById != null ? linesById.get(todo.getLineId()) : null;
            if (cached != null) {
                return cached;
            }
            return lineRepository
                .findById(todo.getLineId())
                .filter(l -> !Boolean.TRUE.equals(l.getIsDeleted()))
                .orElse(null);
        }
        Long docId = todo.getDocId();
        String hilist = trimToNull(todo.getHilistCode());
        if (docId == null || hilist == null) {
            return null;
        }
        return lineRepository
            .findFirstByDocIdAndHilistCodeAndIsDeletedFalseOrderByIdDesc(docId, hilist)
            .orElse(null);
    }

    private static boolean isLegacyStopHint(String storedName) {
        if (storedName == null) {
            return false;
        }
        return storedName.startsWith("将于 ") || storedName.startsWith("局发");
    }

    private static String buildStopTodoHint(LocalDate effectiveDate) {
        LocalDate ref = effectiveDate != null ? effectiveDate : LocalDate.now();
        if (LocalDate.now().isBefore(ref)) {
            return "将于 " + ref + " 停用，请提前处理院内已对码项";
        }
        return "局发已停用，请处理院内已对码项";
    }
}