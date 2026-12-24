/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.template;

import java.util.Locale;

/**
 * 平台预制病程模板编码。
 * 种子行用 {@code PN_} 前缀（首次 / 日常 / 主治 / 科主任 / 上级查房 / 交接班）；
 * 医生站靠这些编码关联真实模板。
 * 个人/科室另存会重新分配 {@code TPL…} 编码，不受本约束。
 */
public final class ProgressNoteTemplateCodes {

    /** 首次病程；同就诊仅允许一份。 */
    public static final String FIRST = "PN_FIRST";

    /** 日常病程；已有病程文书后默认续写。 */
    public static final String DAILY = "PN_DAILY";

    /** 上级医师查房。 */
    public static final String SENIOR = "PN_SENIOR";

    /** 主治医生查房。 */
    public static final String ATTENDING = "PN_ATTENDING";

    /** 科主任查房。 */
    public static final String DIRECTOR = "PN_DIRECTOR";

    /** 交接班记录。 */
    public static final String HANDOVER = "PN_HANDOVER";

    /** 平台预制病程编码前缀。 */
    public static final String PREFIX = "PN_";

    private ProgressNoteTemplateCodes() {
    }

    /**
     * 是否为平台预制病程模板（编码以 {@code PN_} 开头）。
     * 预制模板禁止删除、禁止改编码；名称和正文可改。
     *
     * @param code 模板编码，null/空白视为否
     * @return true 表示预制病程模板
     */
    public static boolean isPreset(String code) {
        if (code == null) {
            return false;
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return false;
        }
        return normalized.startsWith(PREFIX);
    }
}
