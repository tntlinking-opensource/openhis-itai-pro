/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 费用明细报表汇总维度常量（AS-RPT-008 / AS-RPT-009 共用）。
 *
 * <p>汇总 Tab 支持按费用类型 / 开立科室 / 费用大类 / 品规 / 患者分桶；默认 {@link #SUMMARY_DIMENSION_FIN_TYPE}。
 * {@link #SUMMARY_DIMENSION_DEPARTMENT} 数量列语义为结算人次（见 {@link #SUMMARY_SETTLEMENT_PERSON_TIMES_COLUMN_LABEL}）。</p>
 */
public interface FeeDetailReportConstants {

    /** 汇总维度：按财务类型（fin_type）。 */
    String SUMMARY_DIMENSION_FIN_TYPE = "FIN_TYPE";

    /** 汇总维展示：按费用类型。 */
    String SUMMARY_DIMENSION_FIN_TYPE_LABEL = "按费用类型";

    /** 汇总维度：按开立科室（ChargeItem.requestingOrgId）。 */
    String SUMMARY_DIMENSION_DEPARTMENT = "DEPARTMENT";

    /** 汇总维展示：按科室。 */
    String SUMMARY_DIMENSION_DEPARTMENT_LABEL = "按科室";

    /**
     * 汇总数量列默认展示名（非 {@link #SUMMARY_DIMENSION_DEPARTMENT}：收费行 {@code quantityValue} 带符号代数和）。
     */
    String SUMMARY_QUANTITY_COLUMN_LABEL = "数量";

    /**
     * 按科室汇总时数量列展示名：结算人次（该开立科室净售价 &gt; 0 的 distinct 患者数；页脚全窗去重）。
     */
    String SUMMARY_SETTLEMENT_PERSON_TIMES_COLUMN_LABEL = "结算人次";

    /** 汇总维度：按费用大类（service_table → MEDICATION/ACTIVITY/DEVICE/REGISTER）。 */
    String SUMMARY_DIMENSION_FEE_CATEGORY = "FEE_CATEGORY";

    /** 汇总维展示：按费用大类。 */
    String SUMMARY_DIMENSION_FEE_CATEGORY_LABEL = "按费用大类";

    /** 汇总维度：按品规/项目（definitionId）。 */
    String SUMMARY_DIMENSION_ITEM = "ITEM";

    /** 汇总维展示：按品规。 */
    String SUMMARY_DIMENSION_ITEM_LABEL = "按品规";

    /**
     * 汇总维度：按患者（展示名仍为患者姓名；分桶键为 {@code encounterId#yyyy-MM-dd}）。
     *
     * <p>已结算费用按「就诊 + payment.bill_date 日历日」归集；同就诊跨日收退各占一行，
     * 保证「整月导出再按结算日筛某日」与「直接导出该日」条数/金额一致。</p>
     */
    String SUMMARY_DIMENSION_PATIENT = "PATIENT";

    /** 汇总维展示：按患者。 */
    String SUMMARY_DIMENSION_PATIENT_LABEL = "按患者";

    /**
     * PATIENT 分桶键分隔符：{@code encounterId} + 本符 + {@code yyyy-MM-dd}（bill_date 日）。
     */
    String PATIENT_DIMENSION_KEY_DAY_SEPARATOR = "#";

    /** 默认汇总维度（按患者/就诊；AS-RPT-008/009）。 */
    String DEFAULT_SUMMARY_DIMENSION = SUMMARY_DIMENSION_PATIENT;

    /** 维度键回落：开立科室为空或费用大类无法归类。 */
    String UNKNOWN_DIMENSION_KEY = "UNKNOWN";

    /** 开立科室为空时的展示名。 */
    String UNKNOWN_DEPARTMENT_DISPLAY = "未指定科室";

    /** service_table 无法归类时的展示名。 */
    String UNKNOWN_FEE_CATEGORY_DISPLAY = "未分类";

    /** 患者主键为空时的展示名。 */
    String UNKNOWN_PATIENT_DISPLAY = "未指定患者";

    /** PATIENT 维费用类别展示：自费（无 CONFIRMED 结算回执或合同为自费类）。 */
    String PATIENT_INSURANCE_CATEGORY_SELF_PAY_DISPLAY = "自费";

    /** PATIENT 维费用类别展示：省医保。 */
    String PATIENT_INSURANCE_CATEGORY_PROVINCIAL_DISPLAY = "省医保";

    /** PATIENT 维费用类别展示：市医保。 */
    String PATIENT_INSURANCE_CATEGORY_MUNICIPAL_DISPLAY = "市医保";

    /** PATIENT 维人员类别展示：职工（insutype ∈ 310/320/330）。 */
    String PATIENT_PERSONNEL_TYPE_EMPLOYEE_DISPLAY = "职工";

    /** PATIENT 维人员类别展示：居民（insutype = 390）。 */
    String PATIENT_PERSONNEL_TYPE_RESIDENT_DISPLAY = "居民";
}
