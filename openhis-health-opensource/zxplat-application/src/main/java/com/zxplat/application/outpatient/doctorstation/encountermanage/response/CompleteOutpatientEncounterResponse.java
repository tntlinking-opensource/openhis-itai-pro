/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.encountermanage.response;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 医生站门诊完诊响应（IF-DOR-04）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "医生站-门诊完诊响应")
public class CompleteOutpatientEncounterResponse {

    /** 就诊标识。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊标识")
    private Long encounterId;

    /** 领域命令是否已成功执行。 */
    @Schema(description = "领域命令是否已成功执行")
    private Boolean success;

    /**
     * 完诊前 L4 Hook 摘要；未开通/NoOp 时为 null。
     * 前端可弹 GateAdvice + 两栏；{@code degraded=true} 表示已降级放行完诊。
     */
    @Schema(description = "完诊前 L4 预检摘要（可空）")
    private OutpatientCompleteHookSummary hookPrecheck;

    /**
     * 是否等待 CQS WPF 合规确认（尚未写库）。
     *
     * <p>为 true 时 {@link #success} 应为 false；医生站须 awaitDecision，
     * Continue 后再带 {@code approvedDecisionRequestId} 调用完诊写库。</p>
     */
    @Schema(description = "是否等待 WPF 合规确认（未写库）")
    private Boolean pendingHookDecision;

    /** 待确认会话主键。 */
    @Schema(description = "待确认会话主键")
    private String decisionRequestId;

    /** 医生站 awaitDecision 一次性令牌（与 WPF 令牌分离）。 */
    @Schema(description = "医生站 awaitDecision 一次性令牌")
    private String decisionAwaitToken;

    /** 待确认截止 epoch 毫秒。 */
    @Schema(description = "待确认截止 epoch 毫秒")
    private Long decisionExpiresAt;
}
