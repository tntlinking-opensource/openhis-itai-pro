/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.constants;

import java.time.format.DateTimeFormatter;
import java.util.Set;

/**
 * 电子处方开方/A0001 组装常量。
 *
 * <p>医疗类别 code 与 health {@code YbMedType} / chs {@code MedType} 对齐，仅在本模块使用，禁止运行期互转。</p>
 */
public final class ElepPrescriptionConstants {

    /** 挂号写入 {@code yb_encounter_platform_map} 的普通门诊医疗类别。 */
    public static final String MED_TYPE_GENERAL_OUTPATIENT = "11";

    /** 门诊慢特病。 */
    public static final String MED_TYPE_CHRONIC_SPECIAL = "14";

    /** 门诊慢病。 */
    public static final String MED_TYPE_CHRONIC_DISEASE = "140104";

    /** 门诊特病。 */
    public static final String MED_TYPE_SPECIAL_DISEASE = "140201";

    /** 本方须填病种编码的医疗类别（慢病差异只写电子处方报文，不补 2201）。 */
    public static final Set<String> CHRONIC_MED_TYPES = Set.of(
            MED_TYPE_CHRONIC_SPECIAL,
            MED_TYPE_CHRONIC_DISEASE,
            MED_TYPE_SPECIAL_DISEASE);

    /** 处方类别：西药。 */
    public static final String RX_TYPE_WESTERN = "1";

    /**
     * 处方类别：中药饮片相关（通辽外配意见：不支持电子流转）。
     * <p>2 门诊中药饮片 / 4 急诊中药饮片 / 6 儿科中药饮片 / 9 中药饮片。</p>
     */
    public static final Set<String> RX_TYPE_HERB_CODES = Set.of("2", "4", "6", "9");

    /** 处方项目分类：西药。 */
    public static final String RX_ITEM_TYPE_WESTERN = "11";

    /** 处方项目分类名称：西药。 */
    public static final String RX_ITEM_TYPE_WESTERN_NAME = "西药";

    /** 处方项目分类：中药饮片（rx_item_type_code=13）。 */
    public static final String RX_ITEM_TYPE_HERB = "13";

    /** 中药类别：中药饮片（tcmdrug_type_code=3）。 */
    public static final String TCMDRUG_TYPE_HERB = "3";

    /**
     * 上传成功后告知患者的知情/引导文案（院内口头或打印告知均可）。
     *
     * @param hiRxno 医保处方号，可空
     * @return 引导全文
     */
    public static String patientGuideAfterUpload(String hiRxno) {
        StringBuilder sb = new StringBuilder();
        sb.append("电子处方已上传医保。请向患者说明：\n");
        sb.append("1. 打开「内蒙古医保」微信小程序或医保 APP →「双通道药品电子处方服务」查询本方；\n");
        sb.append("2. 自主选择在售药店到店取药或配送，医院及医师不得指定药店；\n");
        sb.append("3. 电子处方有效期一般为 72 小时，请及时取药；\n");
        sb.append("4. 药店无法下载电子方时，可持已盖外配章的纸质处方购药。");
        if (hiRxno != null && !hiRxno.isBlank()) {
            sb.append("\n医保处方号：").append(hiRxno.trim());
        }
        return sb.toString();
    }

    /**
     * 是否中药饮片处方类别。
     *
     * @param rxTypeCode 处方类别
     * @return 饮片类为 true
     */
    public static boolean isHerbRxType(String rxTypeCode) {
        if (rxTypeCode == null || rxTypeCode.isBlank()) {
            return false;
        }
        return RX_TYPE_HERB_CODES.contains(rxTypeCode.trim());
    }

