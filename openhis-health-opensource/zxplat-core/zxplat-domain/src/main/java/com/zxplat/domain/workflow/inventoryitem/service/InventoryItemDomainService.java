/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.inventoryitem.service;

import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.enums.PublicationStatus;
import com.zxplat.domain.workflow.inventoryitem.command.AllocateAndDecreaseCommand;
import com.zxplat.domain.workflow.inventoryitem.command.CreateInventoryItemCommand;
import com.zxplat.domain.workflow.inventoryitem.command.DecreaseQuantityCommand;
import com.zxplat.domain.workflow.inventoryitem.command.DeleteInventoryOnZeroQuantityCommand;
import com.zxplat.domain.workflow.inventoryitem.command.ForceUnlockCommand;
import com.zxplat.domain.workflow.inventoryitem.command.IncreaseQuantityCommand;
import com.zxplat.domain.workflow.inventoryitem.command.LockInventoryCommand;
import com.zxplat.domain.workflow.inventoryitem.command.ResumeSupplyCommand;
import com.zxplat.domain.workflow.inventoryitem.command.StopSupplyCommand;
import com.zxplat.domain.workflow.inventoryitem.command.UnlockByBusNoCommand;
import com.zxplat.domain.workflow.inventoryitem.entity.InventoryItem;
import com.zxplat.domain.workflow.inventoryitem.entity.InventoryLock;
import com.zxplat.domain.workflow.inventoryitem.repository.InventoryItemRepository;
import com.zxplat.domain.workflow.inventoryitem.repository.InventoryLockRepository;
import com.zxplat.domain.workflow.inventoryitem.valueobject.BatchAllocationResult;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;

/**
 * 库存项（{@code wkf_inventory_item}）聚合写侧领域服务（DM-WKF-008）。
 *
 * <p>职责：新建库存行、增减数量、FEFO 分配扣减、锁定/解锁与停供恢复。</p>
 * <p>不变量：四元组唯一、锁定中不可动账、FEFO 先过期先出；仅注入本聚合
 * {@link InventoryItemRepository} 与锁子表 {@link InventoryLockRepository}。</p>
 * <p>DOC-CONFLICT：DM-WKF-008 §5 事件白名单标注「未发」，故本服务不发布领域事件。</p>
 */
@Service
@RequiredArgsConstructor
public class InventoryItemDomainService {

    private final InventoryItemRepository inventoryItemRepository;
    private final InventoryLockRepository inventoryLockRepository;

