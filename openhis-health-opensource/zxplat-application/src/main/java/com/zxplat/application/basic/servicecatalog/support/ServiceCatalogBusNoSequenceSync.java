/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.servicecatalog.support;

import com.zxplat.domain.share.constants.AggregateTypeConstants;
import com.zxplat.domain.share.constants.BuiltInActivityDefinitionConstants;
import com.zxplat.framework.core.infrastructure.sequence.BusinessSequenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 诊疗目录导入/新建前对齐 {@code AD} 业务序号：避免库内已有 bus_no 大于 zxplat_sequence 时撞号。
 *
 * <p>独立事务提交，即使后续导入写段回滚，序号抬升仍保留（下一趟采番从已占用后缀之后继续）。</p>
 *
 * <p>MAX 排除产品写死内置 {@code AD99000001}–{@code AD99000003}（BR-ACTDEF-012），
 * 不封死整段 {@code 99xxxxxx}；若序号曾被这三项顶高则强制回落到排除后的 MAX。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ServiceCatalogBusNoSequenceSync {

    private final JdbcTemplate jdbcTemplate;
    private final BusinessSequenceService businessSequenceService;

    /**
     * 将当前租户 {@code AD} 序号对齐到排除写死内置项后的最大后缀。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void syncFromExistingDefinitions() {
        // Pre：拼写死内置 bus_no 的 NOT IN 列表，供 MAX 排除（仅三项，不封死 99 整段）
        String builtInNotInList = buildBuiltInBusNoSqlInList();
        Long maxSuffix =
            jdbcTemplate.query(
                "SELECT MAX(CAST(substring(bus_no FROM '[0-9]+$') AS BIGINT)) "
                    + "FROM wkf_activity_definition "
                    + "WHERE NOT is_deleted AND bus_no ~ '^AD[0-9]+$' "
                    + "AND bus_no NOT IN (" + builtInNotInList + ")",
                rs -> {
                    // 无行或 NULL 聚合时不抬升
                    if (!rs.next()) {
                        return null;
                    }
                    return rs.getObject(1, Long.class);
                });
        long targetMax = 0L;
        if (maxSuffix != null) {
            targetMax = maxSuffix;
        }
        // Cmd：高于排除后 MAX 则回落，否则仅抬升，避免日常新增继续从 AD99… 起号
        long after = businessSequenceService.reconcileToMax(
            AggregateTypeConstants.ACTIVITY_DEFINITION, targetMax);
        log.info(
            "诊疗目录导入对齐 AD 序号：排除内置后最大后缀={}, 对齐后 current_value={}",
            targetMax,
            after);
    }

    /**
     * 将 {@link BuiltInActivityDefinitionConstants#BUILT_IN_BUS_NOS} 拼成 SQL {@code IN} 字面量列表。
     *
     * <p>集合为产品常量，非用户输入，可安全嵌入 SQL。</p>
     *
     * @return 形如 {@code 'AD99000001','AD99000002','AD99000003'}
     */
    private String buildBuiltInBusNoSqlInList() {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (String busNo : BuiltInActivityDefinitionConstants.BUILT_IN_BUS_NOS) {
            // 首项不加逗号，其后各项前加逗号
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('\'').append(busNo).append('\'');
        }
        return sb.toString();
    }
}
