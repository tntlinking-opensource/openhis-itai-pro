/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.framework.core.application.dto.ExcelExportColumnDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 结算记录台账导出请求（IF-RPT-SSL-03）。
 */
@Data
@Accessors(chain = true)
@Schema(
    description = "结算记录台账导出请求",
    requiredProperties = {"reportScope", "dateFrom", "dateTo"})
public class ExportSettlementRecordReportRequest {

    /** 报表范围：{@code AMB} / {@code IMP}。 */
    @NotNull(message = "报表范围不能为空")
    @Schema(description = "报表范围 AMB/IMP", requiredMode = Schema.RequiredMode.REQUIRED)
    private String reportScope;

    /** 结算时间窗起（含）。 */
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

    /** 患者关键字；空=不限。 */
    @Schema(description = "患者关键字")
    private String patientKeyword;

    /** 费用性质多选：自费/省医保/市医保；空=不限。 */
    @Schema(description = "费用性质码列表")
    private List<String> contractCategories;

    /** 人员类别多选：职工/居民；空=不限。 */
    @Schema(description = "人员类别码列表")
    private List<String> insutypeGroups;

    /** Excel 列裁剪；空=导出 DTO 全列。 */
    @Schema(description = "导出列")
    private List<ExcelExportColumnDto> exportColumns;
}
