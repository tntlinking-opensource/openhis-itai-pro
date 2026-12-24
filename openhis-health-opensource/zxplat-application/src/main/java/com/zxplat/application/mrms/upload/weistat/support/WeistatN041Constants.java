/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.weistat.support;

import com.zxplat.domain.share.constants.MrmsConstants;

import java.math.BigDecimal;

/**
 * 卫统导出渠道字面量与 N041 出站码对照（国籍/婚姻/关系/过敏/血型/切口/再住院/手术费父项等）。
 */
public final class WeistatN041Constants {

    /**
     * CSV 字符集名。
     *
     * <p>与国基老 EMR {@code cvsExport_N041} 一致用 UTF-8（直报能识别 USERNAME/汇总户）；
     * HQMS 仍是 GBK，勿与本常量混用。</p>
     */
    public static final String CSV_CHARSET_NAME = "UTF-8";

    /** CSV MIME（UTF-8）。 */
    public static final String CSV_CONTENT_TYPE = "text/csv;charset=UTF-8";

    /** 文件名前缀（表号 N041）。 */
    public static final String FILE_PREFIX = "N041_";

    /** 文件后缀。 */
    public static final String FILE_SUFFIX = ".csv";

    /** 单次导出病案主键上限（防一次 loadPage 过多）。 */
    public static final int MAX_EXPORT_CASE_RECORDS = 200;

    /** 付费方式：其他（N041 YLFKFS）。 */
    public static final String PAY_WAY_OTHER = "99";

    /** 卫统国籍：中国（直报字典码；院内常见 156 / CHN / 中国）。 */
    public static final String NATIONALITY_CHINA = "CHN";

    /**
     * 空<strong>文本</strong>占位（对齐国基：工作单位/联系人等空时写 {@code -}）。
     *
     * <p>仅用于非字典码字段；职业/婚姻等码字段禁止瞎填，须首页真码或字典对照。</p>
     */
    public static final String EMPTY_PLACEHOLDER = "-";

    /** 联系人关系缺省：其他（国基老导出写死 {@code 8}）。 */
    public static final String DEFAULT_CONTACT_RELATION = "8";

    /** 药物过敏缺省：无（国基老 N041 {@code GMFlag} 空→{@code 1}；直报 {@code !BLANK(C22)}）。 */
    public static final String DEFAULT_DRUG_ALLERGY_NONE = "1";

    /**
     * 31 天再住院计划缺省：无（国基老导出多数 {@code 1}；直报 {@code !BLANK(D39)}）。
     */
    public static final String DEFAULT_RINP31_NONE = "1";

    /** 禁止实例化。 */
    private WeistatN041Constants() {
    }

    /**
     * 医保切口愈合组合码拆成 N041 分列后的结果。
     *
     * @param qkdj   切口等级（0/1/2/3；无则空串）
     * @param qkyhlb 愈合类别（1/2/3；「其他」愈合空串）
     */
    public record IncisionHealSplit(String qkdj, String qkyhlb) {
    }

    /**
     * 首页药物过敏码 → 卫统 N041 {@code YWGM}（1无 / 2有）。
     *
     * <p>纸表 {@code 2}/文案「有」「是」→ {@code 2}；空、{@code 1}、医保 {@code 0} 及其他 → {@link #DEFAULT_DRUG_ALLERGY_NONE}。
     * 对齐国基老导出与 HQMS {@code C24C}。</p>
     *
     * @param homepageDrugAllergyCode 首页 {@code drug_allergy_code}
     * @return {@code 1} 或 {@code 2}
     */
    public static String toN041DrugAllergy(String homepageDrugAllergyCode) {
        if (homepageDrugAllergyCode == null || homepageDrugAllergyCode.isBlank()) {
            return DEFAULT_DRUG_ALLERGY_NONE;
        }
        String code = homepageDrugAllergyCode.trim();
        if ("2".equals(code) || "有".equals(code) || "是".equals(code)) {
            return "2";
        }
        return DEFAULT_DRUG_ALLERGY_NONE;
    }

    /**
     * 院内国籍码 → 卫统 N041 {@code GJ}。
     *
     * <p>直报拒收数字国标 {@code 156}；空或中国口径 → {@link #NATIONALITY_CHINA}（院点默认中国）。</p>
     *
     * @param homepageNtlyCode 首页 {@code ntly_code}
     * @return 卫统国籍码；空默认 {@code CHN}
     */
    public static String toN041Nationality(String homepageNtlyCode) {
        // 未填国籍：院点默认中国（直报必填口径）
        if (homepageNtlyCode == null || homepageNtlyCode.isBlank()) {
            return NATIONALITY_CHINA;
        }
        String code = homepageNtlyCode.trim();
        // 中国：国标数字 / 英文 / 中文名
        if ("156".equals(code) || "CHN".equalsIgnoreCase(code) || "中国".equals(code)) {
            return NATIONALITY_CHINA;
        }
        return code;
    }

