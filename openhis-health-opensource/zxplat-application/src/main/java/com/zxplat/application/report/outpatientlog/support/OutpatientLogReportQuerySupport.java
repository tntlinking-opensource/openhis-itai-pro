/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.outpatientlog.support;

import com.zxplat.domain.administration.encounter.queries.OutpatientLogReportPageQuery;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.share.enums.EncounterClass;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 门诊日志报表 scope 预解析（AS-RPT-016；接诊医生 → {@code resolvedEncounterIds}）。
 *
 * <p>跨聚合只读；医生筛复用
 * {@link EncounterQueryService#filterEncounterIdsByActiveAdmitterDoctor}
 * 与挂号明细同 coalesce 业务日窗候选。</p>
 */
@Component
@RequiredArgsConstructor
public class OutpatientLogReportQuerySupport {

    /** 就诊读侧（AMB 候选 / 医生筛）。 */
    private final EncounterQueryService encounterQueryService;

    /** 门诊挂号科室全量（未选科室时医生候选 scope）。 */
    private final OrganizationQueryService organizationQueryService;

    /**
     * 将日期窗与科室写入 Query，并按接诊医生预写 {@code resolvedEncounterIds}。
     *
     * @param query          领域筛选（非空）
     * @param dateFrom       业务日起
     * @param dateTo         业务日止
     * @param organizationId 挂号科室；可空
     * @param practitionerId 接诊医生（活动 ADMITTER）；可空
     */
    public void prepareQueryScopes(
        OutpatientLogReportPageQuery query,
        LocalDate dateFrom,
        LocalDate dateTo,
        Long organizationId,
        Long practitionerId) {
        // Pre：业务日闭区间 → 时刻窗（与 Encounter coalesce 时间轴对齐）
        LocalDateTime businessTimeFrom = dateFrom.atStartOfDay();
        LocalDateTime businessTimeTo = dateTo.atTime(LocalTime.MAX);
        query.setBusinessTimeFrom(businessTimeFrom);
        query.setBusinessTimeTo(businessTimeTo);
        query.setOrganizationId(organizationId);

        // Pre：接诊医生筛；候选为科室（或全院门诊科）AMB 业务日窗，再滤活动 ADMITTER
        if (practitionerId != null) {
            List<Long> candidates = this.listAmbEncounterCandidates(
                organizationId, businessTimeFrom, businessTimeTo);
            Set<Long> doctorMatched = this.encounterQueryService.filterEncounterIdsByActiveAdmitterDoctor(
                candidates, practitionerId);
            query.setResolvedEncounterIds(new ArrayList<>(new LinkedHashSet<>(doctorMatched)));
        }
    }

    /**
     * 医生筛候选：指定科室或门诊挂号科室全量下的 AMB 就诊主键（叠 coalesce 业务日窗）。
     *
     * @param organizationId   科室；空则全量门诊挂号科
     * @param businessTimeFrom 业务窗起（含）
     * @param businessTimeTo   业务窗止（含）
     * @return 候选就诊主键
     */
    private List<Long> listAmbEncounterCandidates(
        Long organizationId,
        LocalDateTime businessTimeFrom,
        LocalDateTime businessTimeTo) {
        List<Long> organizationIds = new ArrayList<>();
        // 已选科室：单科候选
        if (organizationId != null) {
            organizationIds.add(organizationId);
        } else {
            // 未选科室：门诊挂号科全量（与 IF-01 下拉同源）
            List<Organization> organizations =
                this.organizationQueryService.listOrganizationsForOutpatientRegistration();
            if (organizations != null) {
                for (Organization organization : organizations) {
                    if (organization != null && organization.getId() != null) {
                        organizationIds.add(organization.getId());
                    }
                }
            }
        }
        // 无科室候选时返回空列表，后续医生筛结果亦为空（拒查）
        if (organizationIds.isEmpty()) {
            return List.of();
        }
        return this.encounterQueryService.listEncounterIdsForRegistrationBusinessWindow(
            EncounterClass.AMB.getCode(),
            organizationIds,
            businessTimeFrom,
            businessTimeTo,
            null);
    }
}
