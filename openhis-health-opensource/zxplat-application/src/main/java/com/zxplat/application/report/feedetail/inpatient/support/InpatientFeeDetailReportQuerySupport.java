/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.feedetail.inpatient.support;

import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.query.FeeDetailChargeItemFilterProjection;
import com.zxplat.domain.administration.chargeitem.query.OutpatientFeeDetailPageQuery;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.OutpatientFeeDetailChargePaymentLinkQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.OutpatientFeeDetailPaymentContextQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.share.constants.OutpatientFeeDetailConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.EncounterClass;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.application.shared.financial.DailySettlementFinTypeAmountLoader;
import com.zxplat.application.shared.product.ChargeItemProductLookupHelper;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.application.shared.report.ReportChargeBillSummarizeScopeSupport;
import com.zxplat.application.shared.report.ReportDateTimeWindowSupport;
import com.zxplat.application.shared.report.ReportPatientSettlementContextAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 住院费用明细报表读路径 scope 预解析（B.6.1；AS-RPT-009）。
 *
 * <p>本类只读、不写库。<strong>明细+汇总+导出统一 ChargeItem 时间轴</strong>：已结按
 * {@code entered_date}；待结按 {@code occurrence_time} 装载与列业务时间（禁止扫 Procedure/发放轴）。
 * 主路径不以 Payment 定候选行；仅对日窗内 {@code INPATIENT_CLINIC+REFUNDED} 反结快照做<strong>一次</strong>轻量查询，
 * 剔除仍为 {@code SETTLED} 的反结源账单，避免同日反结再结与日结总收入翻倍（BR-IP-RVS-011）。
 * <strong>查询/汇总/导出热路径禁止再扫 Payment 叠优惠</strong>（性能；页脚优惠以 ChargeItem 轴为准）。</p>
 * <p>细分类取定价行 {@code type_code}（fin_type_code），与日结 fin_type 字典码一致。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientFeeDetailReportQuerySupport {

    private final ChargeItemQueryService chargeItemQueryService;
    private final EncounterQueryService encounterQueryService;
    private final PatientQueryService patientQueryService;
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    private final DailySettlementFinTypeAmountLoader dailySettlementFinTypeAmountLoader;

    /** 费用性质（账单账户）+ medType（主诊断）报表上下文。 */
    private final ReportPatientSettlementContextAssembler reportPatientSettlementContextAssembler;

    /** 账单行合成读侧链路上下文（无真实 paymentId）。 */
    private final ReportChargeBillSummarizeScopeSupport reportChargeBillSummarizeScopeSupport;

    /** 反结源收费快照只读（日窗一次查 REFUNDED，禁止按就诊 N+1）。 */
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    /**
     * 明细分页/导出：按账单收费时间窗预解析 scope（与汇总同口径，禁止扫 Payment）。
     *
     * <p>导出/兼容仍可走全日窗路径；明细分页请改用 {@link #prepareInpatientFeeDetailPageScopes}。</p>
     *
     * @param query 须含 {@code billDateFrom}/{@code billDateTo}
     * @throws IllegalArgumentException {@code query} 为空
     */
    public void prepareInpatientFeeDetailQueryScopes(OutpatientFeeDetailPageQuery query) {
        this.prepareInpatientFeeDetailScopesFromChargeBill(query);
        // 导出与明细分页页脚同一批父行：已结按页面 SQL 投影收窄，避免全日窗多出行
        this.retainInpatientExportOnPageFooterPopulation(query);
    }

    /**
     * 住院明细导出收窄到明细分页页脚同一批收费行，并写入页面同口径售价合计。
     *
     * <p>仅「已结」走本收窄，并且只过滤已经装进内存的账单，不再为导出重查全日窗投影。
     * 含待结时保持账单窗装载。反结源不进入导出行。</p>
     *
     * @param query 已完成账单窗预解析的查询
     */
    private void retainInpatientExportOnPageFooterPopulation(OutpatientFeeDetailPageQuery query) {
        if (query == null || query.getBillDateFrom() == null || query.getBillDateTo() == null) {
            return;
        }
        List<String> statusCodes = query.getAllowedChargeItemStatusCodes();
        boolean includePending = false;
        if (statusCodes != null) {
            for (String statusCode : statusCodes) {
                if (ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(statusCode)) {
                    includePending = true;
                    break;
                }
            }
        }
        // 含待结：页脚不是纯 entered_date SQL，不拿投影砍待结行
        if (includePending) {
            return;
        }
        List<Long> encounterIds = query.getResolvedEncounterScope();
        if (encounterIds == null || encounterIds.isEmpty()) {
            query.setResolvedSaleAmountTotal(MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO));
            return;
        }
        LocalDateTime enteredToExclusive = ReportDateTimeWindowSupport.toExclusiveEnd(query.getBillDateTo());
        List<String> serviceTables =
            this.chargeItemQueryService.resolveServiceTablesForFeeCategories(query.getFeeCategoryCodes());
        Set<String> serviceTableFilter = new HashSet<>();
        if (serviceTables != null) {
            for (String serviceTable : serviceTables) {
                if (serviceTable != null && !serviceTable.isBlank()) {
                    serviceTableFilter.add(serviceTable);
                }
            }
        }
        Set<Long> encounterIdSet = new HashSet<>(encounterIds);
        List<Long> requestingOrgIds = query.resolveRequestingOrgIdsForFilter();
        Set<Long> requestingOrgIdSet = new HashSet<>();
        if (requestingOrgIds != null) {
            for (Long requestingOrgId : requestingOrgIds) {
                if (requestingOrgId != null) {
                    requestingOrgIdSet.add(requestingOrgId);
                }
            }
        }
        Map<Long, ChargeItem> preloaded = query.getPreloadedChargeItemsById();
        List<ChargeItem> pagePopulation = new ArrayList<>();
        if (preloaded != null) {
            for (ChargeItem chargeItem : preloaded.values()) {
                if (!this.matchesInpatientPageFooterChargeItem(
                    chargeItem,
                    query.getBillDateFrom(),
                    enteredToExclusive,
                    encounterIdSet,
                    requestingOrgIdSet,
                    serviceTableFilter)) {
                    continue;
                }
                pagePopulation.add(chargeItem);
            }
        }
        // 项目/细分类/费用性质：复用页面硬筛，不再为导出另打投影 SQL
        if (this.needsInpatientChargeLevelHardFilter(query)) {
            pagePopulation = this.filterInpatientChargeItemsByHardFilters(pagePopulation, query);
        }
        Set<Long> reverseSettledSourceIds = this.loadInpatientReverseSettledSourceChargeItemIds(query);
        LinkedHashSet<Long> keepIds = new LinkedHashSet<>();
        BigDecimal saleSum = BigDecimal.ZERO;
        for (ChargeItem chargeItem : pagePopulation) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            // 反结源 SETTLED 不进导出，与页脚 SQL 剔除一致
            if (reverseSettledSourceIds.contains(chargeItem.getId())) {
                continue;
            }
            keepIds.add(chargeItem.getId());
            if (chargeItem.getTotalPrice() != null) {
                saleSum = saleSum.add(chargeItem.getTotalPrice());
            }
        }
        query.setResolvedSaleAmountTotal(MonetaryAmountSupport.scaleSettle(saleSum));
        query.setResolvedFeeDetailMatchedChargeItemIds(new ArrayList<>(keepIds));
        this.retainResolvedLinksByChargeItemIds(query, keepIds);
    }

    /**
     * 已装载账单是否属于住院明细分页页脚那一批父行（已结、entered_date 窗、父行、就诊/科室/费用大类）。
     *
     * @param chargeItem         账单
     * @param enteredFrom        日起（含）
     * @param enteredToExclusive 日止（不含）
     * @param encounterIds       收窄后的就诊
     * @param requestingOrgIds   开立科室；空表示不筛
     * @param serviceTables      费用大类对应 service_table；空表示不筛
     * @return 计入页脚时 true
     */
    private boolean matchesInpatientPageFooterChargeItem(
        ChargeItem chargeItem,
        LocalDateTime enteredFrom,
        LocalDateTime enteredToExclusive,
        Set<Long> encounterIds,
        Set<Long> requestingOrgIds,
        Set<String> serviceTables) {
        if (chargeItem == null || chargeItem.getId() == null || chargeItem.getParentId() != null) {
            return false;
        }
        if (!ChargeItemStatus.SETTLED.getCode().equals(chargeItem.getStatusEnum())) {
            return false;
        }
        if (chargeItem.getEnteredDate() == null
            || chargeItem.getEnteredDate().isBefore(enteredFrom)
            || !chargeItem.getEnteredDate().isBefore(enteredToExclusive)) {
            return false;
        }
        if (chargeItem.getEncounterId() == null
            || encounterIds == null
            || !encounterIds.contains(chargeItem.getEncounterId())) {
            return false;
        }
        if (requestingOrgIds != null
            && !requestingOrgIds.isEmpty()
            && !requestingOrgIds.contains(chargeItem.getRequestingOrgId())) {
            return false;
        }
        if (serviceTables != null
            && !serviceTables.isEmpty()
            && (chargeItem.getServiceTable() == null || !serviceTables.contains(chargeItem.getServiceTable()))) {
            return false;
        }
        return true;
    }

    /**
     * 只保留页脚命中的收费主键链路，避免导出多出行。
     *
     * @param query   查询
     * @param keepIds 页脚同一批 chargeItemId
     */
    private void retainResolvedLinksByChargeItemIds(
        OutpatientFeeDetailPageQuery query,
        Set<Long> keepIds) {
        List<OutpatientFeeDetailChargePaymentLinkQueryModel> sourceLinks =
            query.getResolvedPaymentChargeItemLinks();
        List<OutpatientFeeDetailChargePaymentLinkQueryModel> keptLinks = new ArrayList<>();
        LinkedHashSet<Long> addedIds = new LinkedHashSet<>();
        if (sourceLinks != null && keepIds != null) {
            for (OutpatientFeeDetailChargePaymentLinkQueryModel link : sourceLinks) {
                if (link == null || link.getChargeItemId() == null) {
                    continue;
                }
                if (!keepIds.contains(link.getChargeItemId())) {
                    continue;
                }
                // 同一收费行只留一条链路，禁止导出重复加总
                if (addedIds.add(link.getChargeItemId())) {
                    keptLinks.add(link);
                }
            }
        }
        query.setPaymentChargeItemLinks(keptLinks);
        query.setResolvedPaymentChargeItemLinks(keptLinks);
        Map<Long, ChargeItem> preloaded = query.getPreloadedChargeItemsById();
        Map<Long, ChargeItem> keptPreloaded = new LinkedHashMap<>();
        if (preloaded != null && keepIds != null) {
            for (Long chargeItemId : keepIds) {
                ChargeItem chargeItem = preloaded.get(chargeItemId);
                if (chargeItem != null) {
                    keptPreloaded.put(chargeItemId, chargeItem);
                }
            }
        }
        query.setPreloadedChargeItemsById(keptPreloaded);
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> contexts =
            query.getPaymentContextByChargeItemId();
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> keptContexts = new LinkedHashMap<>();
        if (contexts != null && keepIds != null) {
            for (Long chargeItemId : keepIds) {
                OutpatientFeeDetailPaymentContextQueryModel context = contexts.get(chargeItemId);
                if (context != null) {
                    keptContexts.put(chargeItemId, context);
                }
            }
        }
        query.setPaymentContextByChargeItemId(keptContexts);
        query.setCachedChargeRows(null);
    }

    /**
     * 明细分页专路径：禁止 {@link #loadInpatientFeeDetailWindowChargeItems} 满窗已结实体预载。
     *
     * <p>仅已结：与门诊同构（DB encounter 分页 + 本页装载）。含待结：待结按账单 occurrence 窗收集，
     * 已结仅 distinct Long / 本页 IN；待结业务时间裁剪在本页实体上完成。</p>
     *
     * @param query 须含日期窗与分页键
     */
    public void prepareInpatientFeeDetailPageScopes(OutpatientFeeDetailPageQuery query) {
        if (query == null) {
            throw new IllegalArgumentException("inpatient fee detail query is required");
        }
        if (query.getBillDateFrom() == null || query.getBillDateTo() == null) {
            throw new IllegalArgumentException("billDateFrom and billDateTo are required");
        }
        // Gate：退费 Tab 空结果
        if (OutpatientFeeDetailConstants.TRADE_DIRECTION_REFUND.equals(query.getTradeDirection())) {
            this.clearInpatientFeeDetailScopesToEmpty(query);
            query.setPageScopeOnly(Boolean.TRUE);
            query.setResolvedEncounterPageTotal(0L);
            query.setResolvedFeeDetailMatchedEncounterIds(List.of());
            query.setResolvedSaleAmountTotal(MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO));
            return;
        }
        List<String> allowedStatusCodes = this.resolveAllowedChargeItemStatusCodes(query);
        query.setAllowedChargeItemStatusCodes(allowedStatusCodes);
        boolean includeSettled = false;
        boolean includePending = false;
        for (String statusCode : allowedStatusCodes) {
            if (ChargeItemStatus.SETTLED.getCode().equals(statusCode)) {
                includeSettled = true;
            }
            if (ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(statusCode)) {
                includePending = true;
            }
        }
        // 仅已结：与门诊同构 DB 分页
        if (includeSettled && !includePending) {
            this.prepareInpatientSettledOnlyPageScopes(query, allowedStatusCodes);
            return;
        }
        // 含待结 / 仅待结：已结不装满月实体；待结按 occurrence 窗收集后仅本页保留实体
        this.prepareInpatientMixedStatusPageScopes(query, allowedStatusCodes, includeSettled, includePending);
    }

    /**
     * 汇总 Tab scope：ChargeItem-only + 结算状态白名单（须全窗装载以出合计）。
     *
     * <p>与明细分页不同：汇总不能 pageScope；但仍走 {@link #prepareInpatientFeeDetailScopesFromChargeBill}，
     * 由 {@code allowedChargeItemStatusCodes} 决定是否装载待结（仅已结则不查 occurrence 待结）。</p>
     *
     * @param query 须含日期窗
     */
    public void prepareInpatientFeeDetailSummarizeScopesFromChargeBill(OutpatientFeeDetailPageQuery query) {
        this.prepareInpatientFeeDetailScopesFromChargeBill(query);
    }

    /**
     * 住院仅已结明细分页：DB encounter 分页 + 本页装载（同构门诊）。
     *
     * @param query              查询
     * @param allowedStatusCodes 状态白名单（仅 SETTLED）
     */
    private void prepareInpatientSettledOnlyPageScopes(
        OutpatientFeeDetailPageQuery query,
        List<String> allowedStatusCodes) {
        LocalDateTime enteredFrom = query.getBillDateFrom();
        LocalDateTime enteredToExclusive =
            ReportDateTimeWindowSupport.toExclusiveEnd(query.getBillDateTo());
        List<String> serviceTables =
            this.chargeItemQueryService.resolveServiceTablesForFeeCategories(query.getFeeCategoryCodes());
        List<String> serviceTableFilter = null;
        if (serviceTables != null && !serviceTables.isEmpty()) {
            serviceTableFilter = serviceTables;
        }
        List<Long> windowEncounterIds =
            this.chargeItemQueryService.listDistinctEncounterIdsByEnteredDateWindow(
                enteredFrom, enteredToExclusive, allowedStatusCodes, query.getEntererMatchIds());
        Set<Long> impEncounterIds = this.filterEncounterIdsByClass(
            new LinkedHashSet<>(windowEncounterIds), EncounterClass.IMP);
        Set<Long> allowedEncounterIds = this.resolveAllowedEncounterIds(query, impEncounterIds);
        if (allowedEncounterIds.isEmpty()) {
            this.writeEmptyInpatientPageScopes(query);
            return;
        }
        boolean needChargeLevelHardFilter = this.needsInpatientChargeLevelHardFilter(query);
        // Pre：反结源快照一次装载，硬筛售价与无硬筛 SQL SUM 共用
        Set<Long> reverseSettledSourceIds = this.loadInpatientReverseSettledSourceChargeItemIds(query);
        List<Long> matchedEncounterIds;
        List<FeeDetailChargeItemFilterProjection> matchedProjections = List.of();
        BigDecimal projectionSaleSum = null;
        if (needChargeLevelHardFilter) {
            List<FeeDetailChargeItemFilterProjection> projections =
                this.chargeItemQueryService.listFeeDetailChargeItemFilterProjections(
                    enteredFrom,
                    enteredToExclusive,
                    allowedStatusCodes,
                    query.getEntererMatchIds(),
                    query.resolveRequestingOrgIdsForFilter(),
                    allowedEncounterIds,
                    serviceTableFilter);
            matchedProjections = this.filterInpatientProjectionsByHardFilters(projections, query);
            LinkedHashSet<Long> matchedEncounterSet = new LinkedHashSet<>();
            LinkedHashSet<Long> matchedChargeItemIdSet = new LinkedHashSet<>();
            BigDecimal saleSum = BigDecimal.ZERO;
            for (FeeDetailChargeItemFilterProjection projection : matchedProjections) {
                if (projection == null || projection.getEncounterId() == null) {
                    continue;
                }
                // 反结源 SETTLED 不进命中集与页脚售价
                if (projection.getId() != null && reverseSettledSourceIds.contains(projection.getId())) {
                    continue;
                }
                matchedEncounterSet.add(projection.getEncounterId());
                if (projection.getId() != null) {
                    matchedChargeItemIdSet.add(projection.getId());
                }
                if (projection.getTotalPrice() != null) {
                    saleSum = saleSum.add(projection.getTotalPrice());
                }
            }
            matchedEncounterIds = new ArrayList<>(matchedEncounterSet);
            projectionSaleSum = MonetaryAmountSupport.scaleSettle(saleSum);
            // Asm：硬筛命中 chargeItemId 全集，供页脚进价按 id IN 装载
            query.setResolvedFeeDetailMatchedChargeItemIds(new ArrayList<>(matchedChargeItemIdSet));
        } else {
            matchedEncounterIds = new ArrayList<>(allowedEncounterIds);
            query.setResolvedFeeDetailMatchedChargeItemIds(null);
            // Asm：无硬筛页脚售价一次 SQL SUM，并扣同窗反结源（无反结不二次查）
            projectionSaleSum = this.chargeItemQueryService.sumFeeDetailSaleTotalPriceByEnteredDateWindow(
                enteredFrom,
                enteredToExclusive,
                allowedStatusCodes,
                query.getEntererMatchIds(),
                query.resolveRequestingOrgIdsForFilter(),
                matchedEncounterIds,
                serviceTableFilter,
                reverseSettledSourceIds);
        }
        if (matchedEncounterIds.isEmpty()) {
            this.writeEmptyInpatientPageScopes(query);
            return;
        }
        int pageNoZeroBased = 0;
        if (query.getPageNo() != null && query.getPageNo() >= 1) {
            pageNoZeroBased = query.springPageIndex();
        }
        int pageSize = OutpatientFeeDetailConstants.DEFAULT_PAGE_SIZE;
        if (query.getPageSize() != null && query.getPageSize() > 0) {
            pageSize = query.getBoundedPageSize();
        }
        Page<Long> encounterPage =
            this.chargeItemQueryService.pageFeeDetailEncounterIdsByEnteredDateWindow(
                enteredFrom,
                enteredToExclusive,
                allowedStatusCodes,
                query.getEntererMatchIds(),
                query.resolveRequestingOrgIdsForFilter(),
                matchedEncounterIds,
                serviceTableFilter,
                pageNoZeroBased,
                pageSize);
        query.setPageNo(encounterPage.getNumber() + 1);
        query.setResolvedEncounterPageTotal(encounterPage.getTotalElements());
        query.setResolvedFeeDetailMatchedEncounterIds(matchedEncounterIds);
        query.setPageScopeOnly(Boolean.TRUE);
        query.setResolvedSaleAmountTotal(projectionSaleSum);
        List<Long> pageEncounterIds = encounterPage.getContent();
        if (pageEncounterIds == null || pageEncounterIds.isEmpty()) {
            this.clearInpatientFeeDetailScopesToEmpty(query);
            query.setPageScopeOnly(Boolean.TRUE);
            query.setResolvedEncounterPageTotal(encounterPage.getTotalElements());
            query.setResolvedFeeDetailMatchedEncounterIds(matchedEncounterIds);
            query.setResolvedSaleAmountTotal(projectionSaleSum);
            return;
        }
        List<ChargeItem> pageChargeItems;
        if (needChargeLevelHardFilter) {
            LinkedHashSet<Long> pageEncounterSet = new LinkedHashSet<>(pageEncounterIds);
            LinkedHashSet<Long> pageChargeItemIds = new LinkedHashSet<>();
            for (FeeDetailChargeItemFilterProjection projection : matchedProjections) {
                if (projection == null || projection.getId() == null || projection.getEncounterId() == null) {
                    continue;
                }
                if (!pageEncounterSet.contains(projection.getEncounterId())) {
                    continue;
                }
                // 硬筛投影可能仍含反结源，装本页前再剔一次
                if (reverseSettledSourceIds.contains(projection.getId())) {
                    continue;
                }
                pageChargeItemIds.add(projection.getId());
            }
            ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
            loadCmd.setIds(new ArrayList<>(pageChargeItemIds));
            pageChargeItems = this.chargeItemQueryService.loadChargeItemsByIds(loadCmd);
        } else {
            pageChargeItems = this.chargeItemQueryService.listChargeItemsByEncounterIdsInEnteredDateWindow(
                pageEncounterIds,
                enteredFrom,
                enteredToExclusive,
                allowedStatusCodes,
                query.getEntererMatchIds(),
                query.resolveRequestingOrgIdsForFilter());
            // Asm：无硬筛装本页后剔反结源，与页脚 SQL SUM 同口径
            pageChargeItems =
                this.excludeReverseSettledSourceChargeItems(pageChargeItems, reverseSettledSourceIds);
        }
        this.writeInpatientPageScopeFromChargeItems(query, pageChargeItems, pageEncounterIds);
    }

    /**
     * 含待结的明细分页：禁止满窗已结实体；待结按 occurrence 窗收集后仅本页装载。
     *
     * <p>窗内无待结命中时回落 {@link #prepareInpatientSettledOnlyPageScopes}（DB encounter 分页 + SQL SUM），
     * 禁止为「全部」状态再全窗装投影。无行级硬筛时已结售价走 SQL SUM，禁止 list 全窗投影仅加总。</p>
     *
     * @param query              查询
     * @param allowedStatusCodes 状态白名单
     * @param includeSettled     是否含已结
     * @param includePending     是否含待结
     */
    private void prepareInpatientMixedStatusPageScopes(
        OutpatientFeeDetailPageQuery query,
        List<String> allowedStatusCodes,
        boolean includeSettled,
        boolean includePending) {
        LocalDateTime windowFrom = query.getBillDateFrom();
        LocalDateTime windowToExclusive =
            ReportDateTimeWindowSupport.toExclusiveEnd(query.getBillDateTo());
        List<String> serviceTables =
            this.chargeItemQueryService.resolveServiceTablesForFeeCategories(query.getFeeCategoryCodes());
        List<String> serviceTableFilter = null;
        if (serviceTables != null && !serviceTables.isEmpty()) {
            serviceTableFilter = serviceTables;
        }
        LinkedHashSet<Long> candidateEncounterIds = new LinkedHashSet<>();
        Map<Long, LocalDateTime> sortKeyByEncounter = new HashMap<>();
        // Pre：已结仅 distinct Long；排序键占位窗起点，待结 occurrence 再抬升；禁止此处装全窗投影
        if (includeSettled) {
            List<Long> settledEncounterIds =
                this.chargeItemQueryService.listDistinctEncounterIdsByEnteredDateWindow(
                    windowFrom,
                    windowToExclusive,
                    List.of(ChargeItemStatus.SETTLED.getCode()),
                    query.getEntererMatchIds());
            candidateEncounterIds.addAll(settledEncounterIds);
            for (Long settledEncounterId : settledEncounterIds) {
                if (settledEncounterId == null) {
                    continue;
                }
                // 已结排序占位：无待结抬升时同键，真正顺序在「无待结回落已结 DB 分页」路径保证
                if (!sortKeyByEncounter.containsKey(settledEncounterId)) {
                    sortKeyByEncounter.put(settledEncounterId, windowFrom);
                }
            }
        }
        LinkedHashMap<Long, ChargeItem> pendingById = new LinkedHashMap<>();
        Map<Long, LocalDateTime> pendingBillDateById = new HashMap<>();
        if (includePending) {
            this.appendPendingChargeItemsByOccurrenceWindow(
                windowFrom, windowToExclusive, pendingById, pendingBillDateById);
            for (ChargeItem pendingItem : pendingById.values()) {
                if (pendingItem == null || pendingItem.getEncounterId() == null) {
                    continue;
                }
                if (!query.resolveRequestingOrgIdsForFilter().isEmpty()
                    && !query.resolveRequestingOrgIdsForFilter().contains(pendingItem.getRequestingOrgId())) {
                    continue;
                }
                if (serviceTableFilter != null
                    && (pendingItem.getServiceTable() == null
                    || !serviceTableFilter.contains(pendingItem.getServiceTable()))) {
                    continue;
                }
                candidateEncounterIds.add(pendingItem.getEncounterId());
                LocalDateTime pendingTime = pendingBillDateById.get(pendingItem.getId());
                if (pendingTime == null) {
                    pendingTime = pendingItem.getOccurrenceTime();
                }
                LocalDateTime current = sortKeyByEncounter.get(pendingItem.getEncounterId());
                if (current == null || (pendingTime != null && pendingTime.isAfter(current))) {
                    sortKeyByEncounter.put(pendingItem.getEncounterId(), pendingTime);
                }
            }
        }
        // 窗内无待结：回落已结-only DB 分页，避免「结算状态=全部」仍扫满窗投影
        if (includeSettled && includePending && pendingById.isEmpty()) {
            this.prepareInpatientSettledOnlyPageScopes(
                query, List.of(ChargeItemStatus.SETTLED.getCode()));
            return;
        }
        Set<Long> impEncounterIds = this.filterEncounterIdsByClass(candidateEncounterIds, EncounterClass.IMP);
        Set<Long> allowedEncounterIds = this.resolveAllowedEncounterIds(query, impEncounterIds);
        if (allowedEncounterIds.isEmpty()) {
            this.writeEmptyInpatientPageScopes(query);
            return;
        }
        // 行级硬筛：已结用投影；待结用已收集实体子集（非满月已结）
        boolean needChargeLevelHardFilter = this.needsInpatientChargeLevelHardFilter(query);
        // Pre：混合态页脚/命中集共用反结源快照
        Set<Long> reverseSettledSourceIds = this.loadInpatientReverseSettledSourceChargeItemIds(query);
        LinkedHashSet<Long> matchedEncounterSet = new LinkedHashSet<>();
        LinkedHashSet<Long> matchedSettledChargeItemIds = new LinkedHashSet<>();
        Map<Long, Long> settledEncounterIdByChargeItemId = new HashMap<>();
        LinkedHashSet<Long> matchedPendingChargeItemIds = new LinkedHashSet<>();
        BigDecimal matchedSaleSum = BigDecimal.ZERO;
        if (needChargeLevelHardFilter) {
            if (includeSettled) {
                List<FeeDetailChargeItemFilterProjection> settledProjections =
                    this.chargeItemQueryService.listFeeDetailChargeItemFilterProjections(
                        windowFrom,
                        windowToExclusive,
                        List.of(ChargeItemStatus.SETTLED.getCode()),
                        query.getEntererMatchIds(),
                        query.resolveRequestingOrgIdsForFilter(),
                        allowedEncounterIds,
                        serviceTableFilter);
                List<FeeDetailChargeItemFilterProjection> matchedSettled =
                    this.filterInpatientProjectionsByHardFilters(settledProjections, query);
                for (FeeDetailChargeItemFilterProjection projection : matchedSettled) {
                    if (projection == null || projection.getId() == null || projection.getEncounterId() == null) {
                        continue;
                    }
                    // 反结源 SETTLED 不进混合态命中与售价
                    if (reverseSettledSourceIds.contains(projection.getId())) {
                        continue;
                    }
                    matchedEncounterSet.add(projection.getEncounterId());
                    matchedSettledChargeItemIds.add(projection.getId());
                    settledEncounterIdByChargeItemId.put(projection.getId(), projection.getEncounterId());
                    if (projection.getTotalPrice() != null) {
                        matchedSaleSum = matchedSaleSum.add(projection.getTotalPrice());
                    }
                }
            }
            if (includePending && !pendingById.isEmpty()) {
                List<ChargeItem> pendingCandidates = new ArrayList<>();
                for (ChargeItem pendingItem : pendingById.values()) {
                    if (pendingItem == null || pendingItem.getEncounterId() == null) {
                        continue;
                    }
                    if (!allowedEncounterIds.contains(pendingItem.getEncounterId())) {
                        continue;
                    }
                    pendingCandidates.add(pendingItem);
                }
                List<ChargeItem> matchedPending =
                    this.filterInpatientChargeItemsByHardFilters(pendingCandidates, query);
                for (ChargeItem pendingItem : matchedPending) {
                    if (pendingItem == null || pendingItem.getId() == null || pendingItem.getEncounterId() == null) {
                        continue;
                    }
                    matchedEncounterSet.add(pendingItem.getEncounterId());
                    matchedPendingChargeItemIds.add(pendingItem.getId());
                    if (pendingItem.getTotalPrice() != null) {
                        matchedSaleSum = matchedSaleSum.add(pendingItem.getTotalPrice());
                    }
                }
            }
        } else {
            // 无硬筛：禁止 list 全窗投影；已结售价 SQL SUM，待结在已收集子集上加总
            matchedEncounterSet.addAll(allowedEncounterIds);
            if (includeSettled) {
                BigDecimal settledSaleSum =
                    this.chargeItemQueryService.sumFeeDetailSaleTotalPriceByEnteredDateWindow(
                        windowFrom,
                        windowToExclusive,
                        List.of(ChargeItemStatus.SETTLED.getCode()),
                        query.getEntererMatchIds(),
                        query.resolveRequestingOrgIdsForFilter(),
                        allowedEncounterIds,
                        serviceTableFilter,
                        reverseSettledSourceIds);
                matchedSaleSum = matchedSaleSum.add(this.nullToZeroSale(settledSaleSum));
            }
            if (includePending) {
                for (ChargeItem pendingItem : pendingById.values()) {
                    if (pendingItem == null || pendingItem.getId() == null || pendingItem.getEncounterId() == null) {
                        continue;
                    }
                    if (!allowedEncounterIds.contains(pendingItem.getEncounterId())) {
                        continue;
                    }
                    if (!query.resolveRequestingOrgIdsForFilter().isEmpty()
                    && !query.resolveRequestingOrgIdsForFilter().contains(pendingItem.getRequestingOrgId())) {
                        continue;
                    }
                    if (serviceTableFilter != null
                        && (pendingItem.getServiceTable() == null
                        || !serviceTableFilter.contains(pendingItem.getServiceTable()))) {
                        continue;
                    }
                    matchedPendingChargeItemIds.add(pendingItem.getId());
                    if (pendingItem.getTotalPrice() != null) {
                        matchedSaleSum = matchedSaleSum.add(pendingItem.getTotalPrice());
                    }
                }
            }
        }
        if (matchedEncounterSet.isEmpty()) {
            this.writeEmptyInpatientPageScopes(query);
            return;
        }
        List<Long> matchedEncounterIds = new ArrayList<>(matchedEncounterSet);
        // Asm：混合轴按 sortKey 倒序内存分页（待结无 entered_date，无法单靠 SQL GROUP BY）
        matchedEncounterIds.sort((leftId, rightId) -> {
            LocalDateTime left = sortKeyByEncounter.get(leftId);
            LocalDateTime right = sortKeyByEncounter.get(rightId);
            if (left == null && right == null) {
                return 0;
            }
            if (left == null) {
                return 1;
            }
            if (right == null) {
                return -1;
            }
            return right.compareTo(left);
        });
        int pageNoZeroBased = 0;
        if (query.getPageNo() != null && query.getPageNo() >= 1) {
            pageNoZeroBased = query.springPageIndex();
        }
        int pageSize = OutpatientFeeDetailConstants.DEFAULT_PAGE_SIZE;
        if (query.getPageSize() != null && query.getPageSize() > 0) {
            pageSize = query.getBoundedPageSize();
        }
        long total = matchedEncounterIds.size();
        if (total > 0L && pageSize > 0) {
            int maxPageIndex = (int) ((total - 1L) / pageSize);
            if (pageNoZeroBased > maxPageIndex) {
                pageNoZeroBased = maxPageIndex;
            }
        }
        int fromIndex = pageNoZeroBased * pageSize;
        List<Long> pageEncounterIds;
        if (fromIndex >= matchedEncounterIds.size()) {
            pageEncounterIds = List.of();
        } else {
            int toIndex = Math.min(fromIndex + pageSize, matchedEncounterIds.size());
            pageEncounterIds = new ArrayList<>(matchedEncounterIds.subList(fromIndex, toIndex));
        }
        query.setPageNo(pageNoZeroBased + 1);
        query.setResolvedEncounterPageTotal(total);
        query.setResolvedFeeDetailMatchedEncounterIds(matchedEncounterIds);
        query.setPageScopeOnly(Boolean.TRUE);
        query.setResolvedSaleAmountTotal(MonetaryAmountSupport.scaleSettle(matchedSaleSum));
        // Asm：仅硬筛写命中 chargeItemId 全集供进价列角；无硬筛留空，列角按就诊白名单+日窗装载
        if (needChargeLevelHardFilter) {
            LinkedHashSet<Long> matchedAllChargeItemIds = new LinkedHashSet<>();
            matchedAllChargeItemIds.addAll(matchedSettledChargeItemIds);
            matchedAllChargeItemIds.addAll(matchedPendingChargeItemIds);
            query.setResolvedFeeDetailMatchedChargeItemIds(new ArrayList<>(matchedAllChargeItemIds));
        } else {
            query.setResolvedFeeDetailMatchedChargeItemIds(null);
        }
        if (pageEncounterIds.isEmpty()) {
            this.clearInpatientFeeDetailScopesToEmpty(query);
            query.setPageScopeOnly(Boolean.TRUE);
            query.setResolvedEncounterPageTotal(total);
            query.setResolvedFeeDetailMatchedEncounterIds(matchedEncounterIds);
            if (needChargeLevelHardFilter) {
                LinkedHashSet<Long> matchedAllChargeItemIds = new LinkedHashSet<>();
                matchedAllChargeItemIds.addAll(matchedSettledChargeItemIds);
                matchedAllChargeItemIds.addAll(matchedPendingChargeItemIds);
                query.setResolvedFeeDetailMatchedChargeItemIds(new ArrayList<>(matchedAllChargeItemIds));
            } else {
                query.setResolvedFeeDetailMatchedChargeItemIds(null);
            }
            query.setResolvedSaleAmountTotal(MonetaryAmountSupport.scaleSettle(matchedSaleSum));
            return;
        }
        LinkedHashSet<Long> pageEncounterSet = new LinkedHashSet<>(pageEncounterIds);
        LinkedHashMap<Long, ChargeItem> pageById = new LinkedHashMap<>();
        // Pre：本页已结按 encounter IN 装实体（硬筛仅装本页就诊命中 id，禁止满窗 id IN）
        if (includeSettled) {
            if (needChargeLevelHardFilter) {
                LinkedHashSet<Long> pageSettledIds = new LinkedHashSet<>();
                for (Long chargeItemId : matchedSettledChargeItemIds) {
                    Long encounterId = settledEncounterIdByChargeItemId.get(chargeItemId);
                    // 非本页就诊跳过，避免一次装入全窗硬筛命中行
                    if (encounterId == null || !pageEncounterSet.contains(encounterId)) {
                        continue;
                    }
                    pageSettledIds.add(chargeItemId);
                }
                if (!pageSettledIds.isEmpty()) {
                    ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
                    loadCmd.setIds(new ArrayList<>(pageSettledIds));
                    List<ChargeItem> settledRows = this.chargeItemQueryService.loadChargeItemsByIds(loadCmd);
                    for (ChargeItem settledRow : settledRows) {
                        if (settledRow == null || settledRow.getId() == null || settledRow.getEncounterId() == null) {
                            continue;
                        }
                        if (!pageEncounterSet.contains(settledRow.getEncounterId())) {
                            continue;
                        }
                        pageById.put(settledRow.getId(), settledRow);
                    }
                }
            } else {
                List<ChargeItem> settledPageRows =
                    this.chargeItemQueryService.listChargeItemsByEncounterIdsInEnteredDateWindow(
                        pageEncounterIds,
                        windowFrom,
                        windowToExclusive,
                        List.of(ChargeItemStatus.SETTLED.getCode()),
                        query.getEntererMatchIds(),
                        query.resolveRequestingOrgIdsForFilter());
                for (ChargeItem settledRow : settledPageRows) {
                    if (settledRow != null && settledRow.getId() != null) {
                        if (serviceTableFilter != null
                            && (settledRow.getServiceTable() == null
                            || !serviceTableFilter.contains(settledRow.getServiceTable()))) {
                            continue;
                        }
                        pageById.put(settledRow.getId(), settledRow);
                    }
                }
            }
        }
        // Pre：本页待结从 occurrence 窗子集取，禁止再拉满窗已结
        if (includePending) {
            for (Long pendingId : matchedPendingChargeItemIds) {
                ChargeItem pendingItem = pendingById.get(pendingId);
                if (pendingItem == null || pendingItem.getEncounterId() == null) {
                    continue;
                }
                if (!pageEncounterSet.contains(pendingItem.getEncounterId())) {
                    continue;
                }
                pageById.put(pendingItem.getId(), pendingItem);
            }
        }
        List<ChargeItem> pageChargeItems = new ArrayList<>(pageById.values());
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> contextByChargeItemId =
            this.reportChargeBillSummarizeScopeSupport.buildSyntheticPaymentContextByChargeItemId(pageChargeItems);
        // Asm：待结业务时间 = occurrence；再覆盖 appendPending 已写入的同口径时刻
        this.applyPendingBillDatesFromOccurrence(pageChargeItems, contextByChargeItemId);
        for (Map.Entry<Long, LocalDateTime> entry : pendingBillDateById.entrySet()) {
            if (!pageById.containsKey(entry.getKey())) {
                continue;
            }
            OutpatientFeeDetailPaymentContextQueryModel context = contextByChargeItemId.get(entry.getKey());
            if (context != null && entry.getValue() != null) {
                context.setBillDate(entry.getValue());
            }
        }
        List<ChargeItem> windowAlignedChargeItems = this.filterChargeItemsByFinalBillDateWindow(
            pageChargeItems, contextByChargeItemId, windowFrom, windowToExclusive);
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> windowAlignedContexts =
            this.filterContextsByChargeItems(contextByChargeItemId, windowAlignedChargeItems);
        List<OutpatientFeeDetailChargePaymentLinkQueryModel> windowAlignedLinks =
            this.buildPaymentLinksFromContexts(windowAlignedChargeItems, windowAlignedContexts);
        Map<Long, ChargeItem> preloadedById = new LinkedHashMap<>();
        LinkedHashSet<Long> resolvedChargeItemIds = new LinkedHashSet<>();
        for (ChargeItem chargeItem : windowAlignedChargeItems) {
            if (chargeItem != null && chargeItem.getId() != null) {
                preloadedById.put(chargeItem.getId(), chargeItem);
                resolvedChargeItemIds.add(chargeItem.getId());
            }
        }
        query.setPaymentChargeItemLinks(windowAlignedLinks);
        query.setPaymentContextByChargeItemId(windowAlignedContexts);
        query.setPreloadedChargeItemsById(preloadedById);
        query.setPaymentsInScope(List.of());
        query.setResolvedChargeItemScope(new ArrayList<>(resolvedChargeItemIds));
        query.setResolvedEncounterScope(new ArrayList<>(pageEncounterIds));
        query.setResolvedPaymentChargeItemLinks(windowAlignedLinks);
        query.setCachedChargeRows(null);
    }

    /**
     * 将本页账单写入 pageScope 字段。
     *
     * @param query            查询
     * @param pageChargeItems  本页实体
     * @param pageEncounterIds 本页就诊
     */
    private void writeInpatientPageScopeFromChargeItems(
        OutpatientFeeDetailPageQuery query,
        List<ChargeItem> pageChargeItems,
        List<Long> pageEncounterIds) {
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> contexts =
            this.reportChargeBillSummarizeScopeSupport.buildSyntheticPaymentContextByChargeItemId(pageChargeItems);
        List<OutpatientFeeDetailChargePaymentLinkQueryModel> links =
            this.buildPaymentLinksFromContexts(pageChargeItems, contexts);
        Map<Long, ChargeItem> preloadedById = new LinkedHashMap<>();
        LinkedHashSet<Long> chargeItemIds = new LinkedHashSet<>();
        for (ChargeItem chargeItem : pageChargeItems) {
            if (chargeItem != null && chargeItem.getId() != null) {
                preloadedById.put(chargeItem.getId(), chargeItem);
                chargeItemIds.add(chargeItem.getId());
            }
        }
        query.setPaymentChargeItemLinks(links);
        query.setPaymentContextByChargeItemId(contexts);
        query.setPreloadedChargeItemsById(preloadedById);
        query.setPaymentsInScope(List.of());
        query.setResolvedChargeItemScope(new ArrayList<>(chargeItemIds));
        query.setResolvedEncounterScope(new ArrayList<>(pageEncounterIds));
        query.setResolvedPaymentChargeItemLinks(links);
        query.setCachedChargeRows(null);
    }

    /**
     * 写入空明细分页 scope。
     *
     * @param query 查询
     */
    private void writeEmptyInpatientPageScopes(OutpatientFeeDetailPageQuery query) {
        this.clearInpatientFeeDetailScopesToEmpty(query);
        query.setPageScopeOnly(Boolean.TRUE);
        query.setResolvedEncounterPageTotal(0L);
        query.setResolvedFeeDetailMatchedEncounterIds(List.of());
        query.setResolvedFeeDetailMatchedChargeItemIds(List.of());
        query.setResolvedSaleAmountTotal(MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO));
    }

    /**
     * 清空住院费用明细 scope 字段。
     *
     * @param query 查询
     */
    private void clearInpatientFeeDetailScopesToEmpty(OutpatientFeeDetailPageQuery query) {
        query.setPaymentChargeItemLinks(List.of());
        query.setPaymentContextByChargeItemId(Map.of());
        query.setPreloadedChargeItemsById(Map.of());
        query.setPaymentsInScope(List.of());
        query.setResolvedChargeItemScope(List.of());
        query.setResolvedEncounterScope(List.of());
        query.setResolvedPaymentChargeItemLinks(List.of());
        query.setCachedChargeRows(null);
        query.setResolvedFeeDetailMatchedChargeItemIds(List.of());
    }

    /**
     * 是否需要行级硬筛选。
     *
     * @param query 查询
     * @return 需要时 true
     */
    private boolean needsInpatientChargeLevelHardFilter(OutpatientFeeDetailPageQuery query) {
        if (StringUtils.isNotEmpty(query.getProductNameKeyword())
            || StringUtils.isNotEmpty(query.getProductCodeKeyword())) {
            return true;
        }
        if (query.getSubCategoryCodes() != null && !query.getSubCategoryCodes().isEmpty()) {
            return true;
        }
        if (StringUtils.isNotEmpty(query.getFeeNatureContractNo())) {
            return true;
        }
        return false;
    }

    /**
     * 投影行级硬筛（项目/细分类/费用性质）。
     *
     * @param projections 投影
     * @param query       查询
     * @return 命中投影
     */
    private List<FeeDetailChargeItemFilterProjection> filterInpatientProjectionsByHardFilters(
        List<FeeDetailChargeItemFilterProjection> projections,
        OutpatientFeeDetailPageQuery query) {
        if (projections == null || projections.isEmpty()) {
            return List.of();
        }
        List<ChargeItem> stubs = new ArrayList<>(projections.size());
        Map<Long, FeeDetailChargeItemFilterProjection> projectionById = new LinkedHashMap<>();
        for (FeeDetailChargeItemFilterProjection projection : projections) {
            if (projection == null || projection.getId() == null) {
                continue;
            }
            // Pre：硬筛 stub 仅填 fin_type/关键字/费用性质所需字段；不设 unit_price（投影未选）
            ChargeItem stub = new ChargeItem();
            stub.setId(projection.getId());
            stub.setEncounterId(projection.getEncounterId());
            stub.setProductTable(projection.getProductTable());
            stub.setProductId(projection.getProductId());
            stub.setAccountId(projection.getAccountId());
            stub.setDefinitionId(projection.getDefinitionId());
            // Pre：挂号费无 product_* 时靠 generate_source/service_table 回落 healthcare_service 锚点
            stub.setGenerateSourceEnum(projection.getGenerateSourceEnum());
            stub.setServiceTable(projection.getServiceTable());
            stub.setTotalPrice(projection.getTotalPrice());
            stubs.add(stub);
            projectionById.put(projection.getId(), projection);
        }
        List<ChargeItem> matchedStubs = this.filterInpatientChargeItemsByHardFilters(stubs, query);
        List<FeeDetailChargeItemFilterProjection> matched = new ArrayList<>();
        for (ChargeItem stub : matchedStubs) {
            if (stub == null || stub.getId() == null) {
                continue;
            }
            FeeDetailChargeItemFilterProjection projection = projectionById.get(stub.getId());
            if (projection != null) {
                matched.add(projection);
            }
        }
        return matched;
    }

    /**
     * 实体行级硬筛（项目/细分类/费用性质）。
     *
     * @param chargeItems 候选
     * @param query       查询
     * @return 命中实体
     */
    private List<ChargeItem> filterInpatientChargeItemsByHardFilters(
        List<ChargeItem> chargeItems,
        OutpatientFeeDetailPageQuery query) {
        if (chargeItems == null || chargeItems.isEmpty()) {
            return List.of();
        }
        Set<Long> feeNatureMatchedChargeItemIds =
            this.reportPatientSettlementContextAssembler.filterChargeItemIdsByAccountContractNo(
                chargeItems, query.getFeeNatureContractNo());
        if (feeNatureMatchedChargeItemIds != null && feeNatureMatchedChargeItemIds.isEmpty()) {
            return List.of();
        }
        boolean filterByProductKeyword = StringUtils.isNotEmpty(query.getProductNameKeyword())
            || StringUtils.isNotEmpty(query.getProductCodeKeyword());
        boolean filterBySubCategory = query.getSubCategoryCodes() != null
            && !query.getSubCategoryCodes().isEmpty();
        Map<String, ProductDefinitionDisplayDto> productMap = Map.of();
        if (filterByProductKeyword) {
            productMap = this.loadProductMapForChargeItems(chargeItems);
        }
        Map<Long, String> finTypeByChargeItemId = Map.of();
        if (filterBySubCategory) {
            finTypeByChargeItemId =
                this.dailySettlementFinTypeAmountLoader.mapFinTypeCodeByChargeItemId(chargeItems);
        }
        List<ChargeItem> matched = new ArrayList<>();
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            if (feeNatureMatchedChargeItemIds != null
                && !feeNatureMatchedChargeItemIds.contains(chargeItem.getId())) {
                continue;
            }
            if (filterByProductKeyword && !this.matchesProductKeywords(chargeItem, productMap, query)) {
                continue;
            }
            if (filterBySubCategory
                && !this.matchesSubCategoryCodes(chargeItem, finTypeByChargeItemId, query.getSubCategoryCodes())) {
                continue;
            }
            matched.add(chargeItem);
        }
        return matched;
    }

    /**
     * 住院费用明细统一 scope：{@code entered_date} 窗 + 结算状态白名单 + 住院就诊；退费 Tab 空结果。
     *
     * <p>供<strong>汇总/导出</strong>；明细分页禁止调用本方法装满月已结实体。</p>
     *
     * @param query 须含日期窗；可含收费人白名单与 {@code allowedChargeItemStatusCodes}
     */
    private void prepareInpatientFeeDetailScopesFromChargeBill(OutpatientFeeDetailPageQuery query) {
        if (query == null) {
            throw new IllegalArgumentException("inpatient fee detail query is required");
        }
        if (query.getBillDateFrom() == null || query.getBillDateTo() == null) {
            throw new IllegalArgumentException("billDateFrom and billDateTo are required");
        }
        // Gate：退费 Tab 在净口径下无行
        if (OutpatientFeeDetailConstants.TRADE_DIRECTION_REFUND.equals(query.getTradeDirection())) {
            this.clearInpatientFeeDetailScopesToEmpty(query);
            return;
        }
        List<String> allowedStatusCodes = this.resolveAllowedChargeItemStatusCodes(query);
        query.setAllowedChargeItemStatusCodes(allowedStatusCodes);
        LocalDateTime windowFrom = query.getBillDateFrom();
        LocalDateTime windowToExclusive =
            ReportDateTimeWindowSupport.toExclusiveEnd(query.getBillDateTo());
        // Pre：已结 entered_date；待结 occurrence_time
        WindowChargeLoadResult windowLoad = this.loadInpatientFeeDetailWindowChargeItems(
            windowFrom, windowToExclusive, query.getEntererMatchIds(), allowedStatusCodes);
        List<ChargeItem> windowChargeItems = windowLoad.chargeItems;
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        for (ChargeItem chargeItem : windowChargeItems) {
            if (chargeItem != null && chargeItem.getEncounterId() != null) {
                encounterIds.add(chargeItem.getEncounterId());
            }
        }
        Set<Long> impEncounterIds = this.filterEncounterIdsByClass(encounterIds, EncounterClass.IMP);
        List<ChargeItem> impChargeItems = new ArrayList<>();
        for (ChargeItem chargeItem : windowChargeItems) {
            if (chargeItem == null || chargeItem.getId() == null || chargeItem.getEncounterId() == null) {
                continue;
            }
            if (!impEncounterIds.contains(chargeItem.getEncounterId())) {
                continue;
            }
            impChargeItems.add(chargeItem);
        }
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> contextByChargeItemId =
            this.reportChargeBillSummarizeScopeSupport.buildSyntheticPaymentContextByChargeItemId(impChargeItems);
        // Asm：待结列业务时间 = 账单 occurrence_time（禁止再扫 Procedure/发放）；已结保持 entered_date
        this.applyPendingBillDatesFromOccurrence(impChargeItems, contextByChargeItemId);
        // Asm：最终列业务时间须落在查询日窗（待结按 occurrence；已结按 entered_date）
        List<ChargeItem> windowAlignedChargeItems = this.filterChargeItemsByFinalBillDateWindow(
            impChargeItems, contextByChargeItemId, windowFrom, windowToExclusive);
        // Pre：同日反结源 SETTLED 剔除（一次 REFUNDED 快照；无反结空集短路）
        Set<Long> reverseSettledSourceIds =
            this.loadInpatientReverseSettledSourceChargeItemIds(query);
        List<ChargeItem> effectiveChargeItems =
            this.excludeReverseSettledSourceChargeItems(windowAlignedChargeItems, reverseSettledSourceIds);
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> windowAlignedContexts =
            this.filterContextsByChargeItems(contextByChargeItemId, effectiveChargeItems);
        // Asm：链路必须复用已覆盖的 context，禁止再 buildSynthetic（会把待结 billDate 冲回 occurrence）
        // 注：查询/汇总/导出热路径禁止再扫 Payment 叠优惠（性能）
        List<OutpatientFeeDetailChargePaymentLinkQueryModel> windowAlignedLinks =
            this.buildPaymentLinksFromContexts(effectiveChargeItems, windowAlignedContexts);
        Map<Long, ChargeItem> preloadedById = new LinkedHashMap<>();
        for (ChargeItem chargeItem : effectiveChargeItems) {
            if (chargeItem != null && chargeItem.getId() != null) {
                preloadedById.put(chargeItem.getId(), chargeItem);
            }
        }
        query.setPaymentChargeItemLinks(windowAlignedLinks);
        query.setPaymentContextByChargeItemId(windowAlignedContexts);
        query.setResolvedPaymentChargeItemLinks(windowAlignedLinks);
        query.setPreloadedChargeItemsById(preloadedById);
        query.setPaymentsInScope(List.of());
        query.setPageScopeOnly(Boolean.FALSE);
        this.narrowInpatientFeeDetailScopesAfterCandidates(query);
    }

    /**
     * 用已定稿的 payment 上下文组装 charge↔payment 链路（待结 billDate 已按 occurrence 定稿）。
     *
     * @param chargeItems             裁剪后账单
     * @param contextByChargeItemId   已覆盖 billDate 的上下文
     * @return 链路列表
     */
    private List<OutpatientFeeDetailChargePaymentLinkQueryModel> buildPaymentLinksFromContexts(
        List<ChargeItem> chargeItems,
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> contextByChargeItemId) {
        List<OutpatientFeeDetailChargePaymentLinkQueryModel> links = new ArrayList<>();
        if (chargeItems == null || chargeItems.isEmpty() || contextByChargeItemId == null) {
            return links;
        }
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            OutpatientFeeDetailPaymentContextQueryModel context = contextByChargeItemId.get(chargeItem.getId());
            if (context == null) {
                continue;
            }
            OutpatientFeeDetailChargePaymentLinkQueryModel link =
                new OutpatientFeeDetailChargePaymentLinkQueryModel();
            link.setChargeItemId(chargeItem.getId());
            link.setPaymentContext(context);
            links.add(link);
        }
        return links;
    }

    /**
     * 待结账单「业务时间」列 = {@code occurrence_time}（已结不改，仍用 {@code entered_date}）。
     *
     * <p>禁止再按 Procedure / 发放轴覆盖；与装载窗同字段，避免二次扫执行记录。</p>
     *
     * @param chargeItems             候选账单（含已结+待结）
     * @param contextByChargeItemId   合成上下文（待结 billDate 被覆盖）
     */
    private void applyPendingBillDatesFromOccurrence(
        List<ChargeItem> chargeItems,
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> contextByChargeItemId) {
        if (chargeItems == null || chargeItems.isEmpty() || contextByChargeItemId == null) {
            return;
        }
        String pendingCode = ChargeItemStatus.PENDING_SETTLEMENT.getCode();
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            if (!pendingCode.equals(chargeItem.getStatusEnum())) {
                continue;
            }
            OutpatientFeeDetailPaymentContextQueryModel context = contextByChargeItemId.get(chargeItem.getId());
            if (context == null) {
                continue;
            }
            context.setBillDate(chargeItem.getOccurrenceTime());
        }
    }

    /**
     * 按最终「业务时间」列（context.billDate）裁剪账单，保证筛日 = 列日。
     *
     * @param chargeItems             候选账单
     * @param contextByChargeItemId   合成上下文（含最终 billDate）
     * @param windowFrom              日起（含）
     * @param windowToExclusive       日止（不含）
     * @return 列业务时间落在窗内的账单
     */
    private List<ChargeItem> filterChargeItemsByFinalBillDateWindow(
        List<ChargeItem> chargeItems,
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> contextByChargeItemId,
        LocalDateTime windowFrom,
        LocalDateTime windowToExclusive) {
        List<ChargeItem> kept = new ArrayList<>();
        if (chargeItems == null || chargeItems.isEmpty()) {
            return kept;
        }
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            OutpatientFeeDetailPaymentContextQueryModel context = null;
            if (contextByChargeItemId != null) {
                context = contextByChargeItemId.get(chargeItem.getId());
            }
            if (context == null || context.getBillDate() == null) {
                continue;
            }
            LocalDateTime billDate = context.getBillDate();
            // 窗外：列时间与筛日不一致，剔除
            if (billDate.isBefore(windowFrom) || !billDate.isBefore(windowToExclusive)) {
                continue;
            }
            kept.add(chargeItem);
        }
        return kept;
    }

    /**
     * 仅保留仍在结果集中的账单上下文。
     *
     * @param contextByChargeItemId 原上下文
     * @param chargeItems           裁剪后账单
     * @return 子集上下文
     */
    private Map<Long, OutpatientFeeDetailPaymentContextQueryModel> filterContextsByChargeItems(
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> contextByChargeItemId,
        List<ChargeItem> chargeItems) {
        Map<Long, OutpatientFeeDetailPaymentContextQueryModel> kept = new LinkedHashMap<>();
        if (contextByChargeItemId == null || contextByChargeItemId.isEmpty()
            || chargeItems == null || chargeItems.isEmpty()) {
            return kept;
        }
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            OutpatientFeeDetailPaymentContextQueryModel context = contextByChargeItemId.get(chargeItem.getId());
            if (context != null) {
                kept.put(chargeItem.getId(), context);
            }
        }
        return kept;
    }

    /**
     * 按结算状态白名单拉住院费用明细时间窗账单。
     *
     * <p>已结：{@code entered_date}（列与窗同为结算戳）。待结：{@code occurrence_time}。
     * 装配后按最终列时间再裁一次日窗。</p>
     *
     * @param windowFrom         日起（含）
     * @param windowToExclusive  日止（不含）
     * @param entererMatchIds    收费人白名单；仅作用于已结查询
     * @param allowedStatusCodes 状态白名单
     * @return 账单行 + 待结业务时间覆盖
     */
    private WindowChargeLoadResult loadInpatientFeeDetailWindowChargeItems(
        LocalDateTime windowFrom,
        LocalDateTime windowToExclusive,
        List<Long> entererMatchIds,
        List<String> allowedStatusCodes) {
        boolean includeSettled = false;
        boolean includePending = false;
        for (String statusCode : allowedStatusCodes) {
            if (ChargeItemStatus.SETTLED.getCode().equals(statusCode)) {
                includeSettled = true;
            }
            if (ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(statusCode)) {
                includePending = true;
            }
        }
        LinkedHashMap<Long, ChargeItem> byId = new LinkedHashMap<>();
        Map<Long, LocalDateTime> billDateOverrideByChargeItemId = new HashMap<>();
        // 已结：先按日窗取就诊 id → 收窄 IMP → 再按就诊 IN 装实体（禁止先装 AMB+IMP 全日窗实体）
        if (includeSettled) {
            List<Long> windowEncounterIds =
                this.chargeItemQueryService.listDistinctEncounterIdsByEnteredDateWindow(
                    windowFrom,
                    windowToExclusive,
                    List.of(ChargeItemStatus.SETTLED.getCode()),
                    entererMatchIds);
            Set<Long> impEncounterIds =
                this.filterEncounterIdsByClass(new LinkedHashSet<>(windowEncounterIds), EncounterClass.IMP);
            if (!impEncounterIds.isEmpty()) {
                List<ChargeItem> settledRows =
                    this.chargeItemQueryService.listChargeItemsByEncounterIdsInEnteredDateWindow(
                        impEncounterIds,
                        windowFrom,
                        windowToExclusive,
                        List.of(ChargeItemStatus.SETTLED.getCode()),
                        entererMatchIds,
                        null);
                for (ChargeItem chargeItem : settledRows) {
                    if (chargeItem != null && chargeItem.getId() != null) {
                        byId.put(chargeItem.getId(), chargeItem);
                    }
                }
            }
        }
        if (includePending) {
            this.appendPendingChargeItemsByOccurrenceWindow(
                windowFrom, windowToExclusive, byId, billDateOverrideByChargeItemId);
        }
        return new WindowChargeLoadResult(new ArrayList<>(byId.values()), billDateOverrideByChargeItemId);
    }

    /**
     * 待结装载：仅按账单 {@code occurrence_time} 窗拉 {@code PENDING_SETTLEMENT}。
     *
     * <p>两步：先 distinct 就诊 Long → 收窄 IMP → 再按就诊 IN 装实体。
     * 禁止先扫 Procedure/发放轴；禁止先装 AMB+IMP 全日窗待结实体再内存滤门诊。</p>
     *
     * @param windowFrom                       日起（含）
     * @param windowToExclusive                日止（不含）
     * @param byId                             去重账单累积
     * @param billDateOverrideByChargeItemId   业务时间覆盖（occurrence）
     */
    private void appendPendingChargeItemsByOccurrenceWindow(
        LocalDateTime windowFrom,
        LocalDateTime windowToExclusive,
        LinkedHashMap<Long, ChargeItem> byId,
        Map<Long, LocalDateTime> billDateOverrideByChargeItemId) {
        String pendingCode = ChargeItemStatus.PENDING_SETTLEMENT.getCode();
        // Pre：仅 Long 去重，禁止满窗装 AMB+IMP 待结实体
        List<Long> windowEncounterIds =
            this.chargeItemQueryService.listDistinctEncounterIdsByOccurrenceTimeWindow(
                windowFrom,
                windowToExclusive,
                List.of(pendingCode),
                null);
        Set<Long> impEncounterIds =
            this.filterEncounterIdsByClass(new LinkedHashSet<>(windowEncounterIds), EncounterClass.IMP);
        // Gate：窗内无住院待结就诊 → 不写入累积
        if (impEncounterIds.isEmpty()) {
            return;
        }
        List<ChargeItem> occurrencePending =
            this.chargeItemQueryService.listChargeItemsByEncounterIdsInOccurrenceTimeWindow(
                impEncounterIds,
                windowFrom,
                windowToExclusive,
                List.of(pendingCode),
                null,
                null);
        for (ChargeItem chargeItem : occurrencePending) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            byId.put(chargeItem.getId(), chargeItem);
            if (chargeItem.getOccurrenceTime() != null) {
                billDateOverrideByChargeItemId.put(chargeItem.getId(), chargeItem.getOccurrenceTime());
            }
        }
    }

    /**
     * 时间窗账单加载结果。
     */
    private static final class WindowChargeLoadResult {
        private final List<ChargeItem> chargeItems;
        private final Map<Long, LocalDateTime> billDateOverrideByChargeItemId;

        private WindowChargeLoadResult(
            List<ChargeItem> chargeItems,
            Map<Long, LocalDateTime> billDateOverrideByChargeItemId) {
            this.chargeItems = chargeItems;
            this.billDateOverrideByChargeItemId = billDateOverrideByChargeItemId;
        }
    }

    /**
     * 解析住院费用明细结算状态白名单；空则默认已结+待结算。
     *
     * @param query 可含 {@code allowedChargeItemStatusCodes}（由 Mapper 按筛选项写入）
     * @return 非空状态码列表
     */
    private List<String> resolveAllowedChargeItemStatusCodes(OutpatientFeeDetailPageQuery query) {
        List<String> configured = query.getAllowedChargeItemStatusCodes();
        if (configured != null && !configured.isEmpty()) {
            LinkedHashSet<String> normalized = new LinkedHashSet<>();
            for (String statusCode : configured) {
                if (StringUtils.isNotEmpty(statusCode)) {
                    normalized.add(statusCode.trim());
                }
            }
            if (!normalized.isEmpty()) {
                return new ArrayList<>(normalized);
            }
        }
        // 缺省：仅已结（与 Mapper 空 settlementStatus → SETTLED 同口径；待结须显式传）
        List<String> defaults = new ArrayList<>();
        defaults.add(ChargeItemStatus.SETTLED.getCode());
        return defaults;
    }

    /**
     * 在已写入候选链路后收窄科室/患者/项目等。
     *
     * @param query 已含 paymentChargeItemLinks
     */
    private void narrowInpatientFeeDetailScopesAfterCandidates(OutpatientFeeDetailPageQuery query) {
        List<OutpatientFeeDetailChargePaymentLinkQueryModel> paymentChargeItemLinks = query.getPaymentChargeItemLinks();
        if (paymentChargeItemLinks == null || paymentChargeItemLinks.isEmpty()) {
            // payment 无命中时短路，后续 ChargeItem 分页直接返回空页
            query.setResolvedChargeItemScope(List.of());
            query.setResolvedEncounterScope(List.of());
            query.setResolvedPaymentChargeItemLinks(List.of());
            return;
        }
        LinkedHashSet<Long> uniqueChargeItemIds = new LinkedHashSet<>();
        for (OutpatientFeeDetailChargePaymentLinkQueryModel link : paymentChargeItemLinks) {
            if (link != null && link.getChargeItemId() != null) {
                uniqueChargeItemIds.add(link.getChargeItemId());
            }
        }
        if (uniqueChargeItemIds.isEmpty()) {
            query.setResolvedChargeItemScope(List.of());
            query.setResolvedEncounterScope(List.of());
            query.setResolvedPaymentChargeItemLinks(List.of());
            return;
        }
        // Pre：在候选 scope 内再收窄挂号科室/患者/项目/细分类
        ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
        loadCmd.setIds(new ArrayList<>(uniqueChargeItemIds));
        Map<Long, ChargeItem> preloaded = query.getPreloadedChargeItemsById();
        List<ChargeItem> chargeItems;
        Map<Long, ChargeItem> chargeItemById = new LinkedHashMap<>();
        boolean reusePreloaded = false;
        if (preloaded != null && !preloaded.isEmpty()) {
            reusePreloaded = true;
            for (Long chargeItemId : uniqueChargeItemIds) {
                if (chargeItemId == null || !preloaded.containsKey(chargeItemId)) {
                    reusePreloaded = false;
                    break;
                }
            }
        }
        if (reusePreloaded) {
            for (Long chargeItemId : uniqueChargeItemIds) {
                chargeItemById.put(chargeItemId, preloaded.get(chargeItemId));
            }
            chargeItems = new ArrayList<>(chargeItemById.values());
        } else {
            chargeItems = this.chargeItemQueryService.loadChargeItemsByIds(loadCmd);
            for (ChargeItem chargeItem : chargeItems) {
                if (chargeItem != null && chargeItem.getId() != null) {
                    chargeItemById.put(chargeItem.getId(), chargeItem);
                }
            }
        }
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem != null && chargeItem.getEncounterId() != null) {
                encounterIds.add(chargeItem.getEncounterId());
            }
        }
        Set<Long> allowedEncounterIds = this.resolveAllowedEncounterIds(query, encounterIds);
        Set<Long> feeNatureMatchedChargeItemIds =
            this.reportPatientSettlementContextAssembler.filterChargeItemIdsByAccountContractNo(
                chargeItems, query.getFeeNatureContractNo());
        if (feeNatureMatchedChargeItemIds != null && feeNatureMatchedChargeItemIds.isEmpty()) {
            query.setResolvedChargeItemScope(List.of());
            query.setResolvedEncounterScope(List.of());
            query.setResolvedPaymentChargeItemLinks(List.of());
            return;
        }
        Set<Long> allowedEncounterIdSet = new HashSet<>(allowedEncounterIds);
        boolean filterByProductKeyword = StringUtils.isNotEmpty(query.getProductNameKeyword())
            || StringUtils.isNotEmpty(query.getProductCodeKeyword());
        boolean filterBySubCategory = query.getSubCategoryCodes() != null
            && !query.getSubCategoryCodes().isEmpty();
        Map<String, ProductDefinitionDisplayDto> productMap = Map.of();
        if (filterByProductKeyword) {
            productMap = this.loadProductMapForChargeItems(chargeItems);
        }
        Map<Long, String> finTypeByChargeItemId = Map.of();
        if (filterBySubCategory) {
            finTypeByChargeItemId =
                this.dailySettlementFinTypeAmountLoader.mapFinTypeCodeByChargeItemId(chargeItems);
        }
        LinkedHashSet<Long> filteredChargeItemIds = new LinkedHashSet<>();
        LinkedHashSet<Long> filteredEncounterIds = new LinkedHashSet<>();
        List<OutpatientFeeDetailChargePaymentLinkQueryModel> filteredLinks = new ArrayList<>();
        for (OutpatientFeeDetailChargePaymentLinkQueryModel link : paymentChargeItemLinks) {
            if (link == null || link.getChargeItemId() == null) {
                continue;
            }
            ChargeItem chargeItem = chargeItemById.get(link.getChargeItemId());
            if (chargeItem == null) {
                continue;
            }
            if (!this.isInpatientFeeDetailChargeStatus(chargeItem.getStatusEnum(), query)) {
                continue;
            }
            if (chargeItem.getEncounterId() == null || !allowedEncounterIdSet.contains(chargeItem.getEncounterId())) {
                continue;
            }
            // 开立科室：按账单 requesting_org_id 收窄
            if (!query.resolveRequestingOrgIdsForFilter().isEmpty()
                    && !query.resolveRequestingOrgIdsForFilter().contains(chargeItem.getRequestingOrgId())) {
                continue;
            }
            if (feeNatureMatchedChargeItemIds != null
                && !feeNatureMatchedChargeItemIds.contains(chargeItem.getId())) {
                continue;
            }
            if (filterByProductKeyword && !this.matchesProductKeywords(chargeItem, productMap, query)) {
                continue;
            }
            if (filterBySubCategory
                && !this.matchesSubCategoryCodes(chargeItem, finTypeByChargeItemId, query.getSubCategoryCodes())) {
                continue;
            }
            filteredChargeItemIds.add(chargeItem.getId());
            filteredEncounterIds.add(chargeItem.getEncounterId());
            filteredLinks.add(link);
        }
        query.setResolvedChargeItemScope(new ArrayList<>(filteredChargeItemIds));
        query.setResolvedEncounterScope(new ArrayList<>(filteredEncounterIds));
        query.setResolvedPaymentChargeItemLinks(filteredLinks);
        Map<Long, ChargeItem> filteredChargeItemById = new LinkedHashMap<>();
        for (Long chargeItemId : filteredChargeItemIds) {
            ChargeItem chargeItem = chargeItemById.get(chargeItemId);
            if (chargeItem != null) {
                filteredChargeItemById.put(chargeItemId, chargeItem);
            }
        }
        query.setPreloadedChargeItemsById(filteredChargeItemById);
        query.setCachedChargeRows(null);
    }

    /**
     * 按就诊类别收窄就诊主键集合。
     *
     * <p>IMP/AMB 走仓储 {@code id IN + class_enum} 下推，禁止先水合窗内全部就诊再内存滤
     * （国基十月已结 distinct 可达千级 AMB，会拖慢住院报表）。</p>
     *
     * @param encounterIds   候选就诊
     * @param encounterClass 目标类别
     * @return 命中类别的就诊 id
     */
    private Set<Long> filterEncounterIdsByClass(
        Set<Long> encounterIds,
        EncounterClass encounterClass) {
        if (encounterIds == null || encounterIds.isEmpty() || encounterClass == null) {
            return Set.of();
        }
        // Pre：住院报表主路径 — class 下推只回 IMP 主键
        if (EncounterClass.IMP.equals(encounterClass)) {
            return new LinkedHashSet<>(
                this.encounterQueryService.filterInpatientImpEncounterIds(encounterIds));
        }
        // Pre：对称 AMB（本 Support 几乎只用 IMP；保留以免误调全量水合）
        if (EncounterClass.AMB.equals(encounterClass)) {
            return new LinkedHashSet<>(
                this.encounterQueryService.filterOutpatientAmbEncounterIds(encounterIds));
        }
        List<Encounter> encounters = this.encounterQueryService.listEncounterEntitiesByIds(encounterIds);
        LinkedHashSet<Long> matched = new LinkedHashSet<>();
        String classCode = encounterClass.getCode();
        for (Encounter encounter : encounters) {
            if (encounter == null || encounter.getId() == null) {
                continue;
            }
            if (classCode.equals(encounter.getClassEnum())) {
                matched.add(encounter.getId());
            }
        }
        return matched;
    }

    /**
     * 在 payment 候选就诊集合上叠加住院科室与患者关键字收窄。
     *
     * <p>科室筛选仅在 payment 已命中的候选就诊上过滤 organization_id，禁止拉取该科室历史全部 IMP 就诊。</p>
     */
    private Set<Long> resolveAllowedEncounterIds(OutpatientFeeDetailPageQuery query, Set<Long> candidateEncounterIds) {
        if (candidateEncounterIds == null || candidateEncounterIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> allowed = new HashSet<>(candidateEncounterIds);
        boolean filterByDepartment = query.getRegistrationDepartmentId() != null;
        boolean filterByPatient = StringUtils.isNotEmpty(query.getPatientKeyword());
        // 无科室/患者二次条件时直接返回 payment 候选
        if (!filterByDepartment && !filterByPatient) {
            return allowed;
        }
        // Pre：只加载候选就诊实体，禁止按科室全表扫 IMP
        List<Encounter> encounters = this.encounterQueryService.listEncounterEntitiesByIds(allowed);
        Long departmentId = query.getRegistrationDepartmentId();
        Set<Long> departmentMatched = new HashSet<>();
        for (Encounter encounter : encounters) {
            if (encounter == null || encounter.getId() == null) {
                continue;
            }
            if (filterByDepartment) {
                // 住院科室 = Encounter.organization_id；并收窄 IMP
                if (!departmentId.equals(encounter.getOrganizationId())) {
                    continue;
                }
                if (!EncounterClass.IMP.getCode().equals(encounter.getClassEnum())) {
                    continue;
                }
            }
            departmentMatched.add(encounter.getId());
        }
        if (!filterByPatient) {
            return departmentMatched;
        }
        String keyword = query.getPatientKeyword().trim();
        List<Long> patientIds = this.patientQueryService.listPatientIdsByEncounterListKeyword(keyword);
        Set<Long> patientIdSet = new HashSet<>(patientIds);
        Set<Long> matchedEncounterIds = new HashSet<>();
        // 患者关键字：住院号 busNo 或姓名命中其一即可（在科室收窄后的集合上）
        for (Encounter encounter : encounters) {
            if (encounter == null || encounter.getId() == null) {
                continue;
            }
            if (!departmentMatched.contains(encounter.getId())) {
                continue;
            }
            if (encounter.getBusNo() != null
                && encounter.getBusNo().toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT))) {
                matchedEncounterIds.add(encounter.getId());
                continue;
            }
            if (encounter.getPatientId() != null && patientIdSet.contains(encounter.getPatientId())) {
                matchedEncounterIds.add(encounter.getId());
            }
        }
        return matchedEncounterIds;
    }

    /**
     * 为 scope 内 ChargeItem 批量加载产品定义 Map（复合键与 RM 一致）。
     */
    private Map<String, ProductDefinitionDisplayDto> loadProductMapForChargeItems(List<ChargeItem> chargeItems) {
        LinkedHashSet<String> dedupeKeys = new LinkedHashSet<>();
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
            if (lookup == null) {
                continue;
            }
            String compositeKey = ProductDefinitionKeyUtil.buildCompositeKey(
                lookup.getProductTableName(),
                lookup.getProductDefinitionId());
            if (compositeKey == null || !dedupeKeys.add(compositeKey)) {
                continue;
            }
            lookups.add(lookup);
        }
        if (lookups.isEmpty()) {
            return Map.of();
        }
        return this.productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
    }

    /**
     * 项目名称与院内编码筛选（BR-OP-FDT-007：双填 AND，单填单条件）。
     */
    private boolean matchesProductKeywords(
        ChargeItem chargeItem,
        Map<String, ProductDefinitionDisplayDto> productMap,
        OutpatientFeeDetailPageQuery query) {
        boolean hasName = StringUtils.isNotEmpty(query.getProductNameKeyword());
        boolean hasCode = StringUtils.isNotEmpty(query.getProductCodeKeyword());
        if (!hasName && !hasCode) {
            return true;
        }
        ProductDefinitionBatchLookup lookup = ChargeItemProductLookupHelper.buildLookupFromChargeItem(chargeItem);
        if (lookup == null) {
            // 缺 product 锚点无法满足项目筛选
            return false;
        }
        String key = ProductDefinitionKeyUtil.buildCompositeKey(
            lookup.getProductTableName(),
            lookup.getProductDefinitionId());
        ProductDefinitionDisplayDto product = productMap.get(key);
        if (product == null) {
            return false;
        }
        boolean nameMatched = true;
        boolean codeMatched = true;
        if (hasName) {
            // 项目名：通用名或商品名任一包含即命中（与药品目录关键字 OR 口径对齐）
            String nameKeyword = query.getProductNameKeyword().trim().toLowerCase(Locale.ROOT);
            boolean genericMatched = product.getProductName() != null
                && product.getProductName().toLowerCase(Locale.ROOT).contains(nameKeyword);
            boolean merchandiseMatched = product.getMerchandiseName() != null
                && product.getMerchandiseName().toLowerCase(Locale.ROOT).contains(nameKeyword);
            nameMatched = genericMatched || merchandiseMatched;
        }
        if (hasCode) {
            String codeKeyword = query.getProductCodeKeyword().trim().toLowerCase(Locale.ROOT);
            codeMatched = product.getProductBusNo() != null
                && product.getProductBusNo().toLowerCase(Locale.ROOT).contains(codeKeyword);
        }
        if (hasName && hasCode) {
            return nameMatched && codeMatched;
        }
        if (hasName) {
            return nameMatched;
        }
        return codeMatched;
    }

    /**
     * 细分类多选筛选（BR-OP-FDT-008；未传则不过滤；口径为 fin_type_code）。
     *
     * @param chargeItem            收费明细
     * @param finTypeByChargeItemId chargeItemId → fin_type_code
     * @param subCategoryCodes      细分类多选（fin_type_code）
     * @return 命中或未传筛选时 {@code true}
     */
    private boolean matchesSubCategoryCodes(
        ChargeItem chargeItem,
        Map<Long, String> finTypeByChargeItemId,
        List<String> subCategoryCodes) {
        if (subCategoryCodes == null || subCategoryCodes.isEmpty()) {
            return true;
        }
        if (chargeItem == null || chargeItem.getId() == null) {
            return false;
        }
        if (finTypeByChargeItemId == null) {
            return false;
        }
        String finTypeCode = finTypeByChargeItemId.get(chargeItem.getId());
        if (StringUtils.isEmpty(finTypeCode)) {
            // 无法解析财务类型时，细分类筛选视为未命中
            return false;
        }
        for (String code : subCategoryCodes) {
            if (code != null && code.equals(finTypeCode)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 住院费用明细纳入的 ChargeItem 状态：须落在请求白名单内。
     *
     * @param statusEnum 账单状态码
     * @param query      含 {@code allowedChargeItemStatusCodes}
     * @return 命中白名单时 {@code true}
     */
    private boolean isInpatientFeeDetailChargeStatus(String statusEnum, OutpatientFeeDetailPageQuery query) {
        if (StringUtils.isEmpty(statusEnum) || query == null) {
            return false;
        }
        List<String> allowed = query.getAllowedChargeItemStatusCodes();
        if (allowed == null || allowed.isEmpty()) {
            return ChargeItemStatus.SETTLED.getCode().equals(statusEnum)
                || ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(statusEnum);
        }
        for (String code : allowed) {
            if (statusEnum.equals(code)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 日窗一次装载住院反结源收费主键；无反结返回空集（上层零过滤成本）。
     *
     * <p>不按收费人收窄：反结经办人可与原结不同，漏剔会导致同日再结翻倍。</p>
     *
     * @param query 含 billDateFrom/To 的费用明细查询
     * @return 反结源 chargeItemId 集合；可空查询时为空集
     */
    private Set<Long> loadInpatientReverseSettledSourceChargeItemIds(OutpatientFeeDetailPageQuery query) {
        // Gate：缺查询或日窗则无法对账反结快照
        if (query == null) {
            return Set.of();
        }
        if (query.getBillDateFrom() == null || query.getBillDateTo() == null) {
            query.setInpatientReverseSettledSourceChargeItemIds(List.of());
            return Set.of();
        }
        // Pre：同请求已装载则复用，禁止汇总/分页路径重复扫 REFUNDED
        List<Long> cached = query.getInpatientReverseSettledSourceChargeItemIds();
        if (cached != null) {
            if (cached.isEmpty()) {
                return Set.of();
            }
            return new LinkedHashSet<>(cached);
        }
        Set<Long> sourceIds =
            this.paymentReconciliationQueryService.listInpatientReverseSettledSourceChargeItemIdsByBillDateWindow(
                query.getBillDateFrom(), query.getBillDateTo());
        if (sourceIds == null || sourceIds.isEmpty()) {
            query.setInpatientReverseSettledSourceChargeItemIds(List.of());
            return Set.of();
        }
        query.setInpatientReverseSettledSourceChargeItemIds(new ArrayList<>(sourceIds));
        return sourceIds;
    }

    /**
     * 从已装载账单中剔除反结源主键（内存过滤；排除集空则原样返回）。
     *
     * @param chargeItems              候选账单
     * @param reverseSettledSourceIds  反结源主键；空则不改
     * @return 剔除后的列表
     */
    private List<ChargeItem> excludeReverseSettledSourceChargeItems(
        List<ChargeItem> chargeItems,
        Set<Long> reverseSettledSourceIds) {
        if (chargeItems == null || chargeItems.isEmpty()) {
            return chargeItems;
        }
        // 无反结 → 禁止复制列表
        if (reverseSettledSourceIds == null || reverseSettledSourceIds.isEmpty()) {
            return chargeItems;
        }
        List<ChargeItem> kept = new ArrayList<>();
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null || chargeItem.getId() == null) {
                continue;
            }
            // 命中反结源快照：历史 SETTLED 终态，费用明细不得再累加
            if (reverseSettledSourceIds.contains(chargeItem.getId())) {
                continue;
            }
            kept.add(chargeItem);
        }
        return kept;
    }

    /**
     * 售价加总空值按 0（禁止把 SQL SUM 的 null 带进代数和）。
     *
     * @param amount 可空金额
     * @return 非 null 金额
     */
    private BigDecimal nullToZeroSale(BigDecimal amount) {
        if (amount == null) {
            return BigDecimal.ZERO;
        }
        return amount;
    }
}
