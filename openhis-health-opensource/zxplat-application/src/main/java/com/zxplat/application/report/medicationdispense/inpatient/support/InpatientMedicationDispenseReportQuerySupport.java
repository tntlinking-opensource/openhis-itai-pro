/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.medicationdispense.inpatient.support;

import com.zxplat.application.outpatient.pharmacy.dispenserecord.dto.PharmacyDispenseRecordQueryRowDto;
import com.zxplat.application.shared.pharmacy.PharmacyDispenseRecordChargePricingAssembler;
import com.zxplat.application.outpatient.pharmacy.dispenserecord.support.PharmacyDispenseRecordLoader;
import com.zxplat.application.outpatient.pharmacy.dispenserecord.support.PharmacyDispenseRecordReadAssembler;
import com.zxplat.application.report.medicationdispense.inpatient.dto.InpatientMedicationDispenseDetailRowDto;
import com.zxplat.application.report.medicationdispense.inpatient.dto.InpatientMedicationDispenseSummaryRowDto;
import com.zxplat.application.report.medicationdispense.support.MedicationDispenseReportPricingEnricher;
import com.zxplat.application.shared.advice.OrderCatalogDisplayAssembler;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.product.ProductDefinitionCatalogUnitBandsAssembler;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.application.shared.report.PatientSettlementContextRow;
import com.zxplat.application.shared.report.ReportDateTimeWindowSupport;
import com.zxplat.application.shared.report.ReportPatientSettlementContextAssembler;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.medication.medicationdispense.queries.model.MedicationDispenseMergedGroupQueryModel;
import com.zxplat.domain.medication.medicationdispense.queries.model.MedicationDispenseReportSummaryBundle;
import com.zxplat.domain.medication.medicationdispense.queries.model.MedicationDispenseReportSummaryRow;
import com.zxplat.domain.medication.medicationdispense.queries.model.MedicationDispenseSlipQueryModel;
import com.zxplat.domain.medication.medicationdispense.query.MedicationDispenseRecordPageQuery;
import com.zxplat.domain.medication.medicationdispense.query.MedicationDispenseReportSummaryQuery;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.DeptIssueReportConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientMedicationDispenseReportConstants;
import com.zxplat.domain.share.constants.MedicationDispenseReportConstants;
import com.zxplat.domain.share.constants.PharmacyDispenseRecordConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import com.zxplat.domain.share.enums.SupplyType;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.workflow.supplyrequest.queries.model.DeptIssueReportLineQueryModel;
import com.zxplat.domain.workflow.supplyrequest.queries.model.DeptIssueReportSummaryBundle;
import com.zxplat.domain.workflow.supplyrequest.queries.model.DeptIssueReportSummaryRow;
import com.zxplat.domain.workflow.supplyrequest.query.DeptIssueReportPageQuery;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestQueryService;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 住院发药报表跨聚合预解析与单源明细装配（AS-RPT-004）。
 *
 * <p>来源仅允许患者发药或科室领用；禁止 ALL 两路并集。仅只读编排；禁止 import 本 Feature Request/Response。
 * 使用口径=库存发退药事实（已发/已退），不看账单结未结；ChargeItem 仅补价且含待结算。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientMedicationDispenseReportQuerySupport {

    /** 发退药记录跨聚合筛选预解析。 */
    private final PharmacyDispenseRecordLoader pharmacyDispenseRecordLoader;

    /** 患者侧发放事实读侧。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;

    /** 科室领用/退领读侧。 */
    private final SupplyRequestQueryService supplyRequestQueryService;

    /** 库位读侧（药房/科室药房）。 */
    private final LocationQueryService locationQueryService;

    /** 药品定义读侧（类型映射）。 */
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;

    /** 药嘱批量读侧（退药价原 service_id 锚点）。 */
    private final MedicationRequestQueryService medicationRequestQueryService;

    /** 收费明细历史价。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /** 退药原单价补充。 */
    private final PharmacyDispenseRecordChargePricingAssembler pharmacyDispenseRecordChargePricingAssembler;

    /** 住院就诊上下文。 */
    private final EncounterContextReader encounterContextReader;

    /** 科室组织名称批量映射。 */
    private final OrganizationQueryService organizationQueryService;

    /** 患者姓名批量映射（PATIENT 汇总维）。 */
    private final PatientQueryService patientQueryService;

    /** 发药人姓名批量映射。 */
    private final PractitionerQueryService practitionerQueryService;

    /** 药品定义展示（名称/规格/厂家）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;

    /** 患者侧平铺行装配。 */
    private final PharmacyDispenseRecordReadAssembler pharmacyDispenseRecordReadAssembler;

    /** 进价/售价 enrich（BR-PRICE-SRC-001）。 */
    private final MedicationDispenseReportPricingEnricher medicationDispenseReportPricingEnricher;

    /** 费用性质 + medType 报表上下文。 */
    private final ReportPatientSettlementContextAssembler reportPatientSettlementContextAssembler;

    /** 药品类型术语码→展示名。 */
    private final TerminologyOptionLoader terminologyOptionLoader;

    /**
     * 解析来源筛选项；空默认患者发药；ALL / 未知码拒绝（禁止并集混查）。
     *
     * @param sourceCode 请求来源码
     * @return {@link MedicationDispenseReportConstants#SOURCE_PATIENT_DISPENSE} 或
     *         {@link MedicationDispenseReportConstants#SOURCE_DEPT_ISSUE}
     * @throws BusinessException 传入 ALL 或非单源合法码时拒绝
     */
    public String normalizeSourceCode(String sourceCode) {
        String normalized = StringUtils.trimToNull(sourceCode);
        // Gate：未传默认患者发药（产品已拆开患者/领用，页面必选其一）
        if (normalized == null) {
            return MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE;
        }
        // Gate：遗留 ALL 明确拒绝，禁止两路并集全窗物化
        if (MedicationDispenseReportConstants.SOURCE_ALL.equals(normalized)) {
            throw new BusinessException(
                InpatientMedicationDispenseReportConstants.EX_IMD_103,
                "禁止全部来源混查");
        }
        // Gate：仅患者或领用单源可走领域真分页
        if (MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE.equals(normalized)
            || MedicationDispenseReportConstants.SOURCE_DEPT_ISSUE.equals(normalized)) {
            return normalized;
        }
        throw new BusinessException(
            InpatientMedicationDispenseReportConstants.EX_IMD_103,
            "禁止全部来源混查");
    }

    /**
     * 解析汇总维度；空则按药房。
     *
     * @param summaryDimension 请求维度
     * @return 规范化维度码
     */
    public String normalizeSummaryDimension(String summaryDimension) {
        String normalized = StringUtils.trimToNull(summaryDimension);
        if (normalized == null) {
            return MedicationDispenseReportConstants.SUMMARY_DIMENSION_PHARMACY;
        }
        return normalized;
    }

    /**
     * 日起文案 → 闭区间下界时刻。
     *
     * <p>接受 {@code yyyy-MM-dd} 或 {@code yyyy-MM-dd HH:mm:ss}；仅日期时补 00:00:00。</p>
     *
     * @param dateText 日起或日起时刻
     * @return 闭区间下界
     */
    public LocalDateTime toDayStart(String dateText) {
        return ReportDateTimeWindowSupport.parseInclusiveStart(dateText);
    }

    /**
     * 日止文案 → 闭区间上界时刻。
     *
     * <p>接受 {@code yyyy-MM-dd} 或 {@code yyyy-MM-dd HH:mm:ss}；仅日期时补 23:59:59。</p>
     *
     * @param dateText 日止或日止时刻
     * @return 闭区间上界
     */
    public LocalDateTime toDayEnd(String dateText) {
        return ReportDateTimeWindowSupport.parseInclusiveEnd(dateText);
    }

    /**
     * 是否查询患者侧发放（仅 {@code PATIENT_DISPENSE} 为真；禁止未知码误开两路）。
     *
     * @param sourceCode 规范化来源
     * @return true 表示纳入患者侧
     */
    public boolean includePatientDispense(String sourceCode) {
        return MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE.equals(sourceCode);
    }

    /**
     * 是否查询科室领用侧（仅 {@code DEPT_ISSUE} 为真；禁止未知码误开两路）。
     *
     * @param sourceCode 规范化来源
     * @return true 表示纳入领用侧
     */
    public boolean includeDeptIssue(String sourceCode) {
        return MedicationDispenseReportConstants.SOURCE_DEPT_ISSUE.equals(sourceCode);
    }

    /**
     * 构建患者侧发退药记录分页 Query 并预解析筛选。
     *
     * @param dispenseDateFrom        日起
     * @param dispenseDateTo          日止
     * @param recordTypeCode          记录类型
     * @param pharmacyLocationId      药房
     * @param locationStoreId         药房货位
     * @param dispenserPractitionerId 发药人
     * @param medicationCategoryCodes 类型多选
     * @param drugKeyword             药品关键字
     * @param patientKeyword          患者关键字
     * @param feeNatureContractNo     费用性质 bus_no
     * @param requestingOrgId         开立科室（药嘱 org_id）；空则不筛
     * @param keyDrugType             药品性质（KeyDrugType：NARCOTIC/PSYCH_ONE/PSYCH_TWO）；空=不限
     * @param pageNo                  页码
     * @param pageSize                页大小
     * @return 领域查询入参
     */
    public MedicationDispenseRecordPageQuery buildPatientRecordQuery(
        String dispenseDateFrom,
        String dispenseDateTo,
        String recordTypeCode,
        Long pharmacyLocationId,
        Long locationStoreId,
        Long dispenserPractitionerId,
        List<String> medicationCategoryCodes,
        String drugKeyword,
        String patientKeyword,
        String feeNatureContractNo,
        Long requestingOrgId,
        String keyDrugType,
        Integer pageNo,
        Integer pageSize) {
        MedicationDispenseRecordPageQuery query = new MedicationDispenseRecordPageQuery();
        query.setPageNo(pageNo);
        query.setPageSize(pageSize);
        query.setStartDate(this.toDayStart(dispenseDateFrom));
        query.setEndDate(this.toDayEnd(dispenseDateTo));
        String normalizedRecordType = StringUtils.trimToNull(recordTypeCode);
        if (normalizedRecordType == null) {
            normalizedRecordType = PharmacyDispenseRecordConstants.RECORD_TYPE_ALL;
        }
        query.setRecordTypeCode(normalizedRecordType);
        query.setLocationId(pharmacyLocationId);
        query.setLocationStoreId(locationStoreId);
        query.setPractitionerId(dispenserPractitionerId);
        this.pharmacyDispenseRecordLoader.enrichInpatientRecordFilters(
            query, medicationCategoryCodes, drugKeyword, patientKeyword);
        // Pre：药品性质（麻醉/精一/精二）与类型多选求交
        this.pharmacyDispenseRecordLoader.enrichKeyDrugTypeFilter(query, keyDrugType);
        this.reportPatientSettlementContextAssembler.applyFeeNatureFilterToMedicationDispenseRecordQuery(
            query, feeNatureContractNo);
        // Pre：开立科室 → 药嘱 org_id 预解析 medReqId（B.6.4）
        if (requestingOrgId != null) {
            query.setResolvedMedReqIdsForOrderingDepartment(
                this.medicationRequestQueryService.listMedicationRequestIdsByOrgId(requestingOrgId));
        }
        return query;
    }

    /**
     * 构建患者侧汇总 Query（含 CATEGORY 维类型映射）。
     *
     * @param recordQuery        已预解析的记录筛选
     * @param summaryDimension   汇总维度
     * @return 汇总查询入参
     */
    public MedicationDispenseReportSummaryQuery buildPatientSummaryQuery(
        MedicationDispenseRecordPageQuery recordQuery,
        String summaryDimension) {
        MedicationDispenseReportSummaryQuery summaryQuery = new MedicationDispenseReportSummaryQuery();
        summaryQuery.setPageNo(recordQuery.getPageNo());
        summaryQuery.setPageSize(recordQuery.getPageSize());
        summaryQuery.setStartDate(recordQuery.getStartDate());
        summaryQuery.setEndDate(recordQuery.getEndDate());
        summaryQuery.setRecordTypeCode(recordQuery.getRecordTypeCode());
        summaryQuery.setInpatientMedicationOnly(recordQuery.getInpatientMedicationOnly());
        summaryQuery.setInpatientMedicationOnly(recordQuery.getInpatientMedicationOnly());
        summaryQuery.setLocationId(recordQuery.getLocationId());
        summaryQuery.setLocationStoreId(recordQuery.getLocationStoreId());
        summaryQuery.setPractitionerId(recordQuery.getPractitionerId());
        summaryQuery.setResolvedEncounterIdsForScene(recordQuery.getResolvedEncounterIdsForScene());
        summaryQuery.setResolvedMedicationIdsForDrugKeyword(recordQuery.getResolvedMedicationIdsForDrugKeyword());
        summaryQuery.setResolvedEncounterIdsForPatientKeyword(recordQuery.getResolvedEncounterIdsForPatientKeyword());
        summaryQuery.setResolvedMedicationIdsForCategory(recordQuery.getResolvedMedicationIdsForCategory());
        summaryQuery.setResolvedMedReqIdsForOrderingDepartment(
            recordQuery.getResolvedMedReqIdsForOrderingDepartment());
        // CATEGORY：领域先按 ITEM 分桶；应用层用同窗 slip 全量品规解析类型后再重分桶，
        // 禁止 EXPORT_MAX_ROWS 抽样导致跨日类型映射漏品规
        String domainDimension = summaryDimension;
        if (MedicationDispenseReportConstants.SUMMARY_DIMENSION_CATEGORY.equals(summaryDimension)) {
            domainDimension = MedicationDispenseReportConstants.SUMMARY_DIMENSION_ITEM;
        }
        summaryQuery.setSummaryDimension(domainDimension);
        return summaryQuery;
    }

    /**
     * 构建科室药品领用报表 Query。
     *
     * @param dispenseDateFrom        日起
     * @param dispenseDateTo          日止
     * @param pharmacyLocationId      单库位；空则收窄全部启用科室药房
     * @param medicationCategoryCodes 类型
     * @param drugKeyword             药品关键字
     * @param consumingOrganizationId 领用科室；空则不筛
     * @param keyDrugType             药品性质（KeyDrugType）；空=不限
     * @param summaryDimension        汇总维；明细分页可空
     * @param pageNo                  页码
     * @param pageSize                页大小
     * @return 领用查询入参
     */
    public DeptIssueReportPageQuery buildDeptIssueQuery(
        String dispenseDateFrom,
        String dispenseDateTo,
        Long pharmacyLocationId,
        List<String> medicationCategoryCodes,
        String drugKeyword,
        Long consumingOrganizationId,
        String keyDrugType,
        String summaryDimension,
        Integer pageNo,
        Integer pageSize) {
        DeptIssueReportPageQuery query = new DeptIssueReportPageQuery();
        query.setPageNo(pageNo);
        query.setPageSize(pageSize);
        query.setItemTable(TableNameConstants.MED_MEDICATION_DEFINITION);
        query.setBusinessTimeFrom(this.toDayStart(dispenseDateFrom));
        query.setBusinessTimeTo(this.toDayEnd(dispenseDateTo));
        query.setSummaryDimension(summaryDimension);
        if (pharmacyLocationId != null) {
            query.setPurposeLocationId(pharmacyLocationId);
        } else {
            // 报表式：收窄全部启用科室药房，避免误入非科室库位领用
            List<Location> departmentPharmacies = this.locationQueryService.listAllActiveDepartmentPharmacies();
            List<Long> locationIds = new ArrayList<>();
            Map<Long, Long> orgByLocation = new HashMap<>();
            for (Location location : departmentPharmacies) {
                if (location == null || location.getId() == null) {
                    continue;
                }
                // 领用科室筛：仅保留归属该科室的药房（历史空 consuming_org 回落）
                if (consumingOrganizationId != null
                    && !consumingOrganizationId.equals(location.getOrganizationId())) {
                    continue;
                }
                locationIds.add(location.getId());
                orgByLocation.put(location.getId(), location.getOrganizationId());
            }
            query.setResolvedPurposeLocationIds(locationIds);
            query.setOrganizationIdByPurposeLocationId(orgByLocation);
        }
        if (pharmacyLocationId != null) {
            Location single = null;
            List<Location> pharmacies = this.locationQueryService.listAllActiveDepartmentPharmacies();
            for (Location location : pharmacies) {
                if (location != null && pharmacyLocationId.equals(location.getId())) {
                    single = location;
                    break;
                }
            }
            if (single == null) {
                List<Location> allPharmacies = this.locationQueryService.listAllActivePharmacies();
                for (Location location : allPharmacies) {
                    if (location != null && pharmacyLocationId.equals(location.getId())) {
                        single = location;
                        break;
                    }
                }
            }
            if (single != null && single.getOrganizationId() != null) {
                Map<Long, Long> orgByLocation = new HashMap<>();
                orgByLocation.put(single.getId(), single.getOrganizationId());
                query.setOrganizationIdByPurposeLocationId(orgByLocation);
            }
        }
        // 领用科室：落库 consuming_organization_id 精确筛
        if (consumingOrganizationId != null) {
            query.setConsumingOrganizationId(consumingOrganizationId);
        }
        query.setResolvedItemIds(
            this.resolveMedicationItemIds(medicationCategoryCodes, drugKeyword, keyDrugType));
        return query;
    }

    /**
     * 患者侧净汇总。
     *
     * @param query 汇总入参
     * @return 领域汇总行
     */
    public List<MedicationDispenseReportSummaryRow> summarizePatient(MedicationDispenseReportSummaryQuery query) {
        return this.summarizePatientWithSlips(query).getSummaryRows();
    }

    /**
     * 患者侧净汇总并同次产出 slip（供汇总进售价复用，避免二次扫描）。
     *
     * @param query 汇总入参
     * @return 汇总行 + 同窗 slip
     */
    public MedicationDispenseReportSummaryBundle summarizePatientWithSlips(
        MedicationDispenseReportSummaryQuery query) {
        return this.medicationDispenseQueryService.summarizeMedicationDispenseReportWithSlips(query);
    }

    /**
     * 科室侧净汇总。
     *
     * @param query 领用查询
     * @return 领域汇总行
     */
    public List<DeptIssueReportSummaryRow> summarizeDept(DeptIssueReportPageQuery query) {
        return this.summarizeDeptWithLines(query).getSummaryRows();
    }

    /**
     * 科室侧净汇总并同次产出领用事实行（供汇总进价复用，避免二次扫描）。
     *
     * @param query 领用查询
     * @return 汇总行 + 同窗明细事实
     */
    public DeptIssueReportSummaryBundle summarizeDeptWithLines(DeptIssueReportPageQuery query) {
        return this.supplyRequestQueryService.summarizeDeptIssueReportWithLines(query);
    }

    /**
     * 合并两路汇总行（同维度键净数量相加）。
     *
     * @param patientRows 患者侧
     * @param deptRows    领用侧
     * @param dimension   维度码
     * @return 应用层汇总行
     */
    public List<InpatientMedicationDispenseSummaryRowDto> mergeSummaryRows(
        List<MedicationDispenseReportSummaryRow> patientRows,
        List<DeptIssueReportSummaryRow> deptRows,
        String dimension) {
        Map<String, InpatientMedicationDispenseSummaryRowDto> bucket = new LinkedHashMap<>();
        if (patientRows != null) {
            for (MedicationDispenseReportSummaryRow row : patientRows) {
                if (row == null || StringUtils.isEmpty(row.getDimensionKey())) {
                    continue;
                }
                InpatientMedicationDispenseSummaryRowDto dto = bucket.get(row.getDimensionKey());
                if (dto == null) {
                    dto = new InpatientMedicationDispenseSummaryRowDto();
                    dto.setDimensionKey(row.getDimensionKey());
                    dto.setSummaryDimension(dimension);
                    dto.setLocationId(row.getLocationId());
                    dto.setMedicationId(row.getMedicationId());
                    dto.setCategoryCode(row.getCategoryCode());
                    dto.setPatientId(row.getPatientId());
                    dto.setNetQuantity(BigDecimal.ZERO);
                    bucket.put(row.getDimensionKey(), dto);
                }
                if (row.getNetQuantity() != null) {
                    dto.setNetQuantity(dto.getNetQuantity().add(row.getNetQuantity()));
                }
            }
        }
        if (deptRows != null) {
            for (DeptIssueReportSummaryRow row : deptRows) {
                if (row == null || StringUtils.isEmpty(row.getDimensionKey())) {
                    continue;
                }
                InpatientMedicationDispenseSummaryRowDto dto = bucket.get(row.getDimensionKey());
                if (dto == null) {
                    dto = new InpatientMedicationDispenseSummaryRowDto();
                    dto.setDimensionKey(row.getDimensionKey());
                    dto.setSummaryDimension(dimension);
                    dto.setLocationId(row.getPurposeLocationId());
                    dto.setMedicationId(row.getItemId());
                    dto.setOrganizationId(row.getOrganizationId());
                    dto.setNetQuantity(BigDecimal.ZERO);
                    bucket.put(row.getDimensionKey(), dto);
                }
                if (dto.getOrganizationId() == null) {
                    dto.setOrganizationId(row.getOrganizationId());
                }
                if (dto.getLocationId() == null) {
                    dto.setLocationId(row.getPurposeLocationId());
                }
                if (dto.getMedicationId() == null) {
                    dto.setMedicationId(row.getItemId());
                }
                if (row.getNetQuantity() != null) {
                    dto.setNetQuantity(dto.getNetQuantity().add(row.getNetQuantity()));
                }
            }
        }
        List<InpatientMedicationDispenseSummaryRowDto> result = new ArrayList<>(bucket.values());
        this.enrichSummaryDimensionNames(result, dimension);
        return result;
    }

    /**
     * 患者侧明细分页。
     *
     * @param query 记录查询
     * @return 分页壳
     */
    public Page<MedicationDispenseSlipQueryModel> pagePatientSlips(MedicationDispenseRecordPageQuery query) {
        return this.medicationDispenseQueryService.pageMedicationDispenseRecords(query);
    }

    /**
     * 患者侧明细列表（导出）。
     *
     * @param query 记录查询
     * @return 发放行
     */
    public List<MedicationDispenseSlipQueryModel> listPatientSlips(MedicationDispenseRecordPageQuery query) {
        return this.medicationDispenseQueryService.listMedicationDispenseRecords(query);
    }

    /**
     * 科室侧明细分页。
     *
     * @param query 领用查询
     * @return 分页壳
     */
    public Page<DeptIssueReportLineQueryModel> pageDeptLines(DeptIssueReportPageQuery query) {
        return this.supplyRequestQueryService.pageDeptIssueReportLines(query);
    }

    /**
     * 科室侧明细列表。
     *
     * @param query 领用查询
     * @return 明细行
     */
    public List<DeptIssueReportLineQueryModel> listDeptLines(DeptIssueReportPageQuery query) {
        return this.supplyRequestQueryService.listDeptIssueReportLines(query);
    }

    /**
     * 装配患者侧明细行（含 ChargeItem 价）。
     *
     * @param slipRows 发放事实
     * @return 报表明细行
     */
    public List<InpatientMedicationDispenseDetailRowDto> assemblePatientDetailRows(
        List<MedicationDispenseSlipQueryModel> slipRows) {
        if (slipRows == null || slipRows.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> medReqIds = new LinkedHashSet<>();
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        LinkedHashSet<Long> dispenserIds = new LinkedHashSet<>();
        for (MedicationDispenseSlipQueryModel slip : slipRows) {
            if (slip == null) {
                continue;
            }
            if (slip.getMedReqId() != null) {
                medReqIds.add(slip.getMedReqId());
            }
            if (slip.getEncounterId() != null) {
                encounterIds.add(slip.getEncounterId());
            }
            if (slip.getDispenserId() != null) {
                dispenserIds.add(slip.getDispenserId());
            }
        }
        Map<Long, MedicationRequestListQueryModel> medicationRequestByMedReqId = new HashMap<>();
        for (MedicationRequestListQueryModel req
            : this.medicationRequestQueryService.listMedicationRequestListModelsByIds(medReqIds)) {
            if (req != null && req.getId() != null) {
                medicationRequestByMedReqId.put(req.getId(), req);
            }
        }
        Map<Long, ProductDefinitionDisplayDto> productByMedicationId = this.loadProductByMedicationId(slipRows);
        Map<Long, InpatientEncounterContextQueryModel> inpatientContextByEncounterId = new HashMap<>();
        for (InpatientEncounterContextQueryModel context
            : this.encounterContextReader.listInpatientContextsByEncounterIdsOrdered(
                new ArrayList<>(encounterIds))) {
            if (context != null && context.getEncounterId() != null) {
                inpatientContextByEncounterId.put(context.getEncounterId(), context);
            }
        }
        Map<Long, BigDecimal> chargeUnitPriceByDispenseId = new HashMap<>();
        Map<Long, BigDecimal> chargeTotalPriceByDispenseId = new HashMap<>();
        this.mergeChargePricingByEncounterGroups(slipRows, chargeUnitPriceByDispenseId, chargeTotalPriceByDispenseId);
        this.pharmacyDispenseRecordChargePricingAssembler.supplementRefundPricingFromOriginMedicationRequests(
            slipRows,
            medicationRequestByMedReqId,
            chargeUnitPriceByDispenseId,
            chargeTotalPriceByDispenseId);
        LinkedHashSet<Long> orgIds = new LinkedHashSet<>();
        for (MedicationRequestListQueryModel req : medicationRequestByMedReqId.values()) {
            if (req != null && req.getOrgId() != null) {
                orgIds.add(req.getOrgId());
            }
        }
        Map<Long, String> orderingDepartmentNameByOrgId = this.organizationQueryService.mapNamesByIds(orgIds);
        List<Practitioner> dispensers = this.practitionerQueryService.findAllByIds(dispenserIds);
        Map<Long, String> dispenserNameByPractitionerId =
            this.pharmacyDispenseRecordReadAssembler.indexDispenserNames(dispensers);
        List<PharmacyDispenseRecordQueryRowDto> queryRows = this.pharmacyDispenseRecordReadAssembler.assembleInpatientRows(
            slipRows,
            medicationRequestByMedReqId,
            productByMedicationId,
            inpatientContextByEncounterId,
            chargeUnitPriceByDispenseId,
            chargeTotalPriceByDispenseId,
            orderingDepartmentNameByOrgId,
            dispenserNameByPractitionerId);
        List<InpatientMedicationDispenseDetailRowDto> rows = new ArrayList<>(queryRows.size());
        for (PharmacyDispenseRecordQueryRowDto queryRow : queryRows) {
            rows.add(this.toPatientDetailRow(queryRow));
        }
        this.medicationDispenseReportPricingEnricher.enrichPatientDetailPurchaseSale(
            rows, slipRows, productByMedicationId, false);
        this.enrichPatientDetailRowsWithSettlementContext(rows);
        this.enrichDetailLocationStoreNames(rows);
        return rows;
    }

    /**
     * 汇总金额专用：患者侧仅 map 聚合字段 + ChargeItem 进售价，跳过药嘱/品名/住院上下文/settlement。
     *
     * <p>退药行若无自身账单，须与明细路径同口径补原正向发放售价
     *（{@link PharmacyDispenseRecordChargePricingAssembler#supplementRefundPricingFromOriginMedicationRequests}），
     * 再对售价总额取负；禁止只回落批号进价导致汇总进价净额被冲、售价净额不冲。</p>
     *
     * @param slipRows 发放事实
     * @return 仅含定价与分桶键字段的明细行
     */
    public List<InpatientMedicationDispenseDetailRowDto> assemblePatientDetailRowsForSummaryPricing(
        List<MedicationDispenseSlipQueryModel> slipRows) {
        if (slipRows == null || slipRows.isEmpty()) {
            return List.of();
        }
        // Pre：跨就诊一次批量拉 ChargeItem（含待结算；售价/进价同批复用，禁止按就诊 N+1 与二次打库）
        List<ChargeItem> chargeRows = this.loadChargeItemsForDispensePricing(slipRows, true);
        Map<Long, BigDecimal> chargeUnitPriceByDispenseId = new HashMap<>();
        Map<Long, BigDecimal> chargeTotalPriceByDispenseId = new HashMap<>();
        this.mergeChargePricingFromChargeItems(
            chargeRows, chargeUnitPriceByDispenseId, chargeTotalPriceByDispenseId);
        // Pre：仅退药行需药嘱索引做原正向补价；正向行不进索引，避免全窗药嘱 IN
        Map<Long, MedicationRequestListQueryModel> medicationRequestByMedReqId =
            this.indexMedicationRequestsForRefundSupplement(slipRows);
        this.pharmacyDispenseRecordChargePricingAssembler.supplementRefundPricingFromOriginMedicationRequests(
            slipRows,
            medicationRequestByMedReqId,
            chargeUnitPriceByDispenseId,
            chargeTotalPriceByDispenseId);
        List<InpatientMedicationDispenseDetailRowDto> rows = new ArrayList<>(slipRows.size());
        for (MedicationDispenseSlipQueryModel slip : slipRows) {
            if (slip == null) {
                continue;
            }
            InpatientMedicationDispenseDetailRowDto row = new InpatientMedicationDispenseDetailRowDto();
            row.setSourceCode(MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE);
            row.setDispenseId(slip.getDispenseId());
            row.setEncounterId(slip.getEncounterId());
            row.setPatientId(slip.getPatientId());
            row.setMedicationId(slip.getMedicationId());
            row.setPharmacyLocationId(slip.getLocationId());
            // Pre：合并键含单位；汇总定价路径也须带回 unit_code
            row.setUnitCode(slip.getUnitCode());
            BigDecimal quantity = slip.getDispenseQuantity();
            if (quantity == null) {
                quantity = slip.getQuantity();
            }
            if (quantity == null) {
                quantity = BigDecimal.ZERO;
            }
            boolean refundRow = this.isRefundSlipRow(slip);
            // 已退药冲减：数量取负（与明细展示口径对齐，供进价汇总）
            if (refundRow && quantity.signum() > 0) {
                quantity = quantity.negate();
            }
            row.setQuantity(quantity);
            if (slip.getDispenseId() != null) {
                // 账单售价预填至 sale*；退药总额与明细 ReadAssembler 同号取负
                row.setSaleUnitPrice(chargeUnitPriceByDispenseId.get(slip.getDispenseId()));
                BigDecimal totalAmount = chargeTotalPriceByDispenseId.get(slip.getDispenseId());
                if (totalAmount != null && refundRow) {
                    row.setSaleAmount(totalAmount.negate());
                } else {
                    row.setSaleAmount(totalAmount);
                }
            }
            rows.add(row);
        }
        // Asm：进价/售价写回 sale*；批号回落仅针对账单仍缺价行（品规按需加载，禁止全窗预热）
        this.medicationDispenseReportPricingEnricher.enrichPatientDetailPurchaseSaleFromChargeItems(
            rows,
            chargeRows,
            slipRows,
            null,
            true);
        return rows;
    }

    /**
     * 按发放行批量索引药嘱（供退药补价解析原 {@code med_req_id}）。
     *
     * @param slipRows 发放事实
     * @return medReqId → 药嘱读模型；无药嘱时为空 Map
     */
    private Map<Long, MedicationRequestListQueryModel> indexMedicationRequestsBySlipRows(
        List<MedicationDispenseSlipQueryModel> slipRows) {
        LinkedHashSet<Long> medReqIds = new LinkedHashSet<>();
        for (MedicationDispenseSlipQueryModel slip : slipRows) {
            if (slip != null && slip.getMedReqId() != null) {
                medReqIds.add(slip.getMedReqId());
            }
        }
        return this.loadMedicationRequestIndexByIds(medReqIds);
    }

    /**
     * 汇总定价专用：仅索引退药行药嘱（正向行不参与补价索引，显著减负全窗药嘱 IN）。
     *
     * @param slipRows 发放事实
     * @return 退药相关 medReqId → 药嘱读模型
     */
    private Map<Long, MedicationRequestListQueryModel> indexMedicationRequestsForRefundSupplement(
        List<MedicationDispenseSlipQueryModel> slipRows) {
        LinkedHashSet<Long> medReqIds = new LinkedHashSet<>();
        if (slipRows == null) {
            return Map.of();
        }
        for (MedicationDispenseSlipQueryModel slip : slipRows) {
            // Gate：非退药行无需药嘱补价索引
            if (slip == null || !this.isRefundSlipRow(slip) || slip.getMedReqId() == null) {
                continue;
            }
            medReqIds.add(slip.getMedReqId());
        }
        return this.loadMedicationRequestIndexByIds(medReqIds);
    }

    /**
     * 按药嘱主键批量装载读模型索引。
     *
     * @param medReqIds 药嘱主键
     * @return medReqId → 药嘱
     */
    private Map<Long, MedicationRequestListQueryModel> loadMedicationRequestIndexByIds(
        Collection<Long> medReqIds) {
        Map<Long, MedicationRequestListQueryModel> medicationRequestByMedReqId = new HashMap<>();
        if (medReqIds == null || medReqIds.isEmpty()) {
            return medicationRequestByMedReqId;
        }
        for (MedicationRequestListQueryModel req
            : this.medicationRequestQueryService.listMedicationRequestListModelsByIds(medReqIds)) {
            if (req != null && req.getId() != null) {
                medicationRequestByMedReqId.put(req.getId(), req);
            }
        }
        return medicationRequestByMedReqId;
    }

    /**
     * 判定发放事实是否退药行（类型 REFUND 或状态 REFUNDED）。
     *
     * @param slip 发放事实
     * @return 退药为 true
     */
    private boolean isRefundSlipRow(MedicationDispenseSlipQueryModel slip) {
        if (slip == null) {
            return false;
        }
        if (slip.getDispenseEnum() == MedicationDispenseType.REFUND) {
            return true;
        }
        return DispenseStatus.REFUNDED.equals(slip.getStatusEnum());
    }

    /**
     * 患者侧明细行回填费用性质与 medType。
     *
     * <p>费用性质：优先发放锚点收费行 {@code account_id}；账单缺失时回落就诊优先合同。
     * 医疗类别仍取就诊主诊。</p>
     *
     * @param rows 已装配明细行
     */
    private void enrichPatientDetailRowsWithSettlementContext(
        List<InpatientMedicationDispenseDetailRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        LinkedHashSet<Long> dispenseIds = new LinkedHashSet<>();
        for (InpatientMedicationDispenseDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            if (row.getEncounterId() != null) {
                encounterIds.add(row.getEncounterId());
            }
            if (row.getDispenseId() != null) {
                dispenseIds.add(row.getDispenseId());
            }
        }
        Map<Long, PatientSettlementContextRow> contextByEncounterId =
            this.reportPatientSettlementContextAssembler.mapContextsByEncounterIds(encounterIds);
        List<ChargeItem> chargeItems =
            this.chargeItemQueryService.listChargeItemsForMedicationDispensePricingByDispenseIds(
                dispenseIds, true);
        Map<Long, PatientSettlementContextRow> feeNatureByDispenseId =
            this.reportPatientSettlementContextAssembler.mapFeeNatureContextsByDispenseIdFromChargeItems(
                chargeItems);
        for (InpatientMedicationDispenseDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            PatientSettlementContextRow encounterContext = null;
            if (row.getEncounterId() != null) {
                encounterContext = contextByEncounterId.get(row.getEncounterId());
                if (encounterContext != null) {
                    row.setMedType(encounterContext.getMedType());
                    row.setMedTypeDisplay(encounterContext.getMedTypeDisplay());
                }
            }
            // Asm：费用性质优先账单账户
            boolean feeNatureFilled = false;
            if (row.getDispenseId() != null) {
                PatientSettlementContextRow feeNature = feeNatureByDispenseId.get(row.getDispenseId());
                if (feeNature != null && StringUtils.isNotEmpty(feeNature.getFeeNatureContractNo())) {
                    row.setFeeNatureContractNo(feeNature.getFeeNatureContractNo());
                    row.setFeeNatureDisplay(feeNature.getFeeNatureDisplay());
                    feeNatureFilled = true;
                }
            }
            // Asm：退药删账后无挂账账户 → 回落就诊优先合同（如自费）
            if (!feeNatureFilled
                && encounterContext != null
                && StringUtils.isNotEmpty(encounterContext.getFeeNatureContractNo())) {
                row.setFeeNatureContractNo(encounterContext.getFeeNatureContractNo());
                row.setFeeNatureDisplay(encounterContext.getFeeNatureDisplay());
            }
        }
    }

    /**
     * 装配科室领用明细行（落库价；退领数量/金额为负）。
     *
     * @param lines 领用行
     * @return 报表明细行
     */
    public List<InpatientMedicationDispenseDetailRowDto> assembleDeptDetailRows(
        List<DeptIssueReportLineQueryModel> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> locationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> locationStoreIds = new LinkedHashSet<>();
        LinkedHashSet<Long> itemIds = new LinkedHashSet<>();
        LinkedHashSet<Long> consumingOrgIds = new LinkedHashSet<>();
        for (DeptIssueReportLineQueryModel line : lines) {
            if (line == null) {
                continue;
            }
            if (line.getPurposeLocationId() != null) {
                locationIds.add(line.getPurposeLocationId());
            }
            if (line.getPurposeLocationStoreId() != null) {
                locationStoreIds.add(line.getPurposeLocationStoreId());
            }
            if (line.getItemId() != null) {
                itemIds.add(line.getItemId());
            }
            // 落库领用科室：须纳入名称批量查询，避免只查药房上级科室导致手选科室无名
            if (line.getConsumingOrganizationId() != null) {
                consumingOrgIds.add(line.getConsumingOrganizationId());
            }
        }
        Map<Long, String> locationNameById = this.locationQueryService.mapNamesByIds(locationIds);
        Map<Long, String> locationStoreNameById = this.locationQueryService.mapNamesByIds(locationStoreIds);
        Map<Long, Long> orgByLocation = new HashMap<>();
        List<Location> locations = this.locationQueryService.listAllActiveDepartmentPharmacies();
        for (Location location : locations) {
            if (location != null && location.getId() != null && locationIds.contains(location.getId())) {
                orgByLocation.put(location.getId(), location.getOrganizationId());
            }
        }
        LinkedHashSet<Long> orgIds = new LinkedHashSet<>(orgByLocation.values());
        orgIds.addAll(consumingOrgIds);
        Map<Long, String> orgNameById = this.organizationQueryService.mapNamesByIds(orgIds);
        Map<Long, ProductDefinitionDisplayDto> productById = this.loadProductByItemIds(itemIds);
        List<InpatientMedicationDispenseDetailRowDto> rows = new ArrayList<>(lines.size());
        for (DeptIssueReportLineQueryModel line : lines) {
            if (line == null) {
                continue;
            }
            rows.add(this.toDeptDetailRow(
                line, locationNameById, locationStoreNameById, orgByLocation, orgNameById, productById));
        }
        return rows;
    }

    /**
     * 汇总金额专用：科室领用仅 map 聚合字段 + 进售价，跳过库位名/品名等展示。
     *
     * @param lines 领用行
     * @return 仅含定价与分桶键字段的明细行
     */
    public List<InpatientMedicationDispenseDetailRowDto> assembleDeptDetailRowsForSummaryPricing(
        List<DeptIssueReportLineQueryModel> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        List<InpatientMedicationDispenseDetailRowDto> rows = new ArrayList<>(lines.size());
        for (DeptIssueReportLineQueryModel line : lines) {
            if (line == null) {
                continue;
            }
            InpatientMedicationDispenseDetailRowDto row = new InpatientMedicationDispenseDetailRowDto();
            row.setSourceCode(MedicationDispenseReportConstants.SOURCE_DEPT_ISSUE);
            row.setSupplyRequestId(line.getSupplyRequestId());
            row.setPharmacyLocationId(line.getPurposeLocationId());
            // 领用科室：优先落库 consumingOrganizationId；缺失时由 aggregate 经 orgByLocation 回落
            row.setDepartmentId(line.getConsumingOrganizationId());
            row.setMedicationId(line.getItemId());
            BigDecimal quantity = this.medicationDispenseReportPricingEnricher.resolveDeptSignedQuantity(line);
            BigDecimal signedPurchaseTotal =
                this.medicationDispenseReportPricingEnricher.resolveDeptSignedPurchaseTotal(line);
            row.setQuantity(quantity);
            // Asm：进价/售价写回，不查产品展示名
            this.medicationDispenseReportPricingEnricher.enrichDeptDetailPurchaseSale(
                row, line, quantity, signedPurchaseTotal);
            rows.add(row);
        }
        return rows;
    }

    /**
     * 汇总进售价：复用数量汇总同次扫描的事实行，全窗一次装配定价后累加写回。
     *
     * <p>禁止对同一筛选窗再 {@code page*} 二次扫描；禁止囤积全窗定价明细后再一次聚合。</p>
     *
     * @param summaryRows                已合并汇总行
     * @param patientSlips               患者侧同窗 slip；不查患者时为 null/空
     * @param deptLines                  领用侧同窗事实；不查领用时为 null/空
     * @param summaryDimension           汇总维度
     * @param categoryCodeByMedicationId CATEGORY 维品规→类型；可空
     * @param organizationIdByPurposeLocationId 领用科室维药房→组织；可空
     */
    public void enrichSummaryPurchaseSaleAmounts(
        List<InpatientMedicationDispenseSummaryRowDto> summaryRows,
        List<MedicationDispenseSlipQueryModel> patientSlips,
        List<DeptIssueReportLineQueryModel> deptLines,
        String summaryDimension,
        Map<Long, String> categoryCodeByMedicationId,
        Map<Long, Long> organizationIdByPurposeLocationId) {
        // 无汇总行：无需回刷进售价
        if (summaryRows == null || summaryRows.isEmpty()) {
            return;
        }
        Map<Long, Long> orgByLocation = new HashMap<>();
        if (organizationIdByPurposeLocationId != null) {
            orgByLocation.putAll(organizationIdByPurposeLocationId);
        }
        MedicationDispenseReportPricingEnricher.SummaryAmountBuckets buckets =
            new MedicationDispenseReportPricingEnricher.SummaryAmountBuckets();
        // Pre：患者侧 ChargeItem 一次 IN + 直累加金额桶（禁止物化全窗定价明细 DTO）
        if (patientSlips != null && !patientSlips.isEmpty()) {
            List<ChargeItem> chargeRows =
                this.loadChargeItemsForDispensePricing(patientSlips, true);
            Map<Long, BigDecimal> chargeUnitPriceByDispenseId = new HashMap<>();
            Map<Long, BigDecimal> chargeTotalPriceByDispenseId = new HashMap<>();
            this.mergeChargePricingFromChargeItems(
                chargeRows, chargeUnitPriceByDispenseId, chargeTotalPriceByDispenseId);
            Map<Long, MedicationRequestListQueryModel> medicationRequestByMedReqId =
                this.indexMedicationRequestsForRefundSupplement(patientSlips);
            this.pharmacyDispenseRecordChargePricingAssembler.supplementRefundPricingFromOriginMedicationRequests(
                patientSlips,
                medicationRequestByMedReqId,
                chargeUnitPriceByDispenseId,
                chargeTotalPriceByDispenseId);
            this.medicationDispenseReportPricingEnricher.accumulatePatientSlipsIntoSummaryBuckets(
                buckets,
                patientSlips,
                chargeRows,
                summaryDimension,
                categoryCodeByMedicationId,
                orgByLocation,
                chargeUnitPriceByDispenseId,
                chargeTotalPriceByDispenseId,
                true);
        }
        // Pre：领用侧直累加进价（批量品规，禁止逐行打库）
        if (deptLines != null && !deptLines.isEmpty()) {
            this.medicationDispenseReportPricingEnricher.accumulateDeptLinesIntoSummaryBuckets(
                buckets, deptLines, summaryDimension, orgByLocation);
        }
        // Asm：一次写回各 dimensionKey 进/售净额
        this.medicationDispenseReportPricingEnricher.applySummaryAmountBuckets(summaryRows, buckets);
    }

    /**
     * 按药品类型/关键字/药品性质解析领用侧 item_id 预筛；无筛选时返回 null（不收窄）。
     *
     * @param medicationCategoryCodes 类型
     * @param drugKeyword             关键字
     * @param keyDrugType             药品性质 KeyDrugType code；空=不限
     * @return 预解析 id；无筛选 null；有筛选无命中空列表
     */
    private List<Long> resolveMedicationItemIds(
        List<String> medicationCategoryCodes,
        String drugKeyword,
        String keyDrugType) {
        boolean hasCategory = medicationCategoryCodes != null && !medicationCategoryCodes.isEmpty();
        boolean hasKeyword = StringUtils.isNotEmpty(drugKeyword);
        boolean hasKeyDrug = StringUtils.isNotEmpty(keyDrugType);
        // 无类型且无关键字且无药品性质：不写 resolvedItemIds，领用侧不过滤品规
        if (!hasCategory && !hasKeyword && !hasKeyDrug) {
            return null;
        }
        LinkedHashSet<Long> union = new LinkedHashSet<>();
        boolean initialized = false;
        // 类型多选 → medication_definition.id IN
        if (hasCategory) {
            List<Long> byCategory =
                this.medicationDefinitionQueryService.listIdsByCategoryCodesIn(medicationCategoryCodes);
            union.addAll(byCategory);
            initialized = true;
        }
        // 药品关键字 → catalog 预解析 id；与类型同时存在时取交集
        if (hasKeyword) {
            MedicationDispenseRecordPageQuery probe = new MedicationDispenseRecordPageQuery();
            this.pharmacyDispenseRecordLoader.enrichInpatientRecordFilters(probe, null, drugKeyword, null);
            List<Long> byKeyword = probe.getResolvedMedicationIdsForDrugKeyword();
            // 仅关键字：直接并入
            if (!initialized) {
                if (byKeyword != null) {
                    union.addAll(byKeyword);
                }
                initialized = true;
            } else {
                // 类型∩关键字：无命中则空列表拒查
                LinkedHashSet<Long> keywordSet = new LinkedHashSet<>();
                if (byKeyword != null) {
                    keywordSet.addAll(byKeyword);
                }
                union.retainAll(keywordSet);
            }
        }
        // 药品性质（麻醉/精一/精二）与已解析主键求交
        if (hasKeyDrug) {
            List<Long> byKeyDrug =
                this.medicationDefinitionQueryService.listIdsByKeyDrugType(keyDrugType.trim());
            if (!initialized) {
                if (byKeyDrug != null) {
                    union.addAll(byKeyDrug);
                }
            } else {
                LinkedHashSet<Long> keyDrugSet = new LinkedHashSet<>();
                if (byKeyDrug != null) {
                    keyDrugSet.addAll(byKeyDrug);
                }
                union.retainAll(keyDrugSet);
            }
        }
        return new ArrayList<>(union);
    }

    /**
     * 由同窗 slip 收集品规主键并批量解析类型码（CATEGORY 重分桶用；全窗去重，禁止抽样截断）。
     *
     * @param slipRows 同次汇总扫描的发放事实
     * @return 品规→类型；无品规时为空 Map
     */
    public Map<Long, String> resolveCategoryCodesFromSlips(List<MedicationDispenseSlipQueryModel> slipRows) {
        LinkedHashSet<Long> medicationIds = new LinkedHashSet<>();
        if (slipRows != null) {
            for (MedicationDispenseSlipQueryModel slip : slipRows) {
                if (slip != null && slip.getMedicationId() != null) {
                    medicationIds.add(slip.getMedicationId());
                }
            }
        }
        return this.resolveCategoryCodeByMedicationIds(medicationIds);
    }

    /**
     * ITEM 净汇总行重分桶为 CATEGORY（同耗材报表 ITEM→CATEGORY 口径）。
     *
     * @param itemRows                   ITEM 维领域汇总行
     * @param categoryCodeByMedicationId 品规→类型
     * @return CATEGORY 维领域汇总行
     */
    public List<MedicationDispenseReportSummaryRow> rebucketItemSummaryRowsToCategory(
        List<MedicationDispenseReportSummaryRow> itemRows,
        Map<Long, String> categoryCodeByMedicationId) {
        Map<String, MedicationDispenseReportSummaryRow> bucket = new LinkedHashMap<>();
        if (itemRows == null || itemRows.isEmpty()) {
            return new ArrayList<>();
        }
        Map<Long, String> categoryMap = categoryCodeByMedicationId;
        if (categoryMap == null) {
            categoryMap = Map.of();
        }
        for (MedicationDispenseReportSummaryRow itemRow : itemRows) {
            if (itemRow == null) {
                continue;
            }
            String categoryCode = "";
            if (itemRow.getMedicationId() != null) {
                String mapped = categoryMap.get(itemRow.getMedicationId());
                if (mapped != null) {
                    categoryCode = mapped;
                }
            }
            String key = "CATEGORY:" + categoryCode;
            MedicationDispenseReportSummaryRow existing = bucket.get(key);
            if (existing == null) {
                MedicationDispenseReportSummaryRow categoryRow = new MedicationDispenseReportSummaryRow();
                categoryRow.setDimensionKey(key);
                categoryRow.setSummaryDimension(
                    MedicationDispenseReportConstants.SUMMARY_DIMENSION_CATEGORY);
                categoryRow.setCategoryCode(categoryCode);
                categoryRow.setNetQuantity(BigDecimal.ZERO);
                categoryRow.setLineCount(0L);
                if (itemRow.getNetQuantity() != null) {
                    categoryRow.setNetQuantity(itemRow.getNetQuantity());
                }
                if (itemRow.getLineCount() > 0L) {
                    categoryRow.setLineCount(itemRow.getLineCount());
                }
                bucket.put(key, categoryRow);
                continue;
            }
            if (itemRow.getNetQuantity() != null) {
                existing.setNetQuantity(existing.getNetQuantity().add(itemRow.getNetQuantity()));
            }
            existing.setLineCount(existing.getLineCount() + itemRow.getLineCount());
        }
        return new ArrayList<>(bucket.values());
    }

    /**
     * 批量解析品规→类型码。
     *
     * @param medicationIds 品规主键集合
     * @return 品规→类型
     */
    private Map<Long, String> resolveCategoryCodeByMedicationIds(Collection<Long> medicationIds) {
        Map<Long, String> categoryById = new HashMap<>();
        if (medicationIds == null || medicationIds.isEmpty()) {
            return categoryById;
        }
        // 批量读定义表 category_code；缺失映射落入空类型桶
        for (MedicationDefinition definition : this.medicationDefinitionQueryService.findAllByIds(medicationIds)) {
            if (definition != null && definition.getId() != null) {
                categoryById.put(definition.getId(), definition.getCategoryCode());
            }
        }
        return categoryById;
    }

    /**
     * 回填汇总行维度展示名。
     *
     * @param rows      汇总行
     * @param dimension 维度
     */
    private void enrichSummaryDimensionNames(
        List<InpatientMedicationDispenseSummaryRowDto> rows,
        String dimension) {
        // 空结果无需 enrich
        if (rows == null || rows.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> locationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> medicationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> orgIds = new LinkedHashSet<>();
        LinkedHashSet<Long> patientIds = new LinkedHashSet<>();
        // 收集维度主键批量读名称
        for (InpatientMedicationDispenseSummaryRowDto row : rows) {
            if (row.getLocationId() != null) {
                locationIds.add(row.getLocationId());
            }
            if (row.getMedicationId() != null) {
                medicationIds.add(row.getMedicationId());
            }
            if (row.getOrganizationId() != null) {
                orgIds.add(row.getOrganizationId());
            }
            if (row.getPatientId() != null) {
                patientIds.add(row.getPatientId());
            }
        }
        Map<Long, String> locationNameById = this.locationQueryService.mapNamesByIds(locationIds);
        Map<Long, String> orgNameById = this.organizationQueryService.mapNamesByIds(orgIds);
        Map<Long, ProductDefinitionDisplayDto> productById = this.loadProductByItemIds(medicationIds);
        Map<Long, String> patientNameById = Map.of();
        // 患者维：批量预取姓名
        if (MedicationDispenseReportConstants.SUMMARY_DIMENSION_PATIENT.equals(dimension)
            && !patientIds.isEmpty()) {
            patientNameById = this.patientQueryService.findPatientNamesByIds(patientIds);
            if (patientNameById == null) {
                patientNameById = Map.of();
            }
        }
        // 类型维：术语码→展示名（禁止把 categoryCode 原样当 dimensionName）
        Map<String, String> categoryLabelByCode = Map.of();
        if (MedicationDispenseReportConstants.SUMMARY_DIMENSION_CATEGORY.equals(dimension)) {
            categoryLabelByCode = this.terminologyOptionLoader.buildLabelMap(
                TerminologyCodeSystemNameConstants.MEDICATION_CATEGORY_CODE);
        }
        for (InpatientMedicationDispenseSummaryRowDto row : rows) {
            // 品规维：展示药品通用名 + 编码 + 最小单位数量（仅 ITEM 维落字段；其它维前端不展示）
            if (MedicationDispenseReportConstants.SUMMARY_DIMENSION_ITEM.equals(dimension)) {
                ProductDefinitionDisplayDto product = productById.get(row.getMedicationId());
                // 有目录：回填通用名、院内编码与包装/拆零单位名
                if (product != null) {
                    row.setDimensionName(product.getProductName());
                    row.setMedicationCode(product.getProductBusNo());
                    row.setPackageUnitName(this.resolvePackageUnitName(product));
                    row.setMinUnitName(this.resolveMinUnitName(product));
                }
                row.setMinUnitQuantity(this.resolveMinUnitQuantity(row.getNetQuantity(), product));
            } else if (MedicationDispenseReportConstants.SUMMARY_DIMENSION_CATEGORY.equals(dimension)) {
                String categoryCode = row.getCategoryCode();
                String categoryLabel =
                    OrderCatalogDisplayAssembler.resolveCategoryDisplay(categoryLabelByCode, categoryCode);
                if (StringUtils.isNotEmpty(categoryLabel)) {
                    row.setDimensionName(categoryLabel);
                } else {
                    // 未命中术语时回落 code，避免空维度
                    row.setDimensionName(categoryCode);
                }
            } else if (MedicationDispenseReportConstants.SUMMARY_DIMENSION_DEPARTMENT.equals(dimension)
                || DeptIssueReportConstants.SUMMARY_DIMENSION_DEPARTMENT.equals(dimension)) {
                // 科室维：组织名称
                row.setDimensionName(orgNameById.get(row.getOrganizationId()));
            } else if (MedicationDispenseReportConstants.SUMMARY_DIMENSION_PATIENT.equals(dimension)) {
                // 患者维：患者姓名；缺名回落 patientId 键
                String patientName = null;
                if (row.getPatientId() != null) {
                    patientName = patientNameById.get(row.getPatientId());
                }
                if (StringUtils.isNotEmpty(patientName)) {
                    row.setDimensionName(patientName);
                } else if (row.getPatientId() != null) {
                    row.setDimensionName(String.valueOf(row.getPatientId()));
                } else {
                    row.setDimensionName("未指定患者");
                }
            } else {
                // 默认药房维
                row.setDimensionName(locationNameById.get(row.getLocationId()));
            }
        }
    }

    /**
     * 品规维最小单位数量：净数量 × 包装相对拆零倍数；无有效倍数时回落净数量。
     *
     * @param netQuantity 汇总净数量（操作/包装口径）
     * @param product     品规读模型，可 null
     * @return 最小单位数量；净数量为空时 null
     */
    private BigDecimal resolveMinUnitQuantity(
        BigDecimal netQuantity,
        ProductDefinitionDisplayDto product) {
        // 无净数量则不填最小数量列
        if (netQuantity == null) {
            return null;
        }
        // 无品规：无法乘倍数，回落净数量
        if (product == null) {
            return netQuantity;
        }
        BigDecimal packageRatio = product.getPackageUnitRatio();
        // 倍数缺失或非正：视为已是最小单位口径
        if (packageRatio == null || packageRatio.compareTo(BigDecimal.ZERO) <= 0) {
            return netQuantity;
        }
        // 倍数为 1（如克/克）：包装量即最小量
        if (packageRatio.compareTo(BigDecimal.ONE) == 0) {
            return netQuantity;
        }
        // 净数量按包装口径 × 包装倍数 → 拆零最小量
        return netQuantity.multiply(packageRatio);
    }

    /**
     * 包装单位展示名：字典文案优先，否则按包装单位码从目录解析。
     *
     * @param product 品规读模型，非 null
     * @return 如「盒」「克」；无法解析时 null
     */
    private String resolvePackageUnitName(ProductDefinitionDisplayDto product) {
        return StringUtils.firstNonBlank(
            product.getPackageUnitCodeDictText(),
            ProductDefinitionCatalogUnitBandsAssembler.resolveUnitDisplayName(
                null, product.getPackageUnitCode(), product));
    }

    /**
     * 最小（拆零）单位展示名：字典文案优先，否则按拆零单位码从目录解析。
     *
     * @param product 品规读模型，非 null
     * @return 如「片」「克」；无法解析时 null
     */
    private String resolveMinUnitName(ProductDefinitionDisplayDto product) {
        return StringUtils.firstNonBlank(
            product.getSplitUnitCodeDictText(),
            ProductDefinitionCatalogUnitBandsAssembler.resolveUnitDisplayName(
                null, product.getSplitUnitCode(), product));
    }

    /**
     * 发退药记录查询行 → 住院发药报表明细行（账单单价/金额写入 sale*）。
     *
     * @param source 药房发退药平铺行
     * @return 报表患者侧明细行
     */
    private InpatientMedicationDispenseDetailRowDto toPatientDetailRow(PharmacyDispenseRecordQueryRowDto source) {
        InpatientMedicationDispenseDetailRowDto row = new InpatientMedicationDispenseDetailRowDto();
        row.setSourceCode(MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE);
        row.setSourceText(MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE_LABEL);
        row.setBusinessTime(source.getDispenseTime());
        row.setDispenseId(source.getDispenseId());
        row.setBusNo(source.getSummaryNo());
        row.setRecordTypeCode(source.getRecordTypeCode());
        row.setRecordTypeText(source.getRecordTypeText());
        row.setPharmacyLocationId(source.getPharmacyLocationId());
        row.setPharmacyLocationName(source.getPharmacyLocationName());
        row.setLocationStoreId(source.getLocationStoreId());
        row.setDispenserPractitionerId(source.getDispenserPractitionerId());
        row.setDispenserName(source.getDispenserName());
        row.setPatientId(source.getPatientId());
        row.setPatientName(source.getPatientName());
        row.setEncounterId(source.getEncounterId());
        row.setInpatientNo(source.getInpatientNo());
        row.setWardName(source.getWardName());
        row.setBedNo(source.getBedName());
        row.setPrescriptionNo(source.getPrescriptionNo());
        row.setMedicationId(source.getMedicationId());
        row.setMedicationCode(source.getMedicationCode());
        row.setMedicationName(source.getMedicationName());
        row.setMedicationSpec(source.getMedicationSpec());
        row.setQuantity(source.getQuantity());
        row.setUnitCode(source.getUnitCode());
        row.setUnitText(source.getUnitText());
        // 发退药记录单价/金额即账单售价，写入 sale* 供 enricher 刻度化
        row.setSaleUnitPrice(source.getUnitPrice());
        row.setSaleAmount(source.getTotalAmount());
        row.setLotNumber(source.getLotNumber());
        row.setTraceNo(source.getTraceNo());
        row.setDepartmentId(source.getOrderingDepartmentId());
        row.setDepartmentName(source.getOrderingDepartmentName());
        row.setUsageText(source.getUsageText());
        row.setManufacturerText(source.getManufacturerText());
        row.setMedReqId(source.getMedReqId());
        return row;
    }

    private InpatientMedicationDispenseDetailRowDto toDeptDetailRow(
        DeptIssueReportLineQueryModel line,
        Map<Long, String> locationNameById,
        Map<Long, String> locationStoreNameById,
        Map<Long, Long> orgByLocation,
        Map<Long, String> orgNameById,
        Map<Long, ProductDefinitionDisplayDto> productById) {
        InpatientMedicationDispenseDetailRowDto row = new InpatientMedicationDispenseDetailRowDto();
        row.setSourceCode(MedicationDispenseReportConstants.SOURCE_DEPT_ISSUE);
        row.setSourceText(MedicationDispenseReportConstants.SOURCE_DEPT_ISSUE_LABEL);
        if (line.getBusinessTime() != null) {
            row.setBusinessTime(line.getBusinessTime().format(GeneralSharedConstants.DATE_TIME_FORMATTER));
        }
        row.setSupplyRequestId(line.getSupplyRequestId());
        row.setBusNo(line.getBusNo());
        row.setRecordTypeCode(line.getTypeEnum());
        if (SupplyType.DEPT_ISSUE_RETURN.getCode().equals(line.getTypeEnum())) {
            row.setRecordTypeText("科室退领");
        } else {
            row.setRecordTypeText("科室领用");
        }
        row.setPharmacyLocationId(line.getPurposeLocationId());
        row.setPharmacyLocationName(locationNameById.get(line.getPurposeLocationId()));
        row.setLocationStoreId(line.getPurposeLocationStoreId());
        if (line.getPurposeLocationStoreId() != null && locationStoreNameById != null) {
            row.setLocationStoreName(locationStoreNameById.get(line.getPurposeLocationStoreId()));
        }
        // 领用科室：优先落库 consumingOrganizationId，历史单回落药房上级科室
        Long orgId = line.getConsumingOrganizationId();
        if (orgId == null) {
            orgId = orgByLocation.get(line.getPurposeLocationId());
        }
        row.setDepartmentId(orgId);
        row.setDepartmentName(orgNameById.get(orgId));
        row.setMedicationId(line.getItemId());
        ProductDefinitionDisplayDto product = productById.get(line.getItemId());
        if (product != null) {
            row.setMedicationCode(product.getProductBusNo());
            row.setMedicationName(product.getProductName());
            row.setMedicationSpec(product.getTotalVolume());
            row.setManufacturerText(product.getManufacturer());
            row.setUnitText(product.getSplitUnitCodeDictText());
        }
        row.setUnitCode(line.getUnitCode());
        BigDecimal quantity = this.medicationDispenseReportPricingEnricher.resolveDeptSignedQuantity(line);
        BigDecimal signedPurchaseTotal =
            this.medicationDispenseReportPricingEnricher.resolveDeptSignedPurchaseTotal(line);
        row.setQuantity(quantity);
        row.setLotNumber(line.getLotNumber());
        this.medicationDispenseReportPricingEnricher.enrichDeptDetailPurchaseSale(
            row, line, quantity, signedPurchaseTotal);
        return row;
    }

    /**
     * 明细行批量回填发放货位名称。
     *
     * @param rows 报表明细行
     */
    private void enrichDetailLocationStoreNames(List<InpatientMedicationDispenseDetailRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> storeIds = new LinkedHashSet<>();
        for (InpatientMedicationDispenseDetailRowDto row : rows) {
            if (row != null && row.getLocationStoreId() != null) {
                storeIds.add(row.getLocationStoreId());
            }
        }
        if (storeIds.isEmpty()) {
            return;
        }
        Map<Long, String> storeNameById = this.locationQueryService.mapNamesByIds(storeIds);
        for (InpatientMedicationDispenseDetailRowDto row : rows) {
            if (row == null || row.getLocationStoreId() == null) {
                continue;
            }
            row.setLocationStoreName(storeNameById.get(row.getLocationStoreId()));
        }
    }

    private Map<Long, ProductDefinitionDisplayDto> loadProductByMedicationId(
        List<MedicationDispenseSlipQueryModel> slipRows) {
        LinkedHashSet<Long> medicationIds = new LinkedHashSet<>();
        if (slipRows != null) {
            for (MedicationDispenseSlipQueryModel slip : slipRows) {
                if (slip != null && slip.getMedicationId() != null) {
                    medicationIds.add(slip.getMedicationId());
                }
            }
        }
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>(medicationIds.size());
        for (Long medicationId : medicationIds) {
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
            lookup.setProductDefinitionId(medicationId);
            lookups.add(lookup);
        }
        return this.indexProductByDefinitionId(lookups);
    }

    private Map<Long, ProductDefinitionDisplayDto> loadProductByItemIds(LinkedHashSet<Long> itemIds) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        for (Long itemId : itemIds) {
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
            lookup.setProductDefinitionId(itemId);
            lookups.add(lookup);
        }
        return this.indexProductByDefinitionId(lookups);
    }

    private Map<Long, ProductDefinitionDisplayDto> indexProductByDefinitionId(
        List<ProductDefinitionBatchLookup> lookups) {
        Map<String, ProductDefinitionDisplayDto> productByKey =
            this.productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
        Map<Long, ProductDefinitionDisplayDto> productById = new HashMap<>();
        for (ProductDefinitionBatchLookup lookup : lookups) {
            if (lookup == null || lookup.getProductDefinitionId() == null) {
                continue;
            }
            String key = ProductDefinitionKeyUtil.buildCompositeKey(
                TableNameConstants.MED_MEDICATION_DEFINITION, lookup.getProductDefinitionId());
            ProductDefinitionDisplayDto product = productByKey.get(key);
            if (product != null) {
                productById.put(lookup.getProductDefinitionId(), product);
            }
        }
        return productById;
    }

    /**
     * 按发放主键批量加载发药定价 ChargeItem（明细/汇总共用；住院含待结算态）。
     *
     * @param slipRows                 发放事实
     * @param includePendingSettlement 是否含住院待结算态
     * @return 收费明细；无发放主键时为空表
     */
    private List<ChargeItem> loadChargeItemsForDispensePricing(
        List<MedicationDispenseSlipQueryModel> slipRows,
        boolean includePendingSettlement) {
        LinkedHashSet<Long> dispenseIds = new LinkedHashSet<>();
        for (MedicationDispenseSlipQueryModel slip : slipRows) {
            if (slip != null && slip.getDispenseId() != null) {
                dispenseIds.add(slip.getDispenseId());
            }
        }
        if (dispenseIds.isEmpty()) {
            return List.of();
        }
        return this.chargeItemQueryService.listChargeItemsForMedicationDispensePricingByDispenseIds(
            dispenseIds, includePendingSettlement);
    }

    /**
     * 批量回填售价单价/总额（含待结算；跨就诊一次 IN，替代按就诊 + pending 双循环）。
     *
     * @param slipRows      发放事实
     * @param unitPriceOut  dispenseId → 售价单价
     * @param totalPriceOut dispenseId → 售价总额
     */
    private void mergeChargePricingByEncounterGroups(
        List<MedicationDispenseSlipQueryModel> slipRows,
        Map<Long, BigDecimal> unitPriceOut,
        Map<Long, BigDecimal> totalPriceOut) {
        List<ChargeItem> chargeRows = this.loadChargeItemsForDispensePricing(slipRows, true);
        this.mergeChargePricingFromChargeItems(chargeRows, unitPriceOut, totalPriceOut);
    }

    private void mergeChargePricingFromChargeItems(
        List<ChargeItem> chargeRows,
        Map<Long, BigDecimal> unitPriceOut,
        Map<Long, BigDecimal> totalPriceOut) {
        Map<Long, BigDecimal> totalByDispense = new HashMap<>();
        Map<Long, BigDecimal> qtyByDispense = new HashMap<>();
        for (ChargeItem chargeRow : chargeRows) {
            if (chargeRow == null || chargeRow.getDispenseId() == null) {
                continue;
            }
            Long dispenseKey = chargeRow.getDispenseId();
            if (chargeRow.getTotalPrice() != null) {
                BigDecimal existingTotal = totalByDispense.get(dispenseKey);
                if (existingTotal == null) {
                    totalByDispense.put(dispenseKey, chargeRow.getTotalPrice());
                } else {
                    totalByDispense.put(dispenseKey, existingTotal.add(chargeRow.getTotalPrice()));
                }
            }
            if (chargeRow.getQuantityValue() != null) {
                BigDecimal existingQty = qtyByDispense.get(dispenseKey);
                if (existingQty == null) {
                    qtyByDispense.put(dispenseKey, chargeRow.getQuantityValue());
                } else {
                    qtyByDispense.put(dispenseKey, existingQty.add(chargeRow.getQuantityValue()));
                }
            }
        }
        for (Map.Entry<Long, BigDecimal> entry : totalByDispense.entrySet()) {
            Long dispenseKey = entry.getKey();
            BigDecimal totalVal = entry.getValue();
            totalPriceOut.put(dispenseKey, totalVal);
            BigDecimal qtyVal = qtyByDispense.get(dispenseKey);
            if (qtyVal != null && qtyVal.compareTo(BigDecimal.ZERO) > 0) {
                unitPriceOut.put(dispenseKey, MonetaryAmountSupport.unitPriceFromLineTotal(totalVal, qtyVal));
            }
        }
    }

    /**
     * 是否启用按定义合并（{@code BY_DEFINITION}）。
     *
     * <p>空/null → 默认合并；显式 {@code LINE} → 不合并；{@code BY_DEFINITION} → 合并。</p>
     *
     * @param lineMergeMode 请求合并模式
     * @return true 表示患者源走合并分页
     */
    public boolean isMergeByDefinition(String lineMergeMode) {
        String mode = StringUtils.trimToNull(lineMergeMode);
        // 未传：默认 BY_DEFINITION
        if (mode == null) {
            return true;
        }
        if (MedicationDispenseReportConstants.LINE_MERGE_MODE_LINE.equals(mode)) {
            return false;
        }
        return MedicationDispenseReportConstants.LINE_MERGE_MODE_BY_DEFINITION.equals(mode);
    }

    /**
     * 患者侧按就诊+品规[+单位]合并分页，并回载明细补价后汇总到合并行。
     *
     * @param query 已预解析患者侧查询
     * @return 合并明细页
     */
    public Page<InpatientMedicationDispenseDetailRowDto> pageMergedPatientDetailRows(
        MedicationDispenseRecordPageQuery query) {
        Page<MedicationDispenseMergedGroupQueryModel> groupPage =
            this.medicationDispenseQueryService.pageMedicationDispenseMergedByEncounterAndMedication(query);
        List<InpatientMedicationDispenseDetailRowDto> mergedRows =
            this.mapMergedGroupDetailRows(groupPage.getContent());
        this.enrichMergedAmountsFromPageScopedSlips(query, mergedRows);
        return new PageImpl<>(
            mergedRows,
            PageRequest.of(groupPage.getNumber(), groupPage.getSize()),
            groupPage.getTotalElements());
    }

    /**
     * 患者侧合并有界列表（导出）。
     *
     * @param query 已预解析查询（pageSize=导出上限）
     * @return 合并明细
     */
    public List<InpatientMedicationDispenseDetailRowDto> listMergedPatientDetailRows(
        MedicationDispenseRecordPageQuery query) {
        List<MedicationDispenseMergedGroupQueryModel> groups =
            this.medicationDispenseQueryService.listMedicationDispenseMergedByEncounterAndMedication(query);
        List<InpatientMedicationDispenseDetailRowDto> mergedRows = this.mapMergedGroupDetailRows(groups);
        this.enrichMergedAmountsFromPageScopedSlips(query, mergedRows);
        return mergedRows;
    }

    /**
     * 合并分组 → 明细 DTO：保留患者/就诊/品规/单位；清空行级标识。
     *
     * @param groups 领域合并分组
     * @return 报表明细（金额待回刷）
     */
    private List<InpatientMedicationDispenseDetailRowDto> mapMergedGroupDetailRows(
        List<MedicationDispenseMergedGroupQueryModel> groups) {
        List<InpatientMedicationDispenseDetailRowDto> rows = new ArrayList<>();
        if (groups == null) {
            return rows;
        }
        LinkedHashSet<Long> medicationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        LinkedHashSet<Long> locationIds = new LinkedHashSet<>();
        for (MedicationDispenseMergedGroupQueryModel group : groups) {
            if (group == null) {
                continue;
            }
            if (group.getMedicationId() != null) {
                medicationIds.add(group.getMedicationId());
            }
            if (group.getEncounterId() != null) {
                encounterIds.add(group.getEncounterId());
            }
            if (group.getLocationId() != null) {
                locationIds.add(group.getLocationId());
            }
        }
        Map<Long, ProductDefinitionDisplayDto> productByMedicationId =
            this.loadProductByItemIds(medicationIds);
        Map<Long, InpatientEncounterContextQueryModel> inpatientContextByEncounterId = new HashMap<>();
        for (InpatientEncounterContextQueryModel context
            : this.encounterContextReader.listInpatientContextsByEncounterIdsOrdered(
                new ArrayList<>(encounterIds))) {
            if (context != null && context.getEncounterId() != null) {
                inpatientContextByEncounterId.put(context.getEncounterId(), context);
            }
        }
        Map<Long, String> pharmacyNameByLocationId = this.locationQueryService.mapNamesByIds(locationIds);
        Map<Long, String> patientNameById =
            this.patientQueryService.findPatientNamesByIds(this.collectPatientIdsFromMergedGroups(groups));
        for (MedicationDispenseMergedGroupQueryModel group : groups) {
            if (group == null) {
                continue;
            }
            InpatientMedicationDispenseDetailRowDto row = new InpatientMedicationDispenseDetailRowDto();
            row.setSourceCode(MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE);
            row.setSourceText(MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE_LABEL);
            row.setEncounterId(group.getEncounterId());
            row.setMedicationId(group.getMedicationId());
            row.setPatientId(group.getPatientId());
            row.setPharmacyLocationId(group.getLocationId());
            row.setUnitCode(group.getUnitCode());
            row.setQuantity(BigDecimal.ZERO);
            // 合并行：行级主键/时间/批号/发药人/记录类型清空
            row.setDispenseId(null);
            row.setBusinessTime(null);
            row.setDispenserPractitionerId(null);
            row.setDispenserName(null);
            row.setLotNumber(null);
            row.setChargeLotNumber(null);
            row.setLotMismatch(null);
            row.setRecordTypeCode(null);
            row.setRecordTypeText(null);
            row.setMedReqId(null);
            row.setTraceNo(null);
            row.setBusNo(null);
            if (group.getPatientId() != null) {
                row.setPatientName(patientNameById.get(group.getPatientId()));
            }
            if (group.getLocationId() != null) {
                row.setPharmacyLocationName(pharmacyNameByLocationId.get(group.getLocationId()));
            }
            ProductDefinitionDisplayDto product = productByMedicationId.get(group.getMedicationId());
            if (product != null) {
                row.setMedicationCode(product.getProductBusNo());
                row.setMedicationName(product.getProductName());
                row.setMedicationSpec(product.getTotalVolume());
                row.setManufacturerText(product.getManufacturer());
                row.setUnitText(ProductDefinitionCatalogUnitBandsAssembler.resolveUnitDisplayName(
                    null, group.getUnitCode(), product));
            }
            InpatientEncounterContextQueryModel context =
                inpatientContextByEncounterId.get(group.getEncounterId());
            if (context != null) {
                row.setInpatientNo(context.getEncounterBusNo());
                row.setWardName(context.getWardName());
                row.setBedNo(context.getBedName());
            }
            rows.add(row);
        }
        return rows;
    }

    /**
     * 从合并分组收集患者主键。
     *
     * @param groups 合并分组
     * @return 患者主键集
     */
    private LinkedHashSet<Long> collectPatientIdsFromMergedGroups(
        List<MedicationDispenseMergedGroupQueryModel> groups) {
        LinkedHashSet<Long> patientIds = new LinkedHashSet<>();
        if (groups == null) {
            return patientIds;
        }
        for (MedicationDispenseMergedGroupQueryModel group : groups) {
            if (group != null && group.getPatientId() != null) {
                patientIds.add(group.getPatientId());
            }
        }
        return patientIds;
    }

    /**
     * 对本页合并行：按 encounter/medication IN 回载明细 → 定价 → 按精确键汇总。
     *
     * @param query      已预解析患者侧查询
     * @param mergedRows 已展示 enrich 的合并行
     */
    private void enrichMergedAmountsFromPageScopedSlips(
        MedicationDispenseRecordPageQuery query,
        List<InpatientMedicationDispenseDetailRowDto> mergedRows) {
        if (mergedRows == null || mergedRows.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        LinkedHashSet<Long> medicationIds = new LinkedHashSet<>();
        LinkedHashSet<String> pageMergeKeys = new LinkedHashSet<>();
        for (InpatientMedicationDispenseDetailRowDto row : mergedRows) {
            if (row == null) {
                continue;
            }
            if (row.getEncounterId() != null) {
                encounterIds.add(row.getEncounterId());
            }
            if (row.getMedicationId() != null) {
                medicationIds.add(row.getMedicationId());
            }
            String pageKey = this.buildMergedPatientMedicationUnitKey(
                row.getEncounterId(), row.getMedicationId(), row.getUnitCode());
            if (pageKey != null) {
                pageMergeKeys.add(pageKey);
            }
        }
        List<MedicationDispenseSlipQueryModel> rawSlips =
            this.medicationDispenseQueryService.listMedicationDispenseRecordsForMergedKeys(
                query, encounterIds, medicationIds);
        List<MedicationDispenseSlipQueryModel> pageScopedSlips = new ArrayList<>();
        for (MedicationDispenseSlipQueryModel rawSlip : rawSlips) {
            if (rawSlip == null) {
                continue;
            }
            String rawKey = this.buildMergedPatientMedicationUnitKey(
                rawSlip.getEncounterId(), rawSlip.getMedicationId(), rawSlip.getUnitCode());
            if (rawKey == null || !pageMergeKeys.contains(rawKey)) {
                continue;
            }
            pageScopedSlips.add(rawSlip);
        }
        // Pre：合并金额走轻量定价（含待结算）；禁止再走全量明细装配（药嘱/展示/账批）
        List<InpatientMedicationDispenseDetailRowDto> pricedLines =
            this.assemblePatientDetailRowsForSummaryPricing(pageScopedSlips);
        // Asm：费用性质仍需结算上下文；科室异质时 apply 侧清空
        this.enrichPatientDetailRowsWithSettlementContext(pricedLines);
        this.applyMergedAmountsFromPricedLines(mergedRows, pricedLines);
    }

    /**
     * 将页内已定价明细按 encounter+medication+unit 键汇总到合并行。
     *
     * @param mergedRows  合并行
     * @param pricedLines 已定价明细
     */
    private void applyMergedAmountsFromPricedLines(
        List<InpatientMedicationDispenseDetailRowDto> mergedRows,
        List<InpatientMedicationDispenseDetailRowDto> pricedLines) {
        if (mergedRows == null || mergedRows.isEmpty() || pricedLines == null || pricedLines.isEmpty()) {
            return;
        }
        Map<String, List<InpatientMedicationDispenseDetailRowDto>> linesByKey = new HashMap<>();
        for (InpatientMedicationDispenseDetailRowDto line : pricedLines) {
            if (line == null) {
                continue;
            }
            String key = this.buildMergedPatientMedicationUnitKey(
                line.getEncounterId(), line.getMedicationId(), line.getUnitCode());
            if (key == null) {
                continue;
            }
            List<InpatientMedicationDispenseDetailRowDto> bucket = linesByKey.get(key);
            if (bucket == null) {
                bucket = new ArrayList<>();
                linesByKey.put(key, bucket);
            }
            bucket.add(line);
        }
        for (InpatientMedicationDispenseDetailRowDto merged : mergedRows) {
            if (merged == null) {
                continue;
            }
            String key = this.buildMergedPatientMedicationUnitKey(
                merged.getEncounterId(), merged.getMedicationId(), merged.getUnitCode());
            List<InpatientMedicationDispenseDetailRowDto> bucket = linesByKey.get(key);
            if (bucket == null || bucket.isEmpty()) {
                continue;
            }
            BigDecimal quantitySum = BigDecimal.ZERO;
            BigDecimal purchaseSum = BigDecimal.ZERO;
            BigDecimal saleSum = BigDecimal.ZERO;
            BigDecimal solePurchaseUnitPrice = null;
            boolean purchaseUnitHeterogeneous = false;
            BigDecimal soleSaleUnitPrice = null;
            boolean saleUnitHeterogeneous = false;
            String soleFeeNatureContractNo = null;
            String soleFeeNatureDisplay = null;
            boolean feeNatureHeterogeneous = false;
            String soleDepartmentName = null;
            Long soleDepartmentId = null;
            boolean departmentHeterogeneous = false;
            for (InpatientMedicationDispenseDetailRowDto line : bucket) {
                if (line.getQuantity() != null) {
                    quantitySum = quantitySum.add(line.getQuantity());
                }
                if (line.getPurchaseAmount() != null) {
                    purchaseSum = purchaseSum.add(line.getPurchaseAmount());
                }
                if (line.getSaleAmount() != null) {
                    saleSum = saleSum.add(line.getSaleAmount());
                }
                if (line.getPurchaseUnitPrice() != null) {
                    if (solePurchaseUnitPrice == null) {
                        solePurchaseUnitPrice = line.getPurchaseUnitPrice();
                    } else if (solePurchaseUnitPrice.compareTo(line.getPurchaseUnitPrice()) != 0) {
                        purchaseUnitHeterogeneous = true;
                    }
                }
                if (line.getSaleUnitPrice() != null) {
                    if (soleSaleUnitPrice == null) {
                        soleSaleUnitPrice = line.getSaleUnitPrice();
                    } else if (soleSaleUnitPrice.compareTo(line.getSaleUnitPrice()) != 0) {
                        saleUnitHeterogeneous = true;
                    }
                }
                if (line.getFeeNatureContractNo() != null || line.getFeeNatureDisplay() != null) {
                    if (soleFeeNatureContractNo == null && soleFeeNatureDisplay == null) {
                        soleFeeNatureContractNo = line.getFeeNatureContractNo();
                        soleFeeNatureDisplay = line.getFeeNatureDisplay();
                    } else if (!java.util.Objects.equals(soleFeeNatureContractNo, line.getFeeNatureContractNo())
                        || !java.util.Objects.equals(soleFeeNatureDisplay, line.getFeeNatureDisplay())) {
                        feeNatureHeterogeneous = true;
                    }
                }
                if (line.getDepartmentId() != null || line.getDepartmentName() != null) {
                    if (soleDepartmentId == null && soleDepartmentName == null) {
                        soleDepartmentId = line.getDepartmentId();
                        soleDepartmentName = line.getDepartmentName();
                    } else if (!java.util.Objects.equals(soleDepartmentId, line.getDepartmentId())
                        || !java.util.Objects.equals(soleDepartmentName, line.getDepartmentName())) {
                        departmentHeterogeneous = true;
                    }
                }
            }
            // Asm：数量/进售价代数净合计（退药已在明细侧取负）
            merged.setQuantity(MonetaryAmountSupport.scaleCalc(quantitySum));
            merged.setPurchaseAmount(MonetaryAmountSupport.scaleCalc(purchaseSum));
            merged.setSaleAmount(MonetaryAmountSupport.scaleCalc(saleSum));
            // 组内单价一致才展示单价，异质清空避免误导
            if (!purchaseUnitHeterogeneous) {
                merged.setPurchaseUnitPrice(solePurchaseUnitPrice);
            } else {
                merged.setPurchaseUnitPrice(null);
            }
            if (!saleUnitHeterogeneous) {
                merged.setSaleUnitPrice(soleSaleUnitPrice);
            } else {
                merged.setSaleUnitPrice(null);
            }
            // 费用性质异质：合并行不展示单一性质
            if (!feeNatureHeterogeneous) {
                merged.setFeeNatureContractNo(soleFeeNatureContractNo);
                merged.setFeeNatureDisplay(soleFeeNatureDisplay);
            } else {
                merged.setFeeNatureContractNo(null);
                merged.setFeeNatureDisplay(null);
            }
            // 开立科室异质：合并行不展示单一科室
            if (!departmentHeterogeneous) {
                merged.setDepartmentId(soleDepartmentId);
                merged.setDepartmentName(soleDepartmentName);
            } else {
                merged.setDepartmentId(null);
                merged.setDepartmentName(null);
            }
        }
    }

    /**
     * 合并键：就诊 + 品规 + 单位（单位空用哨兵）。
     *
     * @param encounterId  就诊
     * @param medicationId 品规
     * @param unitCode     单位
     * @return 键；缺主键时 null
     */
    private String buildMergedPatientMedicationUnitKey(
        Long encounterId,
        Long medicationId,
        String unitCode) {
        if (encounterId == null || medicationId == null) {
            return null;
        }
        String unitPart = StringUtils.trimToNull(unitCode);
        if (unitPart == null) {
            unitPart = "";
        }
        return encounterId + "|" + medicationId + "|" + unitPart;
    }
}
