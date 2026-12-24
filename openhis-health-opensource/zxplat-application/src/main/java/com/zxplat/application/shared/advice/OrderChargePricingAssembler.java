/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.advice;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.application.shared.pricing.ChargeItemPackageUnitRatioSupport;
import com.zxplat.application.shared.product.ProductDefinitionCatalogUnitBandsAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogUnitBandDto;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.administration.chargeitem.command.CreateChargeItemCommand;
import com.zxplat.domain.administration.chargeitemdefinition.entity.ChargeItemDefinition;
import com.zxplat.domain.share.constants.ChargeItemAmountScaleConstants;
import com.zxplat.domain.share.constants.DoctorStationAdviceConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;

/**
 * 医嘱开立/执行新建 Charge：按请求 {@code quantity}/{@code unit_code} 写收费单价与行额。
 *
 * <p>对齐 **BR-ORD-016**、**BR-IP-EXE-026**、**DM-ADM-011 BR-CHG-008**：禁止默认「1 次」或复制模板整价；
 * 数量与单位须来自前端载荷或已落库请求字段。</p>
 *
 * <p>定价表 {@code price_value}（含 {@code SALE}、{@code LOT_NUMBER_PRICE} 等）均为<strong>每包装单位价</strong>（DM-ADM-010 §1.5）。
 * <strong>行额</strong>走 **BR-MON-PKG-001** 包装锚（与
 * {@link ChargeItemPackageUnitRatioSupport#computePurchaseLineAmount} 同构）：
 * 包装单位操作 → {@code 包装价×数量}；拆零操作 → {@code 整包×包装价 + (包装价×余量)/ratio}，
 * 再 {@link MonetaryAmountSupport#scaleSaleLineAmount} 到 2 位。
 * <strong>禁止</strong>「槽上拆零售价先 HALF_UP 到 2 位再 × 全量」主导 {@code total_price}。</p>
 *
 * <p>{@code unit_price} 仍写与开立单位对齐的 2 位<strong>展示</strong>单价（经医生站槽价或线性换算），
 * 仅供界面/明细展示；不得用其主导行额。契约见
 * {@code prompts/代码生成通用规范/references/monetary-amount-contract.md} §3。</p>
 */
public final class OrderChargePricingAssembler {

    /**
     * 包装锚行额辅助（无状态；与报表进价共用同一套单位分支）。
     */
    private static final ChargeItemPackageUnitRatioSupport PACKAGE_UNIT_RATIO_SUPPORT =
        new ChargeItemPackageUnitRatioSupport();

    /** 工具类，禁止实例化。 */
    private OrderChargePricingAssembler() {
    }

    /**
     * 计算医嘱开立单位下行金额（与 {@link #applyOrderChargePricing} 同口径，不写命令项）。
     *
     * <p>供签发跨批次确认（BR-ORD-035）预览分段金额，须与落账 {@code total_price} 一致。</p>
     *
     * @param productRow       产品定义读模型
     * @param priceLine        定价行
     * @param quantity         业务计价数量
     * @param quantityUnitCode 业务计价单位 code
     * @return 行金额（售价结算刻度 2 位）
     * @throws BusinessException 定价行、数量或单位缺失/非法
     */
    public static BigDecimal computeOrderChargeLineTotal(
        ProductDefinitionDisplayDto productRow,
        ChargeItemDefinition priceLine,
        BigDecimal quantity,
        String quantityUnitCode
    ) {
        CreateChargeItemCommand.Item previewItem = new CreateChargeItemCommand.Item();
        applyOrderChargePricing(previewItem, productRow, priceLine, quantity, quantityUnitCode);
        return previewItem.getTotalPrice();
    }

