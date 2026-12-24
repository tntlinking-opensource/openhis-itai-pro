/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 护理评估多选列表兼容反序列化：接受历史单字符串或字符串数组。
 */
public class NursingAssessmentStringListFlexibleDeserializer
    extends JsonDeserializer<List<String>> {

    /**
     * 将 JSON 字符串或数组解析为字符串列表。
     *
     * @param parser  JSON 解析器
     * @param context 反序列化上下文
     * @return 非 null 列表（可空）
     */
    @Override
    public List<String> deserialize(JsonParser parser, DeserializationContext context)
        throws IOException {
        JsonNode node = parser.getCodec().readTree(parser);
        List<String> result = new ArrayList<>();
        // 业务分支：空节点视为未选
        if (node == null || node.isNull()) {
            return result;
        }
        // 业务分支：历史载荷曾为单选字符串（如宣教方法="讲解"）
        if (node.isTextual()) {
            String text = node.asText();
            // 业务分支：空白字符串不计入多选
            if (text != null && !text.isBlank()) {
                result.add(text.trim());
            }
            return result;
        }
        // 业务分支：当前多选数组
        if (node.isArray()) {
            for (JsonNode itemNode : node) {
                // 业务分支：跳过空元素
                if (itemNode == null || itemNode.isNull()) {
                    continue;
                }
                String text = itemNode.asText();
                // 业务分支：空白元素忽略
                if (text == null || text.isBlank()) {
                    continue;
                }
                result.add(text.trim());
            }
        }
        return result;
    }
}
