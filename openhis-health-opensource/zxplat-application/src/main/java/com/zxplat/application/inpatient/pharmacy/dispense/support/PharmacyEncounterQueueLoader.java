/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.dispense.support;

import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.medication.medicationdispense.query.InpatientPharmacyPendingEncounterPageQuery;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 住院药房发药患者队列：跨聚合读编排（B.6.1.3），预解析队列可见就诊收窄后委托 {@link MedicationDispenseQueryService}。
 *
 * <p>可见就诊含在院与出院轨（PENDING/COMPLETED/DISCHARGED）；可选日期窗按入院 {@code start_time}
 *（AS-IP-PHA-001 BR-IPP-001），不按发放行 {@code status_changed_time}。</p>
 */
@Component("inpatientPharmacyEncounterQueueLoader")
@RequiredArgsConstructor
public class PharmacyEncounterQueueLoader {

    private final MedicationDispenseQueryService medicationDispenseQueryService;
    private final EncounterQueryService encounterQueryService;
    private final PatientQueryService patientQueryService;
    private final LocationQueryService locationQueryService;

    /**
     * 住院发药队列：分页返回存在药品发放事实且队列可见的就诊主键。
     *
     * @param query 库房、病区、关键字、可选入院日窗等
     * @return 就诊主键页
     */
    public Page<Long> pageEncounterIdsForInpatientPharmacyPending(InpatientPharmacyPendingEncounterPageQuery query) {
        if (query == null) {
            query = new InpatientPharmacyPendingEncounterPageQuery();
        }
        List<Long> bedIdsUnderWard = null;
        if (query.getWardId() != null) {
            bedIdsUnderWard = this.locationQueryService.listActiveBedIdsUnderWard(query.getWardId());
        }
        // Pre：在院+出院轨可见集合，再按入院日窗 / 关键字收窄
        List<Long> scope = this.encounterQueryService.listInpatientInHospitalEncounterIds(
            query.getWardId(), bedIdsUnderWard);
        if (query.getStartDate() != null || query.getEndDate() != null) {
            scope = this.encounterQueryService.filterEncounterIdsByAdmissionStartTimeWindow(
                scope, query.getStartDate(), query.getEndDate());
        }
        if (StringUtils.isNotEmpty(query.getKeyword())) {
            scope = this.intersectEncounterIds(scope, this.resolveInpatientEncounterIdsByKeyword(query.getKeyword()));
        }
        query.setResolvedEncounterScope(scope);
        return this.medicationDispenseQueryService.pageEncounterIdsForInpatientPharmacyPending(query);
    }

    /**
     * 关键字解析住院队列可见就诊：就诊号、患者与床位名称并集后过滤为药房队列可见态。
     *
     * @param keyword 用户键入关键字
     * @return 匹配的就诊主键
     */
    private List<Long> resolveInpatientEncounterIdsByKeyword(String keyword) {
        LinkedHashSet<Long> union = new LinkedHashSet<>();
        union.addAll(this.encounterQueryService.filterInpatientInHospitalEncounterIds(
            this.encounterQueryService.listEncounterIdsByBusNoKeyword(keyword)));
        List<Long> patientIds = this.patientQueryService.listPatientIdsByEncounterListKeyword(keyword);
        union.addAll(this.encounterQueryService.filterInpatientInHospitalEncounterIds(
            this.encounterQueryService.listEncounterIdsByPatientIds(patientIds)));
        List<Long> bedIds = this.locationQueryService.listActiveBedIdsByNameKeyword(keyword);
        union.addAll(this.encounterQueryService.listInpatientInHospitalEncounterIdsByActiveBedLocationIds(bedIds));
        return new ArrayList<>(union);
    }

    /**
     * 两路就诊主键列表取交集（保持 left 顺序）；任一侧为空则返回空列表。
     *
     * @param left  基准就诊列表（如病区队列可见集合）
     * @param right 收窄列表（如关键字命中）
     * @return 交集主键
     */
    private List<Long> intersectEncounterIds(List<Long> left, List<Long> right) {
        if (left == null || left.isEmpty() || right == null || right.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> rightSet = new LinkedHashSet<>(right);
        LinkedHashSet<Long> intersection = new LinkedHashSet<>();
        for (Long id : left) {
            if (id != null && rightSet.contains(id)) {
                intersection.add(id);
            }
        }
        return new ArrayList<>(intersection);
    }
}
