/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.feedetail.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.zxplat.domain.share.constants.ChargeItemAmountScaleConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.framework.core.application.annotation.Excel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * 费用明细报表汇总行（AS-RPT-008/009；支持多汇总维度）。
 *
 * <p>金额列口径：进价/售价/数量；{@code PATIENT} 维额外挂就诊号、结算日期、就诊科室、
 * 费用类别（自费/省医保/市医保）、人员类别（居民/职工）及医保分摊四列（自费基金/个账为 0）。
 * Excel 维度列统一落在 {@link #dimensionName}；PATIENT 扩展列仅前端 PATIENT 视图 exportColumns 带出。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "费用明细报表汇总行")
public class FeeDetailReportSummaryRowDto {

    /**
     * 汇总维度 code（FIN_TYPE / DEPARTMENT / FEE_CATEGORY / ITEM / PATIENT）。
     */
    @Schema(description = "汇总维度 code")
    private String summaryDimension;

    /**
     * 当前维度分桶键（如 fin_type_code、科室 id、大类 code、definitionId、
     * PATIENT 为 {@code encounterId#yyyy-MM-dd}）。
     */
    @Schema(description = "维度分桶键")
    private String dimensionKey;

    /**
     * 当前维度展示名（导出「维度」/PATIENT「患者」列；PATIENT 导出走前端 exportColumns，编码列在前）。
     */
    @Excel(name = "维度", sort = 2)
    @Schema(description = "维度展示名")
    private String dimensionName;

    /** 财务类型码（fin_type_code；FIN_TYPE 维元数据，与 dimensionKey 同值）。 */
    @Schema(description = "财务类型码")
    private String finTypeCode;

    /** 财务类型展示名（FIN_TYPE 维元数据；不参与 Excel，避免与维度列重复）。 */
    @Schema(description = "财务类型展示名")
    private String finTypeDisplay;

    /**
     * 数量合计（导出整数）。
     *
     * <p>非科室维：收费行 {@code quantityValue} 带符号代数和（退费冲减）。
     * {@code DEPARTMENT}（按科室）：结算人次——仅已结/退费中/已退；待结算不计；
     * 全窗净售价 &gt; 0 的患者归属已结净售价最大的开立科室（一人一科）；
     * 各科加总=页脚。导出名可由前端 {@code exportColumns} 覆写为「结算人次」。</p>
     */
    @Excel(name = "数量", sort = 2, scale = 0)
    @Schema(description = "数量合计或按科室结算人次")
    private BigDecimal quantityTotal;

    /** 进价单价（批号 LOT_NUMBER_COST 同明细；同桶多批号不一致则为空；中药 3 位 DOWN）。 */
    @Excel(
        name = "进价单价",
        sort = 3,
        scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_TCM_UNIT_PRICE_DISPLAY_SCALE,
        roundingMode = RoundingMode.DOWN)
    @Schema(description = "进价单价")
    private BigDecimal purchaseUnitPrice;

    /** 售价单价（ChargeItem 账单单价同明细；同桶不一致则为空；展示 2 位）。 */
    @Excel(name = "售价单价", sort = 4, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    @Schema(description = "售价单价")
    private BigDecimal saleUnitPrice;

    /** 进价合计（行级 6 位；退费冲减；诊疗无进价则不加；中药 3 位 DOWN）。 */
    @Excel(
        name = "进价合计",
        sort = 5,
        scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_TCM_UNIT_PRICE_DISPLAY_SCALE,
        roundingMode = RoundingMode.DOWN)
    @Schema(description = "进价合计")
    private BigDecimal purchaseAmountTotal;

    /** 售价合计（行级 6 位；退费冲减；账单 total_price 加和；展示 2 位）。 */
    @Excel(name = "售价合计", sort = 6, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    @Schema(description = "售价合计")
    private BigDecimal saleAmountTotal;

    /**
     * 优惠金额（仅 {@code PATIENT} 维有值：该就诊窗内支付头优惠，按 paymentId 去重，退费取负）。
     *
     * <p>金额/抹零不摊到费用类型/科室/品规行。各就诊行之和=页脚优惠合计。</p>
     */
    @Excel(name = "优惠金额", sort = 7, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    @Schema(description = "优惠金额（PATIENT 维，支付头去重）")
    private BigDecimal discountAmount;

    /**
     * 实收金额（仅 {@code PATIENT} 维：本行售价合计 − 优惠金额，结算刻度）。
     */
    @Excel(name = "实收金额", sort = 8, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    @Schema(description = "实收金额（PATIENT 维，售价−优惠）")
    private BigDecimal actualReceivedAmount;

    /**
     * 就诊编号（门诊号/住院号；仅 {@code PATIENT} 维；来自 Encounter.busNo；PATIENT 视图第一列）。
     */
    @Excel(name = "就诊编号", sort = 1)
    @Schema(description = "就诊编号（PATIENT 维）")
    private String busNo;

    /**
     * 结算日期时间（仅 {@code PATIENT} 维；与筛选同轴：桶内 payment.bill_date 最大）。
     *
     * <p>禁止用医保回执 {@code setl_time} 覆盖，否则跨日回执会使「整月导出再滤某日」与
     * 「直接导出该日」条数不一致。</p>
     */
    @Excel(name = "结算日期", sort = 11)
    @JsonFormat(pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "结算日期（PATIENT 维，payment.bill_date）")
    private LocalDateTime settlementTime;

    /**
     * 就诊科室名（仅 {@code PATIENT} 维；Encounter.organization_id，对齐医保费用明细科室口径）。
     */
    @Excel(name = "就诊科室", sort = 12)
    @Schema(description = "就诊科室（PATIENT 维）")
    private String organizationName;

    /**
     * 费用类别展示（仅 {@code PATIENT} 维）：自费 / 省医保 / 市医保。
     */
    @Excel(name = "费用类别", sort = 13)
    @Schema(description = "费用类别 自费/省医保/市医保（PATIENT 维）")
    private String insuranceCategoryDisplay;

    /**
     * 人员类别展示（仅 {@code PATIENT} 维）：职工 / 居民；自费为空。
     */
    @Excel(name = "人员类别", sort = 14)
    @Schema(description = "人员类别 职工/居民（PATIENT 维）")
    private String personnelTypeDisplay;

    /**
     * 医疗费总额（仅 {@code PATIENT} 维；医保取回执 medfee_sumamt，自费=售价合计）。
     */
    @Excel(name = "医疗费总额", sort = 15, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    @Schema(description = "医疗费总额（PATIENT 维）")
    private BigDecimal medfeeSumamt;

    /**
     * 基金支付总额（仅 {@code PATIENT} 维；自费为 0）。
     */
    @Excel(name = "基金支付总额", sort = 16, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    @Schema(description = "基金支付总额（PATIENT 维）")
    private BigDecimal fundPaySumamt;

    /**
     * 个人账户支付（仅 {@code PATIENT} 维；自费为 0）。
     */
    @Excel(name = "个人账户支付", sort = 17, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    @Schema(description = "个人账户支付（PATIENT 维）")
    private BigDecimal acctPay;

    /**
     * 现金支付（仅 {@code PATIENT} 维；自费=医疗费总额）。
     */
    @Excel(name = "现金支付", sort = 18, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    @Schema(description = "现金支付（PATIENT 维）")
    private BigDecimal psnCashPay;
}
