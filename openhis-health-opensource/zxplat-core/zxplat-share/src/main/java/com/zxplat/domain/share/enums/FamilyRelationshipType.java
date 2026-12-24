/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.enums;

/**
 * 家庭/联系人关系枚举（医保 {@code patn_rlts}；持久化 code 为规范数字码）。
 *
 * <p>仅覆盖常用子集；完整表见术语 {@code patn_rlts} / 前端 {@code CONER_RLTS_OPTIONS}。</p>
 */
public enum FamilyRelationshipType implements EnumInterface {
    /** 本人（patn_rlts=01）。 */
    SELF(0L, "01", "本人", "", 1L),
    /** 户主（patn_rlts=02）。 */
    HOUSEHOLDER(0L, "02", "户主", "", 2L),
    /** 配偶（patn_rlts=10）。 */
    SPOUSE(0L, "10", "配偶", "", 10L),
    /** 夫（patn_rlts=11）。 */
    HUSBAND(0L, "11", "夫", "", 11L),
    /** 妻（patn_rlts=12）。 */
    WIFE(0L, "12", "妻", "", 12L),
    /** 子（patn_rlts=20）。 */
    SON(0L, "20", "子", "", 20L),
    /** 女（patn_rlts=30）。 */
    DAUGHTER(0L, "30", "女", "", 30L),
    /** 父母（patn_rlts=50）。 */
    PARENTS(0L, "50", "父母", "", 50L),
    /** 父亲（patn_rlts=51）。 */
    FATHER(0L, "51", "父亲", "", 51L),
    /** 母亲（patn_rlts=52）。 */
    MOTHER(0L, "52", "母亲", "", 52L),
    /** 兄、弟、姐、妹（patn_rlts=70）。 */
    SIBLINGS(0L, "70", "兄、弟、姐、妹", "", 70L),
    /** 其他（patn_rlts=80）。 */
    OTHER_RELATIVES(0L, "80", "其他", "", 80L),
    /** 非亲属（patn_rlts=99）。 */
    NON_RELATIVE(0L, "99", "非亲属", "", 99L);

    private final Long codeSystemId;
    private final String code;
    private final String display;
    private final String definition;
    private final Long sortOrder;

    /**
     * 枚举构造：绑定编码系统、持久化 code、展示名与排序。
     *
     * @param codeSystemId 编码系统主键占位
     * @param code         医保 patn_rlts 码
     * @param display      展示名
     * @param definition   定义说明
     * @param sortOrder    排序
     */
    FamilyRelationshipType(Long codeSystemId, String code, String display, String definition, Long sortOrder) {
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
