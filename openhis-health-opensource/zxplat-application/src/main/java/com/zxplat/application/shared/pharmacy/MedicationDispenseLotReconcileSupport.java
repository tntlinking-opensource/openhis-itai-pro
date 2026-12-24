/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.pharmacy;

import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.administration.product.support.ProductDefinitionDisplaySupport;
import com.zxplat.domain.medication.medicationdispense.command.RebindPendingDispenseLotNumbersCommand;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseDomainService;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.product.MedicationProductUnitConversionSource;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryCatalogAvailabilityRowModel;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemQueryService;
import com.zxplat.domain.workflow.inventoryitem.support.MedicationProductQuantityToSplitUnitConverter;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 待发/已汇总发放行批号同批净可用对账（GAP-EXE-011）。
 *
 * <p>执行写批后他单可能已扣同批账面，导致「粘住」的旧批号在核发同批门禁失败。
 * 汇总领药与汇总核发前：按「物理同批 − 他单同批预占」重算 FEFO 批号并落库，再走库存 Gate。</p>
 */
@Component
@RequiredArgsConstructor
public class MedicationDispenseLotReconcileSupport {

    /** 库存读侧：物理批次与行锁。 */
    private final InventoryItemQueryService inventoryItemQueryService;
    /** 发放读侧：同批待发预占（拆零）。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    /** 发放写侧：批号重绑。 */
    private final MedicationDispenseDomainService medicationDispenseDomainService;
    /** 药品目录读模型（单位换算）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;

    /**
     * 对本批待发/已汇总发放行按当前库存重绑批号（同批净可用不足则改绑 FEFO 下一批）。
     *
     * <p>本批行排除出预占后再算净可用，避免自占；仍不足则抛库存不足（与核发 Gate 同族文案）。</p>
     *
     * @param dispenses  待对账发放实体（须已加载；方法内会改写内存中的 {@code lotNumber}）
     * @param operatorId 操作人；可空（审计用）
     */
    public void reconcileLotNumbersForPendingDispenses(List<MedicationDispense> dispenses, Long operatorId) {
        // Gate：空列表无需对账
        if (dispenses == null || dispenses.isEmpty()) {
            return;
        }
        List<MedicationDispense> candidates = this.collectRebindCandidates(dispenses);
        // Gate：无可重绑态行则跳过
        if (candidates.isEmpty()) {
            return;
        }
        Map<String, ProductDefinitionDisplayDto> productByKey = this.loadProducts(candidates);
        Map<String, List<MedicationDispense>> groups = this.groupByMedicationAndLocation(candidates);
        List<RebindPendingDispenseLotNumbersCommand.Item> rebindItems = new ArrayList<>();
        for (Map.Entry<String, List<MedicationDispense>> entry : groups.entrySet()) {
            List<MedicationDispense> groupRows = entry.getValue();
            if (groupRows == null || groupRows.isEmpty()) {
                continue;
            }
            MedicationDispense sample = groupRows.get(0);
            Long medicationId = sample.getMedicationId();
            Long locationId = sample.getLocationId();
            String productKey = ProductDefinitionKeyUtil.buildCompositeKey(
                TableNameConstants.MED_MEDICATION_DEFINITION, medicationId);
            ProductDefinitionDisplayDto product = productByKey.get(productKey);
            // Gate：无目录无法换算拆零，无法与核发 Gate 同口径
            if (product == null) {
                throw new BusinessException(
                    ErrorCodeConstants.EX_OPP_205_STOCK_OR_LOCATION_INVALID,
                    "库存不足，请联系库管");
            }
            List<RebindPendingDispenseLotNumbersCommand.Item> groupItems =
                this.reconcileOneMedicationLocationGroup(groupRows, medicationId, locationId, product);
            rebindItems.addAll(groupItems);
        }
        // Cmd：仅有变更时落库重绑
        if (rebindItems.isEmpty()) {
            return;
        }
        RebindPendingDispenseLotNumbersCommand command = new RebindPendingDispenseLotNumbersCommand();
        command.setOperatorId(operatorId);
        command.setItems(rebindItems);
        medicationDispenseDomainService.rebindPendingDispenseLotNumbers(command);
        // Asm：同步调用方内存实体批号，供后续 Gate/扣库读同一值
        Map<Long, String> lotById = new HashMap<>();
        for (RebindPendingDispenseLotNumbersCommand.Item item : rebindItems) {
            if (item == null || item.getDispenseId() == null) {
                continue;
            }
            lotById.put(item.getDispenseId(), item.getLotNumber());
        }
        for (MedicationDispense row : dispenses) {
            if (row == null || row.getId() == null) {
                continue;
            }
            String reboundLot = lotById.get(row.getId());
            if (reboundLot == null) {
                continue;
            }
            row.setLotNumber(reboundLot);
        }
    }

