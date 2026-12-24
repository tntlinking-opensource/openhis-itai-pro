/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.enums;

/**
 * ABO 血型枚举（医保 {@code blotype_abo} / V1.6.8；持久化 code 为规范数字码）。
 */
public enum BloodTypeAbo implements EnumInterface {
    /** A 型（blotype_abo=1）。 */
    A(0L, "1", "A型", "", 1L),
    /** B 型（blotype_abo=2）。 */
    B(0L, "2", "B型", "", 2L),
    /** O 型（blotype_abo=3）。 */
    O(0L, "3", "O型", "", 3L),
    /** AB 型（blotype_abo=4）。 */
    AB(0L, "4", "AB型", "", 4L),
    /** 不详（blotype_abo=5）。 */
    UNKNOWN(0L, "5", "不详", "", 5L),
    /** 未查（blotype_abo=9）。 */
    UNTESTED(0L, "9", "未查", "", 9L);

    private final Long codeSystemId;
    private final String code;
    private final String display;
    private final String definition;
    private final Long sortOrder;

    /**
     * 枚举构造：绑定编码系统、持久化 code、展示名与排序。
     *
     * @param codeSystemId 编码系统主键占位
     * @param code         医保 blotype_abo 码
     * @param display      展示名
     * @param definition   定义说明
     * @param sortOrder    排序
     */
    BloodTypeAbo(Long codeSystemId, String code, String display, String definition, Long sortOrder) {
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
