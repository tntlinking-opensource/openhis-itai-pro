/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.advice.response;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * IF-IP-DOR-29：结算后嘱托医嘱改错响应（废旧开新）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院医生站-结算后嘱托医嘱改错响应")
public class CorrectSettledEntrustInpatientDoctorStationAdviceResponse {

    /** 是否成功。 */
    @Schema(description = "是否成功")
    private Boolean success;

    /** 提示文案（技术 ACK，通常为 OK）。 */
    @Schema(description = "提示文案")
    private String message;

    /** 改错后新嘱主键（列表/打印认本 id）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "改错后新嘱主键")
    private Long newRequestId;
}
