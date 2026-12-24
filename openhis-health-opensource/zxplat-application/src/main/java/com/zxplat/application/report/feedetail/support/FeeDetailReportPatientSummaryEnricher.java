/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.feedetail.support;

import com.zxplat.application.report.feedetail.dto.FeeDetailReportSummaryRowDto;
import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.financial.contract.queries.model.ContractListItemQueryModel;
import com.zxplat.domain.financial.contract.service.ContractQueryService;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.InsuranceSettlementRecordLookupExtension;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut.InsuranceSettlementEncounterSummaryExtensionOut;
import com.zxplat.domain.share.constants.FeeDetailReportConstants;
import com.zxplat.domain.share.constants.InsuranceFeeDetailReportConstants;
import com.zxplat.domain.share.enums.ChargeTypeCategory;
import com.zxplat.domain.share.enums.ContractCategory;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 费用明细 PATIENT 汇总行 enrichment：挂就诊号/科室/费用类别/人员类别与医保分摊四列。
 *
 * <p>仅对已装配的 PATIENT 汇总行按 {@code dimensionKey=encounterId}（一就诊一行）批量回填；
 * 不改 ChargeItem 分页主路径。无 CONFIRMED 回执按自费：基金/个账=0，医疗费与现金=售价合计。</p>
 *
 * <p><b>结算日期</b>由分桶阶段 {@code payment.bill_date}（就诊桶内最大值）写入，本类<strong>不得</strong>用医保
 * {@code setl_time} 覆盖。医保四列仅在回执日与本行结算日相同时挂回执；带项目级检索时一律不挂整单回执。</p>
 */
@Component
@RequiredArgsConstructor
public class FeeDetailReportPatientSummaryEnricher {

    /** 就诊 busNo / 科室主键批量读。 */
    private final EncounterQueryService encounterQueryService;

    /** 就诊科室名称批量读。 */
    private final OrganizationQueryService organizationQueryService;

    /** 合同 category_enum → 省/市/自费展示。 */
    private final ContractQueryService contractQueryService;

    /** 医保结算回执 SPI（CHS 未装配时默认空 map）。 */
    private final InsuranceSettlementRecordLookupExtension settlementRecordLookupExtension;

