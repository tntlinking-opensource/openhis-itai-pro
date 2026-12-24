/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 生命体征字典项与明细通用常量（DM-DIA-002 v2.1）。
 *
 * <p>覆盖体温单（AS-IP-NUR-007）、护理记录（AS-IP-NUR-014）、入科体征（AS-IP-NUR-002）
 * 共用的 {@code vital_signs_code} / {@code special_event_code} 编码。</p>
 */
public final class VitalSignConstants {

    /** 明细自然键分隔符（{@code term_code} 与 {@code item_code} 拼接用，非展示字符）。 */
    public static final String NATURAL_KEY_SEPARATOR = "\u0001";

    // --- vital_signs_code：多场景共用体征项 ---

    /** 体温。 */
    public static final String TEMP = "TEMP";

    /** 脉搏。 */
    public static final String PULSE = "PULSE";

    /** 呼吸。 */
    public static final String RESP = "RESP";

    /** 心率。 */
    public static final String HR = "HR";

    /** 收缩压。 */
    public static final String SBP = "SBP";

    /** 舒张压。 */
    public static final String DBP = "DBP";

    /** 身高。 */
    public static final String HEIGHT = "HEIGHT";

    /** 体重。 */
    public static final String WEIGHT = "WEIGHT";

    // --- vital_signs_code：体温单补充项 ---

    /** 入量（体温单 22:00 补充记录）。 */
    public static final String INTAKE = "INTAKE";

    /** 尿量（体温单补充记录）。 */
    public static final String URINE_VOL = "URINE_VOL";

    /** 大便次数（体温单补充记录）。 */
    public static final String STOOL = "STOOL";

    /** 腹围（体温单补充记录）。 */
    public static final String WAIST = "WAIST";

    /** 小便次数（体温单补充记录）。 */
    public static final String URINE_FREQ = "URINE_FREQ";

    /** 引流量（体温单补充记录，院点纸质体温单底部行）。 */
    public static final String DRAIN_VOL = "DRAIN_VOL";

    /** 摄氧浓度（体温单按时点底部行，博德纸质单）。 */
    public static final String OXYGEN_PCT = "OXYGEN_PCT";

    /** 过敏药物（体温单补充记录，国基纸质体温单底部行）。 */
    public static final String ALLERGY_DRUG = "ALLERGY_DRUG";

    /** 备注（体温单补充记录，国基纸质体温单底部行；写明细非主表 remark）。 */
    public static final String REMARK = "REMARK";

    /** 皮试阳性（22:00 槽投影为主表 remark，读写经明细项互转）。 */
    public static final String SKIN_TEST_POSITIVE = "SKIN_TEST_POSITIVE";

    /** 皮试阳性写入主表 remark 时的前缀（与 {@link #SKIN_TEST_POSITIVE} 互转协议）。 */
    public static final String SKIN_TEST_POSITIVE_REMARK_PREFIX = "皮试阳性:";

    /**
     * 其他（历史 22:00 槽投影为主表 remark；国基体温单已改为 {@link #DRAIN_VOL}/{@link #ALLERGY_DRUG}/{@link #REMARK}）。
     */
    public static final String OTHER = "OTHER";

    // --- 护理记录 1:1 payload 明细占位（非 vital_signs_code 字典项） ---

    /**
     * 护理记录整单 JSON 明细的 {@code term_code}。
     *
     * <p>与体温单 EAV 自然键隔离；真数据在 {@code item_json}。</p>
     */
    public static final String NURSING_RECORD_PAYLOAD_TERM_CODE = "nursing_record_payload";

    /**
     * 护理记录整单 JSON 明细的 {@code item_code}。
     */
    public static final String NURSING_RECORD_PAYLOAD_ITEM_CODE = "PAYLOAD";

    /**
     * 护理记录 payload 行占位 {@code item_value}（满足列非空；业务值在 {@code item_json}）。
     */
    public static final String NURSING_RECORD_PAYLOAD_ITEM_VALUE = "{}";

    // --- vital_signs_code：护理记录专用项 ---

    /** 血氧饱和度。 */
    public static final String SPO2 = "SPO2";

    /** 血压（无法拆分时整段写入）。 */
    public static final String BP = "BP";

    /** 意识。 */
    public static final String CONSCIOUSNESS = "CONSCIOUSNESS";

    /** 瞳孔左。 */
    public static final String PUPIL_L = "PUPIL_L";

    /** 瞳孔右。 */
    public static final String PUPIL_R = "PUPIL_R";

    /** 吸氧方式。 */
    public static final String OXYGEN_MODE = "OXYGEN_MODE";

    /** 吸氧。 */
    public static final String OXYGEN_RATE = "OXYGEN_RATE";

    /** 氧流量。 */
    public static final String OXYGEN_FLOW = "OXYGEN_FLOW";

    /** 入量名称。 */
    public static final String INTAKE_NAME = "INTAKE_NAME";

    /** 入量途径。 */
    public static final String INTAKE_ROUTE = "INTAKE_ROUTE";

    /** 出量名称。 */
    public static final String OUTPUT_NAME = "OUTPUT_NAME";

    /** 出量值。 */
    public static final String OUTPUT = "OUTPUT";

    /** 出量颜色性状。 */
    public static final String OUTPUT_CHARACTER = "OUTPUT_CHARACTER";

