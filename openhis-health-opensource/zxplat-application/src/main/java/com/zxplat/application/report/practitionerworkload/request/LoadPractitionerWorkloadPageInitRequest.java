/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.practitionerworkload.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 科室/医生工作量统计页初始化入参（IF-RPT-WKL-01）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "科室医生工作量统计页初始化 IF-RPT-WKL-01")
public class LoadPractitionerWorkloadPageInitRequest {

    /** 就诊范围 OUTPATIENT/INPATIENT。 */
    @Schema(description = "就诊范围 OUTPATIENT/INPATIENT")
    private String encounterScope;

    /** 科室主键（遗留单选；报表中心请用 {@link #organizationIds}）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "科室主键（遗留单选；请用 organizationIds）")
    private Long organizationId;

    /**
     * 科室多选；已选时医生下拉收窄为所选科有岗医生并集。
     *
     * <p>空/null = 域内全部有岗医生。多选优先于遗留单选。</p>
     */
    @Schema(description = "科室主键多选")
    private List<Long> organizationIds;
}
