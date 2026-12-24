/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.diagnosis.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * IF-DOR-06D：时间轴上一次门诊就诊节点。
 */
@Data
@Accessors(chain = true)
@Schema(description = "患者诊断时间轴-就诊节点")
public class PatientDiagnosisTimelineVisitDto {

    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊主键")
    private Long encounterId;

    /** 就诊时间（优先 startTime，缺省 receptionTime），ISO-8601 本地串。 */
    @Schema(description = "就诊时间")
    private String visitTime;

    @Schema(description = "就诊状态码")
    private String statusEnum;

    @Schema(description = "是否当前接诊就诊")
    private Boolean current;

    @Schema(description = "该就诊诊断行（与 IF-DOR-06 行结构一致）")
    private List<EncounterDiagnosisRowDto> diagnoses;
}
