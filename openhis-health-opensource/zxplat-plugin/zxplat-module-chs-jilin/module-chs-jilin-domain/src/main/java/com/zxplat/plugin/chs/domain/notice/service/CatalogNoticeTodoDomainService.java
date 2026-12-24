/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.service;

import com.zxplat.plugin.chs.domain.notice.command.CloseNoticeTodoCommand;
import com.zxplat.plugin.chs.domain.notice.entity.YbCatalogNoticeTodo;
import com.zxplat.plugin.chs.domain.notice.model.CloseNoticeTodoResult;
import com.zxplat.plugin.chs.domain.notice.repository.YbCatalogNoticeTodoRepository;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 医保文件催办待办写服务（W-04 / 合规重算 upsert）。
 * <p>聚合边界：仅写本聚合 {@code yb_catalog_notice_todo}；关闭不解除运行时硬阻断（BR-06）。
 * STOP 待办按明细 {@code line_id} 至多一条 OPEN（BR-13）；重复 OPEN 在重算时关闭。</p>
 */
@Service
@RequiredArgsConstructor
public class CatalogNoticeTodoDomainService {

    private static final String STATUS_OPEN = "OPEN";
    private static final String STATUS_CLOSED = "CLOSED";
    private static final String TODO_STOP = "STOP";

    private final YbCatalogNoticeTodoRepository todoRepository;

    /**
     * 关闭 OPEN 待办；关闭不解除仍成立的硬阻断条件（BR-06）。
     *
     * @param command 关闭命令
     * @return todoId + status
     */
    @Transactional
    public CloseNoticeTodoResult closeTodo(CloseNoticeTodoCommand command) {
        // 前置校验：主键与关闭原因必填
        if (command == null || command.getTodoId() == null || command.getTenantId() == null) {
            throw new BusinessException(ChsErrorCodes.NOTICE_TODO_NOT_FOUND, "todoId 不能为空");
        }
        String reason = command.getCloseReason();
        if (reason == null || reason.isBlank()) {
            throw new BusinessException(ChsErrorCodes.NOTICE_PARAM_INVALID, "closeReason 不能为空");
        }
        // 加载聚合：租户内未删除待办
        YbCatalogNoticeTodo todo = todoRepository
            .findByIdAndTenantIdAndIsDeletedFalse(command.getTodoId(), command.getTenantId())
            .orElseThrow(() -> new BusinessException(
                ChsErrorCodes.NOTICE_TODO_NOT_FOUND,
                "待办不存在，todoId=" + command.getTodoId()));
        // 已关闭不可重复关
        if (STATUS_CLOSED.equals(todo.getStatus())) {
            throw new BusinessException(ChsErrorCodes.NOTICE_TODO_CLOSED, "待办已关闭");
        }
        // 持久化：标记 CLOSED 与审计字段
        todo.setStatus(STATUS_CLOSED);
        todo.setCloseReason(reason.trim());
        todo.setClosedBy(command.getOperatorId());
        todo.setClosedAt(LocalDateTime.now());
        todoRepository.save(todo);

        CloseNoticeTodoResult result = new CloseNoticeTodoResult();
        result.setTodoId(todo.getId());
        result.setStatus(STATUS_CLOSED);
        return result;
    }

