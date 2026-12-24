/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.inpatient.result;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 住院 2301 行级费用分割结果（供预结算透传收银估算）。
 *
 * <p>套餐子项可多行同 {@code chargeItemId}；读侧按收费项聚合权重。</p>
 */
@Data
@Accessors(chain = true)
public class IpFeeLineCutResult {

    /** 收费明细主键。 */
    private Long chargeItemId;

    /** 明细项目费用总额。 */
    private BigDecimal detItemFeeSumamt;

    /** 自付比例（0～1）。 */
    private BigDecimal selfpayProp;

    /** 全自费金额。 */
    private BigDecimal fulamtOwnpayAmt;

    /** 超限价金额。 */
    private BigDecimal overlmtAmt;

    /** 先行自付金额。 */
    private BigDecimal preselfpayAmt;

    /** 符合政策范围金额。 */
    private BigDecimal inscpScpAmt;

    /** 收费项目等级。 */
    private String chrgitmLv;
}
