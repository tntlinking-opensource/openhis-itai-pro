/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.shared.support;

import java.util.function.Consumer;

import org.springframework.stereotype.Component;

/**
 * 选品分页行：目的货位回填钩子。
 *
 * <p><b>产品口径（2026-11-19）</b>：货位可选——未选手选则保持空（挂库房级），
 * <strong>禁止</strong>按账面/首货位自动预填 {@code purposeLocationStoreId}，
 * 否则进货同意后库存明细会误显「1柜」等用户未分配的货位。</p>
 */
@Component
public class ProductSelectionPurposeLocationStoreEnrichSupport {

    /**
     * 单行目的货位：货位可选，不再自动预填；已有值不改。
     *
     * @param purposeLocationId             目的库房主键（忽略）
     * @param itemTable                     物品表名（忽略）
     * @param itemId                        物品定义主键（忽略）
     * @param lotNumber                     批号（忽略）
     * @param currentPurposeLocationStoreId 已有目的货位；非空则不改
     * @param purposeStoreIdConsumer        回写默认货位主键（本实现不调用）
     */
    public void enrichDefaultPurposeLocationStoreIdIfAbsent(
        Long purposeLocationId,
        String itemTable,
        Long itemId,
        String lotNumber,
        Long currentPurposeLocationStoreId,
        Consumer<Long> purposeStoreIdConsumer) {
        // Gate：货位可选——禁止按账面自动预填
        if (purposeStoreIdConsumer == null) {
            return;
        }
        if (currentPurposeLocationStoreId != null) {
            return;
        }
        // 故意不预填：purposeLocationId / itemTable / itemId / lotNumber 仅保留签名兼容
        if (purposeLocationId == null && itemId == null && itemTable == null && lotNumber == null) {
            return;
        }
    }
}
