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
 * 手术工作站患者门槛：就诊存在手术本体（医生已签即可，含待巡回校对）。
 *
 * <p>状态含 {@link RequestStatus#ACTIVE}（待巡回校对）、{@link RequestStatus#VERIFIED}、
 * {@link RequestStatus#COMPLETED}。与麻醉站/护士站只读门槛（须已校）分轨。</p>
 */
@Component
@RequiredArgsConstructor
public class SurgeryWorkstationPendingSurgerySupport {

    /** 诊疗申请只读。 */
    private final ServiceRequestQueryService serviceRequestQueryService;

    /** 手术范围谓词。 */
    private final InpatientNurseStationSurgeryApplyScopeSupport surgeryApplyScopeSupport;

    /**
     * 收窄「至少一条手术本体（已签及之后）」的就诊主键。
     *
     * @param candidateEncounterIds 手麻科室候选就诊
     * @return 命中就诊主键（保序）
     */
    public List<Long> filterEncounterIdsHavingSurgery(Collection<Long> candidateEncounterIds) {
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
        List<String> statuses = List.of(
            RequestStatus.ACTIVE.getCode(),
            RequestStatus.VERIFIED.getCode(),
            RequestStatus.COMPLETED.getCode());
        List<ServiceRequest> rows = IdInQueryChunkSupport.loadByIdInChunks(
            candidates,
            chunkIds -> this.serviceRequestQueryService.listByEncounterIdsAndStatusEnumIn(chunkIds, statuses));
        LinkedHashSet<Long> hitEncounterIds = new LinkedHashSet<>();
        if (rows != null) {
            for (ServiceRequest row : rows) {
                if (row == null || row.getEncounterId() == null) {
                    continue;
                }
                if (hitEncounterIds.contains(row.getEncounterId())) {
                    continue;
                }
                // 手术本体（申请单术式或嘱托 SURGERY）
                if (this.surgeryApplyScopeSupport.matchesSurgeryApply(row)) {
                    hitEncounterIds.add(row.getEncounterId());
                }
            }
        }
        List<Long> ordered = new ArrayList<>();
        for (Long encounterId : candidates) {
            if (hitEncounterIds.contains(encounterId)) {
                ordered.add(encounterId);
            }
        }
        return ordered;
    }

    /**
     * 单就诊是否存在手术本体（巡回工作站可操作门槛）。
     *
     * @param encounterId 就诊主键
     * @return 有手术时 true
     */
    public boolean hasSurgery(Long encounterId) {
        if (encounterId == null) {
            return false;
        }
        return !this.filterEncounterIdsHavingSurgery(Set.of(encounterId)).isEmpty();
    }
}