    /**
     * 筛选可重绑态发放行（PREPARATION / SUMMARIZED，且有药品、库房、正数量）。
     *
     * @param dispenses 入参发放行
     * @return 候选列表（保持入参相对序）
     */
    private List<MedicationDispense> collectRebindCandidates(List<MedicationDispense> dispenses) {
        List<MedicationDispense> candidates = new ArrayList<>();
        for (MedicationDispense row : dispenses) {
            if (row == null || row.getId() == null) {
                continue;
            }
            // 仅待配药/已汇总未核发可改批
            if (!DispenseStatus.PREPARATION.equals(row.getStatusEnum())
                && !DispenseStatus.SUMMARIZED.equals(row.getStatusEnum())) {
                continue;
            }
            if (row.getMedicationId() == null || row.getLocationId() == null) {
                continue;
            }
            BigDecimal qty = row.getQuantity();
            if (qty == null) {
                qty = row.getDispenseQuantity();
            }
            // 无正数量不占批
            if (qty == null || qty.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            candidates.add(row);
        }
        return candidates;
    }

    /**
     * 批量加载本批药品目录读模型。
     *
     * @param candidates 候选发放行
     * @return 复合键 → 产品展示
     */
    private Map<String, ProductDefinitionDisplayDto> loadProducts(List<MedicationDispense> candidates) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (MedicationDispense row : candidates) {
            if (row.getMedicationId() == null) {
                continue;
            }
            if (!seen.add(row.getMedicationId())) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
            lookup.setProductDefinitionId(row.getMedicationId());
            lookups.add(lookup);
        }
        return productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
    }

    /**
     * 按药品+库房分组（组内独立对账批号池）。
     *
     * @param candidates 候选行
     * @return 分组键 → 行列表
     */
    private Map<String, List<MedicationDispense>> groupByMedicationAndLocation(List<MedicationDispense> candidates) {
        Map<String, List<MedicationDispense>> groups = new LinkedHashMap<>();
        for (MedicationDispense row : candidates) {
            String key = row.getMedicationId() + ":" + row.getLocationId();
            List<MedicationDispense> bucket = groups.get(key);
            if (bucket == null) {
                bucket = new ArrayList<>();
                groups.put(key, bucket);
            }
            bucket.add(row);
        }
        return groups;
    }

