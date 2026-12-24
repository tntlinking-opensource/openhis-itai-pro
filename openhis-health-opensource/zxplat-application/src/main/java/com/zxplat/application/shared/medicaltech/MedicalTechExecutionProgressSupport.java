/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.medicaltech;

import com.zxplat.application.shared.advice.ServiceAdviceDraftCommandHelper;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.share.enums.OrganizationClassification;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.EventStatus;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureRecordQueryModel;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 医技执行进度只读装配（与医技工作站 / 出院门禁 / 医生站 BR-IP-ORD-038 同 TECH 轴）。
 *
 * <p>仅对执行科室 {@code class_enum=TECH} 的诊疗请求回填计划/完成/取消次数；
 * 计 {@code Procedure.org_id} 落在 SR 执行科共看可见轴内的 COMPLETED / 取消态。</p>
 */
@Component
@RequiredArgsConstructor
public class MedicalTechExecutionProgressSupport {

    /** 组织只读：判定执行科是否 TECH。 */
    private final OrganizationQueryService organizationQueryService;

    /** 执行记录只读：按请求锚点批量装载。 */
    private final ProcedureQueryService procedureQueryService;

    /** 执行科室共看组：CT/DR 等可见轴。 */
    private final MedicalTechSharedExecutingOrgSupport medicalTechSharedExecutingOrgSupport;

    /**
     * 医技净执行进度（计划 / 完成 / 取消）。
     *
     * @param planned   计划次数（同医技站 plannedExecutionCount）
     * @param completed COMPLETED 次数（共看可见轴）
     * @param cancelled 取消态次数（共看可见轴）
     */
    public record Progress(int planned, int completed, int cancelled) {
    }

    /**
     * 按诊疗请求主键批量解析医技进度。
     *
     * @param encounterIds   就诊主键集合（Procedure 按就诊批量装载）
     * @param serviceDetails 本批诊疗明细（须含 orgId；非 TECH 不入结果）
     * @return requestId → 进度；无 TECH 行时为空 Map
     */
    public Map<Long, Progress> mapProgressByServiceRequestId(
        Collection<Long> encounterIds,
        Collection<ServiceRequestListModel> serviceDetails) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            return Collections.emptyMap();
        }
        if (serviceDetails == null || serviceDetails.isEmpty()) {
            return Collections.emptyMap();
        }
        // Pre：收集执行科室，批量判定 TECH
        Set<Long> candidateOrgIds = new HashSet<>();
        for (ServiceRequestListModel detail : serviceDetails) {
            if (detail != null && detail.getOrgId() != null) {
                candidateOrgIds.add(detail.getOrgId());
            }
        }
        if (candidateOrgIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Organization> orgById = organizationQueryService.mapByIds(candidateOrgIds);
        Set<Long> techOrgIds = new HashSet<>();
        for (Map.Entry<Long, Organization> entry : orgById.entrySet()) {
            Organization org = entry.getValue();
            // 业务：仅 class=TECH 的执行科参与医技进度展示
            if (org != null && org.getClassEnum() == OrganizationClassification.TECH) {
                techOrgIds.add(entry.getKey());
            }
        }
        if (techOrgIds.isEmpty()) {
            return Collections.emptyMap();
        }
        // Pre：按 SR 执行科缓存共看可见轴
        Map<Long, Set<Long>> acceptedTechOrgsBySrOrgId = new HashMap<>();
        for (Long techOrgId : techOrgIds) {
            acceptedTechOrgsBySrOrgId.put(
                techOrgId,
                this.medicalTechSharedExecutingOrgSupport.resolveVisibleExecutingOrgIds(techOrgId));
        }
        LinkedHashSet<Long> distinctEncounterIds = new LinkedHashSet<>();
        for (Long encounterId : encounterIds) {
            if (encounterId != null) {
                distinctEncounterIds.add(encounterId);
            }
        }
        if (distinctEncounterIds.isEmpty()) {
            return Collections.emptyMap();
        }
        // Pre：本批就诊 Procedure 按请求锚点一次装载，禁止逐行 N+1
        Map<String, List<ProcedureRecordQueryModel>> proceduresByAnchor =
            procedureQueryService.mapProcedureRecordsByRequestAnchorForEncounters(
                List.copyOf(distinctEncounterIds));
        char separator = GeneralSharedConstants.PRODUCT_DEFINITION_COMPOSITE_KEY_SEPARATOR;
        String serviceTable = TableNameConstants.WKF_SERVICE_REQUEST;
        Map<Long, Progress> result = new HashMap<>();
        for (ServiceRequestListModel detail : serviceDetails) {
            if (detail == null || detail.getId() == null || detail.getOrgId() == null) {
                continue;
            }
            Long techOrgId = detail.getOrgId();
            // 非 TECH 执行科：不入结果
            if (!techOrgIds.contains(techOrgId)) {
                continue;
            }
            Set<Long> acceptedTechOrgIds = acceptedTechOrgsBySrOrgId.get(techOrgId);
            if (acceptedTechOrgIds == null) {
                acceptedTechOrgIds = Set.of(techOrgId);
            }
            int planned = ServiceAdviceDraftCommandHelper.resolvePlannedServicePerformCount(detail);
            String anchor = serviceTable + separator + detail.getId();
            List<ProcedureRecordQueryModel> procedures = proceduresByAnchor.get(anchor);
            int completed = 0;
            int cancelled = 0;
            if (procedures != null) {
                for (ProcedureRecordQueryModel procedure : procedures) {
                    if (procedure == null) {
                        continue;
                    }
                    // 共看可见 TECH 轴（与医技站 / 出院 hasNetCompleted 同口径）
                    if (!acceptedTechOrgIds.contains(procedure.getOrgId())) {
                        continue;
                    }
                    if (EventStatus.COMPLETED.getCode().equals(procedure.getStatusEnum())) {
                        completed++;
                    }
                    if (EventStatus.isCancelExecutionStatusCode(procedure.getStatusEnum())) {
                        cancelled++;
                    }
                }
            }
            result.put(detail.getId(), new Progress(planned, completed, cancelled));
        }
        return result;
    }
}