    /**
     * 供合规报告重算 / 应用 STOP 时 upsert OPEN 待办。
     * <p>有 {@code line_id} 时：同明细仅保留 id 最小的一条 OPEN，其余自动关闭（BR-13）。</p>
     *
     * @param tenantId      租户
     * @param todoType      STOP / PAY_CLASS
     * @param hilistCode    目录码
     * @param projectCode   物价码
     * @param productName   展示名/说明
     * @param effectiveDate 生效日
     * @param docId         来源文件
     * @param lineId        来源明细；STOP 必填
     */
    @Transactional
    public void upsertOpenTodo(
            Long tenantId,
            String todoType,
            String hilistCode,
            String projectCode,
            String productName,
            java.time.LocalDate effectiveDate,
            Long docId,
            Long lineId) {
        if (tenantId == null || todoType == null || todoType.isBlank()) {
            return;
        }
        // 同 line 已有多条 OPEN：保留最早一条并关掉多余（历史并发脏数据）
        if (lineId != null) {
            List<YbCatalogNoticeTodo> sameLine = todoRepository
                .findByTenantIdAndTodoTypeAndLineIdAndStatusAndIsDeletedFalse(
                    tenantId, todoType, lineId, STATUS_OPEN);
            if (sameLine != null && !sameLine.isEmpty()) {
                sameLine.sort(Comparator.comparing(YbCatalogNoticeTodo::getId));
                YbCatalogNoticeTodo keep = sameLine.get(0);
                applyOpenFields(keep, hilistCode, projectCode, productName, effectiveDate, docId, lineId);
                todoRepository.save(keep);
                closeExtraOpenTodos(sameLine.subList(1, sameLine.size()), "重复 OPEN 待办自动关闭，保留最早一条");
                return;
            }
        }
        YbCatalogNoticeTodo existing = findExistingOpenTodo(
            tenantId, todoType, trimToNull(hilistCode), trimToNull(projectCode), docId, lineId);
        if (existing != null) {
            applyOpenFields(existing, hilistCode, projectCode, productName, effectiveDate, docId, lineId);
            todoRepository.save(existing);
            return;
        }
        YbCatalogNoticeTodo todo = new YbCatalogNoticeTodo();
        todo.setTenantId(tenantId);
        todo.setTodoType(todoType);
        todo.setHilistCode(hilistCode);
        todo.setProjectCode(projectCode);
        todo.setProductName(productName);
        todo.setEffectiveDate(effectiveDate);
        todo.setDocId(docId);
        todo.setLineId(lineId);
        todo.setStatus(STATUS_OPEN);
        todo.setIsDeleted(false);
        todoRepository.save(todo);
    }

    /**
     * 关闭同租户下「同一 line_id 多条 OPEN」的多余行（合规重算入口调用一次即可）。
     *
     * @param tenantId 租户；空则 0
     * @return 关闭条数
     */
    @Transactional
    public int closeDuplicateOpenStopTodos(Long tenantId) {
        if (tenantId == null) {
            return 0;
        }
        List<YbCatalogNoticeTodo> open = todoRepository.findByTenantIdAndTodoTypeAndStatusAndIsDeletedFalse(
            tenantId, TODO_STOP, STATUS_OPEN);
        if (open == null || open.isEmpty()) {
            return 0;
        }
        Map<Long, List<YbCatalogNoticeTodo>> byLine = new HashMap<>();
        for (YbCatalogNoticeTodo todo : open) {
            if (todo == null || todo.getLineId() == null) {
                continue;
            }
            byLine.computeIfAbsent(todo.getLineId(), key -> new ArrayList<>()).add(todo);
        }
        int closed = 0;
        LocalDateTime now = LocalDateTime.now();
        List<YbCatalogNoticeTodo> toSave = new ArrayList<>();
        for (List<YbCatalogNoticeTodo> group : byLine.values()) {
            if (group.size() <= 1) {
                continue;
            }
            group.sort(Comparator.comparing(YbCatalogNoticeTodo::getId));
            for (int i = 1; i < group.size(); i++) {
                YbCatalogNoticeTodo extra = group.get(i);
                extra.setStatus(STATUS_CLOSED);
                extra.setCloseReason("重复 OPEN 待办自动关闭，保留最早一条");
                extra.setClosedAt(now);
                toSave.add(extra);
                closed++;
            }
        }
        if (!toSave.isEmpty()) {
            todoRepository.saveAll(toSave);
        }
        return closed;
    }

    /**
     * 按回退键查找已有 OPEN（无 line 时用国家码 / 文件+物价码）。
     *
     * @param tenantId    租户
     * @param todoType    类型
     * @param hilistCode  目录码（可空）
     * @param projectCode 物价码（可空）
     * @param docId       文件（可空）
     * @param lineId      明细（可空）
     * @return 已有 OPEN；无则 null
     */
    private YbCatalogNoticeTodo findExistingOpenTodo(
            Long tenantId,
            String todoType,
            String hilistCode,
            String projectCode,
            Long docId,
            Long lineId) {
        if (lineId != null) {
            return todoRepository
                .findFirstByTenantIdAndTodoTypeAndLineIdAndStatusAndIsDeletedFalse(
                    tenantId, todoType, lineId, STATUS_OPEN)
                .orElse(null);
        }
        if (hilistCode != null) {
            return todoRepository
                .findFirstByTenantIdAndTodoTypeAndHilistCodeAndStatusAndIsDeletedFalse(
                    tenantId, todoType, hilistCode, STATUS_OPEN)
                .orElse(null);
        }
        if (projectCode != null && docId != null) {
            return todoRepository
                .findFirstByTenantIdAndTodoTypeAndDocIdAndProjectCodeAndStatusAndIsDeletedFalse(
                    tenantId, todoType, docId, projectCode, STATUS_OPEN)
                .orElse(null);
        }
        return null;
    }

