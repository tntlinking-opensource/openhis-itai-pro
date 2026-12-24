/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.document.dockind.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 新增或更新组织配置行命令（DM-CUS-016）。
 *
 * <p>配置页更新须带 {@code id} 且锁定种类编码；新建留给表单生成（须带 {@code docKindCode}）。</p>
 */
@Getter
@Setter
public class UpsertDocKindOrgCommand {

    /**
     * 配置行主键；有则更新（锁定 code），无则新建。
     */
    private Long id;

    /**
     * 组织主键（必填，{@code adm_organization.id}）。
     */
    private Long orgId;

    /**
     * 种类编码；新建必填且须 ∈ NursingDocKindEnum；更新时由领域忽略改码。
     */
    private String docKindCode;

    /**
     * 表单名称（必填；下拉展示）。
     */
    private String label;

    /**
     * UI 钥匙（可空；禁止路径 / {@code .vue}）。
     */
    private String uiKey;

    /**
     * 排序号；缺省 100。
     */
    private Integer sortNo;

    /**
     * 是否默认；缺省 false；true 时先清同组织其它默认。
     */
    private Boolean isDefault;

    /**
     * 启用标记；缺省 true。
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

    /**
     * 操作人医务人员主键（可空）。
     */
    private Long operatorId;
}
