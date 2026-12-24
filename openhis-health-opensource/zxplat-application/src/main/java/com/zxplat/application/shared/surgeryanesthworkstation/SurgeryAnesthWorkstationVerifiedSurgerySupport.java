/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.surgeryanesthworkstation;

import com.zxplat.application.shared.nursestation.InpatientNurseStationSurgeryApplyScopeSupport;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.utils.IdInQueryChunkSupport;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 「巡回护士已校对手术」可见性（麻醉站 / 普通护士站只读）。
 *
 * <p><b>职能分轨</b>：手术本体由<strong>巡回护士</strong>在手术工作站校对并执行；
 * 普通护士站仅在校对后<strong>只读看见</strong>手术本体，负责执行术前嘱托及手术相关嘱托；
 * 麻醉工作站校对后<strong>只读看见</strong>手术本体，自行开立麻醉。</p>
 *
 * <p>认手术本体（类目 24 / PD / 52+{@code entrust_type=SURGERY}），状态须为
 * {@link RequestStatus#VERIFIED} 或 {@link RequestStatus#COMPLETED}。
 * {@code ACTIVE}（医生已签、巡回未校）不进麻醉站/护士站手术只读视图。</p>
 */
@Component
@RequiredArgsConstructor
public class SurgeryAnesthWorkstationVerifiedSurgerySupport {

    /** 诊疗申请只读。 */
    private final ServiceRequestQueryService serviceRequestQueryService;

    /** 手术范围谓词（与护士站手术开关同源）。 */
    private final InpatientNurseStationSurgeryApplyScopeSupport surgeryApplyScopeSupport;

    /**
     * 在候选就诊中收窄「至少一条巡回已校对手术」的就诊主键。
     *
     * @param candidateEncounterIds 手麻科室下候选就诊
     * @return 命中就诊主键（保序）；候选空则空列表
     */
    public List<Long> filterEncounterIdsHavingVerifiedSurgery(Collection<Long> candidateEncounterIds) {
        if (candidateEncounterIds == null || candidateEncounterIds.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> candidates = new LinkedHashSet<>();
        for (Long encounterId : candidateEncounterIds) {
            if (encounterId != null) {
                candidates.add(encounterId);
            }
        }
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<String> postAuditStatuses = List.of(
            RequestStatus.VERIFIED.getCode(),
            RequestStatus.COMPLETED.getCode());
        // 分块批量拉已校/已完成 SR，避免一次 IN 过大
        List<ServiceRequest> rows = IdInQueryChunkSupport.loadByIdInChunks(
            candidates,
            chunkIds -> this.serviceRequestQueryService.listByEncounterIdsAndStatusEnumIn(
                chunkIds, postAuditStatuses));
        LinkedHashSet<Long> hitEncounterIds = new LinkedHashSet<>();
        if (rows != null) {
            for (ServiceRequest row : rows) {
                if (row == null || row.getEncounterId() == null) {
                    continue;
                }
                // 已在命中集则跳过，减少重复 matches 开销
                if (hitEncounterIds.contains(row.getEncounterId())) {
                    continue;
                }
                // 仅手术本体；术前嘱托不单独开「有已校手术」门槛
                if (this.surgeryApplyScopeSupport.matchesSurgeryApply(row)) {
                    hitEncounterIds.add(row.getEncounterId());
                }
            }
        }
        // 保候选序输出
        List<Long> ordered = new ArrayList<>();
        for (Long encounterId : candidates) {
            if (hitEncounterIds.contains(encounterId)) {
                ordered.add(encounterId);
            }
        }
        return ordered;
    }

    /**
     * 单就诊是否存在巡回已校对手术（麻醉站/护士站只读 Gate）。
     *
     * @param encounterId 就诊主键
     * @return 有已校手术时 true
     */
    public boolean hasVerifiedSurgery(Long encounterId) {
        if (encounterId == null) {
            return false;
        }
        List<Long> hit = this.filterEncounterIdsHavingVerifiedSurgery(Set.of(encounterId));
        return !hit.isEmpty();
    }
}
