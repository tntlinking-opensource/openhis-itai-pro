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
 * AS-IP-DOR-012 请求：WithdrawAnesthesiaApplyForm。
 *
 * <p>可传勾选明细 id：非空则仅撤回勾选行；皆空则整单撤回（兼容旧调用）。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "WithdrawAnesthesiaApplyFormRequest")
public class WithdrawAnesthesiaApplyFormRequest {

    /** 就诊标识。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long encounterId;

    /** 申请单号。 */
    @Schema(description = "申请单号", requiredMode = Schema.RequiredMode.REQUIRED)
    private String prescriptionNo;

    /**
     * 勾选的麻醉项目 SR id（可空）。
     *
     * <p>与 {@link #medicationRequestIds} 同时为空时整单撤回。</p>
     */
    @Schema(description = "勾选麻醉项目 serviceRequestId 列表；空=不按项目过滤")
    private List<Long> serviceRequestIds;

    /**
     * 勾选的麻醉药品 MR id（可空）。
     *
     * <p>与 {@link #serviceRequestIds} 同时为空时整单撤回。</p>
     */
    @Schema(description = "勾选麻醉药品 medicationRequestId 列表；空=不按药品过滤")
    private List<Long> medicationRequestIds;
}
