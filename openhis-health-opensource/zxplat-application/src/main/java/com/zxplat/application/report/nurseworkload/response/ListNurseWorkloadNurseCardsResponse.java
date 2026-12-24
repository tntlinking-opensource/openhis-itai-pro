/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.nurseworkload.response;

import com.zxplat.application.report.nurseworkload.dto.NurseWorkloadNurseCardDto;
import com.zxplat.application.report.nurseworkload.dto.NurseWorkloadStationCardDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

/**
 * 护士工作量卡片批量查询出参。
 *
 * <p>页脚合计与卡片同源事实行（同一次扫描 + 同一次金额 enrich），禁止前端再打汇总 IF 扫第二遍。
 * 未选工作科室时另回 {@link #stationCards} 供「先护士站后个人」总览。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "护士工作量卡片批量查询出参")
public class ListNurseWorkloadNurseCardsResponse {

    /** 有数据的护士卡片；已选科室时返回，总览时为空。前端不再为无数据护士补零卡。 */
    @Schema(description = "护士卡片行")
    private List<NurseWorkloadNurseCardDto> cards;

    /**
     * 各工作科室（护士站）汇总卡片；仅未选 {@code organizationId} 时填充，已选科室为空列表。
     */
    @Schema(description = "护士站汇总卡片")
    private List<NurseWorkloadStationCardDto> stationCards;

    /** 诊疗执行总次数（与 IF-02 totalExecutionCount 同口径；含无主执行人行）。 */
    @Schema(description = "诊疗执行总次数")
    private Long totalExecutionCount;

    /** 诊疗执行售价合计（结算刻度）。 */
    @Schema(description = "诊疗执行售价合计")
    private BigDecimal totalExecutionSaleAmount;

    /** 诊疗执行优惠合计。 */
    @Schema(description = "诊疗执行优惠合计")
    private BigDecimal totalExecutionDiscountAmount;

    /** 诊疗执行实收合计。 */
    @Schema(description = "诊疗执行实收合计")
    private BigDecimal totalExecutionActualReceivedAmount;

    /** 耗材总数量（与 IF-04 totalQuantity 同口径）。 */
    @Schema(description = "耗材总数量")
    private BigDecimal totalConsumableQuantity;

    /** 耗材售价合计（结算刻度）。 */
    @Schema(description = "耗材售价合计")
    private BigDecimal totalConsumableSaleAmount;

    /** 耗材优惠合计。 */
    @Schema(description = "耗材优惠合计")
    private BigDecimal totalConsumableDiscountAmount;

    /** 耗材实收合计。 */
    @Schema(description = "耗材实收合计")
    private BigDecimal totalConsumableActualReceivedAmount;

    /** 耗材进价合计；全无进价时为 null。 */
    @Schema(description = "耗材进价合计")
    private BigDecimal totalConsumablePurchaseAmount;

    /**
     * 药品执行售价合计（页脚独立块；已含于处置+药品展示语义，不从总售价剔除）。
     *
     * <p>锚点：{@code med_medication_request} 净 COMPLETED Procedure → ChargeItem.total_price。</p>
     */
    @Schema(description = "药品售价合计（已含于总售价）")
    private BigDecimal totalMedicationSaleAmount;
}
