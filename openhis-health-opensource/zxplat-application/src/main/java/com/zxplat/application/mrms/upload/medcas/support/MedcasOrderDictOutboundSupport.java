/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.support;

import com.zxplat.domain.custom.frequency.entity.Frequency;
import com.zxplat.domain.custom.frequency.service.FrequencyQueryService;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.terminology.entity.Concept;
import com.zxplat.domain.terminology.service.CodeSystemQueryService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 4402 药品行术语出站对照：院内频次/用法/剂型 → 医保码与名称。
 *
 * <p>口径（应用侧组包真源）：</p>
 * <ul>
 *   <li>频次：优先对照 {@code elep_rate_code} 国标数字码；{@code used_frqu} 字母种子仅作回退；未命中传空，禁止透传院内 QD。</li>
 *   <li>途径：院内 {@code method_code} 与国标给药途径同码空间，出站透传码并补术语展示名。</li>
 *   <li>剂型：药典 {@code dose_form_code} 对照术语 {@code drug_dosform}；禁止 {@code doseFrom}；不查国家目录。</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class MedcasOrderDictOutboundSupport {

    /** 展示名括号内拉丁别名，如「每天1次（qd）」→ qd。 */
    private static final Pattern LATIN_ALIAS_IN_PARENS =
            Pattern.compile("[（(]\\s*([A-Za-z0-9]+)\\s*[）)]");

    private final CodeSystemQueryService codeSystemQueryService;
    private final FrequencyQueryService frequencyQueryService;

    /**
     * 装载一次对照快照（assemble 入口调用，避免逐行反复打术语/频次表）。
     *
     * @return 对照索引；术语缺失时对应 Map 为空
     */
    public DictSnapshot loadSnapshot() {
        Map<String, String> rateNameByCode = new HashMap<>();
        for (Frequency frequency : frequencyQueryService.listActiveFrequencies()) {
            if (frequency == null) {
                continue;
            }
            String rateCode = trimToNull(frequency.getRateCode());
            if (rateCode == null) {
                continue;
            }
            String name = trimToNull(frequency.getName());
            if (name == null) {
                name = "";
            }
            rateNameByCode.put(rateCode, name);
        }

        List<Concept> elepRates =
                codeSystemQueryService.findConceptsByCodeSystemName(TerminologyCodeSystemNameConstants.ELEP_RATE_CODE);
        List<Concept> usedFrqu =
                codeSystemQueryService.findConceptsByCodeSystemName(TerminologyCodeSystemNameConstants.USED_FRQU);
        List<Concept> drugDosforms =
                codeSystemQueryService.findConceptsByCodeSystemName(TerminologyCodeSystemNameConstants.DRUG_DOSFORM);
        List<Concept> methods =
                codeSystemQueryService.findConceptsByCodeSystemName(TerminologyCodeSystemNameConstants.METHOD_CODE);
        List<Concept> doseForms =
                codeSystemQueryService.findConceptsByCodeSystemName(TerminologyCodeSystemNameConstants.DOSE_FORM_CODE);

        return new DictSnapshot(
                rateNameByCode,
                indexByCode(elepRates),
                indexByNormalizedDisplay(elepRates),
                indexLatinAliasToCode(elepRates),
                indexByCode(usedFrqu),
                indexByNormalizedDisplay(usedFrqu),
                indexLatinAliasToCode(usedFrqu),
                indexByCode(drugDosforms),
                indexByNormalizedDisplay(drugDosforms),
                indexByCode(methods),
                indexByCode(doseForms));
    }

    /**
     * 院内 {@code rate_code} → 4402 {@code medn_use_frqu}（医保使用频次码）。
     *
     * @param rateCode 医嘱频次码（如 QD、Q12H、11）
     * @param snapshot {@link #loadSnapshot()} 结果
     * @return 医保频次码；无对照则空串
     */
    public String resolveMednUseFrqu(String rateCode, DictSnapshot snapshot) {
        String code = trimToNull(rateCode);
        if (code == null || snapshot == null) {
            return "";
        }
        // 已是国标数字频次码（elep_rate_code）
        Concept elepByCode = snapshot.getElepRateByCode().get(code);
        if (elepByCode != null) {
            return emptyIfNull(elepByCode.getCode());
        }
        // 拉丁别名：QD → 每天1次（qd）→ 11
        String fromElepAlias = snapshot.getElepRateCodeByLatinAlias().get(normalizeLatinToken(code));
        if (fromElepAlias != null) {
            return fromElepAlias;
        }
        // 院内频次中文名 → elep 展示名归一化匹配
        String hisName = trimToNull(snapshot.getRateNameByCode().get(code));
        if (hisName != null) {
            Concept byName = snapshot.getElepRateByNormalizedDisplay().get(normalizeDisplay(hisName));
            if (byName != null) {
                return emptyIfNull(byName.getCode());
            }
        }
        // 把 rate_code 自身当展示文案再试（少数院点直接存中文）
        Concept elepBySelf = snapshot.getElepRateByNormalizedDisplay().get(normalizeDisplay(code));
        if (elepBySelf != null) {
            return emptyIfNull(elepBySelf.getCode());
        }

        // 回退 used_frqu（种子字母码 QD/BID…）
        Concept usedByCode = snapshot.getUsedFrquByCode().get(code);
        if (usedByCode != null) {
            return emptyIfNull(usedByCode.getCode());
        }
        String fromUsedAlias = snapshot.getUsedFrquCodeByLatinAlias().get(normalizeLatinToken(code));
        if (fromUsedAlias != null) {
            return fromUsedAlias;
        }
        if (hisName != null) {
            Concept usedByName = snapshot.getUsedFrquByNormalizedDisplay().get(normalizeDisplay(hisName));
            if (usedByName != null) {
                return emptyIfNull(usedByName.getCode());
            }
        }
        // 未对照：禁止透传院内码，避免省端字典拒收
        return "";
    }

    /**
     * 院内 {@code method_code} → 4402 途径码 + 名称（同码空间，补术语名）。
     *
     * @param methodCode 医嘱用法码
     * @param snapshot   对照快照
     * @return 途径码与名称；码空则双空串
     */
    public CodeNamePair resolveDrugUsedWay(String methodCode, DictSnapshot snapshot) {
        String code = trimToNull(methodCode);
        if (code == null || snapshot == null) {
            return CodeNamePair.empty();
        }
        Concept concept = snapshot.getMethodByCode().get(code);
        if (concept != null) {
            return new CodeNamePair(emptyIfNull(concept.getCode()), emptyIfNull(concept.getDisplay()));
        }
        // 术语未维护时仍出站院内码（与国标给药途径同码约定），名称空
        return new CodeNamePair(code, "");
    }

    /**
     * 药典 {@code dose_form_code} → 4402 {@code drug_dosform} / {@code drug_dosform_name}。
     *
     * <p>禁止传入 {@code doseFrom}（剂量来源整数）。不查国家药品目录。</p>
     *
     * @param doseFormCode 药典剂型术语码
     * @param snapshot     对照快照
     * @return 国标剂型码与名称；无对照则双空串
     */
    public CodeNamePair resolveDrugDosform(String doseFormCode, DictSnapshot snapshot) {
        if (snapshot == null) {
            return CodeNamePair.empty();
        }
        String code = trimToNull(doseFormCode);
        if (code == null) {
            return CodeNamePair.empty();
        }
        // 药典已存国标剂型码（罕见但合法）
        Concept nationalByCode = snapshot.getDrugDosformByCode().get(code);
        if (nationalByCode != null) {
            return new CodeNamePair(
                    emptyIfNull(nationalByCode.getCode()),
                    emptyIfNull(nationalByCode.getDisplay()));
        }
        Concept hisForm = snapshot.getDoseFormByCode().get(code);
        if (hisForm == null) {
            return CodeNamePair.empty();
        }
        String hisDisplay = trimToNull(hisForm.getDisplay());
        if (hisDisplay == null) {
            return CodeNamePair.empty();
        }
        Concept byName = snapshot.getDrugDosformByNormalizedDisplay().get(normalizeDisplay(hisDisplay));
        if (byName == null) {
            return CodeNamePair.empty();
        }
        return new CodeNamePair(emptyIfNull(byName.getCode()), emptyIfNull(byName.getDisplay()));
    }

    /**
     * 按概念 code 建索引（同码后写覆盖前写）。
     *
     * @param concepts 术语概念列表
     * @return code → Concept
     */
    private Map<String, Concept> indexByCode(List<Concept> concepts) {
        Map<String, Concept> map = new HashMap<>();
        if (concepts == null) {
            return map;
        }
        for (Concept concept : concepts) {
            if (concept == null) {
                continue;
            }
            String code = trimToNull(concept.getCode());
            if (code == null) {
                continue;
            }
            map.put(code, concept);
        }
        return map;
    }

    /**
     * 按归一化展示名建索引，供中文名对照。
     *
     * @param concepts 术语概念列表
     * @return normalizeDisplay(display) → Concept
     */
    private Map<String, Concept> indexByNormalizedDisplay(List<Concept> concepts) {
        Map<String, Concept> map = new HashMap<>();
        if (concepts == null) {
            return map;
        }
        for (Concept concept : concepts) {
            if (concept == null) {
                continue;
            }
            String display = trimToNull(concept.getDisplay());
            if (display == null) {
                continue;
            }
            String key = normalizeDisplay(display);
            if (key.isEmpty()) {
                continue;
            }
            // 先写入者不被覆盖，保留排序靠前的国标项
            if (!map.containsKey(key)) {
                map.put(key, concept);
            }
        }
        return map;
    }

    /**
     * 从展示名括号提取拉丁别名 → 概念码（如 qd→11）。
     *
     * @param concepts 术语概念列表
     * @return 小写拉丁别名 → code
     */
    private Map<String, String> indexLatinAliasToCode(List<Concept> concepts) {
        Map<String, String> map = new HashMap<>();
        if (concepts == null) {
            return map;
        }
        for (Concept concept : concepts) {
            if (concept == null) {
                continue;
            }
            String display = trimToNull(concept.getDisplay());
            String code = trimToNull(concept.getCode());
            if (display == null || code == null) {
                continue;
            }
            Matcher matcher = LATIN_ALIAS_IN_PARENS.matcher(display);
            if (!matcher.find()) {
                continue;
            }
            String alias = normalizeLatinToken(matcher.group(1));
            if (alias.isEmpty()) {
                continue;
            }
            if (!map.containsKey(alias)) {
                map.put(alias, code);
            }
        }
        return map;
    }

    /**
     * 频次/剂型展示名归一化：去括号别名、统一「每天/次」写法，便于院内名与国标名对齐。
     *
     * @param raw 原始展示名或频次名
     * @return 归一化键；入参空则空串
     */
    static String normalizeDisplay(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return "";
        }
        String noParens = LATIN_ALIAS_IN_PARENS.matcher(value).replaceAll("");
        String compact = noParens.replace(" ", "").replace("　", "");
        compact = compact.replace("每日", "每天");
        compact = compact.replace("一次", "1次");
        compact = compact.replace("两次", "2次");
        compact = compact.replace("二次", "2次");
        compact = compact.replace("三次", "3次");
        compact = compact.replace("四次", "4次");
        compact = compact.replace("五次", "5次");
        compact = compact.replace("六次", "6次");
        return compact.toLowerCase(Locale.ROOT);
    }

    /**
     * 拉丁频次别名归一化（大小写折叠）。
     *
     * @param raw 如 QD、bid
     * @return 小写 token；空则空串
     */
    private static String normalizeLatinToken(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT);
    }

    /**
     * null/空白 → 空串。
     *
     * @param value 原值
     * @return 非空串或 ""
     */
    private static String emptyIfNull(String value) {
        String v = trimToNull(value);
        if (v == null) {
            return "";
        }
        return v;
    }

    /**
     * 一次 assemble 内复用的术语/频次索引。
     */
    @Getter
    public static final class DictSnapshot {
        /** 院内 rate_code → 频次中文名。 */
        private final Map<String, String> rateNameByCode;
        /** elep_rate_code：code → Concept。 */
        private final Map<String, Concept> elepRateByCode;
        /** elep_rate_code：归一化 display → Concept。 */
        private final Map<String, Concept> elepRateByNormalizedDisplay;
        /** elep：拉丁别名 → code。 */
        private final Map<String, String> elepRateCodeByLatinAlias;
        /** used_frqu：code → Concept。 */
        private final Map<String, Concept> usedFrquByCode;
        /** used_frqu：归一化 display → Concept。 */
        private final Map<String, Concept> usedFrquByNormalizedDisplay;
        /** used_frqu：拉丁别名 → code。 */
        private final Map<String, String> usedFrquCodeByLatinAlias;
        /** drug_dosform：code → Concept。 */
        private final Map<String, Concept> drugDosformByCode;
        /** drug_dosform：归一化 display → Concept。 */
        private final Map<String, Concept> drugDosformByNormalizedDisplay;
        /** method_code：code → Concept。 */
        private final Map<String, Concept> methodByCode;
        /** dose_form_code：code → Concept。 */
        private final Map<String, Concept> doseFormByCode;

        /**
         * @param rateNameByCode                   院内频次名
         * @param elepRateByCode                   elep 按码
         * @param elepRateByNormalizedDisplay      elep 按名
         * @param elepRateCodeByLatinAlias         elep 拉丁别名
         * @param usedFrquByCode                   used_frqu 按码
         * @param usedFrquByNormalizedDisplay      used_frqu 按名
         * @param usedFrquCodeByLatinAlias         used_frqu 拉丁别名
         * @param drugDosformByCode                国标剂型按码
         * @param drugDosformByNormalizedDisplay   国标剂型按名
         * @param methodByCode                     用法按码
         * @param doseFormByCode                   院内剂型按码
         */
        public DictSnapshot(
                Map<String, String> rateNameByCode,
                Map<String, Concept> elepRateByCode,
                Map<String, Concept> elepRateByNormalizedDisplay,
                Map<String, String> elepRateCodeByLatinAlias,
                Map<String, Concept> usedFrquByCode,
                Map<String, Concept> usedFrquByNormalizedDisplay,
                Map<String, String> usedFrquCodeByLatinAlias,
                Map<String, Concept> drugDosformByCode,
                Map<String, Concept> drugDosformByNormalizedDisplay,
                Map<String, Concept> methodByCode,
                Map<String, Concept> doseFormByCode) {
            this.rateNameByCode = rateNameByCode;
            this.elepRateByCode = elepRateByCode;
            this.elepRateByNormalizedDisplay = elepRateByNormalizedDisplay;
            this.elepRateCodeByLatinAlias = elepRateCodeByLatinAlias;
            this.usedFrquByCode = usedFrquByCode;
            this.usedFrquByNormalizedDisplay = usedFrquByNormalizedDisplay;
            this.usedFrquCodeByLatinAlias = usedFrquCodeByLatinAlias;
            this.drugDosformByCode = drugDosformByCode;
            this.drugDosformByNormalizedDisplay = drugDosformByNormalizedDisplay;
            this.methodByCode = methodByCode;
            this.doseFormByCode = doseFormByCode;
        }
    }

    /**
     * 出站码与名称对。
     */
    @Getter
    public static final class CodeNamePair {
        /** 医保码；无对照为空串。 */
        private final String code;
        /** 医保展示名；无对照为空串。 */
        private final String name;

        /**
         * @param code 码
         * @param name 名
         */
        public CodeNamePair(String code, String name) {
            this.code = code;
            this.name = name;
        }

        /**
         * @return 双空串占位
         */
        public static CodeNamePair empty() {
            return new CodeNamePair("", "");
        }
    }
}
