/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.response;

import com.zxplat.application.basic.dockind.dto.DocKindOptionDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingRecordViewModeOptionDto;
import com.zxplat.framework.core.application.dto.OptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * IF-IP-NRC-01：护理记录 Tab 页初始化响应。
 *
 * <p>单据种类字段与 AS-DOC-002 IF-DOC-KIND-01 同构，由服务端内联解析，避免前端双请求。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "护理记录页初始化响应")
public class LoadNurseStationNursingRecordInitResponse {

    /** 视图模式选项。 */
    @Schema(description = "视图模式选项")
    private List<NursingRecordViewModeOptionDto> viewModeOptions;

    /** 常用体征项选项。 */
    @Schema(description = "常用体征项选项")
    private List<OptionDto> vitalSignItemOptions;

    /** 意识状态下拉选项。 */
    @Schema(description = "意识状态下拉选项")
    private List<OptionDto> consciousnessOptions;

    /** 默认周区间说明。 */
    @Schema(description = "默认周区间说明")
    private String defaultWeekRangeDescription;

    /**
     * 有效单据种类 options 数量大于 1 时为 true（前端是否展示种类切换）。
     */
    @Schema(description = "是否启用单据种类切换")
    private Boolean docKindSwitchEnabled;

    /**
     * 默认单据种类编码；无法解析时回落 RECORD。
     */
    @Schema(description = "默认单据种类编码")
    private String defaultDocKind;

    /**
     * 当前组织启用的单据种类下拉（code/label/uiKey）。
     */
    @Schema(description = "单据种类选项")
    private List<DocKindOptionDto> docKindOptions;
}
