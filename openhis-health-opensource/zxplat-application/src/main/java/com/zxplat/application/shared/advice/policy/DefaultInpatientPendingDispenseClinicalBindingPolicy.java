/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.advice.policy;

import org.springframework.stereotype.Component;

/**
 * 产品默认：待发药（待取）硬拦办理出院（BR-IP-ATD-011③）。
 *
 * <p>院点若需放开硬拦，提供 {@code @Primary} 的同接口实现即可；ATD-04 列表仍恒展示待取行。</p>
 */
@Component
public class DefaultInpatientPendingDispenseClinicalBindingPolicy
    implements InpatientPendingDispenseClinicalBindingPolicy {

    /**
     * 默认：存在待取药则硬拦办理出院 / 出院全结。
     *
     * @return 恒为 {@code true}
     */
    @Override
    public boolean blocksDischargeOnPendingDispense() {
        return true;
    }
}
