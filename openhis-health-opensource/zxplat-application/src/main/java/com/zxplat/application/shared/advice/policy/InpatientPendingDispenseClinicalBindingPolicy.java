/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.advice.policy;

/**
 * 住院「待发药（{@code PREPARATION}/{@code SUMMARIZED}）」与办理出院是否强绑定的策略。
 *
 * <p>产品默认：待取阻塞办理出院 / 出院全结（BR-IP-ATD-011③）。
 * 院点可提供 {@code @Primary} 实现放开硬拦；<strong>不</strong>影响出 Tab ATD-04 待发列表可见（BR-IP-ATD-015），
 * 也不改变药房配药/发药数据路径；不把 {@code IN_PROGRESS} 纳入出院硬门禁（产品故意排除）。</p>
 *
 * <p>调用方：{@code InpatientDischargeClinicalGate} 写门禁。签退/校对退回仍由
 * {@code InpatientAdviceRevokeGate} 独立判定待发在途，不受本策略影响。</p>
 */
public interface InpatientPendingDispenseClinicalBindingPolicy {

    /**
     * 就诊下存在 {@code PREPARATION}/{@code SUMMARIZED} 时是否硬拦办理出院 / 出院全结。
     *
     * @return {@code true} 硬拦（产品默认）；{@code false} 不硬拦（院点可后置发药；列表仍可见）
     */
    boolean blocksDischargeOnPendingDispense();
}
