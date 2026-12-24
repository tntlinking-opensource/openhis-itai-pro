/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.enums;

/**
 * 婚姻状态枚举（医保 {@code mrg_stas} / V1.6.8；持久化 code 为规范数字码）。
 */
public enum MaritalStatus implements EnumInterface {
    /** 未婚（mrg_stas=10）。 */
    UNMARRIED(0L, "10", "未婚", "", 10L),
    /** 已婚（mrg_stas=20）。 */
    MARRIED(0L, "20", "已婚", "", 20L),
    /** 初婚（mrg_stas=21）。 */
    FIRST_MARRIAGE(0L, "21", "初婚", "", 21L),
    /** 再婚（mrg_stas=22）。 */
    REMARRIAGE(0L, "22", "再婚", "", 22L),
    /** 复婚（mrg_stas=23）。 */
    RESTORED_MARRIAGE(0L, "23", "复婚", "", 23L),
    /** 丧偶（mrg_stas=30）。 */
    WIDOWED(0L, "30", "丧偶", "", 30L),
    /** 离婚（mrg_stas=40）。 */
    DIVORCED(0L, "40", "离婚", "", 40L),
    /** 未说明的婚姻状况（mrg_stas=90）。 */
    UNSPECIFIED(0L, "90", "未说明的婚姻状况", "", 90L);

    private final Long codeSystemId;
    private final String code;
    private final String display;
    private final String definition;
    private final Long sortOrder;

    /**
     * 枚举构造：绑定编码系统、持久化 code、展示名与排序。
     *
     * @param codeSystemId 编码系统主键占位
     * @param code         医保 mrg_stas 码
     * @param display      展示名
     * @param definition   定义说明
     * @param sortOrder    排序
     */
    MaritalStatus(Long codeSystemId, String code, String display, String definition, Long sortOrder) {
        this.codeSystemId = codeSystemId;
        this.code = code;
        this.display = display;
        this.definition = definition;
        this.sortOrder = sortOrder;
    }

    public Long getCodeSystemId() {
        return codeSystemId;
    }

    public String getCode() {
        return code;
    }

    public String getDisplay() {
        return display;
    }

    public String getDefinition() {
        return definition;
    }

    public Long getSortOrder() {
        return sortOrder;
    }
}
