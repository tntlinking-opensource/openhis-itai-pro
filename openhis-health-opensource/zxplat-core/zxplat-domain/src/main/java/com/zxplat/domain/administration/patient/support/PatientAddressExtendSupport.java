/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.patient.support;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 患者 {@code address_extend_json}：承载病案首页有、主档无正式列的出生地/户口地址。
 *
 * <p>登记补录与首页自动取值共用；键名稳定，禁止改名以免历史行丢失。</p>
 */
public final class PatientAddressExtendSupport {

    /** 出生地省市区 codes（斜杠拼接）。 */
    public static final String KEY_BIRPLC_CODES = "birplcCodes";

    /** 出生地中文地名。 */
    public static final String KEY_BIRPLC_NAME = "birplcName";

    /** 户口地址省市区 codes。 */
    public static final String KEY_RESD_ADDR_CODES = "resdAddrCodes";

    /** 户口详细地址。 */
    public static final String KEY_RESD_ADDR_DETAIL = "resdAddrDetail";

    /** 户口邮编。 */
    public static final String KEY_RESD_ADDR_POSCODE = "resdAddrPoscode";

    /** 现住址邮编（对齐病案首页 curr_addr_poscode）。 */
    public static final String KEY_CURR_ADDR_POSCODE = "currAddrPoscode";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private PatientAddressExtendSupport() {
    }

    /**
     * 解析扩展 JSON 为可变 Map；非法或空则空 Map。
     *
     * @param json 库中 address_extend_json
     * @return 非 null Map
     */
    public static Map<String, String> parse(String json) {
        Map<String, String> out = new LinkedHashMap<>();
        if (json == null || json.isBlank()) {
            return out;
        }
        try {
            Map<String, Object> raw = MAPPER.readValue(json, new TypeReference<Map<String, Object>>() {
            });
            if (raw == null) {
                return out;
            }
            for (Map.Entry<String, Object> e : raw.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                String text = String.valueOf(e.getValue()).trim();
                if (!text.isEmpty()) {
                    out.put(e.getKey(), text);
                }
            }
        } catch (Exception ignored) {
            // 历史脏 JSON 不挡读档，按无扩展处理
        }
        return out;
    }

    /**
     * 叠写出生地/户口/现住址邮编后序列化；未传的键保留旧值，传空串则清除该键。
     *
     * @param existingJson     既有 JSON
     * @param birplcCodes      出生地 codes；null=不改
     * @param birplcName       出生地地名；null=不改
     * @param resdAddrCodes    户口 codes；null=不改
     * @param resdAddrDetail   户口详址；null=不改
     * @param resdAddrPoscode  户口邮编；null=不改
     * @param currAddrPoscode  现住址邮编；null=不改
     * @return JSON 文本；全空则 null
     */
    public static String merge(
            String existingJson,
            String birplcCodes,
            String birplcName,
            String resdAddrCodes,
            String resdAddrDetail,
            String resdAddrPoscode,
            String currAddrPoscode) {
        Map<String, String> map = parse(existingJson);
        putOrClear(map, KEY_BIRPLC_CODES, birplcCodes);
        putOrClear(map, KEY_BIRPLC_NAME, birplcName);
        putOrClear(map, KEY_RESD_ADDR_CODES, resdAddrCodes);
        putOrClear(map, KEY_RESD_ADDR_DETAIL, resdAddrDetail);
        putOrClear(map, KEY_RESD_ADDR_POSCODE, resdAddrPoscode);
        putOrClear(map, KEY_CURR_ADDR_POSCODE, currAddrPoscode);
        // 全部键已清空：落库侧用 null 表示无扩展，避免存 "{}"
        if (map.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(map);
        } catch (Exception ex) {
            // 序列化失败时保留旧 JSON，避免写坏主档扩展列
            return existingJson;
        }
    }

    /**
     * 取扩展中的单键；无则 null。
     *
     * @param json 扩展 JSON
     * @param key  键
     * @return 值或 null
     */
    public static String get(String json, String key) {
        if (key == null) {
            return null;
        }
        String value = parse(json).get(key);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    /**
     * null 表示不改；非 null 时 trim 后空则删键，否则写键。
     *
     * @param map   目标
     * @param key   键
     * @param value 新值；null=跳过
     */
    private static void putOrClear(Map<String, String> map, String key, String value) {
        if (value == null) {
            return;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            map.remove(key);
            return;
        }
        map.put(key, trimmed);
    }
}
