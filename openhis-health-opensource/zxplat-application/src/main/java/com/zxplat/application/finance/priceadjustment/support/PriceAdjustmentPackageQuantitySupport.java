/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.priceadjustment.support;

import com.zxplat.domain.administration.product.service.ProductDefinitionQueryService;
import com.zxplat.domain.share.constants.ChargeItemAmountScaleConstants;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 物流调价数量单位换算（应用层 support，仅价格调整子包复用）。
 *
 * <p>库存 {@code wkf_inventory_item.quantity} 只存拆零；物流调价定价与界面单位为<strong>每包装</strong>。
 * 写入 {@code cus_price_adjustment_detail.quantity} 与选品可用量前须
 * {@code 拆零 ÷ packageUnitRatio → 包装量}，否则盈亏公式 {@code Δ价 × quantity} 被拆零量放大（BR-PRC-013 同阶前提）。</p>
 */
@Component
@RequiredArgsConstructor
public class PriceAdjustmentPackageQuantitySupport {

    /** 产品定义批量读侧（取 {@code packageUnitRatio}）。 */
    private final ProductDefinitionQueryService productDefinitionQueryService;

    /**
     * 批量解析项目包装→拆零倍数（1 包装 = N 拆零）。
     *
     * <p>缺目录行或倍数非正时不入返回 Map，调用方按「无倍数」回落 {@link #toPackageQuantity}。</p>
     *
     * @param itemTable 物品表名（药品/耗材物理表）
     * @param itemIds   项目主键集合；可含 null，将被跳过
     * @return itemId → 正倍数；入参非法或无可解析倍数时为空 Map（非 null）
     */
    public Map<Long, BigDecimal> loadPackageUnitRatioByItemId(String itemTable, Collection<Long> itemIds) {
        // Pre：表名或主键集缺失时无法查目录，返回空图
        if (StringUtils.isEmpty(itemTable) || itemIds == null || itemIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> distinctIds = new LinkedHashSet<>();
        // Pre：去重并跳过空主键，避免无效批量键
        for (Long itemId : itemIds) {
            // 空主键：不参与目录查找
            if (itemId != null) {
                distinctIds.add(itemId);
            }
        }
        // 去重后无有效 id：与入参空集同义
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        String table = itemTable.trim();
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>(distinctIds.size());
        // Pre：组装批量 lookup（表名 + 定义主键）
        for (Long itemId : distinctIds) {
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(table);
            lookup.setProductDefinitionId(itemId);
            lookups.add(lookup);
        }
        Map<String, ProductDefinitionDisplayDto> displayByKey =
            this.productDefinitionQueryService.batchLoadByKeys(lookups);
        Map<Long, BigDecimal> ratioByItemId = new HashMap<>();
        // Asm：仅收录正倍数，非法倍数跳过以免除零
        for (Long itemId : distinctIds) {
            String key = ProductDefinitionKeyUtil.buildCompositeKey(table, itemId);
            ProductDefinitionDisplayDto display = null;
            // 复合键可建时再取目录行
            if (key != null) {
                display = displayByKey.get(key);
            }
            // 目录未命中：该品无法换算，留给 toPackageQuantity 回落
            if (display == null) {
                continue;
            }
            BigDecimal ratio = display.getPackageUnitRatio();
            // 倍数缺失或非正：禁止写入，避免后续除零/负比
            if (ratio == null || ratio.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            ratioByItemId.put(itemId, ratio);
        }
        return ratioByItemId;
    }

    /**
     * 拆零账面数量 → 包装数量（与每包装单价、界面包装单位同阶）。
     *
     * <p>无有效倍数时经 {@link MonetaryAmountSupport#resolvePositivePackageUnitRatio} 回落 1
     *（视为 1 包装 = 1 拆零），避免阻断未维护装量的品规。</p>
     *
     * @param splitQuantity    拆零最小单位数量；空则返回 null
     * @param packageUnitRatio 1 包装 = N 拆零；空或非正时按 1
     * @return 包装数量（货币刻度 HALF_UP）；入参数量空时 null
     */
    public static BigDecimal toPackageQuantity(BigDecimal splitQuantity, BigDecimal packageUnitRatio) {
        // 无拆零量：无法换算
        if (splitQuantity == null) {
            return null;
        }
        BigDecimal ratio = MonetaryAmountSupport.resolvePositivePackageUnitRatio(packageUnitRatio);
        // 倍数为 1：包装量等于拆零量，免一次除法
        if (ratio.compareTo(BigDecimal.ONE) == 0) {
            return splitQuantity;
        }
        return splitQuantity.divide(
            ratio,
            ChargeItemAmountScaleConstants.CHARGE_MONETARY_SCALE,
            MonetaryAmountSupport.MONETARY_ROUNDING
        );
    }
}
