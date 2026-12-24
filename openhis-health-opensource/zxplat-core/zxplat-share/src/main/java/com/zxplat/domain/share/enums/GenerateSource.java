/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.enums;

import lombok.Getter;

/**
 * 医嘱生成来源枚举。
 *
 * <p>标识医嘱请求（药品/服务/器械）及收费明细由何种业务场景产生，对应库表字段
 * {@code generate_source_enum}。持久化与事件载荷身份一律使用 {@link #getCode()} 英文编码
 *（与 DM-MED-003 §4.5 约定一致，禁止数字串作身份）。</p>
 *
 * <p>{@link #getSortOrder()} 仅用于展示排序，不得作为库表或业务分支的身份依据。</p>
 */
@Getter
public enum GenerateSource implements EnumInterface {

    /** 医生在医生站等业务端开立医嘱。 */
    DOCTOR_PRESCRIPTION(0L, "doctor-prescription", "医生开立", "医生开立医嘱或处方。", 1L),

    /** 护士划价（GenerateSource，持久化编码 {@code nurse-pricing}）。 */
    NURSE_PRICING(0L, "nurse-pricing", "护士划价", "护士站划价录入产生。", 2L),

    /**
     * 医技划价（GenerateSource，持久化编码 {@code medical-tech-pricing}）。
     *
     * <p>医技工作站诊疗/耗材划价与冲销专用；与护士划价分码，费用明细来源列展示「医技划价」/
     * 「医技冲销」。</p>
     */
    MEDICAL_TECH_PRICING(0L, "medical-tech-pricing", "医技划价", "医技工作站诊疗或耗材划价录入产生。", 3L),

    /** 挂号登记时自动产生。 */
    REGISTRATION_REGISTER(0L, "registration", "挂号登记", "挂号登记流程自动带出。", 4L),

    /** 医嘱执行环节产生。 */
    ORDER_EXECUTE(0L, "order-execute", "医嘱执行", "医嘱执行、补记等执行侧产生。", 5L),

    /** 住院自动滚费产生。 */
    AUTO_ROLL_FEES(0L, "auto-roll-fees", "自动滚费", "住院自动滚费任务产生。", 6L),

    /** 团检套餐懒生成挂费（AS-PE-FIN-001）。 */
    PHYSICAL_EXAM_GROUP(0L, "physical-exam-group", "团检套餐", "团检收费页按合同/套餐懒生成。", 7L),

    /**
     * 麻醉执行（GenerateSource，持久化编码 {@code anesthesia-execute}）。
     *
     * <p>麻醉申请（AA）项目在护士站执行入账；费用明细来源/活动类型一律展示「麻醉执行」。
     * 与 {@link #ORDER_EXECUTE} 分码，便于麻醉统计与来源识别；属手麻执行族。</p>
     */
    ANESTHESIA_EXECUTE(0L, "anesthesia-execute", "麻醉执行", "麻醉申请项目执行入账产生。", 8L),

    /**
     * 麻醉划价（GenerateSource，持久化编码 {@code anesthesia-pricing}）。
     *
     * <p>手麻计费中挂靠麻醉申请父项目的划价入账；费用明细来源/活动类型一律展示「麻醉划价」，
     * 冲销负向行展示「麻醉冲销」。与 {@link #NURSE_PRICING} 分码；上游 Request 仍可落
     * nurse-pricing 以复用划价列表/冲销。</p>
     */
    ANESTHESIA_PRICING(0L, "anesthesia-pricing", "麻醉划价", "手麻计费挂麻醉申请父项的划价产生。", 9L),

    /**
     * 手术执行（GenerateSource，持久化编码 {@code surgery-execute}）。
     *
     * <p>手术申请（类目 24 / 挂靠 PD）在护士站执行入账；费用明细来源/活动类型一律展示「手术执行」。
     * 与 {@link #ORDER_EXECUTE} 分码，便于手术统计与来源识别；属手麻执行族。</p>
     */
    SURGERY_EXECUTE(0L, "surgery-execute", "手术执行", "手术申请项目执行入账产生。", 10L),

    /**
     * 手术划价（GenerateSource，持久化编码 {@code surgery-pricing}）。
     *
     * <p>手麻计费中挂靠手术申请父项目的划价入账；费用明细来源/活动类型一律展示「手术划价」，
     * 冲销负向行展示「手术冲销」。与 {@link #NURSE_PRICING} 分码；上游 Request 仍可落
     * nurse-pricing 以复用划价列表/冲销。</p>
     */
    SURGERY_PRICING(0L, "surgery-pricing", "手术划价", "手麻计费挂手术申请父项的划价产生。", 11L),

