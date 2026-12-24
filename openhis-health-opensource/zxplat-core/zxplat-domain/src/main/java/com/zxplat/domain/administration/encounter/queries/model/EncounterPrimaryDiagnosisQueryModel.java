/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.queries.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 就诊主诊断摘要（日结导出「病种」等只读展示；不经病案首页）。
 */
@Getter
@Setter
public class EncounterPrimaryDiagnosisQueryModel {

    /** 就诊主键。 */
    private Long encounterId;

    /** 诊断目录主键；无绑定时可空。 */
    private Long conditionDefinitionId;

    /** 诊断行描述（目录名缺失时回落）。 */
    private String description;
}