    /**
     * 规范化出站过敏药名：空或「无过敏」字样 → 空串（避免首页填「无」却出 {@code YWGM=2}）。
     *
     * @param allergyDrugName 首页或回补药名
     * @return 真药名；伪「无」→ 空串
     */
    public static String normalizeN041AllergyDrugName(String allergyDrugName) {
        if (allergyDrugName == null || allergyDrugName.isBlank()) {
            return "";
        }
        String name = allergyDrugName.trim();
        // 首页误填「无 / 无过敏 / NKDA / -」视为无药名
        if ("无".equals(name)
                || "无过敏".equals(name)
                || "无药物过敏".equals(name)
                || "NKDA".equalsIgnoreCase(name)
                || "-".equals(name)) {
            return "";
        }
        return name;
    }

    /**
     * 药物过敏出站：有真药名 → {@code 2}/{@code GMYW}；无药名一律 {@code 1}（业务上有过敏须先皮试落药名）。
     *
     * <p>先经 {@link #normalizeN041AllergyDrugName}；字面「无」不算有过敏。</p>
     *
     * @param allergyDrugName 已解析的过敏药物名（可多药逗号拼接）；空则视为无
     * @return {@code 1} 或 {@code 2}
     */
    public static String toN041DrugAllergyByDrugName(String allergyDrugName) {
        String name = normalizeN041AllergyDrugName(allergyDrugName);
        if (name.isEmpty()) {
            return DEFAULT_DRUG_ALLERGY_NONE;
        }
        return "2";
    }

    /**
     * 首页纸表婚姻码 → 卫统 N041 {@code HY}（对齐国基老导出 / 4401 {@code mrg_stas}）。
     *
     * <p>纸表 {@code 1/2/3/4/9} → {@code 10/20/30/40/90}；已是两位医保码原样。</p>
     *
     * @param homepageMrgStasCode 首页 {@code mrg_stas_code}
     * @return 卫统婚姻码；空则空串（不瞎填）
     */
    public static String toN041Marital(String homepageMrgStasCode) {
        if (homepageMrgStasCode == null || homepageMrgStasCode.isBlank()) {
            return "";
        }
        String code = homepageMrgStasCode.trim();
        if ("1".equals(code)) {
            return "10";
        }
        if ("2".equals(code)) {
            return "20";
        }
        if ("3".equals(code)) {
            return "30";
        }
        if ("4".equals(code)) {
            return "40";
        }
        if ("9".equals(code)) {
            return "90";
        }
        // 已是 10/20/30/40/90 等细码：原样
        return code;
    }

    /**
     * 医保联系人关系细码 → 卫统 N041 {@code GX}（GB/T 4761 <strong>一位</strong>码）。
     *
     * <p>两位码取十位归类：10x→1 配偶、20x→2 子、30x→3 女、40x→4 孙、50x→5 父母、
     * 60x→6 祖父母、70x→7 兄弟姐妹；01/02 本人户主与 80+/97/99 及其他 → {@code 8} 其他。
     * 空 → {@link #DEFAULT_CONTACT_RELATION}。</p>
     *
     * @param homepageConerRltsCode 首页 {@code coner_rlts_code}（常为医保两位）
     * @return 一位卫统关系码
     */
    public static String toN041ContactRelation(String homepageConerRltsCode) {
        if (homepageConerRltsCode == null || homepageConerRltsCode.isBlank()) {
            return DEFAULT_CONTACT_RELATION;
        }
        String code = homepageConerRltsCode.trim();
        // 已是一位 GB/T4761
        if (code.matches("^[0-8]$")) {
            return code;
        }
        // 一位数字补零后的本人/户主
        if ("01".equals(code) || "02".equals(code) || "0".equals(code)) {
            return DEFAULT_CONTACT_RELATION;
        }
        // 两位细码：按十位归入一位码
        if (code.matches("^\\d{2}$")) {
            int tens = code.charAt(0) - '0';
            if (tens >= 1 && tens <= 7) {
                return String.valueOf(tens);
            }
            // 80+ / 90+ / 99 → 其他
            return DEFAULT_CONTACT_RELATION;
        }
        // 未知形态：其他
        return DEFAULT_CONTACT_RELATION;
    }

