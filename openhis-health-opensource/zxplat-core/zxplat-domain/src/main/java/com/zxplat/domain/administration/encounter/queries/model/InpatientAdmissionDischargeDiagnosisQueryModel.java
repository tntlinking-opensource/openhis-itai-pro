/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.queries.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 住院就诊入院/出院主诊断投影（AS-RPT-010；仅本聚合关联字段，目录名由应用层 enrich）。
 *
 * <p>分型口径对齐病案首页自动填充：入院= {@code 31}/{@code 3}；出院= {@code 1}/中医出院类；
 * 无类型码仅在整单未分型时回落入出院。</p>
 */
@Getter
@Setter
public class InpatientAdmissionDischargeDiagnosisQueryModel {

    /** 就诊主键。 */
    private Long encounterId;

    /** 入院主诊断目录主键；无入院主诊可空。 */
    private Long admissionConditionDefinitionId;

    /** 入院主诊断行描述（目录名缺失时回落）。 */
    private String admissionDescription;

    /** 出院主诊断目录主键；无出院主诊可空。 */
    private Long dischargeConditionDefinitionId;

    /** 出院主诊断行描述（目录名缺失时回落）。 */
    private String dischargeDescription;
}
