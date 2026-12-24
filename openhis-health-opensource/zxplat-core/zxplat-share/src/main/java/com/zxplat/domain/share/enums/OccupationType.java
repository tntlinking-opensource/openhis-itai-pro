/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.enums;

/**
 * 职业类型枚举（医保 {@code prfs} / V1.6.8；持久化 code 为规范数字码）。
 */
public enum OccupationType implements EnumInterface {
    /** 国家公务员（prfs=11）。 */
    STATE_CIVIL_SERVANT(0L, "11", "国家公务员", "", 11L),
    /** 专业技术人员（prfs=13）。 */
    PROFESSIONAL(0L, "13", "专业技术人员", "", 13L),
    /** 职员（prfs=17）。 */
    CLERK(0L, "17", "职员", "", 17L),
    /** 企业管理人员（prfs=21）。 */
    BUSINESS_MANAGER(0L, "21", "企业管理人员", "", 21L),
    /** 工人（prfs=24）。 */
    WORKER(0L, "24", "工人", "", 24L),
    /** 农民（prfs=27）。 */
    FARMER(0L, "27", "农民", "", 27L),
    /** 学生（prfs=31）。 */
    STUDENT(0L, "31", "学生", "", 31L),
    /** 现役军人（prfs=37）。 */
    ACTIVE_MILITARY(0L, "37", "现役军人", "", 37L),
    /** 自由职业者（prfs=51）。 */
    FREELANCER(0L, "51", "自由职业者", "", 51L),
    /** 个体经营者（prfs=54）。 */
    SELF_EMPLOYED(0L, "54", "个体经营者", "", 54L),
    /** 无业人员（prfs=70）。 */
    UNEMPLOYED(0L, "70", "无业人员", "", 70L),
    /** 退（离）休人员（prfs=80）。 */
    RETIREE(0L, "80", "退（离）休人员", "", 80L),
    /** 其他（prfs=90）。 */
    OTHER(0L, "90", "其他", "", 90L);

    private final Long codeSystemId;
    private final String code;
    private final String display;
    private final String definition;
    private final Long sortOrder;

    /**
     * 枚举构造：绑定编码系统、持久化 code、展示名与排序。
     *
     * @param codeSystemId 编码系统主键占位
     * @param code         医保 prfs 码
     * @param display      展示名
     * @param definition   定义说明
     * @param sortOrder    排序
     */
    OccupationType(Long codeSystemId, String code, String display, String definition, Long sortOrder) {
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
