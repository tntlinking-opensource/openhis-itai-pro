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
 * 护理评估单选组兼容反序列化：接受历史纯字符串或结构化对象，避免整单 item_json 解析失败。
 */
public class NursingAssessmentCheckboxGroupFlexibleDeserializer
    extends JsonDeserializer<NursingAssessmentCheckboxGroupDto> {

    /**
     * 将 JSON 字符串或对象节点解析为单选组 DTO。
     *
     * @param parser  JSON 解析器
     * @param context 反序列化上下文
     * @return 单选组；空节点返回 null
     */
    @Override
    public NursingAssessmentCheckboxGroupDto deserialize(
        JsonParser parser,
        DeserializationContext context) throws IOException {
        JsonNode node = parser.getCodec().readTree(parser);
        // 业务分支：空节点表示未填写
        if (node == null || node.isNull()) {
            return null;
        }
        NursingAssessmentCheckboxGroupDto dto = new NursingAssessmentCheckboxGroupDto();
        // 业务分支：历史载荷曾为纯字符串（如饮酒史="无"）
        if (node.isTextual()) {
            dto.setValue(node.asText());
            dto.setDetail("");
            dto.setItems(new ArrayList<>());
            return dto;
        }
        // 业务分支：当前结构化对象（value/detail/items）
        if (node.hasNonNull("value")) {
            dto.setValue(node.get("value").asText());
        }
        if (node.hasNonNull("detail")) {
            dto.setDetail(node.get("detail").asText());
        } else {
            dto.setDetail("");
        }
        List<String> items = new ArrayList<>();
        JsonNode itemsNode = node.get("items");
        // 业务分支：多选子项存在时逐项回填
        if (itemsNode != null && itemsNode.isArray()) {
            for (JsonNode itemNode : itemsNode) {
                // 业务分支：跳过空子项
                if (itemNode == null || itemNode.isNull()) {
                    continue;
                }
                String text = itemNode.asText();
                // 业务分支：空白子项不入库展示
                if (text == null || text.isBlank()) {
                    continue;
                }
                items.add(text);
            }
        }
        dto.setItems(items);
        return dto;
    }
}