    /**
     * 新建库存项。
     *
     * @param command 领域命令（批次内仅一条明细：物品、五元组定位、数量等）
     * @return 已持久化的库存项
     * @throws BusinessException 批次条数不为 1、同五元组已存在或不变式失败时
     */
    public InventoryItem createInventoryItem(CreateInventoryItemCommand command) {
        List<CreateInventoryItemCommand.CreateInventoryItemItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "一次仅允许新建一条库存项");
        }
        CreateInventoryItemCommand.CreateInventoryItemItemCommand item = items.get(0);

        // 前置校验：同库同品同批同供应商且同货位（无货位则同为 null）已有未删行则禁止重复新建
        if (this.existsNonDeletedInventoryByMatchKey(
            item.getSupplierId(),
            item.getLotNumber(),
            item.getLocationId(),
            item.getLocationStoreId(),
            item.getItemTable(),
            item.getItemId())) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "库存匹配键已存在匹配库存项，禁止重复新建");
        }

        InventoryItem entity = new InventoryItem();
        entity.setItemTable(item.getItemTable());
        entity.setItemId(item.getItemId());
        entity.setName(item.getName());
        entity.setSupplierId(item.getSupplierId());
        entity.setUnitCode(item.getUnitCode());
        entity.setQuantity(item.getQuantity());
        entity.setLotNumber(item.getLotNumber());
        entity.setLocationId(item.getLocationId());
        entity.setLocationStoreId(item.getLocationStoreId());
        entity.setProductionDate(item.getProductionDate());
        entity.setExpirationDate(item.getExpirationDate());
        entity.setCategoryCode(item.getCategoryCode());
        entity.setPyStr(item.getPyStr());
        entity.setWbStr(item.getWbStr());
        entity.assertCreatable();
        entity.initActive();

        return inventoryItemRepository.save(entity);
    }

    /**
     * 库存数量增加。
     *
     * @param command 批次内一条：库存项主键与增加数量（&gt;0）
     * @return 已持久化的库存项
     * @throws BusinessException 参数非法、项不存在、已锁定或不允许增加时
     */
    public InventoryItem increaseQuantity(IncreaseQuantityCommand command) {
        List<IncreaseQuantityCommand.IncreaseQuantityItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "一次仅允许增加一条库存项数量");
        }
        IncreaseQuantityCommand.IncreaseQuantityItemCommand item = items.get(0);
        // 前置校验：库存项主键必填，否则无法定位扣减目标
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "id 不能为空");
        }
        // 前置校验：增加量须为正数，零或负值会破坏库存守恒
        if (item.getIncreaseQty() == null || item.getIncreaseQty().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "increaseQty 必须大于 0");
        }

        InventoryItem entity = this.mustGetActiveRow(item.getId());
        this.assertNotLocked(entity.getId());
        entity.assertIncreaseAllowed();
        entity.increaseQuantity(item.getIncreaseQty());
        return inventoryItemRepository.save(entity);
    }

    /**
     * 批量增加库存项可用量（同一事务内多条目一次落库）。
     *
     * @param command 批量递增命令；每条须含 id 与 increaseQty（&gt;0）
     * @throws BusinessException 参数非法、项不存在、已锁定或不允许增加时
     */
    public void increaseQuantities(IncreaseQuantityCommand command) {
        List<IncreaseQuantityCommand.IncreaseQuantityItemCommand> items = command.resolveItems();
        List<InventoryItem> toSave = new ArrayList<>();
        for (IncreaseQuantityCommand.IncreaseQuantityItemCommand item : items) {
            if (item.getId() == null) {
                throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "id 不能为空");
            }
            if (item.getIncreaseQty() == null || item.getIncreaseQty().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "increaseQty 必须大于 0");
            }
            InventoryItem entity = this.mustGetActiveRow(item.getId());
            this.assertNotLocked(entity.getId());
            entity.assertIncreaseAllowed();
            entity.increaseQuantity(item.getIncreaseQty());
            toSave.add(entity);
        }
        inventoryItemRepository.saveAll(toSave);
    }

    /**
     * 库存数量扣减。
     *
     * @param command 批次内一条：主键、扣减数量（&gt;0）及是否允许负库存
     * @return 已持久化的库存项
     * @throws BusinessException 参数非法、已锁定、可用量不足或不允许扣减时
     */
    public InventoryItem decreaseQuantity(DecreaseQuantityCommand command) {
        List<DecreaseQuantityCommand.DecreaseQuantityItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "一次仅允许扣减一条库存项数量");
        }
        DecreaseQuantityCommand.DecreaseQuantityItemCommand item = items.get(0);
        // 前置校验：库存项主键必填，否则无法定位扣减目标
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "id 不能为空");
        }
        // 前置校验：扣减量须为正数，由聚合根校验可用量
        if (item.getDecreaseQty() == null || item.getDecreaseQty().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "decreaseQty 必须大于 0");
        }

        InventoryItem entity = this.mustGetActiveRow(item.getId());
        this.assertNotLocked(entity.getId());
        entity.assertDecreaseAllowed(item.getDecreaseQty(), item.getAllowNegative());
        entity.decreaseQuantity(item.getDecreaseQty());
        return inventoryItemRepository.save(entity);
    }

    /**
     * 按库存项主键合并扣减量后一次性 {@code saveAll}，满足门诊发药等多行指向同一批次时的批量落库口径。
     *
     * <p>先在内存逐行校验锁定与可用量，再统一持久化；任一主键缺失或合并量非法时整体失败。</p>
     *
     * @param operatorId               操作人标识（与单条扣减命令对齐，供后续审计扩展预留）
     * @param inventoryIdToDecreaseQty 库存项 id → 最小单位扣减总量
     * @throws BusinessException       主键不存在、已锁定、可用量不足或合并量非法时
     */
    public void decreaseQuantitiesMerged(Long operatorId, Map<Long, BigDecimal> inventoryIdToDecreaseQty) {
        if (operatorId == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "operatorId 不能为空");
        }
        if (inventoryIdToDecreaseQty == null || inventoryIdToDecreaseQty.isEmpty()) {
            return;
        }
        List<Long> ids = new ArrayList<>(inventoryIdToDecreaseQty.keySet());
        List<InventoryItem> loaded = inventoryItemRepository.findByIdIn(ids);
        if (loaded.size() != ids.size()) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_NOT_FOUND, "批量扣减涉及的库存项主键不完整或不存在");
        }
        Map<Long, InventoryItem> rowById = new HashMap<>();
        for (InventoryItem row : loaded) {
            if (row.getId() != null) {
                rowById.put(row.getId(), row);
            }
        }
        for (Long inventoryItemId : ids) {
            InventoryItem entity = rowById.get(inventoryItemId);
            if (entity == null) {
                throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_NOT_FOUND, "库存项不存在");
            }
            BigDecimal decreaseQty = inventoryIdToDecreaseQty.get(inventoryItemId);
            if (decreaseQty == null || decreaseQty.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "合并扣减量必须大于 0");
            }
            this.assertNotLocked(entity.getId());
            entity.assertDecreaseAllowed(decreaseQty, Boolean.FALSE);
            entity.decreaseQuantity(decreaseQty);
        }
        inventoryItemRepository.saveAll(loaded);
    }

    /**
     * 按 FEFO 分配并扣减库存（跨批号，或同批号多供应商行拆分）。
     *
     * <p>候选口径：ACTIVE、未软删、quantity&gt;0、未锁定；效期升序→创建时间升序。
     * 发药默认排除过期批；{@code includeExpired=true} 时库房调拨/出库仍可动过期批。
     * {@code supplierId} 非空时只扣该供应商；为空时同批各供应商一起拆分。
     * {@code lotNumber} 非空时仅占用该批号行（同批多供应商拆分扣，与发药门禁「同批合计」对齐）；
     * 禁止再「整笔砸 FEFO 首条」导致有货行扣不到。</p>
     *
     * @param command 批次内一条：物品表、物品 id、库位、需求拆零量、可选批号
     * @return 各账面行分配结果列表
     * @throws BusinessException 无候选、总可用不足或参数非法时
     */
    public List<BatchAllocationResult> allocateAndDecrease(AllocateAndDecreaseCommand command) {
        List<AllocateAndDecreaseCommand.AllocateAndDecreaseItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "一次仅允许发起一组分配扣减请求");
        }
        AllocateAndDecreaseCommand.AllocateAndDecreaseItemCommand item = items.get(0);
        // 前置校验：物品表名必填，FEFO 候选查询依赖表名+物品
        if (item.getItemTable() == null || item.getItemTable().trim().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "itemTable 不能为空");
        }
        // 前置校验：物品主键必填，否则无法匹配库存行
        if (item.getItemId() == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "itemId 不能为空");
        }
        // 前置校验：需求数量须为正，否则分配无业务含义
        if (item.getRequiredQty() == null || item.getRequiredQty().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "requiredQty 必须大于 0");
        }

        LocalDateTime now = LocalDateTime.now();
        boolean includeExpired = Boolean.TRUE.equals(item.getIncludeExpired());
        List<InventoryItem> candidates = this.findAvailableCandidates(
            item.getItemTable(), item.getItemId(), item.getLocationId(), now, item.getSupplierId(), includeExpired);
        // 指定货位时只扣该货位行；未指定则同库可跨货位 FEFO（发药）
        if (item.getLocationStoreId() != null) {
            List<InventoryItem> sameStoreCandidates = new ArrayList<>();
            for (InventoryItem row : candidates) {
                if (row == null) {
                    continue;
                }
                if (this.sameLocationStoreId(row.getLocationStoreId(), item.getLocationStoreId())) {
                    sameStoreCandidates.add(row);
                }
            }
            candidates = sameStoreCandidates;
        }
        // 有批号，或库房单据要求按批号字面（含空白批号）：收窄到同批，供多供应商 FEFO 拆分
        boolean literalLot = Boolean.TRUE.equals(item.getLiteralLot());
        if (literalLot || StringUtils.isNotEmpty(item.getLotNumber())) {
            String lotTrim = "";
            if (item.getLotNumber() != null) {
                lotTrim = item.getLotNumber().trim();
            }
            List<InventoryItem> sameLotCandidates = new ArrayList<>();
            for (InventoryItem row : candidates) {
                if (row == null) {
                    continue;
                }
                String rowLot = row.getLotNumber();
                // 批号字面不一致则不参与本批拆分，避免跨批顶替
                if (rowLot == null || !lotTrim.equals(rowLot.trim())) {
                    continue;
                }
                sameLotCandidates.add(row);
            }
            candidates = sameLotCandidates;
        }
        // 无可用候选行时拒绝分配，避免超卖或空扣减
        if (candidates.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "无可用库存候选");
        }

        BigDecimal total = BigDecimal.ZERO;
        for (InventoryItem row : candidates) {
            // 汇总各候选行正可用量，供整批充足性门禁
            if (row.getQuantity() != null && row.getQuantity().compareTo(BigDecimal.ZERO) > 0) {
                total = total.add(row.getQuantity());
            }
        }
        // 汇总可用量不足时整批拒绝，防止部分满足导致账实不一致
        if (total.compareTo(item.getRequiredQty()) < 0) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "可用库存不足，无法分配");
        }

        BigDecimal remainingNeed = item.getRequiredQty();
        List<BatchAllocationResult> results = new ArrayList<>();
        for (InventoryItem row : candidates) {
            // 需求已满足时提前结束 FEFO 遍历，避免无谓扣减
            if (remainingNeed.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal available = row.getQuantity();
            // 跳过零可用行，继续按效期寻找下一候选
            if (available == null || available.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            BigDecimal allocate;
            // 本行可用量足够时只扣剩余需求，否则扣尽本行后继续下一行
            if (available.compareTo(remainingNeed) >= 0) {
                allocate = remainingNeed;
            } else {
                allocate = available;
            }

            row.decreaseQuantity(allocate);

            BatchAllocationResult r = new BatchAllocationResult();
            r.setInventoryItemId(row.getId());
            r.setLotNumber(row.getLotNumber());
            r.setAllocatedQuantity(allocate);
            r.setRemainingQuantity(row.getQuantity());
            r.setLocationId(row.getLocationId());
            r.setLocationStoreId(row.getLocationStoreId());
            r.setExpirationDate(row.getExpirationDate());
            results.add(r);

            remainingNeed = remainingNeed.subtract(allocate);
        }

        inventoryItemRepository.saveAll(candidates);
        return results;
    }

    /**
     * 库房调拨、出库、退库、退货、领用的源库扣减：与发药共用 FEFO 拆分，但允许已过期批。
     *
     * <p>不按货位收窄（{@code locationStoreId=null}）；已启用货位的库房写操作请用带货位重载。</p>
     *
     * @param operatorId  操作人
     * @param supplierId  供应商；可空
     * @param locationId  源库位
     * @param itemTable   物品表
     * @param itemId      物品主键
     * @param lotNumber   批号
     * @param requiredQty 需求拆零数量
     * @return 各账面行分配结果
     * @throws BusinessException 无候选或可用量不足时
     */
    public List<BatchAllocationResult> allocateWarehouseMovement(Long operatorId, Long supplierId, Long locationId,
        String itemTable, Long itemId, String lotNumber, BigDecimal requiredQty) {
        return this.allocateWarehouseMovement(
            operatorId, supplierId, locationId, null, itemTable, itemId, lotNumber, requiredQty);
    }

    /**
     * 库房写操作源侧扣减（可指定货位）：与发药共用 FEFO，允许已过期批。
     *
     * @param operatorId      操作人
     * @param supplierId      供应商；可空
     * @param locationId      源库房
     * @param locationStoreId 源货位；非空则只扣该货位；空则同库不按货位收窄
     * @param itemTable       物品表
     * @param itemId          物品主键
     * @param lotNumber       批号
     * @param requiredQty     需求拆零数量
     * @return 各账面行分配结果
     */
    public List<BatchAllocationResult> allocateWarehouseMovement(
        Long operatorId,
        Long supplierId,
        Long locationId,
        Long locationStoreId,
        String itemTable,
        Long itemId,
        String lotNumber,
        BigDecimal requiredQty) {
        AllocateAndDecreaseCommand command = new AllocateAndDecreaseCommand();
        command.setOperatorId(operatorId);
        AllocateAndDecreaseCommand.AllocateAndDecreaseItemCommand item =
            new AllocateAndDecreaseCommand.AllocateAndDecreaseItemCommand();
        item.setItemId(itemId);
        item.setLocationId(locationId);
        item.setLocationStoreId(locationStoreId);
        item.setLotNumber(lotNumber);
        item.setRequiredQty(requiredQty);
        item.setSupplierId(supplierId);
        // 库房单据允许调出已过期批，不套发药的效期门禁
        item.setIncludeExpired(Boolean.TRUE);
        // 单据批号按字面扣，空白批号不得扩成跨批
        item.setLiteralLot(Boolean.TRUE);
        String tableName = itemTable;
        if (tableName != null) {
            tableName = tableName.trim();
        }
        item.setItemTable(tableName);
        command.setItem(item);
        return this.allocateAndDecrease(command);
    }

    /**
     * 锁定库存项。
     *
     * @param command 批次内一条：库存项主键与业务单号 busNo
     * @return 已持久化的锁记录
     * @throws BusinessException 已锁定、参数非法或项不存在时
     */
    public InventoryLock lockInventory(LockInventoryCommand command) {
        List<LockInventoryCommand.LockInventoryItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "一次仅允许锁定一个库存项");
        }
        LockInventoryCommand.LockInventoryItemCommand item = items.get(0);
        // 前置校验：锁定目标库存项主键不能为空
        if (item.getInventoryId() == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "inventoryId 不能为空");
        }
        // 前置校验：业务单号不能为空，否则无法关联锁定记录
        if (item.getBusNo() == null || item.getBusNo().trim().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "busNo 不能为空");
        }

        this.mustGetActiveRow(item.getInventoryId());
        // 同一库存项不可重复加锁，防止并发发药/盘点冲突
        if (inventoryLockRepository.findByInventoryIdAndLockFlagTrue(item.getInventoryId()).isPresent()) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "库存项已锁定");
        }

        List<InventoryLock> existing = inventoryLockRepository.findByBusNoOrderByOrderFlagAsc(item.getBusNo().trim());
        int orderFlag = existing.size();

        InventoryLock lock = new InventoryLock();
        lock.setInventoryId(item.getInventoryId());
        lock.setBusNo(item.getBusNo().trim());
        lock.setOrderFlag(orderFlag);
        lock.assertLockable();
        lock.lockOn();

        return inventoryLockRepository.save(lock);
    }

    /**
     * 按业务单号解锁所有关联锁记录。
     *
     * @param command 批次内一条：busNo；无锁定行时幂等返回
     * @throws BusinessException 单号为空或批次条数非法时
     */
    public void unlockByBusNo(UnlockByBusNoCommand command) {
        List<UnlockByBusNoCommand.UnlockByBusNoItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "一次仅允许按一个单号解锁");
        }
        UnlockByBusNoCommand.UnlockByBusNoItemCommand item = items.get(0);
        // 前置校验：业务单号不能为空，否则无法关联锁定记录
        if (item.getBusNo() == null || item.getBusNo().trim().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "busNo 不能为空");
        }

        List<InventoryLock> locks = inventoryLockRepository.findByBusNoAndLockFlagTrueOrderByOrderFlagAsc(item.getBusNo().trim());
        // 无锁定记录时幂等返回，供撤单/作废路径安全重试
        if (locks.isEmpty()) {
            return;
        }

        for (InventoryLock lock : locks) {
            lock.lockToUnlocked();
        }
        inventoryLockRepository.saveAll(locks);
    }

    /**
     * 强制解锁指定锁记录。
     *
     * @param command 批次内一条：锁记录主键 lockId
     * @throws BusinessException 锁不存在或不允许强制解锁时
     */
    public void forceUnlock(ForceUnlockCommand command) {
        List<ForceUnlockCommand.ForceUnlockItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "一次仅允许强制解锁一条记录");
        }
        ForceUnlockCommand.ForceUnlockItemCommand item = items.get(0);
        // 前置校验：强制解锁须指定锁记录主键
        if (item.getLockId() == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "lockId 不能为空");
        }

        InventoryLock lock = inventoryLockRepository.findById(item.getLockId()).orElseThrow(
            () -> new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_NOT_FOUND, "锁记录不存在"));
        lock.assertForceUnlockable();
        lock.lockToForceUnlocked();
        inventoryLockRepository.save(lock);
    }

    /**
     * 停供库存项（active → retired），支持批量，同一调用内先聚合内存态再一次性落库。
     *
     * @param command 命令；{@link StopSupplyCommand#getOperatorId()} 必填；{@code items} 每条须含主键
     * @return 已持久化集合；入参非法或任一行业务断言失败时抛出
     * @throws BusinessException 参数非法、项不存在或状态不允许停供时
     */
    public List<InventoryItem> stopSupply(StopSupplyCommand command) {
        if (command.getOperatorId() == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "操作人不能为空");
        }
        List<StopSupplyCommand.StopSupplyItemCommand> items = command.resolveItems();
        List<InventoryItem> toSave = new ArrayList<>();
        for (StopSupplyCommand.StopSupplyItemCommand item : items) {
            if (item.getId() == null) {
                throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "id 不能为空");
            }
            InventoryItem entity = this.mustGetActiveRow(item.getId());
            entity.stopSupply();
            toSave.add(entity);
        }
        return inventoryItemRepository.saveAll(toSave);
    }

    /**
     * 恢复供应（retired → active），支持批量，同一调用内先聚合内存态再一次性落库。
     *
     * @param command 命令；{@link ResumeSupplyCommand#getOperatorId()} 必填；{@code items} 每条须含主键
     * @return 已持久化集合
     * @throws BusinessException 参数非法、项不存在或状态不允许恢复时
     */
    public List<InventoryItem> resumeSupply(ResumeSupplyCommand command) {
        if (command.getOperatorId() == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "操作人不能为空");
        }
        List<ResumeSupplyCommand.ResumeSupplyItemCommand> items = command.resolveItems();
        List<InventoryItem> toSave = new ArrayList<>();
        for (ResumeSupplyCommand.ResumeSupplyItemCommand item : items) {
            if (item.getId() == null) {
                throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "id 不能为空");
            }
            InventoryItem entity = this.mustGetActiveRow(item.getId());
            entity.resumeSupply();
            toSave.add(entity);
        }
        return inventoryItemRepository.saveAll(toSave);
    }

    /**
     * 零库存逻辑删除。
     *
     * @param command 批次内一条：主键及应用侧确认的「无在途发放」等门控标志
     * @return 已持久化的库存项
     * @throws BusinessException 数量非零、存在未结发放或参数非法时
     */
    public InventoryItem deleteInventoryOnZeroQuantity(DeleteInventoryOnZeroQuantityCommand command) {
        List<DeleteInventoryOnZeroQuantityCommand.DeleteInventoryOnZeroQuantityItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "一次仅允许清零删除一条库存项");
        }
        DeleteInventoryOnZeroQuantityCommand.DeleteInventoryOnZeroQuantityItemCommand item = items.get(0);
        // 前置校验：库存项主键必填，否则无法定位扣减目标
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "id 不能为空");
        }

        InventoryItem entity = this.mustGetActiveRow(item.getId());
        entity.assertZeroAndNoPending(item.getApplicationConfirmedNoPendingDelivery());
        entity.logicalDelete();
        return inventoryItemRepository.save(entity);
    }

    /**
     * 按主键加载库存项，不存在则抛出业务异常。
     *
     * @param id 库存项主键
     * @return 库存项实体
     * @throws BusinessException 库存项不存在时
     */
    private InventoryItem mustGetActiveRow(Long id) {
        return inventoryItemRepository.findById(id).orElseThrow(
            () -> new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_NOT_FOUND, "库存项不存在"));
    }

    /**
     * 若库存项存在有效锁定记录则抛出业务异常。
     *
     * @param inventoryId 库存项主键
     * @throws BusinessException 库存项已锁定时
     */
    private void assertNotLocked(Long inventoryId) {
        if (inventoryLockRepository.findByInventoryIdAndLockFlagTrue(inventoryId).isPresent()) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "库存项已锁定");
        }
    }

    /**
     * 查询可用于 FEFO 分配的候选行：启用态、数量&gt;0、未过期、可选库位相等，并排除仍处锁定中的行；按效期、创建时间升序。
     *
     * <p>BR-INV-001：FEFO（先过期先出）策略的候选行查询逻辑。</p>
     * <ul>
     *   <li>筛选条件：启用态、数量>0、未过期、指定库位（可选）</li>
     *   <li>排序规则：按效期升序，效期相同按创建时间升序</li>
     *   <li>锁定排除：查询锁定表排除已被锁定的库存项</li>
     * </ul>
     *
     * @param itemTable      物品表名
     * @param itemId         物品ID
     * @param locationId     库位ID（可为 null）
     * @param now            当前时间
     * @param supplierId     供应商；空则不按供应商收窄（同批多供应商一起参与 FEFO）
     * @param includeExpired 为 true 时保留已过期行（库房调拨/出库）；false 时排除（发药）
     * @return 符合条件的候选库存项列表（已排除锁定项）
     */
    private List<InventoryItem> findAvailableCandidates(String itemTable, Long itemId, Long locationId,
        LocalDateTime now, Long supplierId, boolean includeExpired) {
        // Pre：构建查询条件。
        Specification<InventoryItem> specification = (root, cq, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            predicates.add(cb.equal(root.get(FieldNameConstants.ITEM_TABLE), itemTable));
            predicates.add(cb.equal(root.get(FieldNameConstants.ITEM_ID), itemId));
            // 供应态须与读侧一致：持久化码 ACTIVE（禁止误用展示序数字 2）
            predicates.add(
                cb.equal(root.get(FieldNameConstants.INVENTORY_STATUS_ENUM), PublicationStatus.ACTIVE.getCode()));
            predicates.add(cb.greaterThan(root.get(FieldNameConstants.QUANTITY), BigDecimal.ZERO));
            // 指定库位时收窄候选范围，仅匹配该库位库存
            if (locationId != null) {
                predicates.add(cb.equal(root.get(FieldNameConstants.LOCATION_ID), locationId));
            }
            // 单据已指定供应商时只扣该供应商账面；未指定则同批各供应商一起按 FEFO 出
            if (supplierId != null) {
                predicates.add(cb.equal(root.get(FieldNameConstants.SUPPLIER_ID), supplierId));
            }
            // 发药排除过期批；库房调拨/出库仍允许动已过期批
            if (!includeExpired) {
                jakarta.persistence.criteria.Predicate notExpired = cb.or(
                    cb.isNull(root.get(FieldNameConstants.EXPIRATION_DATE)),
                    cb.greaterThan(root.get(FieldNameConstants.EXPIRATION_DATE), now)
                );
                predicates.add(notExpired);
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        Sort sort = Sort.by(Sort.Order.asc(FieldNameConstants.EXPIRATION_DATE), Sort.Order.asc(FieldNameConstants.CREATED_AT));
        List<InventoryItem> rows = inventoryItemRepository.findAll(specification, sort);

        // Pre：收集所有候选行 ID 用于查询锁定状态。
        List<Long> ids = new ArrayList<>();
        for (InventoryItem row : rows) {
            if (row.getId() != null) {
                ids.add(row.getId());
            }
        }
        // 候选行为空时直接返回，避免无谓查询锁定表
        if (ids.isEmpty()) {
            return rows;
        }

        // Pre：查询所有锁定记录。
        List<InventoryLock> locks = inventoryLockRepository.findByInventoryIdInAndLockFlagTrue(ids);
        Set<Long> lockedIds = new HashSet<>();
        for (InventoryLock lock : locks) {
            if (lock.getInventoryId() != null) {
                lockedIds.add(lock.getInventoryId());
            }
        }

        // 无锁定项时全部候选可用，跳过过滤步骤
        if (lockedIds.isEmpty()) {
            return rows;
        }

        // Asm：过滤掉已锁定的候选行。
        List<InventoryItem> unlocked = new ArrayList<>();
        for (InventoryItem row : rows) {
            // 主键缺失的候选行跳过，不参与分配结果
            if (row.getId() == null) {
                continue;
            }
            // 未锁定候选加入 FEFO 结果，已锁定行排除在外
            if (!lockedIds.contains(row.getId())) {
                unlocked.add(row);
            }
        }
        return unlocked;
    }

    /**
     * 将指定库房下尚未分货位的库存行一次性归入目标货位。
     *
     * <p><strong>仅运维或显式数据迁移调用</strong>；建货位、启用货位等主数据路径<strong>不得</strong>调用本方法。
     * 日常须通过入库、调拨等业务把数量落到具体货位（DD-库存货位 §5.2/§5.3）。</p>
     *
     * @param locationId      库房主键
     * @param locationStoreId 目标货位主键（非空）
     * @return 更新行数
     */
    public int assignLocationStoreToUnassignedRows(Long locationId, Long locationStoreId) {
        // 前置校验：两端主键必填，避免把全库库存误归并
        if (locationId == null || locationStoreId == null) {
            throw new BusinessException(ErrorCodeConstants.INVENTORY_ITEM_INVALID_ARGUMENT, "归并货位缺少库房或货位主键");
        }
        List<InventoryItem> rows = inventoryItemRepository.findByLocationIdAndIsDeletedFalse(locationId);
        if (rows == null || rows.isEmpty()) {
            return 0;
        }
        List<InventoryItem> toSave = new ArrayList<>();
        for (InventoryItem row : rows) {
            if (row == null) {
                continue;
            }
            // 仅迁移尚未分货位的行；已有货位的不动
            if (row.getLocationStoreId() != null) {
                continue;
            }
            row.setLocationStoreId(locationStoreId);
            toSave.add(row);
        }
        if (toSave.isEmpty()) {
            return 0;
        }
        inventoryItemRepository.saveAll(toSave);
        return toSave.size();
    }

    /**
     * 新建前：同匹配键是否已有未逻辑删除的占用行（与读侧 {@code findFirstIdByInventoryMatchKey} 口径一致）。
     *
     * @param supplierId       供应商；空则无法判定占用，视为不存在（由实体 assertCreatable 拦供应商必填）
     * @param lotNumber        批号
     * @param locationId       库房
     * @param locationStoreId  货位；null 表示无货位行
     * @param itemTable        物品表
     * @param itemId           物品主键
     * @return 已存在未删占用行时为 true
     */
    private boolean existsNonDeletedInventoryByMatchKey(
        Long supplierId,
        String lotNumber,
        Long locationId,
        Long locationStoreId,
        String itemTable,
        Long itemId) {
        if (supplierId == null || locationId == null || itemId == null || StringUtils.isEmpty(itemTable)) {
            return false;
        }
        String lot;
        if (lotNumber == null) {
            // 无批号与空串批号在仓储批号列中等价。
            lot = "";
        } else {
            lot = lotNumber;
        }
        List<InventoryItem> rows =
            inventoryItemRepository.findBySupplierIdAndLotNumberAndLocationIdAndItemTableAndItemIdOrderByIdAsc(
                supplierId, lot, locationId, itemTable.trim(), itemId);
        for (InventoryItem row : rows) {
            if (row == null || Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            // 货位维度：两端同为 null 或同 id 才视为同一匹配键占用
            if (this.sameLocationStoreId(row.getLocationStoreId(), locationStoreId)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 比较两行货位主键是否同属一个匹配键维度（均 null 或数值相等）。
     *
     * @param left  行上货位
     * @param right 命令货位
     * @return 相同则为 true
     */
    private boolean sameLocationStoreId(Long left, Long right) {
        if (left == null && right == null) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }
        return left.equals(right);
    }
}
