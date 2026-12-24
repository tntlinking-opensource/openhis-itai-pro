/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.summarydispense.service;

import com.zxplat.domain.share.product.MedicationProductUnitConversionSource;
import com.zxplat.application.shared.validator.CurrentManagedLocationIdsResolver;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.application.inpatient.pharmacy.summarydispense.assembler.InpatientPharmacySummaryDispenseAssembler;
import com.zxplat.application.inpatient.pharmacy.summarydispense.dto.InpatientPharmacySummaryDispenseItemDto;
import com.zxplat.application.inpatient.pharmacy.summarydispense.dto.InpatientPharmacySummarySlipHeaderDto;
import com.zxplat.application.inpatient.pharmacy.summarydispense.dto.InpatientPharmacySummarySlipLineDto;
import com.zxplat.application.inpatient.pharmacy.summarydispense.dto.SummaryDispenseTraceLineSubmitDto;
import com.zxplat.application.inpatient.pharmacy.summarydispense.dto.SummaryPatientTraceLineSubmitDto;
import com.zxplat.application.inpatient.pharmacy.summarydispense.mapper.InpatientPharmacySummaryDispenseMapper;
import com.zxplat.application.inpatient.pharmacy.summarydispense.request.DispenseSummaryMedicationsRequest;
import com.zxplat.application.inpatient.pharmacy.summarydispense.request.GetMedicationSummaryDispenseDetailRequest;
import com.zxplat.application.inpatient.pharmacy.summarydispense.request.PagePendingMedicationSummarySlipsRequest;
import com.zxplat.application.inpatient.pharmacy.summarydispense.request.RejectSummaryDispenseRequest;
import com.zxplat.application.inpatient.pharmacy.summarydispense.request.SupplementSummaryDispenseTracesRequest;
import com.zxplat.application.inpatient.pharmacy.summarydispense.response.DispenseSummaryMedicationsResponse;
import com.zxplat.application.inpatient.pharmacy.summarydispense.response.GetMedicationSummaryDispenseDetailResponse;
import com.zxplat.application.inpatient.pharmacy.summarydispense.response.PagePendingMedicationSummarySlipsResponse;
import com.zxplat.application.inpatient.pharmacy.summarydispense.response.RejectSummaryDispenseResponse;
import com.zxplat.application.inpatient.pharmacy.summarydispense.response.SupplementSummaryDispenseTracesResponse;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.application.inpatient.pharmacy.dispense.support.InpatientMedicationDispenseChargePricingLoader;
import com.zxplat.application.inpatient.pharmacy.summarydispense.support.MedicationSummaryApplicantDepartmentResolver;
import com.zxplat.application.inpatient.pharmacy.summarydispense.support.MedicationSummarySlipLoader;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.administration.product.support.ProductDefinitionDisplaySupport;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.custom.tracenumber.queries.model.TraceNumberIdentityQueryModel;
import com.zxplat.domain.custom.tracenumber.service.TraceNumberQueryService;
import com.zxplat.application.shared.tracenumber.InpatientSummaryTraceAutoAssignSupport;
import com.zxplat.application.shared.tracenumber.TraceNumberDispenseTraceOrchestrator;
import com.zxplat.application.shared.tracenumber.TraceScanCountSupport;
import com.zxplat.application.shared.tracenumber.DispenseTraceUnitSnapshotEnricher;
import com.zxplat.domain.medication.medicationdispense.command.AssignTraceNoToCompletedDispenseCommand;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.queries.model.MedicationDispenseSummaryItemQueryModel;
import com.zxplat.domain.medication.medicationdispense.queries.model.SummaryDispenseGateQueryModel;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseDomainService;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientPharmacySummaryDispenseConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import com.zxplat.domain.share.enums.SupplyStatus;
import com.zxplat.domain.share.enums.SupplyType;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.workflow.inventoryitem.command.AllocateAndDecreaseCommand;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemDomainService;
import com.zxplat.domain.workflow.inventoryitem.valueobject.BatchAllocationResult;
import com.zxplat.application.shared.pharmacy.MedicationDispenseInventoryAvailabilityGate;
import com.zxplat.application.shared.pharmacy.MedicationDispenseLotReconcileSupport;
import com.zxplat.domain.workflow.inventoryitem.support.MedicationProductQuantityToSplitUnitConverter;
import com.zxplat.domain.workflow.supplydelivery.queries.SupplyDeliveryRequestIdListQuery;
import com.zxplat.domain.workflow.supplydelivery.queries.model.SupplyDeliveryByRequestModel;
import com.zxplat.domain.workflow.supplydelivery.service.SupplyDeliveryDomainService;
import com.zxplat.domain.workflow.supplydelivery.service.SupplyDeliveryQueryService;
import com.zxplat.domain.workflow.supplyrequest.queries.SupplyByBusNoQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.SupplyRequestDocumentListQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.model.MedicationSummarySlipLineQueryModel;
import com.zxplat.domain.workflow.supplyrequest.queries.model.MedicationSummarySlipQueryModel;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestModel;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestDomainService;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.domain.infrastructure.integration.msfx.MsfxTraceUploadExtension;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 住院药房汇总发药应用服务（AS-IP-PHA-002，IF-IPS-01～04、IF-IPS-07）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li><b>IF-IPS-01</b>：Tab 仅 {@code summaryDispenseCompletedOnly}；发放表门控（{@code SUMMARIZED}/{@code COMPLETED}）收窄 {@code busNoIn}，已发药不以 Supply {@code AGREE} 为准</li>
 *   <li><b>IF-IPS-02</b>：合并 Supply 行 + 底层发放行明细（含批号）</li>
   *   <li><b>IF-IPS-03</b>：批量核发（扣库 → complete → Delivery → AGREE → 追溯）。供应行扫码在出库后立刻归因到患者发放行；摆药已扫的行不覆盖。<b>不</b>触发医保 3505</li>
 *   <li><b>IF-IPS-04</b>：批量驳回（reject → 释放发放行）</li>
 *   <li><b>IF-IPS-07</b>：已发药汇总补扫追溯码（空 {@code SupplyDelivery.trace_no}→有；写 OUT；已扫跳过）</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar} →
 * {@code POST /api/app/inpatientPharmacySummaryDispense/{methodName}}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InpatientPharmacySummaryDispenseAppService {

    /** 写路径操作人门控（B.6.1）。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;
    /** 可操作药房 location 收窄（BR-IPS-001）。 */
    private final CurrentManagedLocationIdsResolver managedLocationIdsResolver;
    /** 分页窗口 Gate（IF-IPS-01 pageNo/pageSize 必填）。 */
    private final PageWindowGate pageWindowGate;
    /** Supply 读侧（单头/明细、busNo 强加载）。 */
    private final SupplyRequestQueryService supplyRequestQueryService;
    /** Supply 写侧（agree/reject）。 */
    private final SupplyRequestDomainService supplyRequestDomainService;
    /** 发放读侧（汇总单号维度明细、写前强加载）。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    /** 发放写侧（complete/cancel summary）。 */
    private final MedicationDispenseDomainService medicationDispenseDomainService;
    /** Delivery 读侧（核发后查 deliveryId）。 */
    private final SupplyDeliveryQueryService supplyDeliveryQueryService;
    /** Delivery 写侧（create/update completed）。 */
    private final SupplyDeliveryDomainService supplyDeliveryDomainService;
    /** 发药库存门禁（物理−预占；读侧在 Gate 内）。 */
    private final MedicationDispenseInventoryAvailabilityGate medicationDispenseInventoryAvailabilityGate;
    /** 核发前批号同批净可用对账（GAP-EXE-011；汇总后他单扣库仍可能粘住旧批）。 */
    private final MedicationDispenseLotReconcileSupport medicationDispenseLotReconcileSupport;
    /** 库存写侧（同批/跨批 FEFO 分配扣减）。 */
    private final InventoryItemDomainService inventoryItemDomainService;
    /** 追溯读侧（出库冲突校验）。 */
    private final TraceNumberQueryService traceNumberQueryService;
    /** 追溯写侧（核发后出库记录）。 */
    private final TraceNumberDispenseTraceOrchestrator traceNumberDispenseTraceOrchestrator;
    /** 供应行扫码后，把汇总 OUT 归因到还没有码的患者发放行。 */
    private final InpatientSummaryTraceAutoAssignSupport inpatientSummaryTraceAutoAssignSupport;
    /** 码上放心 321：汇总核发流水 bus_no=汇总单号。 */
    private final MsfxTraceUploadExtension msfxTraceUploadExtension;
    /** 发药行主档贴码快照回填（与患者发药同口径）。 */
    private final DispenseTraceUnitSnapshotEnricher dispenseTraceUnitSnapshotEnricher;
    /** 药品目录批量读侧。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    /** 医务人员查询（调配药师校验）。 */
    private final PractitionerQueryService practitionerQueryService;
    /** 科室名称（申领人登录科室）。 */
    private final OrganizationQueryService organizationQueryService;
    /** 库位名称展示。 */
    private final LocationQueryService locationQueryService;
    /** 患者姓名批量展示。 */
    private final PatientQueryService patientQueryService;
    /** 住院就诊上下文（床号展示）。 */
    private final EncounterContextReader encounterContextReader;
    /** 发放 ↔ 待结算账单只读协作（B.6.1.3）。 */
    private final InpatientMedicationDispenseChargePricingLoader inpatientMedicationDispenseChargePricingLoader;
    /** 汇总单头 SupplyRequest + SupplyDelivery 读编排（B.6.1.3）。 */
    private final MedicationSummarySlipLoader medicationSummarySlipLoader;
    /** 申领科室：病区主挂靠科室名（打印/详情同源）。 */
    private final MedicationSummaryApplicantDepartmentResolver medicationSummaryApplicantDepartmentResolver;
    /** Request/Query/Command/Response 映射。 */
    private final InpatientPharmacySummaryDispenseMapper inpatientPharmacySummaryDispenseMapper;
    /** 详情合并行/发放行装配。 */
    private final InpatientPharmacySummaryDispenseAssembler inpatientPharmacySummaryDispenseAssembler;

    /**
     * IF-IPS-01：分页查询汇总单头（待核对 / 已发药 Tab）。
     *
     * @param request {@code summaryDispenseCompletedOnly} 切换 Tab；发放表门控收窄单号，不接受客户端 Supply 审批态入参
     * @return 汇总单头分页（含 {@code summaryDispenseCompleted} 门控字段）
     * @throws BusinessException {@code EX-IPS-101} 未登录或无权；{@code EX-IPS-102} 查询失败
     */
    public PagePendingMedicationSummarySlipsResponse pagePendingMedicationSummarySlips(
        PagePendingMedicationSummarySlipsRequest request) {
        try {
            // Gate：分页参数必填
            pageWindowGate.requirePositivePageWindow(
                request,
                InpatientPharmacySummaryDispenseConstants.EX_IPS_102,
                "加载失败，请稍后重试");
            // Gate：解析当前用户可操作药房（与护士站 IF-IP-SUM-02 同族门控）
            List<Long> purposeLocationIds = this.resolvePharmacyPurposeLocationIds(request);
            // 严格模式且无岗位可操作药房：拒绝（非 strict 且 empty 时不拼 purpose 谓词，与护士站汇总 Tab 一致）
            if (purposeLocationIds.isEmpty() && managedLocationIdsResolver.isLocationScopeEnforcementActive()) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_101,
                    "未登录或无权操作该药房");
            }
            // Pre：指定药房须在管辖集合内
            this.assertPurposeLocationInManagedScope(request, purposeLocationIds);
            boolean completedOnly =
                request != null && Boolean.TRUE.equals(request.getSummaryDispenseCompletedOnly());
            // Pre：Tab 对应发放表正向一致态（待发 SUMMARIZED / 已发药 COMPLETED）；忽略 REFUND 对冲行
            DispenseStatus requiredDispenseStatus = DispenseStatus.SUMMARIZED;
            if (completedOnly) {
                requiredDispenseStatus = DispenseStatus.COMPLETED;
            }
            List<String> busNoIn = medicationDispenseQueryService.listSummaryNosWhereAllDispenseRowsHaveStatus(
                requiredDispenseStatus, purposeLocationIds);
            // 发放表无满足门控的单号：直接空页，避免回退查全量 Supply
            if (busNoIn.isEmpty()) {
                return inpatientPharmacySummaryDispenseMapper.toPagePendingMedicationSummarySlipsResponse(
                    Page.empty(), new ArrayList<>());
            }
            // Pre：装配 Query（type 27 + busNoIn；待发服务端写死 Supply APPROVAL）
            SupplyRequestDocumentListQuery listQuery =
                inpatientPharmacySummaryDispenseMapper.toSupplyRequestDocumentListQuery(request, purposeLocationIds);
            listQuery.setBusNoIn(busNoIn);
            // Pre：域分页查询汇总单头
            Page<MedicationSummarySlipQueryModel> page =
                medicationSummarySlipLoader.pageMedicationSummarySlips(listQuery);
            // Asm：单头 DTO + 发放表门控 enrichment
            List<InpatientPharmacySummarySlipHeaderDto> rows =
                inpatientPharmacySummaryDispenseMapper.toSummarySlipHeaderDtos(page);
            this.enrichSummarySlipHeadersWithDispenseGate(rows);
            // Asm：分页响应
            return inpatientPharmacySummaryDispenseMapper.toPagePendingMedicationSummarySlipsResponse(page, rows);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("pagePendingMedicationSummarySlips failed", ex);
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_102,
                "加载失败，请稍后重试");
        }
    }

    /**
     * IF-IPS-02：查询汇总单详情（合并行 + 发放行）。
     *
     * @param request summaryNo
     * @return 单头、合并 Supply 行与底层发放行
     * @throws BusinessException {@code EX-IPS-103} 单号无效或状态不可读；{@code EX-IPS-102} 其他异常
     */
    public GetMedicationSummaryDispenseDetailResponse getMedicationSummaryDispenseDetail(
        GetMedicationSummaryDispenseDetailRequest request) {
        try {
            // Gate：summaryNo 非空
            if (request == null || StringUtils.isEmpty(request.getSummaryNo())) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_103,
                    "汇总单不存在或已失效，请刷新");
            }
            String summaryNo = request.getSummaryNo().trim();
            // Pre：强加载 type 27 Supply 行（中转单据，不用于判定已发药）
            List<SupplyRequestModel> supplyLines = this.loadSummarySupplyLinesOrThrow(summaryNo);
            // Pre：同号发放行明细（已发药真源）
            List<MedicationDispenseSummaryItemQueryModel> dispenseRows =
                medicationDispenseQueryService.listMedicationDispensesBySummaryNo(summaryNo);
            SummaryDispenseGateQueryModel dispenseGate =
                this.resolveSummaryDispenseGate(dispenseRows, summaryNo);
            // Pre：发放行须同号且态统一（SUMMARIZED 待核对 / COMPLETED 已发药）
            this.assertDispenseRowsReadable(
                dispenseRows,
                summaryNo,
                InpatientPharmacySummaryDispenseConstants.EX_IPS_103,
                "汇总单不存在或已失效，请刷新");
            // 待发核对：Supply 须仍为 APPROVAL，拒绝 AGREE+SUMMARIZED 等脏数据可读
            if (dispenseGate.isAllSummarized()) {
                this.assertAllSupplyLinesApproval(
                    supplyLines,
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_103,
                    "汇总单不存在或已失效，请刷新");
            }
            // Pre：合并 Supply 明细行
            List<MedicationSummarySlipLineQueryModel> mergedDomainLines =
                supplyRequestQueryService.listMedicationSummarySlipLinesByBusNo(summaryNo);
            if (mergedDomainLines.isEmpty()) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_103,
                    "汇总单不存在或已失效，请刷新");
            }
            // Pre：跨聚合只读累加单价/总价（BR-IP-SUM-009）
            inpatientMedicationDispenseChargePricingLoader.enrichSummarySlipLineChargePricing(
                summaryNo, mergedDomainLines);
            // Pre：药品目录批量加载
            Map<String, ProductDefinitionDisplayDto> productByKey =
                productDefinitionDisplayTerminologyAssembler.loadAsMap(this.collectProductLookups(mergedDomainLines, dispenseRows));
            // Pre：患者/就诊/库位展示批量索引
            Set<Long> patientIds = new HashSet<>();
            Set<Long> encounterIds = new HashSet<>();
            Set<Long> locationIds = new HashSet<>();
            for (MedicationDispenseSummaryItemQueryModel row : dispenseRows) {
                if (row == null) {
                    continue;
                }
                if (row.getPatientId() != null) {
                    patientIds.add(row.getPatientId());
                }
                if (row.getEncounterId() != null) {
                    encounterIds.add(row.getEncounterId());
                }
                if (row.getLocationId() != null) {
                    locationIds.add(row.getLocationId());
                }
            }
            Map<Long, String> patientNameById = patientQueryService.findPatientNamesByIds(patientIds);
            Map<Long, String> bedDisplayByEncounterId = this.loadBedDisplayByEncounterIds(encounterIds);
            Map<Long, String> locationNameById = locationQueryService.findLocationNamesByIds(locationIds);
            // Pre：单头（与 IF-IPS-01 同构）+ 发放表门控 + 申领科室（申请方登录科室，BR-IP-SUM-020）
            InpatientPharmacySummarySlipHeaderDto header = this.loadSlipHeaderBySummaryNo(summaryNo);
            this.applySummaryDispenseGateToHeader(header, dispenseGate);
            if (header != null) {
                // Pre：优先单据记下的登录科室；历史空值回落病区主挂靠科室
                String loginDeptName = this.resolveApplicantLoginDepartmentName(
                    header.getApplicantId(), header.getConsumingOrganizationId());
                if (StringUtils.isNotEmpty(loginDeptName)) {
                    header.setApplicantDepartmentName(loginDeptName);
                } else {
                    header.setApplicantDepartmentName(
                        medicationSummaryApplicantDepartmentResolver.resolveByEncounterIds(encounterIds));
                }
                header.setRequestingDepartmentName(header.getApplicantDepartmentName());
            }
            boolean summaryDispenseCompleted =
                dispenseGate != null && dispenseGate.isAllCompleted();
            // Asm：合并行 DTO（禁止 lotNumber；追溯码读 SupplyDelivery；按拼音首字母序）
            Map<Long, String> traceBySupplyRequestId =
                this.loadTraceBySupplyRequestIdForDetail(supplyLines, summaryDispenseCompleted);
            String purposeLocationName = null;
            if (header != null) {
                purposeLocationName = header.getPurposeLocationName();
            }
            List<InpatientPharmacySummarySlipLineDto> mergedLines =
                inpatientPharmacySummaryDispenseAssembler.buildMergedLineDtos(
                    mergedDomainLines,
                    productByKey,
                    purposeLocationName,
                    traceBySupplyRequestId);
            // Asm：发放行 DTO（含批号；汇总路径不含追溯码）
            List<InpatientPharmacySummaryDispenseItemDto> dispenseItems =
                inpatientPharmacySummaryDispenseAssembler.buildDispenseItemDtos(
                    dispenseRows, productByKey, patientNameById, bedDisplayByEncounterId, locationNameById);
            // Asm：合并行回填主档贴码快照 + 代表批号（待扫换算与门诊/住院患者发药同口径）
            this.enrichSummaryMergedLinesTraceUnitSnapshot(mergedLines, dispenseItems, header);
            // Asm：详情响应
            GetMedicationSummaryDispenseDetailResponse response =
                inpatientPharmacySummaryDispenseMapper.toGetMedicationSummaryDispenseDetailResponse(
                    summaryNo, header, mergedLines, dispenseItems);
            response.setSummaryDispenseCompleted(summaryDispenseCompleted);
            return response;
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("getMedicationSummaryDispenseDetail failed", ex);
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_102,
                "加载失败，请稍后重试");
        }
    }

    /**
     * IF-IPS-03：批量汇总核发（扣库 + 完成发放 + Delivery + AGREE + 追溯）。
     *
     * @param request 汇总单号、领药人、调配药师与可选追溯码
     * @return 已成功核发单号
     * @throws BusinessException {@code EX-IPS-101}～{@code EX-IPS-205} 见 AS §5
     */
    public DispenseSummaryMedicationsResponse dispenseSummaryMedications(DispenseSummaryMedicationsRequest request) {
        // Gate：批上限与必填参数
        List<String> summaryNos;
        if (request == null) {
            summaryNos = this.distinctSummaryNos(null);
        } else {
            summaryNos = this.distinctSummaryNos(request.getSummaryNos());
        }
        if (summaryNos.isEmpty()) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                "核发失败，请检查汇总单状态");
        }
        if (summaryNos.size() > InpatientPharmacySummaryDispenseConstants.SUMMARY_DISPENSE_BATCH_MAX) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                "核发失败，请检查汇总单状态");
        }
        if (request.getReceiverId() == null) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                "核发失败，请检查汇总单状态");
        }
        if (request.getPreparerPractitionerId() == null) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_204,
                "追溯码冲突或请选择有效调配药师");
        }
        // Gate：操作人
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            InpatientPharmacySummaryDispenseConstants.EX_IPS_101,
            "未登录或无权操作该药房");
        // Gate：发药药师
        Long dispenserPractitionerId = currentPractitionerResolver.requirePractitionerId(
            InpatientPharmacySummaryDispenseConstants.EX_IPS_101,
            "未登录或无权操作该药房");
        // Gate：调配药师存在性
        Practitioner preparer = practitionerQueryService.findById(request.getPreparerPractitionerId());
        if (preparer == null) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_204,
                "追溯码冲突或请选择有效调配药师");
        }
        // Gate：调配药师不得与发药药师同人（BR-IPS-005）
        if (Objects.equals(request.getPreparerPractitionerId(), dispenserPractitionerId)) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_204,
                "追溯码冲突或请选择有效调配药师");
        }
        List<String> succeededSummaryNos = new ArrayList<>();
        try {
            for (String summaryNo : summaryNos) {
                // Pre：强加载 Supply 行并断言 APPROVAL
                List<SupplyRequestModel> supplyLines = this.loadSummarySupplyLinesOrThrow(summaryNo);
                this.assertAllSupplyLinesApproval(
                    supplyLines,
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_201,
                    "汇总单已核发或状态不允许，请刷新");
                // Pre：强加载发放行实体
                List<MedicationDispenseSummaryItemQueryModel> dispenseQueryRows =
                    medicationDispenseQueryService.listMedicationDispensesBySummaryNo(summaryNo);
                this.assertAllDispenseRowsSummarized(
                    dispenseQueryRows,
                    summaryNo,
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_201,
                    "汇总单已核发或状态不允许，请刷新");
                List<Long> dispenseIds = new ArrayList<>();
                for (MedicationDispenseSummaryItemQueryModel row : dispenseQueryRows) {
                    if (row != null && row.getId() != null) {
                        dispenseIds.add(row.getId());
                    }
                }
                List<MedicationDispense> dispenses =
                    medicationDispenseQueryService.listMedicationDispensesByIds(dispenseIds);
                if (dispenses.size() != dispenseIds.size()) {
                    throw new BusinessException(
                        InpatientPharmacySummaryDispenseConstants.EX_IPS_201,
                        "汇总单已核发或状态不允许，请刷新");
                }
                // Pre：供应行码与摆药患者码分路；同药不能两路都出库
                Map<Long, String> traceBySupplyRequestId =
                    this.buildTraceOverrideBySupplyRequestId(request.getTraceLines());
                for (SupplyRequestModel supplyLine : supplyLines) {
                    if (supplyLine == null || supplyLine.getId() == null) {
                        continue;
                    }
                    String traceNoRaw = traceBySupplyRequestId.get(supplyLine.getId());
                    List<String> lineTraceCodes = splitTraceCodes(traceNoRaw);
                    if (lineTraceCodes.isEmpty()) {
                        continue;
                    }
                    // Gate：仅供应行内码不重复；跨行同码允许（BR-TRC-023）
                    traceNumberQueryService.assertNoDuplicateTraceCodes(lineTraceCodes);
                    // Gate：主档存在且剩余≤0 硬拦（住院汇总同门诊/住院发药）
                    traceNumberQueryService.assertMasterCodesNotExhaustedForDispense(lineTraceCodes);
                    if (supplyLine.getPurposeLocationId() == null) {
                        throw new BusinessException(
                            InpatientPharmacySummaryDispenseConstants.EX_IPS_204,
                            "追溯码冲突或请选择有效调配药师");
                    }
                    // BR-TRC-006/020：未建档/品批不匹配不做硬拦；写流水软跳过
                }
                // Pre：药品目录（单位换算）
                Map<String, ProductDefinitionDisplayDto> productByKey =
                    productDefinitionDisplayTerminologyAssembler.loadAsMap(this.collectProductLookupsFromDispenses(dispenses));
                // Gate：供应行绑码硬上限=ceil(操作量)；item_quantity 为拆零，须先换回 unit_code 同阶
                for (SupplyRequestModel supplyLine : supplyLines) {
                    if (supplyLine == null || supplyLine.getId() == null || supplyLine.getItemQuantity() == null) {
                        continue;
                    }
                    List<String> lineTraceCodes = splitTraceCodes(traceBySupplyRequestId.get(supplyLine.getId()));
                    if (lineTraceCodes.isEmpty()) {
                        continue;
                    }
                    String productKey = ProductDefinitionKeyUtil.buildCompositeKey(
                        TableNameConstants.MED_MEDICATION_DEFINITION, supplyLine.getItemId());
                    ProductDefinitionDisplayDto productRow = productByKey.get(productKey);
                    BigDecimal operationQty = this.resolveSupplyOperationQuantityForTraceCap(supplyLine, productRow);
                    int maxCodes = TraceScanCountSupport.resolveOutboundMaxCodeCount(operationQty);
                    if (lineTraceCodes.size() > maxCodes) {
                        throw new BusinessException(
                            InpatientPharmacySummaryDispenseConstants.EX_IPS_204,
                            "追溯码数量超过发药量，请减少扫码");
                    }
                }
                // Pre：汇总后他单可能已扣同批；核发前按同批净可用 FEFO 重绑（GAP-EXE-011 / BR-IPS-015）
                medicationDispenseLotReconcileSupport.reconcileLotNumbersForPendingDispenses(
                    dispenses, operatorId);
                // Pre：逐行库存充足预校验（BR-IPS-006；对账后同批口径）
                for (MedicationDispense dispense : dispenses) {
                    if (dispense == null) {
                        continue;
                    }
                    String productKey = ProductDefinitionKeyUtil.buildCompositeKey(
                        TableNameConstants.MED_MEDICATION_DEFINITION, dispense.getMedicationId());
                    ProductDefinitionDisplayDto productRow = productByKey.get(productKey);
                    if (productRow == null) {
                        throw new BusinessException(
                            InpatientPharmacySummaryDispenseConstants.EX_IPS_203,
                            "库存不足，请联系库管");
                    }
                    BigDecimal requiredQuantity = dispense.getQuantity();
                    if (requiredQuantity == null) {
                        requiredQuantity = dispense.getDispenseQuantity();
                    }
                    medicationDispenseInventoryAvailabilityGate.assertSufficientForMedicationDispenseWithReserve(
                        TableNameConstants.MED_MEDICATION_DEFINITION,
                        dispense.getMedicationId(),
                        dispense.getLocationId(),
                        dispense.getLotNumber(),
                        requiredQuantity,
                        dispense.getUnitCode(),
                        productRow,
                        dispense.getId());
                }
                // Cmd：按 lot+location 合并扣库（仅 MedicationDispense 行；BR-IPS-008 须先于发放终态）
                Map<Long, ProductDefinitionDisplayDto> productByMedicationId = new HashMap<>();
                for (MedicationDispense dispense : dispenses) {
                    if (dispense == null || dispense.getMedicationId() == null) {
                        continue;
                    }
                    String compositeKey = ProductDefinitionKeyUtil.buildCompositeKey(
                        TableNameConstants.MED_MEDICATION_DEFINITION, dispense.getMedicationId());
                    ProductDefinitionDisplayDto productRow = productByKey.get(compositeKey);
                    if (productRow != null) {
                        productByMedicationId.put(dispense.getMedicationId(), productRow);
                    }
                }
                this.applyInventoryDeductionForDispensedLines(dispenses, operatorId, productByMedicationId);
                // Cmd：发放行 SUMMARIZED → COMPLETED，写入配药/发药人与时刻（发放表为核发终态真源，BR-IPS-008）
                medicationDispenseDomainService.completeSummaryDispense(
                    inpatientPharmacySummaryDispenseMapper.toCompleteSummaryDispenseCommand(
                        summaryNo,
                        operatorId,
                        dispenserPractitionerId,
                        request.getPreparerPractitionerId()));
                // Cmd：摆药按患者扫码写入发放行，并按行数量出库（同药不再走供应行整量 OUT）
                java.util.Set<Long> patientTracedMedicationIds = this.persistPatientTraceLinesAndRecordOut(
                    summaryNo,
                    request.getPatientTraceLines(),
                    operatorId,
                    productByMedicationId);
                // Cmd：创建 SupplyDelivery（写 receiverId 与汇总追溯码）
                supplyDeliveryDomainService.createSummarySupplyDelivery(
                    inpatientPharmacySummaryDispenseMapper.toCreateSummarySupplyDeliveryCommand(
                        request.getReceiverId(), operatorId, supplyLines, traceBySupplyRequestId));
                // Pre：查新建 deliveryIds
                List<Long> supplyRequestIds = new ArrayList<>();
                for (SupplyRequestModel line : supplyLines) {
                    if (line != null && line.getId() != null) {
                        supplyRequestIds.add(line.getId());
                    }
                }
                SupplyDeliveryRequestIdListQuery deliveryQuery = new SupplyDeliveryRequestIdListQuery();
                deliveryQuery.setRequestIdList(supplyRequestIds);
                List<SupplyDeliveryByRequestModel> deliveryRows =
                    supplyDeliveryQueryService.selectByRequestIdList(deliveryQuery);
                List<Long> deliveryIds = new ArrayList<>();
                for (SupplyDeliveryByRequestModel deliveryRow : deliveryRows) {
                    if (deliveryRow != null && deliveryRow.getDeliveryId() != null) {
                        deliveryIds.add(deliveryRow.getDeliveryId());
                    }
                }
                LocalDateTime completedTime = LocalDateTime.now();
                // Cmd：Delivery PREPARATION → COMPLETED
                if (!deliveryIds.isEmpty()) {
                    supplyDeliveryDomainService.updateCompletedStatusBatch(
                        inpatientPharmacySummaryDispenseMapper.toUpdateCompletedStatusBatchCommand(
                            deliveryIds, dispenserPractitionerId, operatorId, completedTime));
                }
                // Cmd：Supply APPROVAL → AGREE（审批链收尾；Supply 仅为中转，终态以 MedicationDispense COMPLETED 为准）
                supplyRequestDomainService.agreeRequest(
                    inpatientPharmacySummaryDispenseMapper.toAgreeRequestCommand(
                        summaryNo, dispenserPractitionerId, operatorId));
                // Cmd：追溯出库（SupplyDelivery 维度）
                for (SupplyRequestModel supplyLine : supplyLines) {
                    if (supplyLine == null || supplyLine.getId() == null) {
                        continue;
                    }
                    String traceNoRaw = traceBySupplyRequestId.get(supplyLine.getId());
                    if (StringUtils.isEmpty(traceNoRaw)) {
                        continue;
                    }
                    // 该药已按患者行出库：禁止供应行再整量扣一次
                    if (patientTracedMedicationIds.contains(supplyLine.getItemId())) {
                        continue;
                    }
                    String productKey = ProductDefinitionKeyUtil.buildCompositeKey(
                        TableNameConstants.MED_MEDICATION_DEFINITION, supplyLine.getItemId());
                    ProductDefinitionDisplayDto productRow = productByKey.get(productKey);
                    String lotNumber = this.resolveSummaryTraceLotNumber(supplyLine, traceNoRaw, dispenses);
                    MedicationProductUnitConversionSource unitConversionSource = null;
                    if (productRow != null) {
                        unitConversionSource = ProductDefinitionDisplaySupport.toUnitConversionSource(productRow);
                    }
                    traceNumberDispenseTraceOrchestrator.recordSummaryDispenseOutLine(
                        TableNameConstants.MED_MEDICATION_DEFINITION,
                        supplyLine.getItemId(),
                        supplyLine.getPurposeLocationId(),
                        lotNumber,
                        traceNoRaw,
                        supplyLine.getUnitCode(),
                        supplyLine.getItemQuantity(),
                        unitConversionSource,
                        summaryNo,
                        operatorId);
                }
                // Cmd：供应行扫的码在本次核发后就落到患者行；摆药已写入的行有码，归因会跳过
                this.assignScannedSummaryCodesToPatientLines(dispenses);
                succeededSummaryNos.add(summaryNo);
            }
            DispenseSummaryMedicationsResponse response =
                inpatientPharmacySummaryDispenseMapper.toDispenseSummaryMedicationsResponse(succeededSummaryNos);
            // Cmd：码上放心 321（追溯流水 bus_no=汇总单号；医保 3505 仍不在此路径）
            List<String> msfxSummaryNos = new ArrayList<>(succeededSummaryNos);
            msfxTraceUploadExtension.runUploadIfEnabled(
                () -> msfxTraceUploadExtension.uploadAfterInpatientDispense(msfxSummaryNos));
            // Asm：汇总核发本地闭环完成即返回；医保 3505 不在汇总径触发（与按患者发药分流）
            return response;
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("dispenseSummaryMedications failed", ex);
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                "核发失败，请检查汇总单状态");
        }
    }

    /**
     * 供应行扫码或补扫写完汇总 OUT 后，立刻把码写到本单还没有追溯码的患者发放行。
     *
     * <p>摆药单当时扫上的行已经有码，归因会跳过，不会改掉药房扫的结果。
     * 出院办理不再作为分配时点。</p>
     *
     * @param dispenses 本汇总单已核发的发放行
     */
    private void assignScannedSummaryCodesToPatientLines(List<MedicationDispense> dispenses) {
        // 无发放行：没有患者可归因
        if (dispenses == null || dispenses.isEmpty()) {
            return;
        }
        Set<Long> encounterIds = new LinkedHashSet<>();
        for (MedicationDispense dispense : dispenses) {
            // 没有就诊就无法按患者落码
            if (dispense == null || dispense.getEncounterId() == null) {
                continue;
            }
            encounterIds.add(dispense.getEncounterId());
        }
        for (Long encounterId : encounterIds) {
            inpatientSummaryTraceAutoAssignSupport.autoAssignFromSummaryPoolBestEffort(encounterId);
        }
    }

    /**
     * IF-IPS-04：批量汇总驳回（reject + 释放发放行）。
     *
     * @param request 汇总单号与可选驳回原因
     * @return 已驳回单号
     * @throws BusinessException {@code EX-IPS-103}、{@code EX-IPS-202}、{@code EX-IPS-205}
     */
    public RejectSummaryDispenseResponse rejectSummaryDispense(RejectSummaryDispenseRequest request) {
        // Gate：批上限与非空
        List<String> summaryNos;
        if (request == null) {
            summaryNos = this.distinctSummaryNos(null);
        } else {
            summaryNos = this.distinctSummaryNos(request.getSummaryNos());
        }
        if (summaryNos.isEmpty()) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                "驳回失败，请检查汇总单状态");
        }
        if (summaryNos.size() > InpatientPharmacySummaryDispenseConstants.SUMMARY_DISPENSE_BATCH_MAX) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                "驳回失败，请检查汇总单状态");
        }
        // Gate：操作人与审批人
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            InpatientPharmacySummaryDispenseConstants.EX_IPS_101,
            "未登录或无权操作该药房");
        Long approverId = currentPractitionerResolver.requirePractitionerId(
            InpatientPharmacySummaryDispenseConstants.EX_IPS_101,
            "未登录或无权操作该药房");
        List<String> rejectedSummaryNos = new ArrayList<>();
        try {
            for (String summaryNo : summaryNos) {
                // Pre：强加载 Supply 行
                List<SupplyRequestModel> supplyLines = this.loadSummarySupplyLinesOrThrow(summaryNo);
                // Pre：须全 APPROVAL
                this.assertAllSupplyLinesApproval(
                    supplyLines,
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_202,
                    "当前状态无法驳回，请刷新");
                // Cmd：Supply APPROVAL → REJECT
                String rejectReasonCode;
                if (request == null) {
                    rejectReasonCode = null;
                } else {
                    rejectReasonCode = request.getRejectReasonCode();
                }
                supplyRequestDomainService.rejectRequest(
                    inpatientPharmacySummaryDispenseMapper.toRejectRequestCommand(
                        summaryNo,
                        approverId,
                        operatorId,
                        rejectReasonCode));
                // Cmd：发放行 SUMMARIZED → PREPARATION，清 summary_no
                medicationDispenseDomainService.cancelMedicationDispenseSummary(
                    inpatientPharmacySummaryDispenseMapper.toCancelMedicationDispenseSummaryCommand(
                        summaryNo, operatorId));
                rejectedSummaryNos.add(summaryNo);
            }
            // Asm：驳回成功响应
            return inpatientPharmacySummaryDispenseMapper.toRejectSummaryDispenseResponse(rejectedSummaryNos);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("rejectSummaryDispense failed", ex);
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                "驳回失败，请检查汇总单状态");
        }
    }

    /**
     * IF-IPS-07：已发药汇总单补扫追溯码（仅空→有；已扫跳过）。
     *
     * <p>落 {@code SupplyDelivery.trace_no} 后对新增码行写追溯 OUT（与 IF-IPS-03 同族）；
     * <b>不</b>写患者发放行 {@code MedicationDispense.trace_no}（汇总径追溯真源在 Delivery）。</p>
     *
     * @param request 汇总单号与补扫行
     * @return 补扫行数、跳过行数与提示
     * @throws BusinessException {@code EX-IPS-103} 单号/态非法；{@code EX-IPS-204} 追溯门控；{@code EX-IPS-205} 其他失败
     */
    public SupplementSummaryDispenseTracesResponse supplementSummaryDispenseTraces(
        SupplementSummaryDispenseTracesRequest request
    ) {
        try {
            // Gate：summaryNo 与至少一行追溯提交
            if (request == null || StringUtils.isEmpty(request.getSummaryNo())) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_103,
                    "汇总单不存在或已失效，请刷新");
            }
            String summaryNo = request.getSummaryNo().trim();
            Map<Long, String> submittedTraceBySupplyRequestId =
                this.buildTraceOverrideBySupplyRequestId(request.getTraceLines());
            if (submittedTraceBySupplyRequestId.isEmpty()) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_204,
                    "请至少扫描一行未扫追溯码");
            }
            // Gate：操作人
            Long operatorId = currentPractitionerResolver.requireOperatorId(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_101,
                "未登录或无权操作该药房");
            // Pre：Supply 行 + 发放行须全部 COMPLETED（已发药才可补扫）
            List<SupplyRequestModel> supplyLines = this.loadSummarySupplyLinesOrThrow(summaryNo);
            List<MedicationDispenseSummaryItemQueryModel> dispenseQueryRows =
                medicationDispenseQueryService.listMedicationDispensesBySummaryNo(summaryNo);
            this.assertAllDispenseRowsCompleted(
                dispenseQueryRows,
                summaryNo,
                InpatientPharmacySummaryDispenseConstants.EX_IPS_103,
                "仅已发药汇总单可补扫追溯码，请刷新");
            // Pre：现有 Delivery 追溯（区分已扫/未扫）
            Map<Long, String> existingTraceBySupplyRequestId =
                this.loadTraceBySupplyRequestIdForDetail(supplyLines, true);
            Map<Long, String> toAssignBySupplyRequestId = new LinkedHashMap<>();
            int skippedAlreadyAssignedCount = 0;
            for (Map.Entry<Long, String> entry : submittedTraceBySupplyRequestId.entrySet()) {
                if (entry == null || entry.getKey() == null) {
                    continue;
                }
                Long supplyRequestId = entry.getKey();
                String submittedTrace = entry.getValue();
                if (StringUtils.isEmpty(submittedTrace)) {
                    continue;
                }
                // 已有码：跳过不覆盖（改码不在本 IF）
                if (StringUtils.isNotEmpty(existingTraceBySupplyRequestId.get(supplyRequestId))) {
                    skippedAlreadyAssignedCount = skippedAlreadyAssignedCount + 1;
                    continue;
                }
                toAssignBySupplyRequestId.put(supplyRequestId, submittedTrace.trim());
            }
            // 提交全是已扫行：直接返回无变更提示
            if (toAssignBySupplyRequestId.isEmpty()) {
                return inpatientPharmacySummaryDispenseMapper.toSupplementSummaryDispenseTracesResponse(
                    0, skippedAlreadyAssignedCount);
            }
            // Pre：装载发放实体（批号回落）与药品目录（码数门控/OUT 换算）
            List<Long> dispenseIds = new ArrayList<>();
            for (MedicationDispenseSummaryItemQueryModel row : dispenseQueryRows) {
                if (row != null && row.getId() != null) {
                    dispenseIds.add(row.getId());
                }
            }
            List<MedicationDispense> dispenses =
                medicationDispenseQueryService.listMedicationDispensesByIds(dispenseIds);
            Map<String, ProductDefinitionDisplayDto> productByKey =
                productDefinitionDisplayTerminologyAssembler.loadAsMap(
                    this.collectProductLookupsFromDispenses(dispenses));
            // Gate：行内码去重、主档耗尽、应扫上限（与 IF-IPS-03 同族）
            for (SupplyRequestModel supplyLine : supplyLines) {
                if (supplyLine == null || supplyLine.getId() == null) {
                    continue;
                }
                String traceNoRaw = toAssignBySupplyRequestId.get(supplyLine.getId());
                List<String> lineTraceCodes = splitTraceCodes(traceNoRaw);
                if (lineTraceCodes.isEmpty()) {
                    continue;
                }
                traceNumberQueryService.assertNoDuplicateTraceCodes(lineTraceCodes);
                traceNumberQueryService.assertMasterCodesNotExhaustedForDispense(lineTraceCodes);
                if (supplyLine.getPurposeLocationId() == null) {
                    throw new BusinessException(
                        InpatientPharmacySummaryDispenseConstants.EX_IPS_204,
                        "追溯码冲突或发药库房无效");
                }
                if (supplyLine.getItemQuantity() == null) {
                    continue;
                }
                String productKey = ProductDefinitionKeyUtil.buildCompositeKey(
                    TableNameConstants.MED_MEDICATION_DEFINITION, supplyLine.getItemId());
                ProductDefinitionDisplayDto productRow = productByKey.get(productKey);
                BigDecimal operationQty =
                    this.resolveSupplyOperationQuantityForTraceCap(supplyLine, productRow);
                int maxCodes = TraceScanCountSupport.resolveOutboundMaxCodeCount(operationQty);
                if (lineTraceCodes.size() > maxCodes) {
                    throw new BusinessException(
                        InpatientPharmacySummaryDispenseConstants.EX_IPS_204,
                        "追溯码数量超过发药量，请减少扫码");
                }
            }
            // Cmd：空→有写 SupplyDelivery.trace_no
            List<Long> assignedRequestIds =
                supplyDeliveryDomainService.assignTraceNoToCompletedSummaryDeliveries(
                    inpatientPharmacySummaryDispenseMapper.toAssignTraceNoToCompletedSummaryDeliveryCommand(
                        operatorId, toAssignBySupplyRequestId));
            // Cmd：新增码行写追溯 OUT（盖不住软跳过，与核发同族）
            Set<Long> assignedRequestIdSet = new HashSet<>(assignedRequestIds);
            for (SupplyRequestModel supplyLine : supplyLines) {
                if (supplyLine == null || supplyLine.getId() == null) {
                    continue;
                }
                // 仅本轮实际落码行写 OUT
                if (!assignedRequestIdSet.contains(supplyLine.getId())) {
                    continue;
                }
                String traceNoRaw = toAssignBySupplyRequestId.get(supplyLine.getId());
                if (StringUtils.isEmpty(traceNoRaw)) {
                    continue;
                }
                String productKey = ProductDefinitionKeyUtil.buildCompositeKey(
                    TableNameConstants.MED_MEDICATION_DEFINITION, supplyLine.getItemId());
                ProductDefinitionDisplayDto productRow = productByKey.get(productKey);
                String lotNumber = this.resolveSummaryTraceLotNumber(supplyLine, traceNoRaw, dispenses);
                MedicationProductUnitConversionSource unitConversionSource = null;
                if (productRow != null) {
                    unitConversionSource = ProductDefinitionDisplaySupport.toUnitConversionSource(productRow);
                }
                traceNumberDispenseTraceOrchestrator.recordSummaryDispenseOutLine(
                    TableNameConstants.MED_MEDICATION_DEFINITION,
                    supplyLine.getItemId(),
                    supplyLine.getPurposeLocationId(),
                    lotNumber,
                    traceNoRaw,
                    supplyLine.getUnitCode(),
                    supplyLine.getItemQuantity(),
                    unitConversionSource,
                    summaryNo,
                    operatorId);
            }
            // Cmd：补扫的供应行码同样在当次落到还没有码的患者行
            this.assignScannedSummaryCodesToPatientLines(dispenses);
            // Asm：补扫响应
            return inpatientPharmacySummaryDispenseMapper.toSupplementSummaryDispenseTracesResponse(
                assignedRequestIds.size(), skippedAlreadyAssignedCount);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("supplementSummaryDispenseTraces failed", ex);
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                "补扫失败，请检查汇总单状态与追溯码");
        }
    }

    /**
     * 断言同汇总单号下发放行全部处于 COMPLETED 且 summaryNo 一致（已发药补扫门控）。
     *
     * @param dispenseRows 发放行 QueryModel 列表
     * @param summaryNo    汇总单号
     * @param errorCode    失败业务码
     * @param message      用户提示
     */
    private void assertAllDispenseRowsCompleted(
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows,
        String summaryNo,
        String errorCode,
        String message
    ) {
        if (dispenseRows == null || dispenseRows.isEmpty()) {
            throw new BusinessException(errorCode, message);
        }
        for (MedicationDispenseSummaryItemQueryModel row : dispenseRows) {
            if (row == null) {
                continue;
            }
            // 须已核发终态，待核对 SUMMARIZED 应走 IF-IPS-03 一并提交码
            if (!DispenseStatus.COMPLETED.equals(row.getStatusEnum())) {
                throw new BusinessException(errorCode, message);
            }
            if (summaryNo != null && row.getSummaryNo() != null && !summaryNo.equals(row.getSummaryNo())) {
                throw new BusinessException(errorCode, message);
            }
        }
    }

    /**
     * 解析 IF-IPS-01 可操作药房 id 列表：指定药房或当前用户全部管辖药房。
     *
     * @param request 列表请求（含可选 purposeLocationId）
     * @return 用于 Supply 查询收窄的 location id 列表
     * @throws BusinessException {@code EX-IPS-101} 指定药房不在管辖范围
     */
    private List<Long> resolvePharmacyPurposeLocationIds(PagePendingMedicationSummarySlipsRequest request) {
        Long purposeLocationId = null;
        if (request != null) {
            purposeLocationId = request.getPurposeLocationId();
        }
        if (purposeLocationId != null && purposeLocationId.longValue() != 0L) {
            Set<Long> managed = managedLocationIdsResolver.managedLocationIdSetOrEmpty();
            if (!managed.isEmpty() && !managed.contains(purposeLocationId)) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_101,
                    "未登录或无权操作该药房");
            }
            List<Long> single = new ArrayList<>();
            single.add(purposeLocationId);
            return single;
        }
        List<Location> pharmacies = managedLocationIdsResolver.listManagedActivePharmaciesOrEmpty();
        List<Long> ids = new ArrayList<>();
        for (Location pharmacy : pharmacies) {
            if (pharmacy != null && pharmacy.getId() != null) {
                ids.add(pharmacy.getId());
            }
        }
        return ids;
    }

    /**
     * 断言请求指定药房落在已解析的可操作药房集合内（BR-IPS-001）。
     *
     * @param request            列表请求
     * @param purposeLocationIds  已解析药房 id 集合
     * @throws BusinessException {@code EX-IPS-101} 药房越权
     */
    private void assertPurposeLocationInManagedScope(
        PagePendingMedicationSummarySlipsRequest request,
        List<Long> purposeLocationIds) {
        if (request == null || request.getPurposeLocationId() == null) {
            return;
        }
        Long purposeLocationId = request.getPurposeLocationId();
        if (purposeLocationId.longValue() == 0L) {
            return;
        }
        if (!purposeLocationIds.contains(purposeLocationId)) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_101,
                "未登录或无权操作该药房");
        }
    }

    /**
     * 按 busNo 强加载 type 27 汇总 Supply 行。
     *
     * @param summaryNo 汇总单号
     * @return 同号全部汇总 Supply 行
     * @throws BusinessException {@code EX-IPS-103} 无 type 27 行
     */
    private List<SupplyRequestModel> loadSummarySupplyLinesOrThrow(String summaryNo) {
        SupplyByBusNoQuery busNoQuery = new SupplyByBusNoQuery();
        busNoQuery.setBusNo(summaryNo);
        List<SupplyRequestModel> allLines = supplyRequestQueryService.getSupplyByBusNo(busNoQuery);
        List<SupplyRequestModel> summaryLines = new ArrayList<>();
        for (SupplyRequestModel line : allLines) {
            if (line == null) {
                continue;
            }
            if (SupplyType.MEDICATION_SUMMARY_ORDER.getCode().equals(line.getTypeEnum())) {
                summaryLines.add(line);
            }
        }
        if (summaryLines.isEmpty()) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_103,
                "汇总单不存在或已失效，请刷新");
        }
        return summaryLines;
    }

    /**
     * 断言 Supply 行全部处于 APPROVAL（待发药审批态）。
     *
     * @param supplyLines 汇总 Supply 行
     * @param errorCode   失败业务码（读 EX-IPS-103 / 核发 EX-IPS-201 / 驳回 EX-IPS-202）
     * @param message     用户提示
     */
    private void assertAllSupplyLinesApproval(
        List<SupplyRequestModel> supplyLines,
        String errorCode,
        String message) {
        String approvalCode = SupplyStatus.APPROVAL.getCode();
        for (SupplyRequestModel line : supplyLines) {
            if (line == null) {
                continue;
            }
            // 任一供应行非 APPROVAL：不可核发/不可作待发详情
            if (!approvalCode.equals(line.getStatusEnum())) {
                throw new BusinessException(errorCode, message);
            }
        }
    }

    /**
     * 读路径断言：同 {@code summaryNo} 下<strong>正向</strong>发放行非空、summary_no 一致且态统一（SUMMARIZED 或 COMPLETED）。
     *
     * <p>入参应为 {@code listMedicationDispensesBySummaryNo} 结果（已排除 REFUND）；
     * 退药挂同号不得使原单详情不可读。</p>
     *
     * @param dispenseRows  正向发放行 QueryModel 列表
     * @param summaryNo     汇总单号
     * @param errorCode     失败业务码
     * @param message       用户提示
     */
    private void assertDispenseRowsReadable(
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows,
        String summaryNo,
        String errorCode,
        String message) {
        if (dispenseRows == null || dispenseRows.isEmpty()) {
            throw new BusinessException(errorCode, message);
        }
        DispenseStatus uniformStatus = null;
        for (MedicationDispenseSummaryItemQueryModel row : dispenseRows) {
            if (row == null) {
                continue;
            }
            if (StringUtils.isEmpty(row.getSummaryNo())) {
                throw new BusinessException(errorCode, message);
            }
            if (summaryNo != null && row.getSummaryNo() != null && !summaryNo.equals(row.getSummaryNo())) {
                throw new BusinessException(errorCode, message);
            }
            DispenseStatus rowStatus = row.getStatusEnum();
            // 读路径仅允许待发 SUMMARIZED 或已发药 COMPLETED，其余态视为不可读
            if (!DispenseStatus.SUMMARIZED.equals(rowStatus)
                && !DispenseStatus.COMPLETED.equals(rowStatus)) {
                throw new BusinessException(errorCode, message);
            }
            if (uniformStatus == null) {
                uniformStatus = rowStatus;
            } else if (!uniformStatus.equals(rowStatus)) {
                // 同号发放行态不一致：拒绝详情/列表穿透
                throw new BusinessException(errorCode, message);
            }
        }
        if (uniformStatus == null) {
            throw new BusinessException(errorCode, message);
        }
    }

    /**
     * 由发放行列表解析汇总单号门控（已发药仅以 {@code COMPLETED} 为准）。
     *
     * @param dispenseRows 同号发放行 QueryModel
     * @param summaryNo    汇总单号
     * @return 门控快照（{@code allCompleted}/{@code allSummarized}）
     */
    private SummaryDispenseGateQueryModel resolveSummaryDispenseGate(
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows,
        String summaryNo) {
        SummaryDispenseGateQueryModel gate = new SummaryDispenseGateQueryModel();
        gate.setSummaryNo(summaryNo);
        if (dispenseRows == null || dispenseRows.isEmpty()) {
            return gate;
        }
        boolean allCompleted = true;
        boolean allSummarized = true;
        for (MedicationDispenseSummaryItemQueryModel row : dispenseRows) {
            if (row == null) {
                continue;
            }
            if (!DispenseStatus.COMPLETED.equals(row.getStatusEnum())) {
                allCompleted = false;
            }
            if (!DispenseStatus.SUMMARIZED.equals(row.getStatusEnum())) {
                allSummarized = false;
            }
        }
        gate.setAllCompleted(allCompleted);
        gate.setAllSummarized(allSummarized);
        return gate;
    }

    /**
     * 列表单头批量回填发放表门控展示与发药时刻（覆盖 SupplyDelivery 时刻，以发放表为准）。
     *
     * @param rows IF-IPS-01 单头 DTO 列表
     */
    private void enrichSummarySlipHeadersWithDispenseGate(List<InpatientPharmacySummarySlipHeaderDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        List<String> summaryNos = new ArrayList<>();
        for (InpatientPharmacySummarySlipHeaderDto row : rows) {
            if (row != null && StringUtils.isNotEmpty(row.getBusNo())) {
                summaryNos.add(row.getBusNo().trim());
            }
        }
        Map<String, SummaryDispenseGateQueryModel> gateBySummaryNo =
            medicationDispenseQueryService.indexSummaryDispenseGateBySummaryNos(summaryNos);
        for (InpatientPharmacySummarySlipHeaderDto row : rows) {
            if (row == null || StringUtils.isEmpty(row.getBusNo())) {
                continue;
            }
            SummaryDispenseGateQueryModel gate = gateBySummaryNo.get(row.getBusNo().trim());
            this.applySummaryDispenseGateToHeader(row, gate);
        }
    }

    /**
     * 单头 DTO 回填发放表门控字段。
     *
     * @param header 待 enrichment 的单头
     * @param gate   发放表门控读模型；空则跳过
     */
    private void applySummaryDispenseGateToHeader(
        InpatientPharmacySummarySlipHeaderDto header,
        SummaryDispenseGateQueryModel gate) {
        if (header == null || gate == null) {
            return;
        }
        header.setSummaryDispenseCompleted(gate.isAllCompleted());
        header.setSummaryDispenseStatusText(
            inpatientPharmacySummaryDispenseAssembler.resolveSummaryDispenseGateDisplayText(gate));
        // 已发药时刻以发放行 dispense_time 最大值为准，不用 Supply 审批态推断
        if (gate.getMaxDispenseTime() != null) {
            header.setDispenseTime(gate.getMaxDispenseTime());
        }
    }

    /**
     * 断言同汇总单号下发放行全部处于 SUMMARIZED 且 summaryNo 一致。
     *
     * @param dispenseRows 发放行 QueryModel 列表
     * @param summaryNo    汇总单号
     * @param errorCode    失败业务码（读路径 EX-IPS-103；写路径 EX-IPS-201）
     * @param message      用户提示
     */
    private void assertAllDispenseRowsSummarized(
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows,
        String summaryNo,
        String errorCode,
        String message) {
        if (dispenseRows == null || dispenseRows.isEmpty()) {
            throw new BusinessException(errorCode, message);
        }
        for (MedicationDispenseSummaryItemQueryModel row : dispenseRows) {
            if (row == null) {
                continue;
            }
            // 发放行须仍为汇总批次，否则不能核发或详情已失效
            if (!DispenseStatus.SUMMARIZED.equals(row.getStatusEnum())) {
                throw new BusinessException(errorCode, message);
            }
            if (summaryNo != null && row.getSummaryNo() != null && !summaryNo.equals(row.getSummaryNo())) {
                throw new BusinessException(errorCode, message);
            }
        }
    }

    /**
     * 按汇总单号加载单头展示（详情场景不限 APPROVAL 过滤）。
     *
     * @param summaryNo 汇总单号
     * @return 单头 DTO
     * @throws BusinessException {@code EX-IPS-103} 单号不存在
     */
    private InpatientPharmacySummarySlipHeaderDto loadSlipHeaderBySummaryNo(String summaryNo) {
        PagePendingMedicationSummarySlipsRequest pageRequest = new PagePendingMedicationSummarySlipsRequest();
        pageRequest.setPageNo(1);
        pageRequest.setPageSize(1);
        pageRequest.setKeyword(summaryNo);
        SupplyRequestDocumentListQuery listQuery =
            inpatientPharmacySummaryDispenseMapper.toSupplyRequestDocumentListQuery(pageRequest, null);
        listQuery.setStatusEnum(null);
        Page<MedicationSummarySlipQueryModel> page = medicationSummarySlipLoader.pageMedicationSummarySlips(listQuery);
        List<InpatientPharmacySummarySlipHeaderDto> headers =
            inpatientPharmacySummaryDispenseMapper.toSummarySlipHeaderDtos(page);
        for (InpatientPharmacySummarySlipHeaderDto header : headers) {
            if (header != null && summaryNo.equals(header.getBusNo())) {
                return header;
            }
        }
        if (headers.isEmpty()) {
            throw new BusinessException(
                InpatientPharmacySummaryDispenseConstants.EX_IPS_103,
                "汇总单不存在或已失效，请刷新");
        }
        return headers.get(0);
    }

    /**
     * 汇总领药单申领科室：优先单据上记下的登录科室，历史单回落申领人默认登录科室。
     *
     * @param applicantId             申领人（点汇总/发送的医务人员）
     * @param consumingOrganizationId 点汇总或发送时写入的登录科室；历史单可空
     * @return 科室名称；无法解析时为空串
     */
    private String resolveApplicantLoginDepartmentName(Long applicantId, Long consumingOrganizationId) {
        Long organizationId = consumingOrganizationId;
        if (organizationId == null && applicantId != null) {
            Practitioner applicant = practitionerQueryService.findById(applicantId);
            if (applicant != null) {
                organizationId = applicant.getOrgId();
            }
        }
        if (organizationId == null) {
            return "";
        }
        Map<Long, String> nameById = organizationQueryService.mapNamesByIds(List.of(organizationId));
        String name = nameById.get(organizationId);
        if (name == null) {
            return "";
        }
        return name.trim();
    }

    /**
     * 批量加载就诊 id → 床号展示（经 EncounterContextReader）。
     *
     * @param encounterIds 就诊主键集合
     * @return 床号展示索引
     */
    private Map<Long, String> loadBedDisplayByEncounterIds(Set<Long> encounterIds) {
        Map<Long, String> bedByEncounterId = new HashMap<>();
        if (encounterIds == null || encounterIds.isEmpty()) {
            return bedByEncounterId;
        }
        InpatientEncounterPageQuery query = new InpatientEncounterPageQuery();
        query.setEncounterIdsIn(encounterIds);
        List<InpatientEncounterContextQueryModel> rows =
            encounterContextReader.listInpatientEncounterContexts(query);
        for (InpatientEncounterContextQueryModel row : rows) {
            if (row != null && row.getEncounterId() != null) {
                bedByEncounterId.put(row.getEncounterId(), row.getBedName());
            }
        }
        return bedByEncounterId;
    }

    /**
     * 从合并行与发放行收集药品目录批量查询键（去重）。
     *
     * @param mergedLines  合并 Supply 行
     * @param dispenseRows 发放行
     * @return 目录批量 lookup 列表
     */
    private List<ProductDefinitionBatchLookup> collectProductLookups(
        List<MedicationSummarySlipLineQueryModel> mergedLines,
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows) {
        Set<String> dedupe = new HashSet<>();
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        if (mergedLines != null) {
            for (MedicationSummarySlipLineQueryModel row : mergedLines) {
                if (row == null || row.getItemId() == null) {
                    continue;
                }
                String key = ProductDefinitionKeyUtil.buildCompositeKey(
                    TableNameConstants.MED_MEDICATION_DEFINITION, row.getItemId());
                if (dedupe.add(key)) {
                    ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
                    lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
                    lookup.setProductDefinitionId(row.getItemId());
                    lookups.add(lookup);
                }
            }
        }
        if (dispenseRows != null) {
            for (MedicationDispenseSummaryItemQueryModel row : dispenseRows) {
                if (row == null || row.getMedicationId() == null) {
                    continue;
                }
                String key = ProductDefinitionKeyUtil.buildCompositeKey(
                    TableNameConstants.MED_MEDICATION_DEFINITION, row.getMedicationId());
                if (dedupe.add(key)) {
                    ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
                    lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
                    lookup.setProductDefinitionId(row.getMedicationId());
                    lookups.add(lookup);
                }
            }
        }
        return lookups;
    }

    /**
     * 从发放实体列表收集药品目录批量查询键（核发扣库单位换算用）。
     *
     * @param dispenses 发放实体列表
     * @return 目录批量 lookup 列表
     */
    private List<ProductDefinitionBatchLookup> collectProductLookupsFromDispenses(List<MedicationDispense> dispenses) {
        Set<String> dedupe = new HashSet<>();
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        if (dispenses == null) {
            return lookups;
        }
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null || dispense.getMedicationId() == null) {
                continue;
            }
            String key = ProductDefinitionKeyUtil.buildCompositeKey(
                TableNameConstants.MED_MEDICATION_DEFINITION, dispense.getMedicationId());
            if (dedupe.add(key)) {
                ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
                lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
                lookup.setProductDefinitionId(dispense.getMedicationId());
                lookups.add(lookup);
            }
        }
        return lookups;
    }

    /**
     * 批量写请求汇总单号去重（保序、trim）。
     *
     * @param summaryNos 原始单号列表
     * @return 去重后的非空单号列表
     */
    private List<String> distinctSummaryNos(List<String> summaryNos) {
        List<String> result = new ArrayList<>();
        if (summaryNos == null) {
            return result;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String summaryNo : summaryNos) {
            if (StringUtils.isEmpty(summaryNo)) {
                continue;
            }
            String trimmed = summaryNo.trim();
            if (seen.add(trimmed)) {
                result.add(trimmed);
            }
        }
        return result;
    }

    /**
     * 将请求追溯码按供应行 id 索引（汇总路径不落 MedicationDispense）。
     *
     * @param traceLines 可选追溯码提交行
     * @return supplyRequestId → 追溯码串
     */
    private Map<Long, String> buildTraceOverrideBySupplyRequestId(
        List<SummaryDispenseTraceLineSubmitDto> traceLines) {
        Map<Long, String> traceOverrideBySupplyRequestId = new HashMap<>();
        if (traceLines == null) {
            return traceOverrideBySupplyRequestId;
        }
        for (SummaryDispenseTraceLineSubmitDto traceLine : traceLines) {
            if (traceLine == null || traceLine.getSupplyRequestId() == null) {
                continue;
            }
            if (StringUtils.isNotEmpty(traceLine.getTraceNo())) {
                traceOverrideBySupplyRequestId.put(traceLine.getSupplyRequestId(), traceLine.getTraceNo().trim());
            }
        }
        return traceOverrideBySupplyRequestId;
    }

    /**
     * 已发药详情：从 SupplyDelivery 回填供应行追溯码（仅以发放表 COMPLETED 为门控）。
     *
     * @param supplyLines              type 27 供应行
     * @param summaryDispenseCompleted 同号发放行是否已全部 COMPLETED
     * @return supplyRequestId → 追溯码；未发药时为空 map
     */
    private Map<Long, String> loadTraceBySupplyRequestIdForDetail(
        List<SupplyRequestModel> supplyLines,
        boolean summaryDispenseCompleted) {
        Map<Long, String> traceBySupplyRequestId = new HashMap<>();
        // 待发核对不读 SupplyDelivery 追溯码，避免 Supply 态与发放表不一致时误展示
        if (!summaryDispenseCompleted) {
            return traceBySupplyRequestId;
        }
        List<Long> supplyRequestIds = new ArrayList<>();
        for (SupplyRequestModel line : supplyLines) {
            if (line != null && line.getId() != null) {
                supplyRequestIds.add(line.getId());
            }
        }
        if (supplyRequestIds.isEmpty()) {
            return traceBySupplyRequestId;
        }
        SupplyDeliveryRequestIdListQuery deliveryQuery = new SupplyDeliveryRequestIdListQuery();
        deliveryQuery.setRequestIdList(supplyRequestIds);
        List<SupplyDeliveryByRequestModel> deliveryRows =
            supplyDeliveryQueryService.selectByRequestIdList(deliveryQuery);
        for (SupplyDeliveryByRequestModel deliveryRow : deliveryRows) {
            if (deliveryRow == null || deliveryRow.getRequestId() == null) {
                continue;
            }
            if (StringUtils.isNotEmpty(deliveryRow.getTraceNo())) {
                traceBySupplyRequestId.put(deliveryRow.getRequestId(), deliveryRow.getTraceNo().trim());
            }
        }
        return traceBySupplyRequestId;
    }

    /**
     * 按药品 id 选取代表性发放行（追溯门控快照用；不用于追溯码落库）。
     *
     * @param dispenses    汇总下发放行
     * @param medicationId 药品定义 id
     * @return 首条匹配行或 null
     */
    private MedicationDispense findRepresentativeDispenseForItemId(
        List<MedicationDispense> dispenses,
        Long medicationId) {
        if (dispenses == null || medicationId == null) {
            return null;
        }
        for (MedicationDispense dispense : dispenses) {
            if (dispense != null && medicationId.equals(dispense.getMedicationId())) {
                return dispense;
            }
        }
        return null;
    }

    /**
     * 汇总合并行回填主档贴码快照与代表批号。
     *
     * <p>批号取同药品首个发放行；库房取单头 purposeLocationId。</p>
     *
     * @param mergedLines   合并 Supply 行
     * @param dispenseItems 底层发放行（供批号）
     * @param header        汇总单头（供库房）
     */
    private void enrichSummaryMergedLinesTraceUnitSnapshot(
        List<InpatientPharmacySummarySlipLineDto> mergedLines,
        List<InpatientPharmacySummaryDispenseItemDto> dispenseItems,
        InpatientPharmacySummarySlipHeaderDto header
    ) {
        if (mergedLines == null || mergedLines.isEmpty()) {
            return;
        }
        Long locationId = null;
        if (header != null) {
            locationId = header.getPurposeLocationId();
        }
        Map<Long, String> firstLotByMedicationId = new HashMap<>();
        if (dispenseItems != null) {
            for (InpatientPharmacySummaryDispenseItemDto item : dispenseItems) {
                if (item == null || item.getMedicationId() == null) {
                    continue;
                }
                if (StringUtils.isEmpty(item.getLotNumber())) {
                    continue;
                }
                // 同药品仅取首个批号作代表（待扫换算用）
                if (!firstLotByMedicationId.containsKey(item.getMedicationId())) {
                    firstLotByMedicationId.put(item.getMedicationId(), item.getLotNumber().trim());
                }
            }
        }
        List<DispenseTraceUnitSnapshotEnricher.Request> requests = new ArrayList<>();
        for (InpatientPharmacySummarySlipLineDto line : mergedLines) {
            if (line == null || line.getItemId() == null) {
                continue;
            }
            String lot = firstLotByMedicationId.get(line.getItemId());
            line.setRepresentativeLotNumber(lot);
            InpatientPharmacySummarySlipLineDto target = line;
            requests.add(new DispenseTraceUnitSnapshotEnricher.Request(
                locationId,
                line.getItemId(),
                lot,
                (code, ratio, codeText) -> {
                    // Asm：主档贴码单位/比例/术语文案（扫码弹窗药品明细展示）
                    target.setTraceUnitCode(code);
                    target.setTraceUnitRatio(ratio);
                    target.setTraceUnitCodeText(codeText);
                },
                target::setLotHasTraceMaster
            ));
        }
        this.dispenseTraceUnitSnapshotEnricher.enrich(requests);
    }

    /**
     * 汇总核发写追溯时解析批号（与门诊发药行 {@code MedicationDispense.lotNumber} 同口径）。
     *
     * <p>顺序：供应行批号 → 同药品首个发放行批号 → 主档软回落（无主档不抛
     * {@code TRACE_NUMBER_NOT_FOUND}，无码批仅落 SupplyDelivery 业务码）。</p>
     *
     * @param supplyLine 汇总供应行
     * @param traceNoRaw 逗号追溯串
     * @param dispenses  同汇总单发放行（供批号回落）
     * @return 非空批号
     * @throws BusinessException 无法解析批号时
     */
    private String resolveSummaryTraceLotNumber(
        SupplyRequestModel supplyLine,
        String traceNoRaw,
        List<MedicationDispense> dispenses
    ) {
        // Pre：供应行自带批号（部分汇总 Supply 有值）
        if (supplyLine != null && StringUtils.isNotEmpty(supplyLine.getLotNumber())) {
            return supplyLine.getLotNumber().trim();
        }
        // Pre：合并行禁止 lotNumber，批号真源在底层发放行（与详情 enrich / 门诊同口径）
        if (supplyLine != null && supplyLine.getItemId() != null && dispenses != null) {
            for (MedicationDispense dispense : dispenses) {
                if (dispense == null || dispense.getMedicationId() == null) {
                    continue;
                }
                if (!supplyLine.getItemId().equals(dispense.getMedicationId())) {
                    continue;
                }
                if (StringUtils.isNotEmpty(dispense.getLotNumber())) {
                    return dispense.getLotNumber().trim();
                }
            }
        }
        // Pre：主档软回落；NOT_FOUND 不抛 TRACE_NUMBER_NOT_FOUND（对齐门诊无码批 Option A）
        List<String> codes = splitTraceCodes(traceNoRaw);
        if (!codes.isEmpty()) {
            List<TraceNumberIdentityQueryModel> identities =
                traceNumberQueryService.batchResolveTraceIdentityByTraceNos(List.of(codes.get(0)));
            if (!identities.isEmpty()) {
                TraceNumberIdentityQueryModel identity = identities.get(0);
                if (identity != null && StringUtils.isNotEmpty(identity.getLotNumber())) {
                    return identity.getLotNumber().trim();
                }
            }
        }
        throw new BusinessException(
            InpatientPharmacySummaryDispenseConstants.EX_IPS_204,
            "追溯码缺少批号，无法写入主子表");
    }

    /**
     * 拆分追溯码提交串（逗号分隔）；空串不产生条目。
     *
     * @param traceNo 原始串
     * @return 去空白后的码片段列表
     */
    private static List<String> splitTraceCodes(String traceNo) {
        List<String> codes = new ArrayList<>();
        if (StringUtils.isEmpty(traceNo)) {
            return codes;
        }
        for (String part : traceNo.split(GeneralSharedConstants.COMMA)) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                codes.add(trimmed);
            }
        }
        return codes;
    }

    /**
     * 供应行拆零持久量 → 与 {@code unit_code} 同阶的操作量（绑码硬上限用）。
     *
     * <p>{@code item_quantity} 恒为拆零；开 1 盒落库 18 袋时，硬上限须按 1（盒）而非 18，
     * 否则与界面「1盒」及待扫口径不一致。</p>
     *
     * @param supplyLine 供应行
     * @param product    药品目录（可空；无法换算时回落拆零量）
     * @return 操作量（与 unit_code 同阶）
     */
    private BigDecimal resolveSupplyOperationQuantityForTraceCap(
        SupplyRequestModel supplyLine,
        ProductDefinitionDisplayDto product
    ) {
        BigDecimal splitQty = supplyLine.getItemQuantity();
        // 无拆零持久量时绑码上限至少按 1 计
        if (splitQty == null) {
            return BigDecimal.ONE;
        }
        // 缺目录或单位无法换算：回落拆零量
        if (product == null || StringUtils.isEmpty(supplyLine.getUnitCode())) {
            return splitQty;
        }
        String unitCode = supplyLine.getUnitCode().trim();
        // 操作单位已是拆零：操作量=拆零持久量
        if (StringUtils.isNotEmpty(product.getSplitUnitCode())
            && unitCode.equals(product.getSplitUnitCode().trim())) {
            return splitQty;
        }
        // 操作单位是包装：拆零 ÷ 包装比 → 开立盒/件数
        if (StringUtils.isNotEmpty(product.getPackageUnitCode())
            && unitCode.equals(product.getPackageUnitCode().trim())
            && product.getPackageUnitRatio() != null
            && product.getPackageUnitRatio().compareTo(BigDecimal.ZERO) > 0) {
            return splitQty.divide(product.getPackageUnitRatio(), 6, RoundingMode.HALF_UP);
        }
        // 异构：用「1 操作单位 = N 拆零」反推
        MedicationProductUnitConversionSource source =
            ProductDefinitionDisplaySupport.toUnitConversionSource(product);
        BigDecimal perOpSplit = MedicationProductQuantityToSplitUnitConverter.medicationQuantityToSplitUnit(
            source, unitCode, BigDecimal.ONE);
        // 反推倍数非法时仍回落拆零量，避免除零
        if (perOpSplit.compareTo(BigDecimal.ZERO) <= 0) {
            return splitQty;
        }
        return splitQty.divide(perOpSplit, 6, RoundingMode.HALF_UP);
    }

    /**
     * 按发放行 lot+location 合并后扣减库存（与住院逐行发药同族；禁止对 SupplyDelivery 扣库）。
     *
     * <p>有批号走同批 FEFO 拆分扣；无批号走跨批 FEFO。发放行已有货位时传 preferredStoreId 收窄；
     * 扣库后按切片回写 {@code location_store_id}（多货位歧义跳过）。</p>
     *
     * @param dispensersInSubmitOrder 待扣库发放行
     * @param operatorPractitionerId          操作用户 id
     * @param productByMedicationId   药品 id → 产品读模型
     */
    private void applyInventoryDeductionForDispensedLines(
        List<MedicationDispense> dispensersInSubmitOrder,
        Long operatorPractitionerId,
        Map<Long, ProductDefinitionDisplayDto> productByMedicationId) {
        // Gate：无发放行则无需扣库
        if (dispensersInSubmitOrder == null || dispensersInSubmitOrder.isEmpty()) {
            return;
        }
        String sep = String.valueOf(GeneralSharedConstants.PRODUCT_DEFINITION_COMPOSITE_KEY_SEPARATOR);
        Map<String, BigDecimal> mergedAllocateRequiredByKey = new LinkedHashMap<>();
        Map<String, BigDecimal> mergedLotDecreaseByLotKey = new LinkedHashMap<>();
        Map<String, Long> preferredStoreIdByLotKey = new LinkedHashMap<>();
        Map<String, Long> preferredStoreIdByAllocateKey = new LinkedHashMap<>();
        Map<String, Set<Long>> storeIdsByMedLocation = new LinkedHashMap<>();
        // Pre：按批号是否为空合并拆零需求；执行 FIFO 已钉货位则作 preferredStoreId
        for (MedicationDispense dispense : dispensersInSubmitOrder) {
            if (dispense == null) {
                continue;
            }
            ProductDefinitionDisplayDto productRow = productByMedicationId.get(dispense.getMedicationId());
            // 缺目录无法换算；汇总发药对外统一为库管不足提示
            if (productRow == null) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_203,
                    "库存不足，请联系库管");
            }
            BigDecimal businessQty = dispense.getQuantity();
            if (businessQty == null) {
                businessQty = dispense.getDispenseQuantity();
            }
            BigDecimal splitQty = MedicationProductQuantityToSplitUnitConverter.medicationQuantityToSplitUnit(
                ProductDefinitionDisplaySupport.toUnitConversionSource(productRow), dispense.getUnitCode(), businessQty);
            // 有批号：合并到同批键
            if (StringUtils.isNotEmpty(dispense.getLotNumber())) {
                String lotKey = dispense.getMedicationId() + sep + dispense.getLocationId() + sep + dispense.getLotNumber().trim();
                BigDecimal existedLot = mergedLotDecreaseByLotKey.get(lotKey);
                if (existedLot == null) {
                    mergedLotDecreaseByLotKey.put(lotKey, splitQty);
                } else {
                    mergedLotDecreaseByLotKey.put(lotKey, existedLot.add(splitQty));
                }
                if (dispense.getLocationStoreId() != null) {
                    preferredStoreIdByLotKey.putIfAbsent(lotKey, dispense.getLocationStoreId());
                }
            } else {
                // 无批号：合并到库房键
                String allocateKey = TableNameConstants.MED_MEDICATION_DEFINITION + sep
                    + dispense.getMedicationId() + sep + dispense.getLocationId();
                BigDecimal existedAllocate = mergedAllocateRequiredByKey.get(allocateKey);
                if (existedAllocate == null) {
                    mergedAllocateRequiredByKey.put(allocateKey, splitQty);
                } else {
                    mergedAllocateRequiredByKey.put(allocateKey, existedAllocate.add(splitQty));
                }
                if (dispense.getLocationStoreId() != null) {
                    preferredStoreIdByAllocateKey.putIfAbsent(allocateKey, dispense.getLocationStoreId());
                }
            }
        }
        // Cmd：有批号——同批 FEFO 拆分扣
        for (Map.Entry<String, BigDecimal> lotEntry : mergedLotDecreaseByLotKey.entrySet()) {
            String[] lotParts = lotEntry.getKey().split(Pattern.quote(sep), -1);
            // 合并键非法：对外仍提示库管核对
            if (lotParts.length != 3) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_203,
                    "库存不足，请联系库管");
            }
            Long medicationId = Long.parseLong(lotParts[0]);
            Long locationId = Long.parseLong(lotParts[1]);
            String lotNumber = lotParts[2];
            AllocateAndDecreaseCommand lotAllocateCommand = new AllocateAndDecreaseCommand();
            lotAllocateCommand.setOperatorId(operatorPractitionerId);
            AllocateAndDecreaseCommand.AllocateAndDecreaseItemCommand lotAllocateItem =
                new AllocateAndDecreaseCommand.AllocateAndDecreaseItemCommand();
            lotAllocateItem.setItemTable(TableNameConstants.MED_MEDICATION_DEFINITION);
            lotAllocateItem.setItemId(medicationId);
            lotAllocateItem.setLocationId(locationId);
            lotAllocateItem.setLotNumber(lotNumber);
            lotAllocateItem.setRequiredQty(lotEntry.getValue());
            Long preferredStoreId = preferredStoreIdByLotKey.get(lotEntry.getKey());
            if (preferredStoreId != null) {
                lotAllocateItem.setLocationStoreId(preferredStoreId);
            }
            lotAllocateCommand.setItem(lotAllocateItem);
            List<BatchAllocationResult> lotSlices = inventoryItemDomainService.allocateAndDecrease(lotAllocateCommand);
            this.accumulateAllocationStoreIds(storeIdsByMedLocation, medicationId, locationId, lotSlices);
        }
        // Cmd：无批号——跨批号 FEFO
        for (Map.Entry<String, BigDecimal> allocateEntry : mergedAllocateRequiredByKey.entrySet()) {
            String[] allocateParts = allocateEntry.getKey().split(Pattern.quote(sep), -1);
            // 合并键非法：对外仍提示库管核对
            if (allocateParts.length != 3) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_203,
                    "库存不足，请联系库管");
            }
            Long itemId = Long.parseLong(allocateParts[1]);
            Long locationId = Long.parseLong(allocateParts[2]);
            AllocateAndDecreaseCommand allocateCommand = new AllocateAndDecreaseCommand();
            allocateCommand.setOperatorId(operatorPractitionerId);
            AllocateAndDecreaseCommand.AllocateAndDecreaseItemCommand allocateItem =
                new AllocateAndDecreaseCommand.AllocateAndDecreaseItemCommand();
            allocateItem.setItemTable(allocateParts[0]);
            allocateItem.setItemId(itemId);
            allocateItem.setLocationId(locationId);
            allocateItem.setRequiredQty(allocateEntry.getValue());
            Long preferredStoreId = preferredStoreIdByAllocateKey.get(allocateEntry.getKey());
            if (preferredStoreId != null) {
                allocateItem.setLocationStoreId(preferredStoreId);
            }
            allocateCommand.setItem(allocateItem);
            List<BatchAllocationResult> crossLotSlices = inventoryItemDomainService.allocateAndDecrease(allocateCommand);
            this.accumulateAllocationStoreIds(storeIdsByMedLocation, itemId, locationId, crossLotSlices);
        }
        // Asm：FIFO 命中货位回写发放行（多货位歧义跳过；对齐住院逐行发药）
        Map<Long, Long> storeByDispenseId =
            this.resolveDispenseLocationStoreIdsFromAllocation(dispensersInSubmitOrder, storeIdsByMedLocation);
        medicationDispenseDomainService.applyLocationStoreIdsFromAllocation(storeByDispenseId);
    }

    /**
     * 将分配切片上的货位聚合到「药品+库房」键；无货位用 {@link Long#MIN_VALUE} 哨兵。
     *
     * @param storeIdsByMedLocation 聚合表
     * @param medicationId          药品主键
     * @param locationId            库房主键
     * @param slices                FIFO 切片
     */
    private void accumulateAllocationStoreIds(
        Map<String, Set<Long>> storeIdsByMedLocation,
        Long medicationId,
        Long locationId,
        List<BatchAllocationResult> slices) {
        if (storeIdsByMedLocation == null || medicationId == null || locationId == null || slices == null) {
            return;
        }
        String medLocKey = medicationId + "#" + locationId;
        for (BatchAllocationResult slice : slices) {
            if (slice == null) {
                continue;
            }
            Set<Long> storeSet = storeIdsByMedLocation.get(medLocKey);
            if (storeSet == null) {
                storeSet = new HashSet<>();
                storeIdsByMedLocation.put(medLocKey, storeSet);
            }
            if (slice.getLocationStoreId() == null) {
                storeSet.add(Long.MIN_VALUE);
            } else {
                storeSet.add(slice.getLocationStoreId());
            }
        }
    }

    /**
     * 由 FIFO 货位聚合推导发放行货位：同药同库仅单一货位时回写。
     *
     * @param dispenses             本批核发发放行
     * @param storeIdsByMedLocation 「药品#库房」→ 货位集合
     * @return 发放行 id → 货位主键
     */
    private Map<Long, Long> resolveDispenseLocationStoreIdsFromAllocation(
        List<MedicationDispense> dispenses,
        Map<String, Set<Long>> storeIdsByMedLocation) {
        Map<Long, Long> result = new LinkedHashMap<>();
        if (dispenses == null || dispenses.isEmpty() || storeIdsByMedLocation == null || storeIdsByMedLocation.isEmpty()) {
            return result;
        }
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null || dispense.getId() == null
                || dispense.getMedicationId() == null || dispense.getLocationId() == null) {
                continue;
            }
            String medLocKey = dispense.getMedicationId() + "#" + dispense.getLocationId();
            Set<Long> storeSet = storeIdsByMedLocation.get(medLocKey);
            // 无切片或不唯一：不回写，避免跨货位合并扣误标
            if (storeSet == null || storeSet.size() != 1) {
                continue;
            }
            Long only = storeSet.iterator().next();
            if (only != null && only.equals(Long.MIN_VALUE)) {
                result.put(dispense.getId(), null);
            } else {
                result.put(dispense.getId(), only);
            }
        }
        return result;
    }

    /**
     * 摆药按患者扫码：写入已核发发放行并按行数量记 OUT。
     *
     * <p>同一药品要么每个患者行都扫，要么都不扫（改走供应行）。混扫会漏扣或双扣，直接拦下。</p>
     *
     * @param summaryNo 汇总单号
     * @param patientTraceLines 患者行码
     * @param operatorId 操作人
     * @param productByMedicationId 药品投影
     * @return 已按患者行完整出库的药品 id，供应行 OUT 须跳过
     */
    private Set<Long> persistPatientTraceLinesAndRecordOut(
        String summaryNo,
        List<SummaryPatientTraceLineSubmitDto> patientTraceLines,
        Long operatorId,
        Map<Long, ProductDefinitionDisplayDto> productByMedicationId) {
        Set<Long> coveredMedicationIds = new HashSet<>();
        if (patientTraceLines == null || patientTraceLines.isEmpty()) {
            return coveredMedicationIds;
        }
        Map<Long, String> traceByDispenseId = new HashMap<>();
        for (SummaryPatientTraceLineSubmitDto line : patientTraceLines) {
            if (line == null || line.getDispenseId() == null) {
                continue;
            }
            if (StringUtils.isEmpty(line.getTraceNo())) {
                continue;
            }
            traceByDispenseId.put(line.getDispenseId(), line.getTraceNo().trim());
        }
        if (traceByDispenseId.isEmpty()) {
            return coveredMedicationIds;
        }
        List<MedicationDispenseSummaryItemQueryModel> summaryRows =
            medicationDispenseQueryService.listMedicationDispensesBySummaryNo(summaryNo);
        List<Long> summaryDispenseIds = new ArrayList<>();
        for (MedicationDispenseSummaryItemQueryModel summaryRow : summaryRows) {
            if (summaryRow != null && summaryRow.getId() != null) {
                summaryDispenseIds.add(summaryRow.getId());
            }
        }
        List<MedicationDispense> dispenses =
            medicationDispenseQueryService.listMedicationDispensesByIds(summaryDispenseIds);
        Map<Long, MedicationDispense> byId = new HashMap<>();
        Map<Long, List<MedicationDispense>> byMedicationId = new HashMap<>();
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null || dispense.getId() == null) {
                continue;
            }
            if (MedicationDispenseType.REFUND.equals(dispense.getDispenseEnum())) {
                continue;
            }
            if (!DispenseStatus.COMPLETED.equals(dispense.getStatusEnum())) {
                continue;
            }
            byId.put(dispense.getId(), dispense);
            if (dispense.getMedicationId() == null) {
                continue;
            }
            List<MedicationDispense> bucket = byMedicationId.get(dispense.getMedicationId());
            if (bucket == null) {
                bucket = new ArrayList<>();
                byMedicationId.put(dispense.getMedicationId(), bucket);
            }
            bucket.add(dispense);
        }
        Set<Long> touchedMedicationIds = new HashSet<>();
        for (Map.Entry<Long, String> entry : traceByDispenseId.entrySet()) {
            MedicationDispense row = byId.get(entry.getKey());
            if (row == null) {
                throw new BusinessException(
                    InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                    "摆药扫码的发放行不属于当前汇总单");
            }
            if (row.getMedicationId() != null) {
                touchedMedicationIds.add(row.getMedicationId());
            }
        }
        for (Long medicationId : touchedMedicationIds) {
            List<MedicationDispense> siblings = byMedicationId.get(medicationId);
            if (siblings == null) {
                continue;
            }
            for (MedicationDispense sibling : siblings) {
                if (!traceByDispenseId.containsKey(sibling.getId())) {
                    throw new BusinessException(
                        InpatientPharmacySummaryDispenseConstants.EX_IPS_205,
                        "同一药品须给每个患者都扫上追溯码，或改扫汇总行");
                }
            }
            coveredMedicationIds.add(medicationId);
        }
        List<AssignTraceNoToCompletedDispenseCommand.Item> assignItems = new ArrayList<>();
        List<MedicationDispense> tracedRows = new ArrayList<>();
        for (Map.Entry<Long, String> entry : traceByDispenseId.entrySet()) {
            MedicationDispense row = byId.get(entry.getKey());
            if (row == null) {
                continue;
            }
            row.applyTraceNoOnly(entry.getValue());
            AssignTraceNoToCompletedDispenseCommand.Item assignItem =
                new AssignTraceNoToCompletedDispenseCommand.Item();
            assignItem.setId(row.getId());
            assignItem.setTraceNo(entry.getValue());
            assignItems.add(assignItem);
            tracedRows.add(row);
        }
        if (assignItems.isEmpty()) {
            return coveredMedicationIds;
        }
        AssignTraceNoToCompletedDispenseCommand assignCommand = new AssignTraceNoToCompletedDispenseCommand();
        assignCommand.setOperatorId(operatorId);
        assignCommand.setItems(assignItems);
        // Cmd：只写患者行 trace_no，OUT 由本方法按行数量另记
        medicationDispenseDomainService.assignTraceNoToCompletedDispense(assignCommand);
        traceNumberDispenseTraceOrchestrator.recordDispenseOutLines(
            tracedRows, operatorId, productByMedicationId);
        return coveredMedicationIds;
    }
}
