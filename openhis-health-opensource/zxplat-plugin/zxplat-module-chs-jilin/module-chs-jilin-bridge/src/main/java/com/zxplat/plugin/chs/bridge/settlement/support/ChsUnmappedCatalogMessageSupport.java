/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.settlement.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 门诊 2204 / 住院 2301 缺国家医保码时的收费员提示。
 *
 * <p>项目编码用院内 {@code bus_no}，与收费列表「项目编码」一致，便于去目录对照补码。</p>
 */
public final class ChsUnmappedCatalogMessageSupport {

    /** 一次弹窗最多点名条数，避免整单未对码把提示撑满。 */
    private static final int MAX_ITEMS = 8;

    private ChsUnmappedCatalogMessageSupport() {
    }

    /**
     * 单条未对码短句：项目编码在前，名称用书名号。
     *
     * @param itemCode 院内项目编码（产品 bus_no）；空则标明缺失
     * @param itemName 项目名称；可空
     * @return 非空短句
     */
    public static String formatItem(String itemCode, String itemName) {
        StringBuilder sb = new StringBuilder();
        String code = trim(itemCode);
        // 收费员按项目编码检索目录，编码必须写在名称前面
        if (isNotEmpty(code)) {
            sb.append("项目编码 ").append(code);
        } else {
            sb.append("项目编码缺失");
        }
        String name = trim(itemName);
        // 有名称才加书名号，避免空「」
        if (isNotEmpty(name)) {
            sb.append("「").append(name).append("」");
        }
        return sb.toString();
    }

    /**
     * 把本批未对码项收成一条拒绝文案；空集合返回空串（调用方不抛）。
     *
     * @param parts {@link #formatItem} 的结果，可含重复
     * @return 拒绝文案；无内容时空串
     */
    public static String joinBlockMessage(Collection<String> parts) {
        if (parts == null || parts.isEmpty()) {
            return "";
        }
        List<String> shown = new ArrayList<>();
        boolean truncated = false;
        for (String part : parts) {
            if (isEmpty(part)) {
                continue;
            }
            // 同码同名只点一次
            if (shown.contains(part)) {
                continue;
            }
            // 已点满：后面还有项时加「等」
            if (shown.size() >= MAX_ITEMS) {
                truncated = true;
                break;
            }
            shown.add(part);
        }
        if (shown.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("以下项目未对码，无法医保结算：");
        for (int i = 0; i < shown.size(); i++) {
            // 多项用顿号，一次看完再去补码
            if (i > 0) {
                sb.append("、");
            }
            sb.append(shown.get(i));
        }
        // 超出条数上限时告知还有未列出的行
        if (truncated) {
            sb.append("等");
        }
        sb.append("。请先完成目录对照后再收费");
        return sb.toString();
    }

    /**
     * 去空白；空则空串。
     *
     * @param value 原串
     * @return 非 null
     */
    private static String trim(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }
}
