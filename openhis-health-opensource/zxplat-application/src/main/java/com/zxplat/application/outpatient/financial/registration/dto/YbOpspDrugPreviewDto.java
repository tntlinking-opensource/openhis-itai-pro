/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.registration.dto;

import lombok.Data;
import lombok.experimental.Accessors;

/** 5205 人员慢特病用药记录预览行（挂号读卡待遇预览）。 */
@Data
@Accessors(chain = true)
public class YbOpspDrugPreviewDto {

    /** 费用发生时间（平台回传原文）。 */
    private String feeOcurTime;

    /** 医保目录编码。 */
    private String hilistCode;

    /** 医保目录名称。 */
    private String hilistName;

    /** 数量（去尾零纯字符串；平台无值则为空）。 */
    private String cnt;

    /** 单价（去尾零纯字符串；平台无值则为空）。 */
    private String pric;

    /**
     * 明细金额（去尾零纯字符串）。
     * <p>仅落 5205 回传金额字段；平台缺失时为空，应用层不推算、不目录补全。</p>
     */
    private String amt;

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

    /** 剂型名称。 */
    private String dosformName;

    /** 医药机构目录名称。 */
    private String medinsListName;

    /** 单位（地方扩展，国标 5205 可能为空）。 */
    private String unt;

    /** 厂家（地方扩展，国标 5205 可能为空）。 */
    private String prdrName;
}
