/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.feedetail.support;

import com.zxplat.application.report.feedetail.dto.FeeDetailDailySettlementBucketDto;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryFooterDto;
import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryRowDto;
import com.zxplat.application.shared.financial.DailySettlementFinTypeAmountLoader;
import com.zxplat.application.shared.pricing.ChargeItemPackageUnitRatioSupport;
import com.zxplat.application.shared.pricing.HistoricalChargeItemPurchasePriceSupport;
import com.zxplat.application.shared.product.ChargeItemProductLookupHelper;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.query.FeeDetailFinTypeSummaryQueryModel;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailChargeRowQueryModel;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailPageQuery;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.OutpatientFeeDetailChargePaymentLinkQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.OutpatientFeeDetailPaymentContextQueryModel;
import com.zxplat.domain.share.constants.FeeDetailReportConstants;
import com.zxplat.domain.share.constants.OutpatientFeeDetailConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 费用明细报表多维净汇总装配（AS-RPT-008/009）。
 *
 * <p>入口 {@link #assembleSummaryRows}：按 SUMMARY 维度分派 FIN_TYPE / DEPARTMENT / FEE_CATEGORY / ITEM / PATIENT。
 * FIN_TYPE：definition → fin_type enrich + 合并（委托
 * {@link DailySettlementFinTypeAmountLoader#mapFinTypeCodeByChargeItemId}）。
 * DEPARTMENT / FEE_CATEGORY / ITEM / PATIENT：按需物化 {@code cachedChargeRows} 后按维分桶，
 * 禁止 FIN_TYPE 默认路径全窗 RowQueryModel。</p>
 *
 * <p>金额列：仅进价合计（历史定价）/ 售价合计（{@code total_price}）/ 数量；不再双写应收/实收/行金额。
 * {@code DEPARTMENT} 维数量列语义为<strong>结算人次</strong>：仅已结/退费中/已退行参与，
 * <strong>禁止</strong>把待结算计入；同一患者跨开立科室归入净售价最大的一科，使各科加总=页脚全窗去重。
 * {@code PATIENT} 按 {@code encounterId} 分桶（展示仍为患者姓名；一个就诊一行，窗内跨日收退合并），
 * 装配后批量挂医保分摊四列；带项目/类别检索时医保四列不再套整单回执（见 Enricher）。</p>
 */
@Component
@RequiredArgsConstructor
public class FeeDetailReportFinTypeSummaryAssembler {

    /** 收费明细批量读侧。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /** 定价行 fin_type 解析（与日结口径一致）。 */
    private final DailySettlementFinTypeAmountLoader dailySettlementFinTypeAmountLoader;

    /** 历史进价解析（BR-PRICE-SRC-001）。 */
    private final HistoricalChargeItemPurchasePriceSupport historicalChargeItemPurchasePriceSupport;

    /** 包装换算比（BR-MON-PKG-001 行进价合计）。 */
    private final ChargeItemPackageUnitRatioSupport chargeItemPackageUnitRatioSupport;

    /** 产品定义批量读侧（取 packageUnitRatio / 品规展示名）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;

    /** 开立科室名称批量读侧（DEPARTMENT 维）。 */
    private final OrganizationQueryService organizationQueryService;

    /** 患者姓名批量读侧（PATIENT 维）。 */
    private final PatientQueryService patientQueryService;

    /** PATIENT 维：就诊号/科室/医保分摊四列批量 enrichment。 */
    private final FeeDetailReportPatientSummaryEnricher patientSummaryEnricher;

    /**
     * 按汇总维度装配汇总行（空白维回落 PATIENT）。
     *
     * @param summaryDimension   汇总维度 code；空则 {@link FeeDetailReportConstants#DEFAULT_SUMMARY_DIMENSION}
     * @param query              已预解析 scope 的查询（非 FIN_TYPE 须已缓存 chargeRows）
     * @param domainRows         域层按 definition 汇总行（仅 FIN_TYPE 使用）
     * @param finTypeLabelByCode fin_type_code → 展示名（仅 FIN_TYPE）
     * @param incompleteExCode   定价锚点无法解析时的业务异常码
     * @param incompleteMessage  异常提示
     * @return 按维合并后的汇总行（行金额 6 位）
     */
    public List<FeeDetailReportSummaryRowDto> assembleSummaryRows(
        String summaryDimension,
        OutpatientFeeDetailPageQuery query,
        List<FeeDetailFinTypeSummaryQueryModel> domainRows,
        Map<String, String> finTypeLabelByCode,
        String incompleteExCode,
        String incompleteMessage) {
        // 默认含进价（门诊汇总同屏出进价列）
        return this.assembleSummaryRows(
            summaryDimension,
            query,
            domainRows,
            finTypeLabelByCode,
            incompleteExCode,
            incompleteMessage,
            true);
    }

    /**
     * 按汇总维度装配行；可跳过历史进价（住院汇总先出售价，进价列角异步补）。
     *
     * @param summaryDimension   汇总维
     * @param query              已预解析 scope
     * @param domainRows         FIN_TYPE 域层 definition 汇总；其它维可空
     * @param finTypeLabelByCode fin_type 展示名
     * @param incompleteExCode   定价锚点失败码
     * @param incompleteMessage  失败提示
     * @param includePurchase    false 时不跑批号进价（行进价留空，供页脚异步列角）
     * @return 汇总行
     */
    public List<FeeDetailReportSummaryRowDto> assembleSummaryRows(
        String summaryDimension,
        OutpatientFeeDetailPageQuery query,
        List<FeeDetailFinTypeSummaryQueryModel> domainRows,
        Map<String, String> finTypeLabelByCode,
        String incompleteExCode,
        String incompleteMessage,
        boolean includePurchase) {
        String dimension = this.normalizeSummaryDimension(summaryDimension);
        // FIN_TYPE：沿用 definition 分桶 + fin_type enrich，再回填维度列
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_FIN_TYPE.equals(dimension)) {
            List<FeeDetailReportSummaryRowDto> finTypeRows =
                this.assembleMergedFinTypeRows(
                    query,
                    domainRows,
                    finTypeLabelByCode,
                    incompleteExCode,
                    incompleteMessage,
                    includePurchase);
            this.fillFinTypeDimensionMeta(finTypeRows);
            return finTypeRows;
        }
        // Pre：非 FIN_TYPE 维须物化 cachedChargeRows（FIN_TYPE 默认路径禁止全窗 RowQueryModel）
        if (query != null
            && (query.getCachedChargeRows() == null || query.getCachedChargeRows().isEmpty())) {
            this.chargeItemQueryService.listOutpatientFeeDetailChargeRows(query);
        }
        // 其它维：直接从 cachedChargeRows 分桶（summarize*ByFinType 已物化）
        CachedRowPurchasePricingContext pricingContext = null;
        List<OutpatientFeeDetailChargeRowQueryModel> cachedRows = null;
        if (query != null) {
            cachedRows = query.getCachedChargeRows();
        }
        // Pre：跳过进价时不批号查价（住院汇总售价优先）
        if (includePurchase && cachedRows != null && !cachedRows.isEmpty()) {
            pricingContext = this.loadPurchasePricingContextFromCachedRows(cachedRows);
        }
        List<FeeDetailReportSummaryRowDto> rows =
            this.assembleCachedChargeRowDimensionRows(dimension, query, pricingContext);
        // 展示单价仅品规维需要；禁止非 ITEM 维重复批号查价
        if (includePurchase && FeeDetailReportConstants.SUMMARY_DIMENSION_ITEM.equals(dimension)) {
            this.enrichSummaryUnitPricesFromCachedRows(rows, dimension, query, pricingContext);
        }
        // PATIENT：仅对已分桶行批量挂结算/医保列；不触发明细分页主路径
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_PATIENT.equals(dimension)) {
            // 带项目/类别检索时，汇总行只含命中项目，医保四列不能套整单回执
            this.patientSummaryEnricher.enrichPatientSummaryRows(rows, this.hasItemLevelFilter(query));
        }
        return rows;
    }

    /**
     * 将域层 definition 汇总 enrich 为 fin_type 行并合并同码金额。
     *
     * @param query              已预解析 scope 的查询
     * @param domainRows         域层按 definition 汇总行
     * @param finTypeLabelByCode fin_type_code → 展示名
     * @param incompleteExCode   定价锚点无法解析时的业务异常码
     * @param incompleteMessage  异常提示
     * @return 按 fin_type 合并后的汇总行（行金额 6 位）
     */
    public List<FeeDetailReportSummaryRowDto> assembleMergedFinTypeRows(
        OutpatientFeeDetailPageQuery query,
        List<FeeDetailFinTypeSummaryQueryModel> domainRows,
        Map<String, String> finTypeLabelByCode,
        String incompleteExCode,
        String incompleteMessage) {
        return this.assembleMergedFinTypeRows(
            query, domainRows, finTypeLabelByCode, incompleteExCode, incompleteMessage, true);
    }

    /**
     * definition 汇总 → fin_type 行；{@code includePurchase=false} 时只解析 fin_type、售价/数量，跳过批号进价。
     *
     * @param query              已预解析 scope
     * @param domainRows         域层 definition 汇总
     * @param finTypeLabelByCode 展示名
     * @param incompleteExCode   失败码
     * @param incompleteMessage  失败提示
     * @param includePurchase    是否累计进价
     * @return fin_type 合并行
     */
    public List<FeeDetailReportSummaryRowDto> assembleMergedFinTypeRows(
        OutpatientFeeDetailPageQuery query,
        List<FeeDetailFinTypeSummaryQueryModel> domainRows,
        Map<String, String> finTypeLabelByCode,
        String incompleteExCode,
        String incompleteMessage,
        boolean includePurchase) {
        List<FeeDetailReportSummaryRowDto> result = new ArrayList<>();
        // 无 definition 汇总行 → 空表（页脚由调用方收 0）
        if (domainRows == null || domainRows.isEmpty()) {
            return result;
        }
        LinkedHashSet<Long> definitionIds = new LinkedHashSet<>();
        // 收集待 enrich 的定价锚点，供批量解析 fin_type
        for (FeeDetailFinTypeSummaryQueryModel domainRow : domainRows) {
            // 仅纳入带 definition 的有效汇总行
            if (domainRow != null && domainRow.getDefinitionId() != null) {
                definitionIds.add(domainRow.getDefinitionId());
            }
        }
        FinTypeResolveBundle resolveBundle =
            this.resolveFinTypeAndPurchaseByDefinition(
                query, definitionIds, incompleteExCode, incompleteMessage, includePurchase);
        Map<String, FeeDetailReportSummaryRowDto> mergedByFinType = new LinkedHashMap<>();
        // 按 fin_type 分桶：多 definition 同码合并售价/进价/数量
        for (FeeDetailFinTypeSummaryQueryModel domainRow : domainRows) {
            // 跳过无 definition 的脏汇总行，避免空键分桶
            if (domainRow == null || domainRow.getDefinitionId() == null) {
                continue;
            }
            String finTypeCode = resolveBundle.finTypeByDefinitionId.get(domainRow.getDefinitionId());
            // 汇总行存在 definition 但无法解析 fin_type → 整单失败，避免静默丢行
            if (StringUtils.isEmpty(finTypeCode)) {
                throw new BusinessException(incompleteExCode, incompleteMessage);
            }
            String key = finTypeCode.trim();
            FeeDetailReportSummaryRowDto row = mergedByFinType.get(key);
            // 首次命中该 fin_type：建行并回落展示名
            if (row == null) {
                row = new FeeDetailReportSummaryRowDto();
                row.setFinTypeCode(key);
                String display = null;
                // 优先取术语字典展示名
                if (finTypeLabelByCode != null) {
                    display = finTypeLabelByCode.get(key);
                }
                // 字典未命中时展示码本身，保证表格非空
                if (StringUtils.isEmpty(display)) {
                    display = key;
                }
                row.setFinTypeDisplay(display);
                this.initAmountZeros(row);
                mergedByFinType.put(key, row);
            }
            // 售价取域层行金额合计；进价取 definition 分桶累计（可跳过）
            BigDecimal saleTotal = MonetaryAmountSupport.nullToZero(domainRow.getLineAmountTotal());
            BigDecimal purchaseTotal = BigDecimal.ZERO;
            if (includePurchase) {
                purchaseTotal = MonetaryAmountSupport.nullToZero(
                    resolveBundle.purchaseByDefinitionId.get(domainRow.getDefinitionId()));
            }
            this.addSaleAndPurchase(row, saleTotal, purchaseTotal);
            row.setQuantityTotal(MonetaryAmountSupport.scaleCalc(
                MonetaryAmountSupport.nullToZero(row.getQuantityTotal())
                    .add(MonetaryAmountSupport.nullToZero(domainRow.getQuantityTotal()))));
        }
        // 过滤收退完全抵消的全 0 行（数量、进价合计、售价合计均为 0）
        for (FeeDetailReportSummaryRowDto mergedRow : mergedByFinType.values()) {
            if (!this.isZeroSummaryRow(mergedRow)) {
                result.add(mergedRow);
            }
        }
        return result;
    }

    /**
     * 汇总行 → 页脚合计：进价 3 位、售价/优惠 2 位、数量计算刻度。
     *
     * <p>优惠不从维度行加总（金额路径不摊行）；由调用方传入支付头去重合计。
     * {@code DEPARTMENT} 页脚结算人次=全窗患者去重（净售价 &gt; 0），
     * <strong>禁止</strong>各科行加总（跨开立科室同一患者会重复）。</p>
     *
     * @param rows                汇总行
     * @param discountAmountTotal 支付头优惠去重合计；可为 null 按 0
     * @param summaryDimension    汇总维；科室维须配合 {@code query} 做全窗人次去重
     * @param query               含 cachedChargeRows；科室维页脚人次用；其它维可 null
     * @return 页脚合计
     */
    public FeeDetailReportSummaryFooterDto assembleFooter(
        List<FeeDetailReportSummaryRowDto> rows,
        BigDecimal discountAmountTotal,
        String summaryDimension,
        OutpatientFeeDetailPageQuery query) {
        FeeDetailReportSummaryFooterDto footer = new FeeDetailReportSummaryFooterDto();
        BigDecimal purchase = BigDecimal.ZERO;
        BigDecimal sale = BigDecimal.ZERO;
        BigDecimal quantityTotal = BigDecimal.ZERO;
        // 先按行级代数加总金额；数量默认行加总，科室维再覆写为全窗去重
        if (rows != null) {
            for (FeeDetailReportSummaryRowDto row : rows) {
                // 跳过空行，避免 NPE 打断页脚合计
                if (row == null) {
                    continue;
                }
                purchase = purchase.add(MonetaryAmountSupport.nullToZero(row.getPurchaseAmountTotal()));
                sale = sale.add(MonetaryAmountSupport.nullToZero(row.getSaleAmountTotal()));
                quantityTotal = quantityTotal.add(MonetaryAmountSupport.nullToZero(row.getQuantityTotal()));
            }
        }
        // 进价页脚一律 3 位
        footer.setPurchaseAmountTotal(MonetaryAmountSupport.scalePurchaseSettle(purchase));
        // 售价页脚仍 2 位
        footer.setSaleAmountTotal(MonetaryAmountSupport.scaleSettle(sale));
        // Asm：优惠取支付头去重合计，禁止从维度行加总冒充摊行
        footer.setDiscountAmountTotal(MonetaryAmountSupport.scaleSettle(discountAmountTotal));
        String dimension = this.normalizeSummaryDimension(summaryDimension);
        // 科室维：页脚人次=全窗 distinct 患者，禁止各科加总虚高
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_DEPARTMENT.equals(dimension)) {
            List<OutpatientFeeDetailChargeRowQueryModel> cachedRows = null;
            if (query != null) {
                cachedRows = query.getCachedChargeRows();
            }
            quantityTotal = BigDecimal.valueOf(this.countGlobalSettlementPersonTimes(cachedRows));
        }
        footer.setQuantityTotal(MonetaryAmountSupport.scaleCalc(quantityTotal));
        return footer;
    }

    /**
     * 汇总行 → 页脚合计（无维上下文；数量按行加总，科室维请改调四参重载）。
     *
     * @param rows                汇总行
     * @param discountAmountTotal 支付头优惠去重合计；可为 null 按 0
     * @return 页脚合计
     */
    public FeeDetailReportSummaryFooterDto assembleFooter(
        List<FeeDetailReportSummaryRowDto> rows,
        BigDecimal discountAmountTotal) {
        return this.assembleFooter(rows, discountAmountTotal, null, null);
    }

    /**
     * 对给定候选行汇总结算人次与售价合计（与科室维页脚同口径；不查库）。
     *
     * <p>人次：仅已结链路、父行、净售价 &gt; 0 去重；售价：父行 {@code total_price} 带收退符号代数和。
     * 供工作台经营概览按日切片复用，禁止为空缓存触发再扫 Payment。</p>
     *
     * @param cachedRows 已物化收费链路行；空则人次 0、售价 0
     * @return 结算人次 + 售价合计
     */
    public FeeDetailDailySettlementBucketDto summarizeSettlementWindow(
        List<OutpatientFeeDetailChargeRowQueryModel> cachedRows) {
        FeeDetailDailySettlementBucketDto summary = new FeeDetailDailySettlementBucketDto();
        // Asm：人次与科室维页脚共用计数，避免概览与费用明细科室维对不上
        summary.setSettlementPersonTimes(this.countGlobalSettlementPersonTimes(cachedRows));
        summary.setSaleAmountTotal(this.sumSignedParentSaleAmount(cachedRows));
        return summary;
    }

    /**
     * 按 {@code paymentContext.billDate} 自然日分桶后逐日汇总结算人次与售价；缺日补 0。
     *
     * <p>门诊 billDate=真实 Payment.bill_date；住院合成上下文 billDate=entered_date（与 AS-RPT-009 列业务日一致）。
     * 一次扫行建日桶，禁止按日再查库。</p>
     *
     * @param cachedRows 已物化收费链路行
     * @param dateFrom   起日（含）
     * @param dateTo     止日（含）
     * @return 按日起止闭区间顺序的日桶列表
     */
    public List<FeeDetailDailySettlementBucketDto> assembleDailySettlementBuckets(
        List<OutpatientFeeDetailChargeRowQueryModel> cachedRows,
        LocalDate dateFrom,
        LocalDate dateTo) {
        List<FeeDetailDailySettlementBucketDto> buckets = new ArrayList<>();
        // Gate：日窗非法 → 空列表，由调用方 Gate 拦业务异常
        if (dateFrom == null || dateTo == null || dateFrom.isAfter(dateTo)) {
            return buckets;
        }
        Map<LocalDate, List<OutpatientFeeDetailChargeRowQueryModel>> rowsByDay = new HashMap<>();
        // Pre：缺 billDate 的脏行不入日桶（无法归属自然日）
        if (cachedRows != null) {
            for (OutpatientFeeDetailChargeRowQueryModel chargeRow : cachedRows) {
                LocalDate bizDate = this.resolveChargeRowBizDate(chargeRow);
                // 无业务日 → 跳过，金额/人次不进任一趋势点
                if (bizDate == null) {
                    continue;
                }
                // 窗外行（理论上 Loader 已收窄）仍跳过，避免污染趋势
                if (bizDate.isBefore(dateFrom) || bizDate.isAfter(dateTo)) {
                    continue;
                }
                List<OutpatientFeeDetailChargeRowQueryModel> dayRows = rowsByDay.get(bizDate);
                // 首次命中该日建桶
                if (dayRows == null) {
                    dayRows = new ArrayList<>();
                    rowsByDay.put(bizDate, dayRows);
                }
                dayRows.add(chargeRow);
            }
        }
        // Asm：闭区间逐日输出；无命中日补 0，保证前端近 N 日轴完整
        LocalDate cursor = dateFrom;
        while (!cursor.isAfter(dateTo)) {
            List<OutpatientFeeDetailChargeRowQueryModel> dayRows = rowsByDay.get(cursor);
            FeeDetailDailySettlementBucketDto daySummary = this.summarizeSettlementWindow(dayRows);
            daySummary.setBizDate(cursor);
            buckets.add(daySummary);
            cursor = cursor.plusDays(1);
        }
        return buckets;
    }

    /**
     * 解析收费链路行业务自然日（paymentContext.billDate 的 LocalDate）。
     *
     * @param chargeRow 收费链路行
     * @return 自然日；缺上下文或 billDate 时 null
     */
    private LocalDate resolveChargeRowBizDate(OutpatientFeeDetailChargeRowQueryModel chargeRow) {
        // 缺行或上下文 → 无法定日
        if (chargeRow == null || chargeRow.getPaymentContext() == null) {
            return null;
        }
        LocalDateTime billDate = chargeRow.getPaymentContext().getBillDate();
        // 无结算/入账时刻 → 不定日
        if (billDate == null) {
            return null;
        }
        return billDate.toLocalDate();
    }

    /**
     * 父行带符号售价代数和（与汇总页脚售价合计同口径；不计子项、不查进价）。
     *
     * @param cachedRows 候选行
     * @return 结算刻度售价合计
     */
    private BigDecimal sumSignedParentSaleAmount(List<OutpatientFeeDetailChargeRowQueryModel> cachedRows) {
        // 空窗 → 0
        if (cachedRows == null || cachedRows.isEmpty()) {
            return MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO);
        }
        BigDecimal saleSum = BigDecimal.ZERO;
        for (OutpatientFeeDetailChargeRowQueryModel chargeRow : cachedRows) {
            // 缺收费事实跳过
            if (chargeRow == null || chargeRow.getChargeItem() == null) {
                continue;
            }
            ChargeItem chargeItem = chargeRow.getChargeItem();
            // 子项金额已含于父行，禁止双计
            if (chargeItem.getParentId() != null) {
                continue;
            }
            BigDecimal saleRaw = MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice());
            BigDecimal signedSale = this.applyPaymentSign(saleRaw, chargeRow.getPaymentContext());
            saleSum = saleSum.add(signedSale);
        }
        return MonetaryAmountSupport.scaleSettle(saleSum);
    }

    /**
     * 汇总行 → 页脚合计（兼容旧调用；优惠按 0）。
     *
     * @param rows 汇总行
     * @return 页脚合计
     */
    public FeeDetailReportSummaryFooterDto assembleFooter(
        List<FeeDetailReportSummaryRowDto> rows) {
        return this.assembleFooter(rows, BigDecimal.ZERO, null, null);
    }

    /**
     * 空白/空串汇总维回落默认 PATIENT。
     *
     * @param summaryDimension 请求维度
     * @return 规范化维度 code
     */
    private String normalizeSummaryDimension(String summaryDimension) {
        // 未传汇总维时回落默认 PATIENT，保证入口可分派
        if (StringUtils.isEmpty(summaryDimension)) {
            return FeeDetailReportConstants.DEFAULT_SUMMARY_DIMENSION;
        }
        return summaryDimension.trim();
    }

    /**
     * FIN_TYPE 行回填维度列（与 finType* 同值，供前端统一读 dimension*）。
     *
     * @param rows fin_type 合并行
     */
    private void fillFinTypeDimensionMeta(List<FeeDetailReportSummaryRowDto> rows) {
        // 无行可回填则直接返回
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (FeeDetailReportSummaryRowDto row : rows) {
            // 跳过空行，避免写坏维度元数据
            if (row == null) {
                continue;
            }
            row.setSummaryDimension(FeeDetailReportConstants.SUMMARY_DIMENSION_FIN_TYPE);
            row.setDimensionKey(row.getFinTypeCode());
            row.setDimensionName(row.getFinTypeDisplay());
        }
    }

    /**
     * 从 cachedChargeRows 按 DEPARTMENT / FEE_CATEGORY / ITEM / PATIENT 分桶净汇总。
     *
     * <p>{@code DEPARTMENT}：数量列写入结算人次（仅已结链路；待结算不计；一人归属净售价最大开立科室），
     * 禁止再累加收费行 {@code quantityValue}。金额仍随筛选含待结。其它维仍累加带符号数量。</p>
     *
     * @param dimension      已规范化非 FIN_TYPE 维度
     * @param query          须含 cachedChargeRows
     * @param pricingContext 已预载批号进价上下文；可为 null
     * @return 分维汇总行
     */
    private List<FeeDetailReportSummaryRowDto> assembleCachedChargeRowDimensionRows(
        String dimension,
        OutpatientFeeDetailPageQuery query,
        CachedRowPurchasePricingContext pricingContext) {
        List<FeeDetailReportSummaryRowDto> result = new ArrayList<>();
        List<OutpatientFeeDetailChargeRowQueryModel> cachedRows = null;
        // 取 summarize 已物化的候选收费行
        if (query != null) {
            cachedRows = query.getCachedChargeRows();
        }
        // 无缓存候选行 → 空表（域层 summarize 未物化时不应静默再扫全窗）
        if (cachedRows == null || cachedRows.isEmpty()) {
            return result;
        }
        // Pre：批量进价（chargeItemId → 未带符号行进价；调用方已一次 load，禁止本方法内再查）
        Map<Long, BigDecimal> purchaseByChargeItemId = Map.of();
        if (pricingContext != null && pricingContext.purchaseAmountByChargeItemId != null) {
            purchaseByChargeItemId = pricingContext.purchaseAmountByChargeItemId;
        }
        // Pre：科室 / 品规 / 患者展示名批量预取
        Map<Long, String> orgNameById = Map.of();
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey = Map.of();
        Map<Long, String> patientNameById = Map.of();
        boolean departmentDimension =
            FeeDetailReportConstants.SUMMARY_DIMENSION_DEPARTMENT.equals(dimension);
        // 品目维标记：用于记录区分码与同名追加
        boolean itemDimension = FeeDetailReportConstants.SUMMARY_DIMENSION_ITEM.equals(dimension);
        // 科室维：批量预取开立科室名；人次按桶内 personKey 净售价聚合
        if (departmentDimension) {
            orgNameById = this.loadOrganizationNamesForCachedRows(cachedRows);
        // 品目维：复用进价上下文中的产品 Map，避免二次 loadAsMap
        } else if (FeeDetailReportConstants.SUMMARY_DIMENSION_ITEM.equals(dimension)) {
            if (pricingContext != null && pricingContext.productByCompositeKey != null) {
                productByCompositeKey = pricingContext.productByCompositeKey;
            }
            if (productByCompositeKey.isEmpty()) {
                productByCompositeKey = this.loadProductDisplayMapForCachedRows(cachedRows);
            }
        // 患者维：批量预取患者姓名
        } else if (FeeDetailReportConstants.SUMMARY_DIMENSION_PATIENT.equals(dimension)) {
            patientNameById = this.loadPatientNamesForCachedRows(cachedRows);
        }
        Map<String, FeeDetailReportSummaryRowDto> mergedByKey = new LinkedHashMap<>();
        // PATIENT：支付头优惠按 paymentId 归到就诊桶（不摊到收费行；各行之和=页脚）
        boolean patientDimension =
            FeeDetailReportConstants.SUMMARY_DIMENSION_PATIENT.equals(dimension);
        Map<Long, String> patientDiscountBucketByPaymentId = new HashMap<>();
        Map<String, BigDecimal> patientSignedDiscountByBucket = new HashMap<>();
        // 品目维：分桶键 → 同名区分码（产品编码），仅在同名多品规时用于追加展示名
        Map<String, String> itemCodeByBucketKey = new HashMap<>();
        // 科室维专用：personKey → (bucketKey → 净售价)；一次扫行直建，禁止 bucket↔person 翻转
        Map<String, Map<String, BigDecimal>> netSaleByBucketByPerson = new HashMap<>();
        // Asm：按 payment 链路行展开，售价/进价同符号口径
        for (OutpatientFeeDetailChargeRowQueryModel chargeRow : cachedRows) {
            // 缺收费事实的链路行不参与分桶
            if (chargeRow == null || chargeRow.getChargeItem() == null) {
                continue;
            }
            ChargeItem chargeItem = chargeRow.getChargeItem();
            // 子项账单不进费用明细报表分桶（只认父行）
            if (chargeItem.getParentId() != null) {
                continue;
            }
            String bucketKey = this.resolveDimensionBucketKey(
                dimension, chargeItem, chargeRow.getPaymentContext());
            // ITEM 既无产品锚点也无定价行时跳过脏行；其它维 resolve 已回落 UNKNOWN
            if (bucketKey == null) {
                continue;
            }
            FeeDetailReportSummaryRowDto row = mergedByKey.get(bucketKey);
            // 首次命中该分桶键：建行并写入维度展示名
            if (row == null) {
                row = this.createDimensionSummaryRow(
                    dimension, bucketKey, chargeItem, orgNameById, productByCompositeKey, patientNameById);
                mergedByKey.put(bucketKey, row);
                // 品目维：记下产品区分码，供同名多品规时追加
                if (itemDimension) {
                    itemCodeByBucketKey.put(
                        bucketKey, this.resolveItemDisambiguationCode(chargeItem, productByCompositeKey));
                }
            }
            BigDecimal saleRaw = MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice());
            BigDecimal signedSale = this.applyPaymentSign(saleRaw, chargeRow.getPaymentContext());
            BigDecimal purchaseRaw = BigDecimal.ZERO;
            // 有 chargeItemId 时取批量进价，缺映射按 0
            if (chargeItem.getId() != null) {
                BigDecimal mappedPurchase = purchaseByChargeItemId.get(chargeItem.getId());
                // 命中历史进价则覆盖默认 0
                if (mappedPurchase != null) {
                    purchaseRaw = mappedPurchase;
                }
            }
            BigDecimal signedPurchase = this.applyPaymentSign(purchaseRaw, chargeRow.getPaymentContext());
            // 非 FIN_TYPE：累加售价/进价（金额仍随结算状态筛选，可含待结）
            this.addSaleAndPurchase(row, signedSale, signedPurchase);
            // PATIENT：结算日期=就诊桶内最大 bill_date；优惠按支付头归本就诊（退费取负）
            if (patientDimension) {
                this.trackMaxSettlementTimeFromPayment(row, chargeRow.getPaymentContext());
                this.accumulatePatientBucketDiscount(
                    bucketKey,
                    chargeRow.getPaymentContext(),
                    patientDiscountBucketByPaymentId,
                    patientSignedDiscountByBucket);
            }
            // 科室维：仅已结链路进人次桶；待结算禁止计入结算人次
            if (departmentDimension) {
                // 待结算等非已结态：金额已加，人次跳过
                if (this.isSettlementPersonTimesEligible(chargeItem)) {
                    String personKey =
                        this.resolveSettlementPersonKey(chargeItem, chargeRow.getPaymentContext());
                    // 无人次键的脏行仍计金额，不计人次
                    if (personKey != null) {
                        Map<String, BigDecimal> netByBucket = netSaleByBucketByPerson.get(personKey);
                        if (netByBucket == null) {
                            netByBucket = new HashMap<>();
                            netSaleByBucketByPerson.put(personKey, netByBucket);
                        }
                        BigDecimal existingNet =
                            MonetaryAmountSupport.nullToZero(netByBucket.get(bucketKey));
                        netByBucket.put(
                            bucketKey,
                            MonetaryAmountSupport.scaleCalc(existingNet.add(signedSale)));
                    }
                }
            } else {
                this.addSignedQuantity(row, chargeItem.getQuantityValue(), chargeRow.getPaymentContext());
            }
        }
        // Asm：科室维回填结算人次（一人一科归属，各科加总=页脚）
        if (departmentDimension) {
            this.fillDepartmentSettlementPersonTimes(mergedByKey, netSaleByBucketByPerson);
        }
        // Asm：只有真实 paymentId 才写就诊优惠；住院合成上下文无支付单，禁止写成 0 冒充无优惠
        if (patientDimension && !patientDiscountBucketByPaymentId.isEmpty()) {
            this.applyPatientBucketDiscount(mergedByKey, patientSignedDiscountByBucket);
        }
        // Asm：过滤收退完全抵消的全 0 行（置于同名消歧之前，避免已归零行触发不必要后缀）
        mergedByKey.entrySet().removeIf(entry -> this.isZeroSummaryRow(entry.getValue()));
        // Asm：品目维同名不同品规时追加区分码，避免多行同名分不清
        if (itemDimension) {
            this.disambiguateItemDimensionNames(mergedByKey, itemCodeByBucketKey);
        }
        result.addAll(mergedByKey.values());
        return result;
    }

    /**
     * 判断汇总行是否收退完全抵消（数量、进价、售价、优惠均为 0）。
     *
     * <p>按患者且本行仍有支付头优惠时保留，避免整单抹零被当成空行丢掉。</p>
     *
     * @param row 汇总行
     * @return true=全 0 行，过滤不展示
     */
    private boolean isZeroSummaryRow(FeeDetailReportSummaryRowDto row) {
        // 空行不展示
        if (row == null) {
            return true;
        }
        boolean qtyZero =
            MonetaryAmountSupport.nullToZero(row.getQuantityTotal()).compareTo(BigDecimal.ZERO) == 0;
        boolean purchaseZero =
            MonetaryAmountSupport.nullToZero(row.getPurchaseAmountTotal()).compareTo(BigDecimal.ZERO) == 0;
        boolean saleZero =
            MonetaryAmountSupport.nullToZero(row.getSaleAmountTotal()).compareTo(BigDecimal.ZERO) == 0;
        boolean discountZero =
            MonetaryAmountSupport.nullToZero(row.getDiscountAmount()).compareTo(BigDecimal.ZERO) == 0;
        return qtyZero && purchaseZero && saleZero && discountZero;
    }

    /**
     * 按患者：同一 payment 的优惠只计入其就诊桶一次（退费取负）。
     *
     * @param bucketKey               就诊分桶键
     * @param context                 支付读上下文；可空
     * @param bucketByPaymentId       paymentId → 已归属桶；防跨行重复加
     * @param signedDiscountByBucket  桶 → 带符号优惠
     */
    private void accumulatePatientBucketDiscount(
        String bucketKey,
        OutpatientFeeDetailPaymentContextQueryModel context,
        Map<Long, String> bucketByPaymentId,
        Map<String, BigDecimal> signedDiscountByBucket) {
        // 无支付单（住院合成上下文）或无分桶键：无法按就诊归优惠
        if (context == null || context.getPaymentId() == null || bucketKey == null) {
            return;
        }
        // 同一支付单只计一次，禁止按收费行把整单优惠加多次
        if (bucketByPaymentId.containsKey(context.getPaymentId())) {
            return;
        }
        bucketByPaymentId.put(context.getPaymentId(), bucketKey);
        BigDecimal absDiscount =
            MonetaryAmountSupport.nullToZero(context.getCashierDiscountAmount()).abs();
        BigDecimal signedDiscount = MonetaryAmountSupport.scaleCalc(absDiscount);
        // 退费 payment 优惠冲减，与页脚同符号
        if (Boolean.TRUE.equals(context.getRefundPayment())) {
            signedDiscount = MonetaryAmountSupport.applySignAtCalcScale(absDiscount, new BigDecimal("-1"));
        }
        BigDecimal existing = signedDiscountByBucket.get(bucketKey);
        // 该就诊桶第一次计入优惠
        if (existing == null) {
            existing = BigDecimal.ZERO;
        }
        signedDiscountByBucket.put(bucketKey, existing.add(signedDiscount));
    }

    /**
     * 把就诊桶优惠写到汇总行，并回填实收（售价合计 − 优惠）。
     *
     * @param mergedByKey             桶 → 行
     * @param signedDiscountByBucket  桶 → 带符号优惠；可空
     */
    private void applyPatientBucketDiscount(
        Map<String, FeeDetailReportSummaryRowDto> mergedByKey,
        Map<String, BigDecimal> signedDiscountByBucket) {
        // 无汇总行则无需回填
        if (mergedByKey == null || mergedByKey.isEmpty()) {
            return;
        }
        // 逐就诊桶写优惠，实收=售价−优惠
        for (Map.Entry<String, FeeDetailReportSummaryRowDto> entry : mergedByKey.entrySet()) {
            FeeDetailReportSummaryRowDto row = entry.getValue();
            // 空行跳过，避免 NPE
            if (row == null) {
                continue;
            }
            BigDecimal signed = BigDecimal.ZERO;
            // 本桶没有支付单优惠时按 0，保证按患者列可直接求和
            if (signedDiscountByBucket != null) {
                BigDecimal mapped = signedDiscountByBucket.get(entry.getKey());
                if (mapped != null) {
                    signed = mapped;
                }
            }
            BigDecimal discount = MonetaryAmountSupport.scaleSettle(signed);
            row.setDiscountAmount(discount);
            BigDecimal sale = MonetaryAmountSupport.scaleSettle(
                MonetaryAmountSupport.nullToZero(row.getSaleAmountTotal()));
            row.setActualReceivedAmount(MonetaryAmountSupport.scaleSettle(sale.subtract(discount)));
        }
    }

    /**
     * 非按患者汇总导出末行：抄页面页脚售价/优惠/实收。按患者各行已带优惠，不再追加，避免 Excel 求和双计。
     *
     * @param rows   导出行；按患者或空则不追加
     * @param footer 页面页脚；可空
     */
    public void appendNonPatientSummaryFooterExportRow(
        List<FeeDetailReportSummaryRowDto> rows,
        FeeDetailReportSummaryFooterDto footer) {
        // 空表只出表头，不追加合计
        if (rows == null || rows.isEmpty()) {
            return;
        }
        FeeDetailReportSummaryRowDto first = rows.get(0);
        // 按患者各行已带优惠，再追加合计会使 Excel 对优惠列求和双计
        if (first != null
            && FeeDetailReportConstants.SUMMARY_DIMENSION_PATIENT.equals(first.getSummaryDimension())) {
            return;
        }
        rows.add(this.toSummaryFooterExportRow(footer));
    }

    /**
     * 汇总导出合计行：维度名「合计」，金额抄页脚。
     *
     * @param footer 页面页脚；可空则只留标题
     * @return 合计行
     */
    private FeeDetailReportSummaryRowDto toSummaryFooterExportRow(FeeDetailReportSummaryFooterDto footer) {
        FeeDetailReportSummaryRowDto row = new FeeDetailReportSummaryRowDto();
        row.setDimensionName("合计");
        // 页脚缺失时只留合计标题，金额留空
        if (footer == null) {
            return row;
        }
        row.setQuantityTotal(footer.getQuantityTotal());
        row.setPurchaseAmountTotal(footer.getPurchaseAmountTotal());
        row.setSaleAmountTotal(footer.getSaleAmountTotal());
        BigDecimal discount = MonetaryAmountSupport.scaleSettle(
            MonetaryAmountSupport.nullToZero(footer.getDiscountAmountTotal()));
        row.setDiscountAmount(discount);
        BigDecimal sale = MonetaryAmountSupport.scaleSettle(
            MonetaryAmountSupport.nullToZero(footer.getSaleAmountTotal()));
        row.setActualReceivedAmount(MonetaryAmountSupport.scaleSettle(sale.subtract(discount)));
        return row;
    }

    /**
     * 结算人次是否纳入该收费行：仅已结 / 退费中 / 已退；待结算一律排除。
     *
     * @param chargeItem 收费行
     * @return true=可计结算人次
     */
    private boolean isSettlementPersonTimesEligible(ChargeItem chargeItem) {
        if (chargeItem == null) {
            return false;
        }
        String statusEnum = chargeItem.getStatusEnum();
        // 已结算：计人次
        if (ChargeItemStatus.SETTLED.getCode().equals(statusEnum)) {
            return true;
        }
        // 退费中/已退：冲减净额，须参与以免虚增
        if (ChargeItemStatus.REFUNDING.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.REFUNDED.getCode().equals(statusEnum)) {
            return true;
        }
        // 待结算及其它态：懂「结算人次」——没结的不算
        return false;
    }

    /**
     * 解析结算人次去重键：优先患者，其次就诊，再次支付流水；皆空返回 null（不计人次）。
     *
     * @param chargeItem     收费行（patientId / encounterId 回落）
     * @param paymentContext payment 上下文；可为 null
     * @return 人次键；无法解析时 null
     */
    private String resolveSettlementPersonKey(
        ChargeItem chargeItem,
        OutpatientFeeDetailPaymentContextQueryModel paymentContext) {
        // Pre：患者主键优先（结算人次=结算患者数）
        if (chargeItem != null && chargeItem.getPatientId() != null) {
            return "PT:" + chargeItem.getPatientId();
        }
        // Pre：payment 就诊回落
        if (paymentContext != null && paymentContext.getEncounterId() != null) {
            return "E:" + paymentContext.getEncounterId();
        }
        // Pre：收费行就诊回落
        if (chargeItem != null && chargeItem.getEncounterId() != null) {
            return "E:" + chargeItem.getEncounterId();
        }
        // Pre：无患者/就诊时以单笔结算 payment 计 1 人次
        if (paymentContext != null && paymentContext.getPaymentId() != null) {
            return "P:" + paymentContext.getPaymentId();
        }
        return null;
    }

    /**
     * 按科室回填结算人次：全窗净售价 &gt; 0 的患者，归属其已结净售价最大的开立科室（一人只计一科）。
     *
     * <p>保证各科行加总 = {@link #countGlobalSettlementPersonTimes} 页脚，禁止跨科重复与待结混入。
     * 入参已是 person→科净售价，就地选最大科，禁止再拷贝翻转。</p>
     *
     * @param mergedByKey              科室分桶汇总行
     * @param netSaleByBucketByPerson  personKey → (bucketKey → 已结净售价)
     */
    private void fillDepartmentSettlementPersonTimes(
        Map<String, FeeDetailReportSummaryRowDto> mergedByKey,
        Map<String, Map<String, BigDecimal>> netSaleByBucketByPerson) {
        if (mergedByKey == null || mergedByKey.isEmpty()) {
            return;
        }
        // Pre：各科人次先清零（仅金额有值的科也可能人次为 0）
        for (FeeDetailReportSummaryRowDto row : mergedByKey.values()) {
            if (row != null) {
                row.setQuantityTotal(MonetaryAmountSupport.scaleCalc(BigDecimal.ZERO));
            }
        }
        // 无已结人次 → 全 0
        if (netSaleByBucketByPerson == null || netSaleByBucketByPerson.isEmpty()) {
            return;
        }
        Map<String, Integer> personTimesByBucket = new HashMap<>();
        // Loop：全窗净售价 > 0 的患者归属净售价最大的开立科室（就地，无二次 Map）
        for (Map.Entry<String, Map<String, BigDecimal>> personEntry : netSaleByBucketByPerson.entrySet()) {
            Map<String, BigDecimal> netByBucket = personEntry.getValue();
            if (netByBucket == null || netByBucket.isEmpty()) {
                continue;
            }
            BigDecimal totalNet = BigDecimal.ZERO;
            String bestBucketKey = null;
            BigDecimal bestNet = null;
            for (Map.Entry<String, BigDecimal> bucketNetEntry : netByBucket.entrySet()) {
                BigDecimal deptNet = MonetaryAmountSupport.nullToZero(bucketNetEntry.getValue());
                totalNet = totalNet.add(deptNet);
                // 首次或更大净售价 → 更新归属科（并列取先出现的开立科室）
                if (bestNet == null || deptNet.compareTo(bestNet) > 0) {
                    bestNet = deptNet;
                    bestBucketKey = bucketNetEntry.getKey();
                }
            }
            // 全退/净额 ≤ 0：不计结算人次
            if (totalNet.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            // 无归属科（脏数据）跳过
            if (bestBucketKey == null) {
                continue;
            }
            Integer existing = personTimesByBucket.get(bestBucketKey);
            if (existing == null) {
                existing = 0;
            }
            personTimesByBucket.put(bestBucketKey, existing + 1);
        }
        // Asm：写回各科行
        for (Map.Entry<String, FeeDetailReportSummaryRowDto> entry : mergedByKey.entrySet()) {
            FeeDetailReportSummaryRowDto row = entry.getValue();
            if (row == null) {
                continue;
            }
            Integer personTimes = personTimesByBucket.get(entry.getKey());
            if (personTimes == null) {
                personTimes = 0;
            }
            row.setQuantityTotal(MonetaryAmountSupport.scaleCalc(BigDecimal.valueOf(personTimes)));
        }
    }

    /**
     * 全窗结算人次：仅已结链路；跨开立科室对患者去重；净售价 &gt; 0 计 1。
     *
     * @param cachedRows summarize 已物化的收费链路行；空则 0
     * @return 去重后的结算人次（与各科归属加总一致）
     */
    private int countGlobalSettlementPersonTimes(List<OutpatientFeeDetailChargeRowQueryModel> cachedRows) {
        // 无候选行 → 人次 0
        if (cachedRows == null || cachedRows.isEmpty()) {
            return 0;
        }
        Map<String, BigDecimal> netSaleByPerson = new LinkedHashMap<>();
        for (OutpatientFeeDetailChargeRowQueryModel chargeRow : cachedRows) {
            // 缺收费事实的链路行不参与人次
            if (chargeRow == null || chargeRow.getChargeItem() == null) {
                continue;
            }
            ChargeItem chargeItem = chargeRow.getChargeItem();
            // 子项账单不进费用明细人次（只认父行）
            if (chargeItem.getParentId() != null) {
                continue;
            }
            // 待结算禁止计入结算人次
            if (!this.isSettlementPersonTimesEligible(chargeItem)) {
                continue;
            }
            String personKey = this.resolveSettlementPersonKey(chargeItem, chargeRow.getPaymentContext());
            // 无人次键的脏行不计
            if (personKey == null) {
                continue;
            }
            BigDecimal saleRaw = MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice());
            BigDecimal signedSale = this.applyPaymentSign(saleRaw, chargeRow.getPaymentContext());
            BigDecimal existingNet = MonetaryAmountSupport.nullToZero(netSaleByPerson.get(personKey));
            netSaleByPerson.put(personKey, MonetaryAmountSupport.scaleCalc(existingNet.add(signedSale)));
        }
        return this.countPositiveNetPersonTimes(netSaleByPerson);
    }

    /**
     * 统计净售价 &gt; 0 的 personKey 个数。
     *
     * @param netSaleByPerson personKey → 净售价；可为 null
     * @return 正净额人次
     */
    private int countPositiveNetPersonTimes(Map<String, BigDecimal> netSaleByPerson) {
        // 空桶 → 0
        if (netSaleByPerson == null || netSaleByPerson.isEmpty()) {
            return 0;
        }
        int personTimes = 0;
        for (BigDecimal netSale : netSaleByPerson.values()) {
            // 全退或净额 ≤ 0 不计结算人次
            if (netSale != null && netSale.compareTo(BigDecimal.ZERO) > 0) {
                personTimes++;
            }
        }
        return personTimes;
    }

    /**
     * 解析分桶键；ITEM 无 definition 返回 null（跳过）；科室/大类脏数据回落 UNKNOWN。
     *
     * <p>PATIENT 按就诊 encounterId 分桶（AS-RPT-008 BR-RPT-OFD-010）：同一就诊在查询窗内的跨日收退
     * 合并为一行，与项目检索叠加时也只出一个就诊一行，不再按结算日拆行。</p>
     *
     * @param dimension      汇总维
     * @param chargeItem     收费行
     * @param paymentContext payment 上下文（当前分桶不使用；保留与调用方签名一致）
     * @return 分桶键；ITEM 缺锚点时 null
     */
    private String resolveDimensionBucketKey(
        String dimension,
        ChargeItem chargeItem,
        OutpatientFeeDetailPaymentContextQueryModel paymentContext) {
        // 科室维：按开立科室 id 分桶
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_DEPARTMENT.equals(dimension)) {
            // 无开立科室回落 UNKNOWN，避免脏行整单失败
            if (chargeItem.getRequestingOrgId() == null) {
                return FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY;
            }
            return String.valueOf(chargeItem.getRequestingOrgId());
        }
        // 费用大类维：按 service_table 归类分桶
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_FEE_CATEGORY.equals(dimension)) {
            String feeCategory = this.resolveFeeCategoryCodeOrUnknown(chargeItem.getServiceTable());
            return feeCategory;
        }
        // 品目维：按「产品 + 销售单价」分桶，同品规同价合并，调价分行
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_ITEM.equals(dimension)) {
            return this.resolveItemBucketKey(chargeItem);
        }
        // 患者维：一个就诊一行（encounterId），窗内跨日收退合并；无就诊回落 UNKNOWN
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_PATIENT.equals(dimension)) {
            if (chargeItem.getEncounterId() == null) {
                return FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY;
            }
            return String.valueOf(chargeItem.getEncounterId());
        }
        return FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY;
    }

    /**
     * 品目维分桶键：同一产品锚点（product_table + product_id）且同销售单价合并为一行。
     *
     * <p>原按定价行 definitionId 分桶，同一品规因多条定价行被拆成同名多行；改为产品锚点后同品规合并，
     * 销售单价入键使行内单价唯一，汇总「售价单价」列仍可展示。无产品锚点的脏行回落定价行。</p>
     *
     * @param chargeItem 收费行（父行）
     * @return 分桶键；既无产品锚点也无定价行时 null（跳过）
     */
    private String resolveItemBucketKey(ChargeItem chargeItem) {
        String anchor = null;
        ProductDefinitionBatchLookup lookup = ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
        // 有产品锚点：同品规不论调价几次都归同一桶
        if (lookup != null
            && StringUtils.isNotEmpty(lookup.getProductTableName())
            && lookup.getProductDefinitionId() != null) {
            anchor = "P:" + lookup.getProductTableName().trim() + ":" + lookup.getProductDefinitionId();
        }
        // 无产品锚点：回落定价行，无定价行则跳过
        if (anchor == null) {
            if (chargeItem.getDefinitionId() == null) {
                return null;
            }
            anchor = "D:" + chargeItem.getDefinitionId();
        }
        // 销售单价入键：同价合并、调价分行，保证单价列唯一
        String unitKey = "-";
        if (chargeItem.getUnitPrice() != null) {
            unitKey = MonetaryAmountSupport.scaleCalc(chargeItem.getUnitPrice()).stripTrailingZeros().toPlainString();
        }
        return anchor + "|U:" + unitKey;
    }

    /**
     * 解析品目维同名区分码：优先产品编码（bus_no），缺省回落产品主键。
     *
     * @param chargeItem            收费行（取产品锚点）
     * @param productByCompositeKey 产品展示 Map；可为空
     * @return 区分码；无产品锚点时 null
     */
    private String resolveItemDisambiguationCode(
        ChargeItem chargeItem,
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey) {
        ProductDefinitionBatchLookup lookup = ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
        // 无产品锚点：无法给出区分码，调用方保持原名
        if (lookup == null || lookup.getProductDefinitionId() == null) {
            return null;
        }
        String busNo = null;
        // 有预取产品：优先取编码，便于用户按编码辨认同名品规
        if (productByCompositeKey != null && !productByCompositeKey.isEmpty()) {
            String compositeKey = ProductDefinitionKeyUtil.buildCompositeKey(
                lookup.getProductTableName(), lookup.getProductDefinitionId());
            // 复合键可拼出：到预取 Map 中取产品展示
            if (StringUtils.isNotEmpty(compositeKey)) {
                ProductDefinitionDisplayDto product = productByCompositeKey.get(compositeKey);
                // 产品存在：取其编码
                if (product != null) {
                    busNo = product.getProductBusNo();
                }
            }
        }
        // 编码缺失：回落产品主键，保证仍可区分
        if (StringUtils.isEmpty(busNo)) {
            return String.valueOf(lookup.getProductDefinitionId());
        }
        return busNo.trim();
    }

    /**
     * 品目维同名区分：同一展示名对应多个不同品规时，在名称后附区分码。
     *
     * <p>同品规同售价已在分桶阶段合并；这里只处理「名称相同、品规不同」（如两个品规同名），
     * 避免用户看到多行同名却分不清是哪一个。</p>
     *
     * @param mergedByKey     分桶键 → 汇总行
     * @param codeByBucketKey 分桶键 → 区分码；缺失则不追加
     */
    private void disambiguateItemDimensionNames(
        Map<String, FeeDetailReportSummaryRowDto> mergedByKey,
        Map<String, String> codeByBucketKey) {
        // 空分桶无需处理
        if (mergedByKey == null || mergedByKey.isEmpty()) {
            return;
        }
        // 先统计每个展示名出现的行数
        Map<String, Integer> nameCount = new HashMap<>();
        for (FeeDetailReportSummaryRowDto row : mergedByKey.values()) {
            // 有展示名的行才参与同名统计
            if (row != null && row.getDimensionName() != null) {
                nameCount.merge(row.getDimensionName(), 1, Integer::sum);
            }
        }
        // 逐行检查：仅同名多品规的行需要追加区分码
        for (Map.Entry<String, FeeDetailReportSummaryRowDto> entry : mergedByKey.entrySet()) {
            FeeDetailReportSummaryRowDto row = entry.getValue();
            // 缺展示名的脏行跳过
            if (row == null || row.getDimensionName() == null) {
                continue;
            }
            // 展示名唯一：无需区分
            if (nameCount.get(row.getDimensionName()) <= 1) {
                continue;
            }
            String code = codeByBucketKey.get(entry.getKey());
            // 无区分码：保持原名（极少见的脏行）
            if (StringUtils.isEmpty(code)) {
                continue;
            }
            row.setDimensionName(row.getDimensionName() + "（" + code + "）");
        }
    }

    /**
     * service_table → 费用大类 code；无法归类回落 UNKNOWN（汇总不因脏行整单失败）。
     *
     * @param serviceTable ChargeItem.service_table
     * @return 大类 code 或 UNKNOWN
     */
    private String resolveFeeCategoryCodeOrUnknown(String serviceTable) {
        // 空 service_table 无法归类 → UNKNOWN
        if (StringUtils.isEmpty(serviceTable)) {
            return FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY;
        }
        String normalized = serviceTable.trim();
        // 药品申请/发药 → 药品大类
        if (TableNameConstants.MED_MEDICATION_REQUEST.equals(normalized)
            || TableNameConstants.MED_MEDICATION_DISPENSE.equals(normalized)) {
            return OutpatientFeeDetailConstants.FEE_CATEGORY_MEDICATION;
        }
        // 诊疗服务申请 → 诊疗大类
        if (TableNameConstants.WKF_SERVICE_REQUEST.equals(normalized)) {
            return OutpatientFeeDetailConstants.FEE_CATEGORY_ACTIVITY;
        }
        // 耗材申请/发货 → 耗材大类
        if (TableNameConstants.WKF_DEVICE_REQUEST.equals(normalized)
            || TableNameConstants.WKF_DEVICE_DISPENSE.equals(normalized)) {
            return OutpatientFeeDetailConstants.FEE_CATEGORY_DEVICE;
        }
        // 挂号医疗服务 → 挂号大类
        if (TableNameConstants.ADM_HEALTHCARE_SERVICE.equals(normalized)) {
            return OutpatientFeeDetailConstants.FEE_CATEGORY_REGISTER;
        }
        return FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY;
    }

    /**
     * 新建分维汇总行并写入维度展示名。
     *
     * @param dimension              汇总维
     * @param bucketKey              分桶键
     * @param chargeItem             首行收费事实（ITEM 取产品锚点）
     * @param orgNameById            科室 id → 名称
     * @param productByCompositeKey  产品复合键 → 展示
     * @param patientNameById        患者 id → 姓名
     * @return 已初始化金额为 0 的汇总行
     */
    private FeeDetailReportSummaryRowDto createDimensionSummaryRow(
        String dimension,
        String bucketKey,
        ChargeItem chargeItem,
        Map<Long, String> orgNameById,
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey,
        Map<Long, String> patientNameById) {
        FeeDetailReportSummaryRowDto row = new FeeDetailReportSummaryRowDto();
        row.setSummaryDimension(dimension);
        row.setDimensionKey(bucketKey);
        row.setDimensionName(
            this.resolveDimensionDisplayName(
                dimension, bucketKey, chargeItem, orgNameById, productByCompositeKey, patientNameById));
        this.initAmountZeros(row);
        return row;
    }

    /**
     * 解析维度展示名。
     *
     * @param dimension             汇总维
     * @param bucketKey             分桶键
     * @param chargeItem            收费行（ITEM 取产品）
     * @param orgNameById           科室名
     * @param productByCompositeKey 产品展示
     * @param patientNameById       患者姓名
     * @return 非空展示名
     */
    private String resolveDimensionDisplayName(
        String dimension,
        String bucketKey,
        ChargeItem chargeItem,
        Map<Long, String> orgNameById,
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey,
        Map<Long, String> patientNameById) {
        // 科室维：优先组织名称，缺省回落键或「未知科室」
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_DEPARTMENT.equals(dimension)) {
            // UNKNOWN 键用固定「未知科室」文案
            if (FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY.equals(bucketKey)) {
                return FeeDetailReportConstants.UNKNOWN_DEPARTMENT_DISPLAY;
            }
            // 有开立科室且已预取名称时取组织名
            if (chargeItem.getRequestingOrgId() != null && orgNameById != null) {
                String orgName = orgNameById.get(chargeItem.getRequestingOrgId());
                // 名称非空则作为展示，避免空白格
                if (StringUtils.isNotEmpty(orgName)) {
                    return orgName;
                }
            }
            return bucketKey;
        }
        // 费用大类维：code → 中文标签
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_FEE_CATEGORY.equals(dimension)) {
            return this.resolveFeeCategoryLabel(bucketKey);
        }
        // 品目维：优先品规名，缺省回落分桶键
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_ITEM.equals(dimension)) {
            String productName = this.resolveProductDisplayName(chargeItem, productByCompositeKey);
            // 解析到品规名则展示名，否则用分桶键
            if (StringUtils.isNotEmpty(productName)) {
                return productName;
            }
            return bucketKey;
        }
        // 患者维：优先姓名，缺省回落「未指定患者」或键
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_PATIENT.equals(dimension)) {
            if (FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY.equals(bucketKey)) {
                return FeeDetailReportConstants.UNKNOWN_PATIENT_DISPLAY;
            }
            if (chargeItem.getPatientId() != null && patientNameById != null) {
                String patientName = patientNameById.get(chargeItem.getPatientId());
                if (StringUtils.isNotEmpty(patientName)) {
                    return patientName;
                }
            }
            return bucketKey;
        }
        return bucketKey;
    }

    /**
     * 费用大类 code → 展示文案（与 OutpatientFeeDetailAssembler 同口径）。
     *
     * @param feeCategoryCode 大类 code 或 UNKNOWN
     * @return 展示名
     */
    private String resolveFeeCategoryLabel(String feeCategoryCode) {
        // 药品大类标签
        if (OutpatientFeeDetailConstants.FEE_CATEGORY_MEDICATION.equals(feeCategoryCode)) {
            return OutpatientFeeDetailConstants.FEE_CATEGORY_MEDICATION_LABEL;
        }
        // 诊疗大类标签
        if (OutpatientFeeDetailConstants.FEE_CATEGORY_ACTIVITY.equals(feeCategoryCode)) {
            return OutpatientFeeDetailConstants.FEE_CATEGORY_ACTIVITY_LABEL;
        }
        // 耗材大类标签
        if (OutpatientFeeDetailConstants.FEE_CATEGORY_DEVICE.equals(feeCategoryCode)) {
            return OutpatientFeeDetailConstants.FEE_CATEGORY_DEVICE_LABEL;
        }
        // 挂号大类标签
        if (OutpatientFeeDetailConstants.FEE_CATEGORY_REGISTER.equals(feeCategoryCode)) {
            return OutpatientFeeDetailConstants.FEE_CATEGORY_REGISTER_LABEL;
        }
        return FeeDetailReportConstants.UNKNOWN_FEE_CATEGORY_DISPLAY;
    }

    /**
     * 从产品 Map 解析品规展示名。
     *
     * @param chargeItem            收费行
     * @param productByCompositeKey 产品展示 Map
     * @return 产品名；无法解析时 null
     */
    private String resolveProductDisplayName(
        ChargeItem chargeItem,
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey) {
        // 无预取产品 Map 则无法展示品规名
        if (productByCompositeKey == null || productByCompositeKey.isEmpty()) {
            return null;
        }
        ProductDefinitionBatchLookup lookup =
            ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
        // 收费行缺产品锚点 → 无法查展示名
        if (lookup == null) {
            return null;
        }
        String compositeKey = ProductDefinitionKeyUtil.buildCompositeKey(
            lookup.getProductTableName(), lookup.getProductDefinitionId());
        // 复合键拼不出则无法命中 Map
        if (StringUtils.isEmpty(compositeKey)) {
            return null;
        }
        ProductDefinitionDisplayDto product = productByCompositeKey.get(compositeKey);
        // Map 未命中该品规
        if (product == null) {
            return null;
        }
        // 优先产品名，其次商品名
        if (StringUtils.isNotEmpty(product.getProductName())) {
            return product.getProductName();
        }
        return product.getMerchandiseName();
    }

    /**
     * 批量加载开立科室名称。
     *
     * @param cachedRows 缓存候选行
     * @return orgId → name
     */
    private Map<Long, String> loadOrganizationNamesForCachedRows(
        List<OutpatientFeeDetailChargeRowQueryModel> cachedRows) {
        LinkedHashSet<Long> orgIds = new LinkedHashSet<>();
        for (OutpatientFeeDetailChargeRowQueryModel chargeRow : cachedRows) {
            // 缺收费事实的链路行不收集科室
            if (chargeRow == null || chargeRow.getChargeItem() == null) {
                continue;
            }
            Long orgId = chargeRow.getChargeItem().getRequestingOrgId();
            // 仅收集有开立科室的 id
            if (orgId != null) {
                orgIds.add(orgId);
            }
        }
        // 本窗无科室锚点 → 空 Map，展示侧回落键
        if (orgIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = this.organizationQueryService.findOrganizationNamesByIds(orgIds);
        // 读侧返回 null 时按空 Map 处理，避免 NPE
        if (names == null) {
            return Map.of();
        }
        return names;
    }

    /**
     * 批量加载患者姓名（PATIENT 维展示）。
     *
     * @param cachedRows 缓存候选行
     * @return patientId → 姓名；无锚点时为空 Map
     */
    private Map<Long, String> loadPatientNamesForCachedRows(
        List<OutpatientFeeDetailChargeRowQueryModel> cachedRows) {
        LinkedHashSet<Long> patientIds = new LinkedHashSet<>();
        for (OutpatientFeeDetailChargeRowQueryModel chargeRow : cachedRows) {
            // 缺收费事实的链路行不收集患者
            if (chargeRow == null || chargeRow.getChargeItem() == null) {
                continue;
            }
            Long patientId = chargeRow.getChargeItem().getPatientId();
            // 仅收集有患者主键的 id
            if (patientId != null) {
                patientIds.add(patientId);
            }
        }
        // 本窗无患者锚点 → 空 Map，展示侧回落「未指定患者」
        if (patientIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = this.patientQueryService.findPatientNamesByIds(patientIds);
        // 读侧返回 null 时按空 Map 处理，避免 NPE
        if (names == null) {
            return Map.of();
        }
        return names;
    }

    /**
     * 批量加载品规展示 Map。
     *
     * @param cachedRows 缓存候选行
     * @return 复合键 → 展示 DTO
     */
    private Map<String, ProductDefinitionDisplayDto> loadProductDisplayMapForCachedRows(
        List<OutpatientFeeDetailChargeRowQueryModel> cachedRows) {
        LinkedHashSet<ProductDefinitionBatchLookup> lookups = new LinkedHashSet<>();
        for (OutpatientFeeDetailChargeRowQueryModel chargeRow : cachedRows) {
            // 缺收费事实的链路行不收集产品锚点
            if (chargeRow == null || chargeRow.getChargeItem() == null) {
                continue;
            }
            ProductDefinitionBatchLookup lookup =
                ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeRow.getChargeItem());
            // 有产品锚点才入批量查询集
            if (lookup != null) {
                lookups.add(lookup);
            }
        }
        // 本窗无品规锚点 → 空 Map
        if (lookups.isEmpty()) {
            return Map.of();
        }
        return this.productDefinitionDisplayTerminologyAssembler.loadAsMap(new ArrayList<>(lookups));
    }

    /**
     * 批量加载缓存收费行的批号进价与包装倍数（与明细 enrich 同路径）。
     *
     * @param cachedRows 缓存候选行
     * @return 进价行额 / 批号包装单价 / 包装倍数
     */
    private CachedRowPurchasePricingContext loadPurchasePricingContextFromCachedRows(
        List<OutpatientFeeDetailChargeRowQueryModel> cachedRows) {
        CachedRowPurchasePricingContext context = new CachedRowPurchasePricingContext();
        context.purchaseAmountByChargeItemId = Map.of();
        context.purchasePackageUnitByChargeItemId = Map.of();
        context.packageUnitRatioByChargeItemId = Map.of();
        context.alignedPurchaseDisplayUnitByChargeItemId = Map.of();
        if (cachedRows == null || cachedRows.isEmpty()) {
            return context;
        }
        Map<Long, ChargeItem> uniqueById = new LinkedHashMap<>();
        for (OutpatientFeeDetailChargeRowQueryModel chargeRow : cachedRows) {
            if (chargeRow == null || chargeRow.getChargeItem() == null
                || chargeRow.getChargeItem().getId() == null) {
                continue;
            }
            uniqueById.put(chargeRow.getChargeItem().getId(), chargeRow.getChargeItem());
        }
        if (uniqueById.isEmpty()) {
            return context;
        }
        List<ChargeItem> pricingChargeItems = new ArrayList<>(uniqueById.values());
        LinkedHashSet<ProductDefinitionBatchLookup> productLookups = new LinkedHashSet<>();
        for (ChargeItem chargeItem : pricingChargeItems) {
            ProductDefinitionBatchLookup lookup =
                ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
            if (lookup != null) {
                productLookups.add(lookup);
            }
        }
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey =
            this.productDefinitionDisplayTerminologyAssembler.loadAsMap(new ArrayList<>(productLookups));
        context.packageUnitRatioByChargeItemId =
            this.chargeItemPackageUnitRatioSupport.mapPackageUnitRatioByChargeItemId(
                pricingChargeItems, productByCompositeKey);
        context.purchasePackageUnitByChargeItemId =
            this.historicalChargeItemPurchasePriceSupport.computePurchaseUnitPriceByChargeItemId(
                pricingChargeItems);
        context.purchaseAmountByChargeItemId =
            this.historicalChargeItemPurchasePriceSupport.computePurchaseAmountFromUnitPrices(
                pricingChargeItems,
                context.purchasePackageUnitByChargeItemId,
                context.packageUnitRatioByChargeItemId,
                productByCompositeKey);
        context.productByCompositeKey = productByCompositeKey;
        context.alignedPurchaseDisplayUnitByChargeItemId =
            this.buildAlignedPurchaseDisplayUnitByChargeItemId(
                pricingChargeItems, context, productByCompositeKey);
        return context;
    }

    /**
     * 预计算 chargeItemId → 与操作单位对齐的展示进价单价（汇总品规维复用，禁止逐行再查批号）。
     *
     * @param pricingChargeItems    去重收费行
     * @param context               已含包装进价与倍数
     * @param productByCompositeKey 产品展示 Map
     * @return chargeItemId → 未带符号展示进价单价
     */
    private Map<Long, BigDecimal> buildAlignedPurchaseDisplayUnitByChargeItemId(
        List<ChargeItem> pricingChargeItems,
        CachedRowPurchasePricingContext context,
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey) {
        if (pricingChargeItems == null || pricingChargeItems.isEmpty() || context == null) {
            return Map.of();
        }
        Map<Long, BigDecimal> alignedByChargeItemId = new LinkedHashMap<>();
        for (ChargeItem chargeItem : pricingChargeItems) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            BigDecimal packageUnit = context.purchasePackageUnitByChargeItemId.get(chargeItem.getId());
            if (packageUnit == null) {
                continue;
            }
            BigDecimal ratio = null;
            if (context.packageUnitRatioByChargeItemId != null) {
                ratio = context.packageUnitRatioByChargeItemId.get(chargeItem.getId());
            }
            ProductDefinitionDisplayDto product = null;
            if (productByCompositeKey != null && !productByCompositeKey.isEmpty()) {
                ProductDefinitionBatchLookup lookup =
                    ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
                if (lookup != null
                    && lookup.getProductTableName() != null
                    && lookup.getProductDefinitionId() != null) {
                    String compositeKey = ProductDefinitionKeyUtil.buildCompositeKey(
                        lookup.getProductTableName(), lookup.getProductDefinitionId());
                    if (compositeKey != null) {
                        product = productByCompositeKey.get(compositeKey);
                    }
                }
            }
            BigDecimal displayUnit = this.chargeItemPackageUnitRatioSupport.toChargeAlignedPurchaseDisplayUnitPrice(
                packageUnit, ratio, chargeItem, product);
            if (displayUnit != null) {
                alignedByChargeItemId.put(chargeItem.getId(), displayUnit);
            }
        }
        return alignedByChargeItemId;
    }

    /**
     * 初始化数量/进价/售价列为 0（汇总行建桶时调用）。
     *
     * @param row 汇总行
     */
    private void initAmountZeros(FeeDetailReportSummaryRowDto row) {
        row.setQuantityTotal(MonetaryAmountSupport.scaleCalc(BigDecimal.ZERO));
        row.setPurchaseAmountTotal(MonetaryAmountSupport.scaleCalc(BigDecimal.ZERO));
        row.setSaleAmountTotal(MonetaryAmountSupport.scaleCalc(BigDecimal.ZERO));
    }

    /**
     * 查询是否带项目级检索（项目名称/编码、项目类别、费用大类）。
     *
     * <p>带这些检索时，PATIENT 行的金额只覆盖命中项目；而医保回执是整单口径，二者不可直接并列，
     * 由 Enricher 据此决定是否挂回执四列。</p>
     *
     * @param query 汇总查询；可空
     * @return true=至少一项项目级检索生效
     */
    private boolean hasItemLevelFilter(OutpatientFeeDetailPageQuery query) {
        if (query == null) {
            return false;
        }
        // 项目名称 / 编码关键字：检索到的只是一部分项目
        if (StringUtils.isNotEmpty(query.getProductNameKeyword())
            || StringUtils.isNotEmpty(query.getProductCodeKeyword())) {
            return true;
        }
        // 项目类别 / 费用大类多选：同样只覆盖一部分项目
        if (query.getSubCategoryCodes() != null && !query.getSubCategoryCodes().isEmpty()) {
            return true;
        }
        return query.getFeeCategoryCodes() != null && !query.getFeeCategoryCodes().isEmpty();
    }

    /**
     * PATIENT 维：用 payment.bill_date 刷新桶内最大结算时间（与报表日期筛选同轴，供列展示/导出）。
     *
     * @param row            汇总行
     * @param paymentContext payment 上下文；可空
     */
    private void trackMaxSettlementTimeFromPayment(
        FeeDetailReportSummaryRowDto row,
        OutpatientFeeDetailPaymentContextQueryModel paymentContext) {
        if (row == null || paymentContext == null || paymentContext.getBillDate() == null) {
            return;
        }
        LocalDateTime billDate = paymentContext.getBillDate();
        LocalDateTime current = row.getSettlementTime();
        // 首笔或更大 bill_date → 覆盖
        if (current == null || billDate.isAfter(current)) {
            row.setSettlementTime(billDate);
        }
    }

    /**
     * 累加售价/进价（行级 6 位刻度）。
     *
     * @param row      汇总行
     * @param sale     带符号售价增量
     * @param purchase 带符号进价增量
     */
    private void addSaleAndPurchase(
        FeeDetailReportSummaryRowDto row,
        BigDecimal sale,
        BigDecimal purchase) {
        BigDecimal saleTotal = MonetaryAmountSupport.nullToZero(sale);
        BigDecimal purchaseTotal = MonetaryAmountSupport.nullToZero(purchase);
        row.setSaleAmountTotal(MonetaryAmountSupport.scaleCalc(
            MonetaryAmountSupport.nullToZero(row.getSaleAmountTotal()).add(saleTotal)));
        row.setPurchaseAmountTotal(MonetaryAmountSupport.scaleCalc(
            MonetaryAmountSupport.nullToZero(row.getPurchaseAmountTotal()).add(purchaseTotal)));
    }

    /**
     * 累加带符号数量（与售价/进价同 payment 符号口径）。
     *
     * @param row            汇总行
     * @param quantity       收费行数量
     * @param paymentContext payment 上下文
     */
    private void addSignedQuantity(
        FeeDetailReportSummaryRowDto row,
        BigDecimal quantity,
        OutpatientFeeDetailPaymentContextQueryModel paymentContext) {
        BigDecimal signedQuantity = this.applyPaymentSign(
            MonetaryAmountSupport.nullToZero(quantity), paymentContext);
        row.setQuantityTotal(MonetaryAmountSupport.scaleCalc(
            MonetaryAmountSupport.nullToZero(row.getQuantityTotal()).add(signedQuantity)));
    }

    /**
     * 汇总行展示单价：与同桶明细一致，取批号进价 / 账单单价（禁止合计÷数量反推）。
     *
     * <p>仅品规维调用；{@code pricingContext} 须由调用方一次 {@link #loadPurchasePricingContextFromCachedRows} 预载。</p>
     *
     * @param rows               汇总行
     * @param dimension          汇总维（须为 ITEM）
     * @param query              须含 cachedChargeRows
     * @param pricingContext     已预载批号进价上下文；空则跳过
     */
    private void enrichSummaryUnitPricesFromCachedRows(
        List<FeeDetailReportSummaryRowDto> rows,
        String dimension,
        OutpatientFeeDetailPageQuery query,
        CachedRowPurchasePricingContext pricingContext) {
        if (rows == null || rows.isEmpty() || query == null || pricingContext == null) {
            return;
        }
        List<OutpatientFeeDetailChargeRowQueryModel> cachedRows = query.getCachedChargeRows();
        if (cachedRows == null || cachedRows.isEmpty()) {
            return;
        }
        Map<String, Set<BigDecimal>> purchaseUnitsByBucket = new HashMap<>();
        Map<String, Set<BigDecimal>> saleUnitsByBucket = new HashMap<>();
        for (OutpatientFeeDetailChargeRowQueryModel chargeRow : cachedRows) {
            if (chargeRow == null || chargeRow.getChargeItem() == null) {
                continue;
            }
            ChargeItem chargeItem = chargeRow.getChargeItem();
            // 子项账单不进单价分桶（只认父行）
            if (chargeItem.getParentId() != null) {
                continue;
            }
            String bucketKey = this.resolveDimensionBucketKey(
                dimension, chargeItem, chargeRow.getPaymentContext());
            if (bucketKey == null) {
                continue;
            }
            BigDecimal purchaseDisplayUnit = this.resolveChargePurchaseDisplayUnitPrice(
                chargeItem, pricingContext, chargeRow.getPaymentContext());
            if (purchaseDisplayUnit != null) {
                purchaseUnitsByBucket
                    .computeIfAbsent(bucketKey, ignored -> new LinkedHashSet<>())
                    .add(purchaseDisplayUnit);
            }
            BigDecimal saleDisplayUnit = this.resolveChargeSaleDisplayUnitPrice(
                chargeItem, chargeRow.getPaymentContext());
            if (saleDisplayUnit != null) {
                saleUnitsByBucket
                    .computeIfAbsent(bucketKey, ignored -> new LinkedHashSet<>())
                    .add(saleDisplayUnit);
            }
        }
        for (FeeDetailReportSummaryRowDto row : rows) {
            if (row == null) {
                continue;
            }
            String bucketKey = this.resolveSummaryRowBucketKey(row, dimension);
            if (StringUtils.isEmpty(bucketKey)) {
                continue;
            }
            row.setPurchaseUnitPrice(this.resolveUniqueDisplayUnitPrice(purchaseUnitsByBucket.get(bucketKey)));
            row.setSaleUnitPrice(this.resolveUniqueDisplayUnitPrice(saleUnitsByBucket.get(bucketKey)));
        }
    }

    /**
     * 解析汇总行分桶键（与 enrich 时 bucket 一致）。
     *
     * @param row       汇总行
     * @param dimension 汇总维
     * @return 分桶键
     */
    private String resolveSummaryRowBucketKey(FeeDetailReportSummaryRowDto row, String dimension) {
        if (FeeDetailReportConstants.SUMMARY_DIMENSION_FIN_TYPE.equals(dimension)) {
            if (StringUtils.isEmpty(row.getFinTypeCode())) {
                return null;
            }
            return row.getFinTypeCode().trim();
        }
        return row.getDimensionKey();
    }

    /**
     * 批号进价展示单价（与明细 Assembler 同路径：包装价 → 操作单位展示价）。
     *
     * @param chargeItem      收费行
     * @param pricingContext  批号进价上下文
     * @param paymentContext  payment 上下文
     * @return 带符号展示进价单价；无进价时 null
     */
    private BigDecimal resolveChargePurchaseDisplayUnitPrice(
        ChargeItem chargeItem,
        CachedRowPurchasePricingContext pricingContext,
        OutpatientFeeDetailPaymentContextQueryModel paymentContext) {
        if (chargeItem == null || chargeItem.getId() == null || pricingContext == null) {
            return null;
        }
        BigDecimal displayUnit = null;
        if (pricingContext.alignedPurchaseDisplayUnitByChargeItemId != null) {
            displayUnit = pricingContext.alignedPurchaseDisplayUnitByChargeItemId.get(chargeItem.getId());
        }
        if (displayUnit == null) {
            return null;
        }
        return this.applyPaymentSign(displayUnit, paymentContext);
    }

    /**
     * 账单售价展示单价（ChargeItem.unit_price；禁止 Payment / 目录价）。
     *
     * @param chargeItem     收费行
     * @param paymentContext payment 上下文
     * @return 带符号展示售价单价；无账单价时 null
     */
    private BigDecimal resolveChargeSaleDisplayUnitPrice(
        ChargeItem chargeItem,
        OutpatientFeeDetailPaymentContextQueryModel paymentContext) {
        if (chargeItem == null || chargeItem.getUnitPrice() == null) {
            return null;
        }
        return this.applyPaymentSign(
            MonetaryAmountSupport.scaleCalc(chargeItem.getUnitPrice()), paymentContext);
    }

    /**
     * 同桶多行批号/账单单价一致时返回该单价；不一致则 null（禁止反推加权价）。
     *
     * @param candidates 候选展示单价
     * @return 唯一单价或 null
     */
    private BigDecimal resolveUniqueDisplayUnitPrice(Set<BigDecimal> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        BigDecimal unique = null;
        for (BigDecimal candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            BigDecimal scaled = MonetaryAmountSupport.scaleCalc(candidate);
            if (unique == null) {
                unique = scaled;
            } else if (unique.compareTo(scaled) != 0) {
                return null;
            }
        }
        return unique;
    }

    /**
     * 在 resolvedChargeItemScope 内解析 definitionId → fin_type_code，并累计带符号进价。
     *
     * <p>优先复用 Support 预载 / 域层 cachedChargeRows，禁止汇总路径再次 IN 全量 ChargeItem。
     * 进价：先产品 Map → 包装倍数，再四参 {@code computePurchaseAmountFromUnitPrices}（#4M-OP）；
     * 符号按 payment 链路行展开（与售价净汇总同口径，同 chargeItem 可收退各计一次）。
     * 诊疗无进价（purchaseRaw 空）按 0 累加，供汇总页脚。</p>
     *
     * @param query              预解析后的读查询
     * @param definitionIds      待解析 definition 集合
     * @param incompleteExCode   无法解析时异常码
     * @param incompleteMessage  异常提示
     * @return fin_type 与进价分桶
     */
    private FinTypeResolveBundle resolveFinTypeAndPurchaseByDefinition(
        OutpatientFeeDetailPageQuery query,
        LinkedHashSet<Long> definitionIds,
        String incompleteExCode,
        String incompleteMessage) {
        return this.resolveFinTypeAndPurchaseByDefinition(
            query, definitionIds, incompleteExCode, incompleteMessage, true);
    }

    /**
     * 解析 fin_type；可选累计带符号进价。
     *
     * @param query              预解析查询
     * @param definitionIds      待解析 definition
     * @param incompleteExCode   失败码
     * @param incompleteMessage  失败提示
     * @param includePurchase    false 时只写 fin_type 映射，跳过批号进价管线
     * @return fin_type 与进价分桶
     */
    private FinTypeResolveBundle resolveFinTypeAndPurchaseByDefinition(
        OutpatientFeeDetailPageQuery query,
        LinkedHashSet<Long> definitionIds,
        String incompleteExCode,
        String incompleteMessage,
        boolean includePurchase) {
        FinTypeResolveBundle bundle = new FinTypeResolveBundle();
        // 无待解析 definition → 空分桶直接返回
        if (definitionIds == null || definitionIds.isEmpty()) {
            return bundle;
        }
        List<ChargeItem> pricingChargeItems =
            this.resolvePricingChargeItems(query, definitionIds, incompleteExCode, incompleteMessage);
        Map<Long, String> finTypeByChargeItemId =
            this.dailySettlementFinTypeAmountLoader.mapFinTypeCodeByChargeItemId(pricingChargeItems);
        // Pre：跳过进价时仍须写 fin_type；禁止为进价再扫产品/批号
        if (!includePurchase) {
            for (ChargeItem chargeItem : pricingChargeItems) {
                if (chargeItem == null || chargeItem.getId() == null || chargeItem.getDefinitionId() == null) {
                    continue;
                }
                String finTypeCode = finTypeByChargeItemId.get(chargeItem.getId());
                if (StringUtils.isNotEmpty(finTypeCode)) {
                    bundle.finTypeByDefinitionId.put(chargeItem.getDefinitionId(), finTypeCode.trim());
                }
            }
            for (Long definitionId : definitionIds) {
                if (!bundle.finTypeByDefinitionId.containsKey(definitionId)) {
                    throw new BusinessException(incompleteExCode, incompleteMessage);
                }
                bundle.purchaseByDefinitionId.put(definitionId, MonetaryAmountSupport.scaleCalc(BigDecimal.ZERO));
            }
            return bundle;
        }
        // Pre：产品 Map → 包装倍数，供包装锚行进价（与门诊费用明细同口径）
        LinkedHashSet<ProductDefinitionBatchLookup> productLookups = new LinkedHashSet<>();
        for (ChargeItem chargeItem : pricingChargeItems) {
            // 跳过空收费行，避免产品锚点构建 NPE
            if (chargeItem == null) {
                continue;
            }
            ProductDefinitionBatchLookup lookup =
                ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
            // 有产品锚点才入批量预取
            if (lookup != null) {
                productLookups.add(lookup);
            }
        }
        Map<String, ProductDefinitionDisplayDto> productByCompositeKey =
            this.productDefinitionDisplayTerminologyAssembler.loadAsMap(new ArrayList<>(productLookups));
        Map<Long, BigDecimal> packageUnitRatioByChargeItemId =
            this.chargeItemPackageUnitRatioSupport.mapPackageUnitRatioByChargeItemId(
                pricingChargeItems, productByCompositeKey);
        // Pre：先单价再行额，禁止同请求双调 computePurchaseAmount + computePurchaseUnitPrice
        Map<Long, BigDecimal> purchaseUnitByChargeItemId =
            this.historicalChargeItemPurchasePriceSupport.computePurchaseUnitPriceByChargeItemId(pricingChargeItems);
        // 必须传 product Map：包装操作单位走包装价×数量，禁止无 Map 时一律按拆零量折算
        Map<Long, BigDecimal> purchaseByChargeItemId =
            this.historicalChargeItemPurchasePriceSupport.computePurchaseAmountFromUnitPrices(
                pricingChargeItems,
                purchaseUnitByChargeItemId,
                packageUnitRatioByChargeItemId,
                productByCompositeKey);
        // Asm：按 payment 链路行展开进价符号（与售价 summarizeFeeDetailRowsByDefinitionFromPaymentLinks 同口径）
        if (query != null && query.getCachedChargeRows() != null && !query.getCachedChargeRows().isEmpty()) {
            for (OutpatientFeeDetailChargeRowQueryModel row : query.getCachedChargeRows()) {
                this.accumulateDefinitionPurchaseFromPaymentLinkRow(
                    bundle,
                    definitionIds,
                    finTypeByChargeItemId,
                    purchaseByChargeItemId,
                    row.getChargeItem(),
                    row.getPaymentContext());
            }
        } else if (query != null && query.getResolvedPaymentChargeItemLinks() != null
            && !query.getResolvedPaymentChargeItemLinks().isEmpty()) {
            // FIN_TYPE 默认路径禁止物化 cachedChargeRows；须逐条 payment link 展开收退符号
            Map<Long, ChargeItem> chargeItemById = new LinkedHashMap<>();
            if (query.getPreloadedChargeItemsById() != null) {
                chargeItemById.putAll(query.getPreloadedChargeItemsById());
            }
            for (ChargeItem chargeItem : pricingChargeItems) {
                if (chargeItem != null && chargeItem.getId() != null) {
                    chargeItemById.putIfAbsent(chargeItem.getId(), chargeItem);
                }
            }
            for (OutpatientFeeDetailChargePaymentLinkQueryModel link : query.getResolvedPaymentChargeItemLinks()) {
                if (link == null || link.getChargeItemId() == null) {
                    continue;
                }
                this.accumulateDefinitionPurchaseFromPaymentLinkRow(
                    bundle,
                    definitionIds,
                    finTypeByChargeItemId,
                    purchaseByChargeItemId,
                    chargeItemById.get(link.getChargeItemId()),
                    link.getPaymentContext());
            }
        // 无 payment 链路：回落按定价收费行 + paymentContext Map（单条上下文，兼容旧读路径）
        } else {
            Map<Long, OutpatientFeeDetailPaymentContextQueryModel> paymentContextByChargeItemId = Map.of();
            // 复用查询侧预载的 payment 上下文
            if (query != null && query.getPaymentContextByChargeItemId() != null) {
                paymentContextByChargeItemId = query.getPaymentContextByChargeItemId();
            }
            for (ChargeItem chargeItem : pricingChargeItems) {
                // 缺主键/definition 的定价行无法分桶
                if (chargeItem == null || chargeItem.getId() == null || chargeItem.getDefinitionId() == null) {
                    continue;
                }
                String finTypeCode = finTypeByChargeItemId.get(chargeItem.getId());
                // 解析到 fin_type 则写入 definition 分桶
                if (StringUtils.isNotEmpty(finTypeCode)) {
                    bundle.finTypeByDefinitionId.put(chargeItem.getDefinitionId(), finTypeCode.trim());
                }
                BigDecimal purchaseRaw = purchaseByChargeItemId.get(chargeItem.getId());
                // 诊疗等无进价按 0
                if (purchaseRaw == null) {
                    purchaseRaw = BigDecimal.ZERO;
                }
                BigDecimal signedPurchase =
                    this.applyPaymentSign(purchaseRaw, paymentContextByChargeItemId.get(chargeItem.getId()));
                BigDecimal existing = bundle.purchaseByDefinitionId.get(chargeItem.getDefinitionId());
                // 同 definition 首次累加从 0 起
                if (existing == null) {
                    existing = BigDecimal.ZERO;
                }
                bundle.purchaseByDefinitionId.put(
                    chargeItem.getDefinitionId(),
                    MonetaryAmountSupport.scaleCalc(existing.add(signedPurchase)));
            }
        }
        for (Long definitionId : definitionIds) {
            // 任一 definition 未 enrich 到 fin_type → 整单失败，避免静默丢行
            if (!bundle.finTypeByDefinitionId.containsKey(definitionId)) {
                throw new BusinessException(incompleteExCode, incompleteMessage);
            }
            // 无进价累计的 definition 补 0，保证页脚进价列完整
            if (!bundle.purchaseByDefinitionId.containsKey(definitionId)) {
                bundle.purchaseByDefinitionId.put(definitionId, MonetaryAmountSupport.scaleCalc(BigDecimal.ZERO));
            }
        }
        return bundle;
    }

    /**
     * 解析进价/fin_type 所需 ChargeItem：优先预载与缓存，缺则按 resolved scope 分批加载。
     *
     * @param query              预解析查询
     * @param definitionIds      汇总涉及的 definition
     * @param incompleteExCode   无 scope 时异常码
     * @param incompleteMessage  异常提示
     * @return 待定价收费行
     */
    private List<ChargeItem> resolvePricingChargeItems(
        OutpatientFeeDetailPageQuery query,
        LinkedHashSet<Long> definitionIds,
        String incompleteExCode,
        String incompleteMessage) {
        Map<Long, ChargeItem> uniqueById = new LinkedHashMap<>();
        // 优先：从 cachedChargeRows 取本批 definition 收费行（禁止再扫全窗）
        if (query != null && query.getCachedChargeRows() != null) {
            for (OutpatientFeeDetailChargeRowQueryModel row : query.getCachedChargeRows()) {
                // 缺收费事实/主键跳过
                if (row == null || row.getChargeItem() == null || row.getChargeItem().getId() == null) {
                    continue;
                }
                ChargeItem chargeItem = row.getChargeItem();
                // 仅纳入本批 definition 的收费行
                if (chargeItem.getDefinitionId() != null
                    && definitionIds.contains(chargeItem.getDefinitionId())) {
                    uniqueById.put(chargeItem.getId(), chargeItem);
                }
            }
        }
        // 缓存已覆盖 → 直接返回，避免二次加载
        if (!uniqueById.isEmpty()) {
            return new ArrayList<>(uniqueById.values());
        }
        // 次优：复用 Support 预载的 ChargeItem Map
        if (query != null && query.getPreloadedChargeItemsById() != null
            && !query.getPreloadedChargeItemsById().isEmpty()) {
            for (ChargeItem chargeItem : query.getPreloadedChargeItemsById().values()) {
                // 缺主键/definition 的预载行跳过
                if (chargeItem == null || chargeItem.getId() == null || chargeItem.getDefinitionId() == null) {
                    continue;
                }
                // 仅纳入本批 definition
                if (definitionIds.contains(chargeItem.getDefinitionId())) {
                    uniqueById.put(chargeItem.getId(), chargeItem);
                }
            }
            // 预载已覆盖 → 返回，不再按 scope IN
            if (!uniqueById.isEmpty()) {
                return new ArrayList<>(uniqueById.values());
            }
        }
        LinkedHashSet<Long> scopedChargeItemIds = new LinkedHashSet<>();
        // 末路：按已解析收费行 scope 分批加载
        if (query != null && query.getResolvedChargeItemScope() != null) {
            for (Long chargeItemId : query.getResolvedChargeItemScope()) {
                // 跳过空 id
                if (chargeItemId != null) {
                    scopedChargeItemIds.add(chargeItemId);
                }
            }
        }
        // 无 resolved scope → 无法定价 enrich，整单失败
        if (scopedChargeItemIds.isEmpty()) {
            throw new BusinessException(incompleteExCode, incompleteMessage);
        }
        ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
        loadCmd.setIds(new ArrayList<>(scopedChargeItemIds));
        List<ChargeItem> chargeItems = this.chargeItemQueryService.loadChargeItemsByIds(loadCmd);
        for (ChargeItem chargeItem : chargeItems) {
            // 缺 definition 的加载行无法映射到汇总 definition
            if (chargeItem == null || chargeItem.getDefinitionId() == null) {
                continue;
            }
            // 仅保留本批 definition 对应收费行
            if (definitionIds.contains(chargeItem.getDefinitionId())) {
                uniqueById.put(chargeItem.getId(), chargeItem);
            }
        }
        return new ArrayList<>(uniqueById.values());
    }

    /**
     * 按单条 payment 链路累加 definition 进价（与域层售价分桶同收退符号）。
     *
     * @param bundle                   分桶中间态
     * @param definitionIds            本批 definition 白名单
     * @param finTypeByChargeItemId      chargeItemId → fin_type
     * @param purchaseByChargeItemId     chargeItemId → 未带符号行进价
     * @param chargeItem                 收费行
     * @param paymentContext             payment 收退上下文
     */
    private void accumulateDefinitionPurchaseFromPaymentLinkRow(
        FinTypeResolveBundle bundle,
        LinkedHashSet<Long> definitionIds,
        Map<Long, String> finTypeByChargeItemId,
        Map<Long, BigDecimal> purchaseByChargeItemId,
        ChargeItem chargeItem,
        OutpatientFeeDetailPaymentContextQueryModel paymentContext) {
        // 缺收费事实/主键的链路行不参与进价符号展开
        if (chargeItem == null || chargeItem.getId() == null) {
            return;
        }
        // 非本批 definition 的收费行跳过
        if (chargeItem.getDefinitionId() == null || !definitionIds.contains(chargeItem.getDefinitionId())) {
            return;
        }
        String finTypeCode = finTypeByChargeItemId.get(chargeItem.getId());
        // 解析到 fin_type 则写入 definition 分桶（后写覆盖同 definition）
        if (StringUtils.isNotEmpty(finTypeCode)) {
            bundle.finTypeByDefinitionId.put(chargeItem.getDefinitionId(), finTypeCode.trim());
        }
        BigDecimal purchaseRaw = purchaseByChargeItemId.get(chargeItem.getId());
        // 诊疗等无进价按 0，保证页脚进价列有值
        if (purchaseRaw == null) {
            purchaseRaw = BigDecimal.ZERO;
        }
        BigDecimal signedPurchase = this.applyPaymentSign(purchaseRaw, paymentContext);
        BigDecimal existing = bundle.purchaseByDefinitionId.get(chargeItem.getDefinitionId());
        // 同 definition 首次累加从 0 起
        if (existing == null) {
            existing = BigDecimal.ZERO;
        }
        bundle.purchaseByDefinitionId.put(
            chargeItem.getDefinitionId(),
            MonetaryAmountSupport.scaleCalc(existing.add(signedPurchase)));
    }

    /**
     * 退费 payment 链路进价取负（与域层汇总售价符号一致）。
     *
     * @param amount  未带符号进价
     * @param context payment 上下文
     * @return 带符号进价
     */
    private BigDecimal applyPaymentSign(
        BigDecimal amount,
        OutpatientFeeDetailPaymentContextQueryModel context) {
        BigDecimal raw = MonetaryAmountSupport.nullToZero(amount);
        // 退费链路进价取负，与售价净汇总同口径
        if (context != null && Boolean.TRUE.equals(context.getRefundPayment())) {
            return MonetaryAmountSupport.applySignAtCalcScale(raw.abs(), new BigDecimal("-1"));
        }
        return MonetaryAmountSupport.scaleCalc(raw);
    }

    /**
     * fin_type 与进价按 definition 分桶中间态。
     */
    private static final class FinTypeResolveBundle {

        /** definitionId → fin_type_code。 */
        private final Map<Long, String> finTypeByDefinitionId = new LinkedHashMap<>();

        /** definitionId → 带符号进价合计。 */
        private final Map<Long, BigDecimal> purchaseByDefinitionId = new LinkedHashMap<>();
    }

    /**
     * 缓存收费行批号进价批量上下文（与明细 enrich 同路径）。
     */
    private static final class CachedRowPurchasePricingContext {

        /** chargeItemId → 行进价（6 位）。 */
        private Map<Long, BigDecimal> purchaseAmountByChargeItemId = Map.of();

        /** chargeItemId → 批号包装进价单价。 */
        private Map<Long, BigDecimal> purchasePackageUnitByChargeItemId = Map.of();

        /** chargeItemId → 包装倍数。 */
        private Map<Long, BigDecimal> packageUnitRatioByChargeItemId = Map.of();

        /** 产品复合键 → 展示 DTO（进价展示单价与操作单位对齐）。 */
        private Map<String, ProductDefinitionDisplayDto> productByCompositeKey = Map.of();

        /** chargeItemId → 未带符号、与操作单位对齐的展示进价单价。 */
        private Map<Long, BigDecimal> alignedPurchaseDisplayUnitByChargeItemId = Map.of();
    }
}
