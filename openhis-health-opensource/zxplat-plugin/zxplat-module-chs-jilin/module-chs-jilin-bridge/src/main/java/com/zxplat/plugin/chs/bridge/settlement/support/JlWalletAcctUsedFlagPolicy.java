/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.settlement.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.zxplat.plugin.chs.domain.share.enums.AcctUsedFlag;
import com.zxplat.plugin.chs.domain.share.support.AcctUsedFlagAdmdvsSupport;
import com.zxplat.plugin.chs.domain.share.support.AcctUsedFlagPolicy;
import com.zxplat.plugin.chs.domain.share.support.JlSetlExpContentSupport;

import java.math.BigDecimal;

/**
 * 吉林医保钱包共济主线：省内默认 0/1；省外预结算出站放开 3，再按回执反推 0/1/2/3。
 *
 * <p>由 {@code ChsBridgeAutoConfiguration} 以 {@code @ConditionalOnMissingBean} 注册；
 * 院点提供 {@link AcctUsedFlagPolicy} Bean 时本类不装配（国基删覆盖后即回落本主线）。</p>
 *
 * <p>历史调用方常把「默认用个账」写成显式 {@code 1}（挂号勾选等），省外不得再粘死在 1，
 * 否则预结算看不到钱包通道、正式结算也无法反推 2/3。</p>
 */
public class JlWalletAcctUsedFlagPolicy implements AcctUsedFlagPolicy {

    /**
     * 预结算出站前解析 {@code acct_used_flag}。
     *
     * <p>{@code 0} 原样保留（关个账重试）；显式 {@code 2}/{@code 3} 原样保留；
     * 空或历史默认 {@code 1} 按省内外判定（省外→{@code 3}，省内→{@code 1}）。</p>
     *
     * @param currentFlag     调用方已指定的标志；可空
     * @param insuplcAdmdvs   参保地医保区划
     * @param mdtrtareaAdmdvs 就医地医保区划
     * @return 非空出站码
     */
    @Override
    public String resolveForPreSettleOutbound(
            String currentFlag, String insuplcAdmdvs, String mdtrtareaAdmdvs) {
        String trimmed = trimOrEmpty(currentFlag);
        // Gate：关个账 / 明确不用 → 禁止改写成 3
        if (AcctUsedFlag.NO.getCode().equals(trimmed)) {
            return AcctUsedFlag.NO.getCode();
        }
        // Pre：调用方已显式要钱包通道 → 透传
        if (AcctUsedFlag.WALLET.getCode().equals(trimmed)
            || AcctUsedFlag.BOTH.getCode().equals(trimmed)) {
            return trimmed;
        }
        // Pre：省外（空或历史默认 1）→ 先放开个账+钱包，否则回执无钱包信号
        if (AcctUsedFlagAdmdvsSupport.isCrossProvince(insuplcAdmdvs, mdtrtareaAdmdvs)) {
            return AcctUsedFlag.BOTH.getCode();
        }
        // Asm：省内保持历史默认用个账
        return AcctUsedFlag.YES.getCode();
    }

