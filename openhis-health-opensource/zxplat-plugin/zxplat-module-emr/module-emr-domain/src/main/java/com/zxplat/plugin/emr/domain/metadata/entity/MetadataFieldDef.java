/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.metadata.entity;

import com.zxplat.framework.core.domain.BaseAuditedEntity;
import com.zxplat.framework.core.domain.IMultiTenant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 元数据字段定义。表 emr_metadata_field_def。
 */
@Getter
@Setter
@Entity
@Table(name = "emr_metadata_field_def")
public class MetadataFieldDef extends BaseAuditedEntity implements IMultiTenant {

    /** 字段键；插入后 = 纸面 conceptId；租户内唯一，创建后不可改。 */
    @NotBlank
    @Size(max = 64)
    @Column(name = "field_key", length = 64, nullable = false)
    private String fieldKey;

    /** 人类可读名（侧栏、槽占位）。 */
    @NotBlank
    @Size(max = 128)
    @Column(name = "label", length = 128, nullable = false)
    private String label;

    /** 值类型，默认 string；与纸面控件 controlType 分离。 */
    @Size(max = 16)
    @Column(name = "data_type", length = 16, nullable = false)
    private String dataType = "string";

    /** 新建文书时该槽默认可编辑。 */
    @Column(name = "editable_default", nullable = false)
    private Boolean editableDefault = Boolean.TRUE;

    /** 书写时是否必填。 */
    @Column(name = "is_required", nullable = false)
    private Boolean required = Boolean.FALSE;

    /** 纸面槽是否允许删除（非删除字段定义）。 */
    @Column(name = "allow_delete", nullable = false)
    private Boolean allowDelete = Boolean.TRUE;

    /**
     * 纸面控件类型：text / date / datetime / select / multi_select。
     * 与 dataType（值类型）分离；select/multi_select 落盘须可同时取 label+code。
     */
    @Size(max = 32)
    @Column(name = "control_type", length = 32, nullable = false)
    private String controlType = "text";

    /** 静态预设选项 JSON 数组，如 [{"code":"1","label":"男"}]；动态选项运行时灌入。 */
    @Column(name = "options_json", columnDefinition = "TEXT")
    private String optionsJson;

    /**
     * 医保/对外抽取别名 JSON 数组，如 [{"key":"adminfo_mdtrtsn","from":"label"}]。
     * 纸面仍绑 fieldKey；改本列不刷病历。空表示不参与上报/抽取。
     */
    @Column(name = "chs_keys_json", columnDefinition = "TEXT")
    private String chsKeysJson;

    /** 取值源 code，与 MetadataValueSource 枚举名对齐。 */
    @NotBlank
    @Size(max = 32)
    @Column(name = "value_source", length = 32, nullable = false)
    private String valueSource;

    /** 上下文路径或 API 路径（依 valueSource）。 */
    @Size(max = 256)
    @Column(name = "source_path", length = 256)
    private String sourcePath;

    /** 来源扩展 JSON 配置。 */
    @Column(name = "source_config", columnDefinition = "TEXT")
    private String sourceConfig;

    /** 无上下文时的默认值。 */
    @Size(max = 512)
    @Column(name = "default_value", length = 512)
    private String defaultValue;

    /** 脱敏规则，默认 NONE。 */
    @Size(max = 32)
    @Column(name = "mask_rule", length = 32, nullable = false)
    private String maskRule = "NONE";

    /** 展示格式化模式。 */
    @Size(max = 64)
    @Column(name = "format_pattern", length = 64)
    private String formatPattern;

    /** 侧栏/列表排序。 */
    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    /** 是否启用；停用后侧栏不可插。 */
    @Column(name = "is_enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;

    /** 备注。 */
    @Size(max = 512)
    @Column(name = "remark", length = 512)
    private String remark;
}
