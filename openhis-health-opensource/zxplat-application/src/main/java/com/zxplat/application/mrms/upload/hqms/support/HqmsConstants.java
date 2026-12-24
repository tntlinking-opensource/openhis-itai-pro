/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.hqms.support;

/**
 * HQMS 导出渠道字面量（文件名、MIME、批上限、付费方式出站等）。
 */
public final class HqmsConstants {

    /** CSV 字符集名（对齐国基 HQMS {@code charset=GBK}）。 */
    public static final String CSV_CHARSET_NAME = "GBK";

    /** CSV MIME（GBK）。 */
    public static final String CSV_CONTENT_TYPE = "text/csv;charset=GBK";

    /** 文件名前缀（对齐国基 {@code hqmsts_}）。 */
    public static final String FILE_PREFIX = "hqmsts_";

    /** 文件后缀。 */
    public static final String FILE_SUFFIX = ".csv";

    /** 单次导出病案主键上限。 */
    public static final int MAX_EXPORT_CASE_RECORDS = 200;

    /** HQMS 空值占位（部分必填空字段国基写 {@code -}）。 */
    public static final String DASH = "-";

    /** 付费方式：其他。 */
    public static final String PAY_WAY_OTHER = "9";

    /** 联系人关系缺省：其他（国基 HQMS 写死 {@code 9}；异于卫统 GB/T4761 的 {@code 8}）。 */
    public static final String DEFAULT_CONTACT_RELATION = "9";

    /** 禁止实例化。 */
    private HqmsConstants() {
    }

    /**
     * 首页纸表/医保婚姻码 → HQMS {@code A21C}（<strong>一位</strong>：1/2/3/4/9）。
     *
     * <p>纸表原样；医保 {@code 10/20/30/40/90} → {@code 1/2/3/4/9}。空不瞎填。</p>
     *
     * @param homepageMrgStasCode 首页 {@code mrg_stas_code}
     * @return 一位码；空则空串
     */
    public static String toHqmsMarital(String homepageMrgStasCode) {
        if (homepageMrgStasCode == null || homepageMrgStasCode.isBlank()) {
            return "";
        }
        String code = homepageMrgStasCode.trim();
        if ("10".equals(code)) {
            return "1";
        }
        if ("20".equals(code)) {
            return "2";
        }
        if ("30".equals(code)) {
            return "3";
        }
        if ("40".equals(code)) {
            return "4";
        }
        if ("90".equals(code)) {
            return "9";
        }
        // 已是纸表一位
        return code;
    }

    /**
     * 医保联系人关系 → HQMS {@code A33C}（一位；空/其他 → {@link #DEFAULT_CONTACT_RELATION}）。
     *
     * <p>两位码取十位归入 1～7；本人/户主/80+/未知 → {@code 9}（对齐国基默认，异于卫统 {@code 8}）。</p>
     *
     * @param homepageConerRltsCode 首页 {@code coner_rlts_code}
     * @return 一位关系码
     */
    public static String toHqmsContactRelation(String homepageConerRltsCode) {
        if (homepageConerRltsCode == null || homepageConerRltsCode.isBlank()) {
            return DEFAULT_CONTACT_RELATION;
        }
        String code = homepageConerRltsCode.trim();
        // 已是一位：0～8 中「其他」口径升为 HQMS 9；1～7 原样
        if (code.matches("^[1-7]$")) {
            return code;
        }
        if ("0".equals(code) || "8".equals(code) || "9".equals(code)) {
            return DEFAULT_CONTACT_RELATION;
        }
        if ("01".equals(code) || "02".equals(code)) {
            return DEFAULT_CONTACT_RELATION;
        }
        if (code.matches("^\\d{2}$")) {
            int tens = code.charAt(0) - '0';
            if (tens >= 1 && tens <= 7) {
                return String.valueOf(tens);
            }
            return DEFAULT_CONTACT_RELATION;
        }
        return DEFAULT_CONTACT_RELATION;
    }

