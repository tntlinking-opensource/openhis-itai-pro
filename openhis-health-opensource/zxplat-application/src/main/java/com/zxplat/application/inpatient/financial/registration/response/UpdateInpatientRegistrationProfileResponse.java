/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.registration.response;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 住院登记后补录信息响应（IF-IP-REG-10）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院登记后补录信息响应")
public class UpdateInpatientRegistrationProfileResponse {

    /** 就诊主键。 */
    @Schema(description = "就诊主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long encounterId;

    /** 患者主键。 */
    @Schema(description = "患者主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long patientId;

    /** 是否已强制同步病案首页人口学（有主档时 true）。 */
    @Schema(description = "是否已同步病案首页")
    private Boolean homepageSynced;
}
