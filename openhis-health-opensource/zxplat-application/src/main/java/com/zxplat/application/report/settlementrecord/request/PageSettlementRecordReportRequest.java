/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 结算记录台账分页请求（IF-RPT-SSL-02）。
 */
@Data
@Accessors(chain = true)
@Schema(
    description = "结算记录台账分页请求",
    requiredProperties = {"reportScope", "dateFrom", "dateTo", "pageNo", "pageSize"})
public class PageSettlementRecordReportRequest {

    /** 报表范围：{@code AMB} / {@code IMP}。 */
    @NotNull(message = "报表范围不能为空")
    @Schema(description = "报表范围 AMB/IMP", requiredMode = Schema.RequiredMode.REQUIRED)
    private String reportScope;

    /** 结算时间窗起（含；锚 {@code bill_date}）。 */
    @NotNull(message = "开始时间不能为空")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "结算时间起", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime dateFrom;

    /** 结算时间窗止（含）。 */
    @NotNull(message = "结束时间不能为空")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "结算时间止", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime dateTo;

    /** 就诊科室（多选）；空=不限。 */
    @Schema(description = "就诊科室主键列表")
    private List<Long> organizationIds;

    /** 医生；空=不限。 */
    @Schema(description = "医生主键")
    private Long practitionerId;

    /** 患者关键字：姓名/拼音/五笔/门诊或住院号；空=不限。 */
    @Schema(description = "患者关键字")
    private String patientKeyword;

    /** 费用性质多选：自费/省医保/市医保；空=不限。 */
    @Schema(description = "费用性质码列表")
    private List<String> contractCategories;

    /** 人员类别多选：职工/居民；空=不限。 */
    @Schema(description = "人员类别码列表")
    private List<String> insutypeGroups;

    /** 页码（1-based）。 */
    @NotNull(message = "页码不能为空")
    @Schema(description = "页码", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer pageNo;

    /** 页大小。 */
    @NotNull(message = "页大小不能为空")
    @Schema(description = "页大小", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer pageSize;
}
