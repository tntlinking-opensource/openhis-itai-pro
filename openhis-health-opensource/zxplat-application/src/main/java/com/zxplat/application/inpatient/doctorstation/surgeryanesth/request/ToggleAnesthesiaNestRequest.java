/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.surgeryanesth.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * AS-IP-DOR-012 请求：ToggleAnesthesiaNest（已废弃）。
 *
 * <p>手术侧不再勾选嵌套麻醉；请在麻醉申请中选择「关联手术」。服务端对该 IF 一律拒绝。</p>
 *
 * @deprecated 仅麻醉→手术单向关联
 */
@Deprecated
@Data
@Accessors(chain = true)
@Schema(description = "ToggleAnesthesiaNestRequest（已废弃）")
public class ToggleAnesthesiaNestRequest {

    /** 就诊标识。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long encounterId;

    /** 手术申请单号。 */
    @Schema(description = "手术申请单号", requiredMode = Schema.RequiredMode.REQUIRED)
    private String surgeryPrescriptionNo;

    /** 是否勾选（已废弃，任意值均拒绝）。 */
    @Schema(description = "是否勾选嵌套麻醉", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean enabled;
}
