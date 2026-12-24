/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.document.service;

import com.zxplat.plugin.emr.domain.document.model.StructureItem;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 文书结构解析占位。正文现行为 Canvas 信封，结构化读写主路径在前端按 {@code conceptId}；
 * 服务端按控件遍历尚未实现，本类接口保留以免打断应用层调用。
 */
@Service
@RequiredArgsConstructor
public class DocumentStructureManager {

    /**
     * 解析 content JSON 结构树。Canvas 服务端解析未实现，恒返回空列表。
     */
    public List<StructureItem> parseStructure(String contentJson, boolean firstLevelOnly, Set<String> nodeTypes) {
        return Collections.emptyList();
    }

    /**
     * 按数据项名批量写入 value。Canvas 服务端赋值未实现，原样返回 content。
     */
    public String setValuesByNames(String contentJson, Map<String, Object> nameToValue) {
        if (contentJson != null) {
            return contentJson;
        }
        return "{}";
    }

    /**
     * 按数据项名提取纯文本。Canvas 服务端提取未实现，恒返回 null。
     */
    public String extractPlainTextByDataItemName(String contentJson, String dataItemName) {
        return null;
    }
}
