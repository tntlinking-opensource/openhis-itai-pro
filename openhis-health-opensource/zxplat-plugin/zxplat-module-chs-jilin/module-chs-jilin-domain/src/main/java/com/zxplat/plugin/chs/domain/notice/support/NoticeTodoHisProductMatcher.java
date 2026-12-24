/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.support;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.plugin.chs.domain.notice.model.HisMappedProduct;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 待办目录编码 ↔ 院内 {@code yb_no} 匹配：全码一致 + 后缀位数一致（短码如 340200043（z））。
 * <p>批量场景请先 {@link #buildIndex(List)}，避免对待办×院内项做嵌套全表扫描。</p>
 */
public final class NoticeTodoHisProductMatcher {

    private NoticeTodoHisProductMatcher() {}

    /**
     * 线性扫描匹配（单条 / 小批量）；大批量请用 {@link ProductMatchIndex}。
     *
     * @param products    院内已启用医保目录项
     * @param hilistCode  待办国家/局文目录编码
     * @param projectCode 待办物价项目码（可空）
     * @return 命中项（先全码一致，再后缀；去重）
     */
    public static List<HisMappedProduct> match(
            List<HisMappedProduct> products, String hilistCode, String projectCode) {
        if (products == null || products.isEmpty()) {
            return List.of();
        }
        return buildIndex(products).match(hilistCode, projectCode);
    }

    /**
     * 为院内目录项建倒排索引，使单次 match 近似 O(1)，供催办汇总与分页回填复用。
     *
     * @param products 院内已启用医保目录项；空则返回空索引
     * @return 可重复 match 的索引
     */
    public static ProductMatchIndex buildIndex(List<HisMappedProduct> products) {
        return ProductMatchIndex.build(products);
    }

    /**
     * @param products 命中的院内项
     * @return 院内 busNo，多条「、」拼接；无则 null
     */
    public static String joinBusNos(List<HisMappedProduct> products) {
        List<String> parts = new ArrayList<>();
        for (HisMappedProduct product : products) {
            String bus = trimToNull(product.getBusNo());
            if (bus != null) {
                parts.add(bus);
            }
        }
        if (parts.isEmpty()) {
            return null;
        }
        return String.join("、", parts);
    }

    /**
     * @param products 命中的院内项
     * @return 院内名称，多条「、」拼接；无则 null
     */
    public static String joinNames(List<HisMappedProduct> products) {
        List<String> parts = new ArrayList<>();
        for (HisMappedProduct product : products) {
            String name = trimToNull(product.getName());
            if (name != null) {
                parts.add(name);
            }
        }
        if (parts.isEmpty()) {
            return null;
        }
        return String.join("、", parts);
    }

    /**
     * 全码一致（含全角括号、忽略大小写、去 {@code (z)} 后再比）。
     *
     * @param ybNo       院内医保码
     * @param noticeCode 待办目录/项目码
     * @return 是否全码命中
     */
    static boolean matchesExact(String ybNo, String noticeCode) {
        if (noticeCode == null) {
            return false;
        }
        String y = normalizeCode(ybNo);
        String n = normalizeCode(noticeCode);
        if (y == null || n == null) {
            return false;
        }
        if (y.equalsIgnoreCase(n)) {
            return true;
        }
        return stripZVariant(y).equalsIgnoreCase(stripZVariant(n));
    }

    /**
     * 后缀位数一致：院内码去 {@code (z)} 后尾部等于待办码核心。
     *
     * @param ybNo       院内医保码
     * @param noticeCode 待办目录/项目码
     * @return 是否后缀命中
     */
    static boolean matchesSuffix(String ybNo, String noticeCode) {
        if (noticeCode == null) {
            return false;
        }
        String core = suffixCore(noticeCode);
        if (core == null || core.isEmpty()) {
            return false;
        }
        String y = stripZVariant(normalizeCode(ybNo));
        if (y == null || y.length() < core.length()) {
            return false;
        }
        String tail = y.substring(y.length() - core.length());
        return tail.equalsIgnoreCase(core);
    }

    /**
     * @param noticeCode 待办码
     * @return 去全角括号与 {@code (z)} 后的核心串
     */
    static String suffixCore(String noticeCode) {
        return stripZVariant(normalizeCode(noticeCode));
    }

    /**
     * @param raw 原始码
     * @return trim + 全角括号转半角；空则 null
     */
    static String normalizeCode(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return null;
        }
        s = s.replace('（', '(').replace('）', ')');
        return s;
    }

    /**
     * @param code 已 normalize 或原始码
     * @return 去掉末尾 {@code (z)}；空则 null
     */
    static String stripZVariant(String code) {
        if (code == null) {
            return null;
        }
        String s = code.trim();
        if (s.isEmpty()) {
            return null;
        }
        if (s.toLowerCase(Locale.ROOT).endsWith("(z)")) {
            s = s.substring(0, s.length() - 3).trim();
        }
        if (s.isEmpty()) {
            return null;
        }
        return s;
    }

    /**
     * 院内目录倒排：全码键 + 全部后缀键，语义与线性 {@link #match} 一致。
     */
    public static final class ProductMatchIndex {

        private final Map<String, List<HisMappedProduct>> byExactLower;
        private final Map<String, List<HisMappedProduct>> bySuffixLower;

        private ProductMatchIndex(
                Map<String, List<HisMappedProduct>> byExactLower,
                Map<String, List<HisMappedProduct>> bySuffixLower) {
            this.byExactLower = byExactLower;
            this.bySuffixLower = bySuffixLower;
        }

        /**
         * @param products 院内项；null/空 → 空索引
         * @return 索引实例
         */
        static ProductMatchIndex build(List<HisMappedProduct> products) {
            if (products == null || products.isEmpty()) {
                return new ProductMatchIndex(Map.of(), Map.of());
            }
            Map<String, List<HisMappedProduct>> exact = new HashMap<>();
            Map<String, List<HisMappedProduct>> suffix = new HashMap<>();
            for (HisMappedProduct product : products) {
                if (product == null) {
                    continue;
                }
                String ybNo = trimToNull(product.getYbNo());
                if (ybNo == null) {
                    continue;
                }
                String normalized = normalizeCode(ybNo);
                if (normalized == null) {
                    continue;
                }
                putIndex(exact, normalized.toLowerCase(Locale.ROOT), product);
                String core = stripZVariant(normalized);
                if (core == null) {
                    continue;
                }
                String coreLower = core.toLowerCase(Locale.ROOT);
                putIndex(exact, coreLower, product);
                // 登记全部后缀，使「院内码 endsWith 待办核心」可 O(1) 查找
                for (int i = 0; i < coreLower.length(); i++) {
                    putIndex(suffix, coreLower.substring(i), product);
                }
            }
            return new ProductMatchIndex(exact, suffix);
        }

        /**
         * 与线性 match 同序：先全码，再后缀；按 table:id 去重。
         *
         * @param hilistCode  待办目录码
         * @param projectCode 待办物价码
         * @return 命中院内项
         */
        public List<HisMappedProduct> match(String hilistCode, String projectCode) {
            String h = trimToNull(hilistCode);
            String p = trimToNull(projectCode);
            if (h == null && p == null) {
                return List.of();
            }
            Set<String> seen = new LinkedHashSet<>();
            List<HisMappedProduct> result = new ArrayList<>();
            collectExact(result, seen, h);
            collectExact(result, seen, p);
            collectSuffix(result, seen, h);
            collectSuffix(result, seen, p);
            return result;
        }

        /**
         * 按全码键收集命中项。
         *
         * @param result 输出列表
         * @param seen   已收录的 table:id
         * @param code   待办码；空则跳过
         */
        private void collectExact(List<HisMappedProduct> result, Set<String> seen, String code) {
            if (code == null) {
                return;
            }
            String normalized = normalizeCode(code);
            if (normalized == null) {
                return;
            }
            appendAll(result, seen, byExactLower.get(normalized.toLowerCase(Locale.ROOT)));
            String core = stripZVariant(normalized);
            if (core != null) {
                appendAll(result, seen, byExactLower.get(core.toLowerCase(Locale.ROOT)));
            }
        }

        /**
         * 按后缀键收集命中项（对应线性 matchesSuffix）。
         *
         * @param result 输出列表
         * @param seen   已收录的 table:id
         * @param code   待办码；空则跳过
         */
        private void collectSuffix(List<HisMappedProduct> result, Set<String> seen, String code) {
            if (code == null) {
                return;
            }
            String core = suffixCore(code);
            if (core == null || core.isEmpty()) {
                return;
            }
            appendAll(result, seen, bySuffixLower.get(core.toLowerCase(Locale.ROOT)));
        }

        /**
         * 将候选院内项去重追加到结果。
         *
         * @param result  输出
         * @param seen    去重键
         * @param candidates 索引桶；可空
         */
        private static void appendAll(
                List<HisMappedProduct> result,
                Set<String> seen,
                List<HisMappedProduct> candidates) {
            if (candidates == null || candidates.isEmpty()) {
                return;
            }
            for (HisMappedProduct product : candidates) {
                if (product == null || product.getProductId() == null) {
                    continue;
                }
                String table = "";
                if (product.getProductTable() != null) {
                    table = product.getProductTable();
                }
                String key = table + ":" + product.getProductId();
                if (seen.contains(key)) {
                    continue;
                }
                seen.add(key);
                result.add(product);
            }
        }

        /**
         * 索引桶追加（同键多院内项保留插入序）。
         *
         * @param map     目标倒排
         * @param key     小写键
         * @param product 院内项
         */
        private static void putIndex(
                Map<String, List<HisMappedProduct>> map, String key, HisMappedProduct product) {
            List<HisMappedProduct> bucket = map.get(key);
            if (bucket == null) {
                bucket = new ArrayList<>(2);
                map.put(key, bucket);
            }
            bucket.add(product);
        }
    }
}
