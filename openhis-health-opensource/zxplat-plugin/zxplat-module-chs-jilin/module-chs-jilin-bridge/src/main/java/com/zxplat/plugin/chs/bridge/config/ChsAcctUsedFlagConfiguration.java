/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.config;

import com.zxplat.plugin.chs.bridge.settlement.support.JlWalletAcctUsedFlagPolicy;
import com.zxplat.plugin.chs.domain.share.support.AcctUsedFlagPolicy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 吉林 {@code acct_used_flag} 策略装配。
 *
 * <p>默认注册钱包共济主线；院点（如国基 / 红旗）若已提供 {@link AcctUsedFlagPolicy} Bean 则跳过，
 * 删除院点 Bean 后自动回落主线。</p>
 */
@Configuration
public class ChsAcctUsedFlagConfiguration {

    /**
     * 吉林主线策略（仅当容器中尚无其它 {@link AcctUsedFlagPolicy} 时生效）。
     *
     * @return 钱包共济扩码策略
     */
    @Bean
    @ConditionalOnMissingBean(AcctUsedFlagPolicy.class)
    public AcctUsedFlagPolicy jlWalletAcctUsedFlagPolicy() {
        return new JlWalletAcctUsedFlagPolicy();
    }
}
