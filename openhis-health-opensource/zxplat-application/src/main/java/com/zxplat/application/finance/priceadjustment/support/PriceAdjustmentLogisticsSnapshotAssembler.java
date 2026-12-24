/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.priceadjustment.support;

import com.zxplat.domain.administration.chargeitemdefinition.query.ChargeItemDefinitionQueryCommand;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.workflow.inventoryitem.queries.model.AvailableInventoryModel;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemQueryService;
import com.zxplat.application.finance.priceadjustment.support.dto.LogisticsDetailSnapshotRowDto;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 物流调价子表快照组装：全院可用库存按<strong>库房+批号</strong>展开 × 调前价（IF-PRC-05 / BR-PRC-SNAP-002）。
 *
 * <p>库存账面为拆零；写入快照的 {@code quantity} 为包装量，与每包装调前价、界面包装单位同阶。
 * 界面展开按药房分列数量/盈亏；单据底部合计仍为全量汇总。</p>
 */
@Component
@RequiredArgsConstructor
public class PriceAdjustmentLogisticsSnapshotAssembler {

    private final InventoryItemQueryService inventoryItemQueryService;
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;
    private final PriceAdjustmentPackageQuantitySupport packageQuantitySupport;
    private final LocationQueryService locationQueryService;

    /**
     * 按项目列表组装库房+批号明细草稿结构。
     *
     * @param itemTable 物品表名（药品/耗材）
     * @param itemIds   项目主键列表
     * @return 可编辑快照行（按项目+库房+批号展开）
     */
    public List<LogisticsDetailSnapshotRowDto> assemble(String itemTable, List<Long> itemIds) {
        List<LogisticsDetailSnapshotRowDto> rows = new ArrayList<>();
        // Pre：表名或项目列表非法时返回空快照
        if (StringUtils.isEmpty(itemTable) || itemIds == null || itemIds.isEmpty()) {
            return rows;
        }
        String table = itemTable.trim();
        // Pre：批量取包装→拆零倍数，供拆零库存换算包装量
        Map<Long, BigDecimal> packageRatioByItemId =
            this.packageQuantitySupport.loadPackageUnitRatioByItemId(table, itemIds);
        // Asm：逐项目展开库房+批号快照行
        for (Long itemId : itemIds) {
            // 空主键：跳过，避免无效库存查询
            if (itemId == null) {
                continue;
            }
            // Pre：全院可用库存按库房+批号聚合拆零量，再换算包装量
            List<AvailableInventoryModel> inventories =
                this.inventoryItemQueryService.findAvailableInventories(table, itemId, null);
            BigDecimal packageRatio = packageRatioByItemId.get(itemId);
            Map<String, Map<Long, BigDecimal>> qtyByLotAndLocation =
                this.aggregatePackageQuantityByLotAndLocation(inventories, packageRatio);
            // Asm：批号×库房行填充调前进价/售价读侧（每包装价）
            for (Map.Entry<String, Map<Long, BigDecimal>> lotEntry : qtyByLotAndLocation.entrySet()) {
                String lotNumber = lotEntry.getKey();
                BigDecimal oldPurchase =
                    this.chargeItemDefinitionQueryService.resolveFirstLotNumberCostPriceValue(
                        table, itemId, lotNumber);
                BigDecimal oldSelling = this.resolveLotSale(table, itemId, lotNumber);
                for (Map.Entry<Long, BigDecimal> locEntry : lotEntry.getValue().entrySet()) {
                    LogisticsDetailSnapshotRowDto row = new LogisticsDetailSnapshotRowDto();
                    row.setItemId(itemId);
                    row.setLocationId(locEntry.getKey());
                    row.setLotNumber(lotNumber);
                    row.setQuantity(locEntry.getValue());
                    row.setOldPurchaseAmount(oldPurchase);
                    row.setOldSellingAmount(oldSelling);
                    rows.add(row);
                }
            }
        }
        // Asm：批量回填库房展示名，供制单展开列直接展示
        this.enrichLocationNames(rows);
        return rows;
    }

