/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.support;

import com.zxplat.application.mrms.caserecord.homepage.dto.DiagnosisLineDto;
import com.zxplat.framework.core.application.util.StringUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 首页诊断行按类型拼接（卫统 N041 / HQMS 单列字段出站）。
 *
 * <p>病理诊断允许多行 {@code pathology}；导出列仍为单格，按 sortNo 逗号拼接名称/编码。</p>
 */
public final class HomepageDiagLineJoinSupport {

    /** 病理等多段展示分隔符（对齐老 EMR pathDiagnose / pathIcdCode）。 */
    public static final String SEGMENT_SEP = ",";

    private HomepageDiagLineJoinSupport() {
    }

    /**
     * 按诊断类型筛行并按 sortNo 升序。
     *
     * @param list     诊断子表；可为 null
     * @param typeCode {@code HomepageDiagType} code
     * @return 排序后的行；无命中为空列表
     */
    public static List<DiagnosisLineDto> listByTypeSorted(List<DiagnosisLineDto> list, String typeCode) {
        List<DiagnosisLineDto> out = new ArrayList<>();
        // Gate：空表或空类型 → 无行
        if (list == null || list.isEmpty() || StringUtils.isEmpty(typeCode)) {
            return out;
        }
        for (DiagnosisLineDto row : list) {
            // 跳过空行或类型不匹配
            if (row == null || !typeCode.equals(row.getDiagTypeCode())) {
                continue;
            }
            out.add(row);
        }
        out.sort(Comparator.comparingInt(row -> {
            Integer sortNo = row.getSortNo();
            // 无 sortNo：沉底，避免 NPE
            if (sortNo == null) {
                return Integer.MAX_VALUE;
            }
            return sortNo;
        }));
        return out;
    }

    /**
     * 拼接指定类型诊断名称（跳过空白名）。
     *
     * @param list     诊断子表
     * @param typeCode 类型码
     * @return 逗号拼接；皆空则空串
     */
    public static String joinDiagNames(List<DiagnosisLineDto> list, String typeCode) {
        List<DiagnosisLineDto> rows = listByTypeSorted(list, typeCode);
        StringBuilder sb = new StringBuilder();
        for (DiagnosisLineDto row : rows) {
            String name = trimToEmpty(row.getDiagName());
            // 空名称不占位
            if (StringUtils.isEmpty(name)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(SEGMENT_SEP);
            }
            sb.append(name);
        }
        return sb.toString();
    }

    /**
     * 拼接指定类型诊断编码（跳过空白码；自由文本行无码不占位）。
     *
     * @param list     诊断子表
     * @param typeCode 类型码
     * @return 逗号拼接；皆空则空串
     */
    public static String joinDiagCodes(List<DiagnosisLineDto> list, String typeCode) {
        List<DiagnosisLineDto> rows = listByTypeSorted(list, typeCode);
        StringBuilder sb = new StringBuilder();
        for (DiagnosisLineDto row : rows) {
            String code = trimToEmpty(row.getDiagCode());
            // 无码行（自由文本）不写入编码列
            if (StringUtils.isEmpty(code)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(SEGMENT_SEP);
            }
            sb.append(code);
        }
        return sb.toString();
    }

    /**
     * null/空白归一为空串。
     *
     * @param value 原值
     * @return 非 null 字符串
     */
    private static String trimToEmpty(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }
}
