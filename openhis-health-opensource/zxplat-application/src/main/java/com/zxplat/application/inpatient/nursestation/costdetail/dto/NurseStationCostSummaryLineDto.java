/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.costdetail.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

/**
 * 费用汇总行 DTO（IF-IP-CDT-02，presentationMode=SUMMARY）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院护士站费用汇总行")
public class NurseStationCostSummaryLineDto {

    /** 产品 id（分组键）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "产品 id（分组键）")
    private Long productId;

    /** 产品表名。 */
    @Schema(description = "产品表名")
    private String productTableName;

    /** 产品名称。 */
    @Schema(description = "产品名称")
    private String itemName;

    /** 规格展示。 */
    @Schema(description = "规格展示")
    private String itemSpec;

    /** 分类 code。 */
    @Schema(description = "分类 code")
    private String categoryCode;

    /** 分类展示名。 */
    @Schema(description = "分类展示名")
    private String categoryDisplay;

    /**
     * 医保等级 code（术语 {@code CHRGITM_LV}，取自产品目录 chrgitmLv）。
     */
    @Schema(description = "医保等级 code")
    private Integer chrgitmLv;

    /**
     * 医保等级展示名（甲类/乙类/丙类等；由产品读模型 chrgitmLvText 回填）。
     */
    @Schema(description = "医保等级展示名")
    private String chrgitmLvText;

    /**
     * 病案结算类型编码（术语 {@code mr_settlement_type_code}；汇总筛选与明细同源）。
     */
    @Schema(description = "病案结算类型编码")
    private String mrSettlementTypeCode;

    /**
     * 病案结算类型展示名（页面「病案结算项」列；打印不输出本字段）。
     */
    @Schema(description = "病案结算类型展示名")
    private String mrSettlementTypeDisplay;

    /** 展示单价。 */
    @Schema(description = "展示单价")
    private BigDecimal unitPrice;

    /** 行合计净额。 */
    @Schema(description = "行合计净额")
    private BigDecimal lineTotalAmount;

    /** 满包装整数数量。 */
    @Schema(description = "满包装整数数量")
    private Integer packageQuantity;

    /**
     * 诊疗子账单同一父套餐重复次数（SUMMARY；&gt;1 时数量列展示「(×N)」；普通行不填）。
     *
     * <p>仅同槽各位数量单位一致时回填；数量不等时不填，数量列改出组合计（与金额轧差自洽）。</p>
     */
    @Schema(description = "诊疗子账单父套餐重复次数；>1 且同槽数量一致时数量列缀 (×N)")
    private Integer packageRepeatCount;

    /** 拆零余量。 */
    @Schema(description = "拆零余量")
    private BigDecimal splitUnitQuantity;

    /** 包装单位 code。 */
    @Schema(description = "包装单位 code")
    private String packageUnitCode;

    /** 包装单位展示名。 */
    @Schema(description = "包装单位展示名")
    private String packageUnitDisplay;

    /** 拆零单位 code。 */
    @Schema(description = "拆零单位 code")
    private String splitUnitCode;

    /** 拆零单位展示名。 */
    @Schema(description = "拆零单位展示名")
    private String splitUnitDisplay;

    /** 费用大类块 code。 */
    @Schema(description = "费用大类块 code")
    private String expenseBlockCode;

    /** 费用大类块展示名。 */
    @Schema(description = "费用大类块展示名")
    private String expenseBlockDisplay;

    /** 组内执行/划价明细（按业务时间倒序，供汇总行展开；BR-IP-CDT-018）。 */
    @Schema(description = "组内执行/划价明细")
    private List<NurseStationCostSummaryActivityLineDto> activityLines;
}
