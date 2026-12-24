/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.inpatient.ExtensionOut;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

/** 住院预结算结果（2303 setlinfo 摘要）。 */
@Data
@Accessors(chain = true)
public class InpatientChargePreSettleExtensionOut {

    /** 预结算快照 id；批次键为 {@code IP{preSettleId}}。 */
    private Long preSettleId;
    /** 费用性质 id。 */
    private Long contractId;
    /** 平台就诊 ID mdtrt_id。 */
    private String encounterPlatformId;
    /** 正式结算后的 setl_id（预结算阶段通常为空）。 */
    private String settlementId;
    /** 结算模式 DISCHARGE_FULL / MID_SETTLE。 */
    private String settleMode;
    /** 医疗费总额。 */
    private BigDecimal medfeeSumamt;
    /** 基金支付总额。 */
    private BigDecimal fundPaySumamt;
    /** 个人账户支出（含共济；规范上已含 {@link #acctMulaidPay}）。 */
    private BigDecimal acctPay;
    /**
     * 个人账户共济支付（2303 {@code acct_mulaid_pay}）。
     *
     * <p>只读展示；是 {@link #acctPay} 中的共济分项，不参与本地应收重算。</p>
     */
    private BigDecimal acctMulaidPay;
    /**
     * 试算后本人个账余额（2303 {@code balc}）。
     *
     * <p>只读展示。内蒙古实测为扣本笔后剩余；支付前余额由应用层加回本人本次支出。</p>
     */
    private BigDecimal balc;
    /** 个人现金支出。 */
    private BigDecimal psnCashPay;
    /**
     * 实际支付起付线（2303 {@code act_pay_dedc}）。
     *
     * <p>只读展示；不参与本地应收重算。</p>
     */
    private BigDecimal actPayDedc;
    /**
     * 公务员标志（2303 {@code cvlserv_flag}，0=否 / 1=是）。
     *
     * <p>只读展示。</p>
     */
    private String cvlservFlag;
    /**
     * 公务员医疗补助资金支出（2303 {@code cvlserv_pay}）。
     *
     * <p>只读展示；不参与本地应收重算。</p>
     */
    private BigDecimal cvlservPay;
    /**
     * 基本医保统筹基金支出（2303 {@code hifp_pay}）。
     *
     * <p>只读展示；与 {@link #fundPaySumamt} 区分。</p>
     */
    private BigDecimal hifpPay;
    /**
     * 其他支出（2303 {@code oth_pay}，含电子钱包等）。
     *
     * <p>只读展示；不参与本地应收重算。</p>
     */
    private BigDecimal othPay;

    /**
     * 企业补充医疗保险基金支出（2303 {@code hifes_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hifesPay;

    /**
     * 居民大病保险资金支出（2303 {@code hifmi_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hifmiPay;

    /**
     * 职工大额医疗费用补助基金支出（2303 {@code hifob_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hifobPay;

    /**
     * 医疗救助基金支出（2303 {@code maf_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal mafPay;

    /**
     * 伤残人员医疗保障基金支出（2303 {@code hifdm_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hifdmPay;

    /** 全自费金额（setlinfo.fulamt_ownpay_amt，只读展示）。 */
    private BigDecimal fulamtOwnpayAmt;

    /** 先行自付（setlinfo.preselfpay_amt，只读展示）。 */
    private BigDecimal preselfpayAmt;

    /** 符合政策范围金额（setlinfo.inscp_scp_amt，只读展示）。 */
    private BigDecimal inscpScpAmt;

    /** 超限价自费（setlinfo.overlmt_selfpay，只读展示）。 */
    private BigDecimal overlmtSelfpay;

    /**
     * 个人负担总金额（2303 {@code psn_part_amt}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal psnPartAmt;

    /**
     * 医院负担金额（2303 {@code hosp_part_amt}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hospPartAmt;

    /**
     * 2301 行级费用分割（按 chargeItemId 聚合；供行级报销估算权重）。
     *
     * <p>只读；缺行时收银侧回落按金额比例。</p>
     */
    private List<InpatientChargeFeeLineCutExtensionOut> feeLineCuts;
}
