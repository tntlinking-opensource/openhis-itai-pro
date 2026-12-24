/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.advice.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToEmpty;

import com.zxplat.application.shared.product.ProductTableNameHelper;
import com.zxplat.application.shared.advice.ServiceAdviceDraftCommandHelper;
import com.zxplat.application.shared.activitydefinition.ActivityDefinitionPackageChargePersistSupport;
import com.zxplat.application.outpatient.doctorstation.advice.support.ServiceApplyFormOrchestrator;
import com.zxplat.application.outpatient.financial.charge.support.OutpatientPaymentDraftLifecycleOrchestrator;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.application.shared.validator.OutpatientEncounterClinicalWriteGate;
import com.zxplat.application.shared.advice.InpatientEntrustOrderGateSupport;
import com.zxplat.application.shared.advice.MedicationAdviceUnitConversionGate;
import com.zxplat.application.shared.product.ClinicalCatalogPriceResolver;
import com.zxplat.application.shared.setting.MedicationDeviceSalePricingStrategyResolver;
import com.zxplat.application.outpatient.doctorstation.advice.support.OutpatientMedicationSignChargeOrchestrator;
import com.zxplat.application.outpatient.doctorstation.advice.support.OutpatientSkinTestFifoDraftGateSupport;
import com.zxplat.application.shared.advice.AdviceSignTargetSpec;
import com.zxplat.application.shared.advice.SkinTestMedicationDraftSpec;
import com.zxplat.application.shared.advice.DoctorStationSkinTestSyncOrchestrator;
import com.zxplat.application.shared.advice.DoctorStationSkinTestSyncOrchestrator.ChargePolicy;
import com.zxplat.plugin.pacs.domain.port.PacsOrderIngressPort;
import com.zxplat.application.shared.pricing.PendingPriceAdjustmentSignGate;
import com.zxplat.application.outpatient.doctorstation.advice.assembler.DoctorStationAdviceCatalogAssembler;
import com.zxplat.application.shared.product.DoctorStationAdviceFifoAllocationAssembler;
import com.zxplat.application.outpatient.doctorstation.advice.assembler.DoctorStationAdviceListAssembler;
import com.zxplat.application.outpatient.doctorstation.advice.assembler.ServiceApplyFormAssembler;
import com.zxplat.domain.share.constants.DoctorStationAdviceConstants;
import com.zxplat.application.outpatient.doctorstation.advice.dto.DoctorStationAdviceCatalogRowDto;
import com.zxplat.application.outpatient.doctorstation.advice.dto.DoctorStationAdviceDraftBindItemDto;
import com.zxplat.application.outpatient.doctorstation.advice.dto.DoctorStationAdviceDraftLineRequest;
import com.zxplat.application.outpatient.doctorstation.advice.dto.DoctorStationAdviceResourceKeyDto;
import com.zxplat.application.outpatient.doctorstation.advice.dto.SaveMedicationAdviceDraftLinePayload;
import com.zxplat.application.outpatient.doctorstation.advice.dto.DoctorStationAdviceRowDto;
import com.zxplat.application.outpatient.doctorstation.advice.dto.ServiceApplyFormLineRequest;
import com.zxplat.application.outpatient.doctorstation.advice.dto.ServiceRequestDetailSummaryDto;
import com.zxplat.application.outpatient.doctorstation.advice.mapper.DoctorStationAdviceMapper;
import com.zxplat.domain.infrastructure.integration.lis.LisAdviceApplyExtension;
import com.zxplat.domain.infrastructure.integration.lis.ExtensionIn.LisAdviceApplyExtensionIn;
import com.zxplat.domain.infrastructure.integration.lis.dto.LisAdviceApplyDetailLine;
import com.zxplat.application.outpatient.doctorstation.advice.query.DoctorStationAdviceOrderBindQueryService;
import com.zxplat.application.outpatient.doctorstation.advice.request.GetDoctorStationAdviceOrderBindInfoRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.ListDoctorStationAdviceRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.InitDoctorStationAdviceRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.ListDoctorStationServiceApplyFormsRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.SaveDoctorStationServiceApplyFormRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.PageDoctorStationAdviceCatalogRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.PageDoctorStationAdviceRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.ResolveDoctorStationAdviceDraftBindsRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.SaveDoctorStationAdviceDraftBatchRequest;
import com.zxplat.application.outpatient.doctorstation.advice.response.ResolveDoctorStationAdviceDraftBindsResponse;
import com.zxplat.application.outpatient.doctorstation.advice.request.SignDoctorStationAdviceBatchRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.UpdateDoctorStationMedicationAdviceGroupsRequest;
import com.zxplat.application.outpatient.doctorstation.advice.request.WithdrawDoctorStationAdviceBatchRequest;
import com.zxplat.application.outpatient.doctorstation.advice.response.GetDoctorStationAdviceOrderBindInfoResponse;
import com.zxplat.application.outpatient.doctorstation.advice.response.ListDoctorStationAdviceResponse;
import com.zxplat.application.outpatient.doctorstation.advice.assembler.OutpatientPrescriptionSplitAssembler;
import com.zxplat.application.outpatient.doctorstation.advice.response.InitDoctorStationAdviceResponse;
import com.zxplat.domain.administration.specimendefinition.queries.SearchSpecimenDefinitionQuery;
import com.zxplat.domain.administration.specimendefinition.queries.model.SpecimenDefinitionSearchItemQueryModel;
import com.zxplat.domain.administration.specimendefinition.service.SpecimenDefinitionQueryService;
import com.zxplat.domain.diagnosis.bodystructure.service.BodyStructureQueryService;
import com.zxplat.application.shared.option.BodyStructureOptionAssembler;
import com.zxplat.application.shared.option.OptionDtoAssembler;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.application.outpatient.doctorstation.advice.response.ListActivityExecutionLocationsResponse;
import com.zxplat.application.outpatient.doctorstation.advice.response.ListDoctorStationServiceApplyFormsResponse;
import com.zxplat.application.outpatient.doctorstation.advice.response.SaveDoctorStationServiceApplyFormResponse;
import com.zxplat.application.outpatient.doctorstation.advice.response.PageDoctorStationAdviceCatalogResponse;
import com.zxplat.application.outpatient.doctorstation.advice.response.PageDoctorStationAdviceResponse;
import com.zxplat.domain.share.constants.DoctorStationAdviceScopeTab;
import com.zxplat.application.outpatient.doctorstation.advice.response.SaveDoctorStationAdviceDraftBatchResponse;
import com.zxplat.application.outpatient.doctorstation.advice.response.SignDoctorStationAdviceBatchResponse;
import com.zxplat.application.outpatient.doctorstation.advice.response.UpdateDoctorStationMedicationAdviceGroupsResponse;
import com.zxplat.application.outpatient.doctorstation.advice.response.WithdrawDoctorStationAdviceBatchResponse;
import com.zxplat.application.shared.financial.EncounterChargeAccountOpener;
import com.zxplat.application.shared.financial.SelfPayCatalogChargePolicy;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.financial.contract.queries.model.ContractDetailQueryModel;
import com.zxplat.domain.financial.contract.service.ContractQueryService;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.chargeitemdefinition.entity.ChargeItemDefinition;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemDomainService;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.medication.medicationdispense.command.ReleaseDispenseReserveCommand;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseDomainService;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.application.outpatient.doctorstation.advice.support.OrderRequestFifoSignContextLoader;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestFifoSignContext;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.entity.MedicationRequest;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestDomainService;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.custom.activityexecutionlocation.queries.model.ExecutionRuleListQueryModel;
import com.zxplat.domain.custom.activityexecutionlocation.service.ActivityExecutionLocationQueryService;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.application.shared.product.ProductDefinitionCatalogPageLoader;
import com.zxplat.application.shared.product.DoctorStationCatalogPositiveStockLocationBinder;
import com.zxplat.application.shared.product.ProductDefinitionPageQuery;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.application.shared.option.ContractFeeNatureOptionLoader;
import com.zxplat.application.shared.option.FrequencyOptionLoader;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.terminology.service.CodeSystemQueryService;
import com.zxplat.domain.workflow.devicedispense.command.ReleaseDeviceDispenseReserveCommand;
import com.zxplat.domain.workflow.devicedispense.command.ReplaceFifoDeviceDispenseDraftsCommand;
import com.zxplat.domain.workflow.devicedispense.service.DeviceDispenseDomainService;
import com.zxplat.domain.workflow.devicedispense.service.DeviceDispenseQueryService;
import com.zxplat.domain.workflow.devicerequest.command.ChangeDeviceOrderDraftCommand;
import com.zxplat.domain.workflow.devicerequest.command.CreateDeviceOrderDraftCommand;
import com.zxplat.domain.workflow.devicerequest.queries.model.DeviceRequestFifoSignContext;
import com.zxplat.domain.workflow.devicerequest.service.DeviceRequestDomainService;
import com.zxplat.domain.workflow.devicerequest.service.DeviceRequestQueryService;
import com.zxplat.application.outpatient.doctorstation.advice.request.ListActivityExecutionLocationsRequest;
import com.zxplat.application.outpatient.doctorstation.advice.response.ActivityExecutionLocationRuleRowDto;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestDomainService;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestDetailListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.application.shared.advice.ServiceRequestDetailListAssembler;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.infrastructure.sequence.BusinessSequenceService;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 门诊医生站医嘱开立编排：统一列表、目录检索、开立/停嘱/作废与绑定占位。
 */
@Service
@RequiredArgsConstructor
public class DoctorStationAdviceAppService {

    private final CurrentPractitionerResolver currentPractitionerResolver;
    private final EncounterQueryService encounterQueryService;
    private final EncounterContextReader EncounterContextReader;
    private final DoctorStationAdviceMapper doctorStationAdviceMapper;
    private final DoctorStationAdviceListAssembler doctorStationAdviceListAssembler;
    private final DoctorStationAdviceCatalogAssembler doctorStationAdviceCatalogAssembler;
    private final DoctorStationAdviceOrderBindQueryService doctorStationAdviceOrderBindQueryService;
    private final ProductDefinitionCatalogPageLoader productDefinitionCatalogPageLoader;
    /** 医生站「只看库存>0」：模板库位下推至目录分页 Spec。 */
    private final DoctorStationCatalogPositiveStockLocationBinder doctorStationCatalogPositiveStockLocationBinder;
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;
    private final ClinicalCatalogPriceResolver clinicalCatalogPriceResolver;
    /** 全院药耗售价策略：决定无价异常文案（批号 vs 目录）。 */
    private final MedicationDeviceSalePricingStrategyResolver medicationDeviceSalePricingStrategyResolver;
    private final ChargeItemDomainService chargeItemDomainService;
    /** 带子项诊疗：父草稿落库后冻价写子项账单。 */
    private final ActivityDefinitionPackageChargePersistSupport activityDefinitionPackageChargePersistSupport;
    /** 读侧：签发耗材前复用草稿费用账户（行级费用性质） */
    private final ChargeItemQueryService chargeItemQueryService;
    private final AccountQueryService accountQueryService;
    /** 就诊挂账账户解析（按费用性质合同 → account_id）。 */
    private final EncounterChargeAccountOpener encounterChargeAccountOpener;
    /** 目录医保等级=自费时强制自费费用性质合同（不得改选医保）。 */
    private final SelfPayCatalogChargePolicy selfPayCatalogChargePolicy;
    /** 合同读侧：行级 contractId → bus_no。 */
    private final ContractQueryService contractQueryService;
    private final MedicationRequestDomainService medicationRequestDomainService;
    private final ServiceRequestDomainService serviceRequestDomainService;
    private final DeviceRequestDomainService deviceRequestDomainService;
    private final BusinessSequenceService businessSequenceService;
    private final LisAdviceApplyExtension lisAdviceApplyExtension;
    private final PacsOrderIngressPort pacsOrderIngressPort;
    private final CodeSystemQueryService codeSystemQueryService;
    /** 用药频次下拉：读 cus_frequency 启用态，替代术语 rate_code。 */
    private final FrequencyOptionLoader frequencyOptionLoader;
    /** 费用性质下拉：按就诊已开立账户装配（展示合同名）。 */
    private final ContractFeeNatureOptionLoader contractFeeNatureOptionLoader;
    private final DoctorStationAdviceFifoAllocationAssembler doctorStationAdviceFifoAllocationAssembler;
    private final MedicationDispenseDomainService medicationDispenseDomainService;
    private final DeviceDispenseDomainService deviceDispenseDomainService;
    private final OrderRequestFifoSignContextLoader orderRequestFifoSignContextLoader;
    private final OutpatientMedicationSignChargeOrchestrator outpatientMedicationSignChargeOrchestrator;
    private final DoctorStationSkinTestSyncOrchestrator doctorStationSkinTestSyncOrchestrator;
    /** BR-PRC-LOCK-007：pending 调价窗口禁止签发药/耗。 */
    private final PendingPriceAdjustmentSignGate pendingPriceAdjustmentSignGate;
    /** 门诊禁开嘱托识别（BR-ORD-032；与住院嘱托双锚同源）。 */
    private final InpatientEntrustOrderGateSupport inpatientEntrustOrderGateSupport;
    private final MedicationRequestQueryService medicationRequestQueryService;
    private final DeviceRequestQueryService deviceRequestQueryService;
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    private final DeviceDispenseQueryService deviceDispenseQueryService;
    private final ActivityExecutionLocationQueryService activityExecutionLocationQueryService;
    private final LocationQueryService locationQueryService;
    private final OrganizationQueryService organizationQueryService;
    private final OutpatientPrescriptionSplitAssembler outpatientPrescriptionSplitAssembler;
    private final ServiceApplyFormOrchestrator serviceApplyFormOrchestrator;
    private final ServiceApplyFormAssembler serviceApplyFormAssembler;
    private final ServiceRequestQueryService serviceRequestQueryService;
    private final ServiceRequestDetailListAssembler serviceRequestDetailListAssembler;
    private final BodyStructureQueryService bodyStructureQueryService;
    private final SpecimenDefinitionQueryService specimenDefinitionQueryService;
    private final OutpatientPaymentDraftLifecycleOrchestrator outpatientPaymentDraftLifecycleOrchestrator;
    /** IF-DOR-14 皮试药 FIFO 跨批确认门控（BR-ORD-034）。 */
    private final OutpatientSkinTestFifoDraftGateSupport outpatientSkinTestFifoDraftGateSupport;
    /** 接诊自然日起 2 天收费开立有效期（BR-DOR-012；退费/签退/删草稿不经此 Gate）。 */
    private final OutpatientEncounterClinicalWriteGate outpatientEncounterClinicalWriteGate;