    /**
     * 将定价行与业务数量/单位写入 Charge 命令项金额字段。
     *
     * @param item              待写入的命令项（可已含 {@code definitionId}）
     * @param productRow        产品定义读模型；用于解析计价单位槽与包装比
     * @param priceLine         定价行；不得为 {@code null}
     * @param quantity          业务计价数量（与医嘱请求 quantity 同语义）
     * @param quantityUnitCode  业务计价单位 code（与医嘱请求 unit_code 同语义）
     * @throws BusinessException 定价行、数量或单位缺失/非法
     */
    public static void applyOrderChargePricing(
        CreateChargeItemCommand.Item item,
        ProductDefinitionDisplayDto productRow,
        ChargeItemDefinition priceLine,
        BigDecimal quantity,
        String quantityUnitCode
    ) {
        if (priceLine == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_INVALID_ARGUMENT,
                DoctorStationAdviceConstants.MSG_CHARGE_PRICE_LINE_REQUIRED);
        }
        if (item == null) {
            return;
        }
        if (productRow == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_INVALID_ARGUMENT,
                DoctorStationAdviceConstants.MSG_CHARGE_PRODUCT_DEFINITION_REQUIRED);
        }
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_INVALID_ARGUMENT,
                DoctorStationAdviceConstants.MSG_CHARGE_QUANTITY_REQUIRED);
        }
        String unitCode = trimToNull(quantityUnitCode);
        if (unitCode == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_INVALID_ARGUMENT,
                DoctorStationAdviceConstants.MSG_CHARGE_UNIT_CODE_REQUIRED);
        }
        if (item.getDefinitionId() == null) {
            item.setDefinitionId(priceLine.getId());
        }
        BigDecimal catalogPrice = priceLine.getPriceValue();
        if (catalogPrice == null) {
            catalogPrice = BigDecimal.ZERO;
        }
        // 定价行 price_value 一律按包装单位锚写入各槽，再按业务开立单位取槽单价（仅展示）
        String pricingUnitCode = ProductDefinitionCatalogUnitBandsAssembler.resolvePackageAnchoredPricingUnitCode(
            productRow, priceLine.getPriceTypeCode());
        if (ProductDefinitionCatalogUnitBandsAssembler.isPackagePersistedUnitPriceType(priceLine.getPriceTypeCode())
            && pricingUnitCode == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_INVALID_ARGUMENT,
                DoctorStationAdviceConstants.MSG_CHARGE_PACKAGE_UNIT_CODE_REQUIRED);
        }
        List<ProductDefinitionCatalogUnitBandDto> bands =
            ProductDefinitionCatalogUnitBandsAssembler.buildDoctorStationBands(
                productRow, pricingUnitCode, catalogPrice);
        BigDecimal unitPrice = catalogPrice;
        BigDecimal bandUnitPrice = resolveUnitPriceFromBands(bands, unitCode);
        if (bandUnitPrice != null) {
            unitPrice = bandUnitPrice;
        } else {
            // 槽上未预写单价时，按包装锚与目标单位的 ratioToSplit 做包装→目标线性换算（展示用）
            BigDecimal pricingRatio = ProductDefinitionCatalogUnitBandsAssembler.resolveRatioToSplitByUnitCode(
                bands, pricingUnitCode);
            BigDecimal targetRatio = ProductDefinitionCatalogUnitBandsAssembler.resolveRatioToSplitByUnitCode(
                bands, unitCode);
            if (pricingRatio != null && targetRatio != null && pricingRatio.compareTo(BigDecimal.ZERO) > 0) {
                unitPrice = catalogPrice.multiply(targetRatio)
                    .divide(
                        pricingRatio,
                        ChargeItemAmountScaleConstants.CHARGE_MONETARY_SCALE,
                        MonetaryAmountSupport.MONETARY_ROUNDING);
            }
        }
        // Cmd：展示单价 2 位；行额禁止用该单价×全量
        BigDecimal scaledUnitPrice = MonetaryAmountSupport.scaleSaleUnitPrice(unitPrice);
        BigDecimal rawLineTotal = resolvePackageAnchoredSaleLineTotal(
            catalogPrice, productRow, quantity, unitCode, scaledUnitPrice);
        BigDecimal totalPrice = MonetaryAmountSupport.scaleSaleLineAmount(rawLineTotal);
        item.setQuantityValue(quantity);
        item.setQuantityUnit(unitCode);
        item.setUnitPrice(scaledUnitPrice);
        item.setTotalPrice(totalPrice);
        item.setBaseAmount(totalPrice);
        item.setDiscountAmount(totalPrice);
        item.setSurchargeAmount(BigDecimal.ZERO);
    }

    /**
     * 按包装锚计算售价行额中间量（与报表进价 {@code computePurchaseLineAmount} 同构）。
     *
     * <p>无有效包装比且非包装操作时，退化为「已对齐开立单位的展示单价 × 数量」，
     * 避免把拆零数量误乘包装价。</p>
     *
     * @param packageUnitPrice 每包装单位售价（定价行 {@code price_value}）
     * @param productRow       产品（包装单位码、包装比）
     * @param quantity         开立数量
     * @param unitCode         开立单位码
     * @param scaledUnitPrice  与开立单位对齐的 2 位展示单价（仅无无包装比退化）
     * @return 行额中间量（6 位或已对齐乘积）；调用方再 {@code scaleSaleLineAmount}
     */
    private static BigDecimal resolvePackageAnchoredSaleLineTotal(
        BigDecimal packageUnitPrice,
        ProductDefinitionDisplayDto productRow,
        BigDecimal quantity,
        String unitCode,
        BigDecimal scaledUnitPrice
    ) {
        // 包装单位开立：包装价 × 包装数量
        if (PACKAGE_UNIT_RATIO_SUPPORT.isQuantityInPackageUnit(unitCode, productRow)) {
            return MonetaryAmountSupport.lineTotal(packageUnitPrice, quantity);
        }
        BigDecimal packageUnitRatio = productRow.getPackageUnitRatio();
        // 拆零开立且有包装比：整盒×盒价 + 余片×(盒价/比)，禁止先派生拆零售价再×全量
        if (packageUnitRatio != null && packageUnitRatio.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal anchored = MonetaryAmountSupport.computeSplitQuantityLineTotal(
                quantity, packageUnitRatio, packageUnitPrice);
            if (anchored != null) {
                return anchored;
            }
        }
        // 无包装比：无法包装锚，退化为展示单价×数量
        return MonetaryAmountSupport.lineTotal(scaledUnitPrice, quantity);
    }

    /**
     * 在单位槽列表中按持久化单位 code 取已装配的 {@code unitPrice}。
     *
     * @param bands    已按包装锚装配的单位槽
     * @param unitCode 业务开立单位编码
     * @return 对应槽单价；未命中时为 {@code null}
     */
    private static BigDecimal resolveUnitPriceFromBands(
        List<ProductDefinitionCatalogUnitBandDto> bands,
        String unitCode
    ) {
        if (bands == null || bands.isEmpty() || StringUtils.isEmpty(unitCode)) {
            return null;
        }
        String normalized = unitCode.trim();
        for (ProductDefinitionCatalogUnitBandDto band : bands) {
            if (band == null || StringUtils.isEmpty(band.getUnitCode())) {
                continue;
            }
            if (!normalized.equals(band.getUnitCode().trim())) {
                continue;
            }
            return band.getUnitPrice();
        }
        return null;
    }
}
