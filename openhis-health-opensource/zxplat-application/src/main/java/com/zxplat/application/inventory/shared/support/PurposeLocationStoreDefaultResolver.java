/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.shared.support;

import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryCatalogAvailabilityRowModel;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemQueryService;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 目的货位默认解析：按目的库房账面库存行选取默认 {@code purpose_location_store_id}。
 *
 * <p>产品口径：效期（expiration/end）最晚 → 数量多 → 更新时间/创建时间新。</p>
 */
@Component
public class PurposeLocationStoreDefaultResolver {

    private final InventoryItemQueryService inventoryItemQueryService;

    /**
     * @param inventoryItemQueryService 库存项查询服务
     */
    public PurposeLocationStoreDefaultResolver(InventoryItemQueryService inventoryItemQueryService) {
        this.inventoryItemQueryService = inventoryItemQueryService;
    }

    /**
     * 在目的库房下，按品+批号从账面行中解析默认目的货位。
     *
     * @param purposeLocationId 目的库房主键
     * @param itemTable         物品表名
     * @param itemId            物品定义主键
     * @param lotNumber         批号；空则不限批号
     * @return 默认目的货位主键；无候选或库房未启用货位语义时返回 null
     */
    public Long resolveDefaultPurposeStoreId(
        Long purposeLocationId,
        String itemTable,
        Long itemId,
        String lotNumber) {
        if (purposeLocationId == null || itemId == null || StringUtils.isEmpty(itemTable)) {
            return null;
        }
        List<Long> locationIds = new ArrayList<>();
        locationIds.add(purposeLocationId);
        List<Long> itemIds = new ArrayList<>();
        itemIds.add(itemId);
        List<InventoryCatalogAvailabilityRowModel> bookRows =
            this.inventoryItemQueryService.findWarehouseBookCatalogRowsForOrder(
                itemTable.trim(), itemIds, locationIds);
        if (bookRows == null || bookRows.isEmpty()) {
            return null;
        }
        String lotNorm = null;
        if (StringUtils.isNotEmpty(lotNumber)) {
            lotNorm = lotNumber.trim();
        }
        List<InventoryCatalogAvailabilityRowModel> candidates = new ArrayList<>();
        for (InventoryCatalogAvailabilityRowModel row : bookRows) {
            if (row == null) {
                continue;
            }
            if (row.getLocationStoreId() == null) {
                continue;
            }
            if (lotNorm != null) {
                String rowLot = row.getLotNumber();
                if (rowLot == null) {
                    continue;
                }
                if (!lotNorm.equals(rowLot.trim())) {
                    continue;
                }
            }
            candidates.add(row);
        }
        if (candidates.isEmpty()) {
            return null;
        }
        Collections.sort(candidates, this.buildDefaultPurposeStoreComparator());
        InventoryCatalogAvailabilityRowModel best = candidates.get(0);
        return best.getLocationStoreId();
    }

    /**
     * 默认目的货位排序：效期降序（null 最后）→ 数量降序 → 更新时间降序 → 创建时间降序。
     *
     * @return 比较器
     */
    private Comparator<InventoryCatalogAvailabilityRowModel> buildDefaultPurposeStoreComparator() {
        return (left, right) -> {
            int expiryCmp = this.compareExpirationDescNullsLast(left.getExpirationDate(), right.getExpirationDate());
            if (expiryCmp != 0) {
                return expiryCmp;
            }
            int qtyCmp = this.compareQuantityDesc(left.getQuantity(), right.getQuantity());
            if (qtyCmp != 0) {
                return qtyCmp;
            }
            int updatedCmp =
                this.compareTimeDescNullsLast(left.getUpdatedAt(), right.getUpdatedAt());
            if (updatedCmp != 0) {
                return updatedCmp;
            }
            return this.compareTimeDescNullsLast(left.getCreatedAt(), right.getCreatedAt());
        };
    }

    /**
     * 效期降序；null 视为最晚效期缺失，排在最后。
     */
    private int compareExpirationDescNullsLast(LocalDateTime left, LocalDateTime right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return right.compareTo(left);
    }

    /**
     * 数量降序；null 视为零。
     */
    private int compareQuantityDesc(BigDecimal left, BigDecimal right) {
        BigDecimal l = left;
        if (l == null) {
            l = BigDecimal.ZERO;
        }
        BigDecimal r = right;
        if (r == null) {
            r = BigDecimal.ZERO;
        }
        return r.compareTo(l);
    }

    /**
     * 时刻降序；null 排后。
     */
    private int compareTimeDescNullsLast(LocalDateTime left, LocalDateTime right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        return right.compareTo(left);
    }
}