/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.outpatientlog.response;

import com.zxplat.application.report.outpatientlog.dto.OutpatientLogReportRowDto;
import com.zxplat.framework.core.application.dto.PagedResult;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 门诊日志报表明细分页响应（IF-RPT-OPL-02）。
 *
 * <p>{@link PagedResult} 承载 total/content；契约字段 {@code rows} 与 content 同源，由 Mapper 同步写入。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "门诊日志报表明细分页响应")
public class PageOutpatientLogReportResponse extends PagedResult<OutpatientLogReportRowDto> {
}
