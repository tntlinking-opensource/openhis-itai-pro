/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.charge.response;

import com.zxplat.application.outpatient.financial.charge.dto.OpInsurancePreSettleGroupDto;
import com.zxplat.application.outpatient.financial.charge.dto.OpSelfPayRollupDto;
import com.zxplat.application.outpatient.financial.charge.dto.PreSettleChargeLinePreviewDto;
import com.zxplat.domain.infrastructure.integration.workinjury.ExtensionOut.PrepareWorkInjuryInvokeExtensionOut;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

/**
 * 门诊预结算响应。
 */
@Data
@Accessors(chain = true)
@Schema(description = "门诊预结算响应")
public class PreSettleOutpatientChargesResponse {
    /** 支付草稿主键（业务字段）。 */
    @Schema(description = "支付草稿主键")
    private Long paymentDraftId;
    /** 展示应收金额（业务字段）。 */
    @Schema(description = "展示应收金额")
    private BigDecimal displayAmount;
    /** 预结算行预览。 */
    @Schema(description = "预结算行预览")
    private List<PreSettleChargeLinePreviewDto> previews;
    /** 医保收费批次号（2206 成功后返回）。 */
    @Schema(description = "医保收费批次号")
    private String ybChrgBchno;
    /** 医保医疗费总额。 */
    @Schema(description = "医保医疗费总额")
    private BigDecimal ybMedfeeSumamt;
    /** 医保基金支付总额（含统筹/其他基金等，不等于单列统筹）。 */
    @Schema(description = "医保基金支付总额")
    private BigDecimal ybFundPaySumamt;
    /** 基本医保统筹基金支出（hifp_pay）。 */
    @Schema(description = "基本医保统筹基金支出")
    private BigDecimal ybHifpPay;
    /** 其他支出（oth_pay，含电子钱包等）。 */
    @Schema(description = "其他支出")
    private BigDecimal ybOthPay;
    /** 医保个账支付（含共济；规范上已含 {@link #ybAcctMulaidPay}）。 */
    @Schema(description = "医保个账支付")
    private BigDecimal ybAcctPay;
    /**
     * 家庭共济支付（2206 {@code acct_mulaid_pay}）。
     *
     * <p>仅收银展示；是 {@link #ybAcctPay} 中的共济分项，不参与本地应收重算。
     * 内蒙古 V1.34：含省内共济 + 跨省共济；跨省分项见 {@link #ybWltAcctMulaidPay}。</p>
     */
    @Schema(description = "家庭共济支付")
    private BigDecimal ybAcctMulaidPay;
    /** 医保钱包支出（exp_content.wltPay）。 */
    @Schema(description = "医保钱包支出")
    private BigDecimal ybWltPay;
    /** 跨省共济支出（exp_content.wltAcctMulaidPay）。 */
    @Schema(description = "跨省共济支出")
    private BigDecimal ybWltAcctMulaidPay;
    /** 医保现金/自付。 */
    @Schema(description = "医保现金自付")
    private BigDecimal ybPsnCashPay;
    /**
     * 实际支付起付线（2206 {@code act_pay_dedc}；混合结算多组时金额求和）。
     *
     * <p>仅收银展示，不参与本地应收重算。</p>
     */
    @Schema(description = "实际支付起付线")
    private BigDecimal ybActPayDedc;
    /**
     * 公务员标志（2206 {@code cvlserv_flag}，0=否 / 1=是；混合结算取首笔非空）。
     *
     * <p>仅收银展示。</p>
     */
    @Schema(description = "公务员标志")
    private String ybCvlservFlag;
    /**
     * 公务员医疗补助资金支出（2206 {@code cvlserv_pay}；混合结算多组时金额求和）。
     *
     * <p>仅收银展示，不参与本地应收重算。</p>
     */
    @Schema(description = "公务员医疗补助资金支出")
    private BigDecimal ybCvlservPay;
    /**
     * 企业补充医疗保险基金支出（2206 {@code hifes_pay}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "企业补充医疗保险基金支出")
    private BigDecimal ybHifesPay;
    /**
     * 居民大病保险资金支出（2206 {@code hifmi_pay}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "居民大病保险资金支出")
    private BigDecimal ybHifmiPay;
    /**
     * 职工大额医疗费用补助基金支出（2206 {@code hifob_pay}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "职工大额医疗费用补助基金支出")
    private BigDecimal ybHifobPay;
    /**
     * 医疗救助基金支出（2206 {@code maf_pay}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "医疗救助基金支出")
    private BigDecimal ybMafPay;
    /**
     * 伤残人员医疗保障基金支出（2206 {@code hifdm_pay}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "伤残人员医疗保障基金支出")
    private BigDecimal ybHifdmPay;
    /**
     * 全自费金额（2206 {@code fulamt_ownpay_amt}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "全自费金额")
    private BigDecimal ybFulamtOwnpayAmt;
    /**
     * 超限价自费费用（2206 {@code overlmt_selfpay}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "超限价自费费用")
    private BigDecimal ybOverlmtSelfpay;
    /**
     * 先行自付金额（2206 {@code preselfpay_amt}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "先行自付金额")
    private BigDecimal ybPreselfpayAmt;
    /**
     * 符合政策范围金额（2206 {@code inscp_scp_amt}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "符合政策范围金额")
    private BigDecimal ybInscpScpAmt;
    /**
     * 个人负担总金额（2206 {@code psn_part_amt}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "个人负担总金额")
    private BigDecimal ybPsnPartAmt;
    /**
     * 医院负担金额（2206 {@code hosp_part_amt}；混合结算多组求和）。
     *
     * <p>仅收银「报销详情」展示，不参与本地应收重算。</p>
     */
    @Schema(description = "医院负担金额")
    private BigDecimal ybHospPartAmt;
    /** 是否已完成医保 2206 预结算。 */
    @Schema(description = "是否已完成医保预结算")
    private Boolean insurancePreSettled;
    /** MIXED | INSURANCE_ONLY | SELF_PAY_ONLY | WORK_INJURY_INVOKE */
    @Schema(description = "结算构成")
    private String settlementComposition;
    /** 工伤 invoke 首步载荷（settlementComposition=WORK_INJURY_INVOKE 时非空）。 */
    @Schema(description = "工伤 invoke 首步载荷")
    private PrepareWorkInjuryInvokeExtensionOut workInjuryInvokeStep;
    /** 医保分组明细 */
    @Schema(description = "医保预结算分组")
    private List<OpInsurancePreSettleGroupDto> insuranceGroups;
    /** 自费汇总 */
    @Schema(description = "自费汇总")
    private OpSelfPayRollupDto selfPayRollup;

    /**
     * 本批优惠合计（原价−折后）；门控关闭或无打折时为 0（BR-OPC-029）。
     */
    @Schema(description = "本批优惠合计")
    private BigDecimal discountAmountTotal;
}
