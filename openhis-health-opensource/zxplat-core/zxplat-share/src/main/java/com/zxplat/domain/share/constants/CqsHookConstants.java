/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * ZXPlat 侧调用 CQS L4 Hook 的共享常量。
 */
public final class CqsHookConstants {

    private CqsHookConstants() {}

    /** 门诊完诊挂点幂等键前缀（契约 submitNode）。 */
    public static final String NODE_OP_ENCOUNTER_COMPLETE = "OP_ENCOUNTER_COMPLETE";

    /** 就诊类别：门诊。 */
    public static final String ENCOUNTER_CLASS_OUTPATIENT = "Outpatient";

    /** CQS 性别：男。 */
    public static final String SEX_MALE = "Male";

    /** CQS 性别：女。 */
    public static final String SEX_FEMALE = "Female";

    /** CQS 性别：未知。 */
    public static final String SEX_UNKNOWN = "Unknown";

    /** HIS 行政性别 code：男。 */
    public static final String HIS_GENDER_MALE = "MALE";

    /** HIS 行政性别 code：女。 */
    public static final String HIS_GENDER_FEMALE = "FEMALE";

    /** Hook 路径方法名。 */
    public static final String METHOD_INVOKE_HOOK_PRECHECK = "invokeHookPrecheck";

    /** 默认客户端超时毫秒。 */
    public static final int DEFAULT_TIMEOUT_MS = 900;

    /** 业务码：强拦 HasBlock（SOW 开启时）。 */
    public static final String ERROR_HOOK_HAS_BLOCK = "HOOK_HAS_BLOCK";

    /** 业务码：合规确认令牌无效/已用/过期。 */
    public static final String ERROR_HOOK_DECISION_INVALID = "HOOK_DECISION_INVALID";

    /** 放行建议：可直接完诊。 */
    public static final String GATE_SUGGEST_UPLOAD = "SuggestUpload";

    /** 放行建议：存疑。 */
    public static final String GATE_HAS_SUSPECT = "HasSuspect";

    /** 放行建议：阻断级命中（建议态仍可经 WPF 确认后继续）。 */
    public static final String GATE_HAS_BLOCK = "HasBlock";

    /** WPF/医生站决策：继续完诊。 */
    public static final String DECISION_CONTINUE = "Continue";

    /** WPF/医生站决策：返回调整。 */
    public static final String DECISION_ABORT = "Abort";

    /** 待确认会话状态：等待用户选择。 */
    public static final String PENDING_STATUS_WAITING = "Waiting";

    /** 待确认会话状态：用户选择继续（尚未被第二次完诊消费）。 */
    public static final String PENDING_STATUS_CONTINUE = "Continue";

    /** 待确认会话状态：用户选择返回调整。 */
    public static final String PENDING_STATUS_DECLINED = "Declined";

    /** 待确认会话状态：超时未选。 */
    public static final String PENDING_STATUS_EXPIRED = "Expired";

    /** 待确认会话状态：已由第二次完诊消费写库。 */
    public static final String PENDING_STATUS_CONSUMED = "Consumed";

    /** 默认合规确认等待毫秒（DeferredResult / 令牌 TTL）。 */
    public static final int DEFAULT_DECISION_TIMEOUT_MS = 120_000;

    /** 医生站 await 超时相对令牌 TTL 的余量毫秒。 */
    public static final int DECISION_AWAIT_SKEW_MS = 5_000;
}
