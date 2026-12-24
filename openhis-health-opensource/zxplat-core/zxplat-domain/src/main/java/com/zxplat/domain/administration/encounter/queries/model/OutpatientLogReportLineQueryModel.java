/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.queries.model;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * 门诊日志报表明细行（DM-ADM-002 §6.2.39；患者姓名/险种等由应用层 enrich）。
 */
@Getter
@Setter
public class OutpatientLogReportLineQueryModel {

    /** 就诊主键。 */
    private Long encounterId;

    /** 患者主键。 */
    private Long patientId;

    /** 科室主键。 */
    private Long organizationId;

    /** 就诊业务日时刻（coalesce start/created）。 */
    private LocalDateTime visitTime;

    /** 初复诊码。 */
    private String firstEnum;

    /** 发病日期文本。 */
    private String onsetText;

    /** 治疗方法。 */
    private String treatmentMethod;

    /** 健康指导。 */
    private String healthGuidance;

    /** 活动接诊医生主键。 */
    private Long admitterPractitionerId;

    /** 主诊目录主键。 */
    private Long primaryConditionDefinitionId;

    /** 主诊描述回落。 */
    private String primaryDiagnosisDescription;
}
