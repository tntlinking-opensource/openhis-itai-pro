/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.custom.chargediscountconfig.command;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/**
 * 整包保存折扣套餐：同一套餐名/方案下写入多条大类或单项范围。
 *
 * <p>{@code replaceExisting=true} 时先按 {@code previousBusNo} 停用旧包 ACTIVE，再以新 {@code busNo} 重建
 * （编辑=停用后新建，编号不复用）。</p>
 */
@Getter
@Setter
public class SaveChargeDiscountPackageCommand {

    /**
     * 本包新建行使用的业务编号（一律新号，由应用层发号后传入）。
     */
    private String busNo;

    /**
     * 编辑时待停用的旧套餐编号；新建为空。
     */
    private String previousBusNo;

    /**
     * 折扣套餐名称（多行共用）。
     */
    private String packageName;

    /**
     * 套餐方案 code。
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
     * 备注（写入本包每一行）。
     */
    private String remark;

    /**
     * 院区标识（可空）。
     */
    private Long orgId;

    /**
     * 操作人标识（审计；可空）。
     */
    private Long operatorId;

    /**
     * true=编辑：按 previousBusNo 停用旧包再以新 busNo 重建；false=新建，同名已有 ACTIVE 则冲突。
     */
    private Boolean replaceExisting;

    /**
     * 范围明细（至少一行；大类/单项可混选）。
     */
    private List<ChargeDiscountPackageScopeCommand> scopes;
}