    /**
     * ABO 血型 → 卫统 N041 {@code XX}（纸表 1～6）。
     *
     * <p>医保 {@code blotype_abo} 未查 {@code 9} → 纸表 {@code 6}；已是 1～6 原样；空不瞎填。</p>
     *
     * @param homepageAboCode 首页 {@code abo_code}
     * @return 卫统血型码；空则空串
     */
    public static String toN041Abo(String homepageAboCode) {
        if (homepageAboCode == null || homepageAboCode.isBlank()) {
            return "";
        }
        String code = homepageAboCode.trim();
        // 医保未查 → 纸表未查
        if ("9".equals(code)) {
            return "6";
        }
        return code;
    }

    /**
     * 出院 31 天再住院计划 → 卫统 N041 {@code SFZZYJH}。
     *
     * <p>空 → {@link #DEFAULT_RINP31_NONE}（无）。标「有」({@code 2}) 但目的空时，直报要求
     * {@code if(D39="2",!BLANK(J39))}，出站降为 {@code 1}（避免有计划无目的被拒）。</p>
     *
     * @param homepageRinp31Flag    首页 {@code rinp31_flag}
     * @param homepageRinp31Purpose 首页 {@code rinp31_purpose}（有计划时必填）
     * @return {@code 1} 或 {@code 2}
     */
    public static String toN041Rinp31(String homepageRinp31Flag, String homepageRinp31Purpose) {
        if (homepageRinp31Flag == null || homepageRinp31Flag.isBlank()) {
            return DEFAULT_RINP31_NONE;
        }
        String flag = homepageRinp31Flag.trim();
        // 「有」但未填目的：联锁必填，按无出站
        if ("2".equals(flag) || "有".equals(flag)) {
            if (homepageRinp31Purpose == null || homepageRinp31Purpose.isBlank()) {
                return DEFAULT_RINP31_NONE;
            }
            return "2";
        }
        return flag;
    }

    /**
     * 医保 {@code sinc_heal_lv_code} 组合码 → N041 {@code QKDJ}/{@code QKYHLB} 分列。
     *
     * <p>首页双列常同写组合码（如 {@code 10}/{@code 11}）；直报分列拒收两位组合码。
     * 对照：1→I/甲、4→II/甲、7→III/甲；10/11/12 为「切口/其他」时愈合列空。</p>
     *
     * @param oprnIncisionCode 切口列（可与愈合同为组合码）
     * @param healGradeCode    愈合列（4401 真源优先）
     * @return 分列码；无法识别则两列皆空（避免把非法码写出站）
     */
    public static IncisionHealSplit toN041IncisionHeal(String oprnIncisionCode, String healGradeCode) {
        String incision = "";
        if (oprnIncisionCode != null) {
            incision = oprnIncisionCode.trim();
        }
        String heal = "";
        if (healGradeCode != null) {
            heal = healGradeCode.trim();
        }
        // 双列同码或仅一侧有值：按组合码拆
        if (!incision.isEmpty() && !heal.isEmpty() && incision.equals(heal)) {
            return splitSincHealCombined(incision);
        }
        if (heal.isEmpty() && !incision.isEmpty()) {
            return splitSincHealCombined(incision);
        }
        if (incision.isEmpty() && !heal.isEmpty()) {
            return splitSincHealCombined(heal);
        }
        // 双列异码：优先愈合列组合码；否则视为历史真分列
        if (!heal.isEmpty()) {
            IncisionHealSplit fromHeal = splitSincHealCombined(heal);
            if (!fromHeal.qkdj().isEmpty() || !fromHeal.qkyhlb().isEmpty()) {
                return fromHeal;
            }
        }
        if (!incision.isEmpty()) {
            IncisionHealSplit fromIncision = splitSincHealCombined(incision);
            if (!fromIncision.qkdj().isEmpty() || !fromIncision.qkyhlb().isEmpty()) {
                return fromIncision;
            }
        }
        // 未识别组合码且两侧皆空
        return new IncisionHealSplit("", "");
    }

    /**
     * 手术治疗费出站：父项 {@code rgtrt_trt_fee} 至少盖住麻醉费+手术费。
     *
     * <p>与首页快照 {@link MrmsConstants#resolveSurgicalTrtFee} 同口径；出站再兜一层，
     * 兼容尚未重统的旧快照。</p>
     *
     * @param surgicalTrtFee 父项手术治疗费；可空
     * @param anstFee       麻醉费；可空
     * @param oprnFee       手术费；可空
     * @return 出站用父项金额；皆空则 null
     */
    public static BigDecimal resolveN041SurgicalTrtFee(
            BigDecimal surgicalTrtFee,
            BigDecimal anstFee,
            BigDecimal oprnFee) {
        return MrmsConstants.resolveSurgicalTrtFee(surgicalTrtFee, anstFee, oprnFee);
    }

