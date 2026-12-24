/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.periodbalancedetail.support;

import java.util.Objects;

/**
 * 库房期初期末明细列表聚合键：品种 + 货位（**模式 B**）。
 *
 * <p>{@code locationStoreId} 为 null 与有值视为不同键；未启用货位时各行均为 null，与改前「一品一行」一致。</p>
 */
public final class PeriodBalanceDetailItemLocationKey implements Comparable<PeriodBalanceDetailItemLocationKey> {

    /** 品种主键。 */
    private final Long itemId;

    /** 货位主键；未启用货位或动账无货位维度时为 null。 */
    private final Long locationStoreId;

  /**
     * 构造聚合键。
     *
     * @param itemId         品种主键
     * @param locationStoreId 货位主键（可空）
     */
    private PeriodBalanceDetailItemLocationKey(Long itemId, Long locationStoreId) {
        this.itemId = itemId;
        this.locationStoreId = locationStoreId;
    }

    /**
     * 由品种与货位构造键；品种为空时返回 null。
     *
     * @param itemId          品种
     * @param locationStoreId 货位（可空）
     * @return 聚合键
     */
    public static PeriodBalanceDetailItemLocationKey of(Long itemId, Long locationStoreId) {
        if (itemId == null) {
            return null;
        }
        return new PeriodBalanceDetailItemLocationKey(itemId, locationStoreId);
    }

    /**
     * @return 品种主键
     */
    public Long getItemId() {
        return this.itemId;
    }

    /**
     * @return 货位主键（可空）
     */
    public Long getLocationStoreId() {
        return this.locationStoreId;
    }

    @Override
    public int compareTo(PeriodBalanceDetailItemLocationKey other) {
        if (other == null) {
            return 1;
        }
        int byItem = Long.compare(this.itemId, other.itemId);
        if (byItem != 0) {
            return byItem;
        }
        if (this.locationStoreId == null && other.locationStoreId == null) {
            return 0;
        }
        if (this.locationStoreId == null) {
            return -1;
        }
        if (other.locationStoreId == null) {
            return 1;
        }
        return Long.compare(this.locationStoreId, other.locationStoreId);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || this.getClass() != obj.getClass()) {
            return false;
        }
        PeriodBalanceDetailItemLocationKey other = (PeriodBalanceDetailItemLocationKey) obj;
        return Objects.equals(this.itemId, other.itemId)
            && Objects.equals(this.locationStoreId, other.locationStoreId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.itemId, this.locationStoreId);
    }
}