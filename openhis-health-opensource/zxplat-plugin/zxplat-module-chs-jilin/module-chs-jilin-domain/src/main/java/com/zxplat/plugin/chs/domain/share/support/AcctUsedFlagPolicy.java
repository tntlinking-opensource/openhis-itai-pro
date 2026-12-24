/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.share.support;

import java.math.BigDecimal;

/**
 * {@code acct_used_flag} 解析策略（预结算出站默认值 + 回执反推正式结算码）。
 *
 * <p>吉林主线默认实现支持钱包共济扩码；院点可提供本接口 Bean 覆盖（例如国基仍只走 0/1），
 * 删除院点 Bean 后即回落主线。</p>
 */
public interface AcctUsedFlagPolicy {

    /**
     * 预结算出站前解析应上传的 {@code acct_used_flag}。
     *
     * @param currentFlag     调用方已显式指定的标志；可空
     * @param insuplcAdmdvs   参保地医保区划
     * @param mdtrtareaAdmdvs 就医地医保区划（合同 admVs）
     * @return 非空码值（0/1/2/3 之一，具体集合由实现决定）
     */
    String resolveForPreSettleOutbound(String currentFlag, String insuplcAdmdvs, String mdtrtareaAdmdvs);

    /**
     * 预结算回执后反推正式结算应带的 {@code acct_used_flag}。
     *
     * @param outboundFlag    本笔预结算实际出站标志
     * @param insuplcAdmdvs   参保地医保区划
     * @param mdtrtareaAdmdvs 就医地医保区划
     * @param acctPay         回执个人账户支出
     * @param othPay          回执其他支出（含电子钱包等）
     * @param expContent      回执扩展 JSON；可空
     * @return 正式结算应上传的非空码值
     */
    String refineAfterPreSettle(
        String outboundFlag,
        String insuplcAdmdvs,
        String mdtrtareaAdmdvs,
        BigDecimal acctPay,
        BigDecimal othPay,
        String expContent);
}
