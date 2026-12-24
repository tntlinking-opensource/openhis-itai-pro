/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.integration.cqs;

import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookDecisionPort;
import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookPort;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * 未装 cqs starter 时注册 Hook Port / 决策令牌 Port 的 NoOp。
 *
 * <p>{@code @ConditionalOnMissingBean} 只能用在 AutoConfiguration，不能写在被
 * {@code scanBasePackages} 扫到的 {@code @Component} 上。</p>
 */
@AutoConfiguration(afterName = "com.zxplat.plugin.cqs.bridge.config.CqsBridgeAutoConfiguration")
public class OutpatientCompleteHookPortAutoConfiguration {

    /**
     * @return 空实现；classpath 已有真 {@link OutpatientCompleteHookPort} 时不注册
     */
    @Bean
    @ConditionalOnMissingBean(OutpatientCompleteHookPort.class)
    OutpatientCompleteHookPort noOpOutpatientCompleteHookPort() {
        return new NoOpOutpatientCompleteHookPort();
    }

    /**
     * @return 空实现；classpath 已有真 {@link OutpatientCompleteHookDecisionPort} 时不注册
     */
    @Bean
    @ConditionalOnMissingBean(OutpatientCompleteHookDecisionPort.class)
    OutpatientCompleteHookDecisionPort noOpOutpatientCompleteHookDecisionPort() {
        return new NoOpOutpatientCompleteHookDecisionPort();
    }
}
