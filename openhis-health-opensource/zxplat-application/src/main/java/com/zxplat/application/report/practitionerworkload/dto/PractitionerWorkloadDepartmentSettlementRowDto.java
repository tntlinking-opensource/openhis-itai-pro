/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.practitionerworkload.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 工作量各开立科室汇总行（AS-RPT-001 IF-RPT-WKL-02；**BR-RPT-WKL-022**）。
 *
 * <p>对齐门诊/住院费用明细按科室汇总（**BR-RPT-OFD-009**）：结算人次 + 售价/优惠/实收/进价；
 * 人次仅已结、一人一科；金额与费用明细科室维同符号加和。优惠/实收与页脚同口径（行级折让），
 * 已配置有效折扣时前端单独展示，便于与费用明细页脚对账。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "工作量科室汇总行（结算人次/售价/优惠/实收/进价）")
public class PractitionerWorkloadDepartmentSettlementRowDto {

    /** 开立科室主键（ChargeItem.requesting_org_id）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "开立科室 id")
    private Long organizationId;

    /** 开立科室展示名。 */
    @Schema(description = "开立科室名称")
    private String organizationName;

    /**
     * 结算人次：归属本科室的已结净售价 &gt; 0 的 distinct 患者数（对齐费用明细科室维「数量」列）。
     */
    @Schema(description = "结算人次")
    private Integer settlementPersonTimes;

    /**
     * 售价合计（账单 {@code total_price} 带收退符号代数和；对齐费用明细科室维售价合计）。
     */
    @Schema(description = "售价合计")
    private BigDecimal saleAmount;

    /**
     * 优惠合计（售价 − 折后应收；未命中折扣为 0；与页脚 {@code discountAmountTotal} 同口径）。
     */
    @Schema(description = "优惠合计")
    private BigDecimal discountAmount;

    /**
     * 实收合计（折后应收；未打折等于售价；与页脚 {@code actualReceivedAmountTotal} 同口径）。
     */
    @Schema(description = "实收合计")
    private BigDecimal actualReceivedAmount;

    /**
     * 进价合计（药耗批号成本带收退符号；诊疗无进价不加；对齐费用明细科室维进价合计）。
     */
    @Schema(description = "进价合计")
    private BigDecimal purchaseAmount;
}
