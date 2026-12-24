/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.nurseworkload.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.framework.core.application.dto.ExcelExportColumnDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDate;
import java.util.List;

/**
 * 护士工作量明细导出入参（IF-RPT-NWL-06）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "护士工作量明细导出 IF-RPT-NWL-06")
public class ExportNurseWorkloadDetailRequest {

    /** 主 Tab EXECUTION/CONSUMABLE。 */
    @NotNull(message = "请选择导出主 Tab")
    @Schema(description = "主 Tab EXECUTION/CONSUMABLE", requiredMode = Schema.RequiredMode.REQUIRED)
    private String mainTabCode;

    /** 就诊范围 OUTPATIENT/INPATIENT。 */
    @NotNull(message = "请选择门诊或住院")
    @Schema(description = "就诊范围 OUTPATIENT/INPATIENT", requiredMode = Schema.RequiredMode.REQUIRED)
    private String encounterScope;

    /** 统计日起。 */
    @NotNull(message = "请选择查询开始日期")
    @Schema(description = "统计日起", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate dateFrom;

    /** 统计日止。 */
    @NotNull(message = "请选择查询结束日期")
    @Schema(description = "统计日止", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate dateTo;

    /** 护士执业者主键（可选）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "护士执业者主键（可选）")
    private Long practitionerId;

    /** 开立科室主键（可选；金额二次收窄）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "开立科室主键（可选；金额二次收窄）")
    private Long requestingOrgId;

    /**
     * 工作科室主键（遗留单选；报表中心请用 {@link #organizationIds}）。
     *
     * <p>未传单人时按该科下护士岗位收窄。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "工作科室主键（遗留单选；请用 organizationIds）")
    private Long organizationId;

    /**
     * 工作科室多选（岗位 {@code adm_pr_assign.org_id}）。
     *
     * <p>未传单人时按所选科护士族并集收窄。多选优先于遗留单选。</p>
     */
    @Schema(description = "工作科室主键多选（岗位 adm_pr_assign.org_id）")
    private List<Long> organizationIds;

    /**
     * 前端下发的导出列；空则导出全部 {@code @Excel} 列。
     */
    @Schema(description = "导出列清单（页面可见列）")
    private List<ExcelExportColumnDto> exportColumns;
}
