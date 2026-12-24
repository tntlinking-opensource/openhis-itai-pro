/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.pharmacy.prescriptionquery.service;
import com.zxplat.application.outpatient.pharmacy.prescriptionquery.dto.OutpatientPharmacyPrescriptionDrugLineDto;
import com.zxplat.application.outpatient.pharmacy.prescriptionquery.mapper.OutpatientPharmacyPrescriptionQueryMapper;
import com.zxplat.application.outpatient.pharmacy.prescriptionquery.request.LoadOutpatientPharmacyPrescriptionQueryPageInitRequest;
import com.zxplat.application.outpatient.pharmacy.prescriptionquery.request.PageOutpatientPharmacyPrescriptionQueryRequest;
import com.zxplat.application.outpatient.pharmacy.prescriptionquery.response.LoadOutpatientPharmacyPrescriptionQueryPageInitResponse;
import com.zxplat.application.outpatient.pharmacy.prescriptionquery.response.PageOutpatientPharmacyPrescriptionQueryResponse;
import com.zxplat.application.outpatient.pharmacy.prescriptionquery.support.OutpatientPharmacyPrescriptionQueryReadAssembler;
import com.zxplat.application.outpatient.pharmacy.prescriptionquery.support.OutpatientPharmacyPrescriptionQuerySupport;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.encounter.entity.EncounterDiagnosis;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.clinical.conditiondefinition.queries.model.ConditionDefinitionBatchItemQueryModel;
import com.zxplat.domain.clinical.conditiondefinition.service.ConditionDefinitionQueryService;
import com.zxplat.domain.financial.contract.queries.model.ContractListItemQueryModel;
import com.zxplat.domain.financial.contract.service.ContractQueryService;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.medication.medicationrequest.query.OutpatientSignedPrescriptionDrugLinePageQuery;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.queries.model.OutpatientSignedPrescriptionSummaryCountQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.custom.prescriptionreview.queries.model.PrescriptionReviewQueryModel;
import com.zxplat.domain.custom.prescriptionreview.service.PrescriptionReviewQueryService;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.OutpatientPharmacyPrescriptionQueryConstants;
import com.zxplat.domain.share.constants.PrescriptionSplitConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.enums.PrescriptionReviewStatus;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
/**
 * 门诊处方查询应用服务（AS-OP-PHA-005，IF-OPQ-01～02）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>Gate：登录、开方时间窗、分页窗口（失败码 EX-OPQ-101/102）。</li>
 *   <li>Pre：跨聚合预写 resolved*（B.6.4）与页内批量读；禁止按行 N+1。</li>
 *   <li>Asm：Mapper + ReadAssembler 装配平铺行；本期无写路径 Cmd。</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar} →
 * {@code POST /api/app/outpatientPharmacyPrescriptionQuery/{methodName}}；不另写 RestController。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutpatientPharmacyPrescriptionQueryAppService {
    /** 读路径登录门禁。 */
    private final CurrentOperatorResolver currentOperatorResolver;
    /** 分页窗口 Gate（pageNo/pageSize≥1）。 */
    private final PageWindowGate pageWindowGate;
    /** 术语下拉（处方类别 rx_type_code / 355）。 */
    private final TerminologyOptionLoader terminologyOptionLoader;
    /** 费用性质读侧（分类选项与页内合同索引）。 */
    private final ContractQueryService contractQueryService;
    /** 药品申请主读（已签发处方行分页）。 */
    private final MedicationRequestQueryService medicationRequestQueryService;
    /** 筛选项与 AMB/患者关键字预解析。 */
    private final OutpatientPharmacyPrescriptionQuerySupport prescriptionQuerySupport;
    /** 药品目录读侧（名称/规格/inject_flag）。 */
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;
    /** 发放读侧（状态筛预解析与行展示）。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    /** 收费明细读侧（状态筛预解析与行展示）。 */
    private final ChargeItemQueryService chargeItemQueryService;
    /** 诊断定义读侧。 */
    private final ConditionDefinitionQueryService conditionDefinitionQueryService;
    /** 就诊诊断读侧：由 {@code encounterDiagnosisIds} 解析诊断定义。 */
    private final EncounterQueryService encounterQueryService;
    /** 门诊就诊上下文（门诊号、患者名）。 */
    private final EncounterContextReader encounterContextReader;
    /** 开单医生主档。 */
    private final PractitionerQueryService practitionerQueryService;
    /** 开单科室主档（药嘱 org_id → 名称）。 */
    private final OrganizationQueryService organizationQueryService;
    /** 点评读侧：点评态筛 Pre 预写有效点评处方号（B.6.4）。 */
    private final PrescriptionReviewQueryService prescriptionReviewQueryService;
    /** 平铺行装配（含方级含输液）。 */
    private final OutpatientPharmacyPrescriptionQueryReadAssembler prescriptionQueryReadAssembler;
    /** Request/Response 与领域 Query 映射。 */
    private final OutpatientPharmacyPrescriptionQueryMapper prescriptionQueryMapper;
    /**
     * IF-OPQ-01：门诊处方查询页初始化。
     *
     * <p>下发收费/发药状态、处方类别 355、医保类别、费用性质三档、含输液三态、开单科室、
     * 点评状态、是否合理、药品类型（药典），以及默认本年开方日起止。</p>
     *
     * @param request 空体占位请求
     * @return 筛选项与默认本年开方日
     * @throws BusinessException EX-OPQ-101 未登录或元数据加载失败
     */
    public LoadOutpatientPharmacyPrescriptionQueryPageInitResponse loadOutpatientPharmacyPrescriptionQueryPageInit(
        LoadOutpatientPharmacyPrescriptionQueryPageInitRequest request) {
        // Gate：未登录则拒绝进页，避免匿名拉取术语与合同元数据
        this.currentOperatorResolver.requireOperatorId(
            OutpatientPharmacyPrescriptionQueryConstants.EX_OPQ_101,
            "页面初始化失败，请稍后重试");
        try {
            // Pre：收费状态下拉（待收费/已结算/退款中/已退款）
            List<OptionDto> chargeStatusOptions = this.prescriptionQuerySupport.buildChargeStatusOptions();
            // Pre：发药状态下拉（覆盖未发与已发）
            List<OptionDto> dispenseStatusOptions = this.prescriptionQuerySupport.buildDispenseStatusOptions();
            // Pre：术语 355 处方类别（本院去掉急诊/儿科与饮片冗余码 9）
            List<OptionDto> rxTypeOptions = this.filterProductRxTypeOptions(
                this.terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.RX_TYPE_CODE));
            // Pre：医保类别（门诊向 YbMedType）
            List<OptionDto> medTypeOptions = this.prescriptionQuerySupport.buildMedTypeOptions();
            // Pre：费用性质分类三档（自费/省医保/市医保）
            List<OptionDto> contractCategoryOptions =
                this.prescriptionQuerySupport.buildContractCategoryOptions();
            // Pre：含输液 ALL/YES/NO
            List<OptionDto> infusionFilterOptions =
                this.prescriptionQuerySupport.buildInfusionFilterOptions();
            // Pre：开单科室（门诊启用科室）
            List<OptionDto> organizationOptions =
                this.prescriptionQuerySupport.buildOrganizationOptions();
            // Pre：点评状态 PENDING/REVIEWED
            List<OptionDto> reviewStatusOptions =
                this.prescriptionQuerySupport.buildReviewStatusOptions();
            // Pre：是否合理
            List<OptionDto> reasonableOptions =
                this.prescriptionQuerySupport.buildReasonableOptions();
            // Pre：药品类型（药典 medication_category_code）
            List<OptionDto> medicationCategoryOptions =
                this.terminologyOptionLoader.loadOptions(
                    TerminologyCodeSystemNameConstants.MEDICATION_CATEGORY_CODE);
            LocalDate today = LocalDate.now();
            LocalDate yearStart = today.withDayOfYear(1);
            LocalDate yearEnd = today.withDayOfYear(today.lengthOfYear());
            String defaultFrom = yearStart.format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER);
            String defaultTo = yearEnd.format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER);
            // Asm：默认本年窗 + 步骤筛选项 → 初始化响应
            return this.prescriptionQueryMapper.toLoadPageInitResponse(
                defaultFrom,
                defaultTo,
                chargeStatusOptions,
                dispenseStatusOptions,
                rxTypeOptions,
                medTypeOptions,
                contractCategoryOptions,
                infusionFilterOptions,
                organizationOptions,
                reviewStatusOptions,
                reasonableOptions,
                medicationCategoryOptions);
        } catch (RuntimeException ex) {
            log.warn("门诊处方查询页初始化失败", ex);
            throw new BusinessException(
                OutpatientPharmacyPrescriptionQueryConstants.EX_OPQ_101,
                "页面初始化失败，请稍后重试");
        }
    }
    /**
     * IF-OPQ-02：按处方号分页查询门诊已签发处方（展开本页各方药品明细供前端聚合成「一张方一行」）。
     *
     * <p>主事实为 {@code med_medication_request} 已签发行；正方与退方均纳入。
     * {@code pageSize}/{@code totalCount} 按<strong>处方号去重（张数）</strong>；content 为本页各方全部明细行。
     * 可选 {@code prescriptionNo} 精确匹配供详情整方重载。</p>
     *
     * @param request 筛选与分页参数（开方时间窗必填）
     * @return 本页各方明细 + 方级 totalCount + 页脚去重汇总
     * @throws BusinessException EX-OPQ-101 未登录；EX-OPQ-102 时间窗非法；EX-OPQ-103 查询失败
     */
    public PageOutpatientPharmacyPrescriptionQueryResponse pageOutpatientPharmacyPrescriptionQuery(
        PageOutpatientPharmacyPrescriptionQueryRequest request) {
        // Gate：未登录禁止查询
        this.currentOperatorResolver.requireOperatorId(
            OutpatientPharmacyPrescriptionQueryConstants.EX_OPQ_101,
            "页面初始化失败，请稍后重试");
        // Gate：分页窗口非法时直接拒绝，避免无界扫描
        this.pageWindowGate.requirePositivePageWindow(
            request,
            OutpatientPharmacyPrescriptionQueryConstants.EX_OPQ_103,
            "分页参数无效");
        // Gate：开立日起止必填且 from≤to，非法码 EX-OPQ-102，禁止进入 Pre
        LocalDate openedFrom = this.parseOpenedDateOrThrow(request.getOpenedDateFrom());
        LocalDate openedTo = this.parseOpenedDateOrThrow(request.getOpenedDateTo());
        if (openedFrom.isAfter(openedTo)) {
            throw new BusinessException(
                OutpatientPharmacyPrescriptionQueryConstants.EX_OPQ_102,
                "请选择有效的开方时间范围");
        }
        LocalDateTime openedStart = openedFrom.atStartOfDay();
        LocalDateTime openedEnd = openedTo.atTime(LocalTime.MAX);
        try {
            // Pre：患者关键字或全院 AMB 窗 → resolvedEncounterIds（AS-SDD §3.3 步骤 3）
            OutpatientPharmacyPrescriptionQuerySupport.PatientScope patientScope =
                this.prescriptionQuerySupport.enrichPatientKeywordFilters(
                    request.getPatientKeyword(),
                    openedStart,
                    openedEnd);
            // Pre：仅收费/发药/点评筛需要窗口 med_req；默认分页不拉全窗 id，避免无谓物化
            boolean needWindowMedReqIds = StringUtils.isNotEmpty(request.getChargeStatusEnum())
                || StringUtils.isNotEmpty(request.getDispenseStatusEnum())
                || StringUtils.isNotEmpty(request.getReviewStatusEnum())
                || request.getReasonableFlag() != null;
            List<Long> windowMedReqIds = null;
            if (needWindowMedReqIds) {
                windowMedReqIds =
                    this.medicationRequestQueryService.listOutpatientSignedMedicationRequestIdsInOpenedWindow(
                        openedStart,
                        openedEnd,
                        patientScope.getResolvedEncounterIds());
            }
            // Pre：收费状态 → 仅在窗口 med_req 内按状态收窄
            List<Long> chargeResolvedIds = null;
            if (StringUtils.isNotEmpty(request.getChargeStatusEnum())) {
                chargeResolvedIds =
                    this.chargeItemQueryService.listDistinctServiceIdsByStatusEnumAndServiceTableAndServiceIdIn(
                        request.getChargeStatusEnum().trim(),
                        TableNameConstants.MED_MEDICATION_REQUEST,
                        windowMedReqIds);
            }
            // Pre：发药状态 → 仅在窗口 med_req 内按状态收窄
            List<Long> dispenseResolvedIds = null;
            if (StringUtils.isNotEmpty(request.getDispenseStatusEnum())) {
                dispenseResolvedIds =
                    this.medicationDispenseQueryService.listDistinctMedicationRequestIdsByStatusEnumAndMedReqIdIn(
                        request.getDispenseStatusEnum().trim(),
                        windowMedReqIds);
            }
            // Pre：含输液≠ALL 时拉取注射目录主键；ALL 或空则跳过
            List<Long> injectMedicationIds = null;
            String infusionFilter = request.getInfusionFilterCode();
            if (StringUtils.isNotEmpty(infusionFilter)
                && !OutpatientPharmacyPrescriptionQueryConstants.INFUSION_FILTER_ALL.equals(
                    infusionFilter.trim())) {
                injectMedicationIds = this.medicationDefinitionQueryService.listIdsByInjectFlag(Boolean.TRUE);
            }
            // Pre：费用性质分类非空时预解析合同 id（ContractCategory 与 ChargeTypeCategory 双码并查）；空则跳过
            List<Long> contractResolvedIds = null;
            if (StringUtils.isNotEmpty(request.getContractCategoryCode())) {
                contractResolvedIds =
                    this.contractQueryService.listIdsByCategoryEnum(request.getContractCategoryCode().trim());
            }
            // Asm：Request + 患者范围 → 领域分页 Query（开方时间窗随请求映射）
            OutpatientSignedPrescriptionDrugLinePageQuery query =
                this.prescriptionQueryMapper.toPageQuery(request, patientScope);
            query.setResolvedMedicationRequestIdsForChargeStatus(chargeResolvedIds);
            query.setResolvedMedicationRequestIdsForDispenseStatus(dispenseResolvedIds);
            query.setResolvedMedicationIdsForInjectFlag(injectMedicationIds);
            query.setResolvedContractIdsForCategory(contractResolvedIds);
            // Pre：含输液方号一次解析，供 Spec 多次 toPredicate 复用
            if (injectMedicationIds != null) {
                query.setResolvedPrescriptionNosForInfusionFilter(
                    this.medicationRequestQueryService.listSignedPrescriptionNosByMedicationIdsInOpenedWindow(
                        injectMedicationIds, query.getStartDate(), query.getEndDate()));
            }
            // Pre：医保类别非空时：诊断 id（AMB 范围）→ 引用该诊断的药品申请 id
            if (StringUtils.isNotEmpty(request.getMedTypeCode())) {
                List<Long> encounterScopeIds = query.getResolvedEncounterIds();
                List<Long> diagnosisIdsForMedType =
                    this.encounterQueryService.listEncounterDiagnosisIdsByMedTypeAndEncounterIdIn(
                        request.getMedTypeCode().trim(),
                        encounterScopeIds);
                List<Long> medTypeResolvedIds =
                    this.medicationRequestQueryService.listIdsReferencingAnyEncounterDiagnosisId(
                        diagnosisIdsForMedType);
                query.setResolvedMedicationRequestIdsForMedType(medTypeResolvedIds);
            }
            // Pre：药品类型（药典 category_code）→ 目录主键 + 方号一次解析
            if (StringUtils.isNotEmpty(request.getMedicationCategoryCode())) {
                List<Long> categoryMedicationIds =
                    this.medicationDefinitionQueryService.listIdsByCategoryCodesIn(
                        List.of(request.getMedicationCategoryCode().trim()));
                query.setResolvedMedicationIdsForCategory(categoryMedicationIds);
                query.setResolvedPrescriptionNosForCategoryFilter(
                    this.medicationRequestQueryService.listSignedPrescriptionNosByMedicationIdsInOpenedWindow(
                        categoryMedicationIds, query.getStartDate(), query.getEndDate()));
            }
            // Pre：点评状态 / 是否合理 → 开立窗内 INCLUDE 方号（禁止租户全量点评扫描）
            this.applyReviewFilterToPageQuery(request, query, windowMedReqIds);
            // Pre：按方分页并展开本页各方明细（已签发、正方+退方；total=方数）
            Page<MedicationRequestListQueryModel> page =
                this.medicationRequestQueryService.pageOutpatientSignedPrescriptionsAsDrugLines(query);
            // Pre：同规约轻量 COUNT DISTINCT（页脚总处方量 / 就诊人数；与分页 total 同口径）
            OutpatientSignedPrescriptionSummaryCountQueryModel summary =
                this.medicationRequestQueryService.countOutpatientSignedPrescriptionSummary(query);
            // Pre+Asm：页内批量装关联后装配平铺行
            List<OutpatientPharmacyPrescriptionDrugLineDto> rows =
                this.assemblePageRows(page.getContent());
            // Asm：分页元数据 + 平铺行 + 去重汇总
            return this.prescriptionQueryMapper.toPageResponse(
                page,
                rows,
                summary.getPrescriptionCount(),
                summary.getVisitPatientCount());
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("门诊处方查询分页失败", ex);
            throw new BusinessException(
                OutpatientPharmacyPrescriptionQueryConstants.EX_OPQ_103,
                "查询失败，请稍后重试");
        }
    }
    /**
     * 将点评状态 / 是否合理筛预写到领域分页 Query（开立窗内 INCLUDE，B.6.4）。
     *
     * <p>待点评=开立窗内已签发方号减去有效点评（与发药态无关）；已点评=窗口方号与有效点评交集（可再按合理）。
     * 禁止租户全量 listActive 扫描。</p>
     *
     * @param request         分页请求
     * @param query           领域分页入参（就地写入）
     * @param windowMedReqIds 开立窗+AMB 已签发药品申请 id
     */
    private void applyReviewFilterToPageQuery(
        PageOutpatientPharmacyPrescriptionQueryRequest request,
        OutpatientSignedPrescriptionDrugLinePageQuery query,
        List<Long> windowMedReqIds) {
        String reviewStatus = null;
        if (StringUtils.isNotEmpty(request.getReviewStatusEnum())) {
            reviewStatus = request.getReviewStatusEnum().trim();
        }
        Boolean reasonableFlag = request.getReasonableFlag();
        // 未传点评相关筛：不写模式，领域跳过
        if (reviewStatus == null && reasonableFlag == null) {
            return;
        }
        // 待点评叠是否合理：矛盾 → 空 INCLUDE
        if (PrescriptionReviewStatus.PENDING.getCode().equals(reviewStatus)) {
            if (reasonableFlag != null) {
                query.setResolvedPrescriptionNosForReview(List.of());
                query.setReviewPrescriptionFilterMode(
                    OutpatientPharmacyPrescriptionQueryConstants.REVIEW_PRESCRIPTION_FILTER_INCLUDE);
                return;
            }
            List<String> pendingNos = this.resolvePendingReviewPrescriptionNos(windowMedReqIds);
            query.setResolvedPrescriptionNosForReview(pendingNos);
            query.setReviewPrescriptionFilterMode(
                OutpatientPharmacyPrescriptionQueryConstants.REVIEW_PRESCRIPTION_FILTER_INCLUDE);
            return;
        }
        // 已点评或仅传是否合理：窗口方 ∩ 有效点评（可再按合理）
        if (reviewStatus == null
            || PrescriptionReviewStatus.REVIEWED.getCode().equals(reviewStatus)) {
            List<String> reviewedNos =
                this.resolveReviewedPrescriptionNosInWindow(windowMedReqIds, reasonableFlag);
            query.setResolvedPrescriptionNosForReview(reviewedNos);
            query.setReviewPrescriptionFilterMode(
                OutpatientPharmacyPrescriptionQueryConstants.REVIEW_PRESCRIPTION_FILTER_INCLUDE);
            return;
        }
        // 未知点评状态码：拒查
        query.setResolvedPrescriptionNosForReview(List.of());
        query.setReviewPrescriptionFilterMode(
            OutpatientPharmacyPrescriptionQueryConstants.REVIEW_PRESCRIPTION_FILTER_INCLUDE);
    }

    /**
     * 解析开立窗内「待点评」处方号：窗口已签发方号 − 有效点评（与发药/收费态无关）。
     *
     * @param windowMedReqIds 开立窗已签发药品申请 id
     * @return 待点评处方号；无命中为空列表
     */
    private List<String> resolvePendingReviewPrescriptionNos(List<Long> windowMedReqIds) {
        if (windowMedReqIds == null || windowMedReqIds.isEmpty()) {
            return List.of();
        }
        List<String> windowNos =
            this.medicationRequestQueryService.listDistinctPrescriptionNosByMedicationRequestIds(windowMedReqIds);
        if (windowNos.isEmpty()) {
            return List.of();
        }
        Map<String, PrescriptionReviewQueryModel> activeMap =
            this.prescriptionReviewQueryService.mapActiveByPrescriptionNos(windowNos);
        // 读侧约定非 null；防御空引用后按「全窗待点评」处理
        if (activeMap == null || activeMap.isEmpty()) {
            return windowNos;
        }
        List<String> pendingNos = new ArrayList<>();
        // 开立窗已签发方号中去掉已有有效点评 → 待点评（待收费/待配药/已发药均可）
        for (String no : windowNos) {
            if (!activeMap.containsKey(no)) {
                pendingNos.add(no);
            }
        }
        return pendingNos;
    }

    /**
     * 解析开立窗内已点评处方号（可选按是否合理收窄）。
     *
     * @param windowMedReqIds 开立窗已签发药品申请 id
     * @param reasonableFlag  是否合理；null=不限
     * @return 已点评处方号
     */
    private List<String> resolveReviewedPrescriptionNosInWindow(
        List<Long> windowMedReqIds,
        Boolean reasonableFlag) {
        if (windowMedReqIds == null || windowMedReqIds.isEmpty()) {
            return List.of();
        }
        List<String> windowNos =
            this.medicationRequestQueryService.listDistinctPrescriptionNosByMedicationRequestIds(windowMedReqIds);
        if (windowNos.isEmpty()) {
            return List.of();
        }
        Map<String, PrescriptionReviewQueryModel> activeMap =
            this.prescriptionReviewQueryService.mapActiveByPrescriptionNos(windowNos);
        List<String> reviewedNos = new ArrayList<>();
        // 窗口方号 ∩ 有效点评；可再按合理结论过滤
        for (Map.Entry<String, PrescriptionReviewQueryModel> entry : activeMap.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            if (reasonableFlag != null
                && !reasonableFlag.equals(entry.getValue().getReasonableFlag())) {
                continue;
            }
            reviewedNos.add(entry.getKey());
        }
        return reviewedNos;
    }

    /**
     * 解析开方日；空白或格式非法抛 EX-OPQ-102。
     *
     * @param openedDate 开立日字符串（yyyy-MM-dd）
     * @return 解析后的本地日期
     */
    private LocalDate parseOpenedDateOrThrow(String openedDate) {
        if (StringUtils.isEmpty(openedDate)) {
            throw new BusinessException(
                OutpatientPharmacyPrescriptionQueryConstants.EX_OPQ_102,
                "请选择有效的开方时间范围");
        }
        try {
            return LocalDate.parse(openedDate.trim(), GeneralSharedConstants.DATE_DISPLAY_FORMATTER);
        } catch (DateTimeParseException ex) {
            throw new BusinessException(
                OutpatientPharmacyPrescriptionQueryConstants.EX_OPQ_102,
                "请选择有效的开方时间范围");
        }
    }
    /**
     * 页内批量预热关联读后装配平铺行（AS-SDD §3.3 步骤 10～17）。
     *
     * @param requestRows 本页药品申请读模型
     * @return 应用层明细行；无数据时返回空列表
     */
    private List<OutpatientPharmacyPrescriptionDrugLineDto> assemblePageRows(
        List<MedicationRequestListQueryModel> requestRows) {
        if (requestRows == null || requestRows.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> medicationRequestIds = new LinkedHashSet<>();
        LinkedHashSet<Long> medicationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        LinkedHashSet<Long> encounterDiagnosisIds = new LinkedHashSet<>();
        LinkedHashSet<Long> contractIds = new LinkedHashSet<>();
        LinkedHashSet<Long> practitionerIds = new LinkedHashSet<>();
        LinkedHashSet<Long> organizationIds = new LinkedHashSet<>();
        // Loop：收集页内主键，供批量仓储读（禁止按行查）
        for (MedicationRequestListQueryModel row : requestRows) {
            if (row == null) {
                continue;
            }
            if (row.getId() != null) {
                medicationRequestIds.add(row.getId());
            }
            if (row.getMedicationId() != null) {
                medicationIds.add(row.getMedicationId());
            }
            if (row.getEncounterId() != null) {
                encounterIds.add(row.getEncounterId());
            }
            collectEncounterDiagnosisIdsFromIds(row.getEncounterDiagnosisIds(), encounterDiagnosisIds);
            if (row.getContractId() != null) {
                contractIds.add(row.getContractId());
            }
            if (row.getRequesterId() != null) {
                practitionerIds.add(row.getRequesterId());
            }
            // 开单科室：药嘱 org_id（BR-MRQ-029）
            if (row.getOrgId() != null) {
                organizationIds.add(row.getOrgId());
            }
        }
        Map<Long, Long> conditionDefinitionIdByEncounterDiagnosisId = new HashMap<>();
        Map<Long, String> medTypeByEncounterDiagnosisId = new HashMap<>();
        Set<Long> conditionDefinitionIds = new HashSet<>();
        if (!encounterDiagnosisIds.isEmpty()) {
            for (EncounterDiagnosis ed : this.encounterQueryService.listEncounterDiagnosisEntitiesByIds(encounterDiagnosisIds)) {
                if (ed == null || ed.getId() == null) {
                    continue;
                }
                if (ed.getConditionDefinitionId() != null) {
                    conditionDefinitionIdByEncounterDiagnosisId.put(ed.getId(), ed.getConditionDefinitionId());
                    conditionDefinitionIds.add(ed.getConditionDefinitionId());
                }
                // 医保类别：就诊诊断行 med_type（方头取首位诊断）
                if (StringUtils.isNotEmpty(ed.getMedType())) {
                    medTypeByEncounterDiagnosisId.put(ed.getId(), ed.getMedType());
                }
            }
        }
        // Pre：药品定义（名称/规格/inject_flag）
        List<MedicationDefinition> definitions =
            this.medicationDefinitionQueryService.findAllByIds(medicationIds);
        // Pre：收费明细（service_id = 药品申请 id）
        ChargeItemQueryCommand chargeCmd = new ChargeItemQueryCommand();
        chargeCmd.setServiceIds(medicationRequestIds);
        List<ChargeItem> chargeItems = this.chargeItemQueryService.listChargeItemsByServiceIds(chargeCmd);
        // Pre：发放行（代表态展示）
        List<MedicationDispense> dispenses =
            this.medicationDispenseQueryService.listMedicationDispensesByMedReqIds(medicationRequestIds);
        // Pre：诊断名称（ids 串首位就诊诊断 → conditionDefinitionId → 名称）
        List<ConditionDefinitionBatchItemQueryModel> conditions =
            this.conditionDefinitionQueryService.getConditionDefinitionListByIds(new ArrayList<>(conditionDefinitionIds));
        // Pre：费用性质分类（仅页内合同 id，禁止 listAllContracts）
        List<ContractListItemQueryModel> pageContracts =
            this.contractQueryService.listContractsByIds(contractIds);
        // Pre：门诊号与患者名、电话
        List<OutpatientEncounterContextQueryModel> encounterContexts =
            this.encounterContextReader.listOutpatientContextsByEncounterIdsOrdered(
                new ArrayList<>(encounterIds));
        // Pre：开单医生姓名
        List<Practitioner> practitioners = this.practitionerQueryService.findAllByIds(practitionerIds);
        // Pre：开单科室名称（页内 org_id 批量，禁止 N+1）
        Map<Long, String> organizationNameById = this.organizationQueryService.mapNamesByIds(organizationIds);
        // Asm：索引 + 方级含输液 + 平铺行
        return this.prescriptionQueryReadAssembler.assembleRows(
            requestRows,
            this.prescriptionQueryReadAssembler.indexMedicationById(definitions),
            this.prescriptionQueryReadAssembler.indexChargeByMedicationRequestId(chargeItems),
            this.prescriptionQueryReadAssembler.indexDispenseByMedicationRequestId(dispenses),
            this.prescriptionQueryReadAssembler.indexConditionById(conditions),
            conditionDefinitionIdByEncounterDiagnosisId,
            medTypeByEncounterDiagnosisId,
            this.prescriptionQueryReadAssembler.indexContractById(pageContracts),
            this.prescriptionQueryReadAssembler.indexEncounterContextById(encounterContexts),
            this.prescriptionQueryReadAssembler.indexPractitionerNames(practitioners),
            organizationNameById);
    }

    /**
     * 过滤产品可用的处方类别下拉：去掉急诊/儿科及历史饮片冗余码 {@code 9}。
     *
     * @param rawOptions 术语 355 全量选项；可空视为空列表
     * @return 过滤后的新列表（不修改入参）
     */
    private List<OptionDto> filterProductRxTypeOptions(List<OptionDto> rawOptions) {
        List<OptionDto> filtered = new ArrayList<>();
        if (rawOptions == null || rawOptions.isEmpty()) {
            return filtered;
        }
        for (OptionDto option : rawOptions) {
            // 空选项跳过
            if (option == null) {
                continue;
            }
            // 本院无急诊/儿科处方类别；饮片冗余码 9 不下发
            if (!PrescriptionSplitConstants.isProductSelectableRxTypeCode(option.getValue())) {
                continue;
            }
            filtered.add(option);
        }
        return filtered;
    }

    /**
     * 从医嘱绑定 ids 串 收集就诊诊断主键（去重写入 target）。
     *
     * @param idsText    {@code encounter_diagnosis_ids} 原始串
     * @param target 收集容器
     */
    private static void collectEncounterDiagnosisIdsFromIds(String idsText, Set<Long> target) {
        if (target == null || StringUtils.isEmpty(idsText)) {
            return;
        }
        String[] parts = idsText.split(",");
        for (String part : parts) {
            if (StringUtils.isEmpty(part)) {
                continue;
            }
            String trimmed = part.trim();
            if (StringUtils.isEmpty(trimmed)) {
                continue;
            }
            try {
                target.add(Long.parseLong(trimmed));
            } catch (NumberFormatException ignored) {
                // 跳过非法段，避免整页装配失败
            }
        }
    }
}
