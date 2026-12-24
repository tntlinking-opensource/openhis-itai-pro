/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.response;

import com.zxplat.application.basic.dockind.dto.DocKindOptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * IF-DOC-KIND-01：按组织解析启用 options 响应。
 */
@Data
@Schema(description = "按组织解析单据种类 options 响应")
public class ListDocKindOptionsByOrgResponse {

    /**
     * 有效 options 数量大于 1 时为 true（前端是否展示种类切换）。
     */
    @Schema(description = "是否启用种类切换")
    private Boolean docKindSwitchEnabled;

    /**
     * 默认种类编码；可空，调用方可回落 RECORD。
     */
    @Schema(description = "默认种类编码")
    private String defaultDocKind;

    /**
     * 启用种类下拉项。
     */
    @Schema(description = "种类选项")
    private List<DocKindOptionDto> docKindOptions;
}