    /**
     * 医嘱开立页初始化：用药频次、用法（给药途径）与费用性质（合同）下拉。
     *
     * @param request 就诊与患者门控
     * @return 术语与费用性质初始化数据
     * @throws BusinessException 就诊不存在或患者不一致
     */
    public InitDoctorStationAdviceResponse initDoctorStationAdvice(InitDoctorStationAdviceRequest request) {
        // 门控：与列表/目录一致，先加载门诊快照并校验患者卡片与就诊绑定一致。
        OutpatientEncounterContextQueryModel snapshot = EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        // 前置：频次读 cus_frequency 主数据；给药途径仍走术语缓存；费用性质按就诊挂号账户分类收窄。
        InitDoctorStationAdviceResponse resp = new InitDoctorStationAdviceResponse();
        resp.setMedicationRateOptions(frequencyOptionLoader.loadActiveRateOptions());
        resp.setMedicationRouteOptions(codeSystemQueryService.getOptionListByCodeSystemName(TerminologyCodeSystemNameConstants.METHOD_CODE));
        resp.setFeeNatureOptions(
            contractFeeNatureOptionLoader.loadOptionsForEncounter(request.getPatientId(), request.getEncounterId()));
        resp.setBodyStructureOptions(loadBodyStructureOptions());
        resp.setSpecimenDefinitionOptions(loadSpecimenDefinitionOptions());
        return resp;
    }

    /**
     * 按诊疗定义查询可执行科室规则（IF-DOR-19 / DM-CUS-001 BR-ACT-EXEC-005）。
     *
     * <p>有配置且<strong>当前时刻落在规则时段内</strong>时返回单品、匹配业务类型层与大类默认；
     * 时段外或无配置时回落一条「执行科室=就诊开立科室」，保证开立必填且不再展开全院科室。
     * 时段评核与取药科室一致，使用服务器当前 {@code LocalTime}。</p>
     *
     * @param request 就诊、患者与诊疗定义门控
     * @return 当前时刻生效的规则列表（含展示名）；时段外仅含开立科回落行
     * @throws BusinessException 就诊不存在或患者与就诊不一致
     */
    public ListActivityExecutionLocationsResponse listActivityExecutionLocations(ListActivityExecutionLocationsRequest request) {
        // Gate：就诊与患者一致性
        OutpatientEncounterContextQueryModel snapshot =
            EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        // Pre：解析诊疗大类与业务类型；按开立科室 + 当前时刻拉取时段内生效的执行科室规则
        ProductDefinitionDisplayDto activityProduct =
            loadSingleProduct(TableNameConstants.WKF_ACTIVITY_DEFINITION, request.getActivityDefinitionId());
        List<ExecutionRuleListQueryModel> ruleModels = new ArrayList<>(
            activityExecutionLocationQueryService.listExecutionRulesForActivityResolution(
                snapshot.getOrganizationId(),
                request.getActivityDefinitionId(),
                activityProduct.getCategoryCode(),
                activityProduct.getActivityTypeCode()));
        // 时段外或三层皆无配置：回落开立科室，保证申请单/医嘱执行科室仍必填
        if (ruleModels.isEmpty() && snapshot.getOrganizationId() != null) {
            ExecutionRuleListQueryModel orderingFallback = new ExecutionRuleListQueryModel();
            orderingFallback.setOrganizationId(snapshot.getOrganizationId());
            orderingFallback.setExecutionOrgId(snapshot.getOrganizationId());
            ruleModels.add(orderingFallback);
        }
        Set<Long> orgIds = new HashSet<>();
        Set<Long> locIds = new HashSet<>();
        for (ExecutionRuleListQueryModel row : ruleModels) {
            if (row.getExecutionOrgId() != null) {
                orgIds.add(row.getExecutionOrgId());
            }
            if (row.getExecutionLocationId() != null) {
                locIds.add(row.getExecutionLocationId());
            }
        }
        // Asm：批量解析执行科室/地点展示名并装配响应
        Map<Long, String> orgNameById = organizationQueryService.mapNamesByIds(orgIds);
        Map<Long, String> locNameById = locationQueryService.mapNamesByIds(locIds);
        List<ActivityExecutionLocationRuleRowDto> rows = new ArrayList<>();
        for (ExecutionRuleListQueryModel src : ruleModels) {
            ActivityExecutionLocationRuleRowDto line = new ActivityExecutionLocationRuleRowDto();
            line.setId(src.getId());
            line.setActivityDefinitionId(src.getActivityDefinitionId());
            line.setActivityCategoryCode(src.getActivityCategoryCode());
            line.setExecutionOrgId(src.getExecutionOrgId());
            if (src.getExecutionOrgId() != null) {
                line.setExecutionOrgName(orgNameById.get(src.getExecutionOrgId()));
            } else {
                line.setExecutionOrgName(null);
            }
            line.setExecutionLocationId(src.getExecutionLocationId());
            if (src.getExecutionLocationId() != null) {
                line.setExecutionLocationName(locNameById.get(src.getExecutionLocationId()));
            } else {
                line.setExecutionLocationName(null);
            }
            line.setStartTime(src.getStartTime());
            line.setEndTime(src.getEndTime());
            line.setPriority(src.getPriority());
            line.setDisplayOrder(src.getDisplayOrder());
            line.setRemark(src.getRemark());
            rows.add(line);
        }
        ListActivityExecutionLocationsResponse resp = new ListActivityExecutionLocationsResponse();
        resp.setRules(rows);
        return resp;
    }

    /**
     * IF-DOR-20：分页查询患者门诊医嘱（单接口分 Tab：当前医嘱 / 历史医嘱；全类型统一列表）。
     *
     * <p>读口径与 IF-DOR-10 一致（药品 + 诊疗 + 耗材）；是否按处方展示由前端处理。</p>
     *
     * @param request 就诊、患者、{@code adviceScopeTabCode}、可选过滤与分页
     * @return 医嘱统一列表行分页
     * @throws BusinessException 就诊不存在或患者与就诊不一致
     */
    public PageDoctorStationAdviceResponse pageDoctorStationAdvice(PageDoctorStationAdviceRequest request) {
        // Gate：与列表/目录一致，先校验就诊快照与患者卡片一致，再加载医嘱读模型。
        OutpatientEncounterContextQueryModel snapshot =
            EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        List<DoctorStationAdviceRowDto> allRows;
        // 分支：HISTORY 走患者维度跨就诊；其余（含 null）默认当前就诊全类型医嘱。
        if (DoctorStationAdviceScopeTab.HISTORY.equals(request.getAdviceScopeTabCode())) {
            // Pre：历史 Tab 按患者跨就诊拉全类型医嘱，排除当前工作站就诊。
            allRows = doctorStationAdviceListAssembler.assemblePatientHistoryAdviceRows(
                request.getPatientId(),
                request.getEncounterId(),
                request.getOrderingDepartmentId(),
                request.getRequestStatusEnumIn());
        } else {
            // Pre：当前 Tab 仅装配当前就诊全类型医嘱。
            allRows = doctorStationAdviceListAssembler.assembleAdviceQueryRows(
                request.getEncounterId(),
                request.getPatientId(),
                false,
                null,
                request.getOrderingDepartmentId(),
                request.getRequestStatusEnumIn());
        }
        // Asm：全量行内存分页，与 IF-DOR-10 行 DTO 同构下发。
        return PagedResultBuilder.buildFromFullList(
            new PageDoctorStationAdviceResponse(),
            allRows,
            request.getPageNo(),
            request.getBoundedPageSize());
    }

    /**
     * 加载当前就诊医嘱统一列表。
     *
     * @param request 就诊、患者、仅本人过滤
     * @return 合并药品/诊疗/耗材行与收费态汇总
     * @throws BusinessException 就诊不存在或患者与就诊不一致
     */
    public ListDoctorStationAdviceResponse listDoctorStationAdvice(ListDoctorStationAdviceRequest request) {
        // 门控：必须先有有效门诊读模型行，再比对请求中的患者，防止跨患者卡片拉医嘱。
        OutpatientEncounterContextQueryModel snapshot = EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        Long uid = null;
        if (Boolean.TRUE.equals(request.getOnlyMine())) {
            uid = currentPractitionerResolver.findOperatorIdOrNull();
        }
        // 装配：三类申请与收费态归并由装配器一次性完成，本方法不写库、不签发。
        List<DoctorStationAdviceRowDto> rows =
            doctorStationAdviceListAssembler.assembleRows(
                request.getEncounterId(), request.getPatientId(), request.getOnlyMine(), uid);
        // —— B.10.11：使用 PagedResultBuilder 构建响应，保持 Response 类纯粹性。——
        return PagedResultBuilder.buildList(new ListDoctorStationAdviceResponse(), rows);
    }

    /**
     * 分页检索可开立医嘱项目目录。
     *
     * @param request 分页条件、定价来源、药房库位等
     * @return 当前页目录行（含库存预减、定价 JSON）
     * @throws BusinessException 就诊不存在或患者与就诊不一致
     */
    public PageDoctorStationAdviceCatalogResponse pageDoctorStationAdviceCatalog(PageDoctorStationAdviceCatalogRequest request) {
        OutpatientEncounterContextQueryModel snapshot = EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        // 前置：将前端分页/筛选参数转为读模型分页命令（定价来源、关键字等下推至 RM 查询）。
        ProductDefinitionPageQuery pageQuery = doctorStationAdviceMapper.toProductDefinitionPageQuery(request);
        // Pre：只看库存>0 时按取药模板库位收窄 EXISTS（与目录可开立量展示对齐）
        Long catalogOrgId = snapshot.getOrganizationId();
        if (request.getOrganizationUnitId() != null) {
            catalogOrgId = request.getOrganizationUnitId();
        }
        doctorStationCatalogPositiveStockLocationBinder.bindIfPositiveQuantityOnly(
            pageQuery, catalogOrgId, request.getPharmacyLocationId());
        Page<ProductDefinitionDisplayDto> page = productDefinitionCatalogPageLoader.pageProductDefinition(pageQuery);
        // 装配：目录行（读模型已分页，装配器不再发起分页查询）
        List<DoctorStationAdviceCatalogRowDto> rows =
            doctorStationAdviceCatalogAssembler.assemblePageContent(request, page, snapshot);
        // —— B.10.11：行类型与 Page 元素类型不同，用 build(response, dtoRows, page) 取 Page 元数据 + 已映射 content。——
        return PagedResultBuilder.build(new PageDoctorStationAdviceCatalogResponse(), rows, page);
    }

