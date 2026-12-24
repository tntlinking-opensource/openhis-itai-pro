/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.clinical.allergyintolerance.queries.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 皮试记录报表行投影（仅本聚合字段；科室/姓名/床位等由应用层 Enrich）。
 */
@Getter
@Setter
public class SkinTestRecordReportLineQueryModel {

    /** 皮试记录主键。 */
    private Long id;

    /** 皮试检查服务申请主键。 */
    private Long requestId;

    /** 就诊主键。 */
    private Long encounterId;

    /** 患者主键。 */
    private Long patientId;

    /** 药品定义主键。 */
    private Long medicationId;

    /** 批号。 */
    private String lotNumber;

    /** 临床状态 code（阳/阴等）。 */
    private String clinicalStatusEnum;

    /** 验证状态 code。 */
    private String verificationStatusEnum;

    /** 来源类型 code。 */
    private String typeEnum;

    /** 反应描述。 */
    private String description;

    /** 备注。 */
    private String note;

    /** 开始时间（recorded_date）。 */
    private LocalDateTime recordedDate;

    /** 结束时间（last_reaction_occurrence）。 */
    private LocalDateTime lastReactionOccurrence;

    /** 执行护士主键。 */
    private Long practitionerId;

    /** 核对护士主键。 */
    private Long checkPractitionerId;
}
