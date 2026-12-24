/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.settlement.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 从医保调用请求 JSON 中提取 {@code psn_no}（深度优先首个非空文本值）。
 */
public final class ChsRequestPsnNoSupport {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ChsRequestPsnNoSupport() {
    }

    /**
     * 解析请求原文中的人员编号。
     *
     * @param requestJson invoke 请求 JSON；可空
     * @return trim 后的 psn_no；未命中返回 null
     */
    public static String extractPsnNo(String requestJson) {
        if (isEmpty(requestJson)) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(requestJson.trim());
            String found = findPsnNo(root);
            return trimToNull(found);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String findPsnNo(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isObject()) {
            JsonNode direct = node.get("psn_no");
            if (direct != null && direct.isTextual()) {
                String text = trimToNull(direct.asText());
                if (text != null) {
                    return text;
                }
            }
            var fields = node.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                String nested = findPsnNo(entry.getValue());
                if (nested != null) {
                    return nested;
                }
            }
            return null;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                String nested = findPsnNo(child);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }
}
