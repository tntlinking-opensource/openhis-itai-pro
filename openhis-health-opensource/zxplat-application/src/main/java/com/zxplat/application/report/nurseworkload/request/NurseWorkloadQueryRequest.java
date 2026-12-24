/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.nurseworkload.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDate;
import java.util.List;

/**
 * 护士工作量汇总查询入参（IF-RPT-NWL-02/04；BR-RPT-NWL-018 与明细筛选一致）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "护士工作量汇总查询 IF-RPT-NWL-02/04")
public class NurseWorkloadQueryRequest {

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

    /** 护士执业者主键（可选；单人明细优先于科室集合）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "护士执业者主键（可选）")
    private Long practitionerId;

    /**
     * 开立科室主键（可选；仅金额按 {@code ChargeItem.requesting_org_id} 二次收窄时使用）。
     *
     * <p>科室工作量统计请传 {@link #organizationId}（工作科室），勿与本字段混用。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "开立科室主键（可选；金额二次收窄）")
    private Long requestingOrgId;

    /**
     * 工作科室主键（遗留单选；报表中心请用 {@link #organizationIds}）。
     *
     * <p>已选时统计该科下护士岗位人员工作量合计与卡片；未选=当前就诊域全院。医技改走 AS-RPT-019。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "工作科室主键（遗留单选；请用 organizationIds）")
    private Long organizationId;

    /**
     * 工作科室多选（岗位 {@code adm_pr_assign.org_id}）。
     *
     * <p>空/null = 未选（总览/全院）；非空 = 并集收窄所选护士站下护士族。多选优先于遗留单选。</p>
     */
    @Schema(description = "工作科室主键多选（岗位 adm_pr_assign.org_id）")
    private List<Long> organizationIds;
}
