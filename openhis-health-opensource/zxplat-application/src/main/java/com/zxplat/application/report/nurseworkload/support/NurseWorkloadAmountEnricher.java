/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.nurseworkload.support;

import com.zxplat.application.report.nurseworkload.dto.NurseConsumableDetailRowDto;
import com.zxplat.application.report.nurseworkload.dto.NurseExecutionDetailRowDto;
import com.zxplat.application.shared.chargediscount.ChargeItemDiscountDisplaySupport;
import com.zxplat.application.shared.pricing.ChargeItemPackageUnitRatioSupport;
import com.zxplat.application.shared.pricing.HistoricalChargeItemPurchasePriceSupport;
import com.zxplat.application.shared.product.ChargeItemProductLookupHelper;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 护士/医技工作量报表金额 enrich（**BR-RPT-NWL-021**；**DD-报表中心-进售价口径**）。
 *
 * <p><strong>金额主表 = {@link ChargeItem}</strong>：父行 {@code total_price}；跳过划价冲销负向；同趟收费主键只计一次。
 * 执行工作量（护士/医技）认 <strong>SETTLED ∪ PENDING_SETTLEMENT</strong>（住院执行后待结须计入；
 * 不同于医生工作量开立结算仅 SETTLED）。挂接优先 {@code procedure_id}；未挂执行的账单经申请
 * {@code service_id}（= Procedure.requestId）桥接且<strong>全局只认领一次</strong>。
 * 耗材对齐 AS-RPT-005（仅发放锚，禁请求级回挂）。</p>
 */
@Component
@RequiredArgsConstructor
public class NurseWorkloadAmountEnricher {

    private final ChargeItemQueryService chargeItemQueryService;

    /** 历史批号进价解析。 */
    private final HistoricalChargeItemPurchasePriceSupport historicalChargeItemPurchasePriceSupport;

    /** 包装换算比（行进价合计 BR-MON-PKG-001）。 */
    private final ChargeItemPackageUnitRatioSupport chargeItemPackageUnitRatioSupport;

    /** 收费行优惠差额。 */
    private final ChargeItemDiscountDisplaySupport chargeItemDiscountDisplaySupport;

    /** 产品展示批量加载（packageUnitRatio）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;

    /**
     * 回填诊疗执行明细行售价；进价保持 null（诊疗无进价）。
     *
     * @param rows            待 enrich 明细行
     * @param requestingOrgId 开立科室；非空时仅匹配该 requesting_org_id
     */
    public void enrichExecutionDetailAmounts(
        List<NurseExecutionDetailRowDto> rows,
        Long requestingOrgId) {
        this.enrichExecutionDetailAmounts(rows, requestingOrgId, false, new HashSet<>());
    }

    /**
     * 回填诊疗执行明细金额。
     *
     * @param rows            待 enrich 明细行
     * @param requestingOrgId 开立科室；非空时仅匹配该 requesting_org_id
     * @param saleOnly        {@code true} 时只写售价（护士站总览），跳过优惠/实收以减负
     */
    public void enrichExecutionDetailAmounts(
        List<NurseExecutionDetailRowDto> rows,
        Long requestingOrgId,
        boolean saleOnly) {
        this.enrichExecutionDetailAmounts(rows, requestingOrgId, saleOnly, new HashSet<>());
    }

