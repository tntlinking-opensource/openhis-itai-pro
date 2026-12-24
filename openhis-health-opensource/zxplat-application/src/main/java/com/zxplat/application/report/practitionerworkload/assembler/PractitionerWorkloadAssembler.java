/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.practitionerworkload.assembler;

import com.zxplat.application.report.practitionerworkload.dto.PractitionerWorkloadDepartmentSettlementRowDto;
import com.zxplat.application.report.practitionerworkload.dto.PractitionerWorkloadDetailLineDto;
import com.zxplat.application.report.practitionerworkload.dto.PractitionerWorkloadFinTypeRowDto;
import com.zxplat.application.shared.chargediscount.ChargeItemDiscountDisplaySupport;
import com.zxplat.application.report.practitionerworkload.dto.PractitionerWorkloadRegistrationRowDto;
import com.zxplat.application.report.practitionerworkload.dto.PractitionerWorkloadSummaryTotalsDto;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.PractitionerWorkloadChargeRowQueryModel;
import com.zxplat.domain.administration.chargeitem.query.PractitionerWorkloadFinTypeOrgSummaryQueryModel;
import com.zxplat.domain.administration.chargeitem.query.PractitionerWorkloadOverviewSummaryQueryModel;
import com.zxplat.domain.administration.chargeitem.query.PractitionerWorkloadRegistrationOrgSummaryQueryModel;
import com.zxplat.domain.administration.chargeitem.query.PractitionerWorkloadRequestDetailQueryModel;
import com.zxplat.domain.administration.healthcareservice.entity.HealthcareService;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.OutpatientFeeDetailPaymentContextQueryModel;
import com.zxplat.domain.share.constants.FeeDetailReportConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.PractitionerWorkloadConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 科室/医生工作量金额列与跨 org 合并装配（AS-RPT-001；DD-报表中心-进售价口径；金额刻度 **BR-MON-001**）。
 *
 * <p>只读展示计算；禁止承载筛选或持久化逻辑。售价=账单原价；优惠=售价−折后；实收=折后应收。
 * 行级金额 6 位；页脚售价等 {@link MonetaryAmountSupport#scaleSettle} 到 2 位，
 * 进价合计 {@link MonetaryAmountSupport#scalePurchaseSettle} 到 3 位。
 * 各科室结算人次口径对齐费用明细 **BR-RPT-OFD-009** / 本页 **BR-RPT-WKL-022**；
 * 院内合计只计父行（**BR-RPT-WKL-023**）。</p>
 */
@Component
@RequiredArgsConstructor
public class PractitionerWorkloadAssembler {

    private final ChargeItemDiscountDisplaySupport chargeItemDiscountDisplaySupport;

    /**
     * 按 fin_type_code 跨 org 合并汇总行（BR-RPT-WKL-016）。
     *
     * @param orgSummaries               领域 org 粒度汇总
     * @param finTypeCodeByDefinition    definitionId → fin_type_code
     * @param purchaseByOrgDefinitionKey orgId:definitionId → 进价合计
     * @param finTypeDisplayByCode       fin_type 字典展示
     * @return 合并后的 fin_type 行
     */
    public List<PractitionerWorkloadFinTypeRowDto> mergeFinTypeRowsAcrossOrgs(
        List<PractitionerWorkloadFinTypeOrgSummaryQueryModel> orgSummaries,
        Map<Long, String> finTypeCodeByDefinition,
        Map<String, BigDecimal> purchaseByOrgDefinitionKey,
        Map<String, String> finTypeDisplayByCode) {
        Map<String, PractitionerWorkloadFinTypeRowDto> merged = new LinkedHashMap<>();
        if (orgSummaries == null || orgSummaries.isEmpty()) {
            return new ArrayList<>();
        }
        for (PractitionerWorkloadFinTypeOrgSummaryQueryModel orgSummary : orgSummaries) {
            if (orgSummary == null || orgSummary.getDefinitionId() == null) {
                continue;
            }
            String finTypeCode = finTypeCodeByDefinition.get(orgSummary.getDefinitionId());
            if (StringUtils.isEmpty(finTypeCode)) {
                continue;
            }
            String finTypeKey = finTypeCode.trim();
            PractitionerWorkloadFinTypeRowDto row = merged.get(finTypeKey);
            if (row == null) {
                row = new PractitionerWorkloadFinTypeRowDto();
                row.setFinTypeCode(finTypeKey);
                String display = null;
                if (finTypeDisplayByCode != null) {
                    display = finTypeDisplayByCode.get(finTypeKey);
                }
                if (StringUtils.isNotEmpty(display)) {
                    row.setFinTypeDisplay(display.trim());
                } else {
                    row.setFinTypeDisplay(finTypeKey);
                }
                row.setSaleAmount(BigDecimal.ZERO);
                row.setDiscountAmount(BigDecimal.ZERO);
                row.setActualReceivedAmount(BigDecimal.ZERO);
                row.setPurchaseAmount(BigDecimal.ZERO);
                merged.put(finTypeKey, row);
            }
            // Asm：售价=账单行 total_price 加和（与明细同口径，禁止另算）
            BigDecimal sale = this.resolveSaleFromOrgSummary(orgSummary);
            row.setSaleAmount(row.getSaleAmount().add(MonetaryAmountSupport.nullToZero(sale)));
            BigDecimal discountGap = this.chargeItemDiscountDisplaySupport.resolveSignedGap(
                sale, orgSummary.getDiscountedAmountTotal());
            row.setDiscountAmount(row.getDiscountAmount().add(MonetaryAmountSupport.nullToZero(discountGap)));
            BigDecimal actualReceived = this.chargeItemDiscountDisplaySupport.resolveSignedReceivable(
                sale, orgSummary.getDiscountedAmountTotal());
            row.setActualReceivedAmount(
                row.getActualReceivedAmount().add(MonetaryAmountSupport.nullToZero(actualReceived)));
            String purchaseKey =
                this.buildOrgDefinitionKey(orgSummary.getRequestingOrgId(), orgSummary.getDefinitionId());
            BigDecimal purchase = BigDecimal.ZERO;
            if (purchaseByOrgDefinitionKey != null && purchaseKey != null) {
                BigDecimal bucketPurchase = purchaseByOrgDefinitionKey.get(purchaseKey);
                if (bucketPurchase != null) {
                    purchase = bucketPurchase;
                }
            }
            row.setPurchaseAmount(row.getPurchaseAmount().add(MonetaryAmountSupport.nullToZero(purchase)));
        }
        // Asm：跨 org 合并后各行金额归一到 6 位计算刻度（BR-MON-001）
        for (PractitionerWorkloadFinTypeRowDto row : merged.values()) {
            row.setSaleAmount(MonetaryAmountSupport.scaleCalc(row.getSaleAmount()));
            row.setDiscountAmount(MonetaryAmountSupport.scaleCalc(row.getDiscountAmount()));
            row.setActualReceivedAmount(MonetaryAmountSupport.scaleCalc(row.getActualReceivedAmount()));
            row.setPurchaseAmount(MonetaryAmountSupport.scaleCalc(row.getPurchaseAmount()));
        }
        return new ArrayList<>(merged.values());
    }

    /**
     * 按 serviceTypeId 跨 org 合并挂号净笔数（BR-RPT-WKL-016）。
     *
     * @param orgSummaries       领域 org 粒度号源汇总
     * @param serviceTypeById    号源类型主数据
     * @return 合并后的号源行
     */
    public List<PractitionerWorkloadRegistrationRowDto> mergeRegistrationRowsAcrossOrgs(
        List<PractitionerWorkloadRegistrationOrgSummaryQueryModel> orgSummaries,
        Map<Long, HealthcareService> serviceTypeById) {
        Map<String, PractitionerWorkloadRegistrationRowDto> merged = new LinkedHashMap<>();
        if (orgSummaries == null || orgSummaries.isEmpty()) {
            return new ArrayList<>();
        }
        for (PractitionerWorkloadRegistrationOrgSummaryQueryModel orgSummary : orgSummaries) {
            if (orgSummary == null) {
                continue;
            }
            Long serviceTypeId = orgSummary.getServiceTypeId();
            String mergeKey = "null";
            if (serviceTypeId != null) {
                mergeKey = String.valueOf(serviceTypeId);
            }
            PractitionerWorkloadRegistrationRowDto row = merged.get(mergeKey);
            if (row == null) {
                row = new PractitionerWorkloadRegistrationRowDto();
                row.setServiceTypeId(serviceTypeId);
                String serviceTypeName = null;
                if (serviceTypeId != null && serviceTypeById != null) {
                    HealthcareService healthcareService = serviceTypeById.get(serviceTypeId);
                    if (healthcareService != null) {
                        serviceTypeName = healthcareService.getName();
                    }
                }
                if (StringUtils.isNotEmpty(serviceTypeName)) {
                    row.setServiceTypeName(serviceTypeName.trim());
                } else if (serviceTypeId != null) {
                    row.setServiceTypeName(String.valueOf(serviceTypeId));
                }
                row.setNetChargeCount(0);
                merged.put(mergeKey, row);
            }
            row.setNetChargeCount(row.getNetChargeCount() + orgSummary.getNetChargeCount());
        }
        return new ArrayList<>(merged.values());
    }

    /**
     * 汇总 fin_type 行与号源行 → 页脚合计（结算刻度 2 位，**BR-MON-001**）。
     *
     * @param finTypeRows       fin_type 行
     * @param registrationRows  号源行
     * @return 合计 DTO
     */
    public PractitionerWorkloadSummaryTotalsDto assembleSummaryTotals(
        List<PractitionerWorkloadFinTypeRowDto> finTypeRows,
        List<PractitionerWorkloadRegistrationRowDto> registrationRows) {
        PractitionerWorkloadSummaryTotalsDto totals = new PractitionerWorkloadSummaryTotalsDto();
        totals.setSaleAmountTotal(BigDecimal.ZERO);
        totals.setDiscountAmountTotal(BigDecimal.ZERO);
        totals.setActualReceivedAmountTotal(BigDecimal.ZERO);
        totals.setPurchaseAmountTotal(BigDecimal.ZERO);
        totals.setMedicationSaleTotal(BigDecimal.ZERO);
        totals.setRegistrationNetCountTotal(0);
        // 结算人次由 assembleDepartmentSettlementPersonTimes 回填；先置 0 防空
        totals.setSettlementPersonTimesTotal(0);
        if (finTypeRows != null) {
            for (PractitionerWorkloadFinTypeRowDto row : finTypeRows) {
                if (row == null) {
                    continue;
                }
                totals.setSaleAmountTotal(
                    totals.getSaleAmountTotal().add(MonetaryAmountSupport.nullToZero(row.getSaleAmount())));
                totals.setDiscountAmountTotal(
                    totals.getDiscountAmountTotal().add(MonetaryAmountSupport.nullToZero(row.getDiscountAmount())));
                totals.setActualReceivedAmountTotal(
                    totals.getActualReceivedAmountTotal()
                        .add(MonetaryAmountSupport.nullToZero(row.getActualReceivedAmount())));
                totals.setPurchaseAmountTotal(
                    totals.getPurchaseAmountTotal().add(MonetaryAmountSupport.nullToZero(row.getPurchaseAmount())));
            }
        }
        if (registrationRows != null) {
            for (PractitionerWorkloadRegistrationRowDto row : registrationRows) {
                if (row == null || row.getNetChargeCount() == null) {
                    continue;
                }
                totals.setRegistrationNetCountTotal(totals.getRegistrationNetCountTotal() + row.getNetChargeCount());
            }
        }
        // Asm：页脚合计先 6 位加总再 settle（BR-MON-001），与明细同筛选加和
        totals.setSaleAmountTotal(MonetaryAmountSupport.scaleSettle(totals.getSaleAmountTotal()));
        totals.setDiscountAmountTotal(MonetaryAmountSupport.scaleSettle(totals.getDiscountAmountTotal()));
        totals.setActualReceivedAmountTotal(MonetaryAmountSupport.scaleSettle(totals.getActualReceivedAmountTotal()));
        // 进价页脚一律 3 位；售价等仍 2 位
        totals.setPurchaseAmountTotal(MonetaryAmountSupport.scalePurchaseSettle(totals.getPurchaseAmountTotal()));
        return totals;
    }

    /**
     * 从工作量候选收费行加总药品售价（独立块；已含于总售价，不剔除）。
     *
     * <p>识别锚点：{@code ChargeItem.service_table = med_medication_request}；金额取账单
     * {@code total_price} 代数和（与页脚售价同刻度）。
     * 排除 {@code parent_id} 非空子项（**BR-RPT-WKL-023**），与页脚/科室卡同命中集。</p>
     *
     * @param chargeRows 已收窄的工作量收费行；可空
     * @return 结算刻度药品售价合计；无行时为 0
     */
    public BigDecimal sumMedicationSaleAmount(List<PractitionerWorkloadChargeRowQueryModel> chargeRows) {
        BigDecimal medicationSale = BigDecimal.ZERO;
        if (chargeRows == null || chargeRows.isEmpty()) {
            return MonetaryAmountSupport.scaleSettle(medicationSale);
        }
        for (PractitionerWorkloadChargeRowQueryModel row : chargeRows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem chargeItem = row.getChargeItem();
            // 子项金额已含于父行；药品独立块与页脚售价同命中集，禁止双计
            if (chargeItem.getParentId() != null) {
                continue;
            }
            // 非药品锚点跳过
            if (!TableNameConstants.MED_MEDICATION_REQUEST.equals(chargeItem.getServiceTable())) {
                continue;
            }
            medicationSale = medicationSale.add(MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice()));
        }
        return MonetaryAmountSupport.scaleSettle(medicationSale);
    }

    /**
     * 回填药品售价独立块到合计 DTO。
     *
     * @param totals     页脚合计；空则忽略
     * @param chargeRows 候选收费行
     */
    public void applyMedicationSaleTotal(
        PractitionerWorkloadSummaryTotalsDto totals,
        List<PractitionerWorkloadChargeRowQueryModel> chargeRows) {
        if (totals == null) {
            return;
        }
        totals.setMedicationSaleTotal(this.sumMedicationSaleAmount(chargeRows));
    }

    /**
     * 回填外显汇总指标到页脚/卡片合计 DTO。
     *
     * @param totals   财务合计 DTO
     * @param overview 外显指标读模型
     */
    public void applyOverviewSummary(
        PractitionerWorkloadSummaryTotalsDto totals,
        PractitionerWorkloadOverviewSummaryQueryModel overview) {
        if (totals == null) {
            return;
        }
        totals.setEncounterCountTotal(0);
        totals.setPrescriptionCountTotal(0);
        totals.setActivityItemCountTotal(0);
        if (overview == null) {
            return;
        }
        if (overview.getEncounterCountTotal() != null) {
            totals.setEncounterCountTotal(overview.getEncounterCountTotal());
        }
        if (overview.getPrescriptionCountTotal() != null) {
            totals.setPrescriptionCountTotal(overview.getPrescriptionCountTotal());
        }
        if (overview.getActivityItemCountTotal() != null) {
            totals.setActivityItemCountTotal(overview.getActivityItemCountTotal());
        }
    }

    /**
     * 装配各开立科室汇总行（结算人次 + 售价/优惠/实收/进价），并回填页脚结算人次合计（**BR-RPT-WKL-022**）。
     *
     * <p>对齐费用明细按科室（**BR-RPT-OFD-009**）：金额=父行带符号售价/优惠/实收/进价加和；
     * 人次仅已结/退费中/已退、全窗净售价 &gt; 0 一人归属净售价最大开立科室；
     * {@code summaryTotals.settlementPersonTimesTotal}=各科人次加总。
     * 优惠/实收与页脚同趟行级折让口径，单独成列便于与费用明细对账。</p>
     *
     * <p><b>性能</b>：复用 IF-02 已加载 {@code chargeRows} + 已算 {@code purchaseByChargeItemId}，
     * 内存单次 O(n)（金额与人次同趟；person→科禁止二次翻转）；科室名仅对结果行批量查。</p>
     *
     * @param chargeRows              工作量 scope 收费链路行；可空（禁止另查库）
     * @param purchaseByChargeItemId  chargeItemId → 未带退费符号进价；可空
     * @param summaryTotals           页脚合计；null 时仍返回科室行
     * @return 各科室汇总行（售价降序；名称待 {@link #applyDepartmentSettlementOrgNames}）
     */
    public List<PractitionerWorkloadDepartmentSettlementRowDto> assembleDepartmentSettlementPersonTimes(
        List<PractitionerWorkloadChargeRowQueryModel> chargeRows,
        Map<Long, BigDecimal> purchaseByChargeItemId,
        PractitionerWorkloadSummaryTotalsDto summaryTotals) {
        List<PractitionerWorkloadDepartmentSettlementRowDto> result = new ArrayList<>();
        // 无收费行 → 人次合计 0、空表
        if (chargeRows == null || chargeRows.isEmpty()) {
            if (summaryTotals != null) {
                summaryTotals.setSettlementPersonTimesTotal(0);
            }
            return result;
        }
        // Pre：开立科室桶 → 售价/优惠/实收/进价（与费用明细科室维金额同趟）
        Map<String, BigDecimal> saleByBucket = new HashMap<>();
        Map<String, BigDecimal> discountByBucket = new HashMap<>();
        Map<String, BigDecimal> actualReceivedByBucket = new HashMap<>();
        Map<String, BigDecimal> purchaseByBucket = new HashMap<>();
        // Pre：personKey → (bucketKey → 已结净售价)；禁止 bucket↔person 翻转
        Map<String, Map<String, BigDecimal>> netSaleByBucketByPerson = new HashMap<>();
        for (PractitionerWorkloadChargeRowQueryModel chargeRow : chargeRows) {
            // 缺收费事实跳过
            if (chargeRow == null || chargeRow.getChargeItem() == null) {
                continue;
            }
            ChargeItem chargeItem = chargeRow.getChargeItem();
            // 子项不进科室汇总（对齐费用明细只认父行）
            if (chargeItem.getParentId() != null) {
                continue;
            }
            String bucketKey = this.resolveRequestingOrgBucketKey(chargeItem);
            BigDecimal signedSale = this.applyPaymentSign(
                MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice()),
                chargeRow.getPaymentContext());
            // Asm：售价按开立科室加和（收入；对齐费用明细科室维售价合计）
            saleByBucket.put(
                bucketKey,
                MonetaryAmountSupport.scaleCalc(
                    MonetaryAmountSupport.nullToZero(saleByBucket.get(bucketKey)).add(signedSale)));
            // Pre：折后应收带收退符号；未落折后则等于售价（与页脚 BR-RPT-WKL-021 同口径）
            BigDecimal discountedRaw = chargeItem.getDiscountAmount();
            // 未命中折扣配置：折后列空，按原价计实收、优惠为 0
            if (discountedRaw == null) {
                discountedRaw = chargeItem.getTotalPrice();
            }
            BigDecimal signedDiscounted = this.applyPaymentSign(
                MonetaryAmountSupport.nullToZero(discountedRaw),
                chargeRow.getPaymentContext());
            BigDecimal signedDiscountGap = this.chargeItemDiscountDisplaySupport.resolveSignedGap(
                signedSale, signedDiscounted);
            BigDecimal signedActualReceived = this.chargeItemDiscountDisplaySupport.resolveSignedReceivable(
                signedSale, signedDiscounted);
            // Asm：优惠单独成列（禁止融进售价；与页脚折让口径一致）
            discountByBucket.put(
                bucketKey,
                MonetaryAmountSupport.scaleCalc(
                    MonetaryAmountSupport.nullToZero(discountByBucket.get(bucketKey)).add(signedDiscountGap)));
            // Asm：实收=折后应收按科加和
            actualReceivedByBucket.put(
                bucketKey,
                MonetaryAmountSupport.scaleCalc(
                    MonetaryAmountSupport.nullToZero(actualReceivedByBucket.get(bucketKey))
                        .add(signedActualReceived)));
            BigDecimal purchaseRaw = BigDecimal.ZERO;
            // 有 chargeItemId 时取批量进价，缺映射按 0（诊疗无进价）
            if (chargeItem.getId() != null && purchaseByChargeItemId != null) {
                BigDecimal mappedPurchase = purchaseByChargeItemId.get(chargeItem.getId());
                if (mappedPurchase != null) {
                    purchaseRaw = mappedPurchase;
                }
            }
            BigDecimal signedPurchase = this.applyPaymentSign(purchaseRaw, chargeRow.getPaymentContext());
            // Asm：进价按开立科室加和（成本；对齐费用明细科室维进价合计）
            purchaseByBucket.put(
                bucketKey,
                MonetaryAmountSupport.scaleCalc(
                    MonetaryAmountSupport.nullToZero(purchaseByBucket.get(bucketKey)).add(signedPurchase)));
            // 待结算等非已结态：金额已加，人次跳过
            if (!this.isSettlementPersonTimesEligible(chargeItem)) {
                continue;
            }
            String personKey = this.resolveSettlementPersonKey(chargeItem, chargeRow.getPaymentContext());
            // 无人次键不计
            if (personKey == null) {
                continue;
            }
            Map<String, BigDecimal> netByBucket = netSaleByBucketByPerson.get(personKey);
            if (netByBucket == null) {
                netByBucket = new HashMap<>();
                netSaleByBucketByPerson.put(personKey, netByBucket);
            }
            BigDecimal existingNet = MonetaryAmountSupport.nullToZero(netByBucket.get(bucketKey));
            // 行级累加后 scaleCalc，与费用明细科室人次同刻度
            netByBucket.put(bucketKey, MonetaryAmountSupport.scaleCalc(existingNet.add(signedSale)));
        }
        // Asm：一人归属净售价最大开立科室（就地，无二次 Map）
        Map<String, Integer> personTimesByBucket =
            this.attributeSettlementPersonTimesFromPersonBuckets(netSaleByBucketByPerson);
        // Asm：金额桶 ∪ 人次桶（仅金额或仅人次的科都出一行，对齐费用明细）
        LinkedHashMap<String, Boolean> bucketKeys = new LinkedHashMap<>();
        for (String bucketKey : saleByBucket.keySet()) {
            bucketKeys.put(bucketKey, Boolean.TRUE);
        }
        for (String bucketKey : personTimesByBucket.keySet()) {
            bucketKeys.put(bucketKey, Boolean.TRUE);
        }
        int totalPersonTimes = 0;
        for (String bucketKey : bucketKeys.keySet()) {
            Integer personTimes = personTimesByBucket.get(bucketKey);
            if (personTimes == null) {
                personTimes = 0;
            }
            totalPersonTimes = totalPersonTimes + personTimes;
            PractitionerWorkloadDepartmentSettlementRowDto row =
                new PractitionerWorkloadDepartmentSettlementRowDto();
            row.setSettlementPersonTimes(personTimes);
            row.setSaleAmount(
                MonetaryAmountSupport.scaleSettle(
                    MonetaryAmountSupport.nullToZero(saleByBucket.get(bucketKey))));
            row.setDiscountAmount(
                MonetaryAmountSupport.scaleSettle(
                    MonetaryAmountSupport.nullToZero(discountByBucket.get(bucketKey))));
            row.setActualReceivedAmount(
                MonetaryAmountSupport.scaleSettle(
                    MonetaryAmountSupport.nullToZero(actualReceivedByBucket.get(bucketKey))));
            row.setPurchaseAmount(
                MonetaryAmountSupport.scalePurchaseSettle(
                    MonetaryAmountSupport.nullToZero(purchaseByBucket.get(bucketKey))));
            // Asm：先写 id/占位名；科室正式名由 AppService 批量预取后 apply
            this.fillDepartmentSettlementOrgIdentity(row, bucketKey);
            result.add(row);
        }
        // Asm：售价高的科室靠前（工作量主序）；同售价按人次、再按名
        result.sort(Comparator
            .comparing(
                PractitionerWorkloadDepartmentSettlementRowDto::getSaleAmount,
                Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(
                PractitionerWorkloadDepartmentSettlementRowDto::getSettlementPersonTimes,
                Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(
                PractitionerWorkloadDepartmentSettlementRowDto::getOrganizationName,
                Comparator.nullsLast(String::compareTo)));
        if (summaryTotals != null) {
            summaryTotals.setSettlementPersonTimesTotal(totalPersonTimes);
        }
        return result;
    }

    /**
     * 批量回填各科室汇总行的开立科室展示名（对结果行 id 调一次 {@code mapNamesByIds} 后调用）。
     *
     * @param rows        科室汇总行；可空
     * @param orgNameById 科室 id → 名称；可空
     */
    public void applyDepartmentSettlementOrgNames(
        List<PractitionerWorkloadDepartmentSettlementRowDto> rows,
        Map<Long, String> orgNameById) {
        // 无行或无名 Map → 保持占位名
        if (rows == null || rows.isEmpty() || orgNameById == null || orgNameById.isEmpty()) {
            return;
        }
        for (PractitionerWorkloadDepartmentSettlementRowDto row : rows) {
            // 缺行或无科室 id（UNKNOWN）跳过
            if (row == null || row.getOrganizationId() == null) {
                continue;
            }
            String orgName = orgNameById.get(row.getOrganizationId());
            // 有名称覆盖占位；缺映射保留 id 字符串
            if (StringUtils.isNotEmpty(orgName)) {
                row.setOrganizationName(orgName.trim());
            }
        }
    }

    /**
     * 结算人次是否纳入该收费行：仅已结 / 退费中 / 已退。
     *
     * @param chargeItem 收费行
     * @return true=可计结算人次
     */
    private boolean isSettlementPersonTimesEligible(ChargeItem chargeItem) {
        if (chargeItem == null) {
            return false;
        }
        String statusEnum = chargeItem.getStatusEnum();
        // 已结算
        if (ChargeItemStatus.SETTLED.getCode().equals(statusEnum)) {
            return true;
        }
        // 退费中/已退：冲减净额须参与
        if (ChargeItemStatus.REFUNDING.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.REFUNDED.getCode().equals(statusEnum)) {
            return true;
        }
        return false;
    }

    /**
     * 解析结算人次去重键：优先患者，其次就诊，再次支付流水。
     *
     * @param chargeItem     收费行
     * @param paymentContext payment 上下文；可为 null
     * @return 人次键；无法解析时 null
     */
    private String resolveSettlementPersonKey(
        ChargeItem chargeItem,
        OutpatientFeeDetailPaymentContextQueryModel paymentContext) {
        // Pre：患者优先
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
        // Pre：无患者/就诊时以 payment 计 1 人次
        if (paymentContext != null && paymentContext.getPaymentId() != null) {
            return "P:" + paymentContext.getPaymentId();
        }
        return null;
    }

    /**
     * 开立科室分桶键；无开立科室回落 UNKNOWN。
     *
     * @param chargeItem 收费行
     * @return 分桶键
     */
    private String resolveRequestingOrgBucketKey(ChargeItem chargeItem) {
        if (chargeItem == null || chargeItem.getRequestingOrgId() == null) {
            return FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY;
        }
        return String.valueOf(chargeItem.getRequestingOrgId());
    }

    /**
     * 全窗净售价 &gt; 0 的患者归属净售价最大开立科室（一人一科）。
     *
     * <p>入参已是 person→科净售价，就地选最大科，禁止再拷贝翻转。</p>
     *
     * @param netSaleByBucketByPerson personKey → (bucketKey → 净售价)
     * @return 桶 → 结算人次
     */
    private Map<String, Integer> attributeSettlementPersonTimesFromPersonBuckets(
        Map<String, Map<String, BigDecimal>> netSaleByBucketByPerson) {
        Map<String, Integer> personTimesByBucket = new HashMap<>();
        if (netSaleByBucketByPerson == null || netSaleByBucketByPerson.isEmpty()) {
            return personTimesByBucket;
        }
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
                // 首次或更大净售价 → 更新归属科
                if (bestNet == null || deptNet.compareTo(bestNet) > 0) {
                    bestNet = deptNet;
                    bestBucketKey = bucketNetEntry.getKey();
                }
            }
            // 全退/净额 ≤ 0 不计
            if (totalNet.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (bestBucketKey == null) {
                continue;
            }
            Integer existing = personTimesByBucket.get(bestBucketKey);
            if (existing == null) {
                existing = 0;
            }
            personTimesByBucket.put(bestBucketKey, existing + 1);
        }
        return personTimesByBucket;
    }

    /**
     * 写入科室结算行的开立科室 id 与占位名（正式名见 {@link #applyDepartmentSettlementOrgNames}）。
     *
     * @param row       科室结算行
     * @param bucketKey 分桶键
     */
    private void fillDepartmentSettlementOrgIdentity(
        PractitionerWorkloadDepartmentSettlementRowDto row,
        String bucketKey) {
        // UNKNOWN 或空键：未指定科室
        if (bucketKey == null || FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY.equals(bucketKey)) {
            row.setOrganizationId(null);
            row.setOrganizationName(FeeDetailReportConstants.UNKNOWN_DEPARTMENT_DISPLAY);
            return;
        }
        Long organizationId = null;
        try {
            organizationId = Long.valueOf(bucketKey);
        } catch (NumberFormatException ignored) {
            // 非法键：展示键本身，不计失败整单
            row.setOrganizationId(null);
            row.setOrganizationName(bucketKey);
            return;
        }
        row.setOrganizationId(organizationId);
        // 占位：id 字符串；AppService 批量查名后覆盖
        row.setOrganizationName(String.valueOf(organizationId));
    }

    /**
     * 退费 payment 链路金额取负（与费用明细同口径）。
     *
     * @param amount         未带符号金额
     * @param paymentContext payment 上下文
     * @return 带符号金额
     */
    private BigDecimal applyPaymentSign(
        BigDecimal amount,
        OutpatientFeeDetailPaymentContextQueryModel paymentContext) {
        BigDecimal raw = MonetaryAmountSupport.nullToZero(amount);
        // 退费链路取负
        if (paymentContext != null && Boolean.TRUE.equals(paymentContext.getRefundPayment())) {
            return MonetaryAmountSupport.applySignAtCalcScale(raw.abs(), new BigDecimal("-1"));
        }
        return MonetaryAmountSupport.scaleCalc(raw);
    }

    /**
     * 装配单条明细行售价/进价与目录类型（IF-RPT-WKL-03/04）。
     *
     * @param domainRow           领域链路明细行（金额已带正负）
     * @param purchaseAmount      本行带符号进价；诊疗无进价为 null
     * @param product             产品展示
     * @param catalogTypeDisplay  目录类型文案
     * @param requestingOrgName   开单科室名
     * @param practitionerName    开单医生名
     * @return 明细行 DTO
     */
    public PractitionerWorkloadDetailLineDto assembleDetailLineAmounts(
        PractitionerWorkloadRequestDetailQueryModel domainRow,
        BigDecimal purchaseAmount,
        ProductDefinitionDisplayDto product,
        String catalogTypeDisplay,
        String requestingOrgName,
        String practitionerName) {
        if (domainRow == null) {
            return null;
        }
        PractitionerWorkloadDetailLineDto line = new PractitionerWorkloadDetailLineDto();
        line.setChargeItemId(domainRow.getChargeItemId());
        line.setRequestingOrgId(domainRow.getRequestingOrgId());
        line.setRequestingOrgName(requestingOrgName);
        line.setServiceTable(domainRow.getServiceTable());
        line.setServiceId(domainRow.getServiceId());
        line.setCatalogTypeDisplay(catalogTypeDisplay);
        if (product != null) {
            line.setProductName(product.getProductName());
            line.setProductCode(product.getProductBusNo());
            line.setSpecification(this.resolveSpecification(product));
        }
        line.setPractitionerId(domainRow.getEntererId());
        line.setPractitionerName(practitionerName);
        if (domainRow.getEnteredDate() != null) {
            line.setEnteredDate(domainRow.getEnteredDate().format(GeneralSharedConstants.DATE_TIME_FORMATTER));
        }
        // Asm：售价=账单 total_price（带符号）；优惠=售价−折后应收；实收=折后应收
        line.setSaleAmount(MonetaryAmountSupport.scaleCalc(domainRow.getLineAmountTotal()));
        line.setDiscountAmount(MonetaryAmountSupport.scaleCalc(
            this.chargeItemDiscountDisplaySupport.resolveSignedGap(
                domainRow.getLineAmountTotal(), domainRow.getDiscountedAmountTotal())));
        line.setActualReceivedAmount(MonetaryAmountSupport.scaleCalc(
            this.chargeItemDiscountDisplaySupport.resolveSignedReceivable(
                domainRow.getLineAmountTotal(), domainRow.getDiscountedAmountTotal())));
        // Asm：诊疗无进价留空，不编 0
        if (purchaseAmount != null) {
            line.setPurchaseAmount(MonetaryAmountSupport.scaleCalc(purchaseAmount));
        }
        return line;
    }

    /**
     * {@code service_table} → 目录类型展示（BR-RPT-WKL-006）。
     *
     * @param serviceTable 医嘱锚点表名
     * @return 诊疗/药品/耗材展示文案
     * @throws IllegalArgumentException 空或不支持的表名
     */
    public String resolveCatalogTypeDisplay(String serviceTable) {
        if (StringUtils.isEmpty(serviceTable)) {
            throw new IllegalArgumentException("service_table is blank");
        }
        String normalized = serviceTable.trim();
        if (TableNameConstants.WKF_SERVICE_REQUEST.equals(normalized)) {
            return PractitionerWorkloadConstants.CATALOG_TYPE_ACTIVITY_LABEL;
        }
        if (TableNameConstants.MED_MEDICATION_REQUEST.equals(normalized)) {
            return PractitionerWorkloadConstants.CATALOG_TYPE_MEDICATION_LABEL;
        }
        if (TableNameConstants.WKF_DEVICE_REQUEST.equals(normalized)) {
            return PractitionerWorkloadConstants.CATALOG_TYPE_DEVICE_LABEL;
        }
        throw new IllegalArgumentException("unsupported service_table for practitioner workload: " + normalized);
    }

    /**
     * 机构汇总块售价：优先行金额合计（账单 total_price），否则回落折后。
     *
     * @param orgSummary 机构维度汇总读模型
     * @return 售价展示额
     */
    private BigDecimal resolveSaleFromOrgSummary(PractitionerWorkloadFinTypeOrgSummaryQueryModel orgSummary) {
        BigDecimal lineAmount = orgSummary.getLineAmountTotal();
        if (lineAmount != null) {
            return lineAmount;
        }
        BigDecimal discounted = orgSummary.getDiscountedAmountTotal();
        if (discounted != null) {
            return discounted;
        }
        return MonetaryAmountSupport.nullToZero(orgSummary.getReceivableAmountTotal());
    }

    /**
     * 机构 id 与收费项目定义 id 组成 Map 键。
     *
     * @param orgId        机构主键
     * @param definitionId 收费项目定义主键
     * @return orgId:definitionId；任一为空则 null
     */
    private String buildOrgDefinitionKey(Long orgId, Long definitionId) {
        if (orgId == null || definitionId == null) {
            return null;
        }
        return orgId + ":" + definitionId;
    }

    /**
     * 产品规格展示：优先 totalVolume，否则剂型文案。
     *
     * @param product 产品展示 DTO
     * @return 规格文案；无则 null
     */
    private String resolveSpecification(ProductDefinitionDisplayDto product) {
        if (product == null) {
            return null;
        }
        if (StringUtils.isNotEmpty(product.getTotalVolume())) {
            return product.getTotalVolume();
        }
        if (StringUtils.isNotEmpty(product.getDoseFormCodeDictText())) {
            return product.getDoseFormCodeDictText();
        }
        return null;
    }
}
