/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.mrms.caserecord.vo;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 病案首页费用汇总快照（落库 / DTO.fees / 4401·卫统·HQMS 同源）。
 *
 * <p>持久化于 {@code mrms_case_record_homepage.medfee_sumamt} / {@code selfpay_amt} /
 * {@code fee_items_json}；{@code loadPage} 进入未冻结首页、「重新统计」或空快照补种时
 * 按当前目录病案结算类型重算覆盖。分项键与术语 {@code mr_settlement_type_code}（1～28）对齐；
 * 手术治疗费父项至少盖住麻醉费+手术费（{@link com.zxplat.domain.share.constants.MrmsConstants#resolveSurgicalTrtFee}）；
 * 西药费父项 = 西药分项+抗菌药物费用（{@link com.zxplat.domain.share.constants.MrmsConstants#resolveWmFee}）。</p>
 */
@Getter
@Setter
public class FeeSummarySnapshot {

    /** 医疗费总额（4401 medfee_sumamt）。 */
    private BigDecimal medfeeSumamt;

    /** 自付金额（4401 selfpay_amt；医保=个人负担，纯自费=总额）。 */
    private BigDecimal selfpayAmt;

    /**
     * 费用分项：键为 4401 参数代码（如 {@code wm_fee}），值为金额。
     */
    private Map<String, BigDecimal> feeItems = new LinkedHashMap<>();
}
