/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.costdetail.assembler;

import com.zxplat.application.shared.product.ProductDefinitionCatalogUnitBandsAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogUnitBandDto;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.InpatientNurseStationCostDetailChargeRow;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.constants.ChargeItemAmountScaleConstants;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 费用汇总数量换算（BR-IP-CDT-011）：各行数量统一换算到包装单位，输出满包整数与拆零余量。
 *
 * <p>换算链 6 位 HALF_UP，包装锚来自 {@link ProductDefinitionCatalogUnitBandsAssembler#buildInboundSelectionBands}。
 * <b>输液/注射</b>（目录 {@code injectFlag=true}）禁止拼包装单位：整段拆零直出
 * （与 {@link com.zxplat.application.shared.product.MedicationPackageSplitQuantityDisplayAssembler#buildSummaryQuantityText}
 * / BR-IP-SUM-015 同口径），避免费用清单把「70支」打成「7盒」。</p>
 */
@Component
public class NurseStationCostDetailQuantityAssembler {

    /**
     * 汇总数量换算结果：满包整数 + 可选拆零余量（BR-IP-CDT-011）。
     *
     * @param packageQuantity   满包装整数数量；输液目录恒为 0（数量落在 splitUnitQuantity）
     * @param splitUnitQuantity 不足一包时小单位数量；满包为 null；输液目录为整段拆零合计
     */
    public record PackageSplitQuantityResult(Integer packageQuantity, BigDecimal splitUnitQuantity) {
    }

    /**
     * 将同 product 分组内各行数量换算为包装整数与拆零余量（BR-IP-CDT-011）。
     *
     * <p>非输液：拆零累加后按 {@code packageUnitRatio} 切满包 + 余量。
     * 输液/注射（{@code injectFlag=true}）：不切包装，{@code packageQuantity=0}、
     * {@code splitUnitQuantity=拆零合计}，前端按拆零单位展示。</p>
     *
     * @param groupRows 同一父项 product 的候选收费行
     * @param product   产品读模型（包装/拆零比、injectFlag 来源）
     * @return 满包整数与拆零余量；groupRows 为空时 packageQuantity=0
     */
    public PackageSplitQuantityResult aggregatePackageAndSplitQuantity(
        List<InpatientNurseStationCostDetailChargeRow> groupRows,
        ProductDefinitionDisplayDto product) {
        if (groupRows == null || groupRows.isEmpty()) {
            return new PackageSplitQuantityResult(0, null);
        }
        List<ProductDefinitionCatalogUnitBandDto> bands =
            ProductDefinitionCatalogUnitBandsAssembler.buildInboundSelectionBands(product);
        BigDecimal totalSplitUnits = BigDecimal.ZERO;
        int scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_SCALE;
        for (InpatientNurseStationCostDetailChargeRow row : groupRows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            BigDecimal quantityValue = charge.getQuantityValue();
            if (quantityValue == null) {
                continue;
            }
            // 各行 quantity 先统一换算到拆零单位再累加
            BigDecimal ratioToSplit = this.resolveRatioToSplit(bands, charge.getQuantityUnit(), product);
            BigDecimal splitQty = quantityValue.multiply(ratioToSplit).setScale(scale, RoundingMode.HALF_UP);
            totalSplitUnits = totalSplitUnits.add(splitQty);
        }
        // Gate：输液/注射目录禁止拼盒——整段拆零直出（对齐发药汇总 BR-IP-SUM-015）
        if (product != null && Boolean.TRUE.equals(product.getInjectFlag())) {
            BigDecimal splitOnly = null;
            if (totalSplitUnits.compareTo(BigDecimal.ZERO) > 0) {
                splitOnly = totalSplitUnits;
            }
            return new PackageSplitQuantityResult(0, splitOnly);
        }
        BigDecimal packageRatio = BigDecimal.ONE;
        if (product != null && product.getPackageUnitRatio() != null
            && product.getPackageUnitRatio().compareTo(BigDecimal.ZERO) > 0) {
            packageRatio = product.getPackageUnitRatio();
        }
        int packageQty = totalSplitUnits.divide(packageRatio, 0, RoundingMode.DOWN).intValue();
        BigDecimal usedInPackages = packageRatio.multiply(BigDecimal.valueOf(packageQty));
        BigDecimal remainder = totalSplitUnits.subtract(usedInPackages).setScale(scale, RoundingMode.HALF_UP);
        BigDecimal splitUnitQuantity = null;
        if (remainder.compareTo(BigDecimal.ZERO) > 0) {
            splitUnitQuantity = remainder;
        }
        return new PackageSplitQuantityResult(packageQty, splitUnitQuantity);
    }

    /**
     * 解析账单数量单位相对拆零单位的倍数；未知单位回落包装锚或 1。
     *
     * @param bands        产品单位槽
     * @param quantityUnit 账单单位 code
     * @param product      产品读模型
     * @return 相对拆零倍数，永不为 null
     */
    private BigDecimal resolveRatioToSplit(
        List<ProductDefinitionCatalogUnitBandDto> bands,
        String quantityUnit,
        ProductDefinitionDisplayDto product) {
        if (StringUtils.isNotEmpty(quantityUnit) && bands != null) {
            String normalized = quantityUnit.trim();
            for (ProductDefinitionCatalogUnitBandDto band : bands) {
                if (band == null || StringUtils.isEmpty(band.getUnitCode())) {
                    continue;
                }
                if (normalized.equalsIgnoreCase(band.getUnitCode().trim()) && band.getRatioToSplit() != null
                    && band.getRatioToSplit().compareTo(BigDecimal.ZERO) > 0) {
                    return band.getRatioToSplit();
                }
            }
        }
        if (product != null && product.getPackageUnitRatio() != null
            && product.getPackageUnitRatio().compareTo(BigDecimal.ZERO) > 0) {
            return product.getPackageUnitRatio();
        }
        return BigDecimal.ONE;
    }
}
