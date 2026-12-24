/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 门住结算记录报表页初始化请求（IF-RPT-SSL-01）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "门住结算记录报表页初始化请求", requiredProperties = {"reportScope"})
public class LoadSettlementRecordReportPageInitRequest {

    /**
     * 报表范围：{@code AMB} 门诊结算记录统计；{@code IMP} 出院病人费用统计。
     */
    @NotBlank(message = "报表范围不能为空")
    @Schema(description = "报表范围 AMB/IMP", requiredMode = Schema.RequiredMode.REQUIRED)
    private String reportScope;
}
