/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.mrms.caserecord.queries.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 病案首页入院/出院主诊断展示投影（AS-RPT-010；名称已落首页子表，无需再解析目录）。
 */
@Getter
@Setter
public class HomepageAdmissionDischargeDiagnosisQueryModel {

    /** 就诊主键。 */
    private Long encounterId;

    /** 病案主档主键。 */
    private Long caseRecordId;

    /** 入院主诊断名称（{@code admission_main}，无则回落 {@code admission_other}）。 */
    private String admissionDiagnosisText;

    /** 出院主诊断名称（{@code discharge_main}，无则回落 {@code discharge_other}）。 */
    private String dischargeDiagnosisText;
}
