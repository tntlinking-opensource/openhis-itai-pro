/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.advice.policy;

/**
 * 住院「待退药（{@code PENDING_REFUND}）」与出院/退回医嘱是否强绑定的策略。
 *
 * <p>产品默认：待退硬拦办理出院与签退/校对退回（与历史 BR-IP-ATD-011③ / BR-IP-AUD-013 一致）。
 * 院点可提供 {@code @Primary} 实现放开硬拦；<strong>不</strong>影响出 Tab ATD-04 待退列表可见（BR-IP-ATD-015），
 * 也不改变取消执行生成待退、药房确认退药的数据路径。</p>
 *
 * <p>调用方：{@code InpatientDischargeClinicalGate} 写门禁、{@code InpatientAdviceRevokeGate}。</p>
 */
public interface InpatientPendingRefundClinicalBindingPolicy {

    /**
     * 就诊下存在 {@code PENDING_REFUND} 时是否硬拦办理出院 / 出院全结。
     *
     * @return {@code true} 硬拦（产品默认）；{@code false} 不硬拦（列表仍可见；待取硬拦见
     *         {@link InpatientPendingDispenseClinicalBindingPolicy}）
     */
    boolean blocksDischargeOnPendingRefund();

    /**
     * 签退/校对退回时：是否将 {@code REFUND+PENDING_REFUND}（及部分退）计入净已发对冲，且不因待退单独硬拦。
     *
     * @return {@code true} 待退视为临床已对冲、不挡退回；{@code false} 待退立即硬拦且不计入对冲（产品默认）
     */
    boolean treatPendingRefundAsClosedForRevoke();
}
