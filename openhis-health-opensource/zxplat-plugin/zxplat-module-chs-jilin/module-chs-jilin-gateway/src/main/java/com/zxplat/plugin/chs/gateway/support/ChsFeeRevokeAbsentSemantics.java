/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.gateway.support;

/**
 * 费用明细撤销（2205 / 2302，含 {@code feedetl_sn=0000} 全撤）「平台已无明细」语义判定。
 *
 * <p>目标态是平台侧无可撤费用，不是某句固定中文。按<strong>语义类</strong>匹配，避免每漂一次文案改一次。</p>
 */
public final class ChsFeeRevokeAbsentSemantics {

    /**
     * 禁止实例化；本类仅提供静态语义判定。
     */
    private ChsFeeRevokeAbsentSemantics() {
    }

    /**
     * 异常是否表示撤销意图已达成（平台已无明细可撤）。
     *
     * @param ex 出站/业务异常
     * @return 已空或已撤时 true
     */
    public static boolean isAlreadyAbsent(Throwable ex) {
        // Gate：无异常
        if (ex == null) {
            return false;
        }
        return isAlreadyAbsent(ex.getMessage());
    }

    /**
     * 平台失败文案是否属于「已无费用明细可撤」语义类。
     *
     * <p>类规则（满足其一即可）：
     * <ul>
     *   <li>已知错误码（如 {@code HospFeeDtlBO_168}）</li>
     *   <li>明确已撤 / 重复撤 / 无可撤</li>
     *   <li>「查无/不存在/无有效」且谈及费用、明细、流水或记录</li>
     *   <li>「不符合撤销要求」且谈及费用或明细（同码文案漂移）</li>
     * </ul>
     * 签到失效、token、网络类文案不命中，须原样上抛。</p>
     *
     * @param errMsg 平台 err_msg 或包装后的异常消息
     * @return 可视为撤销成功（幂等）时 true
     */
    public static boolean isAlreadyAbsent(String errMsg) {
        // Gate：无文案
        if (errMsg == null || errMsg.isBlank()) {
            return false;
        }
        String msg = errMsg;
        // Pre：省平台固定码——流水/明细已不在
        if (msg.contains("HospFeeDtlBO_168")) {
            return true;
        }
        // Pre：明确已撤 / 重复撤
        if (msg.contains("已撤销") || msg.contains("已经撤销") || msg.contains("重复撤销")) {
            return true;
        }
        // Pre：明确无可撤（含 0000 全撤时空就诊）
        if (msg.contains("没有可撤销") || msg.contains("无可撤销") || msg.contains("无可撤")) {
            return true;
        }
        // Pre：是否谈及费用明细语境（含门诊「未结算/相关记录」）
        boolean aboutFeeDetail = msg.contains("费用")
            || msg.contains("明细")
            || msg.contains("流水")
            || msg.contains("记录")
            || msg.contains("未结算")
            || msg.contains("相关");
        // Pre：不符合撤销要求 + 费用/明细（BO_168 文案变体）
        if (msg.contains("不符合撤销要求") && aboutFeeDetail) {
            return true;
        }
        // Pre：查无/不存在语气（不含签到、token 等无关失败）
        boolean absentTone = msg.contains("未查询到")
            || msg.contains("没有查询到")
            || msg.contains("查询不到")
            || msg.contains("不存在")
            || msg.contains("无有效")
            || msg.contains("没有任何");
        // Asm：查无类 + 费用明细语境 → 平台已空，撤销意图达成
        return aboutFeeDetail && absentTone;
    }
}