    /**
     * 西药费出站：父项 {@code wm_fee} = 西药分项 + 抗菌药物费用。
     *
     * <p>与首页快照 {@link MrmsConstants#resolveWmFee} 同口径；出站再兜一层，
     * 兼容尚未重统的旧快照（避免 XYF &lt; KJYWF）。</p>
     *
     * @param wmFee       西药分项；可空
     * @param abtlMednFee 抗菌药物费用；可空
     * @return 出站用西药费；皆空则 null
     */
    public static BigDecimal resolveN041WmFee(BigDecimal wmFee, BigDecimal abtlMednFee) {
        return MrmsConstants.resolveWmFee(wmFee, abtlMednFee);
    }

    /**
     * 将已知 {@code sinc_heal_lv_code} 拆成切口等级 + 愈合类别。
     *
     * @param combined 组合码
     * @return 分列；未知码 → 双空
     */
    private static IncisionHealSplit splitSincHealCombined(String combined) {
        if (combined == null || combined.isBlank()) {
            return new IncisionHealSplit("", "");
        }
        String code = combined.trim();
        // 0 类切口：直报 CodeStr(切口愈合等级) 拒收 0；两列空则跳过校验
        if ("0".equals(code)) {
            return new IncisionHealSplit("", "");
        }
        // I 类
        if ("1".equals(code)) {
            return new IncisionHealSplit("1", "1");
        }
        if ("2".equals(code)) {
            return new IncisionHealSplit("1", "2");
        }
        if ("3".equals(code)) {
            return new IncisionHealSplit("1", "3");
        }
        if ("10".equals(code)) {
            return new IncisionHealSplit("1", "");
        }
        // II 类
        if ("4".equals(code)) {
            return new IncisionHealSplit("2", "1");
        }
        if ("5".equals(code)) {
            return new IncisionHealSplit("2", "2");
        }
        if ("6".equals(code)) {
            return new IncisionHealSplit("2", "3");
        }
        if ("11".equals(code)) {
            return new IncisionHealSplit("2", "");
        }
        // III 类
        if ("7".equals(code)) {
            return new IncisionHealSplit("3", "1");
        }
        if ("8".equals(code)) {
            return new IncisionHealSplit("3", "2");
        }
        if ("9".equals(code)) {
            return new IncisionHealSplit("3", "3");
        }
        if ("12".equals(code)) {
            return new IncisionHealSplit("3", "");
        }
        // 99 其他切口：分列无对应码，空出避免 CodeStr 拒收
        if ("99".equals(code)) {
            return new IncisionHealSplit("", "");
        }
        return new IncisionHealSplit("", "");
    }

    /**
     * 院内首页付费方式码（医保 medfee_paymtd_code）→ 卫统 N041 {@code YLFKFS}。
     *
     * <p>1～7 出站补零；90/99 原样；遗留 8/9 → 99。</p>
     *
     * @param homepagePayWayCode 首页 {@code pay_way_code}
     * @return 两位 N041 码；空则 {@link #PAY_WAY_OTHER}
     */
    public static String toN041PayWay(String homepagePayWayCode) {
        if (homepagePayWayCode == null || homepagePayWayCode.isBlank()) {
            return PAY_WAY_OTHER;
        }
        String code = homepagePayWayCode.trim();
        if ("1".equals(code)) {
            return "01";
        }
        if ("2".equals(code)) {
            return "02";
        }
        if ("3".equals(code)) {
            return "03";
        }
        if ("4".equals(code)) {
            return "04";
        }
        if ("5".equals(code)) {
            return "05";
        }
        if ("6".equals(code)) {
            return "06";
        }
        if ("7".equals(code)) {
            return "07";
        }
        // 城乡居民 / 其他（医保码）
        if ("90".equals(code) || "99".equals(code)) {
            return code;
        }
        // 遗留：其他社保 / 其他（旧 1～9 口径）
        if ("8".equals(code) || "9".equals(code)) {
            return PAY_WAY_OTHER;
        }
        // 已是两位码则原样（兼容手填 01…）
        if (code.length() == 2) {
            return code;
        }
        return PAY_WAY_OTHER;
    }
}
