/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.report;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 工作量/报表科室筛选项归一（单选遗留 ↔ 多选列表）。
 *
 * <p>对齐费用明细 {@code resolveRequestingOrgIdsForFilter}：优先多选，空则回落单选；去重保序。</p>
 */
public final class WorkloadOrganizationIdSupport {

    private WorkloadOrganizationIdSupport() {
    }

    /**
     * 解析已选科室主键：优先 {@code organizationIds}，空则回落遗留单选 {@code organizationId}。
     *
     * @param organizationIds 多选；可空
     * @param organizationId  遗留单选；可空
     * @return 非 null 列表；空表示未选科室（总览/全院）
     */
    public static List<Long> resolveSelectedOrganizationIds(List<Long> organizationIds, Long organizationId) {
        LinkedHashSet<Long> out = new LinkedHashSet<>();
        if (organizationIds != null) {
            for (Long id : organizationIds) {
                // 跳过空元素，避免 IN 条件掺 null
                if (id != null) {
                    out.add(id);
                }
            }
        }
        // 多选未填时回落遗留单选，兼容旧客户端
        if (out.isEmpty() && organizationId != null) {
            out.add(organizationId);
        }
        return new ArrayList<>(out);
    }

    /**
     * 开立科室多选与遗留科室字段归一：优先 requesting*，否则 organization*。
     *
     * @param requestingOrgIds 开立科室多选
     * @param requestingOrgId  开立科室遗留单选
     * @param organizationIds  遗留科室多选
     * @param organizationId   遗留科室单选
     * @return 非 null 列表；空表示未选
     */
    public static List<Long> resolveRequestingOrOrganizationIds(
        List<Long> requestingOrgIds,
        Long requestingOrgId,
        List<Long> organizationIds,
        Long organizationId) {
        List<Long> fromRequesting = resolveSelectedOrganizationIds(requestingOrgIds, requestingOrgId);
        // 已有开立科室筛 → 不再读遗留 organization*
        if (!fromRequesting.isEmpty()) {
            return fromRequesting;
        }
        return resolveSelectedOrganizationIds(organizationIds, organizationId);
    }
}
