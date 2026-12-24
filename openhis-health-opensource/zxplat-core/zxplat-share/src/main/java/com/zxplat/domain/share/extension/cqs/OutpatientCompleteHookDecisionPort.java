/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.extension.cqs;

/**
 * 门诊完诊合规确认令牌端口：二次完诊消费 WPF「继续」批准。
 *
 * <p>未装 module-cqs 时 NoOp：任何 approvedDecisionRequestId 均视为无效。</p>
 */
public interface OutpatientCompleteHookDecisionPort {

    /**
     * 校验并消费 Continue 态令牌（一次性）。
     *
     * @param decisionRequestId 待确认会话主键
     * @param encounterId       就诊主键（须与签发时一致）
     * @param operatorId        操作人主键（须与签发时一致）
     * @return true 表示令牌有效且已消费，可跳过 Hook 直接写库
     */
    boolean consumeApprovedContinue(String decisionRequestId, Long encounterId, Long operatorId);
}