    /** 皮肤情况。 */
    public static final String SKIN_STATUS = "SKIN_STATUS";

    /** 管路护理。 */
    public static final String TUBE_CARE = "TUBE_CARE";

    private static final List<String> ADMISSION_DETAIL_CODES = List.of(
        HEIGHT, WEIGHT, TEMP, HR, PULSE, RESP, SBP, DBP);

    /**
     * 入科时点槽测量项：锚定 {@code encounter.start_time}，归入对应三测时次。
     */
    private static final List<String> ADMISSION_SLOT_CODES = List.of(TEMP, HR, PULSE, RESP, SBP, DBP);

    /**
     * 入科日补充项：锚定入科日 22:00 槽（与体温单底部身高/体重展示一致）。
     */
    private static final List<String> ADMISSION_DAY_SUPPLEMENT_CODES = List.of(HEIGHT, WEIGHT);

    private static final Set<String> ADMISSION_CODE_SET = Collections.unmodifiableSet(
        new LinkedHashSet<>(ADMISSION_DETAIL_CODES));

    private VitalSignConstants() {
    }

    /**
     * 返回入科明细项编码（含体温，均写明细）。
     *
     * @return 不可变列表
     */
    public static List<String> admissionDetailCodes() {
        return ADMISSION_DETAIL_CODES;
    }

    /**
     * 返回入科时点槽测量项编码（体温/心率/脉搏/呼吸/血压）。
     *
     * @return 不可变列表
     */
    public static List<String> admissionSlotCodes() {
        return ADMISSION_SLOT_CODES;
    }

    /**
     * 返回入科日补充项编码（身高/体重，锚定 22:00）。
     *
     * @return 不可变列表
     */
    public static List<String> admissionDaySupplementCodes() {
        return ADMISSION_DAY_SUPPLEMENT_CODES;
    }

    /**
     * 返回入科体征项编码全集（顺序固定，供 merge 与展示）。
     *
     * @return 不可变列表
     */
    public static List<String> admissionAllCodes() {
        return ADMISSION_DETAIL_CODES;
    }

    /**
     * 判断编码是否属于入科抽屉维护范围。
     *
     * @param code 字典项 code
     * @return 是否入科项
     */
    public static boolean isAdmissionCode(String code) {
        // 业务分支：null 编码不属于入科抽屉范围
        if (code == null) {
            return false;
        }
        return ADMISSION_CODE_SET.contains(code);
    }

    /**
     * 护理记录页涉及的 {@code vital_signs_code} 全集（IF-01 术语子集过滤用）。
     *
     * @return 不可变 code 集合
     */
    public static Set<String> nursingRecordDetailCodes() {
        Set<String> codes = new HashSet<>();
        codes.add(PULSE);
        codes.add(RESP);
        codes.add(HR);
        codes.add(SPO2);
        codes.add(SBP);
        codes.add(DBP);
        codes.add(BP);
        codes.add(CONSCIOUSNESS);
        codes.add(PUPIL_L);
        codes.add(PUPIL_R);
        codes.add(OXYGEN_MODE);
        codes.add(OXYGEN_RATE);
        codes.add(OXYGEN_FLOW);
        codes.add(INTAKE_NAME);
        codes.add(INTAKE);
        codes.add(INTAKE_ROUTE);
        codes.add(OUTPUT_NAME);
        codes.add(OUTPUT);
        codes.add(OUTPUT_CHARACTER);
        codes.add(SKIN_STATUS);
        codes.add(TUBE_CARE);
        return Collections.unmodifiableSet(codes);
    }

    /**
     * 体温单特殊事件字典项（{@code term_code=special_event_code}）。
     */
    public static final class SpecialEvent {

        /** 入院。 */
        public static final String ADMISSION = "ADMISSION";

        /** 转科。 */
        public static final String TRANSFER = "TRANSFER";

        /** 手术。 */
        public static final String SURGERY = "SURGERY";

        /** 回室（术后回室，图表竖排在手术后）。 */
        public static final String RETURN_ROOM = "RETURN_ROOM";

        /** 分娩。 */
        public static final String DELIVERY = "DELIVERY";

        /** 出院。 */
        public static final String DISCHARGE = "DISCHARGE";

        /** 死亡。 */
        public static final String DEATH = "DEATH";

        /** 外出检查。 */
        public static final String OUT_FOR_EXAM = "OUT_FOR_EXAM";

        /** 拒测体温。 */
        public static final String REFUSE_TEMP = "REFUSE_TEMP";

        /** 物理降温。 */
        public static final String PHYSICAL_COOLING = "PHYSICAL_COOLING";

        /** 药物降温。 */
        public static final String MEDICATION_COOLING = "MEDICATION_COOLING";

        /** 体温不升。 */
        public static final String TEMP_NOT_RISING = "TEMP_NOT_RISING";

        /** 脉搏短绌。 */
        public static final String PULSE_DEFICIT = "PULSE_DEFICIT";

        /** 临时加测。 */
        public static final String TEMP_EXTRA_MEASURE = "TEMP_EXTRA_MEASURE";

        /** 特殊事件占位值（无附加数值时）。 */
        public static final String FLAG_VALUE = "1";

        private SpecialEvent() {
        }
    }
}
