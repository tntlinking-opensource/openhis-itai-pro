/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.document.dockind.queries.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 单据种类组织配置维护分页行读模型（管理端 {@code pageOrgEnablements}；DM-CUS-016）。
 */
@Getter
@Setter
public class DocKindOrgPageItemQueryModel {

    /**
     * 配置行主键。
     */
    private Long id;

    /**
     * 组织主键（{@code adm_organization.id}）。
     */
    private Long orgId;

    /**
     * 种类编码（配置页只读）。
     */
    private String docKindCode;

    /**
     * 表单名称（必填；下拉展示）。
     */
    private String label;

    /**
     * UI 钥匙（可空）。
     */
    private String uiKey;

    /**
     * 排序号。
     */
    private Integer sortNo;

    /**
     * 是否默认选中。
     */
    private Boolean isDefault;

    /**
     * 是否启用；false 不进入护理 init options。
     */
    private Boolean enabled;

    /**
     * 打印模板编码（可空）。
     */
    private String printTemplateCode;

    /**
     * 备注（可空）。
     */
    private String remark;
}
