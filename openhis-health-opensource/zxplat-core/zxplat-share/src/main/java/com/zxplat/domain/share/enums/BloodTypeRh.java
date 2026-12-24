/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.enums;

/**
 * Rh 血型枚举（医保 {@code blotype_rh} / V1.6.8；持久化 code 为规范数字码）。
 */
public enum BloodTypeRh implements EnumInterface {
    /** Rh 阴性（blotype_rh=1）。 */
    NEGATIVE(0L, "1", "Rh阴性", "", 1L),
    /** Rh 阳性（blotype_rh=2）。 */
    POSITIVE(0L, "2", "Rh阳性", "", 2L),
    /** 不详（blotype_rh=3）。 */
    UNKNOWN(0L, "3", "不详", "", 3L),
    /** 未查（blotype_rh=4）。 */
    UNTESTED(0L, "4", "未查", "", 4L);

    private final Long codeSystemId;
    private final String code;
    private final String display;
    private final String definition;
    private final Long sortOrder;

    /**
     * 枚举构造：绑定编码系统、持久化 code、展示名与排序。
     *
     * @param codeSystemId 编码系统主键占位
     * @param code         医保 blotype_rh 码
     * @param display      展示名
     * @param definition   定义说明
     * @param sortOrder    排序
     */
    BloodTypeRh(Long codeSystemId, String code, String display, String definition, Long sortOrder) {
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