    /**
     * IF-DOR-21：保存检验/检查/治疗申请单（整张）；编辑时删旧 DRAFT 后取新 {@code AR} 号。
     *
     * @param request 就诊、患者、类别、整单执行科室、整单执行次数、整单诊断绑定（可选）与明细行
     * @return 新申请单号与新建 requestId 列表
     * @throws BusinessException 门控失败、旧号校验失败、定价缺失或域校验失败
     */
    public SaveDoctorStationServiceApplyFormResponse saveDoctorStationServiceApplyForm(
        SaveDoctorStationServiceApplyFormRequest request
    ) {
        // Gate：与 IF-DOR-14 一致，先校验就诊快照与患者卡片一致。
        OutpatientEncounterContextQueryModel snapshot =
            EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        // Gate（BR-DOR-012）：接诊自然日起满 2 天禁止开立申请单
        outpatientEncounterClinicalWriteGate.assertClinicalWriteAllowed(snapshot);
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "未获取到当前操作人");
        Long orgId = snapshot.getOrganizationId();
        // Pre：行未传费用性质时按就诊下拉首项（医保优先）补齐，保证 SR.contract_id 与列表「费用性质」可回显
        Long defaultContractId = contractFeeNatureOptionLoader.resolvePreferredContractId(
            request.getPatientId(), request.getEncounterId());
        this.fillMissingServiceApplyLineContractIds(request.getLines(), defaultContractId);
        // Pre：申请单默认挂账与默认费别同口径；行级合同已写入 Spec 后仍用默认账户挂本批草稿
        Long accountId = this.resolveAdviceChargeAccountId(request.getEncounterId(), defaultContractId);
        SaveDoctorStationAdviceDraftBatchRequest chargeContext = new SaveDoctorStationAdviceDraftBatchRequest();
        chargeContext.setEncounterId(request.getEncounterId());
        chargeContext.setPatientId(request.getPatientId());
        // Cmd：删齐旧号（含拆单兄弟 AR）→ 取新 AR 号 → 逐行 createServiceRequestDraft（有规则按行落执行科）+ 挂费。
        ServiceApplyFormOrchestrator.SaveApplyFormResult saved = serviceApplyFormOrchestrator.saveApplyForm(
            request.getEncounterId(),
            request.getPatientId(),
            request.getCategoryEnum(),
            request.getOrgId(),
            snapshot.getOrganizationId(),
            request.getEncounterDiagnosisIds(),
            request.resolvePreviousPrescriptionNosForReplace(),
            serviceApplyFormAssembler.toLineSpecs(request.getLines()),
            request.getExecutionCount(),
            operatorId,
            false,
            (encounterId, patientId, serviceRequestId, activityDefinitionId, quantity, unitCode, productRow) ->
                createChargeIfPossible(
                    chargeContext, serviceRequestId, TableNameConstants.WKF_SERVICE_REQUEST,
                    TableNameConstants.WKF_ACTIVITY_DEFINITION, activityDefinitionId,
                    quantity, unitCode, productRow, null, null, accountId, orgId, operatorId));
        // Asm：返回新号列表与对齐 requestId（拆多张 AR 时 prescriptionNos 多值）
        SaveDoctorStationServiceApplyFormResponse resp = new SaveDoctorStationServiceApplyFormResponse();
        resp.setPrescriptionNo(saved.getPrescriptionNo());
        resp.setPrescriptionNos(saved.getPrescriptionNos());
        resp.setRequestIds(saved.getRequestIds());
        resp.setRequestPrescriptionNos(saved.getRequestPrescriptionNos());
        return resp;
    }

    /**
     * IF-DOR-22：按类别查询当前就诊 {@code AR} 前缀申请单列表。
     *
     * @param request 就诊、患者与 categoryEnum
     * @return 按 prescriptionNo 分组的申请单头列表
     * @throws BusinessException 就诊不存在或患者与就诊不一致
     */
    public ListDoctorStationServiceApplyFormsResponse listDoctorStationServiceApplyForms(
        ListDoctorStationServiceApplyFormsRequest request
    ) {
        // Gate：与 IF-DOR-10 一致。
        OutpatientEncounterContextQueryModel snapshot =
            EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        // Pre + Asm：按 AR 前缀与 category 过滤后分组装配。
        ListDoctorStationServiceApplyFormsResponse resp = new ListDoctorStationServiceApplyFormsResponse();
        resp.setForms(serviceApplyFormAssembler.toHeaderDtos(
            serviceApplyFormOrchestrator.listApplyForms(
                request.getEncounterId(), request.getCategoryEnum())));
        return resp;
    }

    /**
     * 查询医嘱绑定信息（当前为占位查询服务，返回空列表亦可）。
     *
     * @param request 绑定类型、项目主键/业务号、组织单元
     * @return 绑定行集合
     */
    public GetDoctorStationAdviceOrderBindInfoResponse getDoctorStationAdviceOrderBindInfo(GetDoctorStationAdviceOrderBindInfoRequest request) {
        // 前置：用法绑定 itemNo=method_code；诊疗绑定 itemId/数字 itemNo=活动定义主键字符串
        String sourceItemKey = doctorStationAdviceMapper.resolveOrderBindSourceItemKey(
            request.getBindType(), request.getItemNo(), request.getItemId());
        GetDoctorStationAdviceOrderBindInfoResponse resp = new GetDoctorStationAdviceOrderBindInfoResponse();
        resp.setBindRows(doctorStationAdviceOrderBindQueryService.listBindingsBySourceItemKey(
            request.getBindType(), sourceItemKey, request.getOrganizationUnitId()));
        return resp;
    }

    /**
     * IF-DOR-23：签发前解析待签草稿主行中药品/诊疗的直接绑定项（纯读，不去重、不级联）。
     *
     * <p>{@code skipAutoBind=true} 时（组套套用签发，**BR-ORD-038**）经 Gate 后直接返回空列表，
     * 不再查用法/诊疗绑定或合管配置。</p>
     *
     * @param request 与 IF-DOR-14 同构的就诊、患者与变更行；可选 skipAutoBind
     * @return 绑定明细及触发源 based_on 锚点，供前端确认后落派生并扩入签发（IF-DOR-15）；skip 时 bindItems 为空
     * @throws BusinessException 就诊不存在或患者与就诊不一致
     */
    public ResolveDoctorStationAdviceDraftBindsResponse resolveDoctorStationAdviceDraftBinds(
        ResolveDoctorStationAdviceDraftBindsRequest request
    ) {
        // Gate：与 IF-DOR-14 一致，防止跨就诊误解析绑定
        OutpatientEncounterContextQueryModel snapshot =
            EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        ResolveDoctorStationAdviceDraftBindsResponse resp = new ResolveDoctorStationAdviceDraftBindsResponse();
        // Pre（BR-ORD-038）：组套套用签发跳过绑定/合管，直接空列表
        if (Boolean.TRUE.equals(request.getSkipAutoBind())) {
            resp.setBindItems(List.of());
            return resp;
        }
        // Pre：按待签变更行解析 USAGE/ACTIVITY 直接模板绑定，数量取模板默认值
        List<DoctorStationAdviceDraftBindItemDto> bindItems =
            doctorStationAdviceOrderBindQueryService.listDraftBindItems(
                request.getLines(), snapshot.getOrganizationId());
        // Asm：返回绑定列表；去重与派生行由前端确认后落库并扩入签发目标（IF-DOR-15）
        resp.setBindItems(bindItems);
        return resp;
    }

    /**
     * 暂存医嘱变更批次（新建/更新/删除行混合）。
     *
     * @param request 就诊、患者、行集合
     * @return 成功标记与新建药品医嘱主键列表
     * @throws BusinessException 门控失败、自费账户缺失、行操作或资源类型非法、域校验失败
     */
    public SaveDoctorStationAdviceDraftBatchResponse saveDoctorStationAdviceDraftBatch(SaveDoctorStationAdviceDraftBatchRequest request) {
        // 门控：加载门诊快照并校验患者上下文一致
        OutpatientEncounterContextQueryModel snapshot = EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        // Gate（BR-DOR-012）：过期禁止产生正向收费的暂存；整批仅 DELETE 删草稿放行
        if (!this.isAdviceDraftBatchDeleteOnly(request.getLines())) {
            outpatientEncounterClinicalWriteGate.assertClinicalWriteAllowed(snapshot);
        }
        // 解析当前操作人主键
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "未获取到当前操作人");
        Long orgId = snapshot.getOrganizationId();
        // 前置：至少存在个人现金或医保挂账账户；具体行按费用性质合同解析 account_id
        if (accountQueryService.getSelfPayAccount(request.getEncounterId()) == null
            && accountQueryService.getMedicalInsuranceAccount(request.getEncounterId()) == null) {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "就诊未解析到挂账账户，无法生成费用草稿");
        }
        // 收集新建药品医嘱主键，供前端局部刷新
        List<Long> newMedIds = new ArrayList<>();
        // Gate（BR-ORD-034）：皮试药保存前 FIFO 单批试算；无一单批够量须医生确认后方可暂存
        boolean confirmCrossLotSkinTest = Boolean.TRUE.equals(request.getConfirmCrossLotSkinTest());
        outpatientSkinTestFifoDraftGateSupport.assertDraftBatchSkinTestFifoGate(
            orgId, request.getEncounterId(), request.getLines(), confirmCrossLotSkinTest);
        // Pre：整批目录行一次预取，供「医保等级=自费」强制费用性质（避免逐行 N+1）
        Map<String, ProductDefinitionDisplayDto> lineProductByKey = this.loadLineProductsByKey(request.getLines());
        // 命令：按行操作码分发 CREATE/UPDATE/DELETE；单行失败则整批随 AppService UoW 回滚。
        for (DoctorStationAdviceDraftLineRequest line : request.getLines()) {
            String op = trimToEmpty(line.getLineOp()).toUpperCase(java.util.Locale.ROOT);
            // Cmd：目录医保等级=自费时，行合同强制改写为自费合同（删除行不涉及）
            if (!DoctorStationAdviceConstants.LINE_OP_DELETE.equals(op)) {
                this.applySelfPayCatalogContract(line, lineProductByKey);
            }
            // Pre：行级合同 → 挂账账户（双账户默认医保；选自费合同则挂个人现金）
            Long lineAccountId = this.resolveAdviceChargeAccountId(
                request.getEncounterId(), this.extractLineContractId(line));
            if (DoctorStationAdviceConstants.LINE_OP_CREATE.equals(op)) {
                handleCreateLine(request, line, operatorId, orgId, lineAccountId, newMedIds);
            } else if (DoctorStationAdviceConstants.LINE_OP_UPDATE.equals(op)) {
                handleUpdateLine(request, line, operatorId, orgId, lineAccountId);
            } else if (DoctorStationAdviceConstants.LINE_OP_DELETE.equals(op)) {
                handleDeleteLine(request, line, operatorId);
            } else {
                throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "不支持的行操作: " + line.getLineOp());
            }
        }
        // 装配：批次成功应答；新建药品 id 列表供前端局部刷新。
        SaveDoctorStationAdviceDraftBatchResponse resp = new SaveDoctorStationAdviceDraftBatchResponse();
        resp.setSuccess(Boolean.TRUE);
        resp.setNewMedicationRequestIds(newMedIds);
        resp.setMessage(DoctorStationAdviceConstants.RESPONSE_MESSAGE_OK);
        return resp;
    }

    /**
     * 判定暂存批次是否整批仅为 DELETE（删草稿不产生正向收费，过期可放行）。
     *
     * @param lines 暂存行；空或含 CREATE/UPDATE 则 false
     * @return true 表示仅删除草稿
     */
    private boolean isAdviceDraftBatchDeleteOnly(List<DoctorStationAdviceDraftLineRequest> lines) {
        // Gate：空批次不当作纯删除，仍走上游其它校验
        if (lines == null || lines.isEmpty()) {
            return false;
        }
        for (DoctorStationAdviceDraftLineRequest line : lines) {
            // Pre：行空或操作码非 DELETE → 含开立/改开，须过收费有效期
            if (line == null) {
                return false;
            }
            String op = trimToEmpty(line.getLineOp()).toUpperCase(java.util.Locale.ROOT);
            if (!DoctorStationAdviceConstants.LINE_OP_DELETE.equals(op)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 处理暂存批次中的 CREATE 行（新建草稿医嘱并按定价规则挂费用草稿；定价不满足开立口径时由 {@link #createChargeIfPossible} 阻断）。
     *
     * @param request    批次上下文（就诊、患者），用于组装域命令
     * @param line       单行请求（资源类型 + 各资源载荷）
     * @param operatorId 当前操作人，写入域命令
     * @param orgId      开立机构，药品草稿落库需要
     * @param accountId  挂账账户（按行费用性质解析后的 account_id）
     * @param newMedIds  输出：本轮新建的药品申请主键，供前端刷新列表或跳转
     * @throws BusinessException 资源类型非法、载荷缺失或域不变量失败（由下层抛出）
     */
    private void handleCreateLine(
        SaveDoctorStationAdviceDraftBatchRequest request,
        DoctorStationAdviceDraftLineRequest line,
        Long operatorId,
        Long orgId,
        Long accountId,
        List<Long> newMedIds
    ) {
        String pt = ProductTableNameHelper.normalize(line.getProductTableName());
        if (ProductTableNameHelper.isMedication(pt)) {
            // Gate：开立单位须可按目录换算拆零，禁止异品单位入库
            this.assertMedicationDraftUnitConvertible(line);
            // 药品：先落药品申请草稿（含生成来源），再按需调整组号，最后按批号售价定价行生成费用草稿（缺失则整批保存失败）
            Long newMedicationRequestId = medicationRequestDomainService.createMedicationOrderDraft(
                doctorStationAdviceMapper.toCreateMedicationOrderDraftCommand(request, line, operatorId, orgId));
            if (line.getMedicationPayload() != null && line.getMedicationPayload().getGroupId() != null) {
                // 成组：与另开成组接口一致，此处允许单行创建后立即并入组
                medicationRequestDomainService.adjustMedicationOrderGroup(
                    doctorStationAdviceMapper.toAdjustMedicationGroupCommand(
                        List.of(newMedicationRequestId), line.getMedicationPayload().getGroupId(), operatorId));
            }
            createChargeIfPossible(request, newMedicationRequestId, TableNameConstants.MED_MEDICATION_REQUEST,
                TableNameConstants.MED_MEDICATION_DEFINITION, line.getMedicationPayload().getMedicationDefinitionId(),
                line.getMedicationPayload().getQuantity(), line.getMedicationPayload().getUnitCode(),
                loadSingleProduct(TableNameConstants.MED_MEDICATION_DEFINITION, line.getMedicationPayload().getMedicationDefinitionId()),
                line.getMedicationPayload().getDispenseLocationId(), line.getMedicationPayload().getMethodCode(),
                accountId, orgId, operatorId);
            // Cmd（BR-ORD-025）：皮试药联动 companion 皮试检查 SR + 操作费草稿。
            doctorStationSkinTestSyncOrchestrator.syncAfterMedicationDraftLine(
                ChargePolicy.OUTPATIENT, request.getEncounterId(), request.getPatientId(), accountId, orgId, operatorId,
                newMedicationRequestId, this.toSkinTestSpec(line.getMedicationPayload()));
            newMedIds.add(newMedicationRequestId);
        } else if (ProductTableNameHelper.isDevice(pt)) {
            // 耗材：草稿 + 费用；医生站不选房，直接落取药科室模板默认发材房
            CreateDeviceOrderDraftCommand createDeviceCmd =
                doctorStationAdviceMapper.toCreateDeviceOrderDraftCommand(request, line, operatorId);
            // Pre：行级合同 id → bus_no 落 contract_code，供列表回显费用性质
            this.applyDeviceContractCode(createDeviceCmd.getItem(), this.extractLineContractId(line));
            // Pre：目录读模型供默认发材房 category/type；费用草稿同用该行
            ProductDefinitionDisplayDto deviceProductRow = loadSingleProduct(
                TableNameConstants.ADM_DEVICE_DEFINITION, line.getDevicePayload().getDeviceDefinitionId());
            String deviceCategoryCode = null;
            String deviceTypeCode = null;
            if (deviceProductRow != null) {
                deviceCategoryCode = deviceProductRow.getCategoryCode();
                deviceTypeCode = deviceProductRow.getTypeCode();
            }
            // Pre：仅取配置默认发材房写入 location_id/perform_location；换房在护士站执行
            Long defaultDeviceDispenseLocationId =
                doctorStationAdviceFifoAllocationAssembler.resolveDeviceDispenseLocationOrThrow(
                    orgId,
                    line.getDevicePayload().getDeviceDefinitionId(),
                    deviceCategoryCode,
                    deviceTypeCode,
                    null,
                    null);
            createDeviceCmd.getItem().setLocationId(defaultDeviceDispenseLocationId);
            createDeviceCmd.getItem().setPerformLocation(defaultDeviceDispenseLocationId);
            Long newDeviceRequestId = deviceRequestDomainService.createDeviceOrderDraft(createDeviceCmd);
            createChargeIfPossible(request, newDeviceRequestId, TableNameConstants.WKF_DEVICE_REQUEST,
                TableNameConstants.ADM_DEVICE_DEFINITION, line.getDevicePayload().getDeviceDefinitionId(),
                line.getDevicePayload().getQuantity(), line.getDevicePayload().getUnitCode(),
                deviceProductRow,
                defaultDeviceDispenseLocationId, null,
                accountId, orgId, operatorId);
        } else if (ProductTableNameHelper.isActivity(pt)) {
            // 诊疗：必须先解析活动定义对应的产品读模型行，再落服务申请草稿（携带展示/计价元数据）
            ProductDefinitionDisplayDto activityProductRow =
                loadSingleProduct(TableNameConstants.WKF_ACTIVITY_DEFINITION, line.getServicePayload().getActivityDefinitionId());
            // Gate：门诊禁开嘱托（目录已排除；写路径再拦预选/组套绕过，BR-ORD-032）
            String activityName = null;
            if (activityProductRow != null) {
                activityName = activityProductRow.getProductName();
            }
            String categoryCode = null;
            if (activityProductRow != null) {
                categoryCode = activityProductRow.getCategoryCode();
            }
            inpatientEntrustOrderGateSupport.assertNotEntrustForOutpatient(categoryCode, activityName);
            Long newServiceRequestId = serviceRequestDomainService.createServiceRequestDraft(
                doctorStationAdviceMapper.toCreateServiceRequestDraftCommand(request, line, activityProductRow, operatorId));
            createChargeIfPossible(request, newServiceRequestId, TableNameConstants.WKF_SERVICE_REQUEST,
                TableNameConstants.WKF_ACTIVITY_DEFINITION, line.getServicePayload().getActivityDefinitionId(),
                ServiceAdviceDraftCommandHelper.requireQuantity(
                    line.getServicePayload().getQuantity(), line.getServicePayload().getChildOverridesJson()),
                ServiceAdviceDraftCommandHelper.requireUnitCode(
                    line.getServicePayload().getUnitCode(), line.getServicePayload().getChildOverridesJson(), activityProductRow),
                activityProductRow, null, null, accountId, orgId, operatorId);
        } else {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "不支持的产品定义表名: " + line.getProductTableName());
        }
    }

    /**
     * 处理 UPDATE 行——先作废「未计费且仍为草稿」的收费项，避免改医嘱后费用仍指向旧定义，再改医嘱并重挂费用。
     *
     * @param request    批次上下文
     * @param line       含 {@code requestId} 与各资源载荷
     * @param operatorId 操作人
     * @param orgId      机构上下文（费用草稿）
     * @param accountId  挂账账户（按行费用性质解析；UPDATE 会作废旧草稿费后按新账户重建）
     * @throws BusinessException 资源类型非法、requestId 缺失（由 Mapper/域抛出）或域校验失败
     */
    private void handleUpdateLine(
        SaveDoctorStationAdviceDraftBatchRequest request,
        DoctorStationAdviceDraftLineRequest line,
        Long operatorId,
        Long orgId,
        Long accountId
    ) {
        String pt = ProductTableNameHelper.normalize(line.getProductTableName());
        if (ProductTableNameHelper.isMedication(pt)) {
            // Gate：变更后的开立单位仍须可换算拆零
            this.assertMedicationDraftUnitConvertible(line);
            // 药品：作废旧草稿费用 → 改药品草稿 → 再按新定义/数量生成费用草稿
            chargeItemDomainService.voidUnbilledDraftChargeItemsByServiceAnchor(
                doctorStationAdviceMapper.toVoidDraftChargeAnchor(
                    request.getEncounterId(), TableNameConstants.MED_MEDICATION_REQUEST, line.getRequestId(), operatorId));
            medicationRequestDomainService.changeMedicationOrderDraft(
                doctorStationAdviceMapper.toChangeMedicationOrderDraftCommand(line, operatorId));
            createChargeIfPossible(request, line.getRequestId(), TableNameConstants.MED_MEDICATION_REQUEST,
                TableNameConstants.MED_MEDICATION_DEFINITION, line.getMedicationPayload().getMedicationDefinitionId(),
                line.getMedicationPayload().getQuantity(), line.getMedicationPayload().getUnitCode(),
                loadSingleProduct(TableNameConstants.MED_MEDICATION_DEFINITION, line.getMedicationPayload().getMedicationDefinitionId()),
                line.getMedicationPayload().getDispenseLocationId(), line.getMedicationPayload().getMethodCode(),
                accountId, orgId, operatorId);
            // Cmd（BR-ORD-025）：皮试标志变更时同步 companion 皮试检查 SR。
            doctorStationSkinTestSyncOrchestrator.syncAfterMedicationDraftLine(
                ChargePolicy.OUTPATIENT, request.getEncounterId(), request.getPatientId(), accountId, orgId, operatorId,
                line.getRequestId(), this.toSkinTestSpec(line.getMedicationPayload()));
        } else if (ProductTableNameHelper.isDevice(pt)) {
            chargeItemDomainService.voidUnbilledDraftChargeItemsByServiceAnchor(
                doctorStationAdviceMapper.toVoidDraftChargeAnchor(
                    request.getEncounterId(), TableNameConstants.WKF_DEVICE_REQUEST, line.getRequestId(), operatorId));
            ChangeDeviceOrderDraftCommand changeDeviceCmd =
                doctorStationAdviceMapper.toChangeDeviceOrderDraftCommand(line, operatorId);
            // Pre：行级合同 id → bus_no 更新 contract_code，供列表回显费用性质
            this.applyDeviceContractCode(changeDeviceCmd.getItem(), this.extractLineContractId(line));
            // Cmd：改量/单位等；不改发材房（医生站无选房）
            deviceRequestDomainService.changeDeviceOrderDraft(changeDeviceCmd);
            // Pre：费用择价仍可用目录回传 dispenseLocationId；空则写路径回落模板
            createChargeIfPossible(request, line.getRequestId(), TableNameConstants.WKF_DEVICE_REQUEST,
                TableNameConstants.ADM_DEVICE_DEFINITION, line.getDevicePayload().getDeviceDefinitionId(),
                line.getDevicePayload().getQuantity(), line.getDevicePayload().getUnitCode(),
                loadSingleProduct(TableNameConstants.ADM_DEVICE_DEFINITION, line.getDevicePayload().getDeviceDefinitionId()),
                line.getDevicePayload().getDispenseLocationId(), null,
                accountId, orgId, operatorId);
        } else if (ProductTableNameHelper.isActivity(pt)) {
            chargeItemDomainService.voidUnbilledDraftChargeItemsByServiceAnchor(
                doctorStationAdviceMapper.toVoidDraftChargeAnchor(
                    request.getEncounterId(), TableNameConstants.WKF_SERVICE_REQUEST, line.getRequestId(), operatorId));
            ProductDefinitionDisplayDto activityProductRow =
                loadSingleProduct(TableNameConstants.WKF_ACTIVITY_DEFINITION, line.getServicePayload().getActivityDefinitionId());
            // Gate：UPDATE 亦禁嘱托（预选/改活动定义绕过目录，BR-ORD-032）
            String activityName = null;
            if (activityProductRow != null) {
                activityName = activityProductRow.getProductName();
            }
            String categoryCode = null;
            if (activityProductRow != null) {
                categoryCode = activityProductRow.getCategoryCode();
            }
            inpatientEntrustOrderGateSupport.assertNotEntrustForOutpatient(categoryCode, activityName);
            serviceRequestDomainService.modifyServiceRequestDraft(doctorStationAdviceMapper.toModifyServiceRequestDraftCommand(line, operatorId));
            createChargeIfPossible(request, line.getRequestId(), TableNameConstants.WKF_SERVICE_REQUEST,
                TableNameConstants.WKF_ACTIVITY_DEFINITION, line.getServicePayload().getActivityDefinitionId(),
                ServiceAdviceDraftCommandHelper.requireQuantity(
                    line.getServicePayload().getQuantity(), line.getServicePayload().getChildOverridesJson()),
                ServiceAdviceDraftCommandHelper.requireUnitCode(
                    line.getServicePayload().getUnitCode(), line.getServicePayload().getChildOverridesJson(), activityProductRow),
                activityProductRow, null, null, accountId, orgId, operatorId);
        } else {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "不支持的产品定义表名: " + line.getProductTableName());
        }
    }

    /**
     * 处理 DELETE 行——先作废未计费草稿费用，再物理/逻辑删除医嘱草稿（语义由域服务定义）。
     *
     * @param request    批次上下文
     * @param line       必须带 {@code requestId}，否则无法定位待删聚合
     * @param operatorId 操作人
     * @throws BusinessException {@code requestId} 为空、资源类型非法或域拒绝删除
     */
    private void handleDeleteLine(SaveDoctorStationAdviceDraftBatchRequest request, DoctorStationAdviceDraftLineRequest line, Long operatorId) {
        String pt = ProductTableNameHelper.normalize(line.getProductTableName());
        if (line.getRequestId() == null) {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "DELETE 操作 requestId 不能为空");
        }
        if (ProductTableNameHelper.isMedication(pt)) {
            chargeItemDomainService.voidUnbilledDraftChargeItemsByServiceAnchor(
                doctorStationAdviceMapper.toVoidDraftChargeAnchor(
                    request.getEncounterId(), TableNameConstants.MED_MEDICATION_REQUEST, line.getRequestId(), operatorId));
            // Cmd（BR-ORD-025）：删皮试药前先清理草稿态 companion 皮试检查 SR。
            doctorStationSkinTestSyncOrchestrator.removeDraftCompanionSkinTestServiceRequest(
                ChargePolicy.OUTPATIENT, request.getEncounterId(), line.getRequestId(), operatorId);
            medicationRequestDomainService.removeMedicationOrderDraft(
                doctorStationAdviceMapper.toRemoveMedicationOrderDraftCommand(line.getRequestId(), operatorId));
        } else if (ProductTableNameHelper.isDevice(pt)) {
            chargeItemDomainService.voidUnbilledDraftChargeItemsByServiceAnchor(
                doctorStationAdviceMapper.toVoidDraftChargeAnchor(
                    request.getEncounterId(), TableNameConstants.WKF_DEVICE_REQUEST, line.getRequestId(), operatorId));
            deviceRequestDomainService.removeDeviceOrderDraft(
                doctorStationAdviceMapper.toRemoveDeviceOrderDraftCommand(line.getRequestId(), operatorId));
        } else if (ProductTableNameHelper.isActivity(pt)) {
            chargeItemDomainService.voidUnbilledDraftChargeItemsByServiceAnchor(
                doctorStationAdviceMapper.toVoidDraftChargeAnchor(
                    request.getEncounterId(), TableNameConstants.WKF_SERVICE_REQUEST, line.getRequestId(), operatorId));
            serviceRequestDomainService.removeServiceRequestDraft(
                doctorStationAdviceMapper.toRemoveServiceRequestDraftCommand(line.getRequestId(), operatorId));
        } else {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "不支持的产品定义表名: " + line.getProductTableName());
        }
    }

    /**
     * 在存在收费项定义「定价行」的前提下，为当前医嘱申请生成一笔就诊费用草稿。
     *
     * <p>定义主键为空时不生成费用（历史兼容）；定义主键非空时经
     * {@link ClinicalCatalogPriceResolver#resolveDraftChargePriceLine} 定价（诊疗 {@code SALE} 择优；
     * 药耗按全院策略取批号 {@code LOT_NUMBER_PRICE} 或目录 {@code SALE}；
     * {@code clientResolvedDispenseLocationId} 非空时 FIFO 直接在该库位取批号、不再 match 取药科室模板），
     * 无命中则抛出 {@link BusinessException}，避免无锚点费用默默落库。</p>
     *
     * @param request        就诊与患者，写入费用项
     * @param requestId      医嘱申请主键，作为收费 service_id
     * @param requestTable   医嘱申请物理表名，与收费锚点一致
     * @param definitionTable 定价查询用的定义表（药品定义/活动定义/耗材定义）
     * @param definitionId   定义主键；为 {@code null} 时不查询定价、不生成费用
     * @param quantity       计价数量（与医嘱请求 quantity 同语义）
     * @param quantityUnit   计价单位 code
     * @param productRow     产品定义读模型
     * @param clientResolvedDispenseLocationId 目录 IF-DOR-11 已解析发药库位；药耗非空时写路径不再 match 模板
     * @param methodCode     给药途径（药品 FIFO 模板 calcScore）；诊疗/耗材可空
     * @param accountId      挂账账户
     * @param orgId          机构
     * @param operatorId     操作人
     * @throws BusinessException 定义主键已给出但无可用开立口径定价行时抛出（错误码 {@link ErrorCodeConstants#CHARGE_ITEM_DEFINITION_INVALID_ARGUMENT}）
     */
    private void createChargeIfPossible(
        SaveDoctorStationAdviceDraftBatchRequest request,
        Long requestId,
        String requestTable,
        String definitionTable,
        Long definitionId,
        java.math.BigDecimal quantity,
        String quantityUnit,
        ProductDefinitionDisplayDto productRow,
        Long clientResolvedDispenseLocationId,
        String methodCode,
        Long accountId,
        Long orgId,
        Long operatorId
    ) {
        if (definitionId == null) {
            // 历史兼容：未重选定义时不挂费（UPDATE 行可能仅改数量/用法）
            return;
        }
        // Pre：按定义 + 目录已解析库位解析开立口径价（策略0=批号售价；策略1=目录 SALE）
        ChargeItemDefinition priceLine = clinicalCatalogPriceResolver.resolveDraftChargePriceLine(
            definitionTable,
            definitionId,
            productRow,
            orgId,
            request.getEncounterId(),
            clientResolvedDispenseLocationId,
            methodCode
        );
        if (priceLine == null) {
            // Gate：无定价行阻断草稿挂费；文案随全院药耗售价策略区分批号/目录
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_DEFINITION_INVALID_ARGUMENT,
                this.buildMissingClinicalPriceMessage());
        }
        // Cmd：落一笔未计费费用草稿，锚定当前医嘱 requestId
        Long parentChargeId = chargeItemDomainService.createDraftChargeItemFromOrder(
            doctorStationAdviceMapper.toCreateChargeItemDraftFromOrder(
                request.getEncounterId(), request.getPatientId(), accountId, orgId, operatorId,
                requestId, requestTable, definitionTable, definitionId, priceLine, quantity, quantityUnit, productRow));
        // Cmd：带子项诊疗在父草稿后补写子项账单（结算读冻价；无子项则跳过）
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(definitionTable)) {
            activityDefinitionPackageChargePersistSupport.persistPackageChildChargeItemsAfterParent(
                parentChargeId, definitionId, operatorId);
        }
    }

    /**
     * 开立无定价行时的业务文案（随全院药耗售价策略区分批号/目录）。
     *
     * @return 非空提示语
     */
    private String buildMissingClinicalPriceMessage() {
        // 策略1：药耗开立只认目录 SALE
        if (this.medicationDeviceSalePricingStrategyResolver.isCatalogSaleStrategy()) {
            return "未配置符合开立规则的收费定价（诊疗须零售价 SALE，药品/耗材须目录售价 SALE）。请先维护收费项定价后再保存医嘱。";
        }
        return "未配置符合开立规则的收费定价（诊疗须零售价 SALE，药品/耗材须批号售价 LOT_NUMBER_PRICE）。请先维护收费项定价后再保存医嘱。";
    }

    /**
     * 药品草稿 CREATE/UPDATE：断言载荷 {@code unitCode} 可按目录换算为拆零。
     *
     * @param line 草稿行
     */
    private void assertMedicationDraftUnitConvertible(DoctorStationAdviceDraftLineRequest line) {
        SaveMedicationAdviceDraftLinePayload payload = line.getMedicationPayload();
        if (payload == null) {
            throw new BusinessException(
                ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                DoctorStationAdviceConstants.MSG_MEDICATION_DRAFT_PAYLOAD_REQUIRED);
        }
        String unitCode = trimToEmpty(payload.getUnitCode());
        if (StringUtils.isEmpty(unitCode)) {
            return;
        }
        Long medicationDefinitionId = payload.getMedicationDefinitionId();
        if (medicationDefinitionId == null && line.getRequestId() != null) {
            MedicationRequest existing = medicationRequestQueryService.findById(line.getRequestId());
            if (existing != null) {
                medicationDefinitionId = existing.getMedicationId();
            }
        }
        if (medicationDefinitionId == null) {
            throw new BusinessException(
                ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                DoctorStationAdviceConstants.MSG_MEDICATION_DRAFT_PAYLOAD_REQUIRED);
        }
        ProductDefinitionDisplayDto product = this.loadSingleProduct(
            TableNameConstants.MED_MEDICATION_DEFINITION, medicationDefinitionId);
        MedicationAdviceUnitConversionGate.assertUnitConvertibleToSplit(product, unitCode);
    }
    /**
     * 按产品表与主键加载单条产品定义读模型，供诊疗开立前校验与展示。
     *
     * @param table 产品来源表名
     * @param id    定义主键
     * @return 读模型
     * @throws BusinessException 未命中
     */
    private ProductDefinitionDisplayDto loadSingleProduct(String table, Long id) {
        ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
        lookup.setProductTableName(table);
        lookup.setProductDefinitionId(id);
        Map<String, ProductDefinitionDisplayDto> map = productDefinitionDisplayTerminologyAssembler.loadAsMap(List.of(lookup));
        String key = ProductDefinitionKeyUtil.buildCompositeKey(table, id);
        ProductDefinitionDisplayDto row = map.get(key);
        if (row == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "未找到诊疗活动产品定义行");
        }
        return row;
    }

    /**
     * 签发医嘱批次（药品批次号、处方号、诊疗外呼占位）。
     *
     * <p>签发成功后，将本批次内各医嘱锚点下仍处于 DRAFT 的收费明细升为 PLANNED，以便门诊收费预结算通过。
     * 皮试药 FIFO 单批优先见 BR-ORD-034；无一单批够量且未确认时抛 EX-ORD-309（整批事务回滚）。
     * 药耗 FIFO 跨批次取用见 BR-ORD-035；多段且未确认时抛 EX-ORD-310（整批事务回滚）。</p>
     *
     * @param request 就诊、患者、签发目标集合；可选 {@code confirmCrossLotSkinTest} / {@code confirmCrossLotPricing}
     * @return 药品处方号映射
     * @throws BusinessException 门控失败、产品表名不支持、需确认跨批，或域签发/费用状态迁移失败
     */
    public SignDoctorStationAdviceBatchResponse signDoctorStationAdviceBatch(SignDoctorStationAdviceBatchRequest request) {
        // 门控：加载门诊快照并校验患者上下文一致
        OutpatientEncounterContextQueryModel snapshot = EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        // Gate（BR-DOR-012）：接诊自然日起满 2 天禁止签发医嘱
        outpatientEncounterClinicalWriteGate.assertClinicalWriteAllowed(snapshot);
        // 解析当前操作人主键与机构上下文
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "未获取到当前操作人");
        Long orgId = snapshot.getOrganizationId();
        // 签发默认挂账户：双账户优先医保、单户个人现金；药/耗材循环内再按行 contractId 覆盖
        Long defaultChargeAccountId = this.resolveAdviceChargeAccountId(request.getEncounterId(), null);
        // 收集药品医嘱与处方号映射，供前端展示
        Map<Long, String> rxMap = new HashMap<>();
        // Pre：本批药品签发目标主键（分方只带这些 DRAFT + 已 ACTIVE 未收费，不写其它未签发草稿）
        List<Long> signingMedicationRequestIds = new ArrayList<>();
        for (DoctorStationAdviceResourceKeyDto signTarget : request.getSignTargets()) {
            String productTable = ProductTableNameHelper.normalize(signTarget.getProductTableName());
            if (ProductTableNameHelper.isMedication(productTable) && signTarget.getRequestId() != null) {
                signingMedicationRequestIds.add(signTarget.getRequestId());
            }
        }
        // Pre（BR-ORD-023）：药品签发前对本批目标 ∪ 已签发未收费重分方，再逐条 signMedicationOrder
        Map<Long, String> splitPrescriptionNoByRequestId = Map.of();
        if (!signingMedicationRequestIds.isEmpty()) {
            splitPrescriptionNoByRequestId = outpatientPrescriptionSplitAssembler.splitAndAssignPrescriptions(
                request.getEncounterId(), orgId, operatorId, signingMedicationRequestIds);
        }
        // Pre（BR-ORD-025）：签发皮试药时自动扩 companion 皮试检查 SR 至待签发集合。
        List<DoctorStationAdviceResourceKeyDto> signTargets =
            this.fromSignTargetSpecs(doctorStationSkinTestSyncOrchestrator
                .expandSignTargetsWithLinkedSkinTestServiceRequests(this.toSignTargetSpecs(request.getSignTargets())));
        // Pre：批量预取本批药品列表模型（中药门禁）与 FIFO 上下文，减少循环 N+1；写路径仍逐条
        Map<Long, MedicationRequestListQueryModel> medicationListById =
            this.mapMedicationListModelsByIds(signingMedicationRequestIds);
        Map<Long, MedicationRequestFifoSignContext> medicationFifoById =
            this.orderRequestFifoSignContextLoader.loadMedicationFifoSignContextsOrThrow(signingMedicationRequestIds);

        // Gate：本批药品申请必须属于当前就诊/患者，防止切患者后串挂费
        for (Long medicationRequestId : signingMedicationRequestIds) {
            MedicationRequestListQueryModel owned = medicationListById.get(medicationRequestId);
            if (owned == null) {
                throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_NOT_FOUND, "药品申请不存在");
            }
            if (!Objects.equals(request.getEncounterId(), owned.getEncounterId())
                || !Objects.equals(request.getPatientId(), owned.getPatientId())) {
                throw new BusinessException(
                    ErrorCodeConstants.MEDICATION_REQUEST_RULE_CONFLICT,
                    "处方不属于当前患者/就诊，请刷新后重试");
            }
        }
        // Pre：批内挂费读缓存——同药定价/产品展示只查一次，选价规则不变
        OutpatientMedicationSignChargeOrchestrator.SignChargeReadCache signChargeReadCache =
            new OutpatientMedicationSignChargeOrchestrator.SignChargeReadCache();
        Set<Long> medicationDefinitionIdsForCharge = new LinkedHashSet<>();
        for (MedicationRequestFifoSignContext fifoCtx : medicationFifoById.values()) {
            if (fifoCtx == null || fifoCtx.getMedicationId() == null) {
                continue;
            }
            medicationDefinitionIdsForCharge.add(fifoCtx.getMedicationId());
        }
        this.outpatientMedicationSignChargeOrchestrator.prefetchMedicationCatalogReads(
            signChargeReadCache, medicationDefinitionIdsForCharge);
        // Pre：本批药品目录医保等级一次预取，历史草稿合同仍为医保时签发挂账也强制自费
        Map<Long, Integer> chrgitmLvByMedicationDefinitionId =
            selfPayCatalogChargePolicy.loadMedicationChrgitmLvByDefinitionId(medicationDefinitionIdsForCharge);
        // Pre：本批耗材 FIFO 上下文一次装载，供挂费预取与循环复用（避免双查）
        Map<Long, DeviceRequestFifoSignContext> deviceFifoById = new HashMap<>();
        Set<Long> deviceDefinitionIdsForCharge = new LinkedHashSet<>();
        List<ProductDefinitionBatchLookup> deviceChrgitmLookups = new ArrayList<>();
        for (DoctorStationAdviceResourceKeyDto signTarget : signTargets) {
            String productTable = ProductTableNameHelper.normalize(signTarget.getProductTableName());
            if (!ProductTableNameHelper.isDevice(productTable) || signTarget.getRequestId() == null) {
                continue;
            }
            DeviceRequestFifoSignContext fifoDevCtx =
                this.orderRequestFifoSignContextLoader.loadDeviceFifoSignContextOrThrow(signTarget.getRequestId());
            deviceFifoById.put(signTarget.getRequestId(), fifoDevCtx);
            if (fifoDevCtx.getDeviceDefId() != null) {
                deviceDefinitionIdsForCharge.add(fifoDevCtx.getDeviceDefId());
                ProductDefinitionBatchLookup deviceLookup = new ProductDefinitionBatchLookup();
                deviceLookup.setProductTableName(TableNameConstants.ADM_DEVICE_DEFINITION);
                deviceLookup.setProductDefinitionId(fifoDevCtx.getDeviceDefId());
                deviceChrgitmLookups.add(deviceLookup);
            }
        }
        // Pre：本批耗材目录医保等级一次预取，历史草稿账户仍为医保时签发挂账也强制自费
        Map<String, Integer> chrgitmLvByDeviceKey =
            selfPayCatalogChargePolicy.loadChrgitmLvByProductKey(deviceChrgitmLookups);
        this.outpatientMedicationSignChargeOrchestrator.prefetchDeviceCatalogReads(
            signChargeReadCache, deviceDefinitionIdsForCharge);
        // Gate（BR-PRC-LOCK-007）：pending 调价窗口禁止对本批药/耗签发，避免审批夹心价
        this.pendingPriceAdjustmentSignGate.assertNoPendingForMedications(medicationDefinitionIdsForCharge);
        this.pendingPriceAdjustmentSignGate.assertNoPendingForDevices(deviceDefinitionIdsForCharge);
        // Pre（BR-ORD-034）：跨批确认已在 IF-DOR-14 保存完成；签发相位不再抛 EX-ORD-309
        boolean confirmCrossLotSkinTest = true;
        // Pre（BR-ORD-035）：跨批次金额确认；首次签发未传则多段 FIFO 抛 EX-ORD-310
        boolean confirmCrossLotPricing = Boolean.TRUE.equals(request.getConfirmCrossLotPricing());
        // Cmd：按目标类型签发；诊疗分支触发外呼网关占位
        for (DoctorStationAdviceResourceKeyDto t : signTargets) {
            String pt = ProductTableNameHelper.normalize(t.getProductTableName());
            if (ProductTableNameHelper.isMedication(pt)) {
                // Gate：中药饮片须在中医 Tab 签发（BR-TCM-ISO-001），避免与 IF-DOR-37 双轨冲突
                MedicationRequestListQueryModel medRow = medicationListById.get(t.getRequestId());
                if (medRow != null && Boolean.TRUE.equals(medRow.getTcmFlag())) {
                    throw new BusinessException(
                        ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "请在中医 Tab 签发");
                }
                String prescriptionNo = splitPrescriptionNoByRequestId.get(t.getRequestId());
                if (StringUtils.isEmpty(prescriptionNo)) {
                    throw new BusinessException(
                        ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "药品医嘱处方分方未生成处方号");
                }
                medicationRequestDomainService.signMedicationOrder(
                    doctorStationAdviceMapper.toSignMedicationOrderCommand(t.getRequestId(), prescriptionNo, operatorId));
                rxMap.put(t.getRequestId(), prescriptionNo);
                MedicationRequestFifoSignContext fifoMedCtx = medicationFifoById.get(t.getRequestId());
                if (fifoMedCtx == null) {
                    throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_NOT_FOUND, "药品申请不存在");
                }
                // Pre：分方后的处方号写回 FIFO 切片（装载早于 sign，上下文内原号可能为空）
                fifoMedCtx.setPrescriptionNo(prescriptionNo);
                // Pre：按药品行已落库 contractId 解析挂账，避免整批默认医保覆盖医生选自费
                Long medicationContractId = null;
                if (medRow != null) {
                    medicationContractId = medRow.getContractId();
                }
                // Cmd：目录医保等级=自费则挂账合同强制自费（兜底历史草稿；暂存阶段已强制改写）
                medicationContractId = selfPayCatalogChargePolicy.enforceContractId(
                    chrgitmLvByMedicationDefinitionId.get(fifoMedCtx.getMedicationId()), medicationContractId);
                Long medicationAccountId = this.resolveAdviceChargeAccountId(
                    request.getEncounterId(), medicationContractId);
                // Cmd：FIFO 发放 + 分段挂费 + PLANNED（皮试单批优先 / 跨批金额确认见 BR-ORD-034/035）
                outpatientMedicationSignChargeOrchestrator.replaceFifoDispenseAndPlanChargesAfterMedicationSigned(
                    request.getEncounterId(), request.getPatientId(), medicationAccountId, orgId, operatorId,
                    t.getRequestId(), fifoMedCtx, signChargeReadCache, confirmCrossLotSkinTest, confirmCrossLotPricing);
            } else if (ProductTableNameHelper.isActivity(pt)) {
                // 诊疗：域 sign 后 LIS Extension；检查类直调 PacsWorkItem
                serviceRequestDomainService.signServiceRequest(
                    doctorStationAdviceMapper.toSignServiceRequestCommand(t.getRequestId(), operatorId));
                dispatchLabOrImagingAdvice(
                    request.getEncounterId(), request.getPatientId(), t.getRequestId(), orgId, operatorId);
                // 诊疗申请签发完成：检查/治疗类费用行进入可预结算态。
                chargeItemDomainService.planDraftChargeItemsAfterAdviceSigned(
                    request.getEncounterId(), TableNameConstants.WKF_SERVICE_REQUEST, t.getRequestId());
            } else if (ProductTableNameHelper.isDevice(pt)) {
                // 耗材：签发后走 FIFO 分段发放与费用升位
                deviceRequestDomainService.signDeviceOrder(doctorStationAdviceMapper.toSignDeviceOrderCommand(t.getRequestId(), operatorId));
                // Pre：签发前读取草稿费用账户，保留医生所选费用性质（耗材实体无 contract_id）
                Long deviceAccountId = this.resolveDeviceDraftChargeAccountId(
                    request.getEncounterId(), t.getRequestId(), defaultChargeAccountId);
                chargeItemDomainService.voidUnbilledDraftChargeItemsByServiceAnchors(
                    request.getEncounterId(), TableNameConstants.WKF_DEVICE_REQUEST, List.of(t.getRequestId()));
                DeviceRequestFifoSignContext fifoDevCtx = deviceFifoById.get(t.getRequestId());
                if (fifoDevCtx == null) {
                    fifoDevCtx = this.orderRequestFifoSignContextLoader.loadDeviceFifoSignContextOrThrow(t.getRequestId());
                }
                Integer deviceChrgitmLv = chrgitmLvByDeviceKey.get(ProductDefinitionKeyUtil.buildCompositeKey(
                    TableNameConstants.ADM_DEVICE_DEFINITION, fifoDevCtx.getDeviceDefId()));
                // Cmd：耗材目录医保等级=自费则挂账改为自费户（兜底历史草稿；暂存阶段已强制改写）
                if (selfPayCatalogChargePolicy.isSelfPayLevel(deviceChrgitmLv)) {
                    deviceAccountId = this.resolveAdviceChargeAccountId(
                        request.getEncounterId(),
                        selfPayCatalogChargePolicy.enforceContractId(deviceChrgitmLv, null));
                }
                // Pre：发材库位取请求已落的默认配置；空则再解析模板默认（禁止签发后 location_id 仍空）
                Long deviceSignDispenseLocationId =
                    doctorStationAdviceFifoAllocationAssembler.resolveDeviceDispenseLocationOrThrow(
                        orgId,
                        fifoDevCtx.getDeviceDefId(),
                        fifoDevCtx.getCatalogCategoryCode(),
                        null,
                        fifoDevCtx.getPerformLocationId(),
                        fifoDevCtx.getLocationId());
                // Cmd：在默认发材房上 FIFO 定批；库存不足阻断签发（护士换房在执行相位）
                List<ReplaceFifoDeviceDispenseDraftsCommand.Segment> devSegments =
                    doctorStationAdviceFifoAllocationAssembler.allocateDeviceFifoAtPerformLocation(
                        fifoDevCtx.getEncounterId(),
                        deviceSignDispenseLocationId,
                        fifoDevCtx.getDeviceDefId(),
                        fifoDevCtx.getUnitCode(),
                        fifoDevCtx.getQuantity());
                List<BigDecimal> devQtys = new ArrayList<>();
                List<String> devLotNumbers = new ArrayList<>();
                for (ReplaceFifoDeviceDispenseDraftsCommand.Segment seg : devSegments) {
                    // Pre：分段数量与 FIFO 批号等长传入挂费，禁止跨批号 priority 择优
                    devQtys.add(seg.getQuantity());
                    devLotNumbers.add(seg.getLotNumber());
                }
                // Gate（BR-ORD-035）：耗材多段 FIFO 同样须确认分段金额
                this.outpatientMedicationSignChargeOrchestrator.assertCrossLotPricingConfirmedOrThrow(
                    TableNameConstants.ADM_DEVICE_DEFINITION,
                    fifoDevCtx.getDeviceDefId(),
                    fifoDevCtx.getUnitCode(),
                    devQtys,
                    devLotNumbers,
                    signChargeReadCache,
                    confirmCrossLotPricing);
                ReplaceFifoDeviceDispenseDraftsCommand fifoDevCmd = new ReplaceFifoDeviceDispenseDraftsCommand();
                fifoDevCmd.setOperatorId(operatorId);
                fifoDevCmd.setDeviceReqId(fifoDevCtx.getDeviceReqId());
                fifoDevCmd.setDeviceDefId(fifoDevCtx.getDeviceDefId());
                fifoDevCmd.setEncounterId(fifoDevCtx.getEncounterId());
                fifoDevCmd.setPatientId(fifoDevCtx.getPatientId());
                fifoDevCmd.setUnitCode(fifoDevCtx.getUnitCode());
                fifoDevCmd.setSegments(devSegments);
                List<Long> devDispenseIds = deviceDispenseDomainService.replaceFifoDraftDispensesAfterDoctorStationSign(fifoDevCmd);
                // Cmd：请求侧冗余首段签发批号，与发放行同口径（禁止空批）
                if (!devSegments.isEmpty()) {
                    deviceRequestDomainService.bindLotNumberAfterDoctorStationFifoSign(
                        fifoDevCtx.getDeviceReqId(),
                        devSegments.get(0).getLotNumber());
                }
                // Cmd：回写 location_id + perform_location，与发放行发材房对齐（护士/医技可见性轴）
                deviceRequestDomainService.bindDispenseLocationsAfterDoctorStationFifoSign(
                    fifoDevCtx.getDeviceReqId(),
                    deviceSignDispenseLocationId);
                // Pre：优先复用暂存时按费用性质解析的账户；无草稿费用时回落就诊默认账户
                this.outpatientMedicationSignChargeOrchestrator.createDispenseSegmentChargeDrafts(
                    request.getEncounterId(), request.getPatientId(), deviceAccountId, orgId, operatorId,
                    fifoDevCtx.getDeviceReqId(),
                    TableNameConstants.WKF_DEVICE_REQUEST,
                    TableNameConstants.ADM_DEVICE_DEFINITION,
                    fifoDevCtx.getDeviceDefId(),
                    TableNameConstants.WKF_DEVICE_DISPENSE,
                    devDispenseIds,
                    devQtys,
                    devLotNumbers,
                    fifoDevCtx.getUnitCode(),
                    null,
                    signChargeReadCache);
                chargeItemDomainService.planDraftChargeItemsAfterAdviceSignedByDispenseAnchors(
                    request.getEncounterId(), TableNameConstants.WKF_DEVICE_DISPENSE, devDispenseIds);
            } else {
                throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "不支持的产品定义表名: " + t.getProductTableName());
            }
        }
        SignDoctorStationAdviceBatchResponse resp = new SignDoctorStationAdviceBatchResponse();
        resp.setSuccess(Boolean.TRUE);
        resp.setPrescriptionNoByMedicationRequestId(rxMap);
        resp.setMessage(DoctorStationAdviceConstants.RESPONSE_MESSAGE_OK);
        return resp;
    }

    /**
     * 签退医嘱批次。
     *
     * <p>签退成功后，将各目标医嘱锚点下仍为 PLANNED 且未结算的收费明细回退为 DRAFT，与「医嘱未对外生效」语义一致，
     * 避免收费端继续对已签退医嘱发起预结算。</p>
     *
     * @param request 就诊、患者、签退目标
     * @return 成功应答
     * @throws BusinessException 门控失败、产品表名不支持，或域签退/费用状态回退失败
     */

    public WithdrawDoctorStationAdviceBatchResponse withdrawDoctorStationAdviceBatch(WithdrawDoctorStationAdviceBatchRequest request) {
        OutpatientEncounterContextQueryModel snapshot = EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        // BR-DOR-012：签退不产生正向收费项，过期不经收费开立 Gate
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "未获取到当前操作人");
        // Pre（BR-ORD-025）：同批勾选皮试药时 companion 将联动签退，显式诊疗目标去重避免二次签退
        List<Long> medicationRequestIds = new ArrayList<>();
        for (DoctorStationAdviceResourceKeyDto t : request.getTargets()) {
            if (t == null || t.getRequestId() == null) {
                continue;
            }
            String pt = ProductTableNameHelper.normalize(t.getProductTableName());
            if (ProductTableNameHelper.isMedication(pt)) {
                medicationRequestIds.add(t.getRequestId());
            }
        }
        Set<Long> autoWithdrawCompanionIds =
            doctorStationSkinTestSyncOrchestrator.collectCompanionSkinTestServiceRequestIds(medicationRequestIds);
        // 命令：按目标类型签退（与签发不对称处以保持域服务既有命令为准）
        for (DoctorStationAdviceResourceKeyDto t : request.getTargets()) {
            String pt = ProductTableNameHelper.normalize(t.getProductTableName());
            if (ProductTableNameHelper.isMedication(pt)) {
                List<Long> medDispenseIds = medicationDispenseQueryService.listMedicationDispenseIdsByMedicationRequest(t.getRequestId());
                chargeItemDomainService.rollbackPlannedChargeItemsAfterAdviceSignedOffByDispenseAnchors(
                    request.getEncounterId(), TableNameConstants.MED_MEDICATION_DISPENSE, medDispenseIds);
                chargeItemDomainService.rollbackPlannedChargeItemsAfterAdviceSignedOff(
                    request.getEncounterId(), TableNameConstants.MED_MEDICATION_REQUEST, t.getRequestId());
                medicationRequestDomainService.signOffMedicationOrder(
                    doctorStationAdviceMapper.toSignOffMedicationOrderCommand(t.getRequestId(), operatorId));
                chargeItemDomainService.voidUnbilledDraftChargeItemsByDispenseAnchors(
                    request.getEncounterId(), TableNameConstants.MED_MEDICATION_DISPENSE, medDispenseIds);
                chargeItemDomainService.voidUnbilledDraftChargeItemsByServiceAnchors(
                    request.getEncounterId(), TableNameConstants.MED_MEDICATION_REQUEST, List.of(t.getRequestId()));
                ReleaseDispenseReserveCommand releaseMed = new ReleaseDispenseReserveCommand();
                releaseMed.setMedReqId(t.getRequestId());
                releaseMed.setOperatorId(operatorId);
                medicationDispenseDomainService.releaseDispenseReserve(releaseMed);
                // Cmd（BR-ORD-025）：签退皮试药时对称处理 companion 皮试检查 SR。
                doctorStationSkinTestSyncOrchestrator.withdrawLinkedSkinTestServiceRequestIfPresent(
                    ChargePolicy.OUTPATIENT, request.getEncounterId(), t.getRequestId(), operatorId);
            } else if (ProductTableNameHelper.isActivity(pt)) {
                // 已由皮试药联动签退的 companion：本批跳过显式签退
                if (autoWithdrawCompanionIds.contains(t.getRequestId())) {
                    continue;
                }
                serviceRequestDomainService.withdrawSignedServiceRequest(
                    doctorStationAdviceMapper.toWithdrawServiceRequestCommand(t.getRequestId(), operatorId));
                // AS-PACS-INT-001 INT-02：检查工单随签退作废
                pacsOrderIngressPort.withdrawSignedImagingServiceRequest(t.getRequestId(), operatorId);
                // 诊疗签退：检查申请对应的可计费行收回为草稿。
                chargeItemDomainService.rollbackPlannedChargeItemsAfterAdviceSignedOff(
                    request.getEncounterId(), TableNameConstants.WKF_SERVICE_REQUEST, t.getRequestId());
            } else if (ProductTableNameHelper.isDevice(pt)) {
                List<Long> devDispenseIds = deviceDispenseQueryService.listDeviceDispenseIdsByDeviceRequest(t.getRequestId());
                chargeItemDomainService.rollbackPlannedChargeItemsAfterAdviceSignedOffByDispenseAnchors(
                    request.getEncounterId(), TableNameConstants.WKF_DEVICE_DISPENSE, devDispenseIds);
                chargeItemDomainService.rollbackPlannedChargeItemsAfterAdviceSignedOff(
                    request.getEncounterId(), TableNameConstants.WKF_DEVICE_REQUEST, t.getRequestId());
                deviceRequestDomainService.signOffDeviceOrder(
                    doctorStationAdviceMapper.toSignOffDeviceOrderCommand(t.getRequestId(), operatorId));
                chargeItemDomainService.voidUnbilledDraftChargeItemsByDispenseAnchors(
                    request.getEncounterId(), TableNameConstants.WKF_DEVICE_DISPENSE, devDispenseIds);
                chargeItemDomainService.voidUnbilledDraftChargeItemsByServiceAnchors(
                    request.getEncounterId(), TableNameConstants.WKF_DEVICE_REQUEST, List.of(t.getRequestId()));
                // Cmd：按 WD① 解析出的发放主键释放库存预占（与药品 signOff 后始终 release 对称；优先逗号 id 列表，避免单键误解析）。
                ReleaseDeviceDispenseReserveCommand releaseDev = new ReleaseDeviceDispenseReserveCommand();
                releaseDev.setIdListOrRequestKey(buildDeviceDispenseReleaseFlexibleKey(devDispenseIds, t.getRequestId()));
                releaseDev.setOperatorId(operatorId);
                deviceDispenseDomainService.releaseDeviceDispenseReserve(releaseDev);
            } else {
                throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "不支持的产品定义表名: " + t.getProductTableName());
            }
        }
        // 签退回滚 PLANNED 费用后作废仍挂载非 PLANNED 项的预结算草稿（GAP-STALE-001）。
        this.outpatientPaymentDraftLifecycleOrchestrator.cancelDraftsWithNonPlannedBoundCharges(request.getEncounterId());
        WithdrawDoctorStationAdviceBatchResponse resp = new WithdrawDoctorStationAdviceBatchResponse();
        resp.setSuccess(Boolean.TRUE);
        resp.setMessage(DoctorStationAdviceConstants.RESPONSE_MESSAGE_OK);
        return resp;
    }

    /**
     * 更新药品医嘱组号（清空与成组两段命令）。
     *
     * @param request 就诊、患者、清空列表与成组指令
     * @return 成功应答
     * @throws BusinessException 门控失败
     */

    public UpdateDoctorStationMedicationAdviceGroupsResponse updateDoctorStationMedicationAdviceGroups(UpdateDoctorStationMedicationAdviceGroupsRequest request) {
        OutpatientEncounterContextQueryModel snapshot = EncounterContextReader.mustGetOutpatientContextByEncounterId(request.getEncounterId());
        doctorStationAdviceMapper.validatePatientEncounter(request.getPatientId(), snapshot.getPatientId());
        // BR-DOR-012：并组/拆组不产生正向收费项，过期不经收费开立 Gate
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "未获取到当前操作人");
        // 命令：先清空组号再按请求成组（两段独立域调用）
        if (request.getClearGroupIds() != null && !request.getClearGroupIds().isEmpty()) {
            medicationRequestDomainService.adjustMedicationOrderGroup(
                doctorStationAdviceMapper.toAdjustMedicationGroupCommand(request.getClearGroupIds(), null, operatorId));
        }
        if (request.getAssignGroup() != null && request.getAssignGroup().getMedicationRequestIds() != null) {
            medicationRequestDomainService.adjustMedicationOrderGroup(
                doctorStationAdviceMapper.toAdjustMedicationGroupCommand(
                    request.getAssignGroup().getMedicationRequestIds(), request.getAssignGroup().getGroupId(), operatorId));
        }
        UpdateDoctorStationMedicationAdviceGroupsResponse resp = new UpdateDoctorStationMedicationAdviceGroupsResponse();
        resp.setSuccess(Boolean.TRUE);
        resp.setMessage(DoctorStationAdviceConstants.RESPONSE_MESSAGE_OK);
        return resp;
    }

    /**
     * IF-DOR-18：加载启用态身体部位树形下拉（申请单检查行明细）。
     *
     * @return 仅含 ACTIVE 节点的 OptionDto 树
     */
    private List<OptionDto> loadBodyStructureOptions() {
        // Pre：读侧树模型按 busNo 已排序，再过滤为启用态供新申请引用
        return BodyStructureOptionAssembler.toActiveOptionTree(bodyStructureQueryService.getBodyStructureTree());
    }

    /**
     * IF-DOR-18：加载启用态样本定义下拉（含拼音/五笔，供申请单样本 filterable）。
     *
     * @return 排序后的样本 OptionDto 列表（上限 500）
     */
    private List<OptionDto> loadSpecimenDefinitionOptions() {
        // Pre：无关键字取启用样本上限 500，透出 pyStr/wbStr 供前端模糊
        SearchSpecimenDefinitionQuery query = new SearchSpecimenDefinitionQuery();
        query.setLimit(500);
        List<SpecimenDefinitionSearchItemQueryModel> rows = specimenDefinitionQueryService.searchByKeyWord(query);
        return OptionDtoAssembler.sortBySortAsc(
            OptionDtoAssembler.toSearchableOptionsWithSortFallback(
                rows,
                SpecimenDefinitionSearchItemQueryModel::getId,
                SpecimenDefinitionSearchItemQueryModel::getName,
                SpecimenDefinitionSearchItemQueryModel::getId,
                SpecimenDefinitionSearchItemQueryModel::getPyStr,
                SpecimenDefinitionSearchItemQueryModel::getWbStr,
                0L));
    }

    /**
     * 装配耗材签退释放预占用的灵活定位键：优先逗号分隔发放主键（IF-DOR-16 WD⑦），否则回落 deviceReqId。
     *
     * @param dispenseIds  本请求下关联发放主键（WD① 查询结果）
     * @param deviceReqId  耗材请求主键，无发放事实时作请求维度键
     * @return 传入 {@link ReleaseDeviceDispenseReserveCommand#setIdListOrRequestKey} 的定位串
     */
    private static String buildDeviceDispenseReleaseFlexibleKey(List<Long> dispenseIds, Long deviceReqId) {
        if (dispenseIds != null && !dispenseIds.isEmpty()) {
            StringBuilder builder = new StringBuilder();
            boolean first = true;
            for (Long dispenseId : dispenseIds) {
                if (dispenseId == null) {
                    continue;
                }
                if (!first) {
                    builder.append(",");
                }
                builder.append(dispenseId);
                first = false;
            }
            if (!builder.isEmpty()) {
                return builder.toString();
            }
        }
        if (deviceReqId != null) {
            return String.valueOf(deviceReqId);
        }
        return "";
    }

    /**
     * 按药品申请主键批量装载列表模型，供签发循环中药门禁复用（与逐条 getListModelById 同口径）。
     *
     * @param medicationRequestIds 药品申请主键集合
     * @return 申请主键 → 列表模型；未命中不进 Map
     */
    private Map<Long, MedicationRequestListQueryModel> mapMedicationListModelsByIds(
        Collection<Long> medicationRequestIds
    ) {
        Map<Long, MedicationRequestListQueryModel> byId = new HashMap<>();
        if (medicationRequestIds == null || medicationRequestIds.isEmpty()) {
            return byId;
        }
        List<MedicationRequestListQueryModel> rows =
            this.medicationRequestQueryService.listMedicationRequestListModelsByIds(medicationRequestIds);
        for (MedicationRequestListQueryModel row : rows) {
            if (row == null || row.getId() == null) {
                continue;
            }
            byId.put(row.getId(), row);
        }
        return byId;
    }

    /**
     * IF-DOR-15：签发诊疗后外发 LIS（Extension）/ 检查接单（直调 PacsWorkItem Domain）。
     */
    private void dispatchLabOrImagingAdvice(
        Long encounterId,
        Long patientId,
        Long requestId,
        Long organizationId,
        Long operatorId) {
        List<ServiceRequestDetailSummaryDto> summaries = loadAdviceApplyDetailSummaries(requestId);
        LisAdviceApplyExtensionIn lisCmd = new LisAdviceApplyExtensionIn();
        lisCmd.setEncounterId(encounterId);
        lisCmd.setPatientId(patientId);
        lisCmd.setRequestId(requestId);
        lisCmd.setDetails(toLisAdviceApplyDetailLines(summaries));
        lisAdviceApplyExtension.submitIfLab(lisCmd);

        // AS-PACS-INT-001：经 Port 建工单（不经 PacsAdviceApplyExtension）
        pacsOrderIngressPort.acceptSignedImagingServiceRequest(
            encounterId, patientId, requestId, organizationId, operatorId);
    }

    /**
     * 按诊疗请求 id 加载明细摘要（LIS 外发扩展读侧）。
     *
     * @param requestId 诊疗请求主键
     * @return 明细摘要 DTO 列表
     */
    private List<ServiceRequestDetailSummaryDto> loadAdviceApplyDetailSummaries(Long requestId) {
        Map<Long, List<ServiceRequestDetailListModel>> detailMap =
            serviceRequestDetailListAssembler.mapDetailListModelsByServiceRequestIds(List.of(requestId));
        return serviceApplyFormAssembler.toDetailSummaryDtos(
            ServiceApplyFormOrchestrator.toDetailSummaryModels(detailMap.get(requestId)));
    }

    /**
     * 明细摘要 → LIS 外发明细行（targetTable/targetId/展示名/remark）。
     *
     * @param summaries 诊疗明细摘要
     * @return LIS 扩展明细；空入参返回空列表
     */
    private List<LisAdviceApplyDetailLine> toLisAdviceApplyDetailLines(List<ServiceRequestDetailSummaryDto> summaries) {
        if (summaries == null || summaries.isEmpty()) {
            return List.of();
        }
        List<LisAdviceApplyDetailLine> lines = new ArrayList<>();
        for (ServiceRequestDetailSummaryDto summary : summaries) {
            if (summary == null) {
                continue;
            }
            LisAdviceApplyDetailLine line = new LisAdviceApplyDetailLine();
            line.setTargetTable(summary.getTargetTable());
            line.setTargetId(summary.getTargetId());
            line.setTargetDisplayName(summary.getTargetDisplayName());
            line.setRemark(summary.getRemark());
            lines.add(line);
        }
        return lines;
    }

    /**
     * 将门诊皮试药草稿载荷映射为 orchestration 中性 Spec（边界转换，禁止 orchestration 依赖 application DTO）。
     *
     * @param payload 门诊皮试药草稿行载荷
     * @return 皮试同步 Spec；payload 为空时返回 null
     */
    private SkinTestMedicationDraftSpec toSkinTestSpec(SaveMedicationAdviceDraftLinePayload payload) {
        if (payload == null) {
            return null;
        }
        return new SkinTestMedicationDraftSpec()
            .setSkinTestFlag(payload.getSkinTestFlag())
            .setContractId(payload.getContractId())
            .setEncounterDiagnosisIds(payload.getEncounterDiagnosisIds());
    }

    /**
     * 将签发目标 DTO 列表映射为 orchestration 中性 Spec 列表。
     *
     * @param targets 签发目标 DTO 列表
     * @return Spec 列表；入参为空时返回空列表
     */
    private List<AdviceSignTargetSpec> toSignTargetSpecs(List<DoctorStationAdviceResourceKeyDto> targets) {
        if (targets == null) {
            return List.of();
        }
        List<AdviceSignTargetSpec> specs = new ArrayList<>();
        for (DoctorStationAdviceResourceKeyDto target : targets) {
            if (target == null) {
                continue;
            }
            specs.add(new AdviceSignTargetSpec()
                .setProductTableName(target.getProductTableName())
                .setRequestId(target.getRequestId()));
        }
        return specs;
    }

    /**
     * 将 orchestration 中性签发目标 Spec 列表映射回应用层 DTO 列表。
     *
     * @param specs 签发目标 Spec 列表
     * @return DTO 列表；入参为空时返回空列表
     */
    private List<DoctorStationAdviceResourceKeyDto> fromSignTargetSpecs(List<AdviceSignTargetSpec> specs) {
        if (specs == null) {
            return List.of();
        }
        List<DoctorStationAdviceResourceKeyDto> targets = new ArrayList<>();
        for (AdviceSignTargetSpec spec : specs) {
            if (spec == null) {
                continue;
            }
            DoctorStationAdviceResourceKeyDto target = new DoctorStationAdviceResourceKeyDto();
            target.setProductTableName(spec.getProductTableName());
            target.setRequestId(spec.getRequestId());
            targets.add(target);
        }
        return targets;
    }

    /**
     * 从医嘱草稿行提取费用性质合同主键（药品/诊疗/耗材载荷）。
     *
     * @param line 草稿行
     * @return 合同主键；未选时 null
     */
    private Long extractLineContractId(DoctorStationAdviceDraftLineRequest line) {
        if (line == null) {
            return null;
        }
        if (line.getMedicationPayload() != null && line.getMedicationPayload().getContractId() != null) {
            return line.getMedicationPayload().getContractId();
        }
        if (line.getServicePayload() != null && line.getServicePayload().getContractId() != null) {
            return line.getServicePayload().getContractId();
        }
        // 耗材：行级合同用于挂账账户解析，并落 contract_code（bus_no）供列表回显
        if (line.getDevicePayload() != null && line.getDevicePayload().getContractId() != null) {
            return line.getDevicePayload().getContractId();
        }
        return null;
    }

    /**
     * 整批草稿行的目录产品读模型一次预取（药/诊疗/耗材），键为表名+定义主键复合键。
     *
     * <p>仅取非删除行；载荷缺定义主键的行跳过（由后续校验报错）。</p>
     *
     * @param lines 暂存批次行；可空
     * @return 复合键 → 产品读模型；无可查行时为空 Map
     */
    private Map<String, ProductDefinitionDisplayDto> loadLineProductsByKey(
        List<DoctorStationAdviceDraftLineRequest> lines
    ) {
        // Gate：空批次无需预取
        if (lines == null || lines.isEmpty()) {
            return Map.of();
        }
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        // Pre：遍历暂存行，收集需判定医保等级的目录键（删除行不挂费，跳过）
        for (DoctorStationAdviceDraftLineRequest line : lines) {
            // 空行或删除行不产生正向收费，不参与等级判定
            if (line == null || DoctorStationAdviceConstants.LINE_OP_DELETE.equals(
                trimToEmpty(line.getLineOp()).toUpperCase(java.util.Locale.ROOT))) {
                continue;
            }
            String table = this.resolveLineCatalogTable(line);
            Long definitionId = this.resolveLineCatalogDefinitionId(line);
            // 载荷缺失无法定位目录，交由后续原校验链报错
            if (table == null || definitionId == null) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(table);
            lookup.setProductDefinitionId(definitionId);
            lookups.add(lookup);
        }
        // Gate：无可查目录行则不读库
        if (lookups.isEmpty()) {
            return Map.of();
        }
        return productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
    }

    /**
     * 目录医保等级=自费时，把草稿行载荷的费用性质合同强制改写为自费合同（不得改选医保）。
     *
     * <p>后续按 {@link #extractLineContractId} 解析挂账账户，自费合同挂个人现金户，
     * 门诊医保预结算拆组时该行归自费组、不进 2204/2206。</p>
     *
     * @param line             草稿行（就地改写载荷 contractId）
     * @param lineProductByKey 目录产品预取结果
     */
    private void applySelfPayCatalogContract(
        DoctorStationAdviceDraftLineRequest line,
        Map<String, ProductDefinitionDisplayDto> lineProductByKey
    ) {
        String table = this.resolveLineCatalogTable(line);
        Long definitionId = this.resolveLineCatalogDefinitionId(line);
        // Gate：缺表名或定义主键无法判定等级，交由原校验链处理
        if (table == null || definitionId == null) {
            return;
        }
        ProductDefinitionDisplayDto product =
            lineProductByKey.get(ProductDefinitionKeyUtil.buildCompositeKey(table, definitionId));
        // Gate：非自费等级保持医生所选费用性质
        if (!selfPayCatalogChargePolicy.isSelfPayLevel(product)) {
            return;
        }
        Long selfPayContractId = selfPayCatalogChargePolicy.enforceContractId(product, this.extractLineContractId(line));
        // Cmd：回写到当前行实际携带的载荷，保证落库 contract_id / contract_code 与挂账一致
        // 药品行：落药品申请 contract_id，签发挂费按它解析个人现金户
        if (line.getMedicationPayload() != null) {
            line.getMedicationPayload().setContractId(selfPayContractId);
        }
        // 诊疗行：落服务申请 contract_id
        if (line.getServicePayload() != null) {
            line.getServicePayload().setContractId(selfPayContractId);
        }
        // 耗材行：后续经 applyDeviceContractCode 落 contract_code
        if (line.getDevicePayload() != null) {
            line.getDevicePayload().setContractId(selfPayContractId);
        }
    }

    /**
     * 解析草稿行对应的三大目录表名。
     *
     * @param line 草稿行
     * @return 目录定义表名；载荷缺失或资源类型不支持时 null
     */
    private String resolveLineCatalogTable(DoctorStationAdviceDraftLineRequest line) {
        // Gate：空行无法定位目录
        if (line == null) {
            return null;
        }
        String pt = ProductTableNameHelper.normalize(line.getProductTableName());
        // 药品行落药品定义表
        if (ProductTableNameHelper.isMedication(pt) && line.getMedicationPayload() != null) {
            return TableNameConstants.MED_MEDICATION_DEFINITION;
        }
        // 耗材行落器材定义表
        if (ProductTableNameHelper.isDevice(pt) && line.getDevicePayload() != null) {
            return TableNameConstants.ADM_DEVICE_DEFINITION;
        }
        // 诊疗行落诊疗活动定义表
        if (ProductTableNameHelper.isActivity(pt) && line.getServicePayload() != null) {
            return TableNameConstants.WKF_ACTIVITY_DEFINITION;
        }
        return null;
    }

    /**
     * 解析草稿行对应的目录定义主键。
     *
     * @param line 草稿行
     * @return 目录定义主键；载荷缺失或资源类型不支持时 null
     */
    private Long resolveLineCatalogDefinitionId(DoctorStationAdviceDraftLineRequest line) {
        // Gate：空行无法定位目录
        if (line == null) {
            return null;
        }
        String pt = ProductTableNameHelper.normalize(line.getProductTableName());
        // 药品行取药品定义主键
        if (ProductTableNameHelper.isMedication(pt) && line.getMedicationPayload() != null) {
            return line.getMedicationPayload().getMedicationDefinitionId();
        }
        // 耗材行取器材定义主键
        if (ProductTableNameHelper.isDevice(pt) && line.getDevicePayload() != null) {
            return line.getDevicePayload().getDeviceDefinitionId();
        }
        // 诊疗行取活动定义主键
        if (ProductTableNameHelper.isActivity(pt) && line.getServicePayload() != null) {
            return line.getServicePayload().getActivityDefinitionId();
        }
        return null;
    }

    /**
     * 将费用性质合同主键解析为 bus_no，写入耗材草稿命令的 {@code contractCode}。
     *
     * @param item       创建或修改耗材草稿项（可空则忽略）
     * @param contractId 合同主键；空则不写
     */
    private void applyDeviceContractCode(
        CreateDeviceOrderDraftCommand.CreateDeviceOrderDraftItemCommand item,
        Long contractId
    ) {
        if (item == null || contractId == null) {
            return;
        }
        ContractDetailQueryModel contract = contractQueryService.findContractById(contractId);
        if (contract == null || StringUtils.isEmpty(contract.getBusNo())) {
            return;
        }
        item.setContractCode(contract.getBusNo().trim());
    }

    /**
     * 将费用性质合同主键解析为 bus_no，写入耗材修改草稿命令的 {@code contractCode}。
     *
     * @param item       修改耗材草稿项（可空则忽略）
     * @param contractId 合同主键；空则不写
     */
    private void applyDeviceContractCode(
        ChangeDeviceOrderDraftCommand.ChangeDeviceOrderDraftItemCommand item,
        Long contractId
    ) {
        if (item == null || contractId == null) {
            return;
        }
        ContractDetailQueryModel contract = contractQueryService.findContractById(contractId);
        if (contract == null || StringUtils.isEmpty(contract.getBusNo())) {
            return;
        }
        item.setContractCode(contract.getBusNo().trim());
    }

    /**
     * 耗材签发前读取未计费草稿费用的挂账账户，保留暂存时费用性质选择。
     *
     * @param encounterId           就诊主键
     * @param deviceRequestId       耗材申请主键
     * @param defaultChargeAccountId 无草稿费用时的回落账户
     * @return 挂账账户主键
     */
    private Long resolveDeviceDraftChargeAccountId(
        Long encounterId,
        Long deviceRequestId,
        Long defaultChargeAccountId
    ) {
        if (encounterId == null || deviceRequestId == null) {
            return defaultChargeAccountId;
        }
        List<ChargeItem> draftCharges = chargeItemQueryService.listByEncounterAndServiceAnchors(
            encounterId, TableNameConstants.WKF_DEVICE_REQUEST, List.of(deviceRequestId));
        for (ChargeItem chargeItem : draftCharges) {
            if (chargeItem == null || chargeItem.getAccountId() == null) {
                continue;
            }
            String status = chargeItem.getStatusEnum();
            if (ChargeItemStatus.DRAFT.getCode().equals(status)
                || ChargeItemStatus.PLANNED.getCode().equals(status)) {
                return chargeItem.getAccountId();
            }
        }
        return defaultChargeAccountId;
    }

    /**
     * 申请单行缺费用性质时回填就诊默认合同（医保优先）。
     *
     * @param lines             申请单行；可空
     * @param defaultContractId 就诊默认合同主键；空则不改写
     */
    private void fillMissingServiceApplyLineContractIds(
        List<ServiceApplyFormLineRequest> lines,
        Long defaultContractId
    ) {
        // 无行或无默认合同时不改写，避免空就诊账户误写 contract_id
        if (lines == null || lines.isEmpty() || defaultContractId == null) {
            return;
        }
        for (ServiceApplyFormLineRequest line : lines) {
            // 跳过空行占位，防止 NPE
            if (line == null) {
                continue;
            }
            // 行未传费别时落就诊默认合同，保证 SR.contract_id 与列表费用性质可回显
            if (line.getContractId() == null) {
                line.setContractId(defaultContractId);
            }
        }
    }

    /**
     * 按行合同解析挂账账户：有合同则匹配账户 contract_no；无合同双账户默认医保户。
     *
     * <p>已选自费合同时 {@code preferInsurance=false}，避免 contract_no 未精确命中时误挂医保户。</p>
     *
     * @param encounterId 就诊主键
     * @param contractId  行级合同主键；可空
     * @return 挂账账户主键
     */
    private Long resolveAdviceChargeAccountId(Long encounterId, Long contractId) {
        String contractBusNo = null;
        // 无行合同时双账户默认医保；有合同则按是否并行医保性质决定回落优先
        boolean preferInsurance = true;
        if (contractId != null) {
            ContractDetailQueryModel contract = contractQueryService.findContractById(contractId);
            if (contract != null) {
                if (contract.getBusNo() != null) {
                    contractBusNo = contract.getBusNo().trim();
                }
                preferInsurance = encounterChargeAccountOpener.needsParallelMedicalInsuranceAccount(
                    contract.getYbFlag(), contract.getCategoryEnum());
            }
        }
        return encounterChargeAccountOpener.resolveChargeAccountId(encounterId, contractBusNo, preferInsurance);
    }

}

