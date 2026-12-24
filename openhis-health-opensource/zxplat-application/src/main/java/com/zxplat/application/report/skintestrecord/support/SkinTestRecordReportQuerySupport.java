/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.skintestrecord.support;

import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.clinical.allergyintolerance.queries.SkinTestRecordReportPageQuery;
import com.zxplat.domain.share.constants.SkinTestRecordReportConstants;
import com.zxplat.domain.share.enums.ClinicalStatus;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 皮试记录报表筛选校验与领域 Query scope 预解析（AS-RPT-017）。
 */
@Component
@RequiredArgsConstructor
public class SkinTestRecordReportQuerySupport {

    /** 患者关键字反查。 */
    private final PatientQueryService patientQueryService;

    /** 就诊业务号关键字反查。 */
    private final EncounterQueryService encounterQueryService;

    /**
     * 校验皮试开始时间闭区间（BR-RPT-STR-001）。
     * 默认近一个月由前端组装；本方法只校验请求窗合法。
     *
     * @param dateFrom 窗起
     * @param dateTo 窗止
     * @throws BusinessException EX-RPT-STR-102
     */
    public void assertDateWindow(LocalDateTime dateFrom, LocalDateTime dateTo) {
        // Gate：日期必填
        if (dateFrom == null || dateTo == null) {
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_102,
                "请选择有效查询条件");
        }
        // Gate：止不得早于起
        if (dateTo.isBefore(dateFrom)) {
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_102,
                "结束时间不能早于开始时间");
        }
    }

    /**
     * 校验分页窗口（1-based 页码、页大小上下界）。
     *
     * @param pageNo 页码
     * @param pageSize 页大小
     * @throws BusinessException EX-RPT-STR-102
     */
    public void assertPageWindow(Integer pageNo, Integer pageSize) {
        // Gate：页码须 ≥1
        if (pageNo == null || pageNo < 1) {
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_102,
                "页码不合法");
        }
        // Gate：页大小须在允许区间
        if (pageSize == null
            || pageSize < 1
            || pageSize > SkinTestRecordReportConstants.MAX_PAGE_SIZE) {
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_102,
                "页大小不合法");
        }
    }

    /**
     * 校验门诊/住院范围白名单（BR-RPT-STR-003）。
     *
     * @param encounterScope 就诊范围
     * @throws BusinessException EX-RPT-STR-102
     */
    public void assertEncounterScope(String encounterScope) {
        String scope = StringUtils.trimToNull(encounterScope);
        // Gate：范围必填
        if (scope == null) {
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_102,
                "请选择门诊住院范围");
        }
        // Gate：须为 ALL/AMB/IMP
        if (!SkinTestRecordReportConstants.ENCOUNTER_SCOPE_ALL.equals(scope)
            && !SkinTestRecordReportConstants.ENCOUNTER_SCOPE_AMB.equals(scope)
            && !SkinTestRecordReportConstants.ENCOUNTER_SCOPE_IMP.equals(scope)) {
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_102,
                "请选择有效的门诊住院范围");
        }
    }

    /**
     * 校验阴阳性筛白名单（BR-RPT-STR-004）。
     *
     * @param clinicalStatusCode 临床结果筛 code
     * @throws BusinessException EX-RPT-STR-102
     */
    public void assertClinicalStatusCode(String clinicalStatusCode) {
        String code = StringUtils.trimToNull(clinicalStatusCode);
        // 空或 ALL：合法
        if (code == null || SkinTestRecordReportConstants.CLINICAL_STATUS_ALL.equals(code)) {
            return;
        }
        // Gate：仅允许 active/inactive 两态筛选
        if (!ClinicalStatus.ACTIVE.getCode().equals(code)
            && !ClinicalStatus.INACTIVE.getCode().equals(code)) {
            throw new BusinessException(
                SkinTestRecordReportConstants.EX_RPT_STR_102,
                "请选择有效的临床结果");
        }
    }

    /**
     * 填充领域 Query 的时间窗、就诊类、阴阳性与关键字 scope。
     *
     * @param query 领域 Query
     * @param dateFrom 窗起
     * @param dateTo 窗止
     * @param encounterScope 门诊住院范围
     * @param clinicalStatusCode 临床结果筛
     * @param patientKeyword 患者关键字
     */
    public void prepareQueryScopes(
        SkinTestRecordReportPageQuery query,
        LocalDateTime dateFrom,
        LocalDateTime dateTo,
        String encounterScope,
        String clinicalStatusCode,
        String patientKeyword) {
        query.setDateFrom(dateFrom);
        query.setDateTo(dateTo);
        String scope = StringUtils.trimToNull(encounterScope);
        // Pre：ALL 或空 → 领域不按就诊类收窄
        if (scope == null || SkinTestRecordReportConstants.ENCOUNTER_SCOPE_ALL.equals(scope)) {
            query.setResolvedEncounterClassCode(SkinTestRecordReportConstants.ENCOUNTER_SCOPE_ALL);
        } else {
            query.setResolvedEncounterClassCode(scope);
        }
        String clinicalCode = StringUtils.trimToNull(clinicalStatusCode);
        // Pre：ALL/空 → 不按阴阳性收窄
        if (clinicalCode == null || SkinTestRecordReportConstants.CLINICAL_STATUS_ALL.equals(clinicalCode)) {
            query.setClinicalStatusEnum(SkinTestRecordReportConstants.CLINICAL_STATUS_ALL);
        } else {
            query.setClinicalStatusEnum(clinicalCode);
        }
        String keyword = StringUtils.trimToNull(patientKeyword);
        // Pre：关键字空 → 不写 patient/encounter 收窄集合
        if (keyword == null) {
            query.setResolvedPatientIds(null);
            query.setResolvedEncounterIds(null);
            return;
        }
        // Pre：姓名/拼音/五笔 → patientId 列表（非 null，可空列表）
        List<Long> patientIds = this.patientQueryService.listPatientIdsByEncounterListKeyword(keyword);
        if (patientIds == null) {
            patientIds = new ArrayList<>();
        }
        query.setResolvedPatientIds(patientIds);
        // Pre：门诊/住院号 → encounterId 列表（非 null，可空列表）
        List<Long> encounterIds = this.encounterQueryService.listEncounterIdsByBusNoKeyword(keyword);
        if (encounterIds == null) {
            encounterIds = new ArrayList<>();
        }
        query.setResolvedEncounterIds(encounterIds);
    }
}