    /**
     * 单组（同品同库）按同批净可用 FEFO 选定批号；当前批仍够则保留。
     *
     * @param groupRows    同组发放行
     * @param medicationId 药品定义主键
     * @param locationId   库房库位主键
     * @param product      产品读模型
     * @return 需要落库的重绑项（批号相对原值有变更的行）
     */
    private List<RebindPendingDispenseLotNumbersCommand.Item> reconcileOneMedicationLocationGroup(
        List<MedicationDispense> groupRows,
        Long medicationId,
        Long locationId,
        ProductDefinitionDisplayDto product) {
        MedicationProductUnitConversionSource conversionSource =
            ProductDefinitionDisplaySupport.toUnitConversionSource(product);
        String displayName = ProductDefinitionDisplaySupport.resolveProductDisplayName(product, "药品");
        // Pre：本批 id 排除出预占，避免自占导致假不足
        List<Long> excludeIds = new ArrayList<>();
        for (MedicationDispense row : groupRows) {
            excludeIds.add(row.getId());
        }
        List<Long> locationIds = Collections.singletonList(locationId);
        List<Long> medicationIds = Collections.singletonList(medicationId);
        List<InventoryCatalogAvailabilityRowModel> physical =
            inventoryItemQueryService.findAvailableCatalogRowsForOrder(
                TableNameConstants.MED_MEDICATION_DEFINITION, medicationIds, locationIds);
        // Pre：锁物理行，降低对账与后续扣库之间的 TOCTOU
        inventoryItemQueryService.lockInventoryRowsForCatalogAvailability(physical);
        this.sortPhysicalRowsFefo(physical);
        Map<String, BigDecimal> netSplitByLot = this.buildNetSplitByLot(
            physical, locationId, medicationId, conversionSource, excludeIds);
        List<String> fefoLots = this.orderedLotKeys(physical, netSplitByLot);
        // Pre：稳定序按发放主键，保证同批多次对账结果可复现
        List<MedicationDispense> ordered = new ArrayList<>(groupRows);
        ordered.sort(Comparator.comparing(MedicationDispense::getId));
        List<RebindPendingDispenseLotNumbersCommand.Item> changed = new ArrayList<>();
        for (MedicationDispense row : ordered) {
            BigDecimal businessQty = row.getQuantity();
            if (businessQty == null) {
                businessQty = row.getDispenseQuantity();
            }
            BigDecimal needSplit = MedicationProductQuantityToSplitUnitConverter.medicationQuantityToSplitUnit(
                conversionSource, row.getUnitCode(), businessQty);
            String chosenLot = this.pickLotForNeed(row.getLotNumber(), needSplit, fefoLots, netSplitByLot);
            // Gate：全库同品仍盖不住本行 → 与核发同族不足
            if (chosenLot == null) {
                throw new BusinessException(
                    ErrorCodeConstants.EX_OPP_205_STOCK_OR_LOCATION_INVALID,
                    "【" + displayName + "】可用库存不足以覆盖待发数量");
            }
            BigDecimal remain = netSplitByLot.get(chosenLot);
            if (remain == null) {
                remain = BigDecimal.ZERO;
            }
            netSplitByLot.put(chosenLot, remain.subtract(needSplit));
            String previousLot = row.getLotNumber();
            boolean lotChanged = true;
            if (previousLot != null && chosenLot.equals(previousLot.trim())) {
                lotChanged = false;
            }
            // 批号未变则不写库，仅扣减本轮净可用
            if (!lotChanged) {
                continue;
            }
            RebindPendingDispenseLotNumbersCommand.Item item = new RebindPendingDispenseLotNumbersCommand.Item();
            item.setDispenseId(row.getId());
            item.setLotNumber(chosenLot);
            changed.add(item);
        }
        return changed;
    }

    /**
     * 物理批次按效期升序、主键升序（FEFO）。
     *
     * @param physical 物理可用行（原地排序）
     */
    private void sortPhysicalRowsFefo(List<InventoryCatalogAvailabilityRowModel> physical) {
        if (physical == null || physical.size() <= 1) {
            return;
        }
        physical.sort((left, right) -> {
            if (left == null && right == null) {
                return 0;
            }
            if (left == null) {
                return 1;
            }
            if (right == null) {
                return -1;
            }
            LocalDateTime leftExp = left.getExpirationDate();
            LocalDateTime rightExp = right.getExpirationDate();
            if (leftExp == null && rightExp != null) {
                return 1;
            }
            if (leftExp != null && rightExp == null) {
                return -1;
            }
            if (leftExp != null && rightExp != null) {
                int byExp = leftExp.compareTo(rightExp);
                if (byExp != 0) {
                    return byExp;
                }
            }
            Long leftId = left.getId();
            Long rightId = right.getId();
            if (leftId == null && rightId == null) {
                return 0;
            }
            if (leftId == null) {
                return 1;
            }
            if (rightId == null) {
                return -1;
            }
            return leftId.compareTo(rightId);
        });
    }

