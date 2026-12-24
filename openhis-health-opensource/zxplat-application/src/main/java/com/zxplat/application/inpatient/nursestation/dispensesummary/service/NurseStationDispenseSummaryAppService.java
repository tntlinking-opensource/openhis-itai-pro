/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.dispensesummary.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToEmpty;

import com.zxplat.application.shared.validator.CurrentManagedOrganizationIdsResolver;
import com.zxplat.application.shared.validator.CurrentManagedWardLocationIdsResolver;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.application.inpatient.nursestation.dispensesummary.assembler.NurseStationDispenseSummaryListAssembler;
import com.zxplat.application.inpatient.nursestation.dispensesummary.assembler.NurseStationDispenseSummaryWriteAssembler;
import com.zxplat.application.inpatient.nursestation.dispensesummary.assembler.NurseStationDispenseSummaryWriteAssembler.SummaryMergeGroup;
import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.CreateMedicationSummaryDispenseItemDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.NurseStationDispenseSummaryPatientGroupDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.NurseStationDispenseSummaryPatientPickupGroupDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.NurseStationDispenseSummarySlipHeaderDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.NurseStationDispenseSummarySlipLineDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.mapper.NurseStationDispenseSummaryMapper;
import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.NurseStationCancelExecuteReturnPatientGroupDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.CancelMedicationSummaryRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.CreateMedicationSummaryRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.GetMedicationSummarySlipDetailRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.GetMedicationSummarySlipPatientDetailRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.ListCancelExecuteReturnMedicineLinesRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.PageMedicationSummarySlipHeadersRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.PagePendingDispenseSummaryLinesRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.SubmitMedicationSummaryRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.response.CancelMedicationSummaryResponse;
import com.zxplat.application.inpatient.nursestation.dispensesummary.response.CreateMedicationSummaryResponse;
import com.zxplat.application.inpatient.nursestation.dispensesummary.response.GetMedicationSummarySlipDetailResponse;
import com.zxplat.application.inpatient.nursestation.dispensesummary.response.GetMedicationSummarySlipPatientDetailResponse;
import com.zxplat.application.inpatient.nursestation.dispensesummary.response.ListCancelExecuteReturnMedicineLinesResponse;
import com.zxplat.application.inpatient.nursestation.dispensesummary.response.PageMedicationSummarySlipHeadersResponse;
import com.zxplat.application.inpatient.nursestation.dispensesummary.response.PagePendingDispenseSummaryLinesResponse;
import com.zxplat.application.inpatient.nursestation.dispensesummary.response.SubmitMedicationSummaryResponse;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.application.shared.nursestation.InpatientNurseStationAnesthesiaApplyScopeSupport;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationOrgScopeSupport;
import com.zxplat.application.inpatient.surgeryworkstation.constants.InpatientSurgeryWorkstationConstants;
import com.zxplat.application.inpatient.pharmacy.dispense.support.InpatientMedicationDispenseChargePricingLoader;
import com.zxplat.application.inpatient.pharmacy.summarydispense.support.MedicationSummaryApplicantDepartmentResolver;
import com.zxplat.application.inpatient.pharmacy.summarydispense.support.MedicationSummarySlipLoader;
import com.zxplat.application.shared.option.FrequencyOptionLoader;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.pharmacy.MedicationDispenseLotReconcileSupport;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.clinical.procedure.entity.Procedure;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationdispense.command.SummarizeMedicationDispensesCommand;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.query.MedicationDispensePickupPendingPageQuery;
import com.zxplat.domain.medication.medicationdispense.queries.model.MedicationDispensePickupPendingQueryModel;
import com.zxplat.domain.medication.medicationdispense.queries.model.MedicationDispenseSummaryItemQueryModel;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseDomainService;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.medication.medicationrequest.entity.MedicationRequest;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.EventStatus;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import com.zxplat.domain.share.enums.SupplyStatus;
import com.zxplat.domain.share.enums.SupplyType;
import com.zxplat.domain.share.enums.TherapyType;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.workflow.supplyrequest.queries.SupplyByBusNoBatchQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.SupplyByBusNoQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.SupplyRequestDocumentListQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.model.MedicationSummarySlipLineQueryModel;
import com.zxplat.domain.workflow.supplyrequest.queries.model.MedicationSummarySlipQueryModel;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestModel;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestDomainService;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.time.LocalDateTime;

