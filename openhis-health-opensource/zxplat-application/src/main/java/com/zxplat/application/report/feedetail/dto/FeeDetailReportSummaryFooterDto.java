/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.feedetail.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 费用明细报表汇总页脚合计（AS-RPT-008/009；结算刻度 2 位）。
 *
 * <p>数量/进价/售价/优惠合计。优惠=支付头 {@code cashier_discount_amount} 按 paymentId 去重加总
 * （金额/抹零不摊到汇总行，BR-OPC-029 / BR-RPT-OFD-008）。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "费用明细报表汇总页脚")
public class FeeDetailReportSummaryFooterDto {

    /** 进价合计（结算刻度）。 */
    @Schema(description = "进价合计")
    private BigDecimal purchaseAmountTotal;

    /** 售价合计（结算刻度）。 */
    @Schema(description = "售价合计")
    private BigDecimal saleAmountTotal;

    /**
     * 优惠合计（结算刻度；支付头去重，不摊到维度行）。
     */
    @Schema(description = "优惠合计（支付头 cashier_discount_amount 去重）")
    private BigDecimal discountAmountTotal;

    /**
     * 数量合计。
     *
     * <p>非科室维：汇总行 {@code quantityTotal} 代数和。
     * 按科室维：全窗<strong>已结</strong>结算人次（患者去重、净售价 &gt; 0；待结算不计；
     * 与各科一人一科归属加总一致）。</p>
     */
    @Schema(description = "数量合计或按科室已结结算人次（全窗去重）")
    private BigDecimal quantityTotal;
}
