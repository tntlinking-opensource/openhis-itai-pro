/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.setting;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.framework.setting.domain.SettingDefinitionEnum;
import com.zxplat.framework.setting.domain.service.SettingManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 读取全院「药耗售价策略」互斥开关（{@link SettingDefinitionEnum#MEDICATION_DEVICE_SALE_PRICING_STRATEGY}）。
 *
 * <p>{@code 0}（默认）新挂费取批号 {@code LOT_NUMBER_PRICE}；{@code 1} 取目录 {@code SALE}。
 * 缺省或非法值按 {@code 0}。只影响药耗<strong>新挂费售价取源</strong>与策略1下目录改价/入库不盖 SALE；
 * 已落库账单、进价反查、缺账报错、货位只读进价等与本开关无关。</p>
 */
@Component
@RequiredArgsConstructor
public class MedicationDeviceSalePricingStrategyResolver {

    /** 全局设置读侧。 */
    private final SettingManager settingManager;

    /**
     * 当前是否为目录售价策略（{@code 1}）。
     *
     * @return {@code true} 表示临床新挂费应锚 {@code SALE}
     */
    public boolean isCatalogSaleStrategy() {
        String effective = this.resolveEffectiveStrategyValue();
        return GeneralSharedConstants.MEDICATION_DEVICE_SALE_PRICING_STRATEGY_CATALOG.equals(effective);
    }

    /**
     * 当前是否为批号售价策略（{@code 0}）；缺省/非法亦视为批号策略。
     *
     * @return {@code true} 表示临床新挂费应锚 {@code LOT_NUMBER_PRICE}
     */
    public boolean isLotNumberSaleStrategy() {
        return !this.isCatalogSaleStrategy();
    }

    /**
     * 解析并规范化设置值：仅 {@code 1} 为目录策略，其余一律 {@code 0}。
     *
     * @return 规范化策略值
     */
    private String resolveEffectiveStrategyValue() {
        String value = this.settingManager.getEffectiveValue(
            SettingDefinitionEnum.MEDICATION_DEVICE_SALE_PRICING_STRATEGY.getName());
        if (value == null) {
            return GeneralSharedConstants.MEDICATION_DEVICE_SALE_PRICING_STRATEGY_LOT_NUMBER;
        }
        String trimmed = value.trim();
        if (GeneralSharedConstants.MEDICATION_DEVICE_SALE_PRICING_STRATEGY_CATALOG.equals(trimmed)) {
            return GeneralSharedConstants.MEDICATION_DEVICE_SALE_PRICING_STRATEGY_CATALOG;
        }
        return GeneralSharedConstants.MEDICATION_DEVICE_SALE_PRICING_STRATEGY_LOT_NUMBER;
    }
}