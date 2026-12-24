/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.metadata.constants;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * 元数据字段定义（DM-EMR-003）字面量：纸面控件、chsKeys.from、fieldKey 格式。
 */
public final class MetadataFieldDefConstants {

    /** fieldKey：字母开头，仅字母数字下划线，长度 2～64。 */
    public static final Pattern FIELD_KEY_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{1,63}$");

    /** 值类型默认：字符串。 */
    public static final String DATA_TYPE_STRING = "string";

    /** 脱敏默认：不脱敏。 */
    public static final String MASK_RULE_NONE = "NONE";

    /** 纸面控件：单行/多行文本。 */
    public static final String CONTROL_TYPE_TEXT = "text";

    /** 纸面控件：日期。 */
    public static final String CONTROL_TYPE_DATE = "date";

    /** 纸面控件：日期时间。 */
    public static final String CONTROL_TYPE_DATETIME = "datetime";

    /** 纸面控件：单选；落盘须可同时取 label+code。 */
    public static final String CONTROL_TYPE_SELECT = "select";

    /** 纸面控件：多选；落盘须可同时取 label+code。 */
    public static final String CONTROL_TYPE_MULTI_SELECT = "multi_select";

    /** 合法纸面控件集合。 */
    public static final Set<String> CONTROL_TYPES = Set.of(
            CONTROL_TYPE_TEXT,
            CONTROL_TYPE_DATE,
            CONTROL_TYPE_DATETIME,
            CONTROL_TYPE_SELECT,
            CONTROL_TYPE_MULTI_SELECT);

    /** chsKeys JSON 项：医保/抽取目标名。 */
    public static final String CHS_ITEM_KEY = "key";

    /** chsKeys JSON 项：取码或取名。 */
    public static final String CHS_ITEM_FROM = "from";

    /** 选项 JSON 项：编码。 */
    public static final String OPTION_CODE = "code";

    /** 选项 JSON 项：显示名。 */
    public static final String OPTION_LABEL = "label";

    /** chsKeys.from：写入医保编码列。 */
    public static final String CHS_FROM_CODE = "code";

    /** chsKeys.from：写入医保名称列。 */
    public static final String CHS_FROM_LABEL = "label";

    /** 4701 入院信息节点名（单行）；chsKeys.key 形如 {@code adminfo_mdtrtsn}，首个下划线前为节点名。 */
    public static final String CHS_NODE_ADMINFO = "adminfo";

    /** 4701 多行节点名集合：诊断 / 病程 / 手术 / 抢救 / 死亡 / 出院小结。 */
    public static final Set<String> CHS_MULTI_ROW_NODES = Set.of(
            "diseinfo", "coursrinfo", "oprninfo", "rescinfo", "dieinfo", "dscginfo");

    private MetadataFieldDefConstants() {
    }
}