/**
 * 住院护士站汇总领药应用服务（AS-IP-NUR-010，IF-IP-SUM-01～05、08～10）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li><b>IF-IP-SUM-01</b>：待汇总明细分页 + 就诊/医嘱/时间点分组展示（排除出院带药，**BR-IP-SUM-016**；
 *       不可拆口服长嘱执行已整包装落一行，列表按截止过滤即可）</li>
 *   <li><b>IF-IP-SUM-02/03/10</b>：汇总单/退药可见性按<strong>制单科室</strong>对齐——护士站：管辖病区就诊 ∩
 *       制单科室∈病区上级挂靠科室（或当前登录科室）；麻醉站：登录科室=制单科室；不写死科室名/AA</li>
 *   <li><b>IF-IP-SUM-09</b>：摆药单查询（按患者分组，同 medReqId 合并数量）</li>
 *   <li><b>IF-IP-SUM-10</b>：按患者只读查看<strong>取消执行</strong>产生的退药单（REFUND + CANCEL Procedure；
 *       不含药房确认写；写路径仍在 **AS-IP-NUR-012** / **AS-IP-PHA-003**）</li>
 *   <li><b>IF-IP-SUM-04</b>：按药房拆单、itemId+单价合并、拆零写 SupplyRequest + 发放行 SUMMARIZED；
 *       <strong>同事务自动</strong> {@code submitApproval}→{@code APPROVAL}（无需再点发送）；拒绝出院带药</li>
 *   <li><b>IF-IP-SUM-05</b>：保留补发入口（历史 {@code PENDING_APPROVAL} 草稿）；新品自动发送后一般无需再调</li>
 *   <li><b>IF-IP-SUM-08</b>：护士撤回——待发送：释放发放行 + 逻辑删除 Supply；已发送（{@code APPROVAL}）：
 *       与药房驳回同构（{@code rejectRequest} + 释放发放行），可回明细重汇总</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar} →
 * {@code POST /api/app/nurseStationDispenseSummary/{methodName}}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NurseStationDispenseSummaryAppService {

    /** 写路径操作人门控（B.6.1）。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;
    /** 手麻科室管辖（麻醉工作站发退药可见性旁路）。 */
    private final SurgeryAnesthWorkstationOrgScopeSupport surgeryAnesthWorkstationOrgScopeSupport;
    /** 护士站管辖病区收窄（BR-IP-SUM-001）。 */
    private final CurrentManagedWardLocationIdsResolver managedWardLocationIdsResolver;
    /** 当前登录科室（汇总领药单申领科室）。 */
    private final CurrentManagedOrganizationIdsResolver managedOrganizationIdsResolver;
    /** 科室名称。 */
    private final OrganizationQueryService organizationQueryService;
    /** 分页窗口 Gate（pageNo/pageSize 必填 IF）。 */
    private final PageWindowGate pageWindowGate;
    /** 住院就诊上下文批量加载。 */
    private final EncounterContextReader EncounterContextReader;
    /** 就诊读侧：按病区 WARD 轨迹反查 encounterId（IF-IP-SUM-02 管辖门控）。 */
    private final EncounterQueryService encounterQueryService;
    /** 药品申请执行列表（medReq 预解析）。 */
    private final MedicationRequestQueryService medicationRequestQueryService;
    /** 麻醉申请范围：默认排除麻醉药品；勾选后仅麻醉申请药品。 */
    private final InpatientNurseStationAnesthesiaApplyScopeSupport anesthesiaApplyScopeSupport;
    /** 发放读侧（待汇总分页、写前强加载）。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    /** 发放写侧（summarizeMedicationDispenses）。 */
    private final MedicationDispenseDomainService medicationDispenseDomainService;
    /** 发放 ↔ 待结算账单只读协作（B.6.1.3）。 */
    private final InpatientMedicationDispenseChargePricingLoader inpatientMedicationDispenseChargePricingLoader;
    /** 汇总单头 SupplyRequest + SupplyDelivery 读编排（B.6.1.3）。 */
    private final MedicationSummarySlipLoader medicationSummarySlipLoader;
    /** 申领科室历史回落：病区主挂靠科室名（无 consumingOrganizationId 时）。 */
    private final MedicationSummaryApplicantDepartmentResolver medicationSummaryApplicantDepartmentResolver;
    /** Supply 读侧（汇总单头/明细、busNo 回读）。 */
    private final SupplyRequestQueryService supplyRequestQueryService;
    /** Supply 写侧（createSummarySupplyRequest / submitApproval / removeByBusNo）。 */
    private final SupplyRequestDomainService supplyRequestDomainService;
    /** 位置名称展示。 */
    private final LocationQueryService locationQueryService;
    /** 执行记录批量读（领药时间列 recorded_time / 取消执行 CANCEL）。 */
    private final ProcedureQueryService procedureQueryService;
    /** 收费明细只读（退药总价回显，含软删）。 */
    private final ChargeItemQueryService chargeItemQueryService;
    /** 医务人员姓名（取消执行人）。 */
    private final PractitionerQueryService practitionerQueryService;
    /** 药品目录批量读侧（展示 + unitBands）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    /** 用法等术语码表。 */
    private final TerminologyOptionLoader terminologyOptionLoader;
    /** 频次主数据码表。 */
    private final FrequencyOptionLoader frequencyOptionLoader;
    /** Request/Query/Command/Response 映射。 */
    private final NurseStationDispenseSummaryMapper nurseStationDispenseSummaryMapper;
    /** 待汇总/汇总 Tab 列表分组装配。 */
    private final NurseStationDispenseSummaryListAssembler nurseStationDispenseSummaryListAssembler;
    /** 写路径分组合并与拆零数量换算。 */
    private final NurseStationDispenseSummaryWriteAssembler nurseStationDispenseSummaryWriteAssembler;
    /** 汇总前批号同批净可用对账（GAP-EXE-011）。 */
    private final MedicationDispenseLotReconcileSupport medicationDispenseLotReconcileSupport;

    /**
     * IF-IP-SUM-01：分页查询待汇总明细。
     *
     * @param request 多选就诊、中西药 Tab、长临、截止时间
     * @return 分页壳 + 按就诊分组明细
     */
    public PagePendingDispenseSummaryLinesResponse pagePendingDispenseSummaryLines(
        PagePendingDispenseSummaryLinesRequest request) {
        try {
            // Gate ①：encounterIds、medicineCategoryTab、therapyFilter、pageNo/pageSize
            this.assertPendingLinesRequestGate(request);
            pageWindowGate.requirePositivePageWindow(
                request,
                InpatientNurseStationConstants.EX_IP_SUM_101,
                "请先选择患者或无权访问");
            List<Long> requestedEncounterIds = this.distinctIds(request.getEncounterIds());
            // Gate ②③：护士病区或手麻科室可见 encounter（BR-IP-SUM-001 / 麻醉站旁路）
            List<InpatientEncounterContextQueryModel> visibleRows =
                this.listVisibleEncounterRowsForDispenseSummary(
                    requestedEncounterIds, request.getSurgeryAnesthWorkstationScope());
            List<Long> visibleEncounterIds = this.retainRequestedVisibleEncounterIds(requestedEncounterIds, visibleRows);
            if (visibleEncounterIds.isEmpty()) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_101,
                    "请先选择患者或无权访问");
            }
            Map<Long, InpatientEncounterContextQueryModel> encounterById =
                this.indexEncounters(visibleRows, visibleEncounterIds);
            // Pre ④：护士站执行药嘱列表（VERIFIED + STOPPED）
            String therapyEnum = nurseStationDispenseSummaryMapper.resolveTherapyEnum(request.getTherapyFilter());
            List<MedicationRequestListQueryModel> executeOrders =
                medicationRequestQueryService.listInpatientNurseStationExecuteOrders(visibleEncounterIds, therapyEnum);
            // Pre ⑤：按 tcmFlag 收窄 medReqIds，并剔除出院带药（BR-IP-SUM-016）
            List<Long> resolvedMedReqIds = nurseStationDispenseSummaryListAssembler.resolveMedReqIds(
                executeOrders, request.getMedicineCategoryTab());
            Map<Long, MedicationRequestListQueryModel> medReqById = this.indexMedReqById(executeOrders);
            // Pre ⑤b：麻醉申请范围——仅 AA 前缀；默认排除，勾选后仅保留
            resolvedMedReqIds = anesthesiaApplyScopeSupport.filterMedReqIdsByAnesthesiaApplyScope(
                resolvedMedReqIds, medReqById, request.getAnesthesiaApplyOnly());
            // Pre ⑥⑦：域分页待汇总发放行（默认可拆：planned ≤ queryDeadline）
            Page<MedicationDispensePickupPendingQueryModel> page =
                medicationDispenseQueryService.pageMedicationDispensePickupPending(
                    nurseStationDispenseSummaryMapper.toPickupPendingPageQuery(
                        request, visibleEncounterIds, resolvedMedReqIds));
            // Pre ⑦b：跨聚合只读回填账单单价（PENDING_SETTLEMENT）
            inpatientMedicationDispenseChargePricingLoader.applyPendingSettlementUnitPricesToPickupPendingRows(
                page.getContent());
            // Pre ⑧：药品展示批量加载（执行已按整包装落一行时，列表仅截止过滤，不再整盒展多点补齐）
            Map<String, ProductDefinitionDisplayDto> productByKey =
                productDefinitionDisplayTerminologyAssembler.loadAsMap(
                    this.collectProductLookupsFromPendingLines(page.getContent(), List.of()));
            // Pre ⑨：药房展示批量加载
            Set<Long> locationIds = this.collectLocationIdsFromPendingPage(page);
            Map<Long, Location> locationById = nurseStationDispenseSummaryListAssembler.indexLocations(
                this.loadLocations(locationIds));
            // Pre ⑨b：批量挂接 Procedure.recorded_time（领药时间列展示；勾选仍锚 plannedDispenseTime）
            Map<Long, LocalDateTime> recordedTimeByProcedureId =
                this.indexRecordedTimeByProcedureIdFromPendingPage(page);
            // Asm ⑩：就诊→医嘱→时间点分组
            List<NurseStationDispenseSummaryPatientGroupDto> groups =
                nurseStationDispenseSummaryListAssembler.buildPatientGroups(
                    page, medReqById, productByKey, encounterById, locationById, recordedTimeByProcedureId);
            // Asm ⑪：分页响应
            return nurseStationDispenseSummaryMapper.toPagePendingDispenseSummaryLinesResponse(page, groups);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("pagePendingDispenseSummaryLines failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_102,
                "加载失败，请稍后重试");
        }
    }

    /**
     * IF-IP-SUM-10：按患者查询取消执行产生的退药清单（只读）。
     *
     * <p>口径（**BR-IP-SUM-019**）：仅 {@code dispense_enum=REFUND} 且状态为待退/已退、
     * 且 {@code procedure_id} 挂接 {@link EventStatus#CANCEL} 的发放行——即 **AS-IP-NUR-012**
     * 取消已核发执行写出的退药单。不展示药房确认按钮（确认仍在 **AS-IP-PHA-003**）。</p>
     *
     * <p>时段按 CANCEL Procedure {@code recorded_time}（缺省回落 {@code occurrence_time}）；
     * 两端空则默认当天。</p>
     *
     * @param request 已选就诊 + 中西药 Tab + 可选取消执行时段
     * @return 按就诊分组的退药行
     */
    public ListCancelExecuteReturnMedicineLinesResponse listCancelExecuteReturnMedicineLines(
        ListCancelExecuteReturnMedicineLinesRequest request) {
        try {
            // Gate：须选就诊且中西药 Tab 合法（EX-IP-SUM-101）
            this.assertCancelExecuteReturnLinesRequestGate(request);
            // Pre：取消执行时段缺省当天，避免无界拉全量退药行
            this.applyDefaultCancelExecuteReturnOccurrenceWindow(request);
            // Gate：管辖病区或手麻科室可见 encounter（BR-IP-SUM-001 / 麻醉站旁路）
            List<Long> requestedEncounterIds = this.distinctIds(request.getEncounterIds());
            List<InpatientEncounterContextQueryModel> visibleRows =
                this.listVisibleEncounterRowsForDispenseSummary(
                    requestedEncounterIds, request.getSurgeryAnesthWorkstationScope());
            List<Long> visibleEncounterIds = this.retainRequestedVisibleEncounterIds(requestedEncounterIds, visibleRows);
            if (visibleEncounterIds.isEmpty()) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_101,
                    "请先选择患者或无权访问");
            }
            Map<Long, InpatientEncounterContextQueryModel> encounterById =
                this.indexEncounters(visibleRows, visibleEncounterIds);
            // Pre：域侧收敛 REFUND + 待退/已退 + procedure_id 非空
            List<MedicationDispense> refundCandidates =
                medicationDispenseQueryService.listCancelExecuteRefundDispensesByEncounterIds(visibleEncounterIds);
            // Pre：仅保留挂接 CANCEL 执行终态的行（排除非取消执行路径）
            Map<Long, Procedure> cancelProcedureById = new HashMap<>();
            List<MedicationDispense> cancelExecuteRefunds =
                this.retainCancelProcedureRefundDispenses(refundCandidates, cancelProcedureById);
            // Pre：按取消执行时段收窄（recorded_time，缺省 occurrence_time）
            List<MedicationDispense> timeFiltered = this.filterRefundDispensesByCancelTimeWindow(
                cancelExecuteRefunds, cancelProcedureById, request.getStartDate(), request.getEndDate());
            // Pre：按中西药 Tab 收窄（对齐药嘱 tcmFlag）
            List<MedicationDispense> categoryFiltered =
                this.filterRefundDispensesByMedicineCategory(timeFiltered, request.getMedicineCategoryTab());
            // Pre：退药按执行科室对齐制单门控（CANCEL.orgId；护士站病区上级/登录，麻醉站登录）
            List<MedicationDispense> scopeFiltered =
                this.filterRefundDispensesByApplicantOrganizationScope(
                    categoryFiltered,
                    cancelProcedureById,
                    request.getSurgeryAnesthWorkstationScope());
            // Pre：药品目录 + 药房 + 取消执行人姓名 + 原账单总价
            Map<String, ProductDefinitionDisplayDto> productByKey =
                productDefinitionDisplayTerminologyAssembler.loadAsMap(
                    this.collectProductLookupsFromDispenses(scopeFiltered));
            Set<Long> locationIds = this.collectLocationIdsFromDispenses(scopeFiltered);
            Map<Long, Location> locationById = nurseStationDispenseSummaryListAssembler.indexLocations(
                this.loadLocations(locationIds));
            Map<Long, String> cancelOperatorNameById =
                this.indexCancelOperatorNames(cancelProcedureById, scopeFiltered);
            Map<Long, BigDecimal> totalPriceByDispenseId =
                this.mapCancelExecuteReturnTotalPriceByRefundDispenseId(scopeFiltered, cancelProcedureById);
            // Asm：按就诊（单患者）分组
            List<NurseStationCancelExecuteReturnPatientGroupDto> groups =
                nurseStationDispenseSummaryListAssembler.buildCancelExecuteReturnPatientGroups(
                    scopeFiltered,
                    encounterById,
                    productByKey,
                    locationById,
                    cancelProcedureById,
                    cancelOperatorNameById,
                    totalPriceByDispenseId);
            ListCancelExecuteReturnMedicineLinesResponse response =
                new ListCancelExecuteReturnMedicineLinesResponse();
            response.setPatientGroups(groups);
            return response;
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("listCancelExecuteReturnMedicineLines failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_102,
                "加载失败，请稍后重试");
        }
    }

    /**
     * IF-IP-SUM-02：分页查询汇总单头。
     *
     * <p>仅返回发放行就诊落在当前操作者<strong>管辖病区</strong>内的汇总单（BR-IP-SUM-001）；
     * 时段按<strong>制单日</strong>{@code occurrence_time}（含未发送），两端空则默认当天。</p>
     *
     * <p>性能路径：先按时段/药房/关键字取 type 27 候选单号，再与管辖病区求交写入 {@code busNoIn}，
     * 禁止先扫全病区历史就诊再建全量白名单。</p>
     *
     * @param request 药房、制单时段、关键字、分页
     * @return 汇总单头分页
     */
    public PageMedicationSummarySlipHeadersResponse pageMedicationSummarySlipHeaders(
        PageMedicationSummarySlipHeadersRequest request) {
        try {
            // Gate：分页窗口必填，避免无界扫表
            pageWindowGate.requirePositivePageWindow(
                request,
                InpatientNurseStationConstants.EX_IP_SUM_102,
                "加载失败，请稍后重试");
            // Pre：制单时段缺省当天（00:00:00～23:59:59），含未发送单
            this.applyDefaultSummaryListOccurrenceWindow(request);
            // Pre：仅当前端显式指定药房时收窄 purposeLocationIds
            List<Long> purposeLocationIds = this.resolveSummaryPurposeLocationIds(request);
            // Pre：时段内 type 27 候选单号（尚无病区门控；有硬上限；已按 apply_time 降序）
            SupplyRequestDocumentListQuery candidateQuery =
                nurseStationDispenseSummaryMapper.toSupplyRequestDocumentListQuery(request, purposeLocationIds);
            List<String> candidatesInWindow = supplyRequestQueryService.listAllDistinctBusNos(
                candidateQuery, InpatientNurseStationConstants.SUMMARY_LIST_CANDIDATE_BUS_NO_MAX);
            // 时段内全院无汇总单：直接空页，禁止回落无时段扫全量
            if (candidatesInWindow.isEmpty()) {
                return nurseStationDispenseSummaryMapper.toPageMedicationSummarySlipHeadersResponse(
                    Page.empty(), new ArrayList<>());
            }
            // Pre：候选单号 ∩ 制单科室门控（护士站：病区上级挂靠/登录；麻醉站：登录=制单）
            List<String> visibleSummaryNos;
            if (Boolean.TRUE.equals(request.getSurgeryAnesthWorkstationScope())) {
                // 麻醉站：未选患者时禁止回落护士病区（否则无病区岗会空页/误扫）
                if (request.getEncounterIds() == null || request.getEncounterIds().isEmpty()) {
                    visibleSummaryNos = List.of();
                } else {
                    // 选中患者发放行收窄后，制单科室须等于当前登录科室
                    visibleSummaryNos = this.retainSummaryNosVisibleUnderEncounterIds(
                        candidatesInWindow, this.distinctIds(request.getEncounterIds()));
                    visibleSummaryNos = this.retainSummaryNosVisibleUnderLoginOrganization(visibleSummaryNos);
                }
            } else {
                // 护士站：先按管辖病区就诊收窄，再按病区上级挂靠科室（≠制单则丢，如麻醉室）
                visibleSummaryNos = this.retainSummaryNosVisibleUnderManagedWards(candidatesInWindow);
                visibleSummaryNos = this.retainSummaryNosVisibleUnderNurseWardOrganizations(visibleSummaryNos);
            }
            // 可见范围无命中：空页，禁止回落全院 type 27
            if (visibleSummaryNos.isEmpty()) {
                return nurseStationDispenseSummaryMapper.toPageMedicationSummarySlipHeadersResponse(
                    Page.empty(), new ArrayList<>());
            }
            // Pre：在已过滤单号上内存分页，免二次 countDistinct + 大 IN 扫描
            int pageNo = request.getPageNo().intValue();
            int pageSize = request.getPageSize().intValue();
            int fromIndex = (pageNo - 1) * pageSize;
            long total = visibleSummaryNos.size();
            List<String> pageBusNos;
            if (fromIndex >= visibleSummaryNos.size()) {
                pageBusNos = List.of();
            } else {
                int toIndex = fromIndex + pageSize;
                if (toIndex > visibleSummaryNos.size()) {
                    toIndex = visibleSummaryNos.size();
                }
                pageBusNos = visibleSummaryNos.subList(fromIndex, toIndex);
            }
            // Pre：仅装载当前页单头明细（制单时段仍下推）
            SupplyRequestDocumentListQuery listQuery = nurseStationDispenseSummaryMapper.toSupplyRequestDocumentListQuery(
                request, purposeLocationIds);
            List<MedicationSummarySlipQueryModel> pageModels =
                medicationSummarySlipLoader.listMedicationSummarySlipsByBusNos(listQuery, pageBusNos);
            Page<MedicationSummarySlipQueryModel> page = new PageImpl<>(
                pageModels,
                PageRequest.of(pageNo - 1, pageSize),
                total);
            // Asm：单头 DTO + 药房/人员展示名
            List<NurseStationDispenseSummarySlipHeaderDto> rows =
                nurseStationDispenseSummaryMapper.toSlipHeaderDtos(page);
            // Asm：列表回填申领科室（申请方登录科室，BR-IP-SUM-020；仅当前页）
            this.enrichSlipHeadersApplicantDepartment(rows);
            // Asm：分页响应壳
            return nurseStationDispenseSummaryMapper.toPageMedicationSummarySlipHeadersResponse(page, rows);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            // 非业务异常统一包装，避免把堆栈文案抛到护士站
            log.error("pageMedicationSummarySlipHeaders failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_102,
                "加载失败，请稍后重试");
        }
    }

    /**
     * IF-IP-SUM-03：查询汇总单合并明细。
     *
     * @param request summaryNo
     * @return 单头 + 合并明细（无批号）
     */
    public GetMedicationSummarySlipDetailResponse getMedicationSummarySlipDetail(
        GetMedicationSummarySlipDetailRequest request) {
        try {
            // Gate ①：summaryNo 非空
            if (request == null || StringUtils.isEmpty(request.getSummaryNo())) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_103,
                    "汇总单不存在或已失效，请刷新");
            }
            String summaryNo = request.getSummaryNo().trim();
            // Gate ②：护士站管辖病区（且排除 AA）；麻醉站按当前登录科室旁路（与 IF-02 同口径）
            this.assertSummaryNoReadable(summaryNo, request.getSurgeryAnesthWorkstationScope());
            // Pre ③：合并明细行
            List<MedicationSummarySlipLineQueryModel> domainLines =
                supplyRequestQueryService.listMedicationSummarySlipLinesByBusNo(summaryNo);
            if (domainLines.isEmpty()) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_103,
                    "汇总单不存在或已失效，请刷新");
            }
            // Pre ③b：跨聚合只读累加单价/总价（BR-IP-SUM-009）
            inpatientMedicationDispenseChargePricingLoader.enrichSummarySlipLineChargePricing(summaryNo, domainLines);
            // Pre ④：单头（复用 IF-02 装配）+ 申领科室（申请方登录科室，BR-IP-SUM-020）
            NurseStationDispenseSummarySlipHeaderDto header = this.loadSlipHeaderBySummaryNo(summaryNo);
            this.enrichSlipHeaderApplicantDepartment(header, summaryNo);
            // Pre：登录科室名与申领科室同源回填（打印/详情并存字段）
            header.setRequestingDepartmentName(header.getApplicantDepartmentName());
            // Pre ④：药品展示批量加载
            Map<String, ProductDefinitionDisplayDto> productByKey =
                productDefinitionDisplayTerminologyAssembler.loadAsMap(this.collectProductLookupsFromSlipLines(domainLines));
            // Asm ⑤：合并行 DTO（按拼音首字母序，BR-IP-SUM-020）
            List<NurseStationDispenseSummarySlipLineDto> lines =
                nurseStationDispenseSummaryListAssembler.buildSlipLineDtos(domainLines, productByKey);
            // Asm ⑥：详情响应
            return nurseStationDispenseSummaryMapper.toGetMedicationSummarySlipDetailResponse(summaryNo, header, lines);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("getMedicationSummarySlipDetail failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_102,
                "加载失败，请稍后重试");
        }
    }

    /**
     * IF-IP-SUM-09：查询汇总单摆药明细（按患者分组，同 medReqId 合并数量）。
     *
     * <p>与 IF-IP-SUM-03 的差异：03 按药品+单价合并看整单领药量；本接口回答「这张汇总单领回来的药分别给了哪些患者」，
     * 数量展示口径与 03 一致（{@code displayQuantityText} 操作/行单位直显，BR-IP-SUM-015）。</p>
     *
     * @param request summaryNo
     * @return 单头 + 患者分组摆药行
     */
    public GetMedicationSummarySlipPatientDetailResponse getMedicationSummarySlipPatientDetail(
        GetMedicationSummarySlipPatientDetailRequest request) {
        try {
            // Gate ①：summaryNo 非空
            if (request == null || StringUtils.isEmpty(request.getSummaryNo())) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_103,
                    "汇总单不存在或已失效，请刷新");
            }
            String summaryNo = request.getSummaryNo().trim();
            // Gate ②：护士站管辖病区（且排除 AA）；麻醉站按当前登录科室旁路（与 IF-03 / IF-02 同口径）
            this.assertSummaryNoReadable(summaryNo, request.getSurgeryAnesthWorkstationScope());
            // Pre ③：汇总单号下发放行（含 medReqId / 剂量用法频次）
            List<MedicationDispenseSummaryItemQueryModel> dispenseRows =
                medicationDispenseQueryService.listMedicationDispensesBySummaryNo(summaryNo);
            if (dispenseRows.isEmpty()) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_103,
                    "汇总单不存在或已失效，请刷新");
            }
            // Pre ④：单头（复用 IF-02 装配；顺带校验 type 27 单仍存在）+ 申领科室（申请方登录科室）
            NurseStationDispenseSummarySlipHeaderDto header = this.loadSlipHeaderBySummaryNo(summaryNo);
            this.enrichSlipHeaderApplicantDepartment(header, summaryNo);
            // Pre ④：就诊上下文（床号/姓名）+ 病房（房间）名
            List<Long> encounterIds = this.collectEncounterIdsFromSummaryItems(dispenseRows);
            Map<Long, InpatientEncounterContextQueryModel> encounterById =
                this.loadEncounterContextByIds(encounterIds);
            Map<Long, String> houseNameByEncounterId = this.resolveHouseNameByEncounterId(encounterById);
            // Pre ⑤：药品申请（剂量/用法/频次真源；发放行常未落这些字段）
            Map<Long, MedicationRequestListQueryModel> medReqById =
                this.indexMedReqById(medicationRequestQueryService.listMedicationRequestListModelsByIds(
                    this.collectMedReqIdsFromSummaryItems(dispenseRows)));
            // Pre ⑥：药品展示 + 用法/频次/剂量单位码表
            Map<String, ProductDefinitionDisplayDto> productByKey =
                productDefinitionDisplayTerminologyAssembler.loadAsMap(
                    this.collectProductLookupsFromSummaryItems(dispenseRows));
            Map<String, String> methodLabelByCode =
                terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.METHOD_CODE);
            Map<String, String> rateLabelByCode = frequencyOptionLoader.buildRateLabelMap();
            Map<String, String> doseUnitLabelByCode =
                terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.DOSE_UNIT);
            // Asm ⑦：按患者 + medReqId 合并，回填剂量用法频次与病房床号
            List<NurseStationDispenseSummaryPatientPickupGroupDto> patientGroups =
                nurseStationDispenseSummaryListAssembler.buildPatientPickupGroups(
                    dispenseRows,
                    productByKey,
                    encounterById,
                    houseNameByEncounterId,
                    medReqById,
                    methodLabelByCode,
                    rateLabelByCode,
                    doseUnitLabelByCode);
            // Asm ⑧：响应
            return nurseStationDispenseSummaryMapper.toGetMedicationSummarySlipPatientDetailResponse(
                summaryNo, header, patientGroups);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("getMedicationSummarySlipPatientDetail failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_102,
                "加载失败，请稍后重试");
        }
    }

    /**
     * IF-IP-SUM-04：汇总领药并同事务自动发送（建单 PENDING_APPROVAL → submitApproval → APPROVAL；BR-IP-SUM-012）。
     *
     * @param request 勾选发放行
     * @return 已发送汇总单号列表
     */
    public CreateMedicationSummaryResponse createMedicationSummary(CreateMedicationSummaryRequest request) {
        // Gate ①：dispenseItems 1～500
        this.assertCreateSummaryRequestGate(request);
        // Gate ②：各 encounterId 可见性（护士病区或手麻旁路）
        List<Long> encounterIds = this.collectEncounterIdsFromWriteRequest(request);
        this.requireVisibleEncounters(encounterIds, request.getSurgeryAnesthWorkstationScope());
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            InpatientNurseStationConstants.EX_IP_SUM_204,
            "未登录或登录已失效，无法汇总领药");
        Long applicantId = currentPractitionerResolver.requirePractitionerId(
            InpatientNurseStationConstants.EX_IP_SUM_204,
            "未解析到当前医务人员，无法汇总领药");
        List<Long> dispenseIds = this.collectDispenseIdsFromWriteRequest(request);
        try {
            // Pre ③：强加载发放实体
            List<MedicationDispense> dispenses = medicationDispenseQueryService.listMedicationDispensesByIds(dispenseIds);
            if (dispenses.size() != dispenseIds.size()) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_201,
                    "所选药品已汇总，请勿重复操作");
            }
            // Pre ④：PREPARATION 且无 summaryNo
            this.assertAllDispensesSummarizable(dispenses);
            // Pre ④b：禁止出院带药进汇总（BR-IP-SUM-016 / BR-IP-ORD-029⑥）
            this.assertNoDischargeMedicationDispenses(dispenses);
            // Pre ④c：执行写批后他单可能已扣同批；汇总前按同批净可用 FEFO 重绑（GAP-EXE-011 / BR-IP-SUM-021）
            medicationDispenseLotReconcileSupport.reconcileLotNumbersForPendingDispenses(dispenses, operatorId);
            // Pre ⑤：ChargeItem 只读定价
            Map<Long, ChargeItem> chargeByDispenseId = this.loadChargeByDispenseId(request, dispenses);
            // Pre ⑥：药品 unitBands 源
            Map<String, ProductDefinitionDisplayDto> productByMedId =
                productDefinitionDisplayTerminologyAssembler.loadAsMap(this.collectProductLookupsFromDispenses(dispenses));
            // Pre ⑦：按药房+单价分组合并
            Map<Long, List<SummaryMergeGroup>> groupsByLocation =
                nurseStationDispenseSummaryWriteAssembler.buildMergeGroupsByLocationAndPrice(
                    dispenses, chargeByDispenseId, productByMedId);
            // Pre ⑧：unitBands 校验
            for (List<SummaryMergeGroup> groups : groupsByLocation.values()) {
                for (SummaryMergeGroup group : groups) {
                    String productKey = ProductDefinitionKeyUtil.buildCompositeKey(
                        TableNameConstants.MED_MEDICATION_DEFINITION, group.getMedicationId());
                    ProductDefinitionDisplayDto product = productByMedId.get(productKey);
                    nurseStationDispenseSummaryWriteAssembler.validateMergeGroupUnitBands(group, product);
                }
            }

            List<String> summaryNos = new ArrayList<>();
            // Cmd ⑨：循环每个药房组（9a～9b）
            for (Map.Entry<Long, List<SummaryMergeGroup>> entry : groupsByLocation.entrySet()) {
                Long locationId = entry.getKey();
                List<SummaryMergeGroup> locationGroups = entry.getValue();
                List<Long> locationDispenseIds = this.collectDispenseIdsFromGroups(locationGroups);
                // Cmd 9a～9b：预分配 MSO 单号 → 发放 summary_no 与 Supply bus_no 同源（AS-IP-NUR-010 §2.1）
                String summaryNo = supplyRequestDomainService.allocateBusNoForType(
                    SupplyType.MEDICATION_SUMMARY_ORDER.getCode());
                this.summarizeMedicationDispensesOrThrow201(
                    nurseStationDispenseSummaryMapper.toSummarizeMedicationDispensesCommand(
                        locationId, locationDispenseIds, operatorId, summaryNo));
                // Cmd 9b：SupplyRequest type 27（初态 PENDING_APPROVAL；不创建 SupplyDelivery）
                supplyRequestDomainService.createSummarySupplyRequest(
                    nurseStationDispenseSummaryMapper.toCreateSummarySupplyRequestCommand(
                        summaryNo,
                        locationGroups,
                        applicantId,
                        operatorId,
                        managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery()));
                // Cmd 9c：同事务自动发送 → APPROVAL（BR-IP-SUM-011；药房即可核发）
                supplyRequestDomainService.submitApproval(
                    nurseStationDispenseSummaryMapper.toSubmitApprovalCommand(
                        summaryNo,
                        applicantId,
                        operatorId,
                        managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery()));
                summaryNos.add(summaryNo);
            }
            // Asm ⑩：写响应（文案含已发送）
            return nurseStationDispenseSummaryMapper.toCreateMedicationSummaryResponse(summaryNos);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("createMedicationSummary failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_204,
                "汇总保存失败，请检查所选明细状态");
        }
    }

    /**
     * IF-IP-SUM-05：发送汇总领药单（submitApproval → APPROVAL）。
     *
     * @param request 汇总单号列表
     * @return 已发送汇总单号
     */
    public SubmitMedicationSummaryResponse submitMedicationSummary(SubmitMedicationSummaryRequest request) {
        this.assertSubmitSummaryRequestGate(request);
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            InpatientNurseStationConstants.EX_IP_SUM_205,
            "未登录或登录已失效，无法发送汇总单");
        Long applicantId = currentPractitionerResolver.requirePractitionerId(
            InpatientNurseStationConstants.EX_IP_SUM_205,
            "未解析到当前医务人员，无法发送汇总单");
        List<String> summaryNos = this.distinctSummaryNos(request.getSummaryNos());
        try {
            // Gate：一次解析管辖病区可见单号，批量发送均须落在集合内
            Set<String> visibleSummaryNos = new HashSet<>(this.resolveManagedWardVisibleSummaryNos());
            for (String summaryNo : summaryNos) {
                this.assertSummaryNoInVisibleSet(summaryNo, visibleSummaryNos);
                this.assertMedicationSummarySlipSubmittable(summaryNo);
                supplyRequestDomainService.submitApproval(
                    nurseStationDispenseSummaryMapper.toSubmitApprovalCommand(
                        summaryNo,
                        applicantId,
                        operatorId,
                        managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery()));
            }
            return nurseStationDispenseSummaryMapper.toSubmitMedicationSummaryResponse(summaryNos);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("submitMedicationSummary failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_205,
                "发送失败，请检查汇总单状态");
        }
    }

    /**
     * IF-IP-SUM-08：护士撤回汇总领药单（待发送或已发送未核发）。
     *
     * <p>{@link SupplyStatus#PENDING_APPROVAL}：释放发放行 + 逻辑删除 Supply（历史草稿）。
     * {@link SupplyStatus#APPROVAL}：与药房驳回同构——{@code rejectRequest}→{@code REJECT} + 释放发放行，
     * 明细回待汇总可重汇总。已核发/已驳回拒绝。</p>
     *
     * @param request 汇总单号列表
     * @return 已撤销汇总单号
     */
    public CancelMedicationSummaryResponse cancelMedicationSummary(CancelMedicationSummaryRequest request) {
        this.assertCancelSummaryRequestGate(request);
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            InpatientNurseStationConstants.EX_IP_SUM_206,
            "未登录或登录已失效，无法撤销汇总单");
        Long practitionerId = currentPractitionerResolver.requirePractitionerId(
            InpatientNurseStationConstants.EX_IP_SUM_206,
            "未解析到当前医务人员，无法撤销汇总单");
        List<String> summaryNos = this.distinctSummaryNos(request.getSummaryNos());
        try {
            // Gate：一次解析管辖病区可见单号，批量撤销均须落在集合内
            Set<String> visibleSummaryNos = new HashSet<>(this.resolveManagedWardVisibleSummaryNos());
            for (String summaryNo : summaryNos) {
                this.assertSummaryNoInVisibleSet(summaryNo, visibleSummaryNos);
                // Pre：解析可撤回态（待发送 / 已发送待核发）
                String supplyStatusCode = this.resolveCancellableMedicationSummarySupplyStatus(summaryNo);
                if (SupplyStatus.PENDING_APPROVAL.getCode().equals(supplyStatusCode)) {
                    // Cmd：待发送草稿——先释放发放行，再逻辑删除 Supply
                    medicationDispenseDomainService.cancelMedicationDispenseSummary(
                        nurseStationDispenseSummaryMapper.toCancelMedicationDispenseSummaryCommand(
                            summaryNo, operatorId));
                    supplyRequestDomainService.removeByBusNo(
                        nurseStationDispenseSummaryMapper.toRemoveByBusNoCommand(summaryNo, operatorId));
                } else {
                    // Cmd：已发送待核发——与药房驳回同序：先 REJECT，再释放发放行（IF-IPS-04）
                    supplyRequestDomainService.rejectRequest(
                        nurseStationDispenseSummaryMapper.toRejectRequestCommand(
                            summaryNo,
                            practitionerId,
                            operatorId,
                            InpatientNurseStationConstants.IP_SUM_NURSE_WITHDRAW_REASON_CODE));
                    medicationDispenseDomainService.cancelMedicationDispenseSummary(
                        nurseStationDispenseSummaryMapper.toCancelMedicationDispenseSummaryCommand(
                            summaryNo, operatorId));
                }
            }
            return nurseStationDispenseSummaryMapper.toCancelMedicationSummaryResponse(summaryNos);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("cancelMedicationSummary failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_206,
                "撤销失败，仅待发送或待核发汇总单可撤回");
        }
    }

    /**
     * 待发药汇总明细分页请求门禁：须选就诊、合法药品分类 Tab 与长临筛选项（EX-IP-SUM-101）。
     *
     * @param request 分页请求
     * @throws BusinessException EX-IP-SUM-101 参数无效或无权
     */
    private void assertPendingLinesRequestGate(PagePendingDispenseSummaryLinesRequest request) {
        if (request == null
            || request.getEncounterIds() == null
            || request.getEncounterIds().isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_101,
                "请先选择患者或无权访问");
        }
        String tab = trimToEmpty(request.getMedicineCategoryTab());
        if (!InpatientNurseStationConstants.MEDICINE_CATEGORY_TAB_WEST.equals(tab)
            && !InpatientNurseStationConstants.MEDICINE_CATEGORY_TAB_TCM.equals(tab)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_101,
                "请先选择患者或无权访问");
        }
        String therapy = trimToEmpty(request.getTherapyFilter());
        if (!this.isAllowedTherapyFilter(therapy)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_101,
                "请先选择患者或无权访问");
        }
    }

    /**
     * 取消执行退药清单请求门禁：须选就诊且中西药 Tab 合法（EX-IP-SUM-101）。
     *
     * @param request IF-IP-SUM-10 请求
     * @throws BusinessException EX-IP-SUM-101 参数无效
     */
    private void assertCancelExecuteReturnLinesRequestGate(ListCancelExecuteReturnMedicineLinesRequest request) {
        if (request == null
            || request.getEncounterIds() == null
            || request.getEncounterIds().isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_101,
                "请先选择患者或无权访问");
        }
        String tab = trimToEmpty(request.getMedicineCategoryTab());
        if (!InpatientNurseStationConstants.MEDICINE_CATEGORY_TAB_WEST.equals(tab)
            && !InpatientNurseStationConstants.MEDICINE_CATEGORY_TAB_TCM.equals(tab)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_101,
                "请先选择患者或无权访问");
        }
    }

    /**
     * 仅保留挂接 CANCEL 执行终态的退药发放行（BR-IP-SUM-019 / BR-IP-CXL-010）。
     *
     * @param candidates             域侧 REFUND 候选行
     * @param cancelProcedureByIdOut 输出：CANCEL Procedure 索引（供取消人/时间点/总价反查）
     * @return 取消执行退药行；无命中时空列表
     */
    private List<MedicationDispense> retainCancelProcedureRefundDispenses(
        List<MedicationDispense> candidates,
        Map<Long, Procedure> cancelProcedureByIdOut) {
        List<MedicationDispense> retained = new ArrayList<>();
        if (candidates == null || candidates.isEmpty()) {
            return retained;
        }
        Set<Long> procedureIds = new HashSet<>();
        for (MedicationDispense dispense : candidates) {
            if (dispense != null && dispense.getProcedureId() != null) {
                procedureIds.add(dispense.getProcedureId());
            }
        }
        if (procedureIds.isEmpty()) {
            return retained;
        }
        Map<Long, Procedure> procedureById = new HashMap<>();
        for (Procedure procedure : procedureQueryService.listByIdsIncludingDeleted(procedureIds)) {
            if (procedure != null && procedure.getId() != null) {
                procedureById.put(procedure.getId(), procedure);
            }
        }
        for (MedicationDispense dispense : candidates) {
            if (dispense == null || dispense.getProcedureId() == null) {
                continue;
            }
            Procedure procedure = procedureById.get(dispense.getProcedureId());
            // 已驳回的取消记录允许已软删，仍用它回显取消人、时段和科室
            if (procedure == null) {
                continue;
            }
            if (!EventStatus.CANCEL.getCode().equals(procedure.getStatusEnum())) {
                continue;
            }
            // 待退、已退必须挂着未删除的取消执行；已驳回与取消记录解耦，软删后仍展示
            if (Boolean.TRUE.equals(procedure.getIsDeleted())
                && !DispenseStatus.DECLINED.equals(dispense.getStatusEnum())) {
                continue;
            }
            retained.add(dispense);
            if (cancelProcedureByIdOut != null) {
                cancelProcedureByIdOut.put(procedure.getId(), procedure);
            }
        }
        return retained;
    }

    /**
     * 批量解析取消执行人姓名（CANCEL.recorder_id → Practitioner.name）。
     *
     * @param cancelProcedureById CANCEL 索引
     * @param refundDispenses     退药行（用于收窄用到的 CANCEL）
     * @return recorderId → 姓名
     */
    private Map<Long, String> indexCancelOperatorNames(
        Map<Long, Procedure> cancelProcedureById,
        List<MedicationDispense> refundDispenses) {
        Map<Long, String> nameById = new HashMap<>();
        if (cancelProcedureById == null || cancelProcedureById.isEmpty()
            || refundDispenses == null || refundDispenses.isEmpty()) {
            return nameById;
        }
        Set<Long> recorderIds = new HashSet<>();
        for (MedicationDispense dispense : refundDispenses) {
            if (dispense == null || dispense.getProcedureId() == null) {
                continue;
            }
            Procedure cancelProcedure = cancelProcedureById.get(dispense.getProcedureId());
            if (cancelProcedure != null && cancelProcedure.getRecorderId() != null) {
                recorderIds.add(cancelProcedure.getRecorderId());
            }
        }
        if (recorderIds.isEmpty()) {
            return nameById;
        }
        for (Practitioner practitioner : practitionerQueryService.findAllByIds(recorderIds)) {
            if (practitioner == null || practitioner.getId() == null) {
                continue;
            }
            nameById.put(practitioner.getId(), practitioner.getName());
        }
        return nameById;
    }

    /**
     * 退药行 → 原 COMPLETED 槽位账单总价（绝对值；仅正向活账，不含冲销负向）。
     *
     * <p>路径：退药.procedureId → CANCEL.refundId（原 COMPLETED）→ 同 medReqId 的原正向发放
     * → 该发放锚点上正向 ChargeItem.total_price 求和。已核发取消执行改为冲销留痕后不再读软删账。</p>
     *
     * @param refundDispenses     取消执行退药行
     * @param cancelProcedureById CANCEL 索引
     * @return 退药 dispenseId → 总价
     */
    private Map<Long, BigDecimal> mapCancelExecuteReturnTotalPriceByRefundDispenseId(
        List<MedicationDispense> refundDispenses,
        Map<Long, Procedure> cancelProcedureById) {
        Map<Long, BigDecimal> totalByRefundDispenseId = new HashMap<>();
        if (refundDispenses == null || refundDispenses.isEmpty()
            || cancelProcedureById == null || cancelProcedureById.isEmpty()) {
            return totalByRefundDispenseId;
        }
        Set<Long> completedProcedureIds = new HashSet<>();
        for (MedicationDispense refund : refundDispenses) {
            if (refund == null || refund.getProcedureId() == null) {
                continue;
            }
            Procedure cancelProcedure = cancelProcedureById.get(refund.getProcedureId());
            if (cancelProcedure != null && cancelProcedure.getRefundId() != null) {
                completedProcedureIds.add(cancelProcedure.getRefundId());
            }
        }
        if (completedProcedureIds.isEmpty()) {
            return totalByRefundDispenseId;
        }
        // Pre：原 COMPLETED 槽位正向发放（按 procedure_id）
        List<MedicationDispense> originDispenses =
            medicationDispenseQueryService.listMedicationDispensesByProcedureIds(completedProcedureIds);
        Map<String, Long> originDispenseIdByCompletedProcAndMedReq = new HashMap<>();
        for (MedicationDispense origin : originDispenses) {
            if (origin == null || origin.getId() == null || origin.getProcedureId() == null) {
                continue;
            }
            // 退药对冲行本身也可能挂在 CANCEL；此处只要正向行（非 REFUND）
            if (MedicationDispenseType.REFUND.equals(origin.getDispenseEnum())) {
                continue;
            }
            String key = origin.getProcedureId() + "#" + origin.getMedReqId();
            originDispenseIdByCompletedProcAndMedReq.put(key, origin.getId());
        }
        // Pre：活账正向（已核发取消执行冲销留痕后原账仍在；冲销负向不计入展示总价）
        List<ChargeItem> charges =
            chargeItemQueryService.listChargeItemsByProcedureIds(completedProcedureIds);
        Map<Long, BigDecimal> totalByOriginDispenseId = new HashMap<>();
        for (ChargeItem charge : charges) {
            if (charge == null || charge.getDispenseId() == null || charge.getTotalPrice() == null) {
                continue;
            }
            // Gate：冲销负向不参与退药总价回显（只认正向绝对值）
            if (charge.isPricingOffsetLine()) {
                continue;
            }
            BigDecimal absTotal = charge.getTotalPrice().abs();
            BigDecimal prior = totalByOriginDispenseId.get(charge.getDispenseId());
            if (prior == null) {
                totalByOriginDispenseId.put(charge.getDispenseId(), absTotal);
            } else {
                totalByOriginDispenseId.put(charge.getDispenseId(), prior.add(absTotal));
            }
        }
        for (MedicationDispense refund : refundDispenses) {
            if (refund == null || refund.getId() == null || refund.getProcedureId() == null) {
                continue;
            }
            Procedure cancelProcedure = cancelProcedureById.get(refund.getProcedureId());
            if (cancelProcedure == null || cancelProcedure.getRefundId() == null) {
                continue;
            }
            String key = cancelProcedure.getRefundId() + "#" + refund.getMedReqId();
            Long originDispenseId = originDispenseIdByCompletedProcAndMedReq.get(key);
            if (originDispenseId == null) {
                continue;
            }
            BigDecimal total = totalByOriginDispenseId.get(originDispenseId);
            if (total != null) {
                totalByRefundDispenseId.put(refund.getId(), total);
            }
        }
        return totalByRefundDispenseId;
    }

    /**
     * 按中西药 Tab 收窄退药行（对齐原药嘱 tcmFlag）。
     *
     * @param dispenses           已确认为取消执行退药的行
     * @param medicineCategoryTab west / tcm
     * @return 收窄后的行
     */
    private List<MedicationDispense> filterRefundDispensesByMedicineCategory(
        List<MedicationDispense> dispenses,
        String medicineCategoryTab) {
        List<MedicationDispense> filtered = new ArrayList<>();
        if (dispenses == null || dispenses.isEmpty()) {
            return filtered;
        }
        Set<Long> medReqIds = new LinkedHashSet<>();
        for (MedicationDispense dispense : dispenses) {
            if (dispense != null && dispense.getMedReqId() != null) {
                medReqIds.add(dispense.getMedReqId());
            }
        }
        Map<Long, MedicationRequest> medReqById = medicationRequestQueryService.mapEntitiesByIds(medReqIds);
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null) {
                continue;
            }
            MedicationRequest medReq = null;
            if (dispense.getMedReqId() != null) {
                medReq = medReqById.get(dispense.getMedReqId());
            }
            // 药嘱缺失或非当前中西药 Tab → 不展示
            if (!nurseStationDispenseSummaryListAssembler.matchesMedicineCategoryTab(medReq, medicineCategoryTab)) {
                continue;
            }
            filtered.add(dispense);
        }
        return filtered;
    }

    /**
     * 退药行按制单/执行科室收窄（与汇总单 IF-02 同口径，不写死 AA）。
     *
     * <p>锚点：CANCEL Procedure {@code orgId}（继承被对冲 COMPLETED 执行科室）。
     * 护士站仅保留执行科室∈病区上级挂靠或当前登录科室；麻醉站仅保留执行科室=登录科室。</p>
     *
     * @param dispenses                     已按中西药过滤的退药行
     * @param cancelProcedureById           CANCEL 执行记录索引
     * @param surgeryAnesthWorkstationScope true=麻醉站按登录科室
     * @return 过滤后列表
     */
    private List<MedicationDispense> filterRefundDispensesByApplicantOrganizationScope(
        List<MedicationDispense> dispenses,
        Map<Long, Procedure> cancelProcedureById,
        Boolean surgeryAnesthWorkstationScope) {
        List<MedicationDispense> filtered = new ArrayList<>();
        if (dispenses == null || dispenses.isEmpty()) {
            return filtered;
        }
        Set<Long> allowedOrgIds;
        if (Boolean.TRUE.equals(surgeryAnesthWorkstationScope)) {
            // 麻醉站：执行科室必须等于当前登录科室
            Long loginOrganizationId = managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery();
            if (loginOrganizationId == null) {
                return filtered;
            }
            allowedOrgIds = Set.of(loginOrganizationId);
        } else {
            // 护士站：病区上级挂靠 ∪ 当前登录（自身制单）；麻醉室等不在集合内
            allowedOrgIds = this.resolveNurseWardApplicantOrganizationIds();
            if (allowedOrgIds.isEmpty()) {
                return filtered;
            }
        }
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null || dispense.getProcedureId() == null) {
                continue;
            }
            Procedure cancelProcedure = null;
            if (cancelProcedureById != null) {
                cancelProcedure = cancelProcedureById.get(dispense.getProcedureId());
            }
            // 无 CANCEL 或无执行科室：无法对齐制单门控，剔除
            if (cancelProcedure == null || cancelProcedure.getOrgId() == null) {
                continue;
            }
            if (allowedOrgIds.contains(cancelProcedure.getOrgId())) {
                filtered.add(dispense);
            }
        }
        return filtered;
    }

    /**
     * 从发放实体收集 locationId（药房展示）。
     *
     * @param dispenses 发放行
     * @return locationId 集合
     */
    private Set<Long> collectLocationIdsFromDispenses(List<MedicationDispense> dispenses) {
        Set<Long> ids = new HashSet<>();
        if (dispenses == null || dispenses.isEmpty()) {
            return ids;
        }
        for (MedicationDispense dispense : dispenses) {
            if (dispense != null && dispense.getLocationId() != null) {
                ids.add(dispense.getLocationId());
            }
        }
        return ids;
    }

    /**
     * 创建汇总单请求门禁：明细非空、批量上限与 dispenseId/encounterId 成对（EX-IP-SUM-204）。
     *
     * @param request 创建请求
     * @throws BusinessException EX-IP-SUM-204 明细无效或超批量
     */
    private void assertCreateSummaryRequestGate(CreateMedicationSummaryRequest request) {
        if (request == null
            || request.getDispenseItems() == null
            || request.getDispenseItems().isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_204,
                "汇总申请失败，请检查所选明细状态");
        }
        if (request.getDispenseItems().size() > InpatientNurseStationConstants.SUMMARY_WRITE_BATCH_MAX) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_204,
                "汇总保存失败，请检查所选明细状态");
        }
        for (CreateMedicationSummaryDispenseItemDto item : request.getDispenseItems()) {
            if (item == null || item.getDispenseId() == null || item.getEncounterId() == null) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_204,
                    "汇总保存失败，请检查所选明细状态");
            }
        }
    }

    /**
     * 发送汇总单请求门禁：汇总单号非空且单次不超过 50 张（EX-IP-SUM-205）。
     *
     * @param request 发送请求
     * @throws BusinessException EX-IP-SUM-205 参数无效或超批量
     */
    private void assertSubmitSummaryRequestGate(SubmitMedicationSummaryRequest request) {
        if (request == null
            || request.getSummaryNos() == null
            || request.getSummaryNos().isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_205,
                "发送失败，请至少选择一张汇总单");
        }
        if (request.getSummaryNos().size() > 50) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_205,
                "发送失败，单次最多发送 50 张汇总单");
        }
        for (String summaryNo : request.getSummaryNos()) {
            if (StringUtils.isEmpty(summaryNo)) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_205,
                    "发送失败，汇总单号不能为空");
            }
        }
    }

    /**
     * 撤销汇总单请求门禁：汇总单号非空且单次不超过 50 张（EX-IP-SUM-206）。
     *
     * @param request 撤销请求
     * @throws BusinessException EX-IP-SUM-206 参数无效或超批量
     */
    private void assertCancelSummaryRequestGate(CancelMedicationSummaryRequest request) {
        if (request == null
            || request.getSummaryNos() == null
            || request.getSummaryNos().isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_206,
                "撤销失败，请至少选择一张汇总单");
        }
        if (request.getSummaryNos().size() > 50) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_206,
                "撤销失败，单次最多撤销 50 张汇总单");
        }
        for (String summaryNo : request.getSummaryNos()) {
            if (StringUtils.isEmpty(summaryNo)) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_206,
                    "撤销失败，汇总单号不能为空");
            }
        }
    }

    /**
     * 汇总单须为 type=27，且 Supply 状态为待发送或已发送待核发方可撤回；返回统一状态 code。
     *
     * @param summaryNo 汇总单 bus_no
     * @return {@link SupplyStatus#PENDING_APPROVAL} 或 {@link SupplyStatus#APPROVAL} 的 code
     * @throws BusinessException 单不存在、非汇总类型或状态不可撤回
     */
    private String resolveCancellableMedicationSummarySupplyStatus(String summaryNo) {
        SupplyByBusNoQuery query = new SupplyByBusNoQuery();
        query.setBusNo(summaryNo.trim());
        List<SupplyRequestModel> lines = supplyRequestQueryService.getSupplyByBusNo(query);
        if (lines == null || lines.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
        String resolvedStatus = null;
        boolean hasType27 = false;
        for (SupplyRequestModel line : lines) {
            if (line == null) {
                continue;
            }
            if (!SupplyType.MEDICATION_SUMMARY_ORDER.getCode().equals(line.getTypeEnum())) {
                continue;
            }
            hasType27 = true;
            String statusCode = line.getStatusEnum();
            // 待发送草稿：逻辑删除路径
            if (SupplyStatus.PENDING_APPROVAL.getCode().equals(statusCode)) {
                if (resolvedStatus != null
                    && !SupplyStatus.PENDING_APPROVAL.getCode().equals(resolvedStatus)) {
                    throw new BusinessException(
                        InpatientNurseStationConstants.EX_IP_SUM_206,
                        "撤销失败，汇总单状态不一致，请刷新");
                }
                resolvedStatus = SupplyStatus.PENDING_APPROVAL.getCode();
                continue;
            }
            // 已发送待核发：与药房驳回同路径
            if (SupplyStatus.APPROVAL.getCode().equals(statusCode)) {
                if (resolvedStatus != null
                    && !SupplyStatus.APPROVAL.getCode().equals(resolvedStatus)) {
                    throw new BusinessException(
                        InpatientNurseStationConstants.EX_IP_SUM_206,
                        "撤销失败，汇总单状态不一致，请刷新");
                }
                resolvedStatus = SupplyStatus.APPROVAL.getCode();
                continue;
            }
            // 已核发/已驳回等终态：禁止护士撤回
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_206,
                "撤销失败，仅待发送或待核发汇总单可撤回");
        }
        if (!hasType27 || resolvedStatus == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
        return resolvedStatus;
    }

    /**
     * 汇总单须存在且含 type=27 汇总 Supply 行方可发送（EX-IP-SUM-103）。
     *
     * @param summaryNo 汇总单 bus_no
     * @throws BusinessException 单不存在或非汇总类型
     */
    private void assertMedicationSummarySlipSubmittable(String summaryNo) {
        SupplyByBusNoQuery query = new SupplyByBusNoQuery();
        query.setBusNo(summaryNo.trim());
        List<SupplyRequestModel> lines = supplyRequestQueryService.getSupplyByBusNo(query);
        if (lines == null || lines.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
        boolean hasType27 = false;
        for (SupplyRequestModel line : lines) {
            if (line != null && SupplyType.MEDICATION_SUMMARY_ORDER.getCode().equals(line.getTypeEnum())) {
                hasType27 = true;
                break;
            }
        }
        if (!hasType27) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
    }

    /**
     * 待发药行须全部为 PREPARATION 且未绑定 summaryNo（EX-IP-SUM-201）。
     *
     * @param dispenses 待汇总发放行
     * @throws BusinessException 已汇总或状态不可汇总
     */
    private void assertAllDispensesSummarizable(List<MedicationDispense> dispenses) {
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_201,
                    "所选药品已汇总，请勿重复操作");
            }
            if (!DispenseStatus.PREPARATION.equals(dispense.getStatusEnum())) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_201,
                    "所选药品已汇总，请勿重复操作");
            }
            if (StringUtils.isNotEmpty(dispense.getSummaryNo())) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_201,
                    "所选药品已汇总，请勿重复操作");
            }
        }
    }

    /**
     * 勾选发放行不得挂接出院带药药嘱（**BR-IP-SUM-016** / **BR-IP-ORD-029⑥** → EX-IP-SUM-207）。
     *
     * <p>出院带药执行后仅走药房按患者逐行发药（AS-IP-PHA-001），禁止写入汇总领药单。</p>
     *
     * @param dispenses 待汇总发放行
     * @throws BusinessException 任一行对应 {@link TherapyType#DISCHARGE_MEDICATION}
     */
    private void assertNoDischargeMedicationDispenses(List<MedicationDispense> dispenses) {
        Set<Long> medReqIds = new HashSet<>();
        for (MedicationDispense dispense : dispenses) {
            if (dispense != null && dispense.getMedReqId() != null) {
                medReqIds.add(dispense.getMedReqId());
            }
        }
        // 无药嘱锚则无法判定 therapy；交由后续账单/合并校验拒绝
        if (medReqIds.isEmpty()) {
            return;
        }
        List<MedicationRequest> medReqs = medicationRequestQueryService.listByIds(medReqIds);
        for (MedicationRequest medReq : medReqs) {
            // 出院带药不得汇总：患者须到药房按人发药
            if (medReq != null
                && TherapyType.DISCHARGE_MEDICATION.getCode().equals(medReq.getTherapyEnum())) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_207,
                    "出院带药不可汇总领药，请到药房按患者发药");
            }
        }
    }

    /**
     * 调用领域汇总发放并映射无效状态为 EX-IP-SUM-201。
     *
     * @param command 领域汇总命令
     * @return 新生成 summaryNo
     * @throws BusinessException EX-IP-SUM-201 重复汇总；其他领域码透传
     */
    private String summarizeMedicationDispensesOrThrow201(SummarizeMedicationDispensesCommand command) {
        try {
            return medicationDispenseDomainService.summarizeMedicationDispenses(command);
        } catch (BusinessException ex) {
            if (ErrorCodeConstants.MEDICATION_DISPENSE_INVALID_STATUS.equals(ex.getErrorCode())) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_201,
                    "所选药品已汇总，请勿重复操作");
            }
            throw ex;
        }
    }

    /**
     * 按就诊分组加载待发药对应待结算 ChargeItem（缺账单抛 EX-IP-SUM-203）。
     *
     * @param request   创建请求（含 encounter-dispense 对）
     * @param dispenses 已加载发放行
     * @return dispenseId → ChargeItem
     * @throws BusinessException EX-IP-SUM-203 缺执行账单
     */
    private Map<Long, ChargeItem> loadChargeByDispenseId(
        CreateMedicationSummaryRequest request,
        List<MedicationDispense> dispenses) {
        Map<Long, List<Long>> dispenseIdsByEncounter = new HashMap<>();
        for (CreateMedicationSummaryDispenseItemDto item : request.getDispenseItems()) {
            if (item == null || item.getEncounterId() == null || item.getDispenseId() == null) {
                continue;
            }
            List<Long> bucket = dispenseIdsByEncounter.get(item.getEncounterId());
            if (bucket == null) {
                bucket = new ArrayList<>();
                dispenseIdsByEncounter.put(item.getEncounterId(), bucket);
            }
            bucket.add(item.getDispenseId());
        }
        Map<Long, ChargeItem> chargeByDispenseId =
            inpatientMedicationDispenseChargePricingLoader.mapPendingSettlementChargeByDispenseIds(
                dispenseIdsByEncounter);
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null || dispense.getId() == null) {
                continue;
            }
            if (!chargeByDispenseId.containsKey(dispense.getId())) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_SUM_203,
                    "缺少执行账单，无法汇总，请确认医嘱已执行");
            }
        }
        return chargeByDispenseId;
    }

    /**
     * 汇总单号去重并保持请求顺序。
     *
     * @param summaryNos 原始单号列表
     * @return 去重后的单号
     */
    private List<String> distinctSummaryNos(List<String> summaryNos) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (summaryNos != null) {
            for (String summaryNo : summaryNos) {
                if (StringUtils.isNotEmpty(summaryNo)) {
                    set.add(summaryNo.trim());
                }
            }
        }
        return new ArrayList<>(set);
    }

    /**
     * IF-IP-SUM-02：制单时段两端皆空时回填当天 00:00:00～23:59:59（含未发送单）。
     *
     * @param request 列表请求；null 时跳过
     */
    private void applyDefaultSummaryListOccurrenceWindow(PageMedicationSummarySlipHeadersRequest request) {
        if (request == null) {
            return;
        }
        // 前端已传任一时段端：尊重调用方，不覆盖
        if (request.getStartDate() != null || request.getEndDate() != null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        request.setStartDate(now.toLocalDate().atStartOfDay());
        request.setEndDate(now.toLocalDate().atTime(23, 59, 59));
    }

    /**
     * IF-IP-SUM-10：取消执行时段两端皆空时回填当天 00:00:00～23:59:59。
     *
     * @param request 退药清单请求；null 时跳过
     */
    private void applyDefaultCancelExecuteReturnOccurrenceWindow(
        ListCancelExecuteReturnMedicineLinesRequest request) {
        if (request == null) {
            return;
        }
        // 前端已传任一时段端：尊重调用方，不覆盖
        if (request.getStartDate() != null || request.getEndDate() != null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        request.setStartDate(now.toLocalDate().atStartOfDay());
        request.setEndDate(now.toLocalDate().atTime(23, 59, 59));
    }

    /**
     * 按取消执行时段收窄退药行（锚点：CANCEL {@code recorded_time}，缺省 {@code occurrence_time}）。
     *
     * @param dispenses             CANCEL 路径退药行
     * @param cancelProcedureById   CANCEL Procedure 索引
     * @param startDate             时段下界（含）；null 表示不下界
     * @param endDate               时段上界（含）；null 表示不上界
     * @return 落在时段内的退药行；入参空则空列表
     */
    private List<MedicationDispense> filterRefundDispensesByCancelTimeWindow(
        List<MedicationDispense> dispenses,
        Map<Long, Procedure> cancelProcedureById,
        LocalDateTime startDate,
        LocalDateTime endDate) {
        List<MedicationDispense> retained = new ArrayList<>();
        if (dispenses == null || dispenses.isEmpty()) {
            return retained;
        }
        // 两端皆空：不做时段收窄（默认窗已在 Pre 写入，正常不会走到）
        if (startDate == null && endDate == null) {
            retained.addAll(dispenses);
            return retained;
        }
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null || dispense.getProcedureId() == null) {
                continue;
            }
            Procedure procedure = null;
            if (cancelProcedureById != null) {
                procedure = cancelProcedureById.get(dispense.getProcedureId());
            }
            if (procedure == null) {
                continue;
            }
            LocalDateTime anchor = procedure.getRecordedTime();
            // recorded 未写时回落计划点，避免整行丢失
            if (anchor == null) {
                anchor = procedure.getOccurrenceTime();
            }
            // 无任何可锚时刻：无法判定时段，剔除
            if (anchor == null) {
                continue;
            }
            if (startDate != null && anchor.isBefore(startDate)) {
                continue;
            }
            if (endDate != null && anchor.isAfter(endDate)) {
                continue;
            }
            retained.add(dispense);
        }
        return retained;
    }

    /**
     * 从时段候选汇总单号中保留管辖病区可见者（发放行就诊 ∩ WARD 轨迹）。
     *
     * <p>仅投影 {@code summary_no}/{@code encounter_id}，禁止 {@code findBySummaryNoIn} 全实体水合与
     * {@link #resolveManagedWardVisibleSummaryNos} 全历史扫表。</p>
     *
     * @param candidateSummaryNos 制单时段内 type 27 候选单号
     * @return 管辖病区可见单号（保序）；永不为 null
     */
    private List<String> retainSummaryNosVisibleUnderManagedWards(List<String> candidateSummaryNos) {
        if (candidateSummaryNos == null || candidateSummaryNos.isEmpty()) {
            return List.of();
        }
        List<Long> managedWardIds = managedWardLocationIdsResolver.listManagedWardLocationIdsOrEmpty();
        // 岗位无管辖病区：禁止回落全院
        if (managedWardIds == null || managedWardIds.isEmpty()) {
            return List.of();
        }
        Map<String, List<Long>> encounterIdsBySummaryNo =
            medicationDispenseQueryService.indexEncounterIdsBySummaryNos(candidateSummaryNos);
        LinkedHashSet<Long> allEncounterIds = new LinkedHashSet<>();
        for (List<Long> encounterIds : encounterIdsBySummaryNo.values()) {
            if (encounterIds == null) {
                continue;
            }
            allEncounterIds.addAll(encounterIds);
        }
        // 候选单均无发放行：无可归属病区
        if (allEncounterIds.isEmpty()) {
            return List.of();
        }
        Set<Long> visibleEncounterIds = encounterQueryService.retainEncounterIdsBelongingToWardLocations(
            allEncounterIds, managedWardIds);
        // 无就诊落在管辖病区
        if (visibleEncounterIds.isEmpty()) {
            return List.of();
        }
        List<String> retained = new ArrayList<>();
        for (String summaryNo : candidateSummaryNos) {
            if (StringUtils.isEmpty(summaryNo)) {
                continue;
            }
            String trimmed = summaryNo.trim();
            List<Long> encounterIds = encounterIdsBySummaryNo.get(trimmed);
            if (encounterIds == null || encounterIds.isEmpty()) {
                continue;
            }
            boolean visible = false;
            for (Long encounterId : encounterIds) {
                if (visibleEncounterIds.contains(encounterId)) {
                    visible = true;
                    break;
                }
            }
            // 同号任一发放行就诊落在管辖病区即纳入
            if (visible) {
                retained.add(trimmed);
            }
        }
        return retained;
    }

    /**
     * 解析当前操作者管辖病区下可见的汇总单号白名单。
     *
     * <p>路径：管辖启用病区 → WARD 轨迹就诊 → 发放行 {@code summary_no} 去重。
     * 无管辖病区或病区下无汇总发放行时返回空列表（调用方须空页/拒绝，禁止回落全院）。</p>
     *
     * <p>仅供发送/撤销等写前批量门控复用；列表 IF-02 须走
     * {@link #retainSummaryNosVisibleUnderManagedWards}（先时段候选）。</p>
     *
     * @return 可见汇总单号；永不为 {@code null}
     */
    private List<String> resolveManagedWardVisibleSummaryNos() {
        List<Location> managedWards = managedWardLocationIdsResolver.listManagedActiveWardsOrEmpty();
        List<Long> wardIds = new ArrayList<>();
        if (managedWards != null) {
            for (Location ward : managedWards) {
                if (ward != null && ward.getId() != null) {
                    wardIds.add(ward.getId());
                }
            }
        }
        // 无可见病区：岗位未绑定或均已停用
        if (wardIds.isEmpty()) {
            return List.of();
        }
        List<Long> encounterIds = encounterQueryService.listEncounterIdsByWardLocationIds(wardIds);
        // 管辖病区下无任何就诊轨迹：无可归属汇总单
        if (encounterIds.isEmpty()) {
            return List.of();
        }
        List<String> byWard = medicationDispenseQueryService.listDistinctSummaryNosByEncounterIds(encounterIds);
        // 再按病区上级挂靠/登录科室对齐制单科室（发送/撤销与列表同口径）
        return this.retainSummaryNosVisibleUnderNurseWardOrganizations(byWard);
    }

    /**
     * 断言汇总单可读：护士站按管辖病区 + 病区上级挂靠/登录科室=制单科室；麻醉站按登录科室=制单科室。
     *
     * <p>手麻岗常无护士病区管辖，若详情仍强制 {@link #assertSummaryNoVisibleUnderManagedWards}
     * 会误报「汇总单不存在或已失效」。详情与列表同口径按制单科室门控，不写死 AA。</p>
     *
     * @param summaryNo                     汇总单号
     * @param surgeryAnesthWorkstationScope true=麻醉站按登录科室校验
     * @throws BusinessException EX-IP-SUM-103 不可见或不存在
     */
    private void assertSummaryNoReadable(String summaryNo, Boolean surgeryAnesthWorkstationScope) {
        // 麻醉站：登录科室必须等于制单 consuming_organization_id
        if (Boolean.TRUE.equals(surgeryAnesthWorkstationScope)) {
            this.assertSummaryNoVisibleUnderLoginOrganization(summaryNo);
            return;
        }
        // 护士站：先管辖病区就诊，再病区上级挂靠/登录与制单一致
        this.assertSummaryNoVisibleUnderManagedWards(summaryNo);
        List<String> orgVisible = this.retainSummaryNosVisibleUnderNurseWardOrganizations(
            List.of(summaryNo.trim()));
        if (orgVisible.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
    }

    /**
     * 断言汇总单落在当前登录科室可见范围（麻醉工作站详情 / 摆药查询）。
     *
     * @param summaryNo 汇总单号
     * @throws BusinessException EX-IP-SUM-103 未解析登录科室、单不存在或科室未命中
     */
    private void assertSummaryNoVisibleUnderLoginOrganization(String summaryNo) {
        if (StringUtils.isEmpty(summaryNo)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
        List<String> visible = this.retainSummaryNosVisibleUnderLoginOrganization(
            List.of(summaryNo.trim()));
        if (visible.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
    }

    /**
     * 候选汇总单号 ∩ 当前登录科室（Supply {@code consuming_organization_id}，制单时写入）。
     *
     * <p>登录科室无法解析时返回空（禁止无门控放行）。历史单 {@code consuming_organization_id} 为空不纳入。</p>
     *
     * @param candidateSummaryNos 候选单号
     * @return 命中单号（保持候选序）
     */
    private List<String> retainSummaryNosVisibleUnderLoginOrganization(List<String> candidateSummaryNos) {
        Long loginOrganizationId = managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery();
        if (loginOrganizationId == null) {
            return List.of();
        }
        return this.retainSummaryNosVisibleUnderOrganizationIds(
            candidateSummaryNos, Set.of(loginOrganizationId));
    }

    /**
     * 护士站：候选汇总单号 ∩ 病区上级挂靠科室（或当前登录科室）。
     *
     * <p>口径：管辖病区主挂靠/servedOrganizationIds 为「病区上级科室」；制单科室不在该集合且亦非当前登录科室
     * （如麻醉室制单）则不展示。当前登录科室纳入是为护士站自身制单仍可见，不写死科室名。</p>
     *
     * @param candidateSummaryNos 已按管辖病区就诊收窄的候选单号
     * @return 制单科室命中单号（保序）
     */
    private List<String> retainSummaryNosVisibleUnderNurseWardOrganizations(List<String> candidateSummaryNos) {
        Set<Long> allowedOrgIds = this.resolveNurseWardApplicantOrganizationIds();
        if (allowedOrgIds.isEmpty()) {
            return List.of();
        }
        return this.retainSummaryNosVisibleUnderOrganizationIds(candidateSummaryNos, allowedOrgIds);
    }

    /**
     * 解析护士站汇总/退药允许的制单科室：管辖病区上级挂靠 ∪ 当前登录科室。
     *
     * @return 允许的 {@code adm_organization.id}；无病区且无登录时 empty
     */
    private Set<Long> resolveNurseWardApplicantOrganizationIds() {
        LinkedHashSet<Long> allowed = new LinkedHashSet<>();
        List<Location> managedWards = managedWardLocationIdsResolver.listManagedActiveWardsOrEmpty();
        // 病区上级/挂靠科室（主挂靠 + type_json servedOrganizationIds）
        List<Long> wardOrgIds = locationQueryService.collectOrganizationIdsServedByWards(managedWards);
        if (wardOrgIds != null) {
            for (Long organizationId : wardOrgIds) {
                if (organizationId != null) {
                    allowed.add(organizationId);
                }
            }
        }
        // 当前登录科室：护士站自己点的汇总仍可见（制单常写护士站而非病区临床科）
        Long loginOrganizationId = managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery();
        if (loginOrganizationId != null) {
            allowed.add(loginOrganizationId);
        }
        return allowed;
    }

    /**
     * 候选汇总单号 ∩ 允许的制单科室集合（{@code consuming_organization_id}）。
     *
     * <p>历史单无 {@code consuming_organization_id} 不纳入（禁止无科室放行）。</p>
     *
     * @param candidateSummaryNos 候选单号
     * @param allowedOrganizationIds 允许的制单科室；空则全丢
     * @return 命中单号（保序）
     */
    private List<String> retainSummaryNosVisibleUnderOrganizationIds(
        List<String> candidateSummaryNos,
        Set<Long> allowedOrganizationIds) {
        if (candidateSummaryNos == null || candidateSummaryNos.isEmpty()) {
            return List.of();
        }
        if (allowedOrganizationIds == null || allowedOrganizationIds.isEmpty()) {
            return List.of();
        }
        List<String> trimmedCandidates = new ArrayList<>();
        for (String summaryNo : candidateSummaryNos) {
            if (StringUtils.isEmpty(summaryNo)) {
                continue;
            }
            trimmedCandidates.add(summaryNo.trim());
        }
        if (trimmedCandidates.isEmpty()) {
            return List.of();
        }
        SupplyByBusNoBatchQuery batchQuery = new SupplyByBusNoBatchQuery();
        batchQuery.setBusNoList(trimmedCandidates);
        List<SupplyRequestModel> supplyLines = supplyRequestQueryService.getSupplyByBusNoBatch(batchQuery);
        Set<String> matchedBusNos = new HashSet<>();
        if (supplyLines != null) {
            for (SupplyRequestModel line : supplyLines) {
                if (line == null || StringUtils.isEmpty(line.getBusNo())) {
                    continue;
                }
                if (!SupplyType.MEDICATION_SUMMARY_ORDER.getCode().equals(line.getTypeEnum())) {
                    continue;
                }
                // 制单科室命中允许集合才保留
                if (line.getConsumingOrganizationId() != null
                    && allowedOrganizationIds.contains(line.getConsumingOrganizationId())) {
                    matchedBusNos.add(line.getBusNo().trim());
                }
            }
        }
        List<String> retained = new ArrayList<>();
        for (String summaryNo : trimmedCandidates) {
            if (matchedBusNos.contains(summaryNo)) {
                retained.add(summaryNo);
            }
        }
        return retained;
    }

    /**
     * 断言汇总单落在管辖病区可见范围（与 IF-IP-SUM-02 护士站同口径；越权视为单不存在）。
     *
     * <p>按单号反查发放行就诊，再与管辖病区 WARD 轨迹求交；禁止为单号断言重建全病区 summaryNo 白名单。</p>
     *
     * @param summaryNo 汇总单号
     * @throws BusinessException EX-IP-SUM-103 不可见或不存在
     */
    private void assertSummaryNoVisibleUnderManagedWards(String summaryNo) {
        if (StringUtils.isEmpty(summaryNo)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
        List<Long> managedWardIds = managedWardLocationIdsResolver.listManagedWardLocationIdsOrEmpty();
        if (managedWardIds == null || managedWardIds.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows =
            medicationDispenseQueryService.listMedicationDispensesBySummaryNo(summaryNo.trim());
        List<Long> encounterIds = this.collectEncounterIdsFromSummaryItems(dispenseRows);
        if (encounterIds.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
        if (!encounterQueryService.anyEncounterBelongsToWardLocations(encounterIds, managedWardIds)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
    }

    /**
     * 候选汇总单号按麻醉申请范围收窄（BR-IP-SUM-018）：true=仅含 AA 药嘱行的单；false/空=排除含 AA 的单。
     *
     * @param candidateSummaryNos 候选单号
     * @param anesthesiaApplyOnly true=仅麻醉；false/空=排除麻醉
     * @return 收窄后单号（保序）；永不为 null
     */
    private List<String> retainSummaryNosByAnesthesiaApplyScope(
        List<String> candidateSummaryNos,
        Boolean anesthesiaApplyOnly) {
        if (candidateSummaryNos == null || candidateSummaryNos.isEmpty()) {
            return List.of();
        }
        boolean onlyAnesth = Boolean.TRUE.equals(anesthesiaApplyOnly);
        Map<String, Boolean> anesthBySummaryNo = this.indexAnesthesiaApplyFlagBySummaryNos(candidateSummaryNos);
        List<String> retained = new ArrayList<>();
        for (String summaryNo : candidateSummaryNos) {
            if (StringUtils.isEmpty(summaryNo)) {
                continue;
            }
            String trimmed = summaryNo.trim();
            boolean isAnesth = Boolean.TRUE.equals(anesthBySummaryNo.get(trimmed));
            // onlyAnesth=true 保留麻醉汇总；默认保留非麻醉
            if (isAnesth == onlyAnesth) {
                retained.add(trimmed);
            }
        }
        return retained;
    }

    /**
     * 汇总单是否含麻醉申请药品（任一行药嘱方号 AA 前缀即视为麻醉申请汇总）。
     *
     * @param summaryNo 汇总单号
     * @return true=含麻醉申请药品
     */
    private boolean isAnesthesiaApplySummary(String summaryNo) {
        if (StringUtils.isEmpty(summaryNo)) {
            return false;
        }
        Map<String, Boolean> flagByNo = this.indexAnesthesiaApplyFlagBySummaryNos(List.of(summaryNo.trim()));
        return Boolean.TRUE.equals(flagByNo.get(summaryNo.trim()));
    }

    /**
     * 批量判断汇总单是否含麻醉申请药品（发放行 medReq → prescriptionNo AA 前缀）。
     *
     * @param summaryNos 汇总单号
     * @return 单号 → 是否麻醉申请汇总；缺省 false
     */
    private Map<String, Boolean> indexAnesthesiaApplyFlagBySummaryNos(List<String> summaryNos) {
        Map<String, Boolean> result = new HashMap<>();
        if (summaryNos == null || summaryNos.isEmpty()) {
            return result;
        }
        for (String summaryNo : summaryNos) {
            if (StringUtils.isNotEmpty(summaryNo)) {
                result.put(summaryNo.trim(), Boolean.FALSE);
            }
        }
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows =
            medicationDispenseQueryService.listMedicationDispensesBySummaryNos(summaryNos);
        if (dispenseRows == null || dispenseRows.isEmpty()) {
            return result;
        }
        LinkedHashSet<Long> medReqIds = new LinkedHashSet<>();
        Map<String, LinkedHashSet<Long>> medReqIdsBySummaryNo = new HashMap<>();
        for (MedicationDispenseSummaryItemQueryModel item : dispenseRows) {
            if (item == null || StringUtils.isEmpty(item.getSummaryNo()) || item.getMedReqId() == null) {
                continue;
            }
            String summaryNo = item.getSummaryNo().trim();
            medReqIds.add(item.getMedReqId());
            LinkedHashSet<Long> bucket = medReqIdsBySummaryNo.get(summaryNo);
            if (bucket == null) {
                bucket = new LinkedHashSet<>();
                medReqIdsBySummaryNo.put(summaryNo, bucket);
            }
            bucket.add(item.getMedReqId());
        }
        Map<Long, MedicationRequestListQueryModel> medReqById = new HashMap<>();
        if (!medReqIds.isEmpty()) {
            List<MedicationRequestListQueryModel> medRows =
                medicationRequestQueryService.listMedicationRequestListModelsByIds(new ArrayList<>(medReqIds));
            if (medRows != null) {
                for (MedicationRequestListQueryModel med : medRows) {
                    if (med != null && med.getId() != null) {
                        medReqById.put(med.getId(), med);
                    }
                }
            }
        }
        for (Map.Entry<String, LinkedHashSet<Long>> entry : medReqIdsBySummaryNo.entrySet()) {
            boolean hit = false;
            for (Long medReqId : entry.getValue()) {
                MedicationRequestListQueryModel med = medReqById.get(medReqId);
                String prescriptionNo = null;
                if (med != null) {
                    prescriptionNo = med.getPrescriptionNo();
                }
                // 任一方号 AA → 整单视为麻醉申请汇总
                if (anesthesiaApplyScopeSupport.matchesAnesthesiaApply(prescriptionNo)) {
                    hit = true;
                    break;
                }
            }
            result.put(entry.getKey(), hit);
        }
        return result;
    }

    /**
     * 断言单号落在已解析的管辖病区可见集合内（批量发送/撤销复用同一集合，避免重复反查）。
     *
     * @param summaryNo          汇总单号
     * @param visibleSummaryNos  管辖病区可见单号集合
     * @throws BusinessException EX-IP-SUM-103 不可见或不存在
     */
    private void assertSummaryNoInVisibleSet(String summaryNo, Set<String> visibleSummaryNos) {
        if (StringUtils.isEmpty(summaryNo)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
        // 可见集合为空或未命中：视为无权/不存在
        if (visibleSummaryNos == null || !visibleSummaryNos.contains(summaryNo.trim())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
    }

    /**
     * 为汇总单头回填申领科室（申请方登录科室；历史单回落病区；打印 IF-IP-SUM-07 依赖）。
     *
     * @param header    已装配的单头；null 时跳过
     * @param summaryNo 汇总单号（用于历史回落反查发放行就诊）
     */
    private void enrichSlipHeaderApplicantDepartment(
        NurseStationDispenseSummarySlipHeaderDto header,
        String summaryNo) {
        if (header == null || StringUtils.isEmpty(summaryNo)) {
            return;
        }
        // Pre：优先单据记下的登录科室（麻醉室申请应显示麻醉室，而非患者病区科室）
        String loginDeptName = this.resolveApplicantLoginDepartmentName(
            header.getApplicantId(), header.getConsumingOrganizationId());
        if (StringUtils.isNotEmpty(loginDeptName)) {
            header.setApplicantDepartmentName(loginDeptName);
            return;
        }
        // 历史单无 consumingOrganizationId：回落病区主挂靠科室
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows =
            medicationDispenseQueryService.listMedicationDispensesBySummaryNo(summaryNo);
        List<Long> encounterIds = this.collectEncounterIdsFromSummaryItems(dispenseRows);
        header.setApplicantDepartmentName(
            medicationSummaryApplicantDepartmentResolver.resolveByEncounterIds(encounterIds));
    }

    /**
     * 为当前页汇总单头批量回填申领科室（列表 IF-IP-SUM-02；申请方登录科室优先）。
     *
     * <p>一次按页内单号批量解析登录科室名；仅历史空 consuming 的单再走病区回落，避免逐单 N+1。</p>
     *
     * @param rows 单头列表；null/空跳过
     */
    private void enrichSlipHeadersApplicantDepartment(List<NurseStationDispenseSummarySlipHeaderDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> organizationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> fallbackApplicantIds = new LinkedHashSet<>();
        for (NurseStationDispenseSummarySlipHeaderDto row : rows) {
            if (row == null) {
                continue;
            }
            if (row.getConsumingOrganizationId() != null) {
                organizationIds.add(row.getConsumingOrganizationId());
            } else if (row.getApplicantId() != null) {
                fallbackApplicantIds.add(row.getApplicantId());
            }
        }
        Map<Long, Long> orgIdByApplicantId = new HashMap<>();
        if (!fallbackApplicantIds.isEmpty()) {
            for (Long applicantId : fallbackApplicantIds) {
                Practitioner applicant = practitionerQueryService.findById(applicantId);
                // 申领人默认登录科室可回落为展示名
                if (applicant != null && applicant.getOrgId() != null) {
                    orgIdByApplicantId.put(applicantId, applicant.getOrgId());
                    organizationIds.add(applicant.getOrgId());
                }
            }
        }
        Map<Long, String> organizationNameById = Map.of();
        if (!organizationIds.isEmpty()) {
            organizationNameById = organizationQueryService.mapNamesByIds(organizationIds);
        }
        List<String> needWardFallbackSummaryNos = new ArrayList<>();
        for (NurseStationDispenseSummarySlipHeaderDto row : rows) {
            if (row == null || StringUtils.isEmpty(row.getBusNo())) {
                continue;
            }
            Long organizationId = row.getConsumingOrganizationId();
            // 单据未记登录科室：尝试申领人默认科室
            if (organizationId == null && row.getApplicantId() != null) {
                organizationId = orgIdByApplicantId.get(row.getApplicantId());
            }
            String name = null;
            if (organizationId != null) {
                name = organizationNameById.get(organizationId);
            }
            if (StringUtils.isNotEmpty(name)) {
                row.setApplicantDepartmentName(name.trim());
            } else {
                row.setApplicantDepartmentName("");
                needWardFallbackSummaryNos.add(row.getBusNo().trim());
            }
        }
        // 仍无法解析：按病区主挂靠科室回落（仅历史脏数据）
        if (needWardFallbackSummaryNos.isEmpty()) {
            return;
        }
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows =
            medicationDispenseQueryService.listMedicationDispensesBySummaryNos(needWardFallbackSummaryNos);
        Map<String, List<Long>> encounterIdsBySummaryNo = new HashMap<>();
        for (String summaryNo : needWardFallbackSummaryNos) {
            encounterIdsBySummaryNo.put(summaryNo, new ArrayList<>());
        }
        for (MedicationDispenseSummaryItemQueryModel item : dispenseRows) {
            if (item == null || StringUtils.isEmpty(item.getSummaryNo()) || item.getEncounterId() == null) {
                continue;
            }
            String summaryNo = item.getSummaryNo().trim();
            List<Long> bucket = encounterIdsBySummaryNo.get(summaryNo);
            if (bucket == null) {
                continue;
            }
            if (!bucket.contains(item.getEncounterId())) {
                bucket.add(item.getEncounterId());
            }
        }
        Map<String, String> wardDeptBySummaryNo =
            medicationSummaryApplicantDepartmentResolver.resolveNamesByEncounterIdGroups(
                encounterIdsBySummaryNo);
        for (NurseStationDispenseSummarySlipHeaderDto row : rows) {
            if (row == null || StringUtils.isEmpty(row.getBusNo())) {
                continue;
            }
            // 已有登录科室名：不覆盖
            if (StringUtils.isNotEmpty(row.getApplicantDepartmentName())) {
                continue;
            }
            String wardName = wardDeptBySummaryNo.get(row.getBusNo().trim());
            if (wardName == null) {
                row.setApplicantDepartmentName("");
            } else {
                row.setApplicantDepartmentName(wardName);
            }
        }
    }

    /**
     * 按 bus_no 精确加载汇总单头 DTO（EX-IP-SUM-103 不存在时抛错）。
     *
     * @param summaryNo 汇总单号
     * @return 匹配的汇总单头
     * @throws BusinessException 单不存在或已失效
     */
    private NurseStationDispenseSummarySlipHeaderDto loadSlipHeaderBySummaryNo(String summaryNo) {
        PageMedicationSummarySlipHeadersRequest pageRequest = new PageMedicationSummarySlipHeadersRequest();
        pageRequest.setPageNo(1);
        pageRequest.setPageSize(1);
        pageRequest.setKeyword(summaryNo);
        SupplyRequestDocumentListQuery listQuery = nurseStationDispenseSummaryMapper.toSupplyRequestDocumentListQuery(
            pageRequest, null);
        Page<MedicationSummarySlipQueryModel> page = medicationSummarySlipLoader.pageMedicationSummarySlips(listQuery);
        List<NurseStationDispenseSummarySlipHeaderDto> headers =
            nurseStationDispenseSummaryMapper.toSlipHeaderDtos(page);
        if (headers.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_103,
                "汇总单不存在或已失效，请刷新");
        }
        for (NurseStationDispenseSummarySlipHeaderDto header : headers) {
            if (header != null && summaryNo.equals(header.getBusNo())) {
                return header;
            }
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
     * 解析汇总单列表查询的目的地 location 过滤（单选非 0 时返回单元素列表）。
     *
     * @param request 列表请求
     * @return purposeLocationId 列表；未指定时 null 表示不过滤
     */
    private List<Long> resolveSummaryPurposeLocationIds(PageMedicationSummarySlipHeadersRequest request) {
        Long purposeLocationId = null;
        if (request != null) {
            purposeLocationId = request.getPurposeLocationId();
        }
        if (purposeLocationId != null && purposeLocationId.longValue() != 0L) {
            List<Long> single = new ArrayList<>();
            single.add(purposeLocationId);
            return single;
        }
        return null;
    }

    /**
     * 断言请求 encounter 均在护士站可见病区范围内（EX-IP-SUM-101）。
     *
     * @param encounterIds 待校验就诊 id
     * @throws BusinessException 空列表或含不可见就诊
     */
    private void requireVisibleEncounters(List<Long> encounterIds, Boolean surgeryAnesthWorkstationScope) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_101,
                "请先选择患者或无权访问");
        }
        List<InpatientEncounterContextQueryModel> visibleRows =
            this.listVisibleEncounterRowsForDispenseSummary(encounterIds, surgeryAnesthWorkstationScope);
        List<Long> visibleEncounterIds = this.retainRequestedVisibleEncounterIds(encounterIds, visibleRows);
        if (visibleEncounterIds.size() != encounterIds.size()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_SUM_101,
                "请先选择患者或无权访问");
        }
    }

    /**
     * 汇总读/写可见就诊：护士病区岗，或麻醉站手麻科室旁路。
     *
     * @param requestedEncounterIds          请求就诊
     * @param surgeryAnesthWorkstationScope  true=手麻科室
     * @return 可见就诊读模型
     */
    private List<InpatientEncounterContextQueryModel> listVisibleEncounterRowsForDispenseSummary(
        List<Long> requestedEncounterIds,
        Boolean surgeryAnesthWorkstationScope) {
        // 麻醉工作站：入院科室 ∈ 手麻配置，不依赖护士病区
        if (Boolean.TRUE.equals(surgeryAnesthWorkstationScope)) {
            Long practitionerId = currentPractitionerResolver.requirePractitionerId(
                InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_101,
                "未绑定医务人员，无法查看麻醉发退药");
            List<Long> orgIds = surgeryAnesthWorkstationOrgScopeSupport.requireSurgeryAnesthOrganizationIds(
                practitionerId, InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_102);
            InpatientEncounterPageQuery orgQuery = new InpatientEncounterPageQuery();
            orgQuery.setOrganizationIds(orgIds);
            orgQuery.setEncounterIdsIn(requestedEncounterIds);
            List<InpatientEncounterContextQueryModel> orgVisible =
                EncounterContextReader.listInpatientEncounterContexts(orgQuery);
            if (orgVisible == null) {
                return new ArrayList<>();
            }
            return orgVisible;
        }
        List<Long> managedWardIds = managedWardLocationIdsResolver.listManagedWardLocationIdsOrEmpty();
        InpatientEncounterPageQuery query = nurseStationDispenseSummaryMapper.toInpatientEncounterPageQuery(
            requestedEncounterIds, managedWardIds);
        List<InpatientEncounterContextQueryModel> visibleRows =
            EncounterContextReader.listInpatientEncounterContexts(query);
        if (visibleRows == null) {
            return new ArrayList<>();
        }
        return visibleRows;
    }

    /**
     * 候选汇总单号 ∩ 指定就诊（麻醉站选中患者）。
     *
     * @param candidateSummaryNos 时段候选单号
     * @param encounterIds        选中就诊
     * @return 命中单号（保持候选序）
     */
    private List<String> retainSummaryNosVisibleUnderEncounterIds(
        List<String> candidateSummaryNos,
        List<Long> encounterIds) {
        if (candidateSummaryNos == null || candidateSummaryNos.isEmpty()) {
            return List.of();
        }
        if (encounterIds == null || encounterIds.isEmpty()) {
            return List.of();
        }
        Set<Long> encounterIdSet = new HashSet<>(encounterIds);
        Map<String, List<Long>> encounterIdsBySummaryNo =
            medicationDispenseQueryService.indexEncounterIdsBySummaryNos(candidateSummaryNos);
        List<String> retained = new ArrayList<>();
        for (String summaryNo : candidateSummaryNos) {
            if (StringUtils.isEmpty(summaryNo)) {
                continue;
            }
            String trimmed = summaryNo.trim();
            List<Long> slipEncounterIds = encounterIdsBySummaryNo.get(trimmed);
            if (slipEncounterIds == null || slipEncounterIds.isEmpty()) {
                continue;
            }
            boolean hit = false;
            for (Long encounterId : slipEncounterIds) {
                if (encounterIdSet.contains(encounterId)) {
                    hit = true;
                    break;
                }
            }
            // 同号任一发放行就诊命中选中患者即纳入
            if (hit) {
                retained.add(trimmed);
            }
        }
        return retained;
    }

    /**
     * 从待发药分页结果收集药品定义批量查询键（去重）。
     *
     * @param page 待发药分页
     * @return ProductDefinition 批量 lookup 列表
     */
    private List<ProductDefinitionBatchLookup> collectProductLookupsFromPendingPage(
        Page<MedicationDispensePickupPendingQueryModel> page) {
        if (page == null) {
            return this.collectProductLookupsFromPendingLines(null, null);
        }
        return this.collectProductLookupsFromPendingLines(page.getContent(), null);
    }

    /**
     * 从待汇总扁平行收集药品定义批量查询键（去重）。
     *
     * @param primaryLines 主结果行
     * @param extraLines   附加行；可空
     * @return ProductDefinition 批量 lookup 列表
     */
    private List<ProductDefinitionBatchLookup> collectProductLookupsFromPendingLines(
        List<MedicationDispensePickupPendingQueryModel> primaryLines,
        List<MedicationDispensePickupPendingQueryModel> extraLines) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        Set<String> dedupe = new HashSet<>();
        this.appendProductLookupsFromPendingLines(primaryLines, lookups, dedupe);
        this.appendProductLookupsFromPendingLines(extraLines, lookups, dedupe);
        return lookups;
    }

    /**
     * 将扁平行中的药品 id 追加进 lookup 列表（同复合键去重）。
     *
     * @param lines   待汇总行
     * @param lookups 输出 lookup
     * @param dedupe  已见复合键
     */
    private void appendProductLookupsFromPendingLines(
        List<MedicationDispensePickupPendingQueryModel> lines,
        List<ProductDefinitionBatchLookup> lookups,
        Set<String> dedupe) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        for (MedicationDispensePickupPendingQueryModel row : lines) {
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

    /**
     * 从汇总单明细行收集药品定义批量查询键（去重）。
     *
     * @param domainLines 汇总单明细读模型
     * @return ProductDefinition 批量 lookup 列表
     */
    private List<ProductDefinitionBatchLookup> collectProductLookupsFromSlipLines(
        List<MedicationSummarySlipLineQueryModel> domainLines) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        Set<String> dedupe = new HashSet<>();
        if (domainLines == null) {
            return lookups;
        }
        for (MedicationSummarySlipLineQueryModel row : domainLines) {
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
        return lookups;
    }

    /**
     * 从发放实体列表收集药品定义批量查询键（去重）。
     *
     * @param dispenses 发放行
     * @return ProductDefinition 批量 lookup 列表
     */
    private List<ProductDefinitionBatchLookup> collectProductLookupsFromDispenses(List<MedicationDispense> dispenses) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        Set<String> dedupe = new HashSet<>();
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
     * 从汇总单发放明细收集药品定义批量查询键（去重；IF-IP-SUM-09）。
     *
     * @param dispenseRows 汇总单号下发放行
     * @return ProductDefinition 批量 lookup 列表
     */
    private List<ProductDefinitionBatchLookup> collectProductLookupsFromSummaryItems(
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        Set<String> dedupe = new HashSet<>();
        if (dispenseRows == null) {
            return lookups;
        }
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
        return lookups;
    }

    /**
     * 从汇总单发放明细收集 encounterId（去重保序；IF-IP-SUM-09）。
     *
     * @param dispenseRows 汇总单号下发放行
     * @return encounterId 列表
     */
    private List<Long> collectEncounterIdsFromSummaryItems(
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        if (dispenseRows == null) {
            return new ArrayList<>();
        }
        for (MedicationDispenseSummaryItemQueryModel row : dispenseRows) {
            if (row != null && row.getEncounterId() != null) {
                ids.add(row.getEncounterId());
            }
        }
        return new ArrayList<>(ids);
    }

    /**
     * 从汇总单发放明细收集 medReqId（去重保序；IF-IP-SUM-09）。
     *
     * @param dispenseRows 汇总单号下发放行
     * @return medReqId 列表
     */
    private List<Long> collectMedReqIdsFromSummaryItems(
        List<MedicationDispenseSummaryItemQueryModel> dispenseRows) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        if (dispenseRows == null) {
            return new ArrayList<>();
        }
        for (MedicationDispenseSummaryItemQueryModel row : dispenseRows) {
            if (row != null && row.getMedReqId() != null) {
                ids.add(row.getMedReqId());
            }
        }
        return new ArrayList<>(ids);
    }

    /**
     * 按就诊活动床解析病房（HOUSE）名称：床位 parentId → 病房名。
     *
     * @param encounterById 就诊上下文
     * @return encounterId → 病房名
     */
    private Map<Long, String> resolveHouseNameByEncounterId(
        Map<Long, InpatientEncounterContextQueryModel> encounterById) {
        Map<Long, String> houseNameByEncounterId = new HashMap<>();
        if (encounterById == null || encounterById.isEmpty()) {
            return houseNameByEncounterId;
        }
        Set<Long> bedIds = new HashSet<>();
        for (InpatientEncounterContextQueryModel encounter : encounterById.values()) {
            if (encounter != null && encounter.getBedId() != null) {
                bedIds.add(encounter.getBedId());
            }
        }
        if (bedIds.isEmpty()) {
            return houseNameByEncounterId;
        }
        Map<Long, Location> bedById = locationQueryService.loadLocationEntityMapByIds(bedIds);
        Set<Long> houseIds = new HashSet<>();
        for (Location bed : bedById.values()) {
            if (bed != null && bed.getParentId() != null) {
                houseIds.add(bed.getParentId());
            }
        }
        Map<Long, String> houseNameById = locationQueryService.mapNamesByIds(houseIds);
        for (Map.Entry<Long, InpatientEncounterContextQueryModel> entry : encounterById.entrySet()) {
            InpatientEncounterContextQueryModel encounter = entry.getValue();
            if (encounter == null || encounter.getBedId() == null) {
                continue;
            }
            Location bed = bedById.get(encounter.getBedId());
            if (bed == null || bed.getParentId() == null) {
                continue;
            }
            String houseName = houseNameById.get(bed.getParentId());
            if (StringUtils.isNotEmpty(houseName)) {
                houseNameByEncounterId.put(entry.getKey(), houseName);
            }
        }
        return houseNameByEncounterId;
    }

    /**
     * 按就诊 id 批量加载住院上下文（床号/姓名；IF-IP-SUM-09 展示用，不二次做病区门控）。
     *
     * @param encounterIds 就诊 id
     * @return encounterId → 上下文
     */
    private Map<Long, InpatientEncounterContextQueryModel> loadEncounterContextByIds(List<Long> encounterIds) {
        Map<Long, InpatientEncounterContextQueryModel> map = new HashMap<>();
        if (encounterIds == null || encounterIds.isEmpty()) {
            return map;
        }
        InpatientEncounterPageQuery query =
            nurseStationDispenseSummaryMapper.toInpatientEncounterPageQuery(encounterIds, null);
        List<InpatientEncounterContextQueryModel> rows =
            EncounterContextReader.listInpatientEncounterContexts(query);
        return this.indexEncounters(rows, encounterIds);
    }

    /**
     * 从待发药分页收集 locationId 集合（展示用）。
     *
     * @param page 待发药分页
     * @return locationId 集合
     */
    private Set<Long> collectLocationIdsFromPendingPage(Page<MedicationDispensePickupPendingQueryModel> page) {
        Set<Long> ids = new HashSet<>();
        if (page == null || page.getContent() == null) {
            return ids;
        }
        for (MedicationDispensePickupPendingQueryModel row : page.getContent()) {
            if (row != null && row.getLocationId() != null) {
                ids.add(row.getLocationId());
            }
        }
        return ids;
    }

    /**
     * 待汇总页按 procedureId 批量挂接 {@code recorded_time}（领药时间列展示轴）。
     *
     * <p>勾选/截止逻辑仍锚 {@code plannedDispenseTime}；本方法仅补展示用执行时刻。</p>
     *
     * @param page 待汇总发放分页
     * @return procedureId → recorded_time；无 procedure 或无 recorded 时不入 Map
     */
    private Map<Long, LocalDateTime> indexRecordedTimeByProcedureIdFromPendingPage(
        Page<MedicationDispensePickupPendingQueryModel> page) {
        Map<Long, LocalDateTime> recordedByProcedureId = new HashMap<>();
        if (page == null || page.getContent() == null || page.getContent().isEmpty()) {
            return recordedByProcedureId;
        }
        Set<Long> procedureIds = new HashSet<>();
        for (MedicationDispensePickupPendingQueryModel row : page.getContent()) {
            if (row != null && row.getProcedureId() != null) {
                procedureIds.add(row.getProcedureId());
            }
        }
        if (procedureIds.isEmpty()) {
            return recordedByProcedureId;
        }
        List<Procedure> procedures = procedureQueryService.listByIds(procedureIds);
        for (Procedure procedure : procedures) {
            if (procedure == null || procedure.getId() == null || procedure.getRecordedTime() == null) {
                continue;
            }
            recordedByProcedureId.put(procedure.getId(), procedure.getRecordedTime());
        }
        return recordedByProcedureId;
    }

    /**
     * 按 id 逐条加载 Location 实体（可选存在）。
     *
     * @param locationIds 位置 id 集合
     * @return 已存在的 Location 列表
     */
    private List<Location> loadLocations(Set<Long> locationIds) {
        List<Location> locations = new ArrayList<>();
        if (locationIds == null) {
            return locations;
        }
        for (Long locationId : locationIds) {
            if (locationId == null) {
                continue;
            }
            locationQueryService.findOptionalById(locationId).ifPresent(locations::add);
        }
        return locations;
    }

    /**
     * 从创建汇总请求收集 dispenseId（去重保序）。
     *
     * @param request 创建请求
     * @return dispenseId 列表
     */
    private List<Long> collectDispenseIdsFromWriteRequest(CreateMedicationSummaryRequest request) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (CreateMedicationSummaryDispenseItemDto item : request.getDispenseItems()) {
            if (item != null && item.getDispenseId() != null) {
                ids.add(item.getDispenseId());
            }
        }
        return new ArrayList<>(ids);
    }

    /**
     * 从创建汇总请求收集 encounterId（去重保序）。
     *
     * @param request 创建请求
     * @return encounterId 列表
     */
    private List<Long> collectEncounterIdsFromWriteRequest(CreateMedicationSummaryRequest request) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (CreateMedicationSummaryDispenseItemDto item : request.getDispenseItems()) {
            if (item != null && item.getEncounterId() != null) {
                ids.add(item.getEncounterId());
            }
        }
        return new ArrayList<>(ids);
    }

    /**
     * 从合并分组收集全部 dispenseId（去重保序）。
     *
     * @param groups 汇总合并分组
     * @return dispenseId 列表
     */
    private List<Long> collectDispenseIdsFromGroups(List<SummaryMergeGroup> groups) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        if (groups == null) {
            return new ArrayList<>();
        }
        for (SummaryMergeGroup group : groups) {
            if (group == null || group.getDispenseIds() == null) {
                continue;
            }
            for (Long dispenseId : group.getDispenseIds()) {
                if (dispenseId != null) {
                    ids.add(dispenseId);
                }
            }
        }
        return new ArrayList<>(ids);
    }

    /**
     * 医嘱执行列表 → id 索引 Map。
     *
     * @param executeOrders 医嘱读模型列表
     * @return medReqId → 读模型
     */
    private Map<Long, MedicationRequestListQueryModel> indexMedReqById(
        List<MedicationRequestListQueryModel> executeOrders) {
        Map<Long, MedicationRequestListQueryModel> map = new HashMap<>();
        if (executeOrders == null) {
            return map;
        }
        for (MedicationRequestListQueryModel row : executeOrders) {
            if (row != null && row.getId() != null) {
                map.put(row.getId(), row);
            }
        }
        return map;
    }

    /**
     * 可见就诊上下文 → encounterId 索引（限 visibleEncounterIds 子集）。
     *
     * @param visibleRows          可见就诊行
     * @param visibleEncounterIds  允许的 encounterId
     * @return encounterId → 上下文
     */
    private Map<Long, InpatientEncounterContextQueryModel> indexEncounters(
        List<InpatientEncounterContextQueryModel> visibleRows,
        List<Long> visibleEncounterIds) {
        Map<Long, InpatientEncounterContextQueryModel> map = new HashMap<>();
        Set<Long> idSet = new HashSet<>(visibleEncounterIds);
        if (visibleRows == null) {
            return map;
        }
        for (InpatientEncounterContextQueryModel row : visibleRows) {
            if (row != null && row.getEncounterId() != null && idSet.contains(row.getEncounterId())) {
                map.put(row.getEncounterId(), row);
            }
        }
        return map;
    }

    /**
     * Long id 列表去重并保持顺序。
     *
     * @param ids 原始 id 列表
     * @return 去重后的 id
     */
    private List<Long> distinctIds(List<Long> ids) {
        LinkedHashSet<Long> set = new LinkedHashSet<>();
        if (ids != null) {
            for (Long id : ids) {
                if (id != null) {
                    set.add(id);
                }
            }
        }
        return new ArrayList<>(set);
    }

    /**
     * 按请求顺序保留可见 encounter 交集（护士站病区过滤后）。
     *
     * @param requestedEncounterIds 请求就诊 id
     * @param visibleRows           可见就诊上下文
     * @return 可见且被请求的 encounterId（保序）
     */
    private List<Long> retainRequestedVisibleEncounterIds(
        List<Long> requestedEncounterIds,
        List<InpatientEncounterContextQueryModel> visibleRows) {
        if (requestedEncounterIds == null || requestedEncounterIds.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> visibleIdSet = new HashSet<>();
        if (visibleRows != null) {
            for (InpatientEncounterContextQueryModel row : visibleRows) {
                if (row != null && row.getEncounterId() != null) {
                    visibleIdSet.add(row.getEncounterId());
                }
            }
        }
        List<Long> result = new ArrayList<>();
        for (Long encounterId : requestedEncounterIds) {
            if (encounterId != null && visibleIdSet.contains(encounterId)) {
                result.add(encounterId);
            }
        }
        return result;
    }

    /**
     * 长临筛选项是否合法（全部/长期/临时）。
     *
     * @param therapy 筛选项 code
     * @return 允许为 true
     */
    private boolean isAllowedTherapyFilter(String therapy) {
        if (InpatientNurseStationConstants.THERAPY_FILTER_ALL.equals(therapy)) {
            return true;
        }
        if (InpatientNurseStationConstants.THERAPY_FILTER_LONG.equals(therapy)) {
            return true;
        }
        if (InpatientNurseStationConstants.THERAPY_FILTER_TEMP.equals(therapy)) {
            return true;
        }
        return false;
    }
}
