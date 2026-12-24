/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.pharmacy.dispense.support;

import com.zxplat.application.shared.pharmacy.MedicationDispenseSlipQueryLoader;
import com.zxplat.application.shared.report.ReportDateTimeWindowSupport;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.medication.medicationdispense.query.OutpatientPharmacyPendingEncounterPageQuery;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 门诊药房发药患者队列：跨聚合读编排（B.6.1.3），预解析就诊收窄后委托 {@link MedicationDispenseQueryService}。
 *
 * <p>日期窗按收费行 {@code entered_date}（结算收费时间）收窄 AMB 就诊，再与发放事实相交；
 * <strong>不</strong>按就诊挂号 {@code start_time}（AS-OP-PHA-001 BR-OPP-001）。</p>
 */
@Component("outpatientPharmacyEncounterQueueLoader")
@RequiredArgsConstructor
public class PharmacyEncounterQueueLoader {

    private final MedicationDispenseQueryService medicationDispenseQueryService;
    private final EncounterQueryService encounterQueryService;
    private final PatientQueryService patientQueryService;
    private final MedicationDispenseSlipQueryLoader medicationDispenseSlipQueryLoader;
    private final ChargeItemQueryService chargeItemQueryService;

    /**
     * 门诊发药队列：分页返回存在门诊药品发放事实的就诊主键。
     *
     * @param query 库房、发放状态、可选日期窗/关键字等；{@code null} 时按空条件
     * @return 就诊主键页（按发放创建时间倒序）
     */
    public Page<Long> pageEncounterIdsForOutpatientPharmacyPending(OutpatientPharmacyPendingEncounterPageQuery query) {
        if (query == null) {
            query = new OutpatientPharmacyPendingEncounterPageQuery();
        }
        // Pre：结算日窗（entered_date）∩ 关键字 → AMB 就诊 scope
        query.setResolvedEncounterScope(this.resolveOutpatientPharmacyEncounterScope(query));
        this.medicationDispenseSlipQueryLoader.enrichSupersededForwardMedReqIds(query);
        return this.medicationDispenseQueryService.pageEncounterIdsForOutpatientPharmacyPending(query);
    }

    /**
     * 门诊发药队列就诊收窄：结算日窗内已结收费就诊 ∩ 关键字（对齐收费 Loader 结构，日期轴为 entered_date）。
     *
     * @param query 含 {@code startDate}/{@code endDate}/{@code keyword}
     * @return 去重就诊主键；无日期且无关键字时返回 {@code null}（不额外收窄）；有日期无命中返回空列表
     */
    private List<Long> resolveOutpatientPharmacyEncounterScope(OutpatientPharmacyPendingEncounterPageQuery query) {
        boolean hasDateWindow = query.getStartDate() != null || query.getEndDate() != null;
        boolean hasKeyword = StringUtils.isNotEmpty(query.getKeyword());
        if (!hasDateWindow && !hasKeyword) {
            return null;
        }
        List<Long> dateScope = null;
        if (hasDateWindow) {
            LocalDateTime enteredFrom = query.getStartDate();
            LocalDateTime enteredToExclusive = ReportDateTimeWindowSupport.toExclusiveEnd(query.getEndDate());
            // Gate：日起止不完整或非法 → 空 scope，禁止回落挂号日全库
            if (enteredFrom == null || enteredToExclusive == null || !enteredFrom.isBefore(enteredToExclusive)) {
                return new ArrayList<>();
            }
            // Pre：结算收费时间窗内 SETTLED 行 → distinct 就诊，再收窄门诊 AMB
            List<String> settledOnly = List.of(ChargeItemStatus.SETTLED.getCode());
            List<Long> settledEncounterIds = this.chargeItemQueryService.listDistinctEncounterIdsByEnteredDateWindow(
                enteredFrom, enteredToExclusive, settledOnly, null);
            dateScope = this.encounterQueryService.filterOutpatientAmbEncounterIds(settledEncounterIds);
        }
        if (!hasKeyword) {
            return dateScope;
        }
        List<Long> keywordScope = this.resolveOutpatientAmbEncounterIdsByKeyword(query.getKeyword());
        if (dateScope == null) {
            return keywordScope;
        }
        // 结算日窗 ∩ 关键字
        LinkedHashSet<Long> dateSet = new LinkedHashSet<>(dateScope);
        List<Long> intersection = new ArrayList<>();
        for (Long encounterId : keywordScope) {
            if (encounterId != null && dateSet.contains(encounterId)) {
                intersection.add(encounterId);
            }
        }
        return intersection;
    }

    /**
     * 门诊关键字解析就诊：就诊号与患者姓名/证件并集后过滤为门诊 amb 类。
     *
     * @param keyword 用户键入关键字
     * @return 匹配的门诊就诊主键
     */
    private List<Long> resolveOutpatientAmbEncounterIdsByKeyword(String keyword) {
        LinkedHashSet<Long> union = new LinkedHashSet<>();
        union.addAll(this.encounterQueryService.filterOutpatientAmbEncounterIds(
            this.encounterQueryService.listEncounterIdsByBusNoKeyword(keyword)));
        List<Long> patientIds = this.patientQueryService.listPatientIdsByEncounterListKeyword(keyword);
        union.addAll(this.encounterQueryService.filterOutpatientAmbEncounterIds(
            this.encounterQueryService.listEncounterIdsByPatientIds(patientIds)));
        return new ArrayList<>(union);
    }
}
