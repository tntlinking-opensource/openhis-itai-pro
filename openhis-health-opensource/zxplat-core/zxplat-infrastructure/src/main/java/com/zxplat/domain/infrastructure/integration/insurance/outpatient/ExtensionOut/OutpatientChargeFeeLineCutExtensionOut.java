/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 门诊预结算行级费用分割（2204 detlcutinfo）。
 *
 * <p>只读展示/行级基金估算权重；不参与本地应收重算。</p>
 */
@Data
@Accessors(chain = true)
public class OutpatientChargeFeeLineCutExtensionOut {

    /** 收费明细主键。 */
    private Long chargeItemId;

    /** 明细项目费用总额（det_item_fee_sumamt）。 */
    private BigDecimal detItemFeeSumamt;

    /** 自付比例（selfpay_prop，0～1）。 */
    private BigDecimal selfpayProp;

    /** 全自费金额（fulamt_ownpay_amt）。 */
    private BigDecimal fulamtOwnpayAmt;

    /** 超限价金额（overlmt_amt）。 */
    private BigDecimal overlmtAmt;

    /** 先行自付金额（preselfpay_amt）。 */
    private BigDecimal preselfpayAmt;

    /** 符合政策范围金额（inscp_scp_amt）。 */
    private BigDecimal inscpScpAmt;

    /** 收费项目等级（chrgitm_lv，甲乙丙等）。 */
    private String chrgitmLv;
}
