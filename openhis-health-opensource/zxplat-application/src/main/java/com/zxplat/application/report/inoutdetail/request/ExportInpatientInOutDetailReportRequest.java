/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.inoutdetail.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientInOutDetailReportConstants;
import com.zxplat.framework.core.application.dto.ExcelExportColumnDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 住院患者入出明细报表导出请求（IF-RPT-IOE-03）。
 */
@Data
@Accessors(chain = true)
@Schema(
    description = "住院患者入出明细报表导出请求",
    requiredProperties = {"dateFrom", "dateTo", "movementStatus"})
public class ExportInpatientInOutDetailReportRequest {

    /** 业务时间窗起（含）。 */
    @NotNull(message = "开始时间不能为空")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime dateFrom;

    /** 业务时间窗止（含）。 */
    @NotNull(message = "结束时间不能为空")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime dateTo;

    /**
     * 入出状态：{@link InpatientInOutDetailReportConstants#MOVEMENT_STATUS_ALL} 等。
     */
    @NotNull(message = "入出状态不能为空")
    @Schema(description = "入出状态 ALL/ADMISSION/DISCHARGE", requiredMode = Schema.RequiredMode.REQUIRED)
    private String movementStatus;

    /**
     * 是否死亡三态：{@code true}=仅主档已标记死亡；{@code false}=仅非死亡；{@code null}=不限。
     */
    @Schema(description = "true=是；false=否；空=全部")
    private Boolean deceasedOnly;

    /** 入院科室主键；空=不限。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "入院科室主键")
    private Long organizationId;

    /** 入院病区位置主键；空=不限。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "入院病区位置主键")
    private Long wardLocationId;

    /**
     * 前端下发的导出列；空则导出全部 {@code @Excel} 列。
     */
    @Schema(description = "导出列清单（页面可见列）")
    private List<ExcelExportColumnDto> exportColumns;
}
