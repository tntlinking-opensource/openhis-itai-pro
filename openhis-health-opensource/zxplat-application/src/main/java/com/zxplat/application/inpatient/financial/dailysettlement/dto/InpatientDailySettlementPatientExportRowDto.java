/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.dailysettlement.dto;

import com.zxplat.domain.share.constants.ChargeItemAmountScaleConstants;
import com.zxplat.framework.core.application.annotation.Excel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 住院日结患者分项导出行（IF-IP-DCL-07；列头对齐出院结算按患者台账）。
 *
 * <p>一行一患者；金额走 {@link BigDecimal} + {@code AnnotatedExcelExporter} 数字格。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院日结患者分项导出行")
public class InpatientDailySettlementPatientExportRowDto {

    /** 分块序号。 */
    @Excel(name = "序号", sort = 1)
    private Integer seqNo;

    /** 科室名称（就诊当前科室）。 */
    @Excel(name = "科室", sort = 2)
    private String organizationName;

    /** 患者姓名。 */
    @Excel(name = "姓名", sort = 3)
    private String patientName;

    /** 人员（险种展示名；无险种时「全自费」）。 */
    @Excel(name = "人员", sort = 4)
    private String personnelLabel;

    /** 入院时间（yyyy-MM-dd HH:mm:ss）。 */
    @Excel(name = "入院时间", sort = 5)
    private String admissionTimeText;

    /** 结算时间（窗内住院结算单最晚 billDate；仅预交金时可空）。 */
    @Excel(name = "结算时间", sort = 6)
    private String settlementTimeText;

    /** 病种（就诊主诊断目录名；无主诊回落首条诊断描述）。 */
    @Excel(name = "病种", sort = 7)
    private String diseaseName;

    /** 输血费（fin_type 2003 折后）。 */
    @Excel(name = "输血", sort = 8, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal bloodTransfusionAmount;

    /** 麻醉费（fin_type 2001 折后）。 */
    @Excel(name = "麻醉", sort = 9, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal anesthesiaAmount;

    /** 手术费（fin_type 1005 折后）。 */
    @Excel(name = "手术费", sort = 10, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal surgeryAmount;

    /** 费用合计（折后总收入，不含预交金）。 */
    @Excel(name = "费用合计", sort = 11, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal totalCostAmount;

    /** 医保负担（统筹/基金，不含个账）。 */
    @Excel(name = "医保负担", sort = 12, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal insuranceBurdenAmount;

    /** 实收自费（非医保费用性质总额代数和）。 */
    @Excel(name = "实收自费", sort = 13, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal selfPayActualAmount;

    /** 期间预交费（本就诊正向预交金原交合计，不限日结窗、不与退款轧差）。 */
    @Excel(name = "期间预交费", sort = 14, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal depositAmount;

    /** 补交金额（结算自付渠道实付，非补预交金）。 */
    @Excel(name = "补交金额", sort = 15, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal settleSupplementAmount;

    /** 退款金额（退预交金/多退）。 */
    @Excel(name = "退款金额", sort = 16, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal depositRefundAmount;

    /** 应收未收（本期无日结对等口径，固定 0）。 */
    @Excel(name = "应收未收", sort = 17, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal receivableUncollectedAmount;

    /** 应退未退（本期无日结对等口径，固定 0）。 */
    @Excel(name = "应退未退", sort = 18, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal refundPendingAmount;

    /** 打折多退（本期无对等口径，固定 0；勿用折扣合计冒充）。 */
    @Excel(name = "打折多退", sort = 19, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal discountOverRefundAmount;

    /** 账户支付（医保个账）。 */
    @Excel(name = "账户支付", sort = 20, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal accountPayAmount;

    /** 单间费（本期无独立 fin_type/识别规则，固定 0）。 */
    @Excel(name = "单间费", sort = 21, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    private BigDecimal privateRoomAmount;

    /** 是否手术（手术费&gt;0 为「是」，否则「否」）。 */
    @Excel(name = "是否手术", sort = 22)
    private String surgeryFlagText;

    /** 来源（入院类型 admit_source 展示名）。 */
    @Excel(name = "来源", sort = 23)
    private String sourceLabel;

    /** 备注（有折扣时「有优惠」，否则可空）。 */
    @Excel(name = "备注", sort = 24)
    private String remark;
}
