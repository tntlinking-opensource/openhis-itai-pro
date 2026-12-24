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

import java.util.List;

/**
 * AS-IP-DOR-012 请求：DeleteAnesthesiaApplyForm。
 *
 * <p>可传勾选草稿 id：非空则仅删勾选草稿行；皆空则整单删除（须全部为草稿）。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "DeleteAnesthesiaApplyFormRequest")
public class DeleteAnesthesiaApplyFormRequest {

    /** 就诊标识。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long encounterId;

    /** 申请单号。 */
    @Schema(description = "申请单号", requiredMode = Schema.RequiredMode.REQUIRED)
    private String prescriptionNo;

    /**
     * 勾选的麻醉项目草稿 SR id（可空）。
     *
     * <p>与 {@link #medicationRequestIds} 同时为空时整单删除。</p>
     */
    @Schema(description = "勾选麻醉项目草稿 serviceRequestId；空=整单删")
    private List<Long> serviceRequestIds;

    /**
     * 勾选的麻醉药品草稿 MR id（可空）。
     *
     * <p>与 {@link #serviceRequestIds} 同时为空时整单删除。</p>
     */
    @Schema(description = "勾选麻醉药品草稿 medicationRequestId；空=整单删")
    private List<Long> medicationRequestIds;
}