    /**
     * 回填 OPEN 待办展示字段（upsert 更新路径）。
     *
     * @param todo          目标行
     * @param hilistCode    目录码
     * @param projectCode   物价码
     * @param productName   名称
     * @param effectiveDate 生效日
     * @param docId         文件
     * @param lineId        明细
     */
    private static void applyOpenFields(
            YbCatalogNoticeTodo todo,
            String hilistCode,
            String projectCode,
            String productName,
            java.time.LocalDate effectiveDate,
            Long docId,
            Long lineId) {
        if (hilistCode != null && !hilistCode.isBlank()) {
            todo.setHilistCode(hilistCode.trim());
        }
        if (projectCode != null && !projectCode.isBlank()) {
            todo.setProjectCode(projectCode.trim());
        }
        if (productName != null && !productName.isBlank()) {
            todo.setProductName(productName.trim());
        }
        todo.setEffectiveDate(effectiveDate);
        todo.setDocId(docId);
        todo.setLineId(lineId);
    }

    /**
     * 将多余 OPEN 标为 CLOSED。
     *
     * @param extras 待关闭列表
     * @param reason 关闭原因
     */
    private void closeExtraOpenTodos(List<YbCatalogNoticeTodo> extras, String reason) {
        if (extras == null || extras.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        for (YbCatalogNoticeTodo extra : extras) {
            extra.setStatus(STATUS_CLOSED);
            extra.setCloseReason(reason);
            extra.setClosedAt(now);
        }
        todoRepository.saveAll(extras);
    }

    /**
     * 关闭无明细绑定的历史合并停用待办（按行重算后执行一次）。
     *
     * @param tenantId 租户
     * @return 关闭条数
     */
    @Transactional
    public int closeLegacyOpenStopTodosWithoutLine(Long tenantId) {
        if (tenantId == null) {
            return 0;
        }
        List<YbCatalogNoticeTodo> legacy = todoRepository
            .findByTenantIdAndTodoTypeAndStatusAndLineIdIsNullAndIsDeletedFalse(
                tenantId, TODO_STOP, STATUS_OPEN);
        if (legacy.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now();
        for (YbCatalogNoticeTodo todo : legacy) {
            todo.setStatus(STATUS_CLOSED);
            todo.setCloseReason("按停用明细重算，原合并待办自动关闭");
            todo.setClosedAt(now);
        }
        todoRepository.saveAll(legacy);
        return legacy.size();
    }

    /**
     * 关闭 line_id 不在「应催办 STOP 明细」集合中的 OPEN 停用待办（orphan / 本院无对码）。
     *
     * @param tenantId           租户
     * @param activeStopLineIds 本轮应保留 OPEN 的明细 id
     * @return 关闭条数
     */
    @Transactional
    public int closeOrphanOpenStopTodos(Long tenantId, Set<Long> activeStopLineIds) {
        if (tenantId == null) {
            return 0;
        }
        List<YbCatalogNoticeTodo> open = todoRepository.findByTenantIdAndTodoTypeAndStatusAndIsDeletedFalse(
            tenantId, TODO_STOP, STATUS_OPEN);
        if (open.isEmpty()) {
            return 0;
        }
        Set<Long> active = activeStopLineIds;
        if (active == null) {
            active = Set.of();
        }
        LocalDateTime now = LocalDateTime.now();
        int closed = 0;
        for (YbCatalogNoticeTodo todo : open) {
            Long lineId = todo.getLineId();
            if (lineId == null) {
                continue;
            }
            // 不在本轮「院内有对码」集合 → 关闭（含历史全量 STOP 脏待办）
            if (!active.contains(lineId)) {
                todo.setStatus(STATUS_CLOSED);
                todo.setCloseReason("停用明细已移除、未再应用或本院无对码项，自动关闭");
                todo.setClosedAt(now);
                closed++;
            }
        }
        if (closed > 0) {
            todoRepository.saveAll(open);
        }
        return closed;
    }

    /**
     * @param tenantId 租户
     * @return OPEN 停用待办数
     */
    public long countOpenStopTodos(Long tenantId) {
        if (tenantId == null) {
            return 0L;
        }
        return todoRepository.countByTenantIdAndTodoTypeAndStatusAndIsDeletedFalse(
            tenantId, TODO_STOP, STATUS_OPEN);
    }
}
