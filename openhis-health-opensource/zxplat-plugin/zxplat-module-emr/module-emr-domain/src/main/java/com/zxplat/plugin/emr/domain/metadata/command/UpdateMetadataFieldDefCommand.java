/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.metadata.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 更新元数据字段定义命令（DM-EMR-003）；fieldKey 不可改。
 * 带 Specified 标志的字段允许显式清空（传空数组/空串）。
 */
@Getter
@Setter
public class UpdateMetadataFieldDefCommand {

    /** 主键，必填。 */
    private Long id;

    /** 显示名；null 表示不改。 */
    private String label;

    /** 值类型；null 表示不改。 */
    private String dataType;

    /** 新建文书时默认可编辑；null 表示不改。 */
    private Boolean editableDefault;

    /** 书写是否必填；null 表示不改。 */
    private Boolean required;

    /** 纸面槽是否允许删除；null 表示不改。 */
    private Boolean allowDelete;

    /** 纸面控件；null 表示不改。 */
    private String controlType;

    /** 静态选项 JSON；仅当 {@link #optionsJsonSpecified} 为 true 时写入。 */
    private String optionsJson;

    /** true 时覆盖 options_json（含清空）。 */
    private boolean optionsJsonSpecified;

    /** chsKeys JSON；仅当 {@link #chsKeysJsonSpecified} 为 true 时写入。 */
    private String chsKeysJson;

    /** true 时覆盖 chs_keys_json（含清空）；改此项不刷病历。 */
    private boolean chsKeysJsonSpecified;

    /** 取值源；null 表示不改。 */
    private String valueSource;

    /** 来源路径；仅当 {@link #sourcePathSpecified} 为 true 时写入。 */
    private String sourcePath;

    /** true 时覆盖 source_path（含清空）。 */
    private boolean sourcePathSpecified;

    /** source_config JSON；仅当 {@link #sourceConfigSpecified} 为 true 时写入。 */
    private String sourceConfigJson;

    /** true 时覆盖 source_config（含清空）。 */
    private boolean sourceConfigSpecified;

    /** 默认值；仅当 {@link #defaultValueSpecified} 为 true 时写入。 */
    private String defaultValue;

    /** true 时覆盖 default_value（含清空）。 */
    private boolean defaultValueSpecified;

    /** 脱敏规则；null 表示不改。 */
    private String maskRule;

    /** 展示格式；null 表示不改。 */
    private String formatPattern;

    /** 排序；null 表示不改。 */
    private Integer sortOrder;

    /** 启用；null 表示不改。 */
    private Boolean enabled;

    /** 备注；仅当 {@link #remarkSpecified} 为 true 时写入。 */
    private String remark;

    /** true 时覆盖 remark（含清空）。 */
    private boolean remarkSpecified;
}
