/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.settlement.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;

import com.zxplat.plugin.chs.domain.share.enums.AcctUsedFlag;
import org.springframework.stereotype.Component;

/**
 * 预/正式结算：共济个账查询失败时的关个账重试判定。
 *
 * <p>省平台在 {@code acct_used_flag=1} 时会查家庭共济账户；个别参保人共济侧数据异常会报
 * {@code iptPsnSetlMgtBO_3305}「查询共济账户余额时报错：未查询到人员参保信息」，
 * 而本人 1101 参保与费用上传均正常。此时关个账（{@code acct_used_flag=0}）再打一笔，
 * 可先过统筹试算；个账余额本为 0 的居民不受影响。</p>
 */
@Component
public class ChsMutualAidAcctFallbackSupport {

    /**
     * 是否为「查共济账户余额失败 / 未查到人员参保信息」类平台失败。
     *
     * @param ex 平台或业务异常
     * @return 命中共济查询失败时 true
     */
    public boolean isMutualAidAcctQueryFailed(RuntimeException ex) {
        // Gate：无异常不可判
        if (ex == null) {
            return false;
        }
        String msg = ex.getMessage();
        // Gate：无文案不可判
        if (isEmpty(msg)) {
            return false;
        }
        // Pre：省平台固定错误码（共济/待遇检查）
        if (msg.contains("iptPsnSetlMgtBO_3305") || msg.contains("PsnSetlMgtBO_3305")) {
            return true;
        }
        // Pre：文案变体——共济账户 + 参保信息
        if (msg.contains("共济账户") && msg.contains("参保信息")) {
            return true;
        }
        // Asm：查询共济账户余额时报错（与 HospSettBO_399 常同框）
        return msg.contains("查询共济账户余额时报错");
    }

    /**
     * 当前报文是否仍会启用个账/钱包通道（含空值：组装器默认启用）。
     *
     * @param currentAcctUsedFlag 上下文中的账户使用标志；可空
     * @return 空或非 {@link AcctUsedFlag#NO}（含 1/2/3）时 true
     */
    public boolean isAcctUsedEnabled(String currentAcctUsedFlag) {
        // Gate：空 → 组装默认启用账户类通道
        if (isEmpty(currentAcctUsedFlag)) {
            return true;
        }
        // Gate：仅 0 视为已关闭；1/2/3 均可触发共济查询失败后的关账重试
        return !AcctUsedFlag.NO.getCode().equals(currentAcctUsedFlag.trim());
    }

    /**
     * 共济查询失败且当前仍启个账时，允许关个账重试一次。
     *
     * @param currentAcctUsedFlag 当前个账标志
     * @param ex                  本轮平台异常
     * @return 应关个账重试时 true
     */
    public boolean shouldRetryWithoutAcct(String currentAcctUsedFlag, RuntimeException ex) {
        // Gate：非共济类失败不改标志
        if (!this.isMutualAidAcctQueryFailed(ex)) {
            return false;
        }
        // Gate：本已关个账则不再重试，避免死循环
        return this.isAcctUsedEnabled(currentAcctUsedFlag);
    }
}
