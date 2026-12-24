/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.share.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;

import java.math.BigDecimal;

/**
 * 吉林结算 {@code exp_content} 解析（钱包相关扩展字段）。
 *
 * <p>兼容平台返回 {@code wltPay} / {@code wltAcctMulaidPay}；字段缺失时返回 null，由调用方再兜底 {@code oth_pay}。</p>
 */
public final class JlSetlExpContentSupport {

    private JlSetlExpContentSupport() {
    }

    /**
     * 解析扩展字段中的钱包金额。
     *
     * @param expContent 平台 {@code exp_content}；空或非法 JSON 时返回空结果
     * @return 解析结果（字段可为 null）
     */
    public static Parsed parse(String expContent) {
        if (isEmpty(expContent)) {
            return Parsed.EMPTY;
        }
        try {
            JSONObject json = JSON.parseObject(expContent.trim());
            // Gate：空对象无法取钱包分项
            if (json == null || json.isEmpty()) {
                return Parsed.EMPTY;
            }
            return new Parsed(
                readDecimal(json, "wltPay"),
                readDecimal(json, "wltAcctMulaidPay"));
        } catch (Exception ignored) {
            return Parsed.EMPTY;
        }
    }

    /**
     * 读取 JSON 数值字段。
     *
     * @param json 对象
     * @param key  字段名
     * @return 数值；缺失或非法时 null
     */
    private static BigDecimal readDecimal(JSONObject json, String key) {
        if (!json.containsKey(key) || json.get(key) == null) {
            return null;
        }
        try {
            return json.getBigDecimal(key);
        } catch (Exception ignored) {
            return null;
        }
    }

    /** {@code exp_content} 钱包相关解析结果。 */
    public record Parsed(BigDecimal wltPay, BigDecimal wltAcctMulaidPay) {
        static final Parsed EMPTY = new Parsed(null, null);
    }
}
