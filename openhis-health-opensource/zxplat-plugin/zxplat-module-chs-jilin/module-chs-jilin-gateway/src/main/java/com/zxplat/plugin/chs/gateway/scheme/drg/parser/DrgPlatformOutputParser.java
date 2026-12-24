/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.gateway.scheme.drg.parser;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.chs.domain.drg.result.DrgPlatformQueryResult;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.gateway.client.ResultBody;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 【4104】结算清单质控结果 output 解析（吉林基线）。
 */
public final class DrgPlatformOutputParser {

    /** 主列表键；禁止把行内嵌套 {@code detailinfo} 当作主列表。 */
    private static final String[] LIST_KEYS_4104 = {"data", "output"};

    private DrgPlatformOutputParser() {
    }

    /**
     * 解析 4104 质控列表（行内可含 {@code detailinfo}）。
     *
     * @param body 网关响应
     * @return 质控行
     */
    public static DrgPlatformQueryResult parse4104(ResultBody body) {
        DrgPlatformQueryResult result = baseResult(ChsInfNo.SETTLE_LIST_QC_QUERY, body);
        result.setRows(parseOutputRows(body, LIST_KEYS_4104));
        return result;
    }

    /**
     * 填充平台摘要字段。
     *
     * @param infno 交易号
     * @param body  网关响应
     * @return 基础结果
     */
    private static DrgPlatformQueryResult baseResult(String infno, ResultBody body) {
        DrgPlatformQueryResult result = new DrgPlatformQueryResult();
        result.setInfno(infno);
        if (body == null) {
            result.setSuccess(false);
            result.setErrMsg("医保平台无返回");
            return result;
        }
        result.setInfcode(body.getInfcode());
        result.setErrMsg(body.getErrMsg());
        result.setWarnMsg(body.getWarnMsg());
        result.setSuccess("0".equals(trimToNull(body.getInfcode())));
        return result;
    }

    /**
     * 解析 output 根对象；数组根包入 data。
     *
     * @param body 网关响应
     * @return 根对象
     */
    private static JSONObject parseRootObject(ResultBody body) {
        if (body == null || body.getOutput() == null || body.getOutput().isBlank()) {
            return new JSONObject();
        }
        String raw = body.getOutput().trim();
        if (raw.startsWith("[")) {
            JSONArray array = JSON.parseArray(raw);
            JSONObject wrap = new JSONObject();
            wrap.put("data", array);
            return wrap;
        }
        return JSON.parseObject(raw);
    }

    /**
     * 按优先键提取行列表。
     *
     * @param body          网关响应
     * @param preferredKeys 优先键
     * @return 行列表
     */
    private static List<Map<String, Object>> parseOutputRows(ResultBody body, String... preferredKeys) {
        JSONObject root = parseRootObject(body);
        if (root.isEmpty()) {
            return List.of();
        }
        for (String key : preferredKeys) {
            List<Map<String, Object>> rows = toRowList(root.get(key));
            if (!rows.isEmpty()) {
                return rows;
            }
        }
        if (looksLikeQcRow(root)) {
            return List.of(deepMap(root));
        }
        for (String key : root.keySet()) {
            // 跳过行内嵌套明细节点，避免把 detailinfo 当成主列表
            if (isNestedDetailKey(key)) {
                continue;
            }
            Object value = root.get(key);
            if (value instanceof JSONArray array) {
                List<Map<String, Object>> rows = fromJsonArray(array);
                if (!rows.isEmpty()) {
                    return rows;
                }
            }
        }
        return List.of();
    }

    /**
     * 是否为质控行内嵌套明细键（不可作为主列表回退键）。
     *
     * @param key JSON 键名
     * @return true 表示嵌套明细
     */
    private static boolean isNestedDetailKey(String key) {
        if (key == null) {
            return false;
        }
        String normalized = key.trim();
        return "detailinfo".equalsIgnoreCase(normalized)
            || "detl_list".equalsIgnoreCase(normalized)
            || "detlList".equals(normalized);
    }

    /**
     * 根对象是否像质控单行。
     *
     * @param root 根对象
     * @return true 表示按单行透传
     */
    private static boolean looksLikeQcRow(JSONObject root) {
        return root.containsKey("setl_id")
            || root.containsKey("setlId")
            || root.containsKey("qltctrl_rslt");
    }

    /**
     * 节点转行列表。
     *
     * @param raw 节点值
     * @return 行列表
     */
    private static List<Map<String, Object>> toRowList(Object raw) {
        if (raw instanceof JSONArray array) {
            return fromJsonArray(array);
        }
        if (raw instanceof JSONObject object) {
            return List.of(deepMap(object));
        }
        if (raw instanceof String text && !text.isBlank()) {
            try {
                String trimmed = text.trim();
                if (trimmed.startsWith("[")) {
                    return fromJsonArray(JSON.parseArray(trimmed));
                }
                return List.of(deepMap(JSON.parseObject(trimmed)));
            } catch (RuntimeException ignored) {
                return List.of();
            }
        }
        return List.of();
    }

    /**
     * JSON 数组转行列表。
     *
     * @param array JSON 数组
     * @return 行列表
     */
    private static List<Map<String, Object>> fromJsonArray(JSONArray array) {
        if (array == null || array.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> rows = new ArrayList<>(array.size());
        for (int i = 0; i < array.size(); i++) {
            Object element = array.get(i);
            if (element instanceof JSONObject object) {
                rows.add(deepMap(object));
            }
        }
        return rows;
    }

    /**
     * JSONObject 深拷贝为 Map。
     *
     * @param object JSON 对象
     * @return Map
     */
    private static Map<String, Object> deepMap(JSONObject object) {
        Map<String, Object> map = new HashMap<>(object.size());
        for (String key : object.keySet()) {
            map.put(key, deepValue(object.get(key)));
        }
        return map;
    }

    /**
     * 递归转换 JSON 值。
     *
     * @param value 原始值
     * @return 转换后的值
     */
    private static Object deepValue(Object value) {
        if (value instanceof JSONObject object) {
            return deepMap(object);
        }
        if (value instanceof JSONArray array) {
            List<Object> list = new ArrayList<>(array.size());
            for (int i = 0; i < array.size(); i++) {
                list.add(deepValue(array.get(i)));
            }
            return list;
        }
        return value;
    }
}
