/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.catalog.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;

/**
 * 从 1305 TXT 列 / {@code raw_json} 抽出医疗服务项目展示字段。
 *
 * <p>下标对齐规范列号 −1（共 20 列）。</p>
 */
public final class NationalCatalog1305FieldExtractor {

    public static final int IDX_PRIC_UNIT = 1;
    public static final int IDX_PRIC_UNIT_NAME = 2;
    public static final int IDX_ITEM_DESC = 3;
    public static final int IDX_EXCLUDED = 4;
    public static final int IDX_CONNOTATION = 5;
    public static final int IDX_CATEGORY = 8;
    public static final int IDX_PROJ_NOTE = 10;

    private NationalCatalog1305FieldExtractor() {
    }

    public record ServiceFields(
            String pricUnit,
            String pricUnitName,
            String itemDesc,
            String excluded,
            String connotation,
            String category,
            String projNote) {
    }

    public static final ServiceFields EMPTY =
        new ServiceFields(null, null, null, null, null, null, null);

    public static ServiceFields fromColumns(String[] cols) {
        if (cols == null || cols.length == 0) {
            return EMPTY;
        }
        return new ServiceFields(
            clean(column(cols, IDX_PRIC_UNIT)),
            clean(column(cols, IDX_PRIC_UNIT_NAME)),
            clean(column(cols, IDX_ITEM_DESC)),
            clean(column(cols, IDX_EXCLUDED)),
            clean(column(cols, IDX_CONNOTATION)),
            clean(column(cols, IDX_CATEGORY)),
            clean(column(cols, IDX_PROJ_NOTE)));
    }

    public static ServiceFields fromRawJson(String rawJson) {
        if (isEmpty(rawJson)) {
            return EMPTY;
        }
        String text = sanitizeRawJsonArray(rawJson.trim());
        if (text.isEmpty() || text.charAt(0) != '[') {
            return EMPTY;
        }
        try {
            JSONArray arr = JSON.parseArray(text);
            if (arr == null || arr.isEmpty()) {
                return EMPTY;
            }
            String[] cols = new String[arr.size()];
            for (int i = 0; i < arr.size(); i++) {
                cols[i] = arr.getString(i);
            }
            return fromColumns(cols);
        } catch (Exception ex) {
            return EMPTY;
        }
    }

    static String clean(String raw) {
        return NationalCatalog1301FieldExtractor.clean(raw);
    }

    private static String column(String[] cols, int index) {
        if (cols == null || index < 0 || index >= cols.length) {
            return null;
        }
        return cols[index];
    }

    public static boolean appliesToInfno(String infno) {
        return ChsInfNo.MEDICAL_SERVICE_CATALOG_DOWNLOAD.equals(infno);
    }

    /** 平台 TXT 偶发 \\u0000，PostgreSQL json->> 与部分解析器会失败 */
    static String sanitizeRawJsonArray(String text) {
        if (text == null || text.isEmpty()) {
            return text == null ? "" : text;
        }
        return text.replace("\\u0000", "").replace("\u0000", "");
    }
}
