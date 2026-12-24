/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.medicaltechworkload.service;

import com.zxplat.application.report.nurseworkload.dto.NurseConsumableDetailExportRowDto;
import com.zxplat.application.report.nurseworkload.dto.NurseConsumableDetailRowDto;
import com.zxplat.application.report.nurseworkload.dto.NurseConsumableItemChipDto;
import com.zxplat.application.report.nurseworkload.dto.NurseConsumableSummaryRowDto;
import com.zxplat.application.report.nurseworkload.dto.NurseExecutionDetailExportRowDto;
import com.zxplat.application.report.nurseworkload.dto.NurseExecutionDetailRowDto;
import com.zxplat.application.report.nurseworkload.dto.NurseExecutionSummaryRowDto;
import com.zxplat.application.report.nurseworkload.dto.NurseWorkloadNurseCardDto;
import com.zxplat.application.report.nurseworkload.dto.NurseWorkloadStationCardDto;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.application.report.nurseworkload.mapper.NurseWorkloadReportMapper;
import com.zxplat.application.report.medicaltechworkload.request.ExportMedicalTechWorkloadDetailRequest;
import com.zxplat.application.report.medicaltechworkload.request.ListMedicalTechWorkloadStaffCardsRequest;
import com.zxplat.application.report.medicaltechworkload.request.LoadMedicalTechWorkloadFormInitRequest;
import com.zxplat.application.report.medicaltechworkload.request.MedicalTechWorkloadQueryRequest;
import com.zxplat.application.report.medicaltechworkload.request.PageMedicalTechConsumableWorkloadDetailRequest;
import com.zxplat.application.report.medicaltechworkload.request.PageMedicalTechExecutionWorkloadDetailRequest;
import com.zxplat.application.report.nurseworkload.response.ExportNurseWorkloadDetailResponse;
import com.zxplat.application.report.nurseworkload.response.ListNurseWorkloadNurseCardsResponse;
import com.zxplat.application.report.nurseworkload.response.LoadNurseWorkloadFormInitResponse;
import com.zxplat.application.report.nurseworkload.response.PageNurseConsumableWorkloadDetailResponse;
import com.zxplat.application.report.nurseworkload.response.PageNurseExecutionWorkloadDetailResponse;
import com.zxplat.application.report.nurseworkload.response.SummarizeNurseConsumableWorkloadResponse;
import com.zxplat.application.report.nurseworkload.response.SummarizeNurseExecutionWorkloadResponse;
import com.zxplat.application.shared.chargediscount.ChargeDiscountApplySupport;
import com.zxplat.application.report.nurseworkload.support.NurseWorkloadAssembler;
import com.zxplat.application.report.nurseworkload.support.NurseWorkloadAmountEnricher;
import com.zxplat.application.report.nurseworkload.support.NurseWorkloadExportLoopResult;
import com.zxplat.domain.administration.devicedefinition.entity.DeviceDefinition;
import com.zxplat.domain.administration.devicedefinition.service.DeviceDefinitionQueryService;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.workflow.devicedispense.entity.DeviceDispense;
import com.zxplat.domain.clinical.procedure.queries.NurseWorkloadPageQuery;
import com.zxplat.domain.clinical.procedure.queries.model.NurseExecutionCategorySummaryQueryModel;
import com.zxplat.domain.clinical.procedure.queries.model.NurseExecutionWorkloadDetailQueryModel;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InventoryWarehouseDetailExportConstants;
import com.zxplat.domain.share.constants.MedicalTechWorkloadConstants;
import com.zxplat.domain.share.constants.NurseWorkloadExportConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.constants.PlatformRoleCodeConstants;
import com.zxplat.domain.workflow.activitydefinition.entity.ActivityDefinition;
import com.zxplat.domain.workflow.activitydefinition.service.ActivityDefinitionQueryService;
import com.zxplat.domain.workflow.devicedispense.queries.model.NurseConsumableHvcmSummaryQueryModel;
import com.zxplat.domain.workflow.devicedispense.queries.model.NurseConsumableWorkloadDetailQueryModel;
import com.zxplat.domain.workflow.devicedispense.service.DeviceDispenseQueryService;
import com.zxplat.domain.workflow.devicerequest.service.DeviceRequestQueryService;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.practitioner.PractitionerRoleScopeLoader;
import com.zxplat.application.shared.report.WorkloadOrganizationIdSupport;
import com.zxplat.application.report.nurseworkload.support.NurseWorkloadLoader;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 医技工作量统计只读报表编排（AS-RPT-019 IF-RPT-MTW-01～06）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>{@link NurseWorkloadLoader}：就诊 scope / 耗材开关 / SR·hvcm 预解析</li>
 *   <li>{@link ProcedureQueryService} / {@link DeviceDispenseQueryService}：净执行与耗材发放读侧</li>
 *   <li>{@link NurseWorkloadAssembler}：汇总合计与明细 enrich</li>
 *   <li>{@link NurseWorkloadReportMapper}：Request ↔ Query / Response 映射</li>
 * </ul>
 * <p>接入：AppServiceControllerRegistrar → POST /api/app/medicalTechWorkloadReport/{methodName}；不另写 RestController。</p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MedicalTechWorkloadReportAppService {

    /** 操作员 Gate（登录上下文；非数据权限 Gate）。 */
    private final CurrentOperatorResolver currentOperatorResolver;

    /** 医技工作量 scope 预解析。 */
    private final NurseWorkloadLoader nurseWorkloadLoader;

    /** 诊疗执行读侧。 */
    private final ProcedureQueryService procedureQueryService;

    /** 耗材发放读侧。 */
    private final DeviceDispenseQueryService deviceDispenseQueryService;

    /** ServiceRequest 批量 enrich。 */
    private final ServiceRequestQueryService serviceRequestQueryService;

    /** ActivityDefinition 批量 enrich。 */
    private final ActivityDefinitionQueryService activityDefinitionQueryService;

    /** DeviceRequest 批量 enrich。 */
    private final DeviceRequestQueryService deviceRequestQueryService;

    /** DeviceDefinition 批量 enrich。 */
    private final DeviceDefinitionQueryService deviceDefinitionQueryService;

    /** 执业者读侧。 */
    private final PractitionerQueryService practitionerQueryService;

    /** 患者读侧。 */
    private final PatientQueryService patientQueryService;

    /** 就诊读侧。 */
    private final EncounterQueryService encounterQueryService;

    /** 科室主数据读侧（工作科室下拉：仅医技 TECH）。 */
    private final OrganizationQueryService organizationQueryService;

    /** 库位读侧（耗材发放房 → 挂靠科室，站卡按科分桶）。 */
    private final LocationQueryService locationQueryService;

    /** 医技岗位人员加载。 */
    private final PractitionerRoleScopeLoader practitionerRoleScopeLoader;

    /** 术语展示名加载。 */
    private final TerminologyOptionLoader terminologyOptionLoader;

    /** 汇总/明细 enrich。 */
    private final NurseWorkloadAssembler nurseWorkloadAssembler;

    /** 明细金额 enrich。 */
    private final NurseWorkloadAmountEnricher nurseWorkloadAmountEnricher;

    /** 是否已配置有效折扣（ACTIVE 计数）。 */
    private final ChargeDiscountApplySupport chargeDiscountApplySupport;

    /** Request/Response 映射。 */
    private final NurseWorkloadReportMapper nurseWorkloadReportMapper;

    /**
     * IF-RPT-MTW-01：页面初始化（默认门诊+当日+工作科室与人员下拉）。
     *
     * @param request 可选 encounterScope / organizationIds（刷新科室下拉与医技人员下拉口径）
     * @return 初始化响应
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_101} 初始化失败
     */
    public LoadNurseWorkloadFormInitResponse loadMedicalTechWorkloadFormInit(
        @Valid LoadMedicalTechWorkloadFormInitRequest request) {
        try {
            // Gate：须已登录，否则无法进入报表页
            this.currentOperatorResolver.requireOperatorId(
                ErrorCodeConstants.RPT_MTW_101,
                "页面配置加载失败，请稍后重试");
            // Gate：租户上下文须可用（AS-RPT-019-SDD §3.2）
            this.requireTenantId();
            // Pre：医技岗；已选工作科室（可多选）时按岗位 org_id 并集收窄
            List<Long> workDepartmentIds = List.of();
            if (request != null) {
                workDepartmentIds = WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                    request.getOrganizationIds(), request.getOrganizationId());
            }
            List<Practitioner> nurses = this.listMedicalTechPractitionersByWorkDepartments(workDepartmentIds);
            // Asm：默认门诊+当日、就诊范围 / 工作科室 / 人员下拉
            LoadNurseWorkloadFormInitResponse response = new LoadNurseWorkloadFormInitResponse();
            LocalDate today = LocalDate.now();
            response.setDefaultEncounterScope(MedicalTechWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT);
            response.setDefaultDateFrom(today);
            response.setDefaultDateTo(today);
            response.setEncounterScopeOptions(this.buildEncounterScopeOptions());
            // Pre：就诊范围入参空则默认门诊（工作科室下拉不随就诊域变化）
            String organizationScope = MedicalTechWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT;
            if (request != null && StringUtils.isNotEmpty(request.getEncounterScope())) {
                organizationScope = request.getEncounterScope().trim();
            }
            // Pre：工作科室下拉 = TECH 医技科，不随门诊/住院收窄
            response.setOrganizationOptions(this.buildOrganizationOptions(organizationScope));
            response.setNurseOptions(this.buildStaffOptions(nurses));
            response.setDiscountFeatureEnabled(this.chargeDiscountApplySupport.isDiscountFeatureEnabled());
            return response;
        } catch (BusinessException businessException) {
            // Gate：业务异常原样抛出，不包装为 101
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("医技工作量页初始化失败", runtimeException);
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_101,
                "页面配置加载失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * IF-RPT-MTW-02：诊疗执行汇总查询。
     *
     * @param request 筛选条件
     * @return 汇总响应
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_102} 筛选项非法；
     *         {@link ErrorCodeConstants#RPT_MTW_104} 查询失败
     */
    public SummarizeNurseExecutionWorkloadResponse summarizeMedicalTechExecutionWorkload(
        @Valid MedicalTechWorkloadQueryRequest request) {
        // Gate：门诊/住院与日期窗必填且合法
        this.validateMedicalTechWorkloadQueryRequest(
            request.getEncounterScope(),
            request.getDateFrom(),
            request.getDateTo());
        // Pre：Request → 领域 Query（§3.3 序号 2）
        NurseWorkloadPageQuery query = this.nurseWorkloadReportMapper.toNurseWorkloadPageQuery(request);
        // Pre：工作科室 → 该科医技人员集合（科室合计）
        this.applyWorkDepartmentScope(
            query,
            WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                request.getOrganizationIds(), request.getOrganizationId()));
        // Pre：就诊 scope + SR 类目；跳过耗材 hvcm（诊疗 IF 不需要）
        this.prepareMedicalTechWorkloadQueryScopesSafely(query, true, false);
        // Pre：按 category_enum 汇总净 COMPLETED 次数（§3.3 序号 4）
        List<NurseExecutionCategorySummaryQueryModel> summaries = this.executeQuerySafely(
            () -> this.procedureQueryService.summarizeNurseExecutionWorkloadByCategory(query));
        // Pre：activity_category_code 术语展示名（§3.3 序号 5）
        Map<String, String> categoryLabelMap = this.terminologyOptionLoader.buildLabelMap(
            TerminologyCodeSystemNameConstants.ACTIVITY_CATEGORY_CODE);
        // Asm：汇总行 + totalExecutionCount 页脚合计（§3.3 序号 6～7）
        SummarizeNurseExecutionWorkloadResponse response =
            this.nurseWorkloadAssembler.buildExecutionSummaryResponse(summaries, categoryLabelMap);
        NurseExecutionAmountTotals executionTotals = this.sumExecutionAmountsForQuery(query);
        response.setTotalSaleAmount(executionTotals.saleAmount());
        response.setTotalDiscountAmount(executionTotals.discountAmount());
        response.setTotalActualReceivedAmount(executionTotals.actualReceivedAmount());
        response.setTotalPurchaseAmount(null);
        return response;
    }

    /**
     * IF-RPT-MTW-03：诊疗执行明细分页查询。
     *
     * @param request 筛选与分页
     * @return 明细分页响应
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_102} 筛选项非法；
     *         {@link ErrorCodeConstants#RPT_MTW_104} 查询失败
     */
    public PageNurseExecutionWorkloadDetailResponse pageMedicalTechExecutionWorkloadDetail(
        @Valid PageMedicalTechExecutionWorkloadDetailRequest request) {
        // Gate：筛选项与 IF-02 一致
        this.validateMedicalTechWorkloadQueryRequest(
            request.getEncounterScope(),
            request.getDateFrom(),
            request.getDateTo());
        // Pre：Request → Query（含分页键；§3.4 序号 2）
        NurseWorkloadPageQuery query = this.nurseWorkloadReportMapper.toNurseWorkloadPageQuery(request);
        // Pre：工作科室 → 该科医技人员集合；单人明细优先（医技岗）
        this.applyWorkDepartmentScope(
            query,
            WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                request.getOrganizationIds(), request.getOrganizationId()));
        // Pre：就诊 scope + SR 类目；跳过耗材 hvcm
        this.prepareMedicalTechWorkloadQueryScopesSafely(query, true, false);
        // Pre：净 COMPLETED 明细分页，recorded_time DESC（§3.4 序号 4）
        Page<NurseExecutionWorkloadDetailQueryModel> page = this.executeQuerySafely(
            () -> this.procedureQueryService.pageNurseExecutionWorkloadDetail(query));
        List<NurseExecutionDetailRowDto> rows = this.mapExecutionDetailRows(page.getContent());
        // Pre：批量 SR / Activity / 人患就诊 + 类目术语（§3.4 序号 5～11）
        NurseWorkloadAssembler.NurseWorkloadExecutionDetailEnrichmentContext enrichmentContext =
            this.buildExecutionDetailEnrichmentContext(rows);
        // Asm：回填 GenerateSource、项目名等展示字段（§3.4 序号 12）
        this.nurseWorkloadAssembler.enrichExecutionDetailRows(rows, enrichmentContext);
        this.nurseWorkloadAmountEnricher.enrichExecutionDetailAmounts(rows, query.getRequestingOrgId());
        // Asm：组装分页响应（§3.4 序号 13）
        PageNurseExecutionWorkloadDetailResponse response = new PageNurseExecutionWorkloadDetailResponse();
        response.setTotal(page.getTotalElements());
        int resolvedPageNo = 1;
        if (query.getPageNo() != null) {
            resolvedPageNo = query.getPageNo();
        }
        response.setPageNo(resolvedPageNo);
        int resolvedPageSize = MedicalTechWorkloadConstants.DEFAULT_PAGE_SIZE;
        if (query.getPageSize() != null) {
            resolvedPageSize = query.getPageSize();
        }
        response.setPageSize(resolvedPageSize);
        response.setRows(rows);
        return response;
    }

    /**
     * IF-RPT-MTW-04：耗材使用汇总查询。
     *
     * @param request 筛选条件
     * @return 汇总响应
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_102} 筛选项非法；
     *         {@link ErrorCodeConstants#RPT_MTW_104} 查询失败
     */
    public SummarizeNurseConsumableWorkloadResponse summarizeMedicalTechConsumableWorkload(
        @Valid MedicalTechWorkloadQueryRequest request) {
        // Gate：筛选项合法
        this.validateMedicalTechWorkloadQueryRequest(
            request.getEncounterScope(),
            request.getDateFrom(),
            request.getDateTo());
        // Pre：Request → Query（§3.5 序号 2）
        NurseWorkloadPageQuery query = this.nurseWorkloadReportMapper.toNurseWorkloadPageQuery(request);
        // Pre：工作科室人员岗池仅诊疗用；耗材改发放房挂靠轴（见下）
        this.applyWorkDepartmentScope(
            query,
            WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                request.getOrganizationIds(), request.getOrganizationId()));
        // Pre：就诊 scope + 耗材 hvcm；跳过 SR 类目
        this.prepareMedicalTechWorkloadQueryScopesSafely(query, false, true);
        // Pre：耗材归 TECH 发放房（或父科）；禁止再套医技岗执行人
        this.applyMedicalTechConsumableAttributionScope(
            query,
            WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                request.getOrganizationIds(), request.getOrganizationId()));
        // Pre：按 hvcm_flag 汇总发放数量（§3.5 序号 4）
        List<NurseConsumableHvcmSummaryQueryModel> summaries = this.executeQuerySafely(
            () -> this.deviceDispenseQueryService.summarizeNurseConsumableWorkloadByHvcm(query));
        // Asm：汇总行 + totalQuantity 页脚合计（§3.5 序号 5～6）
        SummarizeNurseConsumableWorkloadResponse response =
            this.nurseWorkloadAssembler.buildConsumableSummaryResponse(summaries);
        // Pre：售价/进价同一次事实扫描 + 分块 enrich，禁止为页脚扫库两次
        NurseConsumableAmountTotals consumableTotals = this.sumConsumableAmountsForQuery(query);
        response.setTotalSaleAmount(consumableTotals.saleAmount());
        response.setTotalDiscountAmount(consumableTotals.discountAmount());
        response.setTotalActualReceivedAmount(consumableTotals.actualReceivedAmount());
        response.setTotalPurchaseAmount(consumableTotals.purchaseAmount());
        return response;
    }

    /**
     * 护士卡片墙批量查询：诊疗+耗材事实一次加载后按护士分桶（轻量 enrich，禁止患者/就诊展示装载）。
     *
     * <p>未选工作科室时同趟回 {@code stationCards}（**BR-RPT-MTW-024**），供前端先医技科室后个人；
     * 总览跳过 chip/类目展示装载且 {@code cards=[]}（钻取再拉个人卡）；岗位归属一次批量，禁止按站 N+1。
     * 已选科室仅护士卡，stationCards 空列表。</p>
     *
     * @param request 与汇总同筛选
     * @return 已选科室：有数据护士卡；未选科室：站卡 + 空 cards + 页脚 totals
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_102}/{@link ErrorCodeConstants#RPT_MTW_104}
     */
    public ListNurseWorkloadNurseCardsResponse listMedicalTechWorkloadStaffCards(
        @Valid ListMedicalTechWorkloadStaffCardsRequest request) {
        // Gate：筛选项合法
        this.validateMedicalTechWorkloadQueryRequest(
            request.getEncounterScope(),
            request.getDateFrom(),
            request.getDateTo());
        NurseWorkloadPageQuery query = new NurseWorkloadPageQuery();
        query.setEncounterScope(request.getEncounterScope());
        query.setDateFrom(request.getDateFrom());
        query.setDateTo(request.getDateTo());
        // 显式开立科室金额收窄（若前端仍传）；科室统计主路径用 organizationIds→执行科 IN
        query.setRequestingOrgId(request.getRequestingOrgId());
        List<Long> selectedWorkDepartments = WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
            request.getOrganizationIds(), request.getOrganizationId());
        // Pre：工作科室（可多选）→ 申请执行科 IN（卡片仅所选科）
        this.applyWorkDepartmentScope(query, selectedWorkDepartments);
        // 未选工作科室 = 医技科室总览：跳过 chip/类目/hvcm 预装（总览只要金额站卡）
        boolean stationOverview = selectedWorkDepartments.isEmpty();
        // Pre：总览<strong>不</strong>按医技岗执行人收窄——事实轴=申请执行科室（SR.org_id / ONLY_TECH）；
        // 护士代执行的 TECH 项目仍计入（BR-RPT-MTW-027）；站卡按事实科装配，不按岗池滤次数
        // Pre：钻取才装 SR 类目 + 耗材 hvcm；总览 false/false，禁止全院月窗先扫一遍 SR/发放只为展示
        this.prepareMedicalTechWorkloadQueryScopesSafely(query, !stationOverview, !stationOverview);
        // Pre：耗材独立 Query——发放房 TECH 轴归属；禁止沿用诊疗岗池把护士扣库行滤成 0
        NurseWorkloadPageQuery consumableQuery = this.copyNurseWorkloadPageQuery(query);
        this.applyMedicalTechConsumableAttributionScope(
            consumableQuery,
            WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                request.getOrganizationIds(), request.getOrganizationId()));
        // Pre：全量事实行一次加载（禁止前端翻页重复扫候选集；须同线程事务，禁止 supplyAsync）
        List<NurseExecutionWorkloadDetailQueryModel> executionModels = this.executeQuerySafely(
            () -> this.procedureQueryService.listNurseExecutionWorkloadDetail(query));
        List<NurseConsumableWorkloadDetailQueryModel> consumableModels = this.executeQuerySafely(
            () -> this.deviceDispenseQueryService.listNurseConsumableWorkloadDetail(consumableQuery));
        List<NurseExecutionDetailRowDto> executionRows = this.mapExecutionDetailRows(executionModels);
        List<NurseConsumableDetailRowDto> consumableRows = this.mapConsumableDetailRows(consumableModels);
        // Gate：无事实行 → 跳过金额 enrich，不返回零站/零卡（医技不含药品轨）
        if (executionRows.isEmpty() && consumableRows.isEmpty()) {
            ListNurseWorkloadNurseCardsResponse empty = new ListNurseWorkloadNurseCardsResponse();
            empty.setStationCards(List.of());
            empty.setCards(List.of());
            empty.setTotalExecutionCount(0L);
            empty.setTotalConsumableQuantity(BigDecimal.ZERO);
            empty.setTotalMedicationSaleAmount(BigDecimal.ZERO);
            return empty;
        }
        // Pre：钻取个人卡才需要类目展示名；总览仅金额
        if (!stationOverview) {
            Map<String, String> categoryLabelMap = this.terminologyOptionLoader.buildLabelMap(
                TerminologyCodeSystemNameConstants.ACTIVITY_CATEGORY_CODE);
            for (NurseExecutionDetailRowDto row : executionRows) {
                if (row == null) {
                    continue;
                }
                String categoryEnum = row.getCategoryEnum();
                if (categoryEnum != null && categoryLabelMap.containsKey(categoryEnum)) {
                    row.setCategoryDisplay(categoryLabelMap.get(categoryEnum));
                } else if (row.getCategoryDisplay() == null) {
                    row.setCategoryDisplay("未分类");
                }
            }
        }
        // Pre：总览站卡只要售价/进价；金额=账单父行（已结+待结）×procedure_id/申请 reqId（医技无药品轨）
        this.nurseWorkloadAmountEnricher.enrichExecutionDetailAmounts(
            executionRows, query.getRequestingOrgId(), stationOverview);
        // Pre：钻取才装耗材品名（chip）；总览金额 enrich 不依赖品名
        if (!stationOverview) {
            this.fillConsumableCardDisplayFields(consumableRows);
        }
        Map<Long, Long> deviceReqIdByDispenseId =
            this.buildDeviceReqIdByDispenseIdForAmountSum(consumableModels);
        this.nurseWorkloadAmountEnricher.enrichConsumableDetailAmounts(
            consumableRows, deviceReqIdByDispenseId, query.getRequestingOrgId(), stationOverview);
        // Asm：页脚合计先于分桶（含无主执行人行，与 IF-02/04 同口径；禁止只加卡片和）
        ListNurseWorkloadNurseCardsResponse response = new ListNurseWorkloadNurseCardsResponse();
        response.setTotalExecutionCount((long) executionRows.size());
        response.setTotalExecutionSaleAmount(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
            this.collectSaleAmounts(executionRows)));
        if (stationOverview) {
            // 总览页脚不展示优惠/实收列 → 置零，免二次汇总
            response.setTotalExecutionDiscountAmount(BigDecimal.ZERO);
            response.setTotalExecutionActualReceivedAmount(BigDecimal.ZERO);
        } else {
            response.setTotalExecutionDiscountAmount(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectDiscountAmounts(executionRows)));
            response.setTotalExecutionActualReceivedAmount(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectActualReceivedAmounts(executionRows)));
        }
        response.setTotalConsumableQuantity(this.sumConsumableQuantities(consumableRows));
        response.setTotalConsumableSaleAmount(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
            this.collectSaleAmountsFromConsumable(consumableRows)));
        if (stationOverview) {
            response.setTotalConsumableDiscountAmount(BigDecimal.ZERO);
            response.setTotalConsumableActualReceivedAmount(BigDecimal.ZERO);
        } else {
            response.setTotalConsumableDiscountAmount(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectDiscountAmountsFromConsumable(consumableRows)));
            response.setTotalConsumableActualReceivedAmount(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectActualReceivedAmountsFromConsumable(consumableRows)));
        }
        response.setTotalConsumablePurchaseAmount(this.sumNullableDetailAmounts(
            this.collectPurchaseAmountsFromConsumable(consumableRows)));
        // 医技与药品无关：页脚药品合计固定 0
        response.setTotalMedicationSaleAmount(BigDecimal.ZERO);
        // Asm：按医技人员分桶组装卡片（无 practitionerId 的行仅进页脚、不进卡片）
        Map<Long, List<NurseExecutionDetailRowDto>> executionByNurse =
            this.bucketExecutionRowsByNurse(executionRows);
        Map<Long, List<NurseConsumableDetailRowDto>> consumableByNurse =
            this.bucketConsumableRowsByNurse(consumableRows);
        LinkedHashSet<Long> nurseIds = new LinkedHashSet<>();
        nurseIds.addAll(executionByNurse.keySet());
        nurseIds.addAll(consumableByNurse.keySet());
        List<NurseWorkloadNurseCardDto> cards = new ArrayList<>();
        for (Long nurseId : nurseIds) {
            List<NurseExecutionDetailRowDto> nurseExecution =
                executionByNurse.getOrDefault(nurseId, List.of());
            List<NurseConsumableDetailRowDto> nurseConsumable =
                consumableByNurse.getOrDefault(nurseId, List.of());
            NurseWorkloadNurseCardDto card = new NurseWorkloadNurseCardDto();
            card.setPractitionerId(nurseId);
            card.setExecutionTotalCount((long) nurseExecution.size());
            card.setExecutionSaleAmountTotal(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectSaleAmounts(nurseExecution)));
            card.setExecutionDiscountAmountTotal(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectDiscountAmounts(nurseExecution)));
            card.setExecutionActualReceivedAmountTotal(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectActualReceivedAmounts(nurseExecution)));
            card.setExecutionPurchaseAmountTotal(null);
            card.setConsumableTotalQuantity(this.sumConsumableQuantities(nurseConsumable));
            card.setConsumableSaleAmountTotal(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectSaleAmountsFromConsumable(nurseConsumable)));
            card.setConsumableDiscountAmountTotal(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectDiscountAmountsFromConsumable(nurseConsumable)));
            card.setConsumableActualReceivedAmountTotal(this.nurseWorkloadAmountEnricher.sumDetailAmounts(
                this.collectActualReceivedAmountsFromConsumable(nurseConsumable)));
            card.setConsumablePurchaseAmountTotal(this.sumNullableDetailAmounts(
                this.collectPurchaseAmountsFromConsumable(nurseConsumable)));
            card.setMedicationSaleTotal(BigDecimal.ZERO);
            // 总览站卡只要金额；chip/类目行仅钻取个人卡需要
            if (stationOverview) {
                card.setExecutionSummaryRows(List.of());
                card.setConsumableSummaryRows(List.of());
                card.setConsumableItemChips(List.of());
            } else {
                card.setExecutionSummaryRows(this.buildExecutionSummaryRowsFromDetails(nurseExecution));
                card.setConsumableSummaryRows(this.buildConsumableSummaryRowsFromDetails(nurseConsumable));
                card.setConsumableItemChips(this.buildConsumableItemChips(nurseConsumable));
            }
            cards.add(card);
        }
        // Asm：未选工作科室 → 按事实科轴装配站卡（与页脚同趟行；禁止按人多岗整卡重加）
        if (stationOverview) {
            response.setStationCards(this.assembleStationCardsFromFactRows(executionRows, consumableRows));
            // 总览前端只用站卡；个人卡钻取再拉，避免巨型 JSON
            response.setCards(List.of());
        } else {
            response.setCards(cards);
            response.setStationCards(List.of());
        }
        return response;
    }

    /**
     * 由已 enrich 的事实行按科分桶装配医技站卡（**BR-RPT-MTW-024**）。
     *
     * <p>归因轴（与页脚同事实、站间互斥，保证站卡加总勾回页脚）：</p>
     * <ul>
     *   <li>诊疗：{@code ServiceRequest.org_id}（及父科回落到 TECH 站）</li>
     *   <li>耗材：发放房 location 挂靠科（及父科回落）</li>
     * </ul>
     * <p>医技与药品无关，站卡不含药品。未回落到 TECH 的事实入「其他」桶，保证站卡加总勾回页脚。</p>
     * <p><strong>禁止</strong>再按「人挂多岗 → 整张人员卡计入多站」——否则 CT/DR 等同岗池会整段重复、上下对不上。</p>
     *
     * @param executionRows  已 enrich 诊疗行
     * @param consumableRows 已 enrich 耗材行
     * @return 医技科室汇总卡（售价降序）
     */
    private List<NurseWorkloadStationCardDto> assembleStationCardsFromFactRows(
        List<NurseExecutionDetailRowDto> executionRows,
        List<NurseConsumableDetailRowDto> consumableRows) {
        List<NurseWorkloadStationCardDto> result = new ArrayList<>();
        List<Organization> organizations = this.listOrganizationsForMedicalTechStationCards();
        if (organizations == null || organizations.isEmpty()) {
            return result;
        }
        Map<Long, Organization> stationOrgById = new LinkedHashMap<>();
        Set<Long> stationOrgIds = new HashSet<>();
        for (Organization organization : organizations) {
            if (organization == null || organization.getId() == null) {
                continue;
            }
            stationOrgById.put(organization.getId(), organization);
            stationOrgIds.add(organization.getId());
        }
        if (stationOrgIds.isEmpty()) {
            return result;
        }
        // Pre：诊疗行 → SR.org；耗材行 → 发放房挂靠科（批量，禁止按行查）
        Map<Long, Long> executionOrgByServiceRequestId =
            this.mapServiceRequestOrgIdByServiceRequestId(executionRows);
        Map<Long, Long> consumableOrgByDispenseId =
            this.mapDispenseLocationOrgIdByDispenseId(consumableRows);
        // Pre：事实挂靠科一次装实体，并向上补祖先，供多层回落 TECH 站
        LinkedHashSet<Long> factOrgIds = new LinkedHashSet<>();
        factOrgIds.addAll(executionOrgByServiceRequestId.values());
        factOrgIds.addAll(consumableOrgByDispenseId.values());
        Map<Long, Organization> orgById = this.loadOrganizationMapByIds(factOrgIds);
        this.expandOrganizationAncestors(orgById);
        Map<Long, MedicalTechStationAgg> aggByOrgId = new LinkedHashMap<>();
        Map<Long, Set<Long>> staffIdsByOrgId = new HashMap<>();
        // Loop：诊疗事实按 SR 执行科入桶（无 TECH 锚点 →「其他」，保证站卡加总勾回页脚）
        if (executionRows != null) {
            for (NurseExecutionDetailRowDto row : executionRows) {
                if (row == null) {
                    continue;
                }
                Long stationOrgId = this.resolveMedicalTechStationOrgId(
                    executionOrgByServiceRequestId.get(row.getServiceRequestId()),
                    stationOrgIds,
                    orgById);
                if (stationOrgId == null) {
                    stationOrgId = MedicalTechWorkloadConstants.UNASSIGNED_STATION_ORG_ID;
                }
                MedicalTechStationAgg agg = this.getOrCreateStationAgg(aggByOrgId, stationOrgId);
                agg.executionCount = agg.executionCount + 1L;
                agg.saleTotal = agg.saleTotal.add(MonetaryAmountSupport.nullToZero(row.getSaleAmount()));
                this.collectStationStaffId(staffIdsByOrgId, stationOrgId, row.getPractitionerId());
            }
        }
        // Loop：耗材事实按发放房挂靠科入桶
        if (consumableRows != null) {
            for (NurseConsumableDetailRowDto row : consumableRows) {
                if (row == null) {
                    continue;
                }
                Long stationOrgId = this.resolveMedicalTechStationOrgId(
                    consumableOrgByDispenseId.get(row.getDispenseId()),
                    stationOrgIds,
                    orgById);
                if (stationOrgId == null) {
                    stationOrgId = MedicalTechWorkloadConstants.UNASSIGNED_STATION_ORG_ID;
                }
                MedicalTechStationAgg agg = this.getOrCreateStationAgg(aggByOrgId, stationOrgId);
                agg.consumableQty = agg.consumableQty.add(
                    MonetaryAmountSupport.nullToZero(row.getQuantity()));
                agg.saleTotal = agg.saleTotal.add(MonetaryAmountSupport.nullToZero(row.getSaleAmount()));
                if (row.getPurchaseAmount() != null) {
                    agg.anyPurchase = true;
                    agg.purchaseTotal = agg.purchaseTotal.add(row.getPurchaseAmount());
                }
                this.collectStationStaffId(staffIdsByOrgId, stationOrgId, row.getPractitionerId());
            }
        }
        for (Map.Entry<Long, MedicalTechStationAgg> entry : aggByOrgId.entrySet()) {
            Long orgId = entry.getKey();
            MedicalTechStationAgg agg = entry.getValue();
            if (agg == null) {
                continue;
            }
            // 处置次数与售价皆零 → 不展示
            if (agg.executionCount <= 0L && agg.saleTotal.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            NurseWorkloadStationCardDto stationCard = new NurseWorkloadStationCardDto();
            stationCard.setOrganizationId(orgId);
            if (MedicalTechWorkloadConstants.UNASSIGNED_STATION_ORG_ID.equals(orgId)) {
                stationCard.setOrganizationName(MedicalTechWorkloadConstants.UNASSIGNED_STATION_ORG_NAME);
            } else {
                Organization organization = stationOrgById.get(orgId);
                String orgName = null;
                if (organization != null) {
                    orgName = organization.getName();
                }
                if (StringUtils.isNotEmpty(orgName)) {
                    stationCard.setOrganizationName(orgName.trim());
                } else {
                    stationCard.setOrganizationName(String.valueOf(orgId));
                }
            }
            Set<Long> staffIds = staffIdsByOrgId.get(orgId);
            int nurseCount = 0;
            if (staffIds != null) {
                nurseCount = staffIds.size();
            }
            stationCard.setNurseCount(nurseCount);
            stationCard.setExecutionTotalCount(agg.executionCount);
            stationCard.setConsumableTotalQuantity(MonetaryAmountSupport.scaleCalc(agg.consumableQty));
            stationCard.setSaleAmountTotal(MonetaryAmountSupport.scaleSettle(agg.saleTotal));
            stationCard.setMedicationSaleTotal(BigDecimal.ZERO);
            if (agg.anyPurchase) {
                stationCard.setPurchaseAmountTotal(
                    MonetaryAmountSupport.scalePurchaseSettle(agg.purchaseTotal));
            } else {
                stationCard.setPurchaseAmountTotal(null);
            }
            result.add(stationCard);
        }
        result.sort(Comparator
            .comparing(
                NurseWorkloadStationCardDto::getSaleAmountTotal,
                Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(
                NurseWorkloadStationCardDto::getOrganizationName,
                Comparator.nullsLast(String::compareTo)));
        return result;
    }

    /**
     * 批量解析诊疗行 serviceRequestId → SR.org_id。
     *
     * @param executionRows 诊疗明细
     * @return serviceRequestId → orgId
     */
    private Map<Long, Long> mapServiceRequestOrgIdByServiceRequestId(
        List<NurseExecutionDetailRowDto> executionRows) {
        Map<Long, Long> result = new HashMap<>();
        if (executionRows == null || executionRows.isEmpty()) {
            return result;
        }
        LinkedHashSet<Long> serviceRequestIds = new LinkedHashSet<>();
        for (NurseExecutionDetailRowDto row : executionRows) {
            if (row != null && row.getServiceRequestId() != null) {
                serviceRequestIds.add(row.getServiceRequestId());
            }
        }
        if (serviceRequestIds.isEmpty()) {
            return result;
        }
        Map<Long, ServiceRequestListModel> srById =
            this.serviceRequestQueryService.mapListModelsByIds(serviceRequestIds);
        if (srById == null || srById.isEmpty()) {
            return result;
        }
        for (Map.Entry<Long, ServiceRequestListModel> entry : srById.entrySet()) {
            ServiceRequestListModel model = entry.getValue();
            if (model == null || model.getOrgId() == null) {
                continue;
            }
            result.put(entry.getKey(), model.getOrgId());
        }
        return result;
    }

    /**
     * 批量解析耗材发放 → 发放房挂靠科室 id。
     *
     * @param consumableRows 耗材明细
     * @return dispenseId → location.organizationId
     */
    private Map<Long, Long> mapDispenseLocationOrgIdByDispenseId(
        List<NurseConsumableDetailRowDto> consumableRows) {
        Map<Long, Long> result = new HashMap<>();
        if (consumableRows == null || consumableRows.isEmpty()) {
            return result;
        }
        LinkedHashSet<Long> dispenseIds = new LinkedHashSet<>();
        for (NurseConsumableDetailRowDto row : consumableRows) {
            if (row != null && row.getDispenseId() != null) {
                dispenseIds.add(row.getDispenseId());
            }
        }
        if (dispenseIds.isEmpty()) {
            return result;
        }
        List<DeviceDispense> dispenses =
            this.deviceDispenseQueryService.listDeviceDispensesByIds(dispenseIds);
        LinkedHashSet<Long> locationIds = new LinkedHashSet<>();
        Map<Long, Long> locationIdByDispenseId = new HashMap<>();
        if (dispenses != null) {
            for (DeviceDispense dispense : dispenses) {
                if (dispense == null || dispense.getId() == null || dispense.getLocationId() == null) {
                    continue;
                }
                locationIdByDispenseId.put(dispense.getId(), dispense.getLocationId());
                locationIds.add(dispense.getLocationId());
            }
        }
        if (locationIds.isEmpty()) {
            return result;
        }
        Map<Long, Location> locationById =
            this.locationQueryService.loadLocationEntityMapByIds(locationIds);
        if (locationById == null || locationById.isEmpty()) {
            return result;
        }
        for (Map.Entry<Long, Long> entry : locationIdByDispenseId.entrySet()) {
            Location location = locationById.get(entry.getValue());
            if (location == null || location.getOrganizationId() == null) {
                continue;
            }
            result.put(entry.getKey(), location.getOrganizationId());
        }
        return result;
    }

    /**
     * 批量加载科室实体（站卡父级回落用）。
     *
     * @param organizationIds 科室主键
     * @return id → Organization
     */
    private Map<Long, Organization> loadOrganizationMapByIds(Collection<Long> organizationIds) {
        if (organizationIds == null || organizationIds.isEmpty()) {
            return new HashMap<>();
        }
        Map<Long, Organization> loaded = this.organizationQueryService.mapByIds(organizationIds);
        if (loaded == null || loaded.isEmpty()) {
            return new HashMap<>();
        }
        return new HashMap<>(loaded);
    }

    /**
     * 向上补齐祖先科室，供多层父级回落到 TECH 站（禁止按行 findById）。
     *
     * @param orgById 已装科室表（就地扩）
     */
    private void expandOrganizationAncestors(Map<Long, Organization> orgById) {
        if (orgById == null || orgById.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> pending = new LinkedHashSet<>();
        for (Organization organization : orgById.values()) {
            if (organization == null || organization.getParentId() == null) {
                continue;
            }
            if (!orgById.containsKey(organization.getParentId())) {
                pending.add(organization.getParentId());
            }
        }
        while (!pending.isEmpty()) {
            Map<Long, Organization> more = this.organizationQueryService.mapByIds(pending);
            pending.clear();
            if (more == null || more.isEmpty()) {
                break;
            }
            for (Organization organization : more.values()) {
                if (organization == null || organization.getId() == null) {
                    continue;
                }
                orgById.put(organization.getId(), organization);
                if (organization.getParentId() == null) {
                    continue;
                }
                if (!orgById.containsKey(organization.getParentId())) {
                    pending.add(organization.getParentId());
                }
            }
        }
    }

    /**
     * 将事实挂靠科解析为站卡 TECH 科室（本级或祖先命中）。
     *
     * @param factOrgId     SR.org / location.org
     * @param stationOrgIds TECH 站 id 集
     * @param orgById       事实科及祖先实体
     * @return 站卡 orgId；无法归属则 null（调用方入「其他」桶）
     */
    private Long resolveMedicalTechStationOrgId(
        Long factOrgId,
        Set<Long> stationOrgIds,
        Map<Long, Organization> orgById) {
        if (factOrgId == null || stationOrgIds == null || stationOrgIds.isEmpty()) {
            return null;
        }
        Long currentOrgId = factOrgId;
        int guard = 0;
        while (currentOrgId != null && guard < 16) {
            guard = guard + 1;
            if (stationOrgIds.contains(currentOrgId)) {
                return currentOrgId;
            }
            if (orgById == null) {
                return null;
            }
            Organization current = orgById.get(currentOrgId);
            if (current == null) {
                return null;
            }
            currentOrgId = current.getParentId();
        }
        return null;
    }

    /**
     * 取或创建站卡累加器。
     *
     * @param aggByOrgId 站累加表
     * @param stationOrgId 站 id
     * @return 累加器
     */
    private MedicalTechStationAgg getOrCreateStationAgg(
        Map<Long, MedicalTechStationAgg> aggByOrgId,
        Long stationOrgId) {
        MedicalTechStationAgg agg = aggByOrgId.get(stationOrgId);
        if (agg != null) {
            return agg;
        }
        agg = new MedicalTechStationAgg();
        aggByOrgId.put(stationOrgId, agg);
        return agg;
    }

    /**
     * 站内有数据人员去重收集。
     *
     * @param staffIdsByOrgId 站 → 人员
     * @param stationOrgId    站
     * @param practitionerId  执行人
     */
    private void collectStationStaffId(
        Map<Long, Set<Long>> staffIdsByOrgId,
        Long stationOrgId,
        Long practitionerId) {
        if (stationOrgId == null || practitionerId == null) {
            return;
        }
        Set<Long> staffIds = staffIdsByOrgId.get(stationOrgId);
        if (staffIds == null) {
            staffIds = new HashSet<>();
            staffIdsByOrgId.put(stationOrgId, staffIds);
        }
        staffIds.add(practitionerId);
    }

    /**
     * 医技站卡累加器（同窗事实分桶）。
     */
    private static final class MedicalTechStationAgg {
        private long executionCount;
        private BigDecimal consumableQty = BigDecimal.ZERO;
        private BigDecimal saleTotal = BigDecimal.ZERO;
        private BigDecimal purchaseTotal = BigDecimal.ZERO;
        private boolean anyPurchase;
    }

    /**
     * IF-RPT-MTW-05：耗材使用明细分页查询。
     *
     * @param request 筛选与分页
     * @return 明细分页响应
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_102} 筛选项非法；
     *         {@link ErrorCodeConstants#RPT_MTW_104} 查询失败
     */
    public PageNurseConsumableWorkloadDetailResponse pageMedicalTechConsumableWorkloadDetail(
        @Valid PageMedicalTechConsumableWorkloadDetailRequest request) {
        // Gate：筛选项与 IF-04 一致
        this.validateMedicalTechWorkloadQueryRequest(
            request.getEncounterScope(),
            request.getDateFrom(),
            request.getDateTo());
        // Pre：Request → Query（§3.6 序号 2）
        NurseWorkloadPageQuery query = this.nurseWorkloadReportMapper.toNurseWorkloadPageQuery(request);
        // Pre：工作科室人员岗池仅诊疗用；耗材改发放房挂靠轴
        this.applyWorkDepartmentScope(
            query,
            WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                request.getOrganizationIds(), request.getOrganizationId()));
        // Pre：就诊 scope + 耗材 hvcm；跳过 SR 类目
        this.prepareMedicalTechWorkloadQueryScopesSafely(query, false, true);
        // Pre：耗材归 TECH 发放房（或父科）；禁止再套医技岗执行人
        this.applyMedicalTechConsumableAttributionScope(
            query,
            WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                request.getOrganizationIds(), request.getOrganizationId()));
        // Pre：有效发放行分页（§3.6 序号 4）
        Page<NurseConsumableWorkloadDetailQueryModel> page = this.executeQuerySafely(
            () -> this.deviceDispenseQueryService.pageNurseConsumableWorkloadDetail(query));
        List<NurseConsumableDetailRowDto> rows = this.mapConsumableDetailRows(page.getContent());
        // Pre：批量 DeviceRequest / Definition / 人患就诊 + 单位术语（§3.6 序号 5～11）
        NurseWorkloadAssembler.NurseWorkloadConsumableDetailEnrichmentContext enrichmentContext =
            this.buildConsumableDetailEnrichmentContext(page.getContent());
        // Asm：回填展示字段（§3.6 序号 12）
        this.nurseWorkloadAssembler.enrichConsumableDetailRows(rows, enrichmentContext);
        this.nurseWorkloadAmountEnricher.enrichConsumableDetailAmounts(
            rows,
            enrichmentContext.getDeviceReqIdByDispenseId(),
            query.getRequestingOrgId());
        // Asm：组装分页响应（§3.6 序号 13）
        PageNurseConsumableWorkloadDetailResponse response = new PageNurseConsumableWorkloadDetailResponse();
        response.setTotal(page.getTotalElements());
        int resolvedPageNo = 1;
        if (query.getPageNo() != null) {
            resolvedPageNo = query.getPageNo();
        }
        response.setPageNo(resolvedPageNo);
        int resolvedPageSize = MedicalTechWorkloadConstants.DEFAULT_PAGE_SIZE;
        if (query.getPageSize() != null) {
            resolvedPageSize = query.getPageSize();
        }
        response.setPageSize(resolvedPageSize);
        response.setRows(rows);
        return response;
    }

    /**
     * IF-RPT-MTW-06：导出当前主 Tab 明细 Excel。
     *
     * @param request 主 Tab 与筛选
     * @return 导出响应
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_102} 筛选项非法；
     *         {@link ErrorCodeConstants#RPT_MTW_201} 无明细；
     *         {@link ErrorCodeConstants#RPT_MTW_105} 导出失败
     */
    public ExportNurseWorkloadDetailResponse exportMedicalTechWorkloadDetail(
        @Valid ExportMedicalTechWorkloadDetailRequest request) {
        // Gate：筛选项与主 Tab 合法
        this.validateMedicalTechWorkloadQueryRequest(
            request.getEncounterScope(),
            request.getDateFrom(),
            request.getDateTo());
        this.validateMainTabCode(request.getMainTabCode());
        // Gate：导出须已登录（§6.5 审计记 operatorId）
        Long operatorId = this.currentOperatorResolver.requireOperatorId(
            ErrorCodeConstants.RPT_MTW_105,
            "导出失败，请缩小日期范围后重试");
        try {
            // Pre：导出 Query（无分页键）+ 按主 Tab 按需 enrich（§3.7 序号 2～3）
            NurseWorkloadPageQuery query = this.nurseWorkloadReportMapper.toNurseWorkloadPageQuery(request);
            // Pre：工作科室 → 该科医技人员集合；单人优先
            this.applyWorkDepartmentScope(
            query,
            WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                request.getOrganizationIds(), request.getOrganizationId()));
            boolean needExecution = MedicalTechWorkloadConstants.MAIN_TAB_EXECUTION.equals(request.getMainTabCode());
            this.prepareMedicalTechWorkloadQueryScopesSafely(query, needExecution, !needExecution);
            boolean truncated;
            byte[] fileBytes;
            int exportedRowCount;
            if (MedicalTechWorkloadConstants.MAIN_TAB_EXECUTION.equals(request.getMainTabCode())) {
                // Pre：复用 IF-03 编排序列循环拉取全量诊疗明细（§3.7 序号 4）
                NurseWorkloadExportLoopResult<NurseExecutionDetailRowDto> loopResult =
                    this.exportExecutionDetailsLoop(query);
                List<NurseExecutionDetailRowDto> allRows = loopResult.getRows();
                truncated = loopResult.isTruncated();
                // Gate：0 行拒绝导出（§3.7 序号 5 · NWL-SDD-R-004）
                this.assertExportNotEmpty(allRows.size());
                List<NurseExecutionDetailExportRowDto> exportRows = new ArrayList<>();
                for (NurseExecutionDetailRowDto row : allRows) {
                    exportRows.add(this.nurseWorkloadReportMapper.toExecutionExportRowDto(row));
                }
                // Asm：诊疗明细 Excel（§3.7 序号 6；前端 exportColumns 裁剪）
                fileBytes = this.nurseWorkloadReportMapper.buildExecutionExcelBytes(
                    exportRows, request.getExportColumns());
                exportedRowCount = exportRows.size();
            } else {
                // Pre：耗材归 TECH 发放房轴；禁止沿用诊疗岗池
                this.applyMedicalTechConsumableAttributionScope(
            query,
            WorkloadOrganizationIdSupport.resolveSelectedOrganizationIds(
                request.getOrganizationIds(), request.getOrganizationId()));
                // Pre：复用 IF-05 编排序列循环拉取全量耗材明细（§3.7 序号 4）
                NurseWorkloadExportLoopResult<NurseConsumableDetailRowDto> loopResult =
                    this.exportConsumableDetailsLoop(query);
                List<NurseConsumableDetailRowDto> allRows = loopResult.getRows();
                truncated = loopResult.isTruncated();
                // Gate：0 行拒绝导出（§3.7 序号 5）
                this.assertExportNotEmpty(allRows.size());
                List<NurseConsumableDetailExportRowDto> exportRows = new ArrayList<>();
                for (NurseConsumableDetailRowDto row : allRows) {
                    exportRows.add(this.nurseWorkloadReportMapper.toConsumableExportRowDto(row));
                }
                // Asm：耗材明细 Excel（§3.7 序号 6；前端 exportColumns 裁剪）
                fileBytes = this.nurseWorkloadReportMapper.buildConsumableExcelBytes(
                    exportRows, request.getExportColumns());
                exportedRowCount = exportRows.size();
            }
            log.info("医技工作量导出成功 operatorId={} mainTab={} rowCount={} truncated={}",
                operatorId, request.getMainTabCode(), exportedRowCount, truncated);
            // Asm：导出响应（§3.7 序号 7）
            ExportNurseWorkloadDetailResponse response = new ExportNurseWorkloadDetailResponse();
            response.setFileName(this.buildExportFileName(request.getMainTabCode()));
            response.setContentType(InventoryWarehouseDetailExportConstants.XLSX_CONTENT_TYPE);
            response.setFileBytes(fileBytes);
            response.setTruncated(truncated);
            response.setExportedRowCount(exportedRowCount);
            response.setMainTabCode(request.getMainTabCode());
            return response;
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            log.error("医技工作量导出失败 mainTab={}", request.getMainTabCode(), runtimeException);
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_105,
                "导出失败，请缩小日期范围后重试",
                runtimeException);
        }
    }

    /**
     * 汇总诊疗执行明细售价与优惠：一次拉全量事实行，按 IN 分块 enrich 后累加。
     *
     * @param query 已预解析读查询
     * @return 售价/优惠合计（结算 2 位）
     */
    private NurseExecutionAmountTotals sumExecutionAmountsForQuery(NurseWorkloadPageQuery query) {
        List<NurseExecutionWorkloadDetailQueryModel> allModels =
            this.procedureQueryService.listNurseExecutionWorkloadDetail(query);
        if (allModels == null || allModels.isEmpty()) {
            BigDecimal zero = this.nurseWorkloadAmountEnricher.sumDetailAmounts(List.of());
            return new NurseExecutionAmountTotals(zero, zero, zero);
        }
        List<BigDecimal> saleAmounts = new ArrayList<>();
        List<BigDecimal> discountAmounts = new ArrayList<>();
        List<BigDecimal> actualReceivedAmounts = new ArrayList<>();
        // Pre：跨分块共用账单认领集——禁止同一 ChargeItem 在页脚被加两次
        Set<Long> claimedChargeItemIds = new HashSet<>();
        int chunkSize = GeneralSharedConstants.ID_IN_QUERY_CHUNK_SIZE;
        int from = 0;
        while (from < allModels.size()) {
            int to = Math.min(from + chunkSize, allModels.size());
            List<NurseExecutionWorkloadDetailQueryModel> chunk = allModels.subList(from, to);
            List<NurseExecutionDetailRowDto> rows = this.mapExecutionDetailRows(chunk);
            this.nurseWorkloadAmountEnricher.enrichExecutionDetailAmounts(
                rows, query.getRequestingOrgId(), false, claimedChargeItemIds);
            saleAmounts.addAll(this.collectSaleAmounts(rows));
            discountAmounts.addAll(this.collectDiscountAmounts(rows));
            actualReceivedAmounts.addAll(this.collectActualReceivedAmounts(rows));
            from = to;
        }
        return new NurseExecutionAmountTotals(
            this.nurseWorkloadAmountEnricher.sumDetailAmounts(saleAmounts),
            this.nurseWorkloadAmountEnricher.sumDetailAmounts(discountAmounts),
            this.nurseWorkloadAmountEnricher.sumDetailAmounts(actualReceivedAmounts));
    }

    /**
     * 汇总耗材使用明细进售价：一次拉齐事实行，分块 enrich 后同时得到售价与进价页脚。
     *
     * <p>页脚合计禁止静默截断；禁止为售价/进价各扫一次候选发放集。</p>
     *
     * @param query 已预解析读查询
     * @return 售价合计 + 进价合计（全无进价时 purchase 为 null）
     */
    private NurseConsumableAmountTotals sumConsumableAmountsForQuery(NurseWorkloadPageQuery query) {
        // Pre：一次拉齐耗材净发放事实行
        List<NurseConsumableWorkloadDetailQueryModel> allModels =
            this.deviceDispenseQueryService.listNurseConsumableWorkloadDetail(query);
        if (allModels == null || allModels.isEmpty()) {
            BigDecimal zero = this.nurseWorkloadAmountEnricher.sumDetailAmounts(List.of());
            return new NurseConsumableAmountTotals(zero, null, zero, zero);
        }
        List<BigDecimal> saleAmounts = new ArrayList<>();
        List<BigDecimal> purchaseAmounts = new ArrayList<>();
        List<BigDecimal> discountAmounts = new ArrayList<>();
        List<BigDecimal> actualReceivedAmounts = new ArrayList<>();
        // Pre：跨分块共用账单认领集——禁止同一 ChargeItem 在页脚被加两次
        Set<Long> claimedChargeItemIds = new HashSet<>();
        int chunkSize = GeneralSharedConstants.ID_IN_QUERY_CHUNK_SIZE;
        int from = 0;
        // Loop：分块装锚点进售价，累加后释放本块明细
        while (from < allModels.size()) {
            int to = Math.min(from + chunkSize, allModels.size());
            List<NurseConsumableWorkloadDetailQueryModel> chunk = allModels.subList(from, to);
            List<NurseConsumableDetailRowDto> rows = this.mapConsumableDetailRows(chunk);
            Map<Long, Long> deviceReqIdByDispenseId =
                this.buildDeviceReqIdByDispenseIdForAmountSum(chunk);
            this.nurseWorkloadAmountEnricher.enrichConsumableDetailAmounts(
                rows, deviceReqIdByDispenseId, query.getRequestingOrgId(), false, claimedChargeItemIds);
            saleAmounts.addAll(this.collectSaleAmountsFromConsumable(rows));
            discountAmounts.addAll(this.collectDiscountAmountsFromConsumable(rows));
            actualReceivedAmounts.addAll(this.collectActualReceivedAmountsFromConsumable(rows));
            purchaseAmounts.addAll(this.collectPurchaseAmountsFromConsumable(rows));
            from = to;
        }
        return new NurseConsumableAmountTotals(
            this.nurseWorkloadAmountEnricher.sumDetailAmounts(saleAmounts),
            this.sumNullableDetailAmounts(purchaseAmounts),
            this.nurseWorkloadAmountEnricher.sumDetailAmounts(discountAmounts),
            this.nurseWorkloadAmountEnricher.sumDetailAmounts(actualReceivedAmounts));
    }

    /**
     * 耗材汇总页脚进售价/优惠。
     *
     * @param saleAmount            售价合计（结算刻度）
     * @param purchaseAmount        进价合计；全无进价时为 null
     * @param discountAmount        优惠合计（结算刻度）
     * @param actualReceivedAmount  实收合计（结算刻度）
     */
    private record NurseConsumableAmountTotals(
        BigDecimal saleAmount,
        BigDecimal purchaseAmount,
        BigDecimal discountAmount,
        BigDecimal actualReceivedAmount) {
    }

    /**
     * 诊疗执行页脚售价/优惠/实收。
     *
     * @param saleAmount           售价合计
     * @param discountAmount       优惠合计
     * @param actualReceivedAmount 实收合计
     */
    private record NurseExecutionAmountTotals(
        BigDecimal saleAmount,
        BigDecimal discountAmount,
        BigDecimal actualReceivedAmount) {
    }

    /**
     * Gate：就诊范围与日期窗必填且合法（BR-RPT-MTW-001/002）。
     *
     * @param encounterScope 门诊/住院
     * @param dateFrom       统计日起
     * @param dateTo         统计日止
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_102}
     */
    private void validateMedicalTechWorkloadQueryRequest(
        String encounterScope,
        LocalDate dateFrom,
        LocalDate dateTo) {
        // Gate：门诊/住院必选
        if (StringUtils.isEmpty(encounterScope)) {
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_102,
                "请选择门诊或住院及有效的查询日期");
        }
        boolean scopeSupported = MedicalTechWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT.equals(encounterScope)
            || MedicalTechWorkloadConstants.ENCOUNTER_SCOPE_INPATIENT.equals(encounterScope);
        if (!scopeSupported) {
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_102,
                "请选择门诊或住院及有效的查询日期");
        }
        // Gate：日期窗必填
        if (dateFrom == null || dateTo == null) {
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_102,
                "请选择门诊或住院及有效的查询日期");
        }
        // Gate：止日不得早于起日
        if (dateFrom.isAfter(dateTo)) {
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_102,
                "请选择门诊或住院及有效的查询日期");
        }
    }

    /**
     * Gate：导出主 Tab 须为 EXECUTION 或 CONSUMABLE（BR-RPT-MTW-019）。
     *
     * @param mainTabCode 主 Tab 码
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_102}
     */
    private void validateMainTabCode(String mainTabCode) {
        // Gate：mainTabCode 必填（BR-RPT-MTW-019）
        if (StringUtils.isEmpty(mainTabCode)) {
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_102,
                "请选择门诊或住院及有效的查询日期");
        }
        boolean supported = MedicalTechWorkloadConstants.MAIN_TAB_EXECUTION.equals(mainTabCode)
            || MedicalTechWorkloadConstants.MAIN_TAB_CONSUMABLE.equals(mainTabCode);
        // Gate：仅允许 EXECUTION / CONSUMABLE 两个主 Tab
        if (!supported) {
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_102,
                "请选择门诊或住院及有效的查询日期");
        }
    }

    /**
     * Pre：调用 Support 预解析 scope；IAE 映射为用户可读提示。
     *
     * @param query                 领域读查询
     * @param needExecutionCategory 是否 enrich SR 类目
     * @param needConsumableHvcm    是否 enrich 耗材 hvcm
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_102}
     */
    private void prepareMedicalTechWorkloadQueryScopesSafely(
        NurseWorkloadPageQuery query,
        boolean needExecutionCategory,
        boolean needConsumableHvcm) {
        // Pre：医技口径固定 ONLY_TECH，须在 Loader 默认 EXCLUDE_TECH 之前写入
        query.setServiceRequestOrgClassMode(MedicalTechWorkloadConstants.SR_ORG_CLASS_MODE_ONLY_TECH);
        try {
            this.nurseWorkloadLoader.prepareNurseWorkloadQueryScopes(
                query, needExecutionCategory, needConsumableHvcm);
        } catch (IllegalArgumentException illegalArgumentException) {
            // Support 层 IAE 映射为 EX-RPT-MTW-102 用户提示
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_102,
                "请选择门诊或住院及有效的查询日期",
                illegalArgumentException);
        }
    }

    /**
     * Pre：包装领域 QS 调用，运行时异常映射为查询失败。
     *
     * @param supplier 领域读调用
     * @param <T>      返回类型
     * @return 查询结果
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_104}
     */
    private <T> T executeQuerySafely(Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (BusinessException businessException) {
            throw businessException;
        } catch (RuntimeException runtimeException) {
            // 领域 QS 未预期异常统一映射 EX-RPT-NWL-104
            log.error("医技工作量查询失败", runtimeException);
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_104,
                "查询失败，请稍后重试",
                runtimeException);
        }
    }

    /**
     * Gate：导出拒绝空明细（NWL-SDD-R-004）。
     *
     * @param rowCount 聚合行数
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_201}
     */
    private void assertExportNotEmpty(int rowCount) {
        if (rowCount <= 0) {
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_201,
                "当前条件下无明细可导出");
        }
    }

    /**
     * 从耗材明细领域行提取发放→请求映射（汇总金额用；不装载展示上下文）。
     *
     * @param models 当前页领域明细
     * @return dispenseId → deviceReqId
     */
    private Map<Long, Long> buildDeviceReqIdByDispenseIdForAmountSum(
        List<NurseConsumableWorkloadDetailQueryModel> models) {
        Map<Long, Long> deviceReqIdByDispenseId = new HashMap<>();
        if (models == null) {
            return deviceReqIdByDispenseId;
        }
        for (NurseConsumableWorkloadDetailQueryModel model : models) {
            if (model == null || model.getDispenseId() == null || model.getDeviceReqId() == null) {
                continue;
            }
            deviceReqIdByDispenseId.put(model.getDispenseId(), model.getDeviceReqId());
        }
        return deviceReqIdByDispenseId;
    }

    /**
     * 循环分页拉取诊疗执行明细直至空页或触顶 EXPORT_MAX_ROWS（§3.7 序号 4 · EXECUTION 路径）。
     *
     * @param baseQuery 已预解析的基础 Query
     * @return 全量 enrich 后的明细行及是否截断
     */
    private NurseWorkloadExportLoopResult<NurseExecutionDetailRowDto> exportExecutionDetailsLoop(
        NurseWorkloadPageQuery baseQuery) {
        List<NurseExecutionDetailRowDto> aggregated = new ArrayList<>();
        boolean truncated = false;
        int pageNo = 1;
        while (aggregated.size() < NurseWorkloadExportConstants.EXPORT_MAX_ROWS) {
            NurseWorkloadPageQuery pageQuery = this.copyQueryWithPaging(
                baseQuery, pageNo, NurseWorkloadExportConstants.EXPORT_PAGE_SIZE);
            Page<NurseExecutionWorkloadDetailQueryModel> page =
                this.procedureQueryService.pageNurseExecutionWorkloadDetail(pageQuery);
            // 空页表示已无更多命中行
            if (page.getContent().isEmpty()) {
                break;
            }
            List<NurseExecutionDetailRowDto> rows = this.mapExecutionDetailRows(page.getContent());
            NurseWorkloadAssembler.NurseWorkloadExecutionDetailEnrichmentContext context =
                this.buildExecutionDetailEnrichmentContext(rows);
            this.nurseWorkloadAssembler.enrichExecutionDetailRows(rows, context);
            this.nurseWorkloadAmountEnricher.enrichExecutionDetailAmounts(rows, baseQuery.getRequestingOrgId());
            for (NurseExecutionDetailRowDto row : rows) {
                if (aggregated.size() >= NurseWorkloadExportConstants.EXPORT_MAX_ROWS) {
                    // 触顶 EXPORT_MAX_ROWS，标记 truncated 并停止追加
                    truncated = true;
                    break;
                }
                aggregated.add(row);
            }
            if (truncated) {
                break;
            }
            if (page.getContent().size() < NurseWorkloadExportConstants.EXPORT_PAGE_SIZE) {
                break;
            }
            pageNo = pageNo + 1;
        }
        return new NurseWorkloadExportLoopResult<>(aggregated, truncated);
    }

    /**
     * 循环分页拉取耗材使用明细直至空页或触顶 EXPORT_MAX_ROWS（§3.7 序号 4 · CONSUMABLE 路径）。
     *
     * @param baseQuery 已预解析的基础 Query
     * @return 全量 enrich 后的明细行及是否截断
     */
    private NurseWorkloadExportLoopResult<NurseConsumableDetailRowDto> exportConsumableDetailsLoop(
        NurseWorkloadPageQuery baseQuery) {
        List<NurseConsumableDetailRowDto> aggregated = new ArrayList<>();
        boolean truncated = false;
        int pageNo = 1;
        while (aggregated.size() < NurseWorkloadExportConstants.EXPORT_MAX_ROWS) {
            NurseWorkloadPageQuery pageQuery = this.copyQueryWithPaging(
                baseQuery, pageNo, NurseWorkloadExportConstants.EXPORT_PAGE_SIZE);
            Page<NurseConsumableWorkloadDetailQueryModel> page =
                this.deviceDispenseQueryService.pageNurseConsumableWorkloadDetail(pageQuery);
            if (page.getContent().isEmpty()) {
                break;
            }
            List<NurseConsumableDetailRowDto> rows = this.mapConsumableDetailRows(page.getContent());
            NurseWorkloadAssembler.NurseWorkloadConsumableDetailEnrichmentContext context =
                this.buildConsumableDetailEnrichmentContext(page.getContent());
            this.nurseWorkloadAssembler.enrichConsumableDetailRows(rows, context);
            this.nurseWorkloadAmountEnricher.enrichConsumableDetailAmounts(
                rows,
                context.getDeviceReqIdByDispenseId(),
                baseQuery.getRequestingOrgId());
            for (NurseConsumableDetailRowDto row : rows) {
                if (aggregated.size() >= NurseWorkloadExportConstants.EXPORT_MAX_ROWS) {
                    truncated = true;
                    break;
                }
                aggregated.add(row);
            }
            if (truncated) {
                break;
            }
            if (page.getContent().size() < NurseWorkloadExportConstants.EXPORT_PAGE_SIZE) {
                break;
            }
            pageNo = pageNo + 1;
        }
        return new NurseWorkloadExportLoopResult<>(aggregated, truncated);
    }

    /**
     * 复制 Query 并写入导出分页键。
     *
     * <p><strong>必须</strong>抄 {@code deviceDispenseLocationOrganizationIds}：耗材 Tab 选工作科室后
     * {@link #applyMedicalTechConsumableAttributionScope} 写入该字段；丢失则导出翻页不再按挂靠科收窄，
     * 与页面明细/页脚口径分裂。</p>
     *
     * @param source   已预解析的源 Query
     * @param pageNo   页码
     * @param pageSize 页大小
     * @return 新 Query 实例
     */
    private NurseWorkloadPageQuery copyQueryWithPaging(NurseWorkloadPageQuery source, int pageNo, int pageSize) {
        NurseWorkloadPageQuery query = new NurseWorkloadPageQuery();
        query.setDateFrom(source.getDateFrom());
        query.setDateTo(source.getDateTo());
        query.setEncounterScope(source.getEncounterScope());
        query.setPractitionerId(source.getPractitionerId());
        query.setPractitionerIds(source.getPractitionerIds());
        query.setRequestingOrgId(source.getRequestingOrgId());
        query.setServiceRequestOrgClassMode(source.getServiceRequestOrgClassMode());
        query.setServiceRequestOrganizationIds(source.getServiceRequestOrganizationIds());
        // Pre：耗材发放房挂靠科收窄须原样带入，禁止导出分页丢选科过滤
        query.setDeviceDispenseLocationOrganizationIds(source.getDeviceDispenseLocationOrganizationIds());
        query.setResolvedEncounterClassCode(source.getResolvedEncounterClassCode());
        query.setResolvedEncounterScope(source.getResolvedEncounterScope());
        query.setDeviceAutoInventoryDeductEnabled(source.getDeviceAutoInventoryDeductEnabled());
        query.setCategoryEnumByServiceRequestId(source.getCategoryEnumByServiceRequestId());
        query.setHvcmFlagByDeviceDefId(source.getHvcmFlagByDeviceDefId());
        query.setPageNo(pageNo);
        query.setPageSize(pageSize);
        return query;
    }

    /**
     * 领域诊疗明细 QueryModel 列表 → DTO 列表。
     *
     * @param models 领域明细行
     * @return DTO 列表
     */
    private List<NurseExecutionDetailRowDto> mapExecutionDetailRows(
        List<NurseExecutionWorkloadDetailQueryModel> models) {
        List<NurseExecutionDetailRowDto> rows = new ArrayList<>();
        if (models == null) {
            return rows;
        }
        for (NurseExecutionWorkloadDetailQueryModel model : models) {
            NurseExecutionDetailRowDto row = this.nurseWorkloadReportMapper.toDetailRowDto(model);
            if (row != null) {
                rows.add(row);
            }
        }
        return rows;
    }

    /**
     * 领域耗材明细 QueryModel 列表 → DTO 列表。
     *
     * @param models 领域明细行
     * @return DTO 列表
     */
    private List<NurseConsumableDetailRowDto> mapConsumableDetailRows(
        List<NurseConsumableWorkloadDetailQueryModel> models) {
        List<NurseConsumableDetailRowDto> rows = new ArrayList<>();
        if (models == null) {
            return rows;
        }
        for (NurseConsumableWorkloadDetailQueryModel model : models) {
            NurseConsumableDetailRowDto row = this.nurseWorkloadReportMapper.toDetailRowDto(model);
            if (row != null) {
                rows.add(row);
            }
        }
        return rows;
    }

    /**
     * 构建诊疗执行明细 enrich 上下文（批量 SR / Activity / 人患就诊 + 类目术语）。
     *
     * @param rows 当前页明细 DTO
     * @return enrich 上下文
     */
    private NurseWorkloadAssembler.NurseWorkloadExecutionDetailEnrichmentContext buildExecutionDetailEnrichmentContext(
        List<NurseExecutionDetailRowDto> rows) {
        Set<Long> serviceRequestIds = new LinkedHashSet<>();
        Set<Long> practitionerIds = new LinkedHashSet<>();
        Set<Long> patientIds = new LinkedHashSet<>();
        Set<Long> encounterIds = new LinkedHashSet<>();
        for (NurseExecutionDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            if (row.getServiceRequestId() != null) {
                serviceRequestIds.add(row.getServiceRequestId());
            }
            if (row.getPractitionerId() != null) {
                practitionerIds.add(row.getPractitionerId());
            }
            if (row.getPatientId() != null) {
                patientIds.add(row.getPatientId());
            }
            if (row.getEncounterId() != null) {
                encounterIds.add(row.getEncounterId());
            }
        }
        Map<Long, ServiceRequestListModel> serviceRequestById =
            this.serviceRequestQueryService.mapListModelsByIds(serviceRequestIds);
        Set<Long> activityIds = new LinkedHashSet<>();
        for (ServiceRequestListModel serviceRequest : serviceRequestById.values()) {
            if (serviceRequest != null && serviceRequest.getActivityId() != null) {
                activityIds.add(serviceRequest.getActivityId());
            }
        }
        Map<Long, ActivityDefinition> activityDefinitionById = new HashMap<>();
        if (!activityIds.isEmpty()) {
            List<ActivityDefinition> activityDefinitions = this.activityDefinitionQueryService.findAllByIds(activityIds);
            for (ActivityDefinition activityDefinition : activityDefinitions) {
                if (activityDefinition != null && activityDefinition.getId() != null) {
                    activityDefinitionById.put(activityDefinition.getId(), activityDefinition);
                }
            }
        }
        NurseWorkloadAssembler.NurseWorkloadExecutionDetailEnrichmentContext context =
            new NurseWorkloadAssembler.NurseWorkloadExecutionDetailEnrichmentContext();
        context.setCategoryLabelMap(this.terminologyOptionLoader.buildLabelMap(
            TerminologyCodeSystemNameConstants.ACTIVITY_CATEGORY_CODE));
        context.setServiceRequestById(serviceRequestById);
        context.setActivityDefinitionById(activityDefinitionById);
        context.setPractitionerNameById(this.loadPractitionerNameById(practitionerIds));
        context.setPatientNameById(this.patientQueryService.findPatientNamesByIds(patientIds));
        context.setEncounterBusNoById(this.encounterQueryService.mapEncounterBusNoByIds(encounterIds));
        return context;
    }

    /**
     * 构建耗材使用明细 enrich 上下文。
     *
     * @param models 当前页领域明细（含 deviceReqId）
     * @return enrich 上下文
     */
    private NurseWorkloadAssembler.NurseWorkloadConsumableDetailEnrichmentContext buildConsumableDetailEnrichmentContext(
        List<NurseConsumableWorkloadDetailQueryModel> models) {
        Set<Long> deviceReqIds = new LinkedHashSet<>();
        Set<Long> deviceDefIds = new LinkedHashSet<>();
        Set<Long> practitionerIds = new LinkedHashSet<>();
        Set<Long> patientIds = new LinkedHashSet<>();
        Set<Long> encounterIds = new LinkedHashSet<>();
        Map<Long, Long> deviceReqIdByDispenseId = new HashMap<>();
        if (models != null) {
            for (NurseConsumableWorkloadDetailQueryModel model : models) {
                if (model == null) {
                    continue;
                }
                if (model.getDeviceReqId() != null) {
                    deviceReqIds.add(model.getDeviceReqId());
                }
                if (model.getDispenseId() != null && model.getDeviceReqId() != null) {
                    deviceReqIdByDispenseId.put(model.getDispenseId(), model.getDeviceReqId());
                }
                if (model.getDeviceDefId() != null) {
                    deviceDefIds.add(model.getDeviceDefId());
                }
                if (model.getPractitionerId() != null) {
                    practitionerIds.add(model.getPractitionerId());
                }
                if (model.getPatientId() != null) {
                    patientIds.add(model.getPatientId());
                }
                if (model.getEncounterId() != null) {
                    encounterIds.add(model.getEncounterId());
                }
            }
        }
        Map<Long, DeviceDefinition> deviceDefinitionById = new HashMap<>();
        if (!deviceDefIds.isEmpty()) {
            List<DeviceDefinition> definitions = this.deviceDefinitionQueryService.getAllDeviceDefinitions(deviceDefIds);
            for (DeviceDefinition definition : definitions) {
                if (definition != null && definition.getId() != null) {
                    deviceDefinitionById.put(definition.getId(), definition);
                }
            }
        }
        NurseWorkloadAssembler.NurseWorkloadConsumableDetailEnrichmentContext context =
            new NurseWorkloadAssembler.NurseWorkloadConsumableDetailEnrichmentContext();
        context.setDeviceReqIdByDispenseId(deviceReqIdByDispenseId);
        context.setDeviceRequestById(this.deviceRequestQueryService.mapListModelsByIds(deviceReqIds));
        context.setDeviceDefinitionById(deviceDefinitionById);
        context.setPractitionerNameById(this.loadPractitionerNameById(practitionerIds));
        context.setPatientNameById(this.patientQueryService.findPatientNamesByIds(patientIds));
        context.setEncounterBusNoById(this.encounterQueryService.mapEncounterBusNoByIds(encounterIds));
        context.setUnitLabelMap(this.terminologyOptionLoader.buildLabelMap(
            TerminologyCodeSystemNameConstants.UNIT_CODE));
        return context;
    }

    /**
     * 批量加载执业者 id → 姓名。
     *
     * @param practitionerIds 执业者主键集合
     * @return 姓名 map
     */
    private Map<Long, String> loadPractitionerNameById(Set<Long> practitionerIds) {
        Map<Long, String> practitionerNameById = new HashMap<>();
        if (practitionerIds == null || practitionerIds.isEmpty()) {
            return practitionerNameById;
        }
        List<Practitioner> practitioners = this.practitionerQueryService.findAllByIds(practitionerIds);
        for (Practitioner practitioner : practitioners) {
            if (practitioner != null && practitioner.getId() != null && practitioner.getName() != null) {
                practitionerNameById.put(practitioner.getId(), practitioner.getName().trim());
            }
        }
        return practitionerNameById;
    }

    /**
     * 构建门诊/住院单选下拉。
     *
     * @return 就诊范围选项
     */
    private List<OptionDto> buildEncounterScopeOptions() {
        List<OptionDto> options = new ArrayList<>();
        OptionDto outpatient = new OptionDto();
        outpatient.setValue(MedicalTechWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT);
        outpatient.setLabel(MedicalTechWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT_LABEL);
        options.add(outpatient);
        OptionDto inpatient = new OptionDto();
        inpatient.setValue(MedicalTechWorkloadConstants.ENCOUNTER_SCOPE_INPATIENT);
        inpatient.setLabel(MedicalTechWorkloadConstants.ENCOUNTER_SCOPE_INPATIENT_LABEL);
        options.add(inpatient);
        return options;
    }

    /**
     * 构建工作科室下拉：机构分类 {@code TECH} 医技科室。
     *
     * @param encounterScope 门诊或住院 code（保留入参；工作科室不随就诊域收窄）
     * @return OptionDto 列表；无科室时返回空列表（非 null）
     */
    private List<OptionDto> buildOrganizationOptions(String encounterScope) {
        // Pre：仅 TECH 主数据；禁止用临床科/护士站冒充医技科
        List<Organization> organizations = this.listOrganizationsForMedicalTechWorkload();
        List<OptionDto> options = new ArrayList<>();
        for (Organization organization : organizations) {
            // 无主键的科室无法作为筛选值，跳过
            if (organization == null || organization.getId() == null) {
                continue;
            }
            OptionDto option = new OptionDto();
            option.setValue(String.valueOf(organization.getId()));
            option.setLabel(organization.getName());
            options.add(option);
        }
        return options;
    }

    /**
     * 工作科室下拉与站卡科室同口径：{@link OrganizationQueryService#listOrganizationsForMedicalTech}。
     *
     * @return 医技科室列表（展示序）
     */
    private List<Organization> listOrganizationsForMedicalTechWorkload() {
        return this.listOrganizationsForMedicalTechStationCards();
    }

    /**
     * 各医技科室站卡：严格仅机构分类 {@code TECH}。
     *
     * @return 医技科室列表；无则空列表
     */
    private List<Organization> listOrganizationsForMedicalTechStationCards() {
        List<Organization> medicalTechOrgs =
            this.organizationQueryService.listOrganizationsForMedicalTech();
        if (medicalTechOrgs == null) {
            return List.of();
        }
        return medicalTechOrgs;
    }

    /**
     * 构建医技人员下拉 OptionDto 列表。
     *
     * @param nurses 医技执业者列表
     * @return 下拉选项
     */
    private List<OptionDto> buildStaffOptions(List<Practitioner> nurses) {
        List<OptionDto> options = new ArrayList<>();
        if (nurses == null) {
            return options;
        }
        for (Practitioner nurse : nurses) {
            if (nurse == null || nurse.getId() == null) {
                continue;
            }
            OptionDto option = new OptionDto();
            option.setValue(String.valueOf(nurse.getId()));
            if (nurse.getName() != null) {
                option.setLabel(nurse.getName().trim());
            } else {
                option.setLabel(String.valueOf(nurse.getId()));
            }
            options.add(option);
        }
        return options;
    }

    /**
     * 生成导出文件名（医技工作量_{主Tab}_{timestamp}.xlsx）。
     *
     * @param mainTabCode 主 Tab 码
     * @return 文件名
     */
    private String buildExportFileName(String mainTabCode) {
        String tabLabel = NurseWorkloadExportConstants.MAIN_TAB_CONSUMABLE_LABEL;
        if (MedicalTechWorkloadConstants.MAIN_TAB_EXECUTION.equals(mainTabCode)) {
            tabLabel = NurseWorkloadExportConstants.MAIN_TAB_EXECUTION_LABEL;
        }
        String timestamp = LocalDateTime.now().format(GeneralSharedConstants.EXPORT_FILE_TIMESTAMP_FORMATTER);
        return MedicalTechWorkloadConstants.EXPORT_FILE_NAME_PREFIX + "_" + tabLabel + "_" + timestamp + ".xlsx";
    }

    /**
     * Gate：读取当前租户 id。
     *
     * @return 租户 id
     * @throws BusinessException {@link ErrorCodeConstants#RPT_MTW_101} 租户上下文缺失
     */
    private Long requireTenantId() {
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId == null) {
            throw new BusinessException(
                ErrorCodeConstants.RPT_MTW_101,
                "页面配置加载失败，请稍后重试");
        }
        return tenantId;
    }

    /**
     * 卡片耗材行回填品名/规格/hvcm 展示（仅 DeviceDefinition 批量，禁止患者就诊 enrich）。
     *
     * @param rows 耗材明细 DTO
     */
    private void fillConsumableCardDisplayFields(List<NurseConsumableDetailRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> deviceDefIds = new LinkedHashSet<>();
        for (NurseConsumableDetailRowDto row : rows) {
            if (row != null && row.getDeviceDefId() != null) {
                deviceDefIds.add(row.getDeviceDefId());
            }
        }
        Map<Long, DeviceDefinition> definitionById = new HashMap<>();
        if (!deviceDefIds.isEmpty()) {
            List<DeviceDefinition> definitions =
                this.deviceDefinitionQueryService.getAllDeviceDefinitions(deviceDefIds);
            for (DeviceDefinition definition : definitions) {
                if (definition != null && definition.getId() != null) {
                    definitionById.put(definition.getId(), definition);
                }
            }
        }
        for (NurseConsumableDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            row.setHvcmDisplay(this.resolveCardHvcmDisplay(row.getHvcmFlag()));
            if (row.getDeviceDefId() == null) {
                continue;
            }
            DeviceDefinition definition = definitionById.get(row.getDeviceDefId());
            if (definition == null) {
                continue;
            }
            if (definition.getName() != null) {
                row.setDeviceName(definition.getName().trim());
            }
            if (definition.getTotalVolume() != null) {
                row.setSpecText(definition.getTotalVolume().trim());
            }
            if (row.getHvcmFlag() == null) {
                row.setHvcmFlag(definition.getHvcmFlag());
                row.setHvcmDisplay(this.resolveCardHvcmDisplay(definition.getHvcmFlag()));
            }
        }
    }

    /**
     * 高/低值展示文案（与 Assembler 同常量）。
     *
     * @param hvcmFlag 高值标志
     * @return 展示名
     */
    private String resolveCardHvcmDisplay(Boolean hvcmFlag) {
        if (hvcmFlag == null) {
            return MedicalTechWorkloadConstants.HVCM_UNKNOWN_DISPLAY;
        }
        if (Boolean.TRUE.equals(hvcmFlag)) {
            return MedicalTechWorkloadConstants.HVCM_HIGH_DISPLAY;
        }
        return MedicalTechWorkloadConstants.HVCM_LOW_DISPLAY;
    }

    /**
     * 诊疗明细按护士分桶。
     *
     * @param rows 诊疗明细
     * @return nurseId → 行
     */
    private Map<Long, List<NurseExecutionDetailRowDto>> bucketExecutionRowsByNurse(
        List<NurseExecutionDetailRowDto> rows) {
        Map<Long, List<NurseExecutionDetailRowDto>> byNurse = new LinkedHashMap<>();
        if (rows == null) {
            return byNurse;
        }
        for (NurseExecutionDetailRowDto row : rows) {
            if (row == null || row.getPractitionerId() == null) {
                continue;
            }
            List<NurseExecutionDetailRowDto> bucket = byNurse.get(row.getPractitionerId());
            if (bucket == null) {
                bucket = new ArrayList<>();
                byNurse.put(row.getPractitionerId(), bucket);
            }
            bucket.add(row);
        }
        return byNurse;
    }

    /**
     * 耗材明细按护士分桶。
     *
     * @param rows 耗材明细
     * @return nurseId → 行
     */
    private Map<Long, List<NurseConsumableDetailRowDto>> bucketConsumableRowsByNurse(
        List<NurseConsumableDetailRowDto> rows) {
        Map<Long, List<NurseConsumableDetailRowDto>> byNurse = new LinkedHashMap<>();
        if (rows == null) {
            return byNurse;
        }
        for (NurseConsumableDetailRowDto row : rows) {
            if (row == null || row.getPractitionerId() == null) {
                continue;
            }
            List<NurseConsumableDetailRowDto> bucket = byNurse.get(row.getPractitionerId());
            if (bucket == null) {
                bucket = new ArrayList<>();
                byNurse.put(row.getPractitionerId(), bucket);
            }
            bucket.add(row);
        }
        return byNurse;
    }

    /**
     * 收集诊疗行售价列表。
     *
     * @param rows 诊疗行
     * @return 售价列表
     */
    private List<BigDecimal> collectSaleAmounts(List<NurseExecutionDetailRowDto> rows) {
        List<BigDecimal> amounts = new ArrayList<>();
        for (NurseExecutionDetailRowDto row : rows) {
            if (row != null && row.getSaleAmount() != null) {
                amounts.add(row.getSaleAmount());
            }
        }
        return amounts;
    }

    /**
     * 收集诊疗行优惠列表。
     *
     * @param rows 诊疗行
     * @return 优惠列表
     */
    private List<BigDecimal> collectDiscountAmounts(List<NurseExecutionDetailRowDto> rows) {
        List<BigDecimal> amounts = new ArrayList<>();
        for (NurseExecutionDetailRowDto row : rows) {
            if (row != null && row.getDiscountAmount() != null) {
                amounts.add(row.getDiscountAmount());
            }
        }
        return amounts;
    }

    /**
     * 收集诊疗行实收列表。
     *
     * @param rows 诊疗行
     * @return 实收列表
     */
    private List<BigDecimal> collectActualReceivedAmounts(List<NurseExecutionDetailRowDto> rows) {
        List<BigDecimal> amounts = new ArrayList<>();
        for (NurseExecutionDetailRowDto row : rows) {
            if (row != null && row.getActualReceivedAmount() != null) {
                amounts.add(row.getActualReceivedAmount());
            }
        }
        return amounts;
    }

    /**
     * 收集耗材行售价列表。
     *
     * @param rows 耗材行
     * @return 售价列表
     */
    private List<BigDecimal> collectSaleAmountsFromConsumable(List<NurseConsumableDetailRowDto> rows) {
        List<BigDecimal> amounts = new ArrayList<>();
        for (NurseConsumableDetailRowDto row : rows) {
            if (row != null && row.getSaleAmount() != null) {
                amounts.add(row.getSaleAmount());
            }
        }
        return amounts;
    }

    /**
     * 收集耗材行优惠列表。
     *
     * @param rows 耗材行
     * @return 优惠列表
     */
    private List<BigDecimal> collectDiscountAmountsFromConsumable(List<NurseConsumableDetailRowDto> rows) {
        List<BigDecimal> amounts = new ArrayList<>();
        for (NurseConsumableDetailRowDto row : rows) {
            if (row != null && row.getDiscountAmount() != null) {
                amounts.add(row.getDiscountAmount());
            }
        }
        return amounts;
    }

    /**
     * 收集耗材行实收列表。
     *
     * @param rows 耗材行
     * @return 实收列表
     */
    private List<BigDecimal> collectActualReceivedAmountsFromConsumable(List<NurseConsumableDetailRowDto> rows) {
        List<BigDecimal> amounts = new ArrayList<>();
        for (NurseConsumableDetailRowDto row : rows) {
            if (row != null && row.getActualReceivedAmount() != null) {
                amounts.add(row.getActualReceivedAmount());
            }
        }
        return amounts;
    }

    /**
     * 收集耗材行进价列表（跳过 null）。
     *
     * @param rows 耗材行
     * @return 进价列表
     */
    private List<BigDecimal> collectPurchaseAmountsFromConsumable(List<NurseConsumableDetailRowDto> rows) {
        List<BigDecimal> amounts = new ArrayList<>();
        for (NurseConsumableDetailRowDto row : rows) {
            if (row != null && row.getPurchaseAmount() != null) {
                amounts.add(row.getPurchaseAmount());
            }
        }
        return amounts;
    }

    /**
     * 汇总可空明细金额；空列表返回 null。
     *
     * @param amounts 明细金额
     * @return 合计；无有效值时为 null
     */
    private BigDecimal sumNullableDetailAmounts(List<BigDecimal> amounts) {
        if (amounts == null || amounts.isEmpty()) {
            return null;
        }
        return this.nurseWorkloadAmountEnricher.sumDetailAmounts(amounts);
    }

    /**
     * 浅拷贝读查询（卡片墙诊疗/耗材分轴，禁止共享可变岗池字段）。
     *
     * @param source 已 prepare 的源 Query
     * @return 新实例
     */
    private NurseWorkloadPageQuery copyNurseWorkloadPageQuery(NurseWorkloadPageQuery source) {
        NurseWorkloadPageQuery copy = new NurseWorkloadPageQuery();
        if (source == null) {
            return copy;
        }
        copy.setEncounterScope(source.getEncounterScope());
        copy.setDateFrom(source.getDateFrom());
        copy.setDateTo(source.getDateTo());
        copy.setPractitionerId(source.getPractitionerId());
        copy.setPractitionerIds(source.getPractitionerIds());
        copy.setRequestingOrgId(source.getRequestingOrgId());
        copy.setResolvedEncounterClassCode(source.getResolvedEncounterClassCode());
        copy.setResolvedEncounterScope(source.getResolvedEncounterScope());
        copy.setDeviceAutoInventoryDeductEnabled(source.getDeviceAutoInventoryDeductEnabled());
        copy.setCategoryEnumByServiceRequestId(source.getCategoryEnumByServiceRequestId());
        copy.setHvcmFlagByDeviceDefId(source.getHvcmFlagByDeviceDefId());
        copy.setServiceRequestOrgClassMode(source.getServiceRequestOrgClassMode());
        copy.setServiceRequestOrganizationIds(source.getServiceRequestOrganizationIds());
        copy.setDeviceDispenseLocationOrganizationIds(source.getDeviceDispenseLocationOrganizationIds());
        copy.setPageNo(source.getPageNo());
        copy.setPageSize(source.getPageSize());
        return copy;
    }

    /**
     * 医技耗材归属轴：发放房挂靠科（本级/父级）为 TECH 即计；选科再按挂靠科 IN 收窄。
     *
     * <p><strong>禁止</strong>把诊疗用的医技岗 {@code practitionerIds} 套到耗材——护士在 TECH 耗材房扣库
     * 须进医技报表、出护士报表（护士侧 EXCLUDE_TECH 发放房）。已选单人仍按发放人收窄。</p>
     *
     * @param query             耗材读查询（就地改）
     * @param workDepartmentIds 工作科室列表；空=总览不按科再收窄
     */
    private void applyMedicalTechConsumableAttributionScope(
        NurseWorkloadPageQuery query,
        List<Long> workDepartmentIds) {
        if (query == null) {
            return;
        }
        // 未选单人 → 清岗池，改走发放房轴
        if (query.getPractitionerId() == null) {
            query.setPractitionerIds(null);
        }
        // 已选工作科室（可多选）→ 发放房挂靠科 IN；未选不收窄
        if (workDepartmentIds != null && !workDepartmentIds.isEmpty()) {
            query.setDeviceDispenseLocationOrganizationIds(workDepartmentIds);
        } else {
            query.setDeviceDispenseLocationOrganizationIds(null);
        }
    }

    /**
     * 按工作科室收窄：医技事实轴 = 申请<strong>执行科室</strong> {@code ServiceRequest.org_id}（可多选 IN）。
     *
     * <p>已选单人时以 {@code practitionerId} 为准，不再叠加科室集合。
     * {@code organizationIds} 为空则不收窄（总览 ONLY_TECH 全科）。
     * <strong>禁止</strong>用医技岗执行人 IN 冒充执行科室（护士代执行仍归该 TECH 科）。
     * 科室统计路径清空 {@code requestingOrgId}。</p>
     *
     * @param query           领域读查询（就地写入）
     * @param organizationIds 工作科室主键列表；空=不收窄
     */
    private void applyWorkDepartmentScope(NurseWorkloadPageQuery query, List<Long> organizationIds) {
        if (query == null) {
            return;
        }
        // 单人明细优先：不叠加科室执行科 IN
        if (query.getPractitionerId() != null) {
            return;
        }
        if (organizationIds == null || organizationIds.isEmpty()) {
            return;
        }
        // Pre：按申请执行科室多选 IN 收窄（非医技岗人员集合）
        query.setServiceRequestOrganizationIds(organizationIds);
        // 清除岗池，避免 Criteria 再按执行人滤掉护士代执行
        query.setPractitionerIds(null);
        // 科室统计不再按开立科室二次过滤金额
        query.setRequestingOrgId(null);
    }

    /**
     * 加载医技人员下拉：未选科室为医技岗全员，已选（可多选）则按工作科室岗并集收窄。
     *
     * @param workDepartmentIds 工作科室列表；空表示不按科室收窄
     * @return 去重后的人员列表
     */
    private List<Practitioner> listMedicalTechPractitionersByWorkDepartments(List<Long> workDepartmentIds) {
        if (workDepartmentIds == null || workDepartmentIds.isEmpty()) {
            return this.listMedicalTechPractitionersByWorkDepartment(null);
        }
        List<Practitioner> merged = new ArrayList<>();
        LinkedHashSet<Long> seen = new LinkedHashSet<>();
        for (Long workDepartmentId : workDepartmentIds) {
            this.appendRolePractitioners(
                merged, seen, PlatformRoleCodeConstants.ROLE_MEDICAL_TECH, workDepartmentId);
        }
        return merged;
    }

    /**
     * 加载医技人员下拉（单科遗留入口）。
     *
     * @param workDepartmentId 工作科室；空表示不按科室收窄
     * @return 去重后的人员列表
     */
    private List<Practitioner> listMedicalTechPractitionersByWorkDepartment(Long workDepartmentId) {
        List<Practitioner> merged = new ArrayList<>();
        LinkedHashSet<Long> seen = new LinkedHashSet<>();
        this.appendRolePractitioners(merged, seen, PlatformRoleCodeConstants.ROLE_MEDICAL_TECH, workDepartmentId);
        return merged;
    }

    /**
     * 把某一平台角色的在职人员并入列表，已出现的主键跳过。
     *
     * @param merged           累积列表
     * @param seen             已写入的人员主键
     * @param roleCode         平台角色 code
     * @param workDepartmentId 工作科室；空则该角色全员
     */
    private void appendRolePractitioners(
            List<Practitioner> merged,
            Set<Long> seen,
            String roleCode,
            Long workDepartmentId) {
        List<Practitioner> rows = this.practitionerRoleScopeLoader.listActivePractitionersForPlatformRole(
            roleCode, workDepartmentId);
        if (rows == null) {
            return;
        }
        for (Practitioner row : rows) {
            if (row == null || row.getId() == null) {
                continue;
            }
            // 双角色人员只出现一次
            if (seen.add(row.getId())) {
                merged.add(row);
            }
        }
    }

    /**
     * 耗材数量代数和。
     *
     * @param rows 耗材行
     * @return 数量合计
     */
    private BigDecimal sumConsumableQuantities(List<NurseConsumableDetailRowDto> rows) {
        BigDecimal total = BigDecimal.ZERO;
        for (NurseConsumableDetailRowDto row : rows) {
            if (row != null && row.getQuantity() != null) {
                total = total.add(row.getQuantity());
            }
        }
        return total;
    }

    /**
     * 由诊疗明细聚合成类目汇总行。
     *
     * @param rows 单护士诊疗明细
     * @return 类目汇总
     */
    private List<NurseExecutionSummaryRowDto> buildExecutionSummaryRowsFromDetails(
        List<NurseExecutionDetailRowDto> rows) {
        Map<String, NurseExecutionSummaryRowDto> bucket = new LinkedHashMap<>();
        for (NurseExecutionDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            String categoryKey = "";
            if (row.getCategoryEnum() != null) {
                categoryKey = row.getCategoryEnum();
            }
            NurseExecutionSummaryRowDto summary = bucket.get(categoryKey);
            if (summary == null) {
                summary = new NurseExecutionSummaryRowDto();
                summary.setCategoryEnum(row.getCategoryEnum());
                summary.setCategoryDisplay(row.getCategoryDisplay());
                summary.setExecutionCount(0L);
                bucket.put(categoryKey, summary);
            }
            summary.setExecutionCount(summary.getExecutionCount() + 1L);
        }
        return new ArrayList<>(bucket.values());
    }

    /**
     * 由耗材明细聚合成高/低值汇总行。
     *
     * @param rows 单护士耗材明细
     * @return hvcm 汇总
     */
    private List<NurseConsumableSummaryRowDto> buildConsumableSummaryRowsFromDetails(
        List<NurseConsumableDetailRowDto> rows) {
        Map<String, NurseConsumableSummaryRowDto> bucket = new LinkedHashMap<>();
        for (NurseConsumableDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            String bucketKey = "HVCM_NULL";
            if (Boolean.TRUE.equals(row.getHvcmFlag())) {
                bucketKey = "HVCM_TRUE";
            } else if (Boolean.FALSE.equals(row.getHvcmFlag())) {
                bucketKey = "HVCM_FALSE";
            }
            NurseConsumableSummaryRowDto summary = bucket.get(bucketKey);
            if (summary == null) {
                summary = new NurseConsumableSummaryRowDto();
                summary.setHvcmFlag(row.getHvcmFlag());
                summary.setHvcmDisplay(row.getHvcmDisplay());
                summary.setQuantityTotal(BigDecimal.ZERO);
                bucket.put(bucketKey, summary);
            }
            if (row.getQuantity() != null) {
                summary.setQuantityTotal(summary.getQuantityTotal().add(row.getQuantity()));
            }
        }
        return new ArrayList<>(bucket.values());
    }

    /**
     * 由耗材明细聚合成品名 chip。
     *
     * @param rows 单护士耗材明细
     * @return chip 列表
     */
    private List<NurseConsumableItemChipDto> buildConsumableItemChips(List<NurseConsumableDetailRowDto> rows) {
        Map<String, NurseConsumableItemChipDto> bucket = new LinkedHashMap<>();
        for (NurseConsumableDetailRowDto row : rows) {
            if (row == null) {
                continue;
            }
            String name = "";
            if (row.getDeviceName() != null) {
                name = row.getDeviceName().trim();
            }
            String spec = "";
            if (row.getSpecText() != null) {
                spec = row.getSpecText().trim();
            }
            String label = name;
            if (!name.isEmpty() && !spec.isEmpty()) {
                label = name + "(" + spec + ")";
            } else if (name.isEmpty() && !spec.isEmpty()) {
                label = spec;
            } else if (name.isEmpty()) {
                label = "未知耗材";
            }
            String key = String.valueOf(row.getDeviceDefId()) + "::" + label;
            NurseConsumableItemChipDto chip = bucket.get(key);
            if (chip == null) {
                chip = new NurseConsumableItemChipDto();
                chip.setKey(key);
                chip.setLabel(label);
                chip.setQuantity(BigDecimal.ZERO);
                bucket.put(key, chip);
            }
            if (row.getQuantity() != null) {
                chip.setQuantity(chip.getQuantity().add(row.getQuantity()));
            }
        }
        return new ArrayList<>(bucket.values());
    }
}
