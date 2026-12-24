/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.integration.cqs;

import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookDecisionPort;

/**
 * 未装 CQS 模块时的决策令牌空实现：拒绝任何二次完诊批准。
 */
public class NoOpOutpatientCompleteHookDecisionPort implements OutpatientCompleteHookDecisionPort {

    /**
     * NoOp：无待确认仓，一律不可消费。
     *
     * @param decisionRequestId 会话主键
     * @param encounterId       就诊主键
     * @param operatorId        操作人
     * @return 恒 false
     */
    @Override
    public boolean consumeApprovedContinue(String decisionRequestId, Long encounterId, Long operatorId) {
        return false;
    }
}
