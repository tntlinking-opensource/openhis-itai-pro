/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.extension.cqs;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 门诊完诊前 L4 Hook 回传摘要（供 IF-DOR-04 响应扩展字段）。
 */
@Getter
@Setter
public class OutpatientCompleteHookSummary {

    /** 幂等键回显。 */
    private String idempotencyKey;

    /** 放行建议：SuggestUpload / HasSuspect / HasBlock。 */
    private String gateAdvice;

    /** 合规栏条数。 */
    private Integer complianceCount;

    /** 入组栏条数。 */
    private Integer underGroupCount;

    /** 阻断级条数。 */
    private Integer blockCount;

    /** 入组栏免责文案。 */
    private String underGroupDisclaimer;

    /** 合规栏摘要行。 */
    private List<OutpatientCompleteHookLineView> complianceLines = new ArrayList<>();

    /** 入组栏摘要行。 */
    private List<OutpatientCompleteHookLineView> underGroupLines = new ArrayList<>();

    /** CQS 预检报告主键（字符串化，避免前端精度问题时可再扩）。 */
    private Long reportId;

    /** 是否降级（超时/网络/业务码失败后仍放行完诊）。 */
    private Boolean degraded;

    /** 降级或业务失败时的错误码（如 HOOK_RATE_LIMITED）。 */
    private String errorCode;

    /** 降级或失败说明。 */
    private String errorMessage;

    /**
     * 是否进入「等 WPF 决策」态：为 true 时完诊<strong>尚未写库</strong>，
     * 医生站应 awaitDecision，再在 Continue 后带 {@code approvedDecisionRequestId} 二次完诊。
     */
    private Boolean pendingDecision;

    /** 待确认会话主键（字符串化雪花，供 await / 二次完诊）。 */
    private String decisionRequestId;

    /**
     * 医生站 awaitDecision 一次性令牌（与 WPF 环回令牌分离；仅完诊首包下发）。
     *
     * <p>ASYNC 派发不依赖 JWT/租户上下文，避免唤醒时 401/TENANT_REQUIRED。</p>
     */
    private String decisionAwaitToken;

    /** 待确认截止时刻（epoch 毫秒）；超时后 WPF/医生站均应提示未完诊。 */
    private Long decisionExpiresAt;
}
