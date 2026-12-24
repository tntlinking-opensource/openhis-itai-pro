/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 门住结算记录报表页初始化响应（IF-RPT-SSL-01）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "门住结算记录报表页初始化响应")
public class LoadSettlementRecordReportPageInitResponse {

    /** 回显报表范围。 */
    @Schema(description = "报表范围 AMB/IMP")
    private String reportScope;

    /**
     * 默认日期起：可空；非权威（前端组装近一个月）。
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "默认日期起（非权威）")
    private LocalDateTime defaultDateFrom;

    /**
     * 默认日期止：可空；非权威。
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "默认日期止（非权威）")
    private LocalDateTime defaultDateTo;

    /** 默认页大小。 */
    @Schema(description = "默认页大小")
    private Integer defaultPageSize;

    /** 科室下拉。 */
    @Schema(description = "科室选项")
    private List<OptionDto> organizationOptions;

    /** 医生下拉。 */
    @Schema(description = "医生选项")
    private List<OptionDto> practitionerOptions;

    /** 费用性质下拉（自费/省医保/市医保；前端多选）。 */
    @Schema(description = "费用性质选项")
    private List<OptionDto> contractCategoryOptions;

    /** 人员类别下拉（职工/居民；前端多选）。 */
    @Schema(description = "人员类别选项")
    private List<OptionDto> insutypeGroupOptions;
}