    /**
     * 回填诊疗执行明细金额（可跨分块共用认领集，页脚防重复计费）。
     *
     * @param rows                 待 enrich 明细行
     * @param requestingOrgId      开立科室；非空时仅匹配该 requesting_org_id
     * @param saleOnly             {@code true} 时只写售价
     * @param claimedChargeItemIds 全局已计收费主键（就地写入；分块汇总须传同一实例）
     */
    public void enrichExecutionDetailAmounts(
        List<NurseExecutionDetailRowDto> rows,
        Long requestingOrgId,
        boolean saleOnly,
        Set<Long> claimedChargeItemIds) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> claimed = claimedChargeItemIds;
        if (claimed == null) {
            claimed = new HashSet<>();
        }
        // Pre：账单主表——procedure_id + 申请 reqId 双装，再按医生工作量净口径过滤
        List<ChargeItem> chargeItems = this.loadChargeItemsForExecutionRows(rows);
        Map<Long, List<ChargeItem>> byProcedureId = this.indexChargeItemsByProcedureId(chargeItems);
        Map<Long, List<ChargeItem>> byServiceRequestId = this.indexChargeItemsByServiceTable(
            chargeItems, TableNameConstants.WKF_SERVICE_REQUEST);
        Map<Long, List<ChargeItem>> byMedicationRequestId = this.indexChargeItemsByServiceTable(
            chargeItems, TableNameConstants.MED_MEDICATION_REQUEST);
        for (NurseExecutionDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            List<ChargeItem> matched = this.listMatchedExecutionChargeItems(
                row,
                byProcedureId,
                byServiceRequestId,
                byMedicationRequestId,
                requestingOrgId,
                claimed);
            row.setSaleAmount(MonetaryAmountSupport.scaleCalc(this.sumChargeItemSaleAmount(matched)));
            // 总览站卡不展示优惠/实收 → 跳过
            if (saleOnly) {
                continue;
            }
            row.setDiscountAmount(MonetaryAmountSupport.scaleCalc(this.sumChargeItemDiscountAmount(matched)));
            row.setActualReceivedAmount(MonetaryAmountSupport.scaleCalc(
                this.chargeItemDiscountDisplaySupport.sumSignedReceivables(matched)));
        }
    }

    /**
     * 回填耗材使用明细行售价与进价。
     *
     * @param rows                    待 enrich 明细行
     * @param deviceReqIdByDispenseId 发放 id → 耗材请求 id（保留入参兼容；金额<strong>不</strong>再按请求回挂）
     * @param requestingOrgId         开立科室；非空时仅匹配该 requesting_org_id
     */
    public void enrichConsumableDetailAmounts(
        List<NurseConsumableDetailRowDto> rows,
        Map<Long, Long> deviceReqIdByDispenseId,
        Long requestingOrgId) {
        this.enrichConsumableDetailAmounts(rows, deviceReqIdByDispenseId, requestingOrgId, false, new HashSet<>());
    }

    /**
     * 回填耗材使用明细金额。
     *
     * @param rows                    待 enrich 明细行
     * @param deviceReqIdByDispenseId 发放 → 请求（金额不按请求回挂）
     * @param requestingOrgId         开立科室；非空时仅匹配该 requesting_org_id
     * @param saleAndPurchaseOnly     {@code true} 时只写售价+进价（总览），跳过优惠/实收
     */
    public void enrichConsumableDetailAmounts(
        List<NurseConsumableDetailRowDto> rows,
        Map<Long, Long> deviceReqIdByDispenseId,
        Long requestingOrgId,
        boolean saleAndPurchaseOnly) {
        this.enrichConsumableDetailAmounts(
            rows, deviceReqIdByDispenseId, requestingOrgId, saleAndPurchaseOnly, new HashSet<>());
    }

    /**
     * 回填耗材使用明细金额（可跨分块共用认领集）。
     *
     * @param rows                    待 enrich 明细行
     * @param deviceReqIdByDispenseId 发放 → 请求（金额不按请求回挂；保留签名兼容调用方）
     * @param requestingOrgId         开立科室
     * @param saleAndPurchaseOnly     只写售价+进价
     * @param claimedChargeItemIds    全局已计收费主键（分块汇总须传同一实例）
     */
    public void enrichConsumableDetailAmounts(
        List<NurseConsumableDetailRowDto> rows,
        Map<Long, Long> deviceReqIdByDispenseId,
        Long requestingOrgId,
        boolean saleAndPurchaseOnly,
        Set<Long> claimedChargeItemIds) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> claimed = claimedChargeItemIds;
        if (claimed == null) {
            claimed = new HashSet<>();
        }
        // Pre：deviceReqIdByDispenseId 仅保留签名兼容；加载/匹配禁止请求级回挂（对齐 AS-RPT-005）
        List<ChargeItem> chargeItems = this.loadChargeItemsForConsumableRows(rows);
        Map<Long, BigDecimal> purchaseByChargeItemId = this.computePurchaseByChargeItemId(chargeItems);
        // Pre：仅发放锚索引（禁 device_request 整单）
        Map<Long, List<ChargeItem>> byDispenseAsServiceId =
            this.indexChargeItemsByServiceTable(chargeItems, TableNameConstants.WKF_DEVICE_DISPENSE);
        Map<Long, List<ChargeItem>> byDispenseIdColumn = this.indexChargeItemsByDispenseId(chargeItems);
        for (NurseConsumableDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            List<ChargeItem> matched = this.listMatchedConsumableChargeItemsIndexed(
                row,
                byDispenseAsServiceId,
                byDispenseIdColumn,
                requestingOrgId,
                claimed);
            row.setSaleAmount(MonetaryAmountSupport.scaleCalc(this.sumChargeItemSaleAmount(matched)));
            BigDecimal purchaseTotal = this.sumChargeItemPurchaseAmount(matched, purchaseByChargeItemId);
            if (purchaseTotal != null) {
                row.setPurchaseAmount(MonetaryAmountSupport.scaleCalc(purchaseTotal));
            }
            // 总览只要售价/进价
            if (saleAndPurchaseOnly) {
                continue;
            }
            row.setDiscountAmount(MonetaryAmountSupport.scaleCalc(this.sumChargeItemDiscountAmount(matched)));
            row.setActualReceivedAmount(MonetaryAmountSupport.scaleCalc(
                this.chargeItemDiscountDisplaySupport.sumSignedReceivables(matched)));
        }
    }

    /**
     * 明细金额列表代数和并落结算刻度（页脚）。
     *
     * @param amounts 行金额；可含 null
     * @return 结算 2 位合计
     */
    public BigDecimal sumDetailAmounts(List<BigDecimal> amounts) {
        BigDecimal total = BigDecimal.ZERO;
        if (amounts == null || amounts.isEmpty()) {
            return MonetaryAmountSupport.scaleSettle(total);
        }
        for (BigDecimal amount : amounts) {
            total = total.add(MonetaryAmountSupport.nullToZero(amount));
        }
        return MonetaryAmountSupport.scaleSettle(total);
    }

    /**
     * 按执行主键 + 申请 reqId 批量加载 ChargeItem，再收成工作量可计费行（已结∪待结父行）。
     *
     * <p>账单未挂 {@code procedure_id} 时仍挂申请 {@code service_id}；执行侧 Procedure.requestId
     * 同值，故可桥接——金额仍按收费主键全局只计一次。</p>
     *
     * @param rows 诊疗/药品执行明细行
     * @return 去重后的收费明细列表
     */
    private List<ChargeItem> loadChargeItemsForExecutionRows(List<NurseExecutionDetailRowDto> rows) {
        LinkedHashSet<Long> procedureIds = new LinkedHashSet<>();
        LinkedHashSet<Long> requestIds = new LinkedHashSet<>();
        for (NurseExecutionDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            if (row.getProcedureId() != null) {
                procedureIds.add(row.getProcedureId());
            }
            if (row.getServiceRequestId() != null) {
                requestIds.add(row.getServiceRequestId());
            }
        }
        Map<Long, ChargeItem> chargeItemById = new HashMap<>();
        if (!procedureIds.isEmpty()) {
            this.mergeChargeItems(
                chargeItemById, this.chargeItemQueryService.listChargeItemsByProcedureIds(procedureIds));
        }
        if (!requestIds.isEmpty()) {
            ChargeItemQueryCommand serviceCmd = new ChargeItemQueryCommand();
            serviceCmd.setServiceIds(requestIds);
            serviceCmd.setExcludeSupersededSettledLines(true);
            this.mergeChargeItems(
                chargeItemById, this.chargeItemQueryService.listChargeItemsByServiceIds(serviceCmd));
        }
        if (chargeItemById.isEmpty()) {
            return List.of();
        }
        List<ChargeItem> withoutSuperseded =
            this.chargeItemQueryService.filterOutSupersededSettledLinesGroupedByEncounter(
                new ArrayList<>(chargeItemById.values()));
        return this.keepWorkloadBillableSaleLines(withoutSuperseded);
    }

    /**
     * 按发放锚点加载 ChargeItem（对齐 AS-RPT-005；禁止请求级兼容拉账）。
     *
     * @param rows 耗材使用明细行
     * @return 去重并收成可计费行后的收费明细
     */
    private List<ChargeItem> loadChargeItemsForConsumableRows(List<NurseConsumableDetailRowDto> rows) {
        LinkedHashSet<Long> dispenseIds = new LinkedHashSet<>();
        for (NurseConsumableDetailRowDto row : rows) {
            if (row != null && row.getDispenseId() != null) {
                dispenseIds.add(row.getDispenseId());
            }
        }
        if (dispenseIds.isEmpty()) {
            return List.of();
        }
        Map<Long, ChargeItem> chargeItemById = new HashMap<>();
        // Pre：dispense_table 锚点（与 ConsumableUsageReportAmountEnricher#loadChargeItems 同 API）
        this.mergeChargeItems(
            chargeItemById,
            this.chargeItemQueryService.listChargeItemsForDeviceDispensePricingByDispenseIds(
                dispenseIds, true));
        // Pre：service 表锚定发放主键
        ChargeItemQueryCommand dispenseAsServiceCmd = new ChargeItemQueryCommand();
        dispenseAsServiceCmd.setServiceIds(dispenseIds);
        dispenseAsServiceCmd.setExcludeSupersededSettledLines(true);
        this.mergeChargeItems(
            chargeItemById,
            this.chargeItemQueryService.listChargeItemsByServiceIds(dispenseAsServiceCmd));
        List<ChargeItem> withoutSuperseded =
            this.chargeItemQueryService.filterOutSupersededSettledLinesGroupedByEncounter(
                new ArrayList<>(chargeItemById.values()));
        // Asm：执行工作量售价收口为已结∪待结父行（加载 API 可含宽状态）
        return this.keepWorkloadBillableSaleLines(withoutSuperseded);
    }

    /**
     * 收成护士/医技执行工作量可计费售价行。
     *
     * @param chargeItems 候选
     * @return 仅 SETTLED/PENDING_SETTLEMENT 父行、非冲销、未软删
     */
    private List<ChargeItem> keepWorkloadBillableSaleLines(List<ChargeItem> chargeItems) {
        List<ChargeItem> kept = new ArrayList<>();
        if (chargeItems == null || chargeItems.isEmpty()) {
            return kept;
        }
        for (ChargeItem chargeItem : chargeItems) {
            if (this.isWorkloadBillableSaleLine(chargeItem)) {
                kept.add(chargeItem);
            }
        }
        return kept;
    }

    /**
     * 是否计入护士/医技执行工作量售价。
     *
     * <p>父行 + 非冲销；状态认已结与待结（住院医技/护士执行后常见 PENDING_SETTLEMENT）。
     * 禁止草稿/计划/退费态入售价。</p>
     *
     * @param chargeItem 收费明细
     * @return 可计入售价为 true
     */
    private boolean isWorkloadBillableSaleLine(ChargeItem chargeItem) {
        if (chargeItem == null || chargeItem.getId() == null) {
            return false;
        }
        if (Boolean.TRUE.equals(chargeItem.getIsDeleted())) {
            return false;
        }
        // 院内合计只计父行
        if (chargeItem.getParentId() != null) {
            return false;
        }
        String status = chargeItem.getStatusEnum();
        boolean settled = ChargeItemStatus.SETTLED.getCode().equals(status);
        boolean pendingSettlement = ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(status);
        // 执行工作量：已结 ∪ 待结（禁仅 SETTLED 把住院处置售价滤成 0）
        if (!settled && !pendingSettlement) {
            return false;
        }
        // 划价冲销负向不参与（与 AS-RPT-005 同门禁）
        if (chargeItem.isPricingOffsetLine()) {
            return false;
        }
        return true;
    }

    /**
     * 批量计算 chargeItem 行进价合计（包装锚；无进价则无键）。
     *
     * @param chargeItems 候选收费明细
     * @return chargeItemId → 行进价
     */
    private Map<Long, BigDecimal> computePurchaseByChargeItemId(List<ChargeItem> chargeItems) {
        Map<Long, BigDecimal> purchaseByChargeItemId = new HashMap<>();
        if (chargeItems == null || chargeItems.isEmpty()) {
            return purchaseByChargeItemId;
        }
        Map<Long, BigDecimal> purchaseUnitByChargeItemId =
            this.historicalChargeItemPurchasePriceSupport.computePurchaseUnitPriceByChargeItemId(chargeItems);
        LinkedHashSet<ProductDefinitionBatchLookup> lookups = new LinkedHashSet<>();
        for (ChargeItem chargeItem : chargeItems) {
            ProductDefinitionBatchLookup lookup =
                ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
            if (lookup != null) {
                lookups.add(lookup);
            }
        }
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey =
            this.productDefinitionDisplayTerminologyAssembler.loadAsMap(new ArrayList<>(lookups));
        Map<Long, BigDecimal> packageUnitRatioByChargeItemId =
            this.chargeItemPackageUnitRatioSupport.mapPackageUnitRatioByChargeItemId(
                chargeItems, productByCompositeKey);
        return this.historicalChargeItemPurchasePriceSupport.computePurchaseAmountFromUnitPrices(
            chargeItems,
            purchaseUnitByChargeItemId,
            packageUnitRatioByChargeItemId,
            productByCompositeKey);
    }

    /**
     * 将收费明细合并到 id → 实体 Map（跳过已软删或无 id 行）。
     *
     * @param chargeItemById 目标 Map
     * @param chargeItems    待合并列表
     */
    private void mergeChargeItems(Map<Long, ChargeItem> chargeItemById, List<ChargeItem> chargeItems) {
        if (chargeItems == null) {
            return;
        }
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getId() == null || Boolean.TRUE.equals(chargeItem.getIsDeleted())) {
                continue;
            }
            chargeItemById.put(chargeItem.getId(), chargeItem);
        }
    }

    /**
     * 按 {@code procedure_id} 索引收费行。
     *
     * @param chargeItems 候选收费明细
     * @return procedureId → 收费行列表
     */
    private Map<Long, List<ChargeItem>> indexChargeItemsByProcedureId(List<ChargeItem> chargeItems) {
        Map<Long, List<ChargeItem>> index = new HashMap<>();
        if (chargeItems == null || chargeItems.isEmpty()) {
            return index;
        }
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getProcedureId() == null) {
                continue;
            }
            this.appendChargeItemToIndex(index, chargeItem.getProcedureId(), chargeItem);
        }
        return index;
    }

    /**
     * 按 {@code service_table + service_id} 索引收费行。
     *
     * @param chargeItems 候选
     * @param serviceTable 服务表名
     * @return serviceId → 收费行
     */
    private Map<Long, List<ChargeItem>> indexChargeItemsByServiceTable(
        List<ChargeItem> chargeItems,
        String serviceTable) {
        Map<Long, List<ChargeItem>> index = new HashMap<>();
        if (chargeItems == null || chargeItems.isEmpty() || serviceTable == null) {
            return index;
        }
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getServiceId() == null) {
                continue;
            }
            if (!serviceTable.equals(chargeItem.getServiceTable())) {
                continue;
            }
            this.appendChargeItemToIndex(index, chargeItem.getServiceId(), chargeItem);
        }
        return index;
    }

    /**
     * 按 {@code dispense_id} 列索引收费行。
     *
     * @param chargeItems 候选
     * @return dispenseId → 收费行
     */
    private Map<Long, List<ChargeItem>> indexChargeItemsByDispenseId(List<ChargeItem> chargeItems) {
        Map<Long, List<ChargeItem>> index = new HashMap<>();
        if (chargeItems == null || chargeItems.isEmpty()) {
            return index;
        }
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getDispenseId() == null) {
                continue;
            }
            this.appendChargeItemToIndex(index, chargeItem.getDispenseId(), chargeItem);
        }
        return index;
    }

    /**
     * 向索引追加一行。
     *
     * @param index      索引
     * @param key        锚点主键
     * @param chargeItem 收费行
     */
    private void appendChargeItemToIndex(
        Map<Long, List<ChargeItem>> index,
        Long key,
        ChargeItem chargeItem) {
        List<ChargeItem> bucket = index.get(key);
        if (bucket == null) {
            bucket = new ArrayList<>();
            index.put(key, bucket);
        }
        bucket.add(chargeItem);
    }

    /**
     * 列出本执行可计费 ChargeItem：优先 {@code procedure_id}；未挂执行的账单经申请 reqId 桥接且全局只认一次。
     *
     * @param row                    执行明细行
     * @param byProcedureId          procedureId 索引
     * @param byServiceRequestId     SR 申请索引
     * @param byMedicationRequestId  药品申请索引
     * @param requestingOrgId        开立科室；非空时过滤
     * @param claimedChargeItemIds   全局认领集
     * @return 匹配收费明细
     */
    private List<ChargeItem> listMatchedExecutionChargeItems(
        NurseExecutionDetailRowDto row,
        Map<Long, List<ChargeItem>> byProcedureId,
        Map<Long, List<ChargeItem>> byServiceRequestId,
        Map<Long, List<ChargeItem>> byMedicationRequestId,
        Long requestingOrgId,
        Set<Long> claimedChargeItemIds) {
        Set<Long> usedChargeItemIds = new HashSet<>();
        List<ChargeItem> matched = new ArrayList<>();
        if (row.getProcedureId() != null) {
            this.collectIndexedChargeItems(
                matched,
                usedChargeItemIds,
                claimedChargeItemIds,
                byProcedureId.get(row.getProcedureId()),
                requestingOrgId);
        }
        if (row.getServiceRequestId() != null) {
            // Pre：仅认领尚未挂任何 procedure 的申请账单（已挂其它执行的只能走 procedure_id）
            this.collectUnattachedRequestChargeItems(
                matched,
                usedChargeItemIds,
                claimedChargeItemIds,
                byServiceRequestId.get(row.getServiceRequestId()),
                requestingOrgId);
            this.collectUnattachedRequestChargeItems(
                matched,
                usedChargeItemIds,
                claimedChargeItemIds,
                byMedicationRequestId.get(row.getServiceRequestId()),
                requestingOrgId);
        }
        return matched;
    }

    /**
     * 收集申请锚点上「尚未挂 procedure」的可计费行，并跨执行行全局认领一次。
     *
     * @param matched              本行匹配结果
     * @param usedChargeItemIds    本行已用收费 id
     * @param claimedChargeItemIds 全局认领集
     * @param bucket               申请锚点索引桶
     * @param requestingOrgId      开立科室
     */
    private void collectUnattachedRequestChargeItems(
        List<ChargeItem> matched,
        Set<Long> usedChargeItemIds,
        Set<Long> claimedChargeItemIds,
        List<ChargeItem> bucket,
        Long requestingOrgId) {
        if (bucket == null || bucket.isEmpty()) {
            return;
        }
        for (ChargeItem chargeItem : bucket) {
            if (!this.isWorkloadBillableSaleLine(chargeItem)) {
                continue;
            }
            // 已挂任一执行 → 只能走 procedure_id 精确匹配，禁止 reqId 再塞给其它 COMPLETED
            if (chargeItem.getProcedureId() != null) {
                continue;
            }
            if (!this.matchesRequestingOrg(chargeItem, requestingOrgId)) {
                continue;
            }
            if (claimedChargeItemIds != null && !claimedChargeItemIds.add(chargeItem.getId())) {
                continue;
            }
            if (!usedChargeItemIds.add(chargeItem.getId())) {
                continue;
            }
            matched.add(chargeItem);
        }
    }

    /**
     * 按发放锚点列出耗材匹配 ChargeItem（对齐 AS-RPT-005；禁请求级）。
     *
     * @param row                    耗材明细行
     * @param byDispenseAsServiceId  service=发放 索引
     * @param byDispenseIdColumn     dispense_id 列索引
     * @param requestingOrgId        开立科室
     * @param claimedChargeItemIds   全局认领集
     * @return 匹配收费明细
     */
    private List<ChargeItem> listMatchedConsumableChargeItemsIndexed(
        NurseConsumableDetailRowDto row,
        Map<Long, List<ChargeItem>> byDispenseAsServiceId,
        Map<Long, List<ChargeItem>> byDispenseIdColumn,
        Long requestingOrgId,
        Set<Long> claimedChargeItemIds) {
        Set<Long> usedChargeItemIds = new HashSet<>();
        List<ChargeItem> matched = new ArrayList<>();
        if (row.getDispenseId() == null) {
            return matched;
        }
        this.collectIndexedChargeItems(
            matched,
            usedChargeItemIds,
            claimedChargeItemIds,
            byDispenseAsServiceId.get(row.getDispenseId()),
            requestingOrgId);
        this.collectIndexedChargeItems(
            matched,
            usedChargeItemIds,
            claimedChargeItemIds,
            byDispenseIdColumn.get(row.getDispenseId()),
            requestingOrgId);
        return matched;
    }

    /**
     * 把索引桶中通过开立科室筛的收费行并入匹配集（本行去重 + 全局认领）。
     *
     * @param matched               匹配结果（就地追加）
     * @param usedChargeItemIds     本行已收入的收费主键
     * @param claimedChargeItemIds  全局认领集；可空
     * @param bucket                索引桶；可空
     * @param requestingOrgId       开立科室；可空
     */
    private void collectIndexedChargeItems(
        List<ChargeItem> matched,
        Set<Long> usedChargeItemIds,
        Set<Long> claimedChargeItemIds,
        List<ChargeItem> bucket,
        Long requestingOrgId) {
        if (bucket == null || bucket.isEmpty()) {
            return;
        }
        for (ChargeItem chargeItem : bucket) {
            // Gate：与医生工作量同可计费门禁（加载侧已滤，匹配侧再守一次）
            if (!this.isWorkloadBillableSaleLine(chargeItem)) {
                continue;
            }
            if (!this.matchesRequestingOrg(chargeItem, requestingOrgId)) {
                continue;
            }
            // 全局已被其它发放/执行行认领 → 跳过（账单只计一次）
            if (claimedChargeItemIds != null && !claimedChargeItemIds.add(chargeItem.getId())) {
                continue;
            }
            // 同收费行可能挂多锚点，本行只计一次
            if (!usedChargeItemIds.add(chargeItem.getId())) {
                continue;
            }
            matched.add(chargeItem);
        }
    }

    /**
     * 汇总 chargeItem 列表售价 total_price。
     *
     * @param matched 匹配收费明细
     * @return 售价合计（未结算刻度）
     */
    private BigDecimal sumChargeItemSaleAmount(List<ChargeItem> matched) {
        BigDecimal total = BigDecimal.ZERO;
        for (ChargeItem chargeItem : matched) {
            total = total.add(this.salePriceOf(chargeItem));
        }
        return total;
    }

    /**
     * 汇总 chargeItem 列表优惠差额（与售价同号）。
     *
     * @param matched 匹配收费明细
     * @return 优惠合计（未结算刻度）
     */
    private BigDecimal sumChargeItemDiscountAmount(List<ChargeItem> matched) {
        BigDecimal total = BigDecimal.ZERO;
        if (matched == null || matched.isEmpty()) {
            return total;
        }
        for (ChargeItem chargeItem : matched) {
            if (chargeItem == null) {
                continue;
            }
            BigDecimal original = this.salePriceOf(chargeItem);
            BigDecimal discounted = original;
            if (chargeItem.getDiscountAmount() != null) {
                discounted = chargeItem.getDiscountAmount();
            }
            total = total.add(this.chargeItemDiscountDisplaySupport.resolveSignedGap(original, discounted));
        }
        return total;
    }

    /**
     * 汇总 chargeItem 列表行进价；全无进价键时返回 null。
     *
     * @param matched                匹配收费明细
     * @param purchaseByChargeItemId chargeItemId → 行进价
     * @return 进价合计；无有效进价时为 null
     */
    private BigDecimal sumChargeItemPurchaseAmount(
        List<ChargeItem> matched,
        Map<Long, BigDecimal> purchaseByChargeItemId) {
        if (matched == null || matched.isEmpty() || purchaseByChargeItemId == null) {
            return null;
        }
        BigDecimal total = null;
        for (ChargeItem chargeItem : matched) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            BigDecimal purchaseAmount = purchaseByChargeItemId.get(chargeItem.getId());
            if (purchaseAmount == null) {
                continue;
            }
            if (total == null) {
                total = BigDecimal.ZERO;
            }
            total = total.add(purchaseAmount);
        }
        return total;
    }

    /**
     * 开立科室筛：已选 requestingOrgId 须等于账单开立科室。
     *
     * @param chargeItem      收费明细
     * @param requestingOrgId 开立科室；空则不过滤
     * @return 通过筛选为 true
     */
    private boolean matchesRequestingOrg(ChargeItem chargeItem, Long requestingOrgId) {
        if (requestingOrgId == null) {
            return true;
        }
        return requestingOrgId.equals(chargeItem.getRequestingOrgId());
    }

    /**
     * 取收费明细行售价；null 按零处理。
     *
     * @param chargeItem 收费明细
     * @return total_price 或 ZERO
     */
    private BigDecimal salePriceOf(ChargeItem chargeItem) {
        if (chargeItem.getTotalPrice() == null) {
            return BigDecimal.ZERO;
        }
        return MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice());
    }
}
