/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.enums;

import com.zxplat.domain.share.utils.EnumUtil;

import lombok.Getter;

/**
 * 收费折扣套餐方案（DM-CUS-016；落库 {@code scheme_enum}）。
 *
 * <p>固定类须配置折扣率或金额；自由类由款员在收款时决定，配置行不填值。</p>
 */
@Getter
public enum ChargeDiscountScheme implements EnumInterface {

    /** 固定折扣：配置行必填 {@code discount_rate}。 */
    FIXED_RATE(0L, "FIXED_RATE", "固定折扣", "配置写死折率，收款直接带出", 1L),
    /** 自由折扣：配置行折扣率必须空，款员定率。 */
    FREE_RATE(0L, "FREE_RATE", "自由折扣", "仅圈定范围，款员收款时选折", 2L),
    /** 固定金额：配置行必填 {@code discount_amount}。 */
    FIXED_AMOUNT(0L, "FIXED_AMOUNT", "固定金额", "配置写死优惠金额", 3L),
    /** 自由金额：配置行金额必须空，款员填金额。 */
    FREE_AMOUNT(0L, "FREE_AMOUNT", "自由金额", "仅圈定范围，款员收款时填金额", 4L);

    private final Long codeSystemId;
    private final String code;
    private final String display;
    private final String definition;
    private final Long sortOrder;

    /**
     * 枚举构造：绑定持久化 code 与展示名。
     *
     * @param codeSystemId 编码系统（本枚举未挂术语时可 0）
     * @param code         落库 code
     * @param display      展示名
     * @param definition   定义说明
     * @param sortOrder    排序
     */
    ChargeDiscountScheme(Long codeSystemId, String code, String display, String definition, Long sortOrder) {
        this.codeSystemId = codeSystemId;
        this.code = code;
        this.display = display;
        this.definition = definition;
        this.sortOrder = sortOrder;
    }

    /**
     * 按持久化 code 解析；未命中返回 {@code null}。
     *
     * @param code {@code scheme_enum} 值
     * @return 枚举项或 null
     */
    public static ChargeDiscountScheme fromCode(String code) {
        return EnumUtil.fromCode(ChargeDiscountScheme.class, code);
    }

    /**
     * 是否固定折扣方案（须填折扣率）。
     *
     * @return true 表示固定折扣
     */
    public boolean requiresDiscountRate() {
        return this == FIXED_RATE;
    }

    /**
     * 是否固定金额方案（须填优惠金额）。
     *
     * @return true 表示固定金额
     */
    public boolean requiresDiscountAmount() {
        return this == FIXED_AMOUNT;
    }
}
