/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.outpatientlog.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.framework.core.application.dto.ExcelExportColumnDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 门诊日志报表导出请求（IF-RPT-OPL-03；同筛选 + 院点列裁剪）。
 */
@Data
@Schema(description = "门诊日志报表导出请求")
public class ExportOutpatientLogReportRequest {

    /** 就诊业务日起（yyyy-MM-dd，闭区间）。 */
    @Schema(description = "业务日起（yyyy-MM-dd）", requiredMode = Schema.RequiredMode.REQUIRED)
    private String dateFrom;

    /** 就诊业务日止（yyyy-MM-dd，闭区间）。 */
    @Schema(description = "业务日止（yyyy-MM-dd）", requiredMode = Schema.RequiredMode.REQUIRED)
    private String dateTo;

    /** 挂号/就诊科室主键；空表示不按单科收窄。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "科室主键")
    private Long organizationId;

    /** 接诊医生主键（活动 ADMITTER）；空表示不按医生收窄。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "接诊医生主键")
    private Long practitionerId;

    /** 患者姓名关键字（姓名/拼音/五笔模糊）；空不收窄。 */
    @Schema(description = "患者姓名关键字（支持拼音）")
    private String patientNameKeyword;

    /** 身份证号模糊关键字；空不收窄。 */
    @Schema(description = "身份证号（模糊）")
    private String idCardLike;

    /** 初复诊码（1=初诊 / 0=复诊）；空不收窄。 */
    @Schema(description = "初复诊（1初诊/0复诊）")
    private String firstEnum;

    /**
     * 前端院点列裁剪；空则导出全部 {@code @Excel} 列（BR-RPT-OPL-004）。
     */
    @Schema(description = "导出列清单（页面可见列）")
    private List<ExcelExportColumnDto> exportColumns;
}
