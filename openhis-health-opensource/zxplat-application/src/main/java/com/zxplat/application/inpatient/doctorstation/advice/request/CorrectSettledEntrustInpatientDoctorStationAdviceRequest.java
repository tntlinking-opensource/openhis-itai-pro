/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.advice.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.constants.DoctorStationAdviceConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * IF-IP-DOR-29：结算后嘱托医嘱改错（废旧开新）。
 *
 * <p>{@code requestId} 为旧嘱；新嘱开立/校对/停嘱校对对齐入参时间；旧执行软删后挂新执行。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院医生站-结算后嘱托医嘱改错请求")
public class CorrectSettledEntrustInpatientDoctorStationAdviceRequest {

    /** 就诊标识（须已结算 COMPLETED/DISCHARGED）。 */
    @NotNull(message = DoctorStationAdviceConstants.MSG_ENCOUNTER_ID_REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long encounterId;

    /** 与就诊绑定的患者主键。 */
    @NotNull(message = DoctorStationAdviceConstants.MSG_PATIENT_ID_REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "患者标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long patientId;

    /** 嘱托诊疗申请主键（{@code wkf_service_request.id}）。 */
    @NotNull(message = DoctorStationAdviceConstants.MSG_SETTLED_ENTRUST_CORRECTION_REQUEST_ID_REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "嘱托诊疗申请主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long requestId;

    /** 改错后的嘱托正文。 */
    @NotBlank(message = DoctorStationAdviceConstants.MSG_ENTRUST_CONTENT_REQUIRED)
    @Schema(description = "改错后嘱托正文", requiredMode = Schema.RequiredMode.REQUIRED)
    private String entrustContent;

    /** 改错后的开立时间（开嘱校对对齐；执行展示 = 本时刻 + 2 分钟）。 */
    @NotNull(message = DoctorStationAdviceConstants.MSG_SETTLED_ENTRUST_CORRECTION_TIME_REQUIRED)
    @Schema(description = "改错后开立时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime newOpenedTime;

    /**
     * 改错后的停嘱时间（可空；已停嘱行传入时同步停嘱校对时刻）。
     */
    @Schema(description = "改错后停嘱时间；可空")
    private LocalDateTime newStopTime;

    /**
     * 改错后的频次码（可空；空则沿用旧嘱 {@code rate_code}；类型 {@code entrust_type_enum} 不可改）。
     */
    @Schema(description = "改错后频次码；可空则沿用旧嘱")
    private String rateCode;
}
