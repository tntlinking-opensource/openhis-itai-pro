/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 单据种类组织配置维护行 DTO。
 */
@Data
@Schema(description = "单据种类组织配置")
public class DocKindOrgDto {

    /**
     * 配置行主键。
     */
    @Schema(description = "主键")
    private Long id;

    /**
     * 组织主键。
     */
    @Schema(description = "组织主键")
    private Long orgId;

    /**
     * 组织显示名（列表展示用；由 App 批量回填，非落库列）。
     */
    @Schema(description = "组织显示名")
    private String orgName;

    /**
     * 种类编码（只读）。
     */
    @Schema(description = "种类编码")
    private String docKindCode;

    /**
     * 表单名称（必填）。
     */
    @Schema(description = "表单名称")
    private String label;

    /**
     * UI 钥匙（可空）。
     */
    @Schema(description = "UI 钥匙")
    private String uiKey;

    /**
     * 排序号。
     */
    @Schema(description = "排序号")
    private Integer sortNo;

    /**
     * 是否默认。
     */
    @Schema(description = "是否默认")
    private Boolean isDefault;

    /**
     * 是否启用。
     */
    @Schema(description = "是否启用")
    private Boolean enabled;

    /**
     * 打印模板编码（可空）。
     */
    @Schema(description = "打印模板编码")
    private String printTemplateCode;

    /**
     * 备注（可空）。
     */
    @Schema(description = "备注")
    private String remark;
}
