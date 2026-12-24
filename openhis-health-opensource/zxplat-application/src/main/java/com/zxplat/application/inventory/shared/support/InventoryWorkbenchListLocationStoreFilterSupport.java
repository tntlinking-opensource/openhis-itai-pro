/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.shared.support;

import com.zxplat.domain.workflow.supplyrequest.queries.SupplyRequestDocumentListQuery;

/**
 * 库存单据工作站侧栏货位筛选 → {@link SupplyRequestDocumentListQuery} 映射。
 *
 * <p>空值表示不限；与 DD-库存货位「无启用货位时侧栏不展示货位筛」一致。</p>
 * <p>产品口径：侧栏仅一个货位时，列表谓词为行上源货位或目的货位任一命中（OR）。</p>
 */
public final class InventoryWorkbenchListLocationStoreFilterSupport {

    private InventoryWorkbenchListLocationStoreFilterSupport() {
    }

    /**
     * 绑定可选源货位等值过滤（遗留：与目的货位双传时 AND）。
     *
     * @param listQuery             供应请求列表查询
     * @param sourceLocationStoreId 侧栏所选源货位；null 则不过滤
     */
    public static void applySourceLocationStoreFilter(
        SupplyRequestDocumentListQuery listQuery,
        Long sourceLocationStoreId) {
        if (listQuery == null) {
            return;
        }
        if (sourceLocationStoreId != null) {
            listQuery.setSourceLocationStoreId(sourceLocationStoreId);
        }
    }

    /**
     * 绑定可选目的货位等值过滤（遗留：与源货位双传时 AND）。
     *
     * @param listQuery               供应请求列表查询
     * @param purposeLocationStoreId 侧栏所选目的货位；null 则不过滤
     */
    public static void applyPurposeLocationStoreFilter(
        SupplyRequestDocumentListQuery listQuery,
        Long purposeLocationStoreId) {
        if (listQuery == null) {
            return;
        }
        if (purposeLocationStoreId != null) {
            listQuery.setPurposeLocationStoreId(purposeLocationStoreId);
        }
    }

    /**
     * 侧栏单货位：写入 {@link SupplyRequestDocumentListQuery#setLocationStoreId(Long)}，列表 OR 源/目的货位列。
     *
     * @param listQuery       供应请求列表查询
     * @param locationStoreId 侧栏所选货位；null 则不过滤
     */
    public static void applyEitherSideLocationStoreFilter(
        SupplyRequestDocumentListQuery listQuery,
        Long locationStoreId) {
        if (listQuery == null) {
            return;
        }
        if (locationStoreId != null) {
            listQuery.setLocationStoreId(locationStoreId);
        }
    }

    /**
     * 解析侧栏货位主键：显式 {@code locationStoreId} 优先，否则回落目的/源遗留字段（单侧栏语义）。
     *
     * @param locationStoreId         统一侧栏货位；可空
     * @param sourceLocationStoreId   遗留源货位；可空
     * @param purposeLocationStoreId  遗留目的货位；可空
     * @return 用于 OR 筛选的货位主键；均无则 null
     */
    public static Long resolveSidebarLocationStoreId(
        Long locationStoreId,
        Long sourceLocationStoreId,
        Long purposeLocationStoreId) {
        if (locationStoreId != null) {
            return locationStoreId;
        }
        if (purposeLocationStoreId != null) {
            return purposeLocationStoreId;
        }
        return sourceLocationStoreId;
    }

    /**
     * 解析侧栏货位（仅目的遗留字段或统一字段的单侧栏页）。
     *
     * @param locationStoreId        统一侧栏货位；可空
     * @param purposeLocationStoreId 侧栏目的货位；可空
     * @return 用于 OR 筛选的货位主键；均无则 null
     */
    public static Long resolveSidebarLocationStoreId(
        Long locationStoreId,
        Long purposeLocationStoreId) {
        if (locationStoreId != null) {
            return locationStoreId;
        }
        return purposeLocationStoreId;
    }

    /**
     * 解析侧栏货位（仅源遗留字段或统一字段，如退库列表）。
     *
     * @param locationStoreId       统一侧栏货位；可空
     * @param sourceLocationStoreId 侧栏源货位；可空
     * @return 用于 OR 筛选的货位主键；均无则 null
     */
    public static Long resolveSidebarLocationStoreIdFromSource(
        Long locationStoreId,
        Long sourceLocationStoreId) {
        if (locationStoreId != null) {
            return locationStoreId;
        }
        return sourceLocationStoreId;
    }
}