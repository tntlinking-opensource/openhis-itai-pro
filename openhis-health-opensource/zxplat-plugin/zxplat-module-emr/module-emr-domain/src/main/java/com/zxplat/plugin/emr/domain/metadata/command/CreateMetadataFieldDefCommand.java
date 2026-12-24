/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.metadata.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 新建元数据字段定义命令（DM-EMR-003）。
 * options/chsKeys 由应用层序列化为 JSON 字符串后再传入，领域层不解析 HTTP DTO。
 */
@Getter
@Setter
public class CreateMetadataFieldDefCommand {

    /** 字段键，插入后即纸面 conceptId；租户内唯一，创建后不可改。 */
    private String fieldKey;

    /** 侧栏/槽占位显示名。 */
    private String label;

    /** 值类型，默认 string。 */
    private String dataType;

    /** 新建文书时该槽默认可编辑。 */
    private Boolean editableDefault;

    /** 书写是否必填；空则领域默认 false。 */
    private Boolean required;

    /** 纸面槽是否允许删除（非删字段定义）；空则领域默认 true。 */
    private Boolean allowDelete;

    /** 纸面控件 text/date/datetime/select/multi_select；空则默认 text。 */
    private String controlType;

    /** 已序列化的静态选项 JSON 数组 [{code,label}]；可空。 */
    private String optionsJson;

    /** 已序列化的医保/抽取别名 JSON 数组 [{key,from}]；可空表示不参与上报。 */
    private String chsKeysJson;

    /** 取值源枚举名（CONST/SYSTEM/PATIENT 等），必填。 */
    private String valueSource;

    /** 上下文或 API 路径，依 valueSource。 */
    private String sourcePath;

    /** 已序列化的 source_config JSON；可空。 */
    private String sourceConfigJson;

    /** 无上下文时的默认值。 */
    private String defaultValue;

    /** 脱敏规则 code，默认 NONE。 */
    private String maskRule;

    /** 展示格式化模式。 */
    private String formatPattern;

    /** 排序序号，空则 0。 */
    private Integer sortOrder;

    /** 是否启用，空则 true。 */
    private Boolean enabled;

    /** 备注。 */
    private String remark;
}
