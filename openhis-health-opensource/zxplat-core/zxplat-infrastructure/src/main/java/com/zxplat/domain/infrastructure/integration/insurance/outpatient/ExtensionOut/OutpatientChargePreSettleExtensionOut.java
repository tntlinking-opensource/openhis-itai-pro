/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.outpatient.ExtensionOut;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/** 门诊预结算结果（2206 setlinfo 摘要，health 中性字段名）。 */
@Data
@Accessors(chain = true)
public class OutpatientChargePreSettleExtensionOut {

    /** 预结算快照 id。 */
    private Long preSettleId;
    /** 收费批次号 chrg_bchno。 */
    private String chargeBatchNo;
    /** 平台就诊 ID mdtrt_id。 */
    private String encounterPlatformId;
    /** 医疗费总额。 */
    private BigDecimal medfeeSumamt;
    /** 基金支付总额。 */
    private BigDecimal fundPaySumamt;
    /** 个人账户支出（含共济；规范上已含 {@link #acctMulaidPay}）。 */
    private BigDecimal acctPay;
    /**
     * 个人账户共济支付金额（2206 {@code acct_mulaid_pay}）。
     *
     * <p>只读展示；是 {@link #acctPay} 中的共济分项，不参与本地应收重算。
     * 内蒙古 V1.34：含省内共济 + 跨省共济；跨省分项见 {@link #wltAcctMulaidPay}。</p>
     */
    private BigDecimal acctMulaidPay;
    /**
     * 医保钱包支出（{@code exp_content.wltPay}）。
     *
     * <p>只读展示；省模块未回传时为 null。</p>
     */
    private BigDecimal wltPay;
    /**
     * 跨省共济支出（{@code exp_content.wltAcctMulaidPay}，内蒙古 V1.34）。
     *
     * <p>只读展示；是 {@link #acctMulaidPay} 中的跨省分项。</p>
     */
    private BigDecimal wltAcctMulaidPay;
    /** 个人现金支出（→ 收银 displayAmount）。 */
    private BigDecimal psnCashPay;
    /**
     * 实际支付起付线（2206 {@code act_pay_dedc}）。
     *
     * <p>只读展示；不参与本地应收/支付草稿金额重算。</p>
     */
    private BigDecimal actPayDedc;
    /**
     * 公务员标志（2206 {@code cvlserv_flag}，0=否 / 1=是）。
     *
     * <p>只读展示。</p>
     */
    private String cvlservFlag;
    /**
     * 公务员医疗补助资金支出（2206 {@code cvlserv_pay}）。
     *
     * <p>只读展示；不参与本地应收重算。</p>
     */
    private BigDecimal cvlservPay;
    /**
     * 基本医保统筹基金支出（2206 {@code hifp_pay}）。
     *
     * <p>只读展示；与 {@link #fundPaySumamt} 区分。</p>
     */
    private BigDecimal hifpPay;
    /**
     * 其他支出（2206 {@code oth_pay}，含电子钱包等）。
     *
     * <p>只读展示；不参与本地应收重算。</p>
     */
    private BigDecimal othPay;

    /**
     * 企业补充医疗保险基金支出（2206 {@code hifes_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hifesPay;

    /**
     * 居民大病保险资金支出（2206 {@code hifmi_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hifmiPay;

    /**
     * 职工大额医疗费用补助基金支出（2206 {@code hifob_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hifobPay;

    /**
     * 医疗救助基金支出（2206 {@code maf_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal mafPay;

    /**
     * 伤残人员医疗保障基金支出（2206 {@code hifdm_pay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hifdmPay;

    /**
     * 全自费金额（2206 {@code fulamt_ownpay_amt}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal fulamtOwnpayAmt;

    /**
     * 超限价自费费用（2206 {@code overlmt_selfpay}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal overlmtSelfpay;

    /**
     * 先行自付金额（2206 {@code preselfpay_amt}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal preselfpayAmt;

    /**
     * 符合政策范围金额（2206 {@code inscp_scp_amt}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal inscpScpAmt;

    /**
     * 个人负担总金额（2206 {@code psn_part_amt}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal psnPartAmt;

    /**
     * 医院负担金额（2206 {@code hosp_part_amt}）。
     *
     * <p>只读展示；供收银报销详情；不参与本地应收重算。</p>
     */
    private BigDecimal hospPartAmt;
}
