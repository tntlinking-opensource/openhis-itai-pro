/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.inpatientbilling.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

/**
 * 费用明细合计块 DTO（IF-IP-CDT-02；明细/汇总两种模式均返回，净额口径 BR-IP-CDT-010）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院护士站费用合计块")
public class NurseStationCostDetailTotalsDto {

    /**
     * 预交金合计（本就诊原交预交金：SUCCESS 正向 HOSPITAL_DEPOSIT 绝对值；不含退款；无流水按 0）。
     * <p>与费用大类合计并列展示，便于与总合计对照；不参与 grandTotal 累加。</p>
     */
    @Schema(description = "预交金合计（原交预交金，非账户余额）")
    private BigDecimal prepayNetBalance;

    /** 药品类净额。 */
    @Schema(description = "药品类净额")
    private BigDecimal medicationTotal;

    /** 诊疗类净额。 */
    @Schema(description = "诊疗类净额")
    private BigDecimal serviceTotal;

    /** 耗材类净额。 */
    @Schema(description = "耗材类净额")
    private BigDecimal deviceTotal;

    /** 按 category_code 净额小计。 */
    @Schema(description = "分类净额小计列表")
    private List<NurseStationCostCategoryTotalDto> categoryTotals;

    /** 总合计净额。 */
    @Schema(description = "总合计净额")
    private BigDecimal grandTotal;
}
