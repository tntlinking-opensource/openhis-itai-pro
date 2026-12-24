/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 费用明细 PATIENT 汇总：按就诊聚合的 CONFIRMED 结算回执摘要（SPI 出参）。
 *
 * <p>同一就诊多笔 CONFIRMED 时金额代数加总，结算时间/险种/合同取最新一笔。</p>
 */
@Data
@Accessors(chain = true)
public class InsuranceSettlementEncounterSummaryExtensionOut {

    /** 就诊主键。 */
    private Long encounterId;

    /** 合同主键（最新一笔 CONFIRMED；解析省/市/自费类别）。 */
    private Long contractId;

    /** 险种类型码（最新一笔；解析职工/居民）。 */
    private String insutype;

    /** 结算时间（最新一笔；空 setl_time 时可回落 created_at）。 */
    private LocalDateTime setlTime;

    /** 医疗费总额合计。 */
    private BigDecimal medfeeSumamt;

    /** 基金支付总额合计。 */
    private BigDecimal fundPaySumamt;

    /** 个人账户支付合计。 */
    private BigDecimal acctPay;

    /** 现金支付合计。 */
    private BigDecimal psnCashPay;
}