    /**
     * 药品行字段是否明示中药饮片（分类码/名称/剂型）。
     *
     * @param rxItemTypeCode 处方项目分类
     * @param tcmdrugTypeCode 中药类别
     * @param texts          药名、剂型等
     * @return 饮片为 true
     */
    public static boolean looksLikeHerbDrug(String rxItemTypeCode, String tcmdrugTypeCode, String... texts) {
        if (RX_ITEM_TYPE_HERB.equals(trim(rxItemTypeCode))) {
            return true;
        }
        if (TCMDRUG_TYPE_HERB.equals(trim(tcmdrugTypeCode))) {
            return true;
        }
        if (texts == null) {
            return false;
        }
        for (String text : texts) {
            String value = trim(text);
            if (value != null && value.contains("饮片")) {
                return true;
            }
        }
        return false;
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 业务类型：定点医疗机构就诊。 */
    public static final String BIZ_TYPE_FIXMEDINS = "01";

    /** 就诊凭证类型：身份证号。 */
    public static final String MDTRT_CERT_TYPE_ID_CARD = "02";

    /** 人员证件类型：居民身份证。 */
    public static final String PSN_CERT_TYPE_ID_CARD = "01";

    /** 门诊住院标识：门诊。 */
    public static final String OTP_IPT_FLAG_OUTPATIENT = "1";

    /** 门诊住院标识：住院。 */
    public static final String OTP_IPT_FLAG_INPATIENT = "2";

    /** 平台性别：男。 */
    public static final String GEND_MALE = "1";

    /** 平台性别：女。 */
    public static final String GEND_FEMALE = "2";

    /** 平台性别：未知。 */
    public static final String GEND_UNKNOWN = "9";

    /** HIS 行政性别：男。 */
    public static final String HIS_GENDER_MALE = "MALE";

    /** HIS 行政性别：女。 */
    public static final String HIS_GENDER_FEMALE = "FEMALE";

    /** HIS 就诊类别：门诊。 */
    public static final String HIS_ENCOUNTER_CLASS_AMB = "AMB";

    /** 特殊病种标志：否。 */
    public static final String SP_DISE_FLAG_NO = "0";

    /** 特殊病种标志：是。 */
    public static final String SP_DISE_FLAG_YES = "1";

    /** 主诊断标志。 */
    public static final String MAINDIAG_FLAG_YES = "1";

    /** 医院审批标志默认（目录限制未启用时按实际情况）。 */
    public static final String HOSP_APPR_FLAG_DEFAULT = "0";

    /** 是否标志：否。 */
    public static final String FLAG_NO = "0";

    /** 是否标志：是。 */
    public static final String FLAG_YES = "1";

    /** 默认处方有效天数。 */
    public static final String DEFAULT_VALI_DAYS = "3";

    /** 续方标志默认：否（3-03 预留，显式传 0）。 */
    public static final String RX_COTN_FLAG_NO = "0";

    /** 长期处方标志默认：否。 */
    public static final String LONG_RX_FLAG_NO = "0";

    /** 复用标志默认：否。 */
    public static final String REPT_FLAG_NO = "0";

    /** 诊断顺序号（本页独立开方仅一条主诊断）。 */
    public static final String DIAG_SRT_NO_MAIN = "1";

    /** 诊断类型：西医诊断。 */
    public static final String DIAG_TYPE_WESTERN = "1";

    /** 3-03 开方/就诊时间格式。 */
    public static final String PRSC_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    /** 3-03 开方/就诊时间格式化器。 */
    public static final DateTimeFormatter PRSC_TIME_FORMATTER = DateTimeFormatter.ofPattern(PRSC_TIME_PATTERN);

    /** 院内处方号前缀。 */
    public static final String HOSP_RXNO_PREFIX = "E";

    /** 3-03 A.9 开单医生职称默认：主治医师（医师档案未维护职称时兜底，避免预核验必填失败）。 */
    public static final String DEFAULT_DR_PROFTTL_CODG = "233";

    /** 3-03 A.9 开单医生职称名称默认。 */
    public static final String DEFAULT_DR_PROFTTL_NAME = "主治医师";

    /** 3-03 A.10 审方药师职称默认：药师。 */
    public static final String DEFAULT_PHAR_PROFTTL_CODG = "2.4";

    /** 3-03 A.10 审方药师职称名称默认。 */
    public static final String DEFAULT_PHAR_PROFTTL_NAME = "药师";

    private ElepPrescriptionConstants() {
    }

    /**
     * 3-03 A.9 医生职称编码 → 名称。
     *
     * @param code 职称编码
     * @return 名称；未知编码原样返回 code
     */
    public static String drProfttlNameOf(String code) {
        if (code == null || code.isBlank()) {
            return DEFAULT_DR_PROFTTL_NAME;
        }
        return switch (code.trim()) {
            case "231" -> "主任医师";
            case "232" -> "副主任医师";
            case "233" -> "主治医师";
            case "234" -> "医师";
            case "235" -> "医士";
            default -> code.trim();
        };
    }

    /**
     * 3-03 A.10 药师职称编码 → 名称。
     *
     * @param code 职称编码
     * @return 名称；未知编码原样返回 code
     */
    public static String pharProfttlNameOf(String code) {
        if (code == null || code.isBlank()) {
            return DEFAULT_PHAR_PROFTTL_NAME;
        }
        return switch (code.trim()) {
            case "1" -> "执业药师";
            case "2" -> "卫生技术职称";
            case "2.1" -> "主任药师";
            case "2.2" -> "副主任药师";
            case "2.3" -> "主管药师";
            case "2.4" -> "药师";
            case "2.5" -> "药士";
            default -> code.trim();
        };
    }

    /**
     * 本方医疗类别是否属于慢病（须填病种，但仍只用挂号 map(11) 的 {@code mdtrt_id}）。
     *
     * @param medType 本方医疗类别 code
     * @return 慢病为 true
     */
    public static boolean isChronicMedType(String medType) {
        if (medType == null || medType.isBlank()) {
            return false;
        }
        return CHRONIC_MED_TYPES.contains(medType.trim());
    }

    /**
     * 医生不选手选普通门诊/慢病：有病种则按门诊慢特病，否则普通门诊。
     *
     * @param diseCodg 慢病病种编码
     * @param diseName 慢病病种名称
     * @return {@code 14} 或 {@code 11}
     */
    public static String resolveMedTypeFromDisease(String diseCodg, String diseName) {
        if (diseCodg == null || diseCodg.isBlank()) {
            return MED_TYPE_GENERAL_OUTPATIENT;
        }
        if (diseName == null || diseName.isBlank()) {
            return MED_TYPE_GENERAL_OUTPATIENT;
        }
        return MED_TYPE_CHRONIC_SPECIAL;
    }
}
