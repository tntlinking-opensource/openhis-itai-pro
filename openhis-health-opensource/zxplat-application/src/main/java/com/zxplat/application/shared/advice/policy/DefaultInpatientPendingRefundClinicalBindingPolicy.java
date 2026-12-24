/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.advice.policy;

import org.springframework.stereotype.Component;

/**
 * 产品默认：待退药硬拦办理出院，并与退回医嘱强绑定（BR-IP-ATD-011③ / BR-IP-AUD-013）。
 *
 * <p>院点若需放开硬拦，提供 {@code @Primary} 的同接口实现即可；ATD-04 列表仍恒展示待退行。</p>
 */
@Component
public class DefaultInpatientPendingRefundClinicalBindingPolicy
    implements InpatientPendingRefundClinicalBindingPolicy {

    /**
     * 默认：存在待退药则硬拦办理出院 / 出院全结。
     *
     * @return 恒为 {@code true}
     */
    @Override
    public boolean blocksDischargeOnPendingRefund() {
        return true;
    }

    /**
     * 默认：待退不计入签退/退回净额对冲，且作为在途类阻塞态硬拦。
     *
     * @return 恒为 {@code false}
     */
    @Override
    public boolean treatPendingRefundAsClosedForRevoke() {
        return false;
    }
}
