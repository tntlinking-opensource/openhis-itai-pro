/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inpatient.support;

/**
 * 平台住院就诊号失效文案识别（2301/2303/2402/2304 共用）。
 *
 * <p>长春等分中心对「死就诊」文案不完全统一；漏匹配会导致换号结果未落库、
 * 确认结算把本单在院号当成「多余在院」误 2404。</p>
 */
public final class IpPlatformMdtrtFailureSupport {

    private IpPlatformMdtrtFailureSupport() {
    }

    /**
     * 平台是否因就诊号已失效/不存在拒绝本次调用。
     *
     * @param ex 平台或业务包装异常
     * @return 命中失效就诊文案时为 true
     */
    public static boolean isInvalidMdtrtOnPlatform(RuntimeException ex) {
        // Gate：无异常则无法判定
        if (ex == null) {
            return false;
        }
        String msg = ex.getMessage();
        // Gate：空文案无法匹配
        if (msg == null || msg.isEmpty()) {
            return false;
        }
        // Pre：2303/查询类常见「未查询到有效就诊信息」
        if (msg.contains("未查询到有效就诊信息")) {
            return true;
        }
        // Pre：部分地市缩写「无有效就诊」
        if (msg.contains("无有效就诊")) {
            return true;
        }
        // Pre：2402 dscgBO 常见「不存在该就诊信息」（与下行语序不同，必须单独匹配）
        if (msg.contains("不存在该就诊信息")) {
            return true;
        }
        // Pre：其它变体「就诊信息不存在」
        return msg.contains("就诊信息不存在");
    }
}
