/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.skintestrecord.response;

import com.zxplat.application.report.skintestrecord.dto.SkinTestRecordReportRowDto;
import com.zxplat.framework.core.application.dto.PagedResult;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 皮试记录报表明细分页响应（IF-RPT-STR-02）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "皮试记录报表明细分页响应")
public class PageSkinTestRecordReportResponse extends PagedResult<SkinTestRecordReportRowDto> {
}
