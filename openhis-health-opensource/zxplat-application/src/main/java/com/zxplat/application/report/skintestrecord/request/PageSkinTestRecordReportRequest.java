/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.skintestrecord.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.SkinTestRecordReportConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 皮试记录报表明细分页请求（IF-RPT-STR-02）。
 */
@Data
@Accessors(chain = true)
@Schema(
    description = "皮试记录报表明细分页请求",
    requiredProperties = {"dateFrom", "dateTo", "encounterScope", "pageNo", "pageSize"})
public class PageSkinTestRecordReportRequest {

    /** 皮试开始时间窗起（含；锚 {@code recorded_date}）。 */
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
    @Schema(description = "门诊住院范围 ALL/AMB/IMP", requiredMode = Schema.RequiredMode.REQUIRED)
    private String encounterScope;

    /**
     * 临床结果筛：空或 {@link SkinTestRecordReportConstants#CLINICAL_STATUS_ALL} / active / inactive。
     */
    @Schema(description = "临床结果筛 ALL/active/inactive")
    private String clinicalStatusCode;

    /** 患者关键字：姓名/拼音/五笔/门诊住院号；空=不限。 */
    @Schema(description = "患者关键字")
    private String patientKeyword;

    /** 页码（1-based）。 */
    @NotNull(message = "页码不能为空")
    @Schema(description = "页码", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer pageNo;

    /** 页大小。 */
    @NotNull(message = "页大小不能为空")
    @Schema(description = "页大小", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer pageSize;
}
