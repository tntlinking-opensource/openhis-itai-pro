/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.dispensesummary.request;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 分页查询待汇总明细请求（IF-IP-SUM-01）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "分页查询待汇总明细 IF-IP-SUM-01", requiredProperties = {
    "encounterIds", "medicineCategoryTab", "therapyFilter", "pageNo", "pageSize"
})
public class PagePendingDispenseSummaryLinesRequest extends AbstractHealthPageRequest {

    /** 左侧多选就诊主键（BR-IP-SUM-001）。 */
    @NotEmpty(message = "请选择至少一名患者")
    @Schema(description = "左侧多选就诊主键", required = true)
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> encounterIds;

    /** 中西药 Tab：west / tcm。 */
    @NotNull(message = "药品分类 Tab 不能为空")
    @Schema(description = "中西药 Tab：west / tcm", required = true)
    private String medicineCategoryTab;

    /** 长临筛选：all / long / temp。 */
    @NotNull(message = "长临筛选不能为空")
    @Schema(description = "长临筛选：all / long / temp", required = true)
    private String therapyFilter;

    /** 计划发药截止时间。 */
    @Schema(description = "计划发药截止时间")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    private LocalDateTime queryDeadline;

    /**
     * 麻醉申请范围（BR-IP-SUM-018）：true=仅麻醉申请药品（方号 AA 前缀）；
     * false/空=排除麻醉申请药品。无类目 25 / 同单号池兼容。
     */
    @Schema(description = "麻醉申请范围：true=仅麻醉申请药品；false/空=排除麻醉申请药品")
    private Boolean anesthesiaApplyOnly;

    /**
     * 麻醉/手术工作站手麻科室可见性：true=按手麻科室收窄，不依赖护士病区岗。
     *
     * <p>普通护士站勿传；仅麻醉工作站发退药读侧与签发后自动汇总置 true。</p>
     */
    @Schema(description = "手麻工作站范围：true=按手麻科室可见")
    private Boolean surgeryAnesthWorkstationScope;
}