    /**
     * 可用库存按批号再按库位聚合为包装数量。
     *
     * @param inventories  可用库存读模型（拆零账面）
     * @param packageRatio 包装→拆零倍数；可空
     * @return 批号 →（库位 → 包装量）；缺库位行不入图
     */
    private Map<String, Map<Long, BigDecimal>> aggregatePackageQuantityByLotAndLocation(
        List<AvailableInventoryModel> inventories,
        BigDecimal packageRatio
    ) {
        Map<String, Map<Long, BigDecimal>> result = new LinkedHashMap<>();
        // Pre：先按批号+库位累加拆零账面
        for (AvailableInventoryModel inventory : inventories) {
            // 空行跳过
            if (inventory == null) {
                continue;
            }
            String lot = inventory.getLotNumber();
            // 无批号无法与调价子表对齐
            if (StringUtils.isEmpty(lot)) {
                continue;
            }
            Long locationId = inventory.getLocationId();
            // 缺库位：无法按药房展示，跳过（保存展开同口径）
            if (locationId == null) {
                continue;
            }
            BigDecimal splitQty = inventory.getQuantity();
            // 数量空：不参与聚合
            if (splitQty == null) {
                continue;
            }
            String lotKey = lot.trim();
            Map<Long, BigDecimal> byLocation = result.get(lotKey);
            // 该批号首次出现：新建库位桶
            if (byLocation == null) {
                byLocation = new LinkedHashMap<>();
                result.put(lotKey, byLocation);
            }
            BigDecimal packageQty =
                PriceAdjustmentPackageQuantitySupport.toPackageQuantity(splitQty, packageRatio);
            BigDecimal current = byLocation.get(locationId);
            // 同库同批累加包装量（多库存行合并）
            if (current == null) {
                byLocation.put(locationId, packageQty);
            } else {
                byLocation.put(locationId, current.add(packageQty));
            }
        }
        return result;
    }

    /**
     * 批量回填快照行库房展示名。
     *
     * @param rows 快照行；可空
     */
    private void enrichLocationNames(List<LogisticsDetailSnapshotRowDto> rows) {
        // 无行无需 enrich
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> locationIds = new LinkedHashSet<>();
        for (LogisticsDetailSnapshotRowDto row : rows) {
            // 空行或缺库位：跳过
            if (row == null || row.getLocationId() == null) {
                continue;
            }
            locationIds.add(row.getLocationId());
        }
        // 无库位主键：无需查位置表
        if (locationIds.isEmpty()) {
            return;
        }
        Map<Long, String> nameById = this.locationQueryService.mapNamesByIds(locationIds);
        for (LogisticsDetailSnapshotRowDto row : rows) {
            // 空行或缺库位：跳过
            if (row == null || row.getLocationId() == null) {
                continue;
            }
            row.setLocationName(nameById.get(row.getLocationId()));
        }
    }

    /**
     * 解析批号级售价（LOT_NUMBER_PRICE 首条非空 priceValue）。
     *
     * @param itemTable 实例表
     * @param itemId    实例 id
     * @param lotNumber 批号
     * @return 旧售价；无则 null
     */
    private BigDecimal resolveLotSale(String itemTable, Long itemId, String lotNumber) {
        ChargeItemDefinitionQueryCommand cmd = new ChargeItemDefinitionQueryCommand();
        cmd.setInstanceTable(itemTable);
        cmd.setInstanceId(itemId);
        cmd.setLotNo(lotNumber);
        List<com.zxplat.domain.administration.chargeitemdefinition.entity.ChargeItemDefinition> lines =
            this.chargeItemDefinitionQueryService.findLotNumberPriceByInstanceIdAndLot(cmd);
        // 无批号价行：调前售价空，交草稿校验/制单提示
        if (lines == null || lines.isEmpty()) {
            return null;
        }
        // Asm：取首条非空 priceValue 作为调前售价
        for (com.zxplat.domain.administration.chargeitemdefinition.entity.ChargeItemDefinition line : lines) {
            // 空行或金额空：继续找下一条
            if (line != null && line.getPriceValue() != null) {
                return line.getPriceValue();
            }
        }
        return null;
    }
}
