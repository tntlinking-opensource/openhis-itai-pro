/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.extension.cqs;

/**
 * 门诊完诊前 L4 预检扩展点（方案 A：Port）。
 *
 * <p>核心完诊编排只依赖本接口；未装 {@code module-cqs-starter} 时注入 NoOp。
 * 真实现由 CQS Bridge 同步调用 Host {@code invokeHookPrecheck}，建议态失败不抛阻断。</p>
 */
public interface OutpatientCompleteHookPort {

    /**
     * 完诊写库前同步预检。
     *
     * @param encounterId 门诊就诊主键
     * @param operatorId  操作者主键（可空；仅审计/日志）
     * @return 预检摘要；NoOp/未启用返回 {@code null}
     */
    OutpatientCompleteHookSummary beforeComplete(Long encounterId, Long operatorId);
}
