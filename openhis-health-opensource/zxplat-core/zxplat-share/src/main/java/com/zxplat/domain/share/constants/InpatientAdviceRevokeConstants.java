/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 住院医嘱签退/校对退回门控（{@code InpatientAdviceRevokeGate}）用户提示常量。
 *
 * <p>按阻塞原因拆分文案，禁止再混用「执行/待发/待退/费用」一把梭提示。
 * 待退药是否硬拦由院点策略决定；文案侧<strong>不</strong>再默认把「待退」写成阻塞原因。</p>
 */
public interface InpatientAdviceRevokeConstants {

    /** 护士站校对退回动作词（拼入提示尾句）。 */
    String ACTION_REJECT = "退回";

    /** 医生站签退动作词（拼入提示尾句）。 */
    String ACTION_SIGN_OFF = "签退";

    /** 提示中日期展示格式（如 10-24）。 */
    String DATE_DISPLAY_PATTERN = "MM-dd";

    /** 单类原因最多列出的日期个数；超出追加「等」。 */
    int MAX_DATES_IN_MESSAGE = 5;

    /** 无法退回/签退前缀（后接原因分号列表）。 */
    String MSG_PREFIX_CANNOT = "该医嘱无法%s：";

    /** 已执行原因词；后接 {@code formatDateParen} 结果（可为空）。 */
    String MSG_REASON_EXECUTED = "已执行";

    /** 待发药原因词；后接日期括号串（可为空）。 */
    String MSG_REASON_PENDING_DISPENSE = "待发药";

    /** 已发药未退完原因词；后接日期括号串（可为空）。 */
    String MSG_REASON_NET_DISPENSED = "已发药未退完";

    /** 策略仍硬拦待退时的原因词（产品默认；国基等院点不走此文案）。 */
    String MSG_REASON_PENDING_REFUND = "待退药未确认";

    /** 不可回退费用原因词。 */
    String MSG_REASON_LOCKED_CHARGE = "不可回退费用";

    /** 尾句：请先处理后再动作。 */
    String MSG_SUFFIX_PLEASE_HANDLE = "。请先处理后再%s";
}
