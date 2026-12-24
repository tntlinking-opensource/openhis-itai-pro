/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.summarydispense.support;

import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 汇总领药单「申领科室」<strong>历史回落</strong>解析（病区主挂靠科室）。
 *
 * <p>主口径（BR-IP-SUM-020）已改为单据 {@code consumingOrganizationId}（点汇总/发送登录科室）；
 * 本组件仅在历史单未记登录科室时，按发放行就诊所属<strong>病区</strong>主挂靠科室回落展示名。</p>
 *
 * <p>加载必须走 {@link EncounterContextReader#listInpatientContextsByEncounterIdsOrdered}，
 * <strong>禁止</strong>走带会话组织/管辖病区收窄的 {@code listInpatientEncounterContexts}，
 * 否则药房打印或跨管辖场景会得到空上下文，申领科室无法回显。</p>
 */
@Component
@RequiredArgsConstructor
public class MedicationSummaryApplicantDepartmentResolver {

    /** 住院就诊上下文（按主键直查，含病区 / 当前科室）。 */
    private final EncounterContextReader encounterContextReader;
    /** 病区位置实体（主挂靠科室）。 */
    private final LocationQueryService locationQueryService;
    /** 科室名称批量解析。 */
    private final OrganizationQueryService organizationQueryService;

    /**
     * 按汇总单内就诊集合解析申领科室展示名。
     *
     * @param encounterIds 发放行上的就诊主键；空则返回空串
     * @return 申领科室名；无法解析时为空串（打印模板留空）
     */
    public String resolveByEncounterIds(Collection<Long> encounterIds) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            return "";
        }
        Map<String, Collection<Long>> single = new HashMap<>();
        single.put("_", encounterIds);
        Map<String, String> resolved = this.resolveNamesByEncounterIdGroups(single);
        String name = resolved.get("_");
        if (name == null) {
            return "";
        }
        return name;
    }

    /**
     * 按「键 → 就诊集合」批量解析申领科室（列表页一次加载上下文，避免逐单 N+1）。
     *
     * @param encounterIdsByKey 键（如汇总单号）→ 该键下就诊主键；空键/空集合跳过
     * @return 键 → 申领科室展示名；无法解析的键不入表或值为空串
     */
    public Map<String, String> resolveNamesByEncounterIdGroups(
        Map<String, ? extends Collection<Long>> encounterIdsByKey) {
        Map<String, String> result = new HashMap<>();
        if (encounterIdsByKey == null || encounterIdsByKey.isEmpty()) {
            return result;
        }
        LinkedHashSet<Long> allEncounterIds = new LinkedHashSet<>();
        Map<String, LinkedHashSet<Long>> normalizedGroups = new HashMap<>();
        for (Map.Entry<String, ? extends Collection<Long>> entry : encounterIdsByKey.entrySet()) {
            if (entry == null || StringUtils.isEmpty(entry.getKey())) {
                continue;
            }
            LinkedHashSet<Long> groupIds = new LinkedHashSet<>();
            Collection<Long> source = entry.getValue();
            if (source != null) {
                for (Long encounterId : source) {
                    if (encounterId != null) {
                        groupIds.add(encounterId);
                        allEncounterIds.add(encounterId);
                    }
                }
            }
            normalizedGroups.put(entry.getKey(), groupIds);
        }
        if (normalizedGroups.isEmpty()) {
            return result;
        }
        Map<Long, InpatientEncounterContextQueryModel> contextByEncounterId = new HashMap<>();
        if (!allEncounterIds.isEmpty()) {
            // 全页就诊一次直查，再按组切片解析科室名
            List<InpatientEncounterContextQueryModel> contexts =
                encounterContextReader.listInpatientContextsByEncounterIdsOrdered(
                    new ArrayList<>(allEncounterIds));
            if (contexts != null) {
                for (InpatientEncounterContextQueryModel context : contexts) {
                    if (context == null || context.getEncounterId() == null) {
                        continue;
                    }
                    contextByEncounterId.put(context.getEncounterId(), context);
                }
            }
        }
        LinkedHashSet<Long> allWardIds = new LinkedHashSet<>();
        for (InpatientEncounterContextQueryModel context : contextByEncounterId.values()) {
            if (context != null && context.getWardId() != null) {
                allWardIds.add(context.getWardId());
            }
        }
        Map<Long, Location> wardById = Map.of();
        Map<Long, String> organizationNameById = Map.of();
        if (!allWardIds.isEmpty()) {
            wardById = locationQueryService.loadLocationEntityMapByIds(allWardIds);
            LinkedHashSet<Long> organizationIds = new LinkedHashSet<>();
            for (Long wardId : allWardIds) {
                Location ward = wardById.get(wardId);
                if (ward == null || ward.getOrganizationId() == null) {
                    continue;
                }
                organizationIds.add(ward.getOrganizationId());
            }
            if (!organizationIds.isEmpty()) {
                organizationNameById = organizationQueryService.mapNamesByIds(organizationIds);
            }
        }
        for (Map.Entry<String, LinkedHashSet<Long>> entry : normalizedGroups.entrySet()) {
            result.put(
                entry.getKey(),
                this.buildDepartmentNameForEncounterIds(
                    entry.getValue(), contextByEncounterId, wardById, organizationNameById));
        }
        return result;
    }

    /**
     * 由已加载的就诊上下文与病区/科室索引拼装单组申领科室名。
     *
     * @param encounterIds           本组就诊主键
     * @param contextByEncounterId   就诊上下文索引
     * @param wardById               病区实体索引
     * @param organizationNameById   科室名索引
     * @return 申领科室展示名；无法解析时为空串
     */
    private String buildDepartmentNameForEncounterIds(
        Collection<Long> encounterIds,
        Map<Long, InpatientEncounterContextQueryModel> contextByEncounterId,
        Map<Long, Location> wardById,
        Map<Long, String> organizationNameById) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            return "";
        }
        LinkedHashSet<Long> wardIds = new LinkedHashSet<>();
        LinkedHashSet<String> fallbackOrgNames = new LinkedHashSet<>();
        for (Long encounterId : encounterIds) {
            InpatientEncounterContextQueryModel context = contextByEncounterId.get(encounterId);
            if (context == null) {
                continue;
            }
            if (context.getWardId() != null) {
                wardIds.add(context.getWardId());
            }
            if (StringUtils.isNotEmpty(context.getOrganizationName())) {
                fallbackOrgNames.add(context.getOrganizationName().trim());
            }
        }
        LinkedHashSet<String> departmentNames = new LinkedHashSet<>();
        for (Long wardId : wardIds) {
            Location ward = wardById.get(wardId);
            if (ward == null || ward.getOrganizationId() == null) {
                continue;
            }
            String name = organizationNameById.get(ward.getOrganizationId());
            if (StringUtils.isNotEmpty(name)) {
                departmentNames.add(name.trim());
            }
        }
        if (departmentNames.isEmpty()) {
            departmentNames.addAll(fallbackOrgNames);
        }
        if (departmentNames.isEmpty()) {
            return "";
        }
        return String.join("、", departmentNames);
    }
}
