/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.inventoryitem.valueobject;

import lombok.Getter;
import lombok.Setter;

/**
 * 库存匹配键：业务定位以库房 + 物品表 + 物品主键 + 批号 + 供应商为准；
 * 再叠加可选 {@link #locationStoreId}（有值则为六元组，DD-库存货位 / DM-WKF-008）。
 *
 * <p>读侧 {@link com.zxplat.domain.workflow.inventoryitem.service.InventoryItemQueryService#findFirstIdByInventoryMatchKey}
 * 在 {@link #supplierId} 非空时按键收窄；{@link #locationStoreId} 非空则精确匹配货位行，为空则只匹配无货位（库房级）行——
 * 即使该库房已启用货位，亦允许存在并匹配 {@code location_store_id = null} 的库房级账面。
 * 供应商为空时忽略数量已清零的历史行，同批多行按 FEFO 择首条有量行。
 * 出库扣减须走 {@code allocateAndDecrease} 拆分，禁止把整笔数量砸在这一条上。</p>
 */
@Getter
@Setter
public class InventoryMatchKey {

    /** 供应商标识；入账/加量定位时须非空，方可拆开同批号不同供应商账面。 */
    private Long supplierId;

    /** 产品批号。 */
    private String lotNumber;

    /** 库房标识。 */
    private Long locationId;

    /**
     * 货位标识（{@code adm_location.id}，形态 STORE）。
     * <p>可空：null 匹配库房级无货位行；非空则精确匹配该货位行（库房有启用货位时亦可写 null）。</p>
     */
    private Long locationStoreId;

    /** 物品定义表名。 */
    private String itemTable;

    /** 物品定义标识。 */
    private Long itemId;
}
