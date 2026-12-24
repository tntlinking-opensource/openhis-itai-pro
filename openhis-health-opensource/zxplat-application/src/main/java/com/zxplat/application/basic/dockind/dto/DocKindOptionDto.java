/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 单据种类下拉选项 DTO（与护理 init / IF-DOC-KIND-01 同构）。
 */
@Data
@Schema(description = "单据种类下拉选项")
public class DocKindOptionDto {

    /**
     * 业务种类编码（落库 doc_kind）。
     */
    @Schema(description = "种类编码")
    private String code;

    /**
     * 表单名称（下拉展示；来自 {@code cus_kind_def_org.label}）。
     */
    @Schema(description = "表单名称")
    private String label;

    /**
     * 前端组件注册钥匙（可空）。
     */
    @Schema(description = "UI 钥匙")
    private String uiKey;

    /**
     * 打印模板编码（可空）。
     */
    @Schema(description = "打印模板编码")
    private String printTemplateCode;
}
