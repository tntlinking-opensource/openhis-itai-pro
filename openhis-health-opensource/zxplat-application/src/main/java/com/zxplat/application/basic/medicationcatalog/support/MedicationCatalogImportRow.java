/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.medicationcatalog.support;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 药品目录导入内部行模型（模板 v1.2，60 列）。
 *
 * <p>术语列先存中文/原始文本，校验成功后由 {@link MedicationCatalogImportRowValidator} 回填 code 与数值/布尔。</p>
 */
@Getter
@Setter
public class MedicationCatalogImportRow {

    /** Excel 1-based 行号。 */
    private Integer excelRowNum;

    // —— A 基础信息（原始） ——
    private String name;
    private String merchandiseName;
    private String category;
    private String manufacturerText;
    private String finType;
    private String approvalNumber;
    private String nationalDrugCode;
    private String ybNo;
    private String chrgitmLvText;
    private String mrSettlementType;
    private String ybMatchFlagText;
    private String ybType;

    // —— B 临床与规格（原始） ——
    private String pharmacologyCategory;
    private String totalVolume;
    private String doseUnit;
    private String doseUnitRatioText;
    private String doseForm;
    private String skinTestFlagText;
    private String injectFlagText;
    private String usageLimitText;
    private String method;
    private String rate;
    private String doseText;
    private String minUnitText;
    private String maxUnitText;
    private String dosageInstruction;
    private String restrictedScope;
    private String definitionText;
    private String dddCodeText;
    private String dddUnit;

    // —— C 库存与单位（原始） ——
    private String purchaseUnit;
    private String splitUnit;
    private String purchaseUnitRatioText;
    private String packageUnit;
    private String packageUnitRatioText;
    private String traceUnit;
    private String traceUnitRatioText;
    private String stockUnit;
    private String stockUnitRatioText;
    private String purchasePriceText;
    private String retailPriceText;
    private String maximumRetailPriceText;
    private String partAttribute;
    private String thoPartAttribute;
    private String itemMinQuantityText;
    private String itemMaxQuantityText;

    // —— D 业务信息（原始） ——
    private String legacyCode;
    private String drug69Code;
    private String basicFlagText;
    private String childrenFlagText;
    private String selfFlagText;
    private String restrictedFlagText;
    private String antibioticFlagText;
    private String rxFlagText;
    private String nationalMonitorFlagText;
    private String centralPurchaseFlagText;
    /** 一退两抗原文（是/否）。 */
    private String oneRetreatTwoAntiFlagText;
    /** 民族药类型原文（藏药/蒙药/维药 或 ZI01/ZI02/ZI03）。 */
    private String ethnicMedicineTypeText;
    /** 结余留用批次号原文（术语 label 或 code）。 */
    private String surplusRetentionBatchText;
    /** 是否活性原文（是/否）。 */
    private String activeFlagText;
    private String defaultMarkupRateText;

    // —— 解析结果 ——
    private String categoryCode;
    private String typeCode;
    private Integer chrgitmLv;
    private String mrSettlementTypeCode;
    private Boolean ybMatchFlag;
    private String ybTypeCode;
    private String pharmacologyCategoryCode;
    private String doseUnitCode;
    private BigDecimal doseUnitRatio;
    private String doseFormCode;
    private Boolean skinTestFlag;
    private Boolean injectFlag;
    private BigDecimal usageLimit;
    private String methodCode;
    private String rateCode;
    private BigDecimal dose;
    private BigDecimal minUnit;
    private BigDecimal maxUnit;
    private String dosageInstructionCode;
    private String dddCode;
    private String dddUnitCode;
    private String purchaseUnitCode;
    private String splitUnitCode;
    private BigDecimal purchaseUnitRatio;
    private String packageUnitCode;
    private BigDecimal packageUnitRatio;
    private String traceUnitCode;
    private BigDecimal traceUnitRatio;
    private String stockUnitCode;
    private BigDecimal stockUnitRatio;
    private BigDecimal purchasePrice;
    private BigDecimal retailPrice;
    private BigDecimal maximumRetailPrice;
    private String partAttributeEnum;
    private String thoPartAttributeEnum;
    private BigDecimal itemMinQuantity;
    private BigDecimal itemMaxQuantity;
    private Boolean basicFlag;
    private Boolean childrenFlag;
    private Boolean selfFlag;
    private Boolean restrictedFlag;
    private Boolean antibioticFlag;
    private Boolean rxFlag;
    private Boolean nationalMonitorFlag;
    private Boolean centralPurchaseFlag;
    /** 一退两抗；空白默认 false。 */
    private Boolean oneRetreatTwoAntiFlag;
    /** 民族药类型 code（ZI01/ZI02/ZI03）；空表示不写。 */
    private String ethnicMedicineTypeCode;
    /** 结余留用批次号 code；空表示不写。 */
    private String surplusRetentionBatchCode;
    /** 是否活性；空表示走领域默认（新建为 true）。 */
    private Boolean activeFlag;
    /** 默认加价倍率；空表示不加价（写库 null）。 */
    private BigDecimal defaultMarkupRate;

    /**
     * 文件内同键的后续行，或库内已有同键：写段跳过，不报错、不更新（支持整文件重导）。
     */
    private boolean skipExisting;
}
