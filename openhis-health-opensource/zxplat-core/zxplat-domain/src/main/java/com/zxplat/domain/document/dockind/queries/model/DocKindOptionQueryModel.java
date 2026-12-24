/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.document.dockind.queries.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 组织配置下拉项读模型（{@code listEnabledOptionsByOrgId} 出参；DM-CUS-016）。
 *
 * <p>单表后 {@code label}/{@code uiKey} 直接取自 {@code cus_kind_def_org}，不再回落平台定义。</p>
 */
@Getter
@Setter
public class DocKindOptionQueryModel {

    /**
     * 业务单据种类编码（{@code cus_kind_def_org.doc_kind_code}）。
     */
    private String code;

    /**
     * 表单名称（下拉展示；对应 {@code label}）。
     */
    private String label;

    /**
     * 前端注册钥匙（可空）。
     */
    private String uiKey;

    /**
     * 组织侧排序号。
     */
    private Integer sortNo;

    /**
     * 是否默认选中。
     */
    private Boolean isDefault;

    /**
     * 打印模板编码（可空）。
     */
    private String printTemplateCode;
}
