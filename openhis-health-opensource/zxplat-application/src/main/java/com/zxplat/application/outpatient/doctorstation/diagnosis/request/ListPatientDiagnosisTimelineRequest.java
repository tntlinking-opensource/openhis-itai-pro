/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.diagnosis.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * IF-DOR-06D：患者历次门诊就诊诊断时间轴请求。
 */
@Data
@Accessors(chain = true)
@Schema(description = "医生站-患者诊断时间轴请求")
public class ListPatientDiagnosisTimelineRequest {

    /** 患者主键。 */
    @NotNull(message = "患者标识不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "患者标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long patientId;

    /** 当前就诊主键（可选；用于标记 isCurrent）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "当前就诊标识（可选，用于高亮本诊）")
    private Long currentEncounterId;
}
