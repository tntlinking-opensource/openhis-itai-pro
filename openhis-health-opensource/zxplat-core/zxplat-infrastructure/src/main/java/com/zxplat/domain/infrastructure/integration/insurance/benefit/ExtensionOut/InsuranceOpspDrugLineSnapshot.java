/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.benefit.ExtensionOut;

import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 人员慢特病用药记录行快照（5205 等用药查询单行）。
 */
@Data
@Accessors(chain = true)
public class InsuranceOpspDrugLineSnapshot {

    /** 费用发生时间。 */
    private String feeOcurTime;

    /** 医保目录编码。 */
    private String hilistCode;

    /** 医保目录名称。 */
    private String hilistName;

    /** 数量。 */
    private BigDecimal cnt;

    /** 单价。 */
    private BigDecimal pric;

    /** 收费项目等级。 */
    private String chrgitmLv;

    /** 定点医药机构名称。 */
    private String fixmedinsName;

    /** 医疗类别。 */
    private String medType;

    /** 商品名。 */
    private String prodname;

    /** 规格。 */
    private String spec;

    /** 剂型名称（5205 dosform_name）。 */
    private String dosformName;

    /** 医药机构目录名称（5205 medins_list_name）。 */
    private String medinsListName;

    /**
     * 单位。
     *
     * <p>国标 5205 输出无固定单位字段；地方平台偶发回传 {@code unt}/{@code unit} 等时落此列。</p>
     */
    private String unt;

    /**
     * 厂家/生产企业。
     *
     * <p>国标 5205 输出无固定厂家字段；地方平台偶发回传 {@code prdr_name} 等时落此列。</p>
     */
    private String prdrName;

    /**
     * 明细金额。
     *
     * <p>仅取 5205 平台金额字段（如 {@code det_item_fee_sumamt}/{@code amt}）；缺失保持空，
     * 调用方不得用数量×单价推算或目录补全。</p>
     */
    private BigDecimal amt;
}
