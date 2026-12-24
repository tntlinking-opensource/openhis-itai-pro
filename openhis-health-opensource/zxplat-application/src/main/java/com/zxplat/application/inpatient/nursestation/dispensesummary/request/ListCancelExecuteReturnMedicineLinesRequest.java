/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.dispensesummary.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 按患者查询取消执行退药清单请求（IF-IP-SUM-10）。
 *
 * <p>{@code startDate}/{@code endDate} 为取消执行时段（CANCEL Procedure
 * {@code recorded_time}，缺省回落 {@code occurrence_time}）；两端皆空时应用层默认当天。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "取消执行退药清单 IF-IP-SUM-10", requiredProperties = {
    "encounterIds", "medicineCategoryTab"
})
public class ListCancelExecuteReturnMedicineLinesRequest {

    /**
     * 左侧已选就诊主键（BR-IP-SUM-001）；按就诊分组回传，支持多选但行归属单患者。
     */
    @NotEmpty(message = "请选择至少一名患者")
    @Schema(description = "左侧已选就诊主键", required = true)
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> encounterIds;

    /**
     * 中西药 Tab：{@code west} / {@code tcm}；与待汇总同口径按药嘱 {@code tcmFlag} 收窄。
     */
    @NotNull(message = "药品分类 Tab 不能为空")
    @Schema(description = "中西药 Tab：west / tcm", required = true)
    private String medicineCategoryTab;

    /**
     * 取消执行时段下界（含）；与 {@link #endDate} 皆空时默认当天 00:00:00。
     */
    @Schema(description = "取消执行时段下界，YYYY-MM-DD HH:mm:ss")
    private LocalDateTime startDate;

    /**
     * 取消执行时段上界（含）；与 {@link #startDate} 皆空时默认当天 23:59:59。
     */
    @Schema(description = "取消执行时段上界，YYYY-MM-DD HH:mm:ss")
    private LocalDateTime endDate;

    /**
     * 麻醉申请范围：true=仅麻醉申请药品退药行；false/空=排除麻醉申请。
     */
    @Schema(description = "麻醉申请范围：true=仅麻醉申请退药")
    private Boolean anesthesiaApplyOnly;

    /**
     * 麻醉工作站手麻科室可见性旁路。
     */
    @Schema(description = "手麻工作站范围：true=按手麻科室可见")
    private Boolean surgeryAnesthWorkstationScope;
}