    /**
     * 门诊半退系统自动重开（GenerateSource，持久化编码 {@code half-refund-reopen}）。
     *
     * <p>业务语义等同医生重开保留项后再收费；仅因 IF-REF-05 自动化代开而分码，便于与
     * {@link #DOCTOR_PRESCRIPTION} 手开区分。原收费/全退终态单据不改写本码。</p>
     */
    HALF_REFUND_REOPEN(0L, "half-refund-reopen", "半退自动重开", "门诊半退执行侧系统自动重开保留项产生。", 12L);

    private final Long codeSystemId;
    private final String code;
    private final String display;
    private final String definition;
    private final Long sortOrder;

    GenerateSource(Long codeSystemId, String code, String display, String definition, Long sortOrder) {
        this.codeSystemId = codeSystemId;
        this.code = code;
        this.display = display;
        this.definition = definition;
        this.sortOrder = sortOrder;
    }

    /**
     * 是否护士站划价族（普通护士划价 / 麻醉划价 / 手术划价）。
     *
     * @return true=护士划价或手麻划价分码
     */
    public boolean isNurseStationPricingFamily() {
        if (this == NURSE_PRICING) {
            return true;
        }
        if (this == ANESTHESIA_PRICING) {
            return true;
        }
        return this == SURGERY_PRICING;
    }

    /**
     * 是否执行入账族（普通医嘱执行 / 麻醉执行 / 手术执行）。
     *
     * @return true=医嘱执行或手麻执行分码
     */
    public boolean isOrderExecuteFamily() {
        if (this == ORDER_EXECUTE) {
            return true;
        }
        if (this == ANESTHESIA_EXECUTE) {
            return true;
        }
        return this == SURGERY_EXECUTE;
    }

    /**
     * 是否手麻划价分码（手术划价或麻醉划价；不含普通护士划价）。
     *
     * @return true=手术划价或麻醉划价
     */
    public boolean isSurgeryAnesthPricing() {
        if (this == ANESTHESIA_PRICING) {
            return true;
        }
        return this == SURGERY_PRICING;
    }

    /**
     * 是否手麻执行分码（手术执行或麻醉执行；不含普通医嘱执行）。
     *
     * @return true=手术执行或麻醉执行
     */
    public boolean isSurgeryAnesthExecute() {
        if (this == ANESTHESIA_EXECUTE) {
            return true;
        }
        return this == SURGERY_EXECUTE;
    }

    /**
     * 按持久化 code 判定是否护士站划价族。
     *
     * @param generateSourceEnum 生成来源 code；可空
     * @return true=护士划价或手麻划价分码
     */
    public static boolean isNurseStationPricingFamilyCode(String generateSourceEnum) {
        if (generateSourceEnum == null || generateSourceEnum.isEmpty()) {
            return false;
        }
        if (NURSE_PRICING.code.equals(generateSourceEnum)) {
            return true;
        }
        if (ANESTHESIA_PRICING.code.equals(generateSourceEnum)) {
            return true;
        }
        return SURGERY_PRICING.code.equals(generateSourceEnum);
    }

    /**
     * 按持久化 code 判定是否执行入账族。
     *
     * @param generateSourceEnum 生成来源 code；可空
     * @return true=医嘱执行或手麻执行分码
     */
    public static boolean isOrderExecuteFamilyCode(String generateSourceEnum) {
        if (generateSourceEnum == null || generateSourceEnum.isEmpty()) {
            return false;
        }
        if (ORDER_EXECUTE.code.equals(generateSourceEnum)) {
            return true;
        }
        if (ANESTHESIA_EXECUTE.code.equals(generateSourceEnum)) {
            return true;
        }
        return SURGERY_EXECUTE.code.equals(generateSourceEnum);
    }

    /**
     * 按持久化 code 判定是否手麻划价分码。
     *
     * @param generateSourceEnum 生成来源 code；可空
     * @return true=手术划价或麻醉划价
     */
    public static boolean isSurgeryAnesthPricingCode(String generateSourceEnum) {
        if (generateSourceEnum == null || generateSourceEnum.isEmpty()) {
            return false;
        }
        if (ANESTHESIA_PRICING.code.equals(generateSourceEnum)) {
            return true;
        }
        return SURGERY_PRICING.code.equals(generateSourceEnum);
    }

    /**
     * 按持久化 code 判定是否手麻执行分码。
     *
     * @param generateSourceEnum 生成来源 code；可空
     * @return true=手术执行或麻醉执行
     */
    public static boolean isSurgeryAnesthExecuteCode(String generateSourceEnum) {
        if (generateSourceEnum == null || generateSourceEnum.isEmpty()) {
            return false;
        }
        if (ANESTHESIA_EXECUTE.code.equals(generateSourceEnum)) {
            return true;
        }
        return SURGERY_EXECUTE.code.equals(generateSourceEnum);
    }

}