    /**
     * 按批号累计物理量并减去他单同批预占，得到可再分配净拆零量。
     *
     * @param physical          物理行
     * @param locationId        库房
     * @param medicationId      药品
     * @param conversionSource  换算源
     * @param excludeIds        本批排除预占的发放主键
     * @return 批号 → 净拆零量
     */
    private Map<String, BigDecimal> buildNetSplitByLot(
        List<InventoryCatalogAvailabilityRowModel> physical,
        Long locationId,
        Long medicationId,
        MedicationProductUnitConversionSource conversionSource,
        List<Long> excludeIds) {
        Map<String, BigDecimal> physicalByLot = new LinkedHashMap<>();
        if (physical != null) {
            for (InventoryCatalogAvailabilityRowModel row : physical) {
                if (row == null || row.getQuantity() == null) {
                    continue;
                }
                if (StringUtils.isEmpty(row.getLotNumber())) {
                    continue;
                }
                String lot = row.getLotNumber().trim();
                BigDecimal prev = physicalByLot.get(lot);
                if (prev == null) {
                    prev = BigDecimal.ZERO;
                }
                physicalByLot.put(lot, prev.add(row.getQuantity()));
            }
        }
        Map<String, BigDecimal> netByLot = new LinkedHashMap<>();
        for (Map.Entry<String, BigDecimal> entry : physicalByLot.entrySet()) {
            String lot = entry.getKey();
            BigDecimal physicalSplit = entry.getValue();
            BigDecimal reserve = medicationDispenseQueryService.sumDispenseExeReserveQuantityInSplitUnit(
                locationId, medicationId, conversionSource, excludeIds, lot);
            BigDecimal net = physicalSplit.subtract(reserve);
            if (net.compareTo(BigDecimal.ZERO) < 0) {
                net = BigDecimal.ZERO;
            }
            netByLot.put(lot, net);
        }
        return netByLot;
    }

    /**
     * FEFO 批号键序（仅净可用&gt;0 的批；同批多物理行按首次出现序）。
     *
     * @param physical     已 FEFO 排序的物理行
     * @param netSplitByLot 净可用
     * @return 批号列表
     */
    private List<String> orderedLotKeys(
        List<InventoryCatalogAvailabilityRowModel> physical,
        Map<String, BigDecimal> netSplitByLot) {
        List<String> lots = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (physical != null) {
            for (InventoryCatalogAvailabilityRowModel row : physical) {
                if (row == null || StringUtils.isEmpty(row.getLotNumber())) {
                    continue;
                }
                String lot = row.getLotNumber().trim();
                if (!seen.add(lot)) {
                    continue;
                }
                BigDecimal net = netSplitByLot.get(lot);
                if (net == null || net.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                lots.add(lot);
            }
        }
        return lots;
    }

    /**
     * 为本行需求选批：当前批仍够则保留，否则按 FEFO 取首个够量批。
     *
     * @param currentLot    原批号；可空
     * @param needSplit     本行拆零需求
     * @param fefoLots      FEFO 批序
     * @param netSplitByLot 批 → 剩余净拆零（本方法不改写；调用方扣减）
     * @return 选定批号；无一够量则 null
     */
    private String pickLotForNeed(
        String currentLot,
        BigDecimal needSplit,
        List<String> fefoLots,
        Map<String, BigDecimal> netSplitByLot) {
        // Prefer：原批仍够则不改，减少无谓批号抖动
        if (StringUtils.isNotEmpty(currentLot)) {
            String trimmedCurrent = currentLot.trim();
            BigDecimal currentNet = netSplitByLot.get(trimmedCurrent);
            if (currentNet != null && currentNet.compareTo(needSplit) >= 0) {
                return trimmedCurrent;
            }
        }
        if (fefoLots == null) {
            return null;
        }
        for (String lot : fefoLots) {
            if (lot == null) {
                continue;
            }
            BigDecimal net = netSplitByLot.get(lot);
            if (net == null) {
                continue;
            }
            // 本批净可用盖不住本行整量则试下一批（单行不跨批拆号）
            if (net.compareTo(needSplit) >= 0) {
                return lot;
            }
        }
        return null;
    }
}
