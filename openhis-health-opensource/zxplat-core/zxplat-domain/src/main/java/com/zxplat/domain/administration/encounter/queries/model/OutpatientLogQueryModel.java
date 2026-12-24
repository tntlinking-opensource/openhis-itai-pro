/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.queries.model;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * 门诊日志详情读模型（DM-ADM-002 §6.2.38；患者/险种文案由应用层 enrich）。
 */
@Getter
@Setter
public class OutpatientLogQueryModel {

    /** 就诊主键。 */
    private Long encounterId;

    /** 患者主键。 */
    private Long patientId;

    /** 科室主键。 */
    private Long organizationId;

    /** 就诊开始时间（业务日展示用）。 */
    private LocalDateTime startTime;

    /** 接诊时间。 */
    private LocalDateTime receptionTime;

    /** 初复诊码（{@code 1}/{@code 0}）。 */
    private String firstEnum;

    /** 发病日期文本。 */
    private String onsetText;

    /** 治疗方法。 */
    private String treatmentMethod;

    /** 健康指导。 */
    private String healthGuidance;

    /** 活动接诊医生（ADMITTER）医务人员主键；无则空。 */
    private Long admitterPractitionerId;

    /** 主诊目录主键；无诊断则空。 */
    private Long primaryConditionDefinitionId;

    /** 主诊描述回落（目录名缺失时可用）。 */
    private String primaryDiagnosisDescription;
}
