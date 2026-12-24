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
 * 护士工作量卡片墙批量查询入参（与汇总同筛选；不含单护士收窄）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "护士工作量卡片批量查询")
public class ListNurseWorkloadNurseCardsRequest {

    /** 门诊/住院。 */
    @Schema(description = "门诊/住院", requiredMode = Schema.RequiredMode.REQUIRED)
    private String encounterScope;

    /** 统计日起。 */
    @NotNull(message = "请选择门诊或住院及有效的查询日期")
    @Schema(description = "统计日起", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate dateFrom;

    /** 统计日止。 */
    @NotNull(message = "请选择门诊或住院及有效的查询日期")
    @Schema(description = "统计日止", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate dateTo;

    /**
     * 开立科室主键（可选；仅金额按 requesting_org_id 二次收窄）。
     *
     * <p>科室工作量请传 {@link #organizationId}（工作科室）。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "开立科室主键（可选；金额二次收窄）")
    private Long requestingOrgId;

    /**
     * 工作科室主键（遗留单选；报表中心请用 {@link #organizationIds}）。
     *
     * <p>已选时仅汇总该科下护士岗位人员卡片。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "工作科室主键（遗留单选；请用 organizationIds）")
    private Long organizationId;

    /**
     * 工作科室多选（岗位 {@code adm_pr_assign.org_id}）。
     *
     * <p>空/null = 护士站总览；非空 = 所选科护士卡片墙（并集）。多选优先于遗留单选。</p>
     */
    @Schema(description = "工作科室主键多选（岗位 adm_pr_assign.org_id）")
    private List<Long> organizationIds;
}
