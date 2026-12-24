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
 * 查询汇总单合并明细请求（IF-IP-SUM-03）。
 *
 * <p>护士站按管辖病区可见；麻醉工作站传 {@code surgeryAnesthWorkstationScope=true}，
 * 后端按当前登录科室（制单 {@code consuming_organization_id}）门控，与 IF-IP-SUM-02 同口径。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "查询汇总单合并明细 IF-IP-SUM-03", requiredProperties = {"summaryNo"})
public class GetMedicationSummarySlipDetailRequest {

    /** 汇总单号。 */
    @NotBlank(message = "汇总单号不能为空")
    @Schema(description = "汇总单号", required = true)
    private String summaryNo;

    /**
     * 可选：麻醉工作站选中就诊（列表收窄用；详情登录科室门控不依赖本字段）。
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
