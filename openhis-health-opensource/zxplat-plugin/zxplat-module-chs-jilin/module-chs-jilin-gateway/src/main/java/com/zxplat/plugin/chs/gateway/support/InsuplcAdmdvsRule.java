/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.gateway.support;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.gateway.client.InvokeContext;
import com.zxplat.plugin.chs.gateway.config.ContractConfig;

import java.util.Set;

/**
 * insuplc_admdvs 报文头规则（对齐平台 吉林客户端）。
 *
 * <p>住院撤销类交易（2404/2405/2302）禁止回落合同 {@code adm_vs}（就医地/清算地）：
 * 省异地患者须送入院登记参保地，否则平台拒收；若发生在 2305 之后会放大成单边。</p>
 */
public final class InsuplcAdmdvsRule {

    private static final Set<String> USE_MDTRT_AREA = Set.of(
        ChsInfNo.SIGN_IN, ChsInfNo.PERSON_INFO,
        ChsInfNo.CLEAR_APPLY_JILIN, ChsInfNo.CLEAR_ORG_QUERY_JILIN,
        ChsInfNo.CLEAR_APPLY_REVOKE_JILIN, ChsInfNo.CLEAR_STATUS_QUERY_JILIN,
        ChsInfNo.CLEAR_CROSS_PROVINCE_RECON_JILIN,
        ChsInfNo.CATALOG_MAPPING_UPLOAD, ChsInfNo.CATALOG_MAPPING_REVOKE);

    /** 必须显式带参保地，禁止合同就医地回落 */
    private static final Set<String> REQUIRE_CONTEXT_INSUPLC = Set.of(
        ChsInfNo.INPATIENT_ADMISSION_REVOKE,
        ChsInfNo.INPATIENT_DISCHARGE_REVOKE,
        ChsInfNo.INPATIENT_FEE_REVOKE);

    private InsuplcAdmdvsRule() {
    }

    /**
     * 按交易号与入参解析报文头 {@code insuplc_admdvs}。
     *
     * @param infNo   交易号
     * @param input   报文 input
     * @param context 调用上下文（可含参保地）
     * @param config  契约配置（含 adm_vs）
     * @return 区划编码；无法解析时空串
     */
    public static String resolve(String infNo, Object input, InvokeContext context, ContractConfig config) {
        // Pre：上下文已显式参保地 → 直接用（住院撤销必须走这条）
        if (context != null && context.getInsuplcAdmdvs() != null && !context.getInsuplcAdmdvs().isBlank()) {
            return context.getInsuplcAdmdvs();
        }
        if (USE_MDTRT_AREA.contains(infNo) && config != null && config.getAdmVs() != null) {
            return config.getAdmVs();
        }
        if (input != null) {
            JSONObject jo = (JSONObject) JSON.toJSON(input);
            JSONObject data = jo.getJSONObject("data");
            if (data != null) {
                String admdvs = data.getString("admdvs");
                // data.admdvs 有值则作报文头
                if (admdvs != null && !admdvs.isBlank()) {
                    return admdvs.trim();
                }
            }
            String clrOptins = jo.getString("clr_optins");
            if (clrOptins != null && !clrOptins.isBlank()) {
                return clrOptins.trim();
            }
            String setlOptins = jo.getString("setl_optins");
            if (setlOptins != null && !setlOptins.isBlank()) {
                return setlOptins.trim();
            }
            String v = jo.getString("insuplcAdmdvs");
            if (v == null || v.isBlank()) {
                v = jo.getString("insu_admdvs");
            }
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        // Gate：住院撤销类禁止回落合同就医地（如 229900），交由上层硬失败
        if (infNo != null && REQUIRE_CONTEXT_INSUPLC.contains(infNo)) {
            return "";
        }
        if (config != null && config.getAdmVs() != null) {
            return config.getAdmVs();
        }
        return "";
    }
}
