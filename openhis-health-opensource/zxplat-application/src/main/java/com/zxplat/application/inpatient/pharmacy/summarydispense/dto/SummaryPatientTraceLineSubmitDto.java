/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.summarydispense.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 汇总单内摆药扫码：按患者发放行提交追溯码（IF-IPS-03）。
 *
 * <p>与供应行码池不同，本行在核发后写入 {@code med_medication_dispense.trace_no}，
 * 并按该行数量写追溯 OUT，避免整组抄同一串。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "汇总摆药按患者追溯码行")
public class SummaryPatientTraceLineSubmitDto {

    /** 患者发放行主键。 */
    @Schema(description = "发放行主键", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long dispenseId;

    /** 该患者本次摆药扫入的追溯码，逗号分隔。 */
    @Schema(description = "追溯码串，逗号分隔")
    private String traceNo;
}
