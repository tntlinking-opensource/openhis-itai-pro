/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.chargediscountconfig.request;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/**
 * 整包保存折扣套餐请求：一套餐名/方案 + 多选大类/单项范围。
 */
@Getter
@Setter
public class SaveChargeDiscountPackageRequest {

    /**
     * 编辑时传入待停用的旧套餐编号；新建留空。重建后的新编号由应用层另行发号，不复用本字段。
     */
    private String busNo;

    /**
     * 折扣套餐名称（必填；多行共用；编辑时可改名）。
     */
    private String packageName;

    /**
     * 套餐方案 code（必填）。
     */
    private String schemeEnum;

    /**
     * 折扣率；仅固定折扣必填。
     */
    private BigDecimal discountRate;

    /**
     * 优惠金额；仅固定金额必填。
     */
    private BigDecimal discountAmount;

    /**
     * 备注。
     */
    private String remark;

    /**
     * 院区标识（可空）。
     */
    private Long orgId;

    /**
     * true=编辑整包（按旧 busNo 停用 ACTIVE，再以新号重建）；false/空=新建。
     */
    private Boolean replaceExisting;

    /**
     * 范围明细（多选；至少一行）。
     */
    private List<ChargeDiscountPackageScopeRequest> scopes;
}