    /**
     * 就地回填 PATIENT 汇总行医保/就诊展示字段。
     *
     * <p>{@code itemFiltered=true}（用户按项目名称/编码/类别检索）时，行金额只覆盖命中项目，
     * 医保回执是整单口径无法分摊：医疗费总额取本行售价合计，基金/个账/现金留空，
     * 费用类别/人员类别仍随合同回填。</p>
     *
     * @param rows         PATIENT 维汇总行；可空
     * @param itemFiltered 是否带项目级检索
     */
    public void enrichPatientSummaryRows(List<FeeDetailReportSummaryRowDto> rows, boolean itemFiltered) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        for (FeeDetailReportSummaryRowDto row : rows) {
            Long encounterId = this.parseEncounterId(row);
            if (encounterId != null) {
                encounterIds.add(encounterId);
            }
        }
        // 无有效就诊键则只回落自费四列，避免空 SPI/主数据调用
        if (encounterIds.isEmpty()) {
            for (FeeDetailReportSummaryRowDto row : rows) {
                this.applySelfPayFallback(row);
            }
            return;
        }
        // Pre：就诊 → busNo / organizationId
        List<Encounter> encounters = this.encounterQueryService.listEncounterEntitiesByIds(encounterIds);
        Map<Long, String> busNoByEncounterId = new HashMap<>();
        Map<Long, Long> organizationIdByEncounterId = new HashMap<>();
        LinkedHashSet<Long> organizationIds = new LinkedHashSet<>();
        for (Encounter encounter : encounters) {
            if (encounter == null || encounter.getId() == null) {
                continue;
            }
            if (StringUtils.isNotEmpty(encounter.getBusNo())) {
                busNoByEncounterId.put(encounter.getId(), encounter.getBusNo().trim());
            }
            if (encounter.getOrganizationId() != null) {
                organizationIdByEncounterId.put(encounter.getId(), encounter.getOrganizationId());
                organizationIds.add(encounter.getOrganizationId());
            }
        }
        Map<Long, String> organizationNameById =
            this.organizationQueryService.findOrganizationNamesByIds(organizationIds);
        // Pre：仅当前汇总行就诊集合批量取 CONFIRMED 摘要（禁止全窗）
        Map<Long, InsuranceSettlementEncounterSummaryExtensionOut> settlementByEncounterId =
            this.settlementRecordLookupExtension.mapConfirmedSettlementSummaryByEncounterIds(encounterIds);
        LinkedHashSet<Long> contractIds = new LinkedHashSet<>();
        if (settlementByEncounterId != null) {
            for (InsuranceSettlementEncounterSummaryExtensionOut settlement : settlementByEncounterId.values()) {
                if (settlement != null && settlement.getContractId() != null) {
                    contractIds.add(settlement.getContractId());
                }
            }
        }
        Map<Long, String> categoryEnumByContractId = this.mapCategoryEnumByContractIds(contractIds);
        for (FeeDetailReportSummaryRowDto row : rows) {
            Long encounterId = this.parseEncounterId(row);
            if (encounterId == null) {
                this.applySelfPayFallback(row);
                continue;
            }
            String busNo = busNoByEncounterId.get(encounterId);
            if (StringUtils.isNotEmpty(busNo)) {
                row.setBusNo(busNo);
            }
            Long organizationId = organizationIdByEncounterId.get(encounterId);
            if (organizationId != null && organizationNameById != null) {
                String organizationName = organizationNameById.get(organizationId);
                if (StringUtils.isNotEmpty(organizationName)) {
                    row.setOrganizationName(organizationName);
                }
            }
            InsuranceSettlementEncounterSummaryExtensionOut settlement = null;
            if (settlementByEncounterId != null) {
                settlement = settlementByEncounterId.get(encounterId);
            }
            // 无 CONFIRMED 回执 → 自费四列（基金/个账 0）；结算日期仍保留分桶 bill_date
            if (settlement == null) {
                this.applySelfPayFallback(row);
                continue;
            }
            // 带项目检索：整单回执四列无法分摊到命中项目，只保留命中项目医疗费总额，其余三列留空
            if (itemFiltered) {
                String categoryEnumFiltered = null;
                if (settlement.getContractId() != null) {
                    categoryEnumFiltered = categoryEnumByContractId.get(settlement.getContractId());
                }
                row.setInsuranceCategoryDisplay(this.resolveInsuranceCategoryDisplay(categoryEnumFiltered));
                row.setPersonnelTypeDisplay(this.resolvePersonnelTypeDisplay(settlement.getInsutype()));
                row.setMedfeeSumamt(
                    MonetaryAmountSupport.scaleSettle(MonetaryAmountSupport.nullToZero(row.getSaleAmountTotal())));
                row.setFundPaySumamt(null);
                row.setAcctPay(null);
                row.setPsnCashPay(null);
                continue;
            }
            // 回执日与本行结算日不一致：按本行售价自费回落，防止整单回执套到不相干的行
            if (!this.isSettlementDayMatched(row, settlement)) {
                this.applySelfPayFallback(row);
                String categoryEnumOffDay = null;
                if (settlement.getContractId() != null) {
                    categoryEnumOffDay = categoryEnumByContractId.get(settlement.getContractId());
                }
                // 费用类别/人员仍跟合同，便于识别医保患者跨日退费行
                row.setInsuranceCategoryDisplay(this.resolveInsuranceCategoryDisplay(categoryEnumOffDay));
                row.setPersonnelTypeDisplay(this.resolvePersonnelTypeDisplay(settlement.getInsutype()));
                continue;
            }
            // 结算日期不覆盖：保持分桶 bill_date，与报表筛选同轴
            row.setMedfeeSumamt(MonetaryAmountSupport.scaleSettle(settlement.getMedfeeSumamt()));
            row.setFundPaySumamt(MonetaryAmountSupport.scaleSettle(settlement.getFundPaySumamt()));
            row.setAcctPay(MonetaryAmountSupport.scaleSettle(settlement.getAcctPay()));
            row.setPsnCashPay(MonetaryAmountSupport.scaleSettle(settlement.getPsnCashPay()));
            String categoryEnum = null;
            if (settlement.getContractId() != null) {
                categoryEnum = categoryEnumByContractId.get(settlement.getContractId());
            }
            row.setInsuranceCategoryDisplay(this.resolveInsuranceCategoryDisplay(categoryEnum));
            row.setPersonnelTypeDisplay(this.resolvePersonnelTypeDisplay(settlement.getInsutype()));
        }
    }

    /**
     * 合同主键 → category_enum（页内批量，禁止逐行查合同）。
     *
     * @param contractIds 合同主键
     * @return id → category_enum
     */
    private Map<Long, String> mapCategoryEnumByContractIds(LinkedHashSet<Long> contractIds) {
        Map<Long, String> out = new HashMap<>();
        if (contractIds == null || contractIds.isEmpty()) {
            return out;
        }
        List<ContractListItemQueryModel> contracts = this.contractQueryService.listContractsByIds(contractIds);
        for (ContractListItemQueryModel contract : contracts) {
            if (contract == null || contract.getId() == null) {
                continue;
            }
            if (StringUtils.isNotEmpty(contract.getCategoryEnum())) {
                out.put(contract.getId(), contract.getCategoryEnum().trim());
            }
        }
        return out;
    }

    /**
     * 无医保回执时：费用类别=自费，基金/个账=0，医疗费与现金=售价合计。
     *
     * @param row PATIENT 汇总行
     */
    private void applySelfPayFallback(FeeDetailReportSummaryRowDto row) {
        if (row == null) {
            return;
        }
        row.setInsuranceCategoryDisplay(FeeDetailReportConstants.PATIENT_INSURANCE_CATEGORY_SELF_PAY_DISPLAY);
        row.setPersonnelTypeDisplay(null);
        BigDecimal saleTotal = MonetaryAmountSupport.nullToZero(row.getSaleAmountTotal());
        BigDecimal scaledSale = MonetaryAmountSupport.scaleSettle(saleTotal);
        row.setMedfeeSumamt(scaledSale);
        row.setFundPaySumamt(MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO));
        row.setAcctPay(MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO));
        row.setPsnCashPay(scaledSale);
    }

    /**
     * dimensionKey → encounterId；支持 {@code encounterId#yyyy-MM-dd}；非法键 null。
     *
     * @param row 汇总行
     * @return 就诊主键或 null
     */
    private Long parseEncounterId(FeeDetailReportSummaryRowDto row) {
        if (row == null || StringUtils.isEmpty(row.getDimensionKey())) {
            return null;
        }
        String key = row.getDimensionKey().trim();
        if (FeeDetailReportConstants.UNKNOWN_DIMENSION_KEY.equals(key)) {
            return null;
        }
        int separatorIndex =
            key.indexOf(FeeDetailReportConstants.PATIENT_DIMENSION_KEY_DAY_SEPARATOR);
        if (separatorIndex > 0) {
            key = key.substring(0, separatorIndex);
        }
        try {
            return Long.valueOf(key);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /**
     * 分桶日是否与医保回执日一致；无回执日时视为匹配（挂本行）。
     *
     * @param row        PATIENT 汇总行
     * @param settlement 医保回执摘要
     * @return true=可挂回执四列
     */
    private boolean isSettlementDayMatched(
        FeeDetailReportSummaryRowDto row,
        InsuranceSettlementEncounterSummaryExtensionOut settlement) {
        if (settlement == null || settlement.getSetlTime() == null) {
            return true;
        }
        LocalDate settlementDay = settlement.getSetlTime().toLocalDate();
        LocalDate bucketDay = this.parseBucketDay(row);
        if (bucketDay == null && row.getSettlementTime() != null) {
            bucketDay = row.getSettlementTime().toLocalDate();
        }
        if (bucketDay == null) {
            return true;
        }
        return bucketDay.equals(settlementDay);
    }

    /**
     * dimensionKey 中的日历日；无日后缀返回 null。
     *
     * @param row PATIENT 汇总行
     * @return 分桶日或 null
     */
    private LocalDate parseBucketDay(FeeDetailReportSummaryRowDto row) {
        if (row == null || StringUtils.isEmpty(row.getDimensionKey())) {
            return null;
        }
        String key = row.getDimensionKey().trim();
        int separatorIndex =
            key.indexOf(FeeDetailReportConstants.PATIENT_DIMENSION_KEY_DAY_SEPARATOR);
        if (separatorIndex < 0 || separatorIndex >= key.length() - 1) {
            return null;
        }
        String dayText = key.substring(separatorIndex + 1).trim();
        try {
            return LocalDate.parse(dayText);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /**
     * 合同 category_enum → 自费/省医保/市医保展示。
     *
     * @param categoryEnum 合同分类码（数字码或 ContractCategory code）
     * @return 非空展示文案
     */
    private String resolveInsuranceCategoryDisplay(String categoryEnum) {
        if (StringUtils.isEmpty(categoryEnum)) {
            return FeeDetailReportConstants.PATIENT_INSURANCE_CATEGORY_SELF_PAY_DISPLAY;
        }
        String normalized = categoryEnum.trim();
        ChargeTypeCategory chargeType = EnumUtil.fromCode(ChargeTypeCategory.class, normalized);
        if (chargeType == ChargeTypeCategory.PROVINCIAL_INSURANCE) {
            return FeeDetailReportConstants.PATIENT_INSURANCE_CATEGORY_PROVINCIAL_DISPLAY;
        }
        if (chargeType == ChargeTypeCategory.MUNICIPAL_INSURANCE) {
            return FeeDetailReportConstants.PATIENT_INSURANCE_CATEGORY_MUNICIPAL_DISPLAY;
        }
        if (chargeType == ChargeTypeCategory.SELF_PAY) {
            return FeeDetailReportConstants.PATIENT_INSURANCE_CATEGORY_SELF_PAY_DISPLAY;
        }
        if (ContractCategory.PROVINCIAL_INSURANCE.getCode().equals(normalized)
            || InsuranceFeeDetailReportConstants.CONTRACT_CATEGORY_PROVINCIAL.equals(normalized)) {
            return FeeDetailReportConstants.PATIENT_INSURANCE_CATEGORY_PROVINCIAL_DISPLAY;
        }
        if (ContractCategory.MUNICIPAL_INSURANCE.getCode().equals(normalized)
            || InsuranceFeeDetailReportConstants.CONTRACT_CATEGORY_MUNICIPAL.equals(normalized)) {
            return FeeDetailReportConstants.PATIENT_INSURANCE_CATEGORY_MUNICIPAL_DISPLAY;
        }
        if (ContractCategory.SELF_CHARGE.getCode().equals(normalized)) {
            return FeeDetailReportConstants.PATIENT_INSURANCE_CATEGORY_SELF_PAY_DISPLAY;
        }
        // 无法归省/市时仍标自费，避免空白列
        return FeeDetailReportConstants.PATIENT_INSURANCE_CATEGORY_SELF_PAY_DISPLAY;
    }

    /**
     * 平台 insutype → 职工/居民；无法归组返回 null。
     *
     * @param insutype 险种码
     * @return 职工/居民或 null
     */
    private String resolvePersonnelTypeDisplay(String insutype) {
        if (StringUtils.isEmpty(insutype)) {
            return null;
        }
        String normalized = insutype.trim();
        if (InsuranceFeeDetailReportConstants.INSUTYPE_EMPLOYEE_BASIC.equals(normalized)
            || InsuranceFeeDetailReportConstants.INSUTYPE_EMPLOYEE_CIVIL.equals(normalized)
            || InsuranceFeeDetailReportConstants.INSUTYPE_EMPLOYEE_LARGE.equals(normalized)) {
            return FeeDetailReportConstants.PATIENT_PERSONNEL_TYPE_EMPLOYEE_DISPLAY;
        }
        if (InsuranceFeeDetailReportConstants.INSUTYPE_RESIDENT.equals(normalized)) {
            return FeeDetailReportConstants.PATIENT_PERSONNEL_TYPE_RESIDENT_DISPLAY;
        }
        return null;
    }
}
