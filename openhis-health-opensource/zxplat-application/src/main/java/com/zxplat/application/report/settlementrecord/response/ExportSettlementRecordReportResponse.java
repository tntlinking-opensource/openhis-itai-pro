/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 结算记录台账导出响应（IF-RPT-SSL-03）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "结算记录台账导出响应")
public class ExportSettlementRecordReportResponse {

    /** 下载文件名。 */
    @Schema(description = "文件名")
    private String fileName;

    /** MIME。 */
    @Schema(description = "Content-Type")
    private String contentType;

    /** xlsx 字节。 */
    @Schema(description = "文件内容")
    private byte[] body;

    /** 导出行数（含小计/合计伪行）。 */
    @Schema(description = "导出行数")
    private Integer rowCount;

    /** 结算行触顶 {@code EXPORT_MAX_ROWS} 时为 true。 */
    @Schema(description = "是否截断")
    private Boolean truncated;
}
