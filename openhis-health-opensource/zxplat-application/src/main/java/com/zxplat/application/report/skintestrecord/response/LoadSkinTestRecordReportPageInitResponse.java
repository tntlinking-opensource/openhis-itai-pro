/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.skintestrecord.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.SkinTestRecordReportConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 皮试记录报表页初始化响应（IF-RPT-STR-01）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "皮试记录报表页初始化响应")
public class LoadSkinTestRecordReportPageInitResponse {

    /** 默认窗起（可空；非权威，默认日期由前端组装）。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "默认开始时间（可空，前端控制）")
    private LocalDateTime defaultDateFrom;

    /** 默认窗止（可空；非权威，默认日期由前端组装）。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "默认结束时间（可空，前端控制）")
    private LocalDateTime defaultDateTo;

    /**
     * 默认就诊范围：{@link SkinTestRecordReportConstants#ENCOUNTER_SCOPE_ALL}。
     */
    @Schema(description = "默认门诊住院范围")
    private String defaultEncounterScope;

    /**
     * 默认临床结果筛：{@link SkinTestRecordReportConstants#CLINICAL_STATUS_ALL}。
     */
    @Schema(description = "默认临床结果筛")
    private String defaultClinicalStatusCode;

    /** 默认页大小。 */
    @Schema(description = "默认页大小")
    private Integer defaultPageSize;

    /** 门诊/住院范围下拉。 */
    @Schema(description = "门诊住院范围选项")
    private List<OptionDto> encounterScopeOptions = new ArrayList<>();

    /** 阴阳性下拉。 */
    @Schema(description = "临床结果选项")
    private List<OptionDto> clinicalStatusOptions = new ArrayList<>();
}
