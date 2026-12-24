/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.inpatient.result;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

/** 2303 预结算结果 */
@Data
@Accessors(chain = true)
public class IpPreSettleResult {

    /** 预结算快照主键 */
    private Long preSettleId;

    /** 费用性质 id */
    private Long contractId;

    /** 平台就诊 ID mdtrt_id */
    private String mdtrtId;

    /** 正式结算后的 setl_id（预结算阶段通常为空） */
    private String setlId;

    /** 结算模式（出院全结中途结算等） */
    private String settleMode;

    /** 中途结算标志 */
    private String midSetlFlag;

    /** 医疗费总额 */
    private BigDecimal medfeeSumamt;

    /** 基金支付总额 */
    private BigDecimal fundPaySumamt;

    /** 个人账户支出（含共济） */
    private BigDecimal acctPay;

    /**
     * 个人账户共济支付（2303 {@code acct_mulaid_pay}）。
     *
     * <p>只读透传；是 {@link #acctPay} 分项。</p>
     */
    private BigDecimal acctMulaidPay;

    /**
     * 试算后本人个账余额（2303 {@code balc}）。
     *
     * <p>只读透传；不参与本地应收重算。</p>
     */
    private BigDecimal balc;

    /** 个人现金支出 */
    private BigDecimal psnCashPay;

    /** 实际支付起付线（2303 act_pay_dedc，只读展示） */
    private BigDecimal actPayDedc;

    /** 公务员标志（2303 cvlserv_flag，只读展示） */
    private String cvlservFlag;

    /** 公务员医疗补助（2303 cvlserv_pay，只读展示） */
    private BigDecimal cvlservPay;

    /** 基本医保统筹基金支出（2303 hifp_pay，只读展示） */
    private BigDecimal hifpPay;

    /** 其他支出（2303 oth_pay，只读展示） */
    private BigDecimal othPay;

    /**
     * 企业补充医疗保险基金支出（2303 {@code hifes_pay}）。
     *
     * <p>仅收银报销详情展示；不参与本地应收重算。</p>
     */
    private BigDecimal hifesPay;

    /**
     * 居民大病保险资金支出（2303 {@code hifmi_pay}）。
     *
     * <p>仅收银报销详情展示；不参与本地应收重算。</p>
     */
    private BigDecimal hifmiPay;

    /**
     * 职工大额医疗费用补助基金支出（2303 {@code hifob_pay}）。
     *
     * <p>仅收银报销详情展示；不参与本地应收重算。</p>
     */
    private BigDecimal hifobPay;

    /**
     * 医疗救助基金支出（2303 {@code maf_pay}）。
     *
     * <p>仅收银报销详情展示；不参与本地应收重算。</p>
     */
    private BigDecimal mafPay;

    /**
     * 伤残人员医疗保障基金支出（2303 {@code hifdm_pay}）。
     *
     * <p>仅收银报销详情展示；不参与本地应收重算。</p>
     */
    private BigDecimal hifdmPay;

    /** 全自费金额（2303 fulamt_ownpay_amt，只读展示） */
    private BigDecimal fulamtOwnpayAmt;

    /** 先行自付（2303 preselfpay_amt，只读展示） */
    private BigDecimal preselfpayAmt;

    /** 符合政策范围金额（2303 inscp_scp_amt，只读展示） */
    private BigDecimal inscpScpAmt;

    /** 超限价自费（2303 overlmt_selfpay，只读展示） */
    private BigDecimal overlmtSelfpay;

    /**
     * 个人负担总金额（2303 {@code psn_part_amt}）。
     *
     * <p>仅收银报销详情展示；不参与本地应收重算。</p>
     */
    private BigDecimal psnPartAmt;

    /**
     * 医院负担金额（2303 {@code hosp_part_amt}）。
     *
     * <p>仅收银报销详情展示；不参与本地应收重算。</p>
     */
    private BigDecimal hospPartAmt;

    /**
     * 2301 行级费用分割（只读透传；套餐可多行同 chargeItemId）。
     */
    private List<IpFeeLineCutResult> feeLineCuts;
}
