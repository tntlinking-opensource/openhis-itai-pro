/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.document.dockind.entity;

import com.zxplat.domain.share.constants.DocKindConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import com.zxplat.framework.core.domain.BaseAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * 单据种类组织配置实体（单表 {@code cus_kind_def_org}）。
 *
 * <p>对应 DM-CUS-016 / AS-BAS-CFG-002；表单生成写入，配置页编辑/启停。
 * 同组织至多一条有效 {@code isDefault=true}。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cus_kind_def_org")
public class DocKindOrgEntity extends BaseAuditedEntity {

    /**
     * 组织主键（{@code adm_organization.id}；医院根或科室）。
     */
    @Column(name = "org_id", nullable = false)
    private Long orgId;

    /**
     * 种类编码（与业务 {@code doc_kind} / {@code NursingDocKindEnum} 一致；配置页只读）。
     */
    @Column(name = "doc_kind_code", nullable = false, length = 32)
    private String docKindCode;

    /**
     * 表单名称（必填；下拉展示）。
     */
    @Column(name = "label", nullable = false, length = 64)
    private String label;

    /**
     * UI 钥匙（前端注册；禁止路径 / {@code .vue}）。
     */
    @Column(name = "ui_key", length = 64)
    private String uiKey;

    /**
     * 下拉排序号，升序；缺省 {@link DocKindConstants#DEFAULT_SORT_NO}。
     */
    @Column(name = "sort_no", nullable = false)
    private Integer sortNo;

    /**
     * 是否默认选中；同租户+组织有效启用行至多一条 true。
     */
    @Column(name = "is_default", nullable = false)
    private Boolean isDefault;

    /**
     * 组织侧启用开关；false 不进入 init options。
     */
    @Column(name = "enabled", nullable = false)
    private Boolean enabled;

    /**
     * 打印模板编码（可空）；空则纸面默认打印。
     */
    @Column(name = "print_template_code", length = 64)
    private String printTemplateCode;

    /**
     * 备注（可空）。
     */
    @Column(name = "remark", length = 256)
    private String remark;

    /**
     * 校验创建/更新必填字段（orgId / docKindCode / sortNo / isDefault / enabled）。
     *
     * @throws BusinessException 缺必填时
     */
    public void assertRequiredFields() {
        // 业务分支：缺组织无法挂到科室/医院根
        if (this.orgId == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "组织标识不能为空");
        }
        // 业务分支：缺种类编码无法对齐业务 doc_kind
        if (StringUtils.isEmpty(this.docKindCode)) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "单据种类编码不能为空");
        }
        // 业务分支：表单名称为下拉真源，禁止空
        if (StringUtils.isEmpty(this.label)) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "表单名称不能为空");
        }
        // 业务分支：排序号非空列
        if (this.sortNo == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "排序号不能为空");
        }
        // 业务分支：默认旗非空列
        if (this.isDefault == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "默认标记不能为空");
        }
        // 业务分支：启用旗非空列
        if (this.enabled == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "启用标记不能为空");
        }
    }

    /**
     * 清除本行默认标记（同组织切换默认时批量清旗用）。
     */
    public void clearDefaultFlag() {
        this.isDefault = Boolean.FALSE;
    }

    /**
     * 校验 uiKey 形态：空允许；非空时禁止路径分隔符与 {@code .vue}。
     *
     * @throws BusinessException 形态非法时
     */
    public void assertUiKeyShape() {
        // 业务分支：空 uiKey 允许，无需形态校验
        if (StringUtils.isEmpty(this.uiKey)) {
            return;
        }
        // 业务分支：含路径或 .vue 视为违规，拒绝入库
        if (this.uiKey.contains("/") || this.uiKey.contains("\\") || this.uiKey.contains(".vue")) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "UI 钥匙不能包含路径或 .vue 后缀");
        }
    }
}
