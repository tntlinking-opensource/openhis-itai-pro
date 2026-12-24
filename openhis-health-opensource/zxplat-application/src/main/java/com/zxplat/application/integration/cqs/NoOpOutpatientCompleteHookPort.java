/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.integration.cqs;

import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookPort;
import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookSummary;

/**
 * 未装 / 未启用 {@code module-cqs-starter} 时的空实现，保证完诊可注入 Port。
 *
 * <p>由 {@link OutpatientCompleteHookPortAutoConfiguration} 注册，勿加 {@code @Component}
 * + {@code @ConditionalOnMissingBean}（扫描路径下该条件不可靠）。</p>
 */
public class NoOpOutpatientCompleteHookPort implements OutpatientCompleteHookPort {

    /**
     * NoOp：不调 CQS，返回 null 表示本机未开通 L4 完诊挂点。
     *
     * @param encounterId 就诊主键
     * @param operatorId  操作者
     * @return 恒为 null
     */
    @Override
    public OutpatientCompleteHookSummary beforeComplete(Long encounterId, Long operatorId) {
        return null;
    }
}
