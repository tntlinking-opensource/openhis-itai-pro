/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 结算记录报表费用分项与医保支付块（IF-RPT-SSL-02/03）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "结算记录费用与医保分项")
public class SettlementRecordReportAmountBlockDto {

    /** fin_type_code → 折后金额（排除体检 9999 展示时可空键）。 */
    @Schema(description = "fin_type 折后 Map")
    private Map<String, BigDecimal> finTypeAmountMap = new LinkedHashMap<>();

    /** 西药费（含外购归并）。 */
    @Schema(description = "西药费（含外购归并）")
    private BigDecimal westernMedicineAmount;

    /** 中成药费。 */
    @Schema(description = "中成药费")
    private BigDecimal chinesePatentMedicineAmount;

    /** 中草药费。 */
    @Schema(description = "中草药费")
    private BigDecimal chineseHerbalMedicineAmount;

    /** 检查费。 */
    @Schema(description = "检查费")
    private BigDecimal examinationAmount;

    /** 化验费。 */
    @Schema(description = "化验费")
    private BigDecimal laboratoryAmount;

    /** 治疗费。 */
    @Schema(description = "治疗费")
    private BigDecimal treatmentAmount;

    /** 诊查费（含 1011→1012）。 */
    @Schema(description = "诊查费（含 1011→1012）")
    private BigDecimal diagnosisFeeAmount;

    /** 护理费。 */
    @Schema(description = "护理费")
    private BigDecimal nursingAmount;

    /** 床位费。 */
    @Schema(description = "床位费")
    private BigDecimal bedAmount;

    /** 材料费。 */
    @Schema(description = "材料费")
    private BigDecimal materialAmount;

    /** 输氧费。 */
    @Schema(description = "输氧费")
    private BigDecimal oxygenAmount;

    /** 处置费。 */
    @Schema(description = "处置费")
    private BigDecimal procedureAmount;

    /** 麻醉费。 */
    @Schema(description = "麻醉费")
    private BigDecimal anesthesiaAmount;

    /** 手术费。 */
    @Schema(description = "手术费")
    private BigDecimal surgeryAmount;

    /** 输血费。 */
    @Schema(description = "输血费")
    private BigDecimal bloodTransfusionAmount;

    /** 转运费。 */
    @Schema(description = "转运费")
    private BigDecimal transportAmount;

    /** 联接费。 */
    @Schema(description = "联接费")
    private BigDecimal connectionAmount;

    /** 其他费。 */
    @Schema(description = "其他费")
    private BigDecimal otherAmount;

    /** 费用合计（折后 fin_type 代数和 − 优惠；排除 9999）。 */
    @Schema(description = "费用合计（折后 fin_type 代数和，排除 9999）")
    private BigDecimal totalCostAmount;

    /** 统筹/医保负担。 */
    @Schema(description = "统筹/医保负担")
    private BigDecimal insuranceFundAmount;

    /** 医保个账/账户支付。 */
    @Schema(description = "医保个账/账户支付")
    private BigDecimal insuranceAccountAmount;

    /** 现金及自付渠道（不含 {@code DEPOSIT_OFFSET}）。 */
    @Schema(description = "现金及自付渠道")
    private BigDecimal cashPayAmount;

    /** 大病支付。 */
    @Schema(description = "大病支付")
    private BigDecimal criticalIllnessAmount;

    /** 公务员补助。 */
    @Schema(description = "公务员补助")
    private BigDecimal civilServantSubsidyAmount;

    /** 医疗补助。 */
    @Schema(description = "医疗补助")
    private BigDecimal medicalAssistanceAmount;

    /** 个人自付。 */
    @Schema(description = "个人自付")
    private BigDecimal personalOutOfPocketAmount;

    /** 其他支付。 */
    @Schema(description = "其他支付")
    private BigDecimal otherPayAmount;

    /**
     * 预交金：本结算 {@code DEPOSIT_OFFSET} 渠道代数和（与现金分列；退费带符号）。
     */
    @Schema(description = "预交冲抵金额（DEPOSIT_OFFSET）")
    private BigDecimal depositAmount;

    /** 支付头折扣/旁证。 */
    @Schema(description = "支付头折扣/旁证")
    private BigDecimal discountAmount;
}
