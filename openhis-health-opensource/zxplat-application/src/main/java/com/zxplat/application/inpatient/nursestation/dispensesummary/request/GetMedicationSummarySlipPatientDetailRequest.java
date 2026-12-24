/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.dispensesummary.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 查询汇总单摆药明细（按患者 + medReqId）请求（IF-IP-SUM-09）。
 *
 * <p>可见性与 IF-IP-SUM-03 同构：护士站管辖病区；麻醉站
 * {@code surgeryAnesthWorkstationScope} 按当前登录科室旁路。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "查询汇总单摆药明细 IF-IP-SUM-09", requiredProperties = {"summaryNo"})
public class GetMedicationSummarySlipPatientDetailRequest {

    /** 汇总单号（与发放行 summary_no / Supply bus_no 一致）。 */
    @NotBlank(message = "汇总单号不能为空")
    @Schema(description = "汇总单号", required = true)
    private String summaryNo;

    /**
     * 可选：麻醉工作站选中就诊（详情登录科室门控不依赖）。
     */
    @Schema(description = "就诊主键列表；详情可空")
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private java.util.List<Long> encounterIds;

    /**
     * 麻醉工作站旁路：true 时按当前登录科室校验，不走护士管辖病区。
     */
    @Schema(description = "手麻工作站范围：true=按当前登录科室可见，不依赖护士病区岗")
    private Boolean surgeryAnesthWorkstationScope;
}
