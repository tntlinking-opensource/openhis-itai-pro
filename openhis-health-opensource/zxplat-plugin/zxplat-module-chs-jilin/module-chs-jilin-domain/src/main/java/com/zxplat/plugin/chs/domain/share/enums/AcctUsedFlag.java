/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.share.enums;

/**
 * 结算报文字段 {@code acct_used_flag}（个人账户 / 医保钱包使用标志）。
 *
 * <p>用于 2206/2207/2303/2304 预结算与正式结算入参。吉林钱包共济扩码后：
 * 省内参保省内就医主要使用 {@link #NO}/{@link #YES}（电子钱包默认支付、无需靠本字段分类）；
 * 省外参保省内就医可使用 {@link #WALLET}/{@link #BOTH}。</p>
 */
public enum AcctUsedFlag implements ChsCodeEnum {

    /** 不使用（code 0；省外语义：个账与钱包都不用） */
    NO("0", "不使用"),
    /** 使用个账（code 1；省内默认；省外语义：只使用个人账户） */
    YES("1", "使用"),
    /** 只使用钱包（code 2；仅省外参保省内就医） */
    WALLET("2", "使用钱包"),
    /** 钱包与个人账户都使用（code 3；仅省外参保省内就医；预结算出站默认放开） */
    BOTH("3", "钱包个人账户都使用");

    private final String code;
    private final String label;

    AcctUsedFlag(String code, String label) {
        this.code = code;
        this.label = label;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public String getLabel() {
        return label;
    }
}
