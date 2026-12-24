/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.report;

import com.zxplat.application.shared.pricing.ChargeItemPackageUnitRatioSupport;
import com.zxplat.application.shared.pricing.HistoricalChargeItemPurchasePriceSupport;
import com.zxplat.application.shared.product.ChargeItemProductLookupHelper;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailPageQuery;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 费用明细命中 scope 进价合计（明细分页页脚；BR-PRICE-SRC-001 / BR-MON-PKG-001）。
 *
 * <p>仅批量解析历史进价后代数加总，再 {@link MonetaryAmountSupport#scalePurchaseSettle} 到 3 位；
 * <strong>禁止</strong>物化 RowQueryModel、禁止就诊块/产品展示 enrich、禁止对进价套用售价两位。
 * 诊疗/挂号无进价（Map 缺键）按 0 计入，与行小计 {@code nullToZero} 同口径。
 * 住院另须剔 {@code inpatientReverseSettledSourceChargeItemIds}
 *（与页脚售价/汇总同口径，**AS-RPT-009 BR-RPT-IFD-013** / **BR-IP-RVS-011**）。</p>
 */
@Component
@RequiredArgsConstructor
public class FeeDetailMatchedScopePurchaseTotalSupport {

    /** 收费行装载（命中就诊 / 主键 IN）。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /** 历史进价（批号 LOT_NUMBER_COST；禁目录 PURCHASE）。 */
    private final HistoricalChargeItemPurchasePriceSupport historicalChargeItemPurchasePriceSupport;

    /** 包装→拆零倍数（行进价包装锚）。 */
    private final ChargeItemPackageUnitRatioSupport chargeItemPackageUnitRatioSupport;

    /** 产品展示 Map（仅取换算比所需字段）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;

    /**
     * 对明细分页命中 scope 求进价合计（进价结算刻度 3 位）。
     *
     * <p>装载策略：优先 {@code resolvedFeeDetailMatchedChargeItemIds} 若其覆盖命中全集（硬筛路径由调用方写入命中 id）；
     * 否则按 {@code resolvedFeeDetailMatchedEncounterIds} + 日窗 IN 装载。无命中返回 0。
     * 住院须再剔 {@code inpatientReverseSettledSourceChargeItemIds}（与页脚售价 / 汇总同口径，
     * **AS-RPT-009 BR-RPT-IFD-013** / **BR-IP-RVS-011**）。</p>
     *
     * @param query 已 prepare*PageScopes 的读查询
     * @return 进价合计（3 位）；无命中为 0
     */
    public BigDecimal sumPurchaseAmountForMatchedScope(OutpatientFeeDetailPageQuery query) {
        List<ChargeItem> chargeItems = this.loadMatchedScopeChargeItems(query);
        // Gate：无命中收费行 → 进价列角为 0，禁止空窗再扫批号
        if (chargeItems.isEmpty()) {
            return MonetaryAmountSupport.scalePurchaseSettle(BigDecimal.ZERO);
        }
        LinkedHashSet<ProductDefinitionBatchLookup> productLookups = new LinkedHashSet<>();
        for (ChargeItem chargeItem : chargeItems) {
            // 空实体跳过，避免 NPE 打断整窗进价列角
            if (chargeItem == null) {
                continue;
            }
            ProductDefinitionBatchLookup lookup =
                ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
            // 诊疗/无产品锚点：不参与包装比预取
            if (lookup != null) {
                productLookups.add(lookup);
            }
        }
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey =
            this.productDefinitionDisplayTerminologyAssembler.loadAsMap(new ArrayList<>(productLookups));
        Map<Long, BigDecimal> packageUnitRatioByChargeItemId =
            this.chargeItemPackageUnitRatioSupport.mapPackageUnitRatioByChargeItemId(
                chargeItems, productByCompositeKey);
        // Pre：单价一次再行额，禁止同请求双调定价 IO
        Map<Long, BigDecimal> purchaseUnitByChargeItemId =
            this.historicalChargeItemPurchasePriceSupport.computePurchaseUnitPriceByChargeItemId(chargeItems);
        // 必须传 product Map：包装操作单位禁止走「假定拆零量」兼容分支（#4M-OP）
        Map<Long, BigDecimal> purchaseAmountByChargeItemId =
            this.historicalChargeItemPurchasePriceSupport.computePurchaseAmountFromUnitPrices(
                chargeItems,
                purchaseUnitByChargeItemId,
                packageUnitRatioByChargeItemId,
                productByCompositeKey);
        BigDecimal purchaseSum = BigDecimal.ZERO;
        for (ChargeItem chargeItem : chargeItems) {
            // 缺主键无法对批号进价 Map，跳过
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            BigDecimal purchaseRaw = purchaseAmountByChargeItemId.get(chargeItem.getId());
            // 诊疗/挂号无进价：按 0 计入页脚（与就诊小计 nullToZero 一致）
            if (purchaseRaw == null) {
                continue;
            }
            purchaseSum = purchaseSum.add(purchaseRaw);
        }
        // 进价页脚一律 3 位（无中药第三位为 0）；禁止售价两位
        return MonetaryAmountSupport.scalePurchaseSettle(purchaseSum);
    }

    /**
     * 装载命中 scope 内收费行（仅实体，不做展示 enrich）。
     *
     * <p>优先复用 Loader / 域层已写入的 {@code preloadedChargeItemsById}（门诊费用明细同窗已全量预载），
     * 禁止页脚进价再 {@code loadChargeItemsByIds} 打第二遍库。
     * 返回前统一剔住院反结源（无硬筛时按就诊日窗重装易漏剔，**BR-RPT-IFD-013**）。</p>
     *
     * @param query 明细分页 Query
     * @return 收费行列表；无命中为空列表
     */
    private List<ChargeItem> loadMatchedScopeChargeItems(OutpatientFeeDetailPageQuery query) {
        // Gate：缺查询或日窗 → 无法定命中集，进价列角按 0
        if (query == null || query.getBillDateFrom() == null || query.getBillDateTo() == null) {
            return List.of();
        }
        List<Long> matchedChargeItemIds = query.getResolvedFeeDetailMatchedChargeItemIds();
        // Pre：硬筛路径已收集命中 chargeItemId 全集 → 优先预载，否则按 id IN
        if (matchedChargeItemIds != null && !matchedChargeItemIds.isEmpty()) {
            List<ChargeItem> fromPreload = this.reusePreloadedChargeItems(query, matchedChargeItemIds);
            if (fromPreload != null) {
                // Asm：预载命中仍须剔反结源，与售价页脚同口径
                return this.excludeInpatientReverseSettledSources(fromPreload, query);
            }
            ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
            loadCmd.setIds(new ArrayList<>(matchedChargeItemIds));
            List<ChargeItem> byIds = this.chargeItemQueryService.loadChargeItemsByIds(loadCmd);
            if (byIds == null) {
                return List.of();
            }
            // Asm：id IN 装载后剔反结源（硬筛命中集通常已剔，此处防御）
            return this.excludeInpatientReverseSettledSources(byIds, query);
        }
        List<Long> matchedEncounterIds = query.getResolvedFeeDetailMatchedEncounterIds();
        // Gate：无命中就诊 → 进价列角空窗
        if (matchedEncounterIds == null || matchedEncounterIds.isEmpty()) {
            return List.of();
        }
        LocalDateTime enteredFrom = query.getBillDateFrom();
        LocalDateTime enteredToExclusive = ReportDateTimeWindowSupport.toExclusiveEnd(query.getBillDateTo());
        List<String> statusCodes = query.getAllowedChargeItemStatusCodes();
        // Pre：状态白名单空时回落仅已结，与明细分页默认一致
        if (statusCodes == null || statusCodes.isEmpty()) {
            statusCodes = List.of(ChargeItemStatus.SETTLED.getCode());
        }
        List<ChargeItem> byEncounter =
            this.chargeItemQueryService.listChargeItemsByEncounterIdsInEnteredDateWindow(
                matchedEncounterIds,
                enteredFrom,
                enteredToExclusive,
                statusCodes,
                query.getEntererMatchIds(),
                query.resolveRequestingOrgIdsForFilter());
        // Gate：日窗无行 → 空列表
        if (byEncounter == null) {
            return List.of();
        }
        // Asm：无硬筛按就诊重装时必须剔反结源，否则进价列角高于汇总 Tab（BR-RPT-IFD-013）
        return this.excludeInpatientReverseSettledSources(byEncounter, query);
    }

    /**
     * 从已装载收费行剔除住院反结源主键（与页脚售价 / 汇总 scope 同口径）。
     *
     * <p>源 {@code SETTLED} 在反结后仍终态留存（**BR-IP-RVS-011**）；费用明细售价 SQL SUM 与汇总装载
     * 已扣这些 id。进价列角若漏剔，会把反结源药耗批号进价再次计入，导致明细页脚进价高于汇总。</p>
     *
     * @param chargeItems 已装载收费行；可空
     * @param query       须已 prepare 写入 {@code inpatientReverseSettledSourceChargeItemIds}；门诊可空列表
     * @return 剔除后的列表；排除集空则原样返回
     */
    private List<ChargeItem> excludeInpatientReverseSettledSources(
        List<ChargeItem> chargeItems,
        OutpatientFeeDetailPageQuery query) {
        // Gate：无行可剔
        if (chargeItems == null || chargeItems.isEmpty()) {
            return List.of();
        }
        List<Long> reverseSourceIds = null;
        if (query != null) {
            reverseSourceIds = query.getInpatientReverseSettledSourceChargeItemIds();
        }
        // Pre：窗内无反结 → 禁止复制列表
        if (reverseSourceIds == null || reverseSourceIds.isEmpty()) {
            return chargeItems;
        }
        LinkedHashSet<Long> excludeIds = new LinkedHashSet<>(reverseSourceIds);
        List<ChargeItem> kept = new ArrayList<>(chargeItems.size());
        for (ChargeItem chargeItem : chargeItems) {
            // 缺主键的脏行不进进价代数和
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            // 命中反结源快照：历史 SETTLED 终态，进价列角不得再累加
            if (excludeIds.contains(chargeItem.getId())) {
                continue;
            }
            kept.add(chargeItem);
        }
        return kept;
    }

    /**
     * 若预载 Map 覆盖全部命中 id，则直接复用实体列表；否则返回 null 由调用方 IN 装载。
     *
     * @param query               费用明细查询
     * @param matchedChargeItemIds 命中收费行主键
     * @return 预载命中列表；覆盖不全时 null
     */
    private List<ChargeItem> reusePreloadedChargeItems(
        OutpatientFeeDetailPageQuery query,
        List<Long> matchedChargeItemIds) {
        Map<Long, ChargeItem> preloaded = query.getPreloadedChargeItemsById();
        if (preloaded == null || preloaded.isEmpty()) {
            return null;
        }
        List<ChargeItem> reused = new ArrayList<>(matchedChargeItemIds.size());
        for (Long chargeItemId : matchedChargeItemIds) {
            if (chargeItemId == null) {
                continue;
            }
            ChargeItem chargeItem = preloaded.get(chargeItemId);
            // 任一命中 id 未预载 → 整批放弃，禁止半截列表导致进价漏行
            if (chargeItem == null) {
                return null;
            }
            reused.add(chargeItem);
        }
        if (reused.isEmpty()) {
            return null;
        }
        return reused;
    }
}
