/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.skintestrecord.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.SkinTestRecordReportConstants;
import com.zxplat.framework.core.application.dto.ExcelExportColumnDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 皮试记录报表导出请求（IF-RPT-STR-03）。
 */
@Data
@Accessors(chain = true)
@Schema(
    description = "皮试记录报表导出请求",
    requiredProperties = {"dateFrom", "dateTo", "encounterScope"})
public class ExportSkinTestRecordReportRequest {

    /** 皮试开始时间窗起（含）。 */
    @NotNull(message = "开始时间不能为空")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime dateFrom;

    /** 皮试开始时间窗止（含）。 */
    @NotNull(message = "结束时间不能为空")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime dateTo;

    /**
     * 就诊范围：{@link SkinTestRecordReportConstants#ENCOUNTER_SCOPE_ALL} / AMB / IMP。
     */
    @NotNull(message = "门诊住院范围不能为空")
    @Schema(description = "门诊住院范围", requiredMode = Schema.RequiredMode.REQUIRED)
    private String encounterScope;

    /** 临床结果筛；空或 ALL=不限。 */
    @Schema(description = "临床结果筛")
    private String clinicalStatusCode;

    /** 患者关键字；空=不限。 */
    @Schema(description = "患者关键字")
    private String patientKeyword;

    /**
     * 前端下发的导出列；空则导出全部 {@code @Excel} 列。
     */
    @Schema(description = "导出列清单（页面可见列）")
    private List<ExcelExportColumnDto> exportColumns;
}
