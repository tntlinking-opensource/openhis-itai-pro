/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * IF-DOC-KIND-04：编辑组织配置请求（对齐 UpsertDocKindOrgCommand；配置页须带 id）。
 */
@Data
@Schema(description = "编辑单据种类组织配置请求")
public class UpsertDocKindOrgRequest {

    /**
     * 配置行主键（配置页必填）。
     */
    @Schema(description = "配置行主键")
    private Long id;

    /**
     * 组织主键（必填）。
     */
    @Schema(description = "组织主键")
    private Long orgId;

    /**
     * 种类编码（只读回显；更新时服务端忽略改码）。
     */
    @Schema(description = "种类编码（只读）")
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
     * 排序号；缺省 100。
     */
    @Schema(description = "排序号")
    private Integer sortNo;

    /**
     * 是否默认；缺省 false。
     */
    @Schema(description = "是否默认")
    private Boolean isDefault;

    /**
     * 启用标记；缺省 true。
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