    /**
     * 行政区划码（国标省码前两位）→ HQMS {@code A23C}（RC036）。
     *
     * <p>真源：《HQMS 2.0 住院病案首页采集接口标准【2022版】》RC036；
     * 入参取籍贯级联第一级或任意下级码（按前两位定省）。</p>
     *
     * @param adminDivisionCode 如 {@code 220000} / {@code 220102}；空或无法识别→空串
     * @return RC036 值（{@code 1}～{@code 34}）；未识别空串
     */
    public static String toRc036FromAdminDivisionCode(String adminDivisionCode) {
        if (adminDivisionCode == null || adminDivisionCode.isBlank()) {
            return "";
        }
        String raw = adminDivisionCode.trim();
        // 单段内若含斜杠，只取第一段作省码前缀
        int slash = raw.indexOf('/');
        if (slash > 0) {
            raw = raw.substring(0, slash).trim();
        }
        String digits = leadingDigits(raw);
        if (digits.length() < 2) {
            return "";
        }
        String prefix = digits.substring(0, 2);
        if ("11".equals(prefix)) {
            return "1";
        }
        if ("12".equals(prefix)) {
            return "2";
        }
        if ("13".equals(prefix)) {
            return "3";
        }
        if ("14".equals(prefix)) {
            return "4";
        }
        if ("15".equals(prefix)) {
            return "5";
        }
        if ("21".equals(prefix)) {
            return "6";
        }
        if ("22".equals(prefix)) {
            return "7";
        }
        if ("23".equals(prefix)) {
            return "8";
        }
        if ("31".equals(prefix)) {
            return "9";
        }
        if ("32".equals(prefix)) {
            return "10";
        }
        if ("33".equals(prefix)) {
            return "11";
        }
        if ("34".equals(prefix)) {
            return "12";
        }
        if ("35".equals(prefix)) {
            return "13";
        }
        if ("36".equals(prefix)) {
            return "14";
        }
        if ("37".equals(prefix)) {
            return "15";
        }
        if ("41".equals(prefix)) {
            return "16";
        }
        if ("42".equals(prefix)) {
            return "17";
        }
        if ("43".equals(prefix)) {
            return "18";
        }
        if ("44".equals(prefix)) {
            return "19";
        }
        if ("45".equals(prefix)) {
            return "20";
        }
        if ("46".equals(prefix)) {
            return "21";
        }
        // 四川 51→22、重庆 50→23（与 RC036 序号一致，非国标码大小序）
        if ("51".equals(prefix)) {
            return "22";
        }
        if ("50".equals(prefix)) {
            return "23";
        }
        if ("52".equals(prefix)) {
            return "24";
        }
        if ("53".equals(prefix)) {
            return "25";
        }
        if ("54".equals(prefix)) {
            return "26";
        }
        if ("61".equals(prefix)) {
            return "27";
        }
        if ("62".equals(prefix)) {
            return "28";
        }
        if ("63".equals(prefix)) {
            return "29";
        }
        if ("64".equals(prefix)) {
            return "30";
        }
        if ("65".equals(prefix)) {
            return "31";
        }
        if ("71".equals(prefix)) {
            return "32";
        }
        if ("81".equals(prefix)) {
            return "33";
        }
        if ("82".equals(prefix)) {
            return "34";
        }
        return "";
    }

    /**
     * 截取前缀连续数字（区划码）。
     *
     * @param raw 原串
     * @return 数字前缀
     */
    private static String leadingDigits(String raw) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < '0' || c > '9') {
                break;
            }
            out.append(c);
        }
        return out.toString();
    }

    /**
     * 院内首页付费方式码（病案纸表 1～9，或医保存量 90/99）→ HQMS {@code A46C}（RC032）。
     *
     * <p>1职工 2居民 3新农合 4贫困救助 5商业 6全公费 7全自费 8其他社保 9其他；
     * 职工/居民/新农合出站带小数点细分码（1.1/2.1/3.1）；8/9/99→其他；90→居民。</p>
     *
     * @param homepagePayWayCode 首页 {@code pay_way_code}
     * @return HQMS 付费码；空则 {@link #PAY_WAY_OTHER}
     */
    public static String toHqmsPayWay(String homepagePayWayCode) {
        if (homepagePayWayCode == null || homepagePayWayCode.isBlank()) {
            return PAY_WAY_OTHER;
        }
        String code = homepagePayWayCode.trim();
        if ("1".equals(code) || "01".equals(code)) {
            return "1.1";
        }
        if ("2".equals(code) || "02".equals(code)) {
            return "2.1";
        }
        if ("3".equals(code) || "03".equals(code)) {
            return "3.1";
        }
        if ("4".equals(code) || "04".equals(code)) {
            return "4";
        }
        if ("5".equals(code) || "05".equals(code)) {
            return "5";
        }
        if ("6".equals(code) || "06".equals(code)) {
            return "6";
        }
        if ("7".equals(code) || "07".equals(code)) {
            return "7";
        }
        // 城乡居民 → HQMS 常归「其他」或居民细分；本期出 9
        if ("90".equals(code)) {
            return "2.1";
        }
        if ("99".equals(code) || "8".equals(code) || "9".equals(code)) {
            return PAY_WAY_OTHER;
        }
        return PAY_WAY_OTHER;
    }
}
