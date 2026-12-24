/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.outpatientlog.response;

import com.zxplat.framework.core.application.dto.OptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 门诊日志报表页初始化响应（IF-RPT-OPL-01）。
 */
@Data
@Schema(description = "门诊日志报表页初始化响应")
public class LoadOutpatientLogReportPageInitResponse {

    /** 默认查询日起（yyyy-MM-dd，当日；BR-RPT-OPL-001）。 */
    @Schema(description = "默认查询日起")
    private String defaultDateFrom;

    /** 默认查询日止（yyyy-MM-dd，当日；BR-RPT-OPL-001）。 */
    @Schema(description = "默认查询日止")
    private String defaultDateTo;

    /** 默认分页大小。 */
    @Schema(description = "默认分页大小")
    private Integer defaultPageSize;

    /** 门诊挂号科室下拉。 */
    @Schema(description = "科室选项")
    private List<OptionDto> organizationOptions;

    /** 医生岗下拉（全院；前端可按科室级联）。 */
    @Schema(description = "医生选项")
    private List<OptionDto> practitionerOptions;
}