    /**
     * 预结算回执后反推正式结算 {@code acct_used_flag}。
     *
     * <p>省内不扩 2/3。省外按个账/钱包回执信号四象限收窄；
     * 回执两边都无支出时<strong>保持出站标志</strong>，避免把成功的 {@code 3} 改成 {@code 0}
     * 导致正式结算与预结算试算路径不一致。</p>
     *
     * @param outboundFlag    本笔预结算实际出站标志
     * @param insuplcAdmdvs   参保地
     * @param mdtrtareaAdmdvs 就医地
     * @param acctPay         回执个人账户支出
     * @param othPay          回执其他支出（含电子钱包等）
     * @param expContent      回执扩展 JSON
     * @return 正式结算应上传的非空码
     */
    @Override
    public String refineAfterPreSettle(
            String outboundFlag,
            String insuplcAdmdvs,
            String mdtrtareaAdmdvs,
            BigDecimal acctPay,
            BigDecimal othPay,
            String expContent) {
        String outbound = trimOrEmpty(outboundFlag);
        // Gate：预结算已关个账 → 正式结算必须同传 0
        if (AcctUsedFlag.NO.getCode().equals(outbound)) {
            return AcctUsedFlag.NO.getCode();
        }
        // Pre：省内不按钱包扩码反推
        if (!AcctUsedFlagAdmdvsSupport.isCrossProvince(insuplcAdmdvs, mdtrtareaAdmdvs)) {
            return AcctUsedFlag.YES.getCode();
        }
        boolean hasWallet = this.hasWalletSignal(othPay, expContent);
        boolean hasPersonalAcct = this.hasPersonalAcctSignal(acctPay, expContent);
        // Asm：四象限收窄；双无则保持出站标志，稳住预结/正结一致
        if (hasPersonalAcct && hasWallet) {
            return AcctUsedFlag.BOTH.getCode();
        }
        if (hasPersonalAcct) {
            return AcctUsedFlag.YES.getCode();
        }
        if (hasWallet) {
            return AcctUsedFlag.WALLET.getCode();
        }
        if (isNotEmpty(outbound)) {
            return outbound;
        }
        return AcctUsedFlag.BOTH.getCode();
    }

    /**
     * 回执是否出现钱包支付信号。
     *
     * @param othPay     其他支出
     * @param expContent 扩展 JSON
     * @return 钱包相关金额为正时 true
     */
    private boolean hasWalletSignal(BigDecimal othPay, String expContent) {
        JlSetlExpContentSupport.Parsed parsed = JlSetlExpContentSupport.parse(expContent);
        // Pre：优先认 exp_content 钱包分项（平台若已拆）
        if (this.isPositive(parsed.wltPay()) || this.isPositive(parsed.wltAcctMulaidPay())) {
            return true;
        }
        // Asm：无扩展分项时用 oth_pay（含电子钱包等）兜底
        return this.isPositive(othPay);
    }

    /**
     * 回执是否出现本人个账（非纯钱包）支付信号。
     *
     * @param acctPay    个人账户支出（规范上可含钱包共济计入部分）
     * @param expContent 扩展 JSON
     * @return 扣减已知钱包分项后仍为正，或无钱包分项且 acct_pay 为正
     */
    private boolean hasPersonalAcctSignal(BigDecimal acctPay, String expContent) {
        if (!this.isPositive(acctPay)) {
            return false;
        }
        JlSetlExpContentSupport.Parsed parsed = JlSetlExpContentSupport.parse(expContent);
        BigDecimal walletInAcct = this.sumPositive(parsed.wltPay(), parsed.wltAcctMulaidPay());
        // Pre：能拆出钱包计入个账的部分 → 差额才算本人个账
        if (this.isPositive(walletInAcct)) {
            return acctPay.compareTo(walletInAcct) > 0;
        }
        // Asm：拆不出钱包分项时，acct_pay 视为个账（含共济）通道
        return true;
    }

    /**
     * 金额是否严格大于 0。
     *
     * @param amount 金额；可空
     * @return 非空且 &gt;0
     */
    private boolean isPositive(BigDecimal amount) {
        return amount != null && amount.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * 将正数金额相加（null/非正忽略）。
     *
     * @param first  第一项
     * @param second 第二项
     * @return 合计；皆非正时 ZERO
     */
    private BigDecimal sumPositive(BigDecimal first, BigDecimal second) {
        BigDecimal total = BigDecimal.ZERO;
        if (this.isPositive(first)) {
            total = total.add(first);
        }
        if (this.isPositive(second)) {
            total = total.add(second);
        }
        return total;
    }

    /**
     * 修剪标志；空则空串。
     *
     * @param flag 原始标志
     * @return trim 结果或空串
     */
    private static String trimOrEmpty(String flag) {
        if (isEmpty(flag)) {
            return "";
        }
        return flag.trim();
    }
}
