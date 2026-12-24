/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.diagnosis.response;

import com.zxplat.application.outpatient.doctorstation.diagnosis.dto.PatientDiagnosisTimelineVisitDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * IF-DOR-06D：患者历次门诊就诊诊断时间轴响应。
 */
@Data
@Accessors(chain = true)
@Schema(description = "医生站-患者诊断时间轴响应")
public class ListPatientDiagnosisTimelineResponse {

    @Schema(description = "按就诊时间倒序的节点列表")
    private List<PatientDiagnosisTimelineVisitDto> visits;
}
