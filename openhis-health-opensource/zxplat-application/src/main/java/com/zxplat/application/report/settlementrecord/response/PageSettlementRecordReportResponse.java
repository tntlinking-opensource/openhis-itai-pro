/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.response;

import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportAmountBlockDto;
import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportRowDto;
import com.zxplat.framework.core.application.dto.PagedResult;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 结算记录台账分页响应（IF-RPT-SSL-02）。
 *
 * <p>{@link #footer} 为当前筛选<strong>全窗</strong>结算行（工伤排除后）代数和，与翻页无关；
 * 不含小计伪行重复加计。导出表尾 {@code TOTAL} 同口径。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "结算记录台账分页响应")
public class PageSettlementRecordReportResponse extends PagedResult<SettlementRecordReportRowDto> {

    /**
     * 页脚合计：当前筛选全窗结算行金额代数和（不含小计伪行；与翻页无关）。
     */
    @Schema(description = "页脚合计（当前筛选全窗结算行）")
    private SettlementRecordReportAmountBlockDto footer;
}
