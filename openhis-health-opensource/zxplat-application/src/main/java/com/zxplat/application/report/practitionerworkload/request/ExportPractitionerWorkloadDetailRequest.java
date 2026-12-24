/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.practitionerworkload.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.framework.core.application.dto.ExcelExportColumnDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 导出科室/医生工作量明细入参（IF-RPT-WKL-04）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "导出科室医生工作量明细 IF-RPT-WKL-04")
public class ExportPractitionerWorkloadDetailRequest {

    /** 就诊范围。 */
    @NotBlank(message = "请选择门诊或住院")
    @Schema(description = "就诊范围", requiredMode = Schema.RequiredMode.REQUIRED)
    private String encounterScope;

    /** 查询日起。 */
    @NotBlank(message = "请选择查询开始日期")
    @Schema(description = "查询日起", requiredMode = Schema.RequiredMode.REQUIRED)
    private String dateFrom;

    /** 查询日止。 */
    @NotBlank(message = "请选择查询结束日期")
    @Schema(description = "查询日止", requiredMode = Schema.RequiredMode.REQUIRED)
    private String dateTo;

    /** 开立科室主键（遗留单选；报表中心请用 {@link #requestingOrgIds}）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "开立科室主键（遗留单选；请用 requestingOrgIds）")
    private Long requestingOrgId;

    /**
     * 开立科室多选（账单 {@code ChargeItem.requesting_org_id}）。
     *
     * <p>空/null = 不按开立科室单科收窄；非空 = IN 收窄。多选优先于遗留单选。</p>
     */
    @Schema(description = "开立科室主键多选")
    private List<Long> requestingOrgIds;

    /** 科室主键（遗留；报表中心请用 {@link #requestingOrgIds}）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "科室主键（遗留；请用 requestingOrgIds）")
    private Long organizationId;

    /**
     * 科室多选（遗留；与 {@link #requestingOrgIds} 同义时优先认 requesting）。
     */
    @Schema(description = "科室主键多选（遗留；请用 requestingOrgIds）")
    private List<Long> organizationIds;

    /** 医生主键（可选）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "医生主键（可选）")
    private Long practitionerId;

    /**
     * 前端下发的导出列；空则导出全部 {@code @Excel} 列。
     */
    @Schema(description = "导出列清单（页面可见列）")
    private List<ExcelExportColumnDto> exportColumns;
}
