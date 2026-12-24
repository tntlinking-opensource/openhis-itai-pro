/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.clinical.conditiondefinition.support;

import com.zxplat.framework.core.application.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 医保中医病名/证候「(可选词：…)」拆分（诊断目录导入用）。
 *
 * <p>顺序：主名在前，可选词按原文分隔顺序在后；去重。</p>
 */
public final class TcmOptionalNameSupport {

    private static final Pattern OPTIONAL_SUFFIX =
        Pattern.compile("^(.+?)\\s*[（(]\\s*可选词\\s*[:：]\\s*(.+?)\\s*[）)]\\s*$");

    /** 可选词派生行的编码分隔符：{@code 原码#短名}。 */
    public static final char ALT_CODE_SEPARATOR = '#';

    private TcmOptionalNameSupport() {
    }

    public static boolean hasOptionalSuffix(String fullName) {
        String raw = StringUtils.trimToNull(fullName);
        return raw != null && OPTIONAL_SUFFIX.matcher(raw).matches();
    }

    public static String primaryName(String fullName) {
        List<String> names = expand(fullName);
        if (names.isEmpty()) {
            return fullName == null ? "" : fullName.trim();
        }
        return names.get(0);
    }

    /**
     * 拆短名：主名 + 可选词（去重保序）。
     */
    public static List<String> expand(String fullName) {
        String raw = StringUtils.trimToNull(fullName);
        if (raw == null) {
            return Collections.emptyList();
        }
        Matcher matched = OPTIONAL_SUFFIX.matcher(raw);
        if (!matched.matches()) {
            return List.of(raw);
        }
        String primary = matched.group(1) == null ? "" : matched.group(1).trim();
        String altPart = matched.group(2) == null ? "" : matched.group(2).trim();
        List<String> names = new ArrayList<>();
        pushUnique(names, primary);
        if (!altPart.isEmpty()) {
            for (String alt : altPart.split("[；;、,，]")) {
                if (alt != null) {
                    pushUnique(names, alt.trim());
                }
            }
        }
        return names.isEmpty() ? List.of(raw) : names;
    }

    /**
     * 可选词派生行的目录编码：原医保码 + {@code #} + 短名。
     * <p>yb_no 仍用原码，保证上传对码。</p>
     */
    public static String altConditionCode(String originalCode, String shortName) {
        String code = StringUtils.trimToNull(originalCode);
        String name = StringUtils.trimToNull(shortName);
        if (code == null) {
            return name;
        }
        if (name == null) {
            return code;
        }
        return code + ALT_CODE_SEPARATOR + name;
    }

    private static void pushUnique(List<String> names, String name) {
        if (name == null || name.isEmpty()) {
            return;
        }
        if (!names.contains(name)) {
            names.add(name);
        }
    }
}
