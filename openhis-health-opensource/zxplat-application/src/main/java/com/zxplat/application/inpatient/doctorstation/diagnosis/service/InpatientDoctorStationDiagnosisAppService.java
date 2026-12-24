/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.diagnosis.service;

import com.zxplat.application.shared.validator.CurrentManagedOrganizationIdsResolver;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.application.inpatient.doctorstation.diagnosis.dto.CommonDiagnosisRowDto;
import com.zxplat.application.inpatient.doctorstation.diagnosis.dto.EncounterDiagnosisRowDto;
import com.zxplat.application.inpatient.doctorstation.diagnosis.mapper.InpatientDoctorStationDiagnosisMapper;
import com.zxplat.application.inpatient.doctorstation.diagnosis.request.DeleteEncounterDiagnosisRequest;
import com.zxplat.application.inpatient.doctorstation.diagnosis.request.GetCommonDiagnosesRequest;
import com.zxplat.application.inpatient.doctorstation.diagnosis.request.GetEncounterDiagnosisRequest;
import com.zxplat.application.inpatient.doctorstation.diagnosis.request.PageConditionDefinitionRequest;
import com.zxplat.application.inpatient.doctorstation.diagnosis.request.SaveEncounterDiagnosisChildRequest;
import com.zxplat.application.inpatient.doctorstation.diagnosis.request.SaveEncounterDiagnosisRequest;
import com.zxplat.application.inpatient.doctorstation.diagnosis.request.SwitchMainEncounterDiagnosisRequest;
import com.zxplat.application.inpatient.doctorstation.diagnosis.response.CommonDiagnosesResponse;
import com.zxplat.application.inpatient.doctorstation.diagnosis.response.ConditionDefinitionPageResponse;
import com.zxplat.application.inpatient.doctorstation.diagnosis.response.ConditionDefinitionRowResponse;
import com.zxplat.application.inpatient.doctorstation.diagnosis.response.DeleteEncounterDiagnosisResponse;
import com.zxplat.application.inpatient.doctorstation.diagnosis.response.EncounterDiagnosisResponse;
import com.zxplat.application.inpatient.doctorstation.diagnosis.response.SaveEncounterDiagnosisResponse;
import com.zxplat.application.inpatient.doctorstation.diagnosis.response.SwitchMainEncounterDiagnosisResponse;
import com.zxplat.domain.administration.encounter.command.BatchUpsertEncounterDiagnosisAssociationCommand;
import com.zxplat.domain.administration.encounter.command.RemoveEncounterDiagnosisAssociationCommand;
import com.zxplat.domain.administration.encounter.command.SwitchPrimaryEncounterDiagnosisCommand;
import com.zxplat.domain.administration.encounter.queries.model.EncounterDiagnosisQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterDomainService;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.clinical.conditiondefinition.queries.model.DoctorStationConditionDefinitionRowModel;
import com.zxplat.domain.clinical.conditiondefinition.service.ConditionDefinitionQueryService;
import com.zxplat.domain.custom.conditiontemplate.command.BindConditionTemplateCommand;
import com.zxplat.domain.custom.conditiontemplate.command.UnbindConditionTemplateCommand;
import com.zxplat.domain.custom.conditiontemplate.queries.model.ConditionTemplateQueryModel;
import com.zxplat.domain.custom.conditiontemplate.service.ConditionTemplateDomainService;
import com.zxplat.domain.custom.conditiontemplate.service.ConditionTemplateQueryService;
import com.zxplat.application.inpatient.doctorstation.encountermanage.support.InpatientDoctorStationEncounterVisibilityResolver;
import com.zxplat.application.shared.diagnosis.EncounterDiagnosisReferenceSupport;
import com.zxplat.application.shared.diagnosis.EncounterDiagnosisSnapshotAssembler;
import com.zxplat.application.shared.inpatient.AdmissionPrimaryDiagnosisRetentionGate;
import com.zxplat.application.shared.inpatient.EncounterInpatientAdmissionOrchestrator;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.share.constants.DoctorStationDiagnosisConstants;
import com.zxplat.domain.share.constants.InpatientDoctorStationConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.InpatientDoctorStationDiagnosisConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.enums.ConditionTemplateBinding;
import com.zxplat.application.outpatient.doctorstation.diagnosis.dto.MaintainableCommonDiagnosisRowDto;
import com.zxplat.application.outpatient.doctorstation.diagnosis.request.BindCommonDiagnosisRequest;
import com.zxplat.application.outpatient.doctorstation.diagnosis.request.ListMaintainableCommonDiagnosesRequest;
import com.zxplat.application.outpatient.doctorstation.diagnosis.request.UnbindCommonDiagnosisRequest;
import com.zxplat.application.outpatient.doctorstation.diagnosis.response.BindCommonDiagnosisResponse;
import com.zxplat.application.outpatient.doctorstation.diagnosis.response.ListMaintainableCommonDiagnosesResponse;
import com.zxplat.application.outpatient.doctorstation.diagnosis.response.UnbindCommonDiagnosisResponse;
import com.zxplat.application.outpatient.doctorstation.diagnosis.support.PatientHistoryCommonDiagnosisAssembler;
import com.zxplat.application.outpatient.doctorstation.diagnosis.support.PatientHistoryCommonDiagnosisRow;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.terminology.service.CodeSystemQueryService;
import com.zxplat.domain.share.enums.IptPatientDiseaseDiagType;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.zxplat.domain.infrastructure.integration.emr.EmrAdmissionDiagnosisSyncExtension;
import com.zxplat.domain.infrastructure.integration.insurance.inpatient.InpatientChargeInsuranceExtension;
import com.zxplat.domain.infrastructure.integration.insurance.inpatient.ExtensionIn.InpatientChargeAdmissionExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.inpatient.ExtensionIn.InpatientChargeAdmissionPlatformQueryExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.inpatient.ExtensionOut.InpatientChargeAdmissionPlatformQueryExtensionOut;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 住院医生站诊断录入应用编排（AS-IP-DOR-002）。
 *
 * <p>读路径：{@code getEncounterDiagnosis} 前幂等展开门诊医保西医→国临；再扫表拼装诊断行；
 * 分页检索诊断定义与常用模板。</p>
 * <p>写路径：批量保存/删除诊断，仅维护 {@code adm_encounter_diagnosis}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InpatientDoctorStationDiagnosisAppService {

    /** 医生站可见性 Gate（BR-IP-DOR-010）。 */
    private final InpatientDoctorStationEncounterVisibilityResolver inpatientDoctorStationEncounterVisibilityResolver;
    private final EncounterDiagnosisSnapshotAssembler encounterDiagnosisSnapshotAssembler;
    private final ConditionDefinitionQueryService conditionDefinitionQueryService;
    private final ConditionTemplateQueryService conditionTemplateQueryService;
    /** 个人/科室常用模板写侧（与门诊 IF-DOR-08A 同构）。 */
    private final ConditionTemplateDomainService conditionTemplateDomainService;
    private final EncounterDomainService encounterDomainService;
    private final EncounterQueryService encounterQueryService;
    /** 入院西医医保→国临展开（医生站入口幂等触发）。 */
    private final EncounterInpatientAdmissionOrchestrator encounterInpatientAdmissionOrchestrator;
    private final CurrentManagedOrganizationIdsResolver managedOrganizationIdsResolver;
    private final CurrentPractitionerResolver currentPractitionerResolver;
    /** 登录用户个人模板读路径须用 {@code zxplat_users.id}。 */
    private final CurrentOperatorResolver currentOperatorResolver;
    private final CodeSystemQueryService codeSystemQueryService;
    private final InpatientDoctorStationDiagnosisMapper inpatientDoctorStationDiagnosisMapper;
    private final PatientHistoryCommonDiagnosisAssembler patientHistoryCommonDiagnosisAssembler;
    private final EmrAdmissionDiagnosisSyncExtension emrAdmissionDiagnosisSyncExtension;
    private final InpatientChargeInsuranceExtension inpatientChargeInsuranceExtension;
    private final EncounterDiagnosisReferenceSupport encounterDiagnosisReferenceSupport;
    /** 删除后门禁：禁止删光唯一入院主诊（BR-IP-DOD-013）。 */
    private final AdmissionPrimaryDiagnosisRetentionGate admissionPrimaryDiagnosisRetentionGate;

    /**
     * 加载住院就诊当前诊断列表（实时扫表，禁止仅依赖上下文 JSON）。
     *
     * <p>首次进入时将申请/登记阶段保留的门诊医保西医诊断幂等展开为国临目录行。</p>
     *
     * @param request 就诊与患者标识
     * @return 诊断行列表与 totalCount（与列表长度一致）
     * @throws BusinessException 快照缺失、患者不一致或 JSON 解析失败时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public EncounterDiagnosisResponse getEncounterDiagnosis(GetEncounterDiagnosisRequest request) {
        // Gate：医生站可见范围（BR-IP-DOR-010）+ 患者一致性与 IMP 类别
        InpatientEncounterContextQueryModel snapshot =
            this.inpatientDoctorStationEncounterVisibilityResolver.assertVisible(
                request.getEncounterId(), request.getPatientId());
        inpatientDoctorStationDiagnosisMapper.validateInpatientEncounterClassImp(snapshot);
        // Cmd：门诊医保西医 → 国临一对多展开（幂等；无操作人时跳过写库仍可读）
        Long operatorId = currentOperatorResolver.findOperatorIdOrNull();
        // 业务分支：有操作人则先展开再读，保证本站展示国临目录名
        if (operatorId != null) {
            encounterInpatientAdmissionOrchestrator.ensureWesternInsuranceDiagnosesExpandedToClinical(
                snapshot.getPatientId(), request.getEncounterId(), operatorId);
        }
        // Pre：实时扫表拼装诊断行（展开后重新读）
        List<EncounterDiagnosisRowDto> rows = inpatientDoctorStationDiagnosisMapper.parseDiagnosisJson(
            encounterDiagnosisSnapshotAssembler.buildSnapshot(request.getEncounterId()).diagnosisJson());
        // Asm：映射诊断列表响应
        return inpatientDoctorStationDiagnosisMapper.toEncounterDiagnosisResponse(rows);
    }

    /**
     * 加载常用诊断候选（患者历史、医师常用、个人模板、科室模板四类）。
     *
     * @param request 患者标识（历史诊断）与登录上下文（模板）
     * @return 四类常用诊断树数据
     */
    public CommonDiagnosesResponse getConditionDefinitionBusinessClass(GetCommonDiagnosesRequest request) {
        // Pre：解析登录用户、机构与医务人员上下文
        Long userId = currentOperatorResolver.findOperatorIdOrNull();
        Long orgId = managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery();
        Long practitionerId = currentPractitionerResolver.findPractitionerIdOrNull();
        Map<String, String> sourceLabels = this.buildSourceLabelMap();
        List<CommonDiagnosisRowDto> history = this.buildPatientHistoryCommonRows(request.getPatientId(), sourceLabels);
        List<CommonDiagnosisRowDto> doctorRows = new ArrayList<>();
        // Branch：有医务人员 id 时加载个人模板
        if (practitionerId != null) {
            List<ConditionTemplateQueryModel> doctorTemplates = conditionTemplateQueryService.listByOwnerAndType(
                practitionerId, ConditionTemplateBinding.PERSONAL.getCode());
            doctorRows = this.mapTemplatesToCommonRows(doctorTemplates, sourceLabels);
        }
        List<CommonDiagnosisRowDto> personalRows = new ArrayList<>();
        // Branch：有登录用户 id 时加载用户个人模板
        if (userId != null) {
            List<ConditionTemplateQueryModel> personalTemplates = conditionTemplateQueryService.listByOwnerAndType(
                userId, ConditionTemplateBinding.PERSONAL.getCode());
            personalRows = this.mapTemplatesToCommonRows(personalTemplates, sourceLabels);
        }
        List<CommonDiagnosisRowDto> orgRows = new ArrayList<>();
        // Branch：有机构 id 时加载科室模板
        if (orgId != null) {
            List<ConditionTemplateQueryModel> orgTemplates = conditionTemplateQueryService.listByOwnerAndType(
                orgId, ConditionTemplateBinding.DEPARTMENT.getCode());
            orgRows = this.mapTemplatesToCommonRows(orgTemplates, sourceLabels);
        }
        // Asm：装配四类常用诊断响应
        return inpatientDoctorStationDiagnosisMapper.toCommonDiagnosesResponse(
            history, doctorRows, personalRows, orgRows,
            EnumUtil.toOptions(IptPatientDiseaseDiagType.class));
    }

    /**
     * 分页检索已发布诊断定义元数据。
     *
     * @param request 关键字、中西医筛选、可选显式目录来源与分页
     * @return 已发布定义分页行
     * @throws BusinessException 中西医筛选码或显式来源非法时抛出
     */
    public ConditionDefinitionPageResponse getConditionDefinitionMetadata(PageConditionDefinitionRequest request) {
        // Gate：中西医筛选码须为合法枚举值
        if (StringUtils.isNotEmpty(request.getDiagnosisKindCode())) {
            String code = request.getDiagnosisKindCode().trim();
            if (!DoctorStationDiagnosisConstants.DIAGNOSIS_KIND_FILTER_WESTERN.equals(code)
                && !DoctorStationDiagnosisConstants.DIAGNOSIS_KIND_FILTER_TCM.equals(code)) {
                throw new BusinessException(
                    ErrorCodeConstants.CONDITION_DEFINITION_INVALID_ARGUMENT,
                    "诊断中西医维度筛选参数非法");
            }
        }
        // Pre：显式来源（病理 tumor_morph 等）优先；否则按中西医维度收敛
        List<String> sourceIn = this.resolveConditionDefinitionSourceFilter(request);
        Page<DoctorStationConditionDefinitionRowModel> page =
            conditionDefinitionQueryService.pageActiveDoctorStationDefinitions(
                request.getKeyword(),
                sourceIn,
                request.getPageNo(),
                request.getPageSize());
        Map<String, String> sourceLabels = this.buildSourceLabelMap();
        List<ConditionDefinitionRowResponse> records = new ArrayList<>();
        for (DoctorStationConditionDefinitionRowModel model : page.getContent()) {
            ConditionDefinitionRowResponse definitionRow =
                inpatientDoctorStationDiagnosisMapper.toConditionDefinitionRowResponse(model, sourceLabels);
            records.add(definitionRow);
        }
        // Asm：映射定义分页响应
        return inpatientDoctorStationDiagnosisMapper.toConditionDefinitionPageResponse(page, records);
    }

    /**
     * 解析诊断定义分页的目录来源过滤。
     *
     * <p>{@code sourceEnum} 非空时锁定单一目录（病案首页病理→{@code tumor_morph}）；
     * 否则回落住院中西医维度默认（西医国临 / 中医疾病证候）。</p>
     *
     * @param request 分页请求
     * @return 下推 SQL 的 sourceEnum IN 列表；null 表示不按来源收敛
     * @throws BusinessException 显式来源不在白名单时抛出
     */
    private List<String> resolveConditionDefinitionSourceFilter(PageConditionDefinitionRequest request) {
        // Gate：显式来源优先
        if (request != null && StringUtils.isNotEmpty(request.getSourceEnum())) {
            String source = request.getSourceEnum().trim();
            if (!this.isAllowedExplicitCatalogSource(source)) {
                throw new BusinessException(
                    ErrorCodeConstants.CONDITION_DEFINITION_INVALID_ARGUMENT,
                    "诊断目录来源参数非法");
            }
            List<String> locked = new ArrayList<>();
            locked.add(source);
            return locked;
        }
        // Pre：无显式来源时按中西医维度
        String kindCode = null;
        if (request != null) {
            kindCode = request.getDiagnosisKindCode();
        }
        return inpatientDoctorStationDiagnosisMapper.parseDiagnosisKindSourceFilter(kindCode);
    }

    /**
     * 显式目录来源是否允许用于住院诊断定义检索。
     *
     * @param sourceEnum 术语目录来源码
     * @return true 表示在西医白名单 / 国临 / 中医疾病证候内
     */
    private boolean isAllowedExplicitCatalogSource(String sourceEnum) {
        if (DoctorStationDiagnosisConstants.CONDITION_SOURCE_CODES_WESTERN.contains(sourceEnum)) {
            return true;
        }
        if (DoctorStationDiagnosisConstants.SOURCE_CLINICAL_V2.equals(sourceEnum)) {
            return true;
        }
        return DoctorStationDiagnosisConstants.CONDITION_SOURCE_CODES_TCM.contains(sourceEnum);
    }

    /**
     * 批量保存住院诊断（仅维护 adm_encounter_diagnosis）。
     *
     * @param request 全量诊断批次（含主诊唯一、排序唯一等应用层校验）
     * @return 保存条数与 encounterDiagnosisId 列表
     * @throws BusinessException 门控失败或领域规则冲突时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public SaveEncounterDiagnosisResponse saveDoctorDiagnosis(SaveEncounterDiagnosisRequest request) {
        // Gate：批次结构、住院类别、患者一致性（诊断允许后补，不按在院状态拦截）
        inpatientDoctorStationDiagnosisMapper.validateSaveEncounterDiagnosisRequest(request);
        inpatientDoctorStationDiagnosisMapper.validateIptDiseaseTypeCodesInBatch(request);
        // Gate：入院主诊断必填（入院类型 + 主诊标记），否则医保 2403 与病案首页无入院诊断可用（BR-IP-DOD-013）
        inpatientDoctorStationDiagnosisMapper.validateAdmissionPrimaryDiagnosisInBatch(request);
        InpatientEncounterContextQueryModel snapshot =
            this.inpatientDoctorStationEncounterVisibilityResolver.assertVisible(
                request.getEncounterId(), request.getPatientId());
        inpatientDoctorStationDiagnosisMapper.validateInpatientEncounterClassImp(snapshot);
        inpatientDoctorStationDiagnosisMapper.validateInpatientEncounterWritableGate(snapshot);
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT,
            "请先选择患者");
        // Gate：将被移除或改定义的诊断若仍被引用则拒绝（DD §8.1）
        this.assertWesternBatchReferenceGate(request);
        // Pre：保存前入院主诊定义（本页无原地编辑，改诊断=删旧行+新增行；前后对比才知道入院主诊是否变了）
        Long admissionPrimaryBefore = this.resolveAdmissionPrimaryDefinitionId(request.getEncounterId());
        SaveEncounterDiagnosisResponse response;
        try {
            BatchUpsertEncounterDiagnosisAssociationCommand assocCmd =
                inpatientDoctorStationDiagnosisMapper.toBatchUpsertEncounterDiagnosisAssociationCommand(
                    request, operatorId);
            encounterDomainService.batchUpsertEncounterDiagnosisAssociation(assocCmd);
            List<Long> savedIds = this.collectWesternEncounterDiagnosisIds(request.getEncounterId());
            response = inpatientDoctorStationDiagnosisMapper.toSaveEncounterDiagnosisResponse(savedIds.size(), savedIds);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("saveDoctorDiagnosis failed encounterId={}", request.getEncounterId(), ex);
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_RULE_CONFLICT, "保存失败，请稍后重试或联系管理员");
        }
        // Cmd：入院主诊变了才向医保发 2403；出院诊断与非入院主诊不发，失败抛错并回滚本地诊断（与科室变更同策略）
        this.syncAdmissionDiagnosisToInsuranceIfChanged(request.getEncounterId(), admissionPrimaryBefore);
        syncAdmissionDiagnosisToEmrIfEnabled(request.getEncounterId(), request.getPatientId());
        return response;
    }

    /**
     * 新增诊断时追加个人/科室常用模板绑定（与门诊 IF-DOR-08A 同构）。
     *
     * @param request 定义主键与勾选标志
     * @return 绑定结果
     * @throws BusinessException 未勾选、登录上下文缺失或写库失败
     */
    public BindCommonDiagnosisResponse bindCommonDiagnosis(BindCommonDiagnosisRequest request) {
        // Gate：定义主键与至少勾选一类常用
        if (request == null || request.getConditionDefinitionId() == null) {
            throw new BusinessException(ErrorCodeConstants.CONDITION_TEMPLATE_INVALID_ARGUMENT, "诊断定义标识不能为空");
        }
        boolean saveAsPersonal = Boolean.TRUE.equals(request.getSaveAsPersonal());
        boolean saveAsDepartment = Boolean.TRUE.equals(request.getSaveAsDepartment());
        if (!saveAsPersonal && !saveAsDepartment) {
            throw new BusinessException(ErrorCodeConstants.CONDITION_TEMPLATE_INVALID_ARGUMENT, "请至少勾选存个人常用或存科室常用");
        }
        // Pre：待绑定定义集合
        List<Long> definitionIds = new ArrayList<>();
        definitionIds.add(request.getConditionDefinitionId());
        if (request.getSyndromeDefinitionId() != null
            && !request.getSyndromeDefinitionId().equals(request.getConditionDefinitionId())) {
            definitionIds.add(request.getSyndromeDefinitionId());
        }
        Long operatorId = this.currentOperatorResolver.findOperatorIdOrNull();
        if (operatorId == null) {
            throw new BusinessException(ErrorCodeConstants.CONDITION_TEMPLATE_INVALID_ARGUMENT, "请先登录后再操作");
        }
        int personalBoundCount = 0;
        int departmentBoundCount = 0;
        // Cmd：个人常用
        if (saveAsPersonal) {
            List<Long> boundIds = this.bindTemplateDefinitions(
                operatorId, ConditionTemplateBinding.PERSONAL.getCode(), definitionIds, operatorId);
            personalBoundCount = boundIds.size();
        }
        // Cmd：科室常用
        if (saveAsDepartment) {
            Long orgId = this.managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery();
            if (orgId == null) {
                throw new BusinessException(ErrorCodeConstants.CONDITION_TEMPLATE_INVALID_ARGUMENT, "当前登录科室无效，无法存科室常用");
            }
            List<Long> boundIds = this.bindTemplateDefinitions(
                orgId, ConditionTemplateBinding.DEPARTMENT.getCode(), definitionIds, operatorId);
            departmentBoundCount = boundIds.size();
        }
        // Asm：成功响应
        BindCommonDiagnosisResponse response = new BindCommonDiagnosisResponse();
        response.setSuccess(Boolean.TRUE);
        response.setPersonalBoundCount(personalBoundCount);
        response.setDepartmentBoundCount(departmentBoundCount);
        response.setMessage("常用诊断已保存");
        return response;
    }

    /**
     * 列出当前登录用户可维护的个人/科室常用诊断（与门诊同构）。
     *
     * @param request 空请求体即可
     * @return 个人列表与科室列表
     * @throws BusinessException 未登录时
     */
    public ListMaintainableCommonDiagnosesResponse listMaintainableCommonDiagnoses(
        ListMaintainableCommonDiagnosesRequest request) {
        // Gate：须已登录
        Long operatorId = this.currentOperatorResolver.findOperatorIdOrNull();
        if (operatorId == null) {
            throw new BusinessException(ErrorCodeConstants.CONDITION_TEMPLATE_INVALID_ARGUMENT, "请先登录后再操作");
        }
        // Pre：术语来源展示 + 当前登录科室
        Map<String, String> sourceLabels = this.buildSourceLabelMap();
        Long orgId = this.managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery();
        List<ConditionTemplateQueryModel> personalTemplates = this.conditionTemplateQueryService.listByOwnerAndType(
            operatorId, ConditionTemplateBinding.PERSONAL.getCode());
        List<MaintainableCommonDiagnosisRowDto> personalRows =
            this.mapTemplatesToMaintainableRows(personalTemplates, sourceLabels);
        List<MaintainableCommonDiagnosisRowDto> departmentRows = new ArrayList<>();
        if (orgId != null) {
            List<ConditionTemplateQueryModel> orgTemplates = this.conditionTemplateQueryService.listByOwnerAndType(
                orgId, ConditionTemplateBinding.DEPARTMENT.getCode());
            departmentRows = this.mapTemplatesToMaintainableRows(orgTemplates, sourceLabels);
        }
        // Asm：组装响应
        ListMaintainableCommonDiagnosesResponse response = new ListMaintainableCommonDiagnosesResponse();
        response.setPersonalList(personalRows);
        response.setDepartmentList(departmentRows);
        return response;
    }

    /**
     * 解绑个人/科室常用诊断模板行（与门诊同构；仅本用户/本科室）。
     *
     * @param request 模板行主键列表
     * @return 解绑结果
     * @throws BusinessException 未登录、主键为空、无权解绑时
     */
    public UnbindCommonDiagnosisResponse unbindCommonDiagnosis(UnbindCommonDiagnosisRequest request) {
        // Gate：主键列表非空
        if (request == null || request.getTemplateIds() == null || request.getTemplateIds().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.CONDITION_TEMPLATE_INVALID_ARGUMENT, "模板行主键不能为空");
        }
        Long operatorId = this.currentOperatorResolver.findOperatorIdOrNull();
        if (operatorId == null) {
            throw new BusinessException(ErrorCodeConstants.CONDITION_TEMPLATE_INVALID_ARGUMENT, "请先登录后再操作");
        }
        Long orgId = this.managedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery();
        // Pre：汇总当前用户可操作的模板主键
        Set<Long> allowedIds = new HashSet<>();
        List<ConditionTemplateQueryModel> ownedPersonal = this.conditionTemplateQueryService.listByOwnerAndType(
            operatorId, ConditionTemplateBinding.PERSONAL.getCode());
        for (ConditionTemplateQueryModel row : ownedPersonal) {
            if (row.getId() != null) {
                allowedIds.add(row.getId());
            }
        }
        if (orgId != null) {
            List<ConditionTemplateQueryModel> ownedDept = this.conditionTemplateQueryService.listByOwnerAndType(
                orgId, ConditionTemplateBinding.DEPARTMENT.getCode());
            for (ConditionTemplateQueryModel row : ownedDept) {
                if (row.getId() != null) {
                    allowedIds.add(row.getId());
                }
            }
        }
        List<Long> toUnbind = new ArrayList<>();
        for (Long templateId : request.getTemplateIds()) {
            if (templateId == null) {
                throw new BusinessException(ErrorCodeConstants.CONDITION_TEMPLATE_INVALID_ARGUMENT, "模板行主键不能为空");
            }
            if (!allowedIds.contains(templateId)) {
                throw new BusinessException(ErrorCodeConstants.CONDITION_TEMPLATE_INVALID_ARGUMENT, "无权解绑该常用诊断");
            }
            toUnbind.add(templateId);
        }
        // Cmd：领域批量软删
        UnbindConditionTemplateCommand command = new UnbindConditionTemplateCommand();
        command.setOperatorId(operatorId);
        List<UnbindConditionTemplateCommand.UnbindConditionTemplateItemCommand> items = new ArrayList<>();
        for (Long templateId : toUnbind) {
            UnbindConditionTemplateCommand.UnbindConditionTemplateItemCommand item =
                new UnbindConditionTemplateCommand.UnbindConditionTemplateItemCommand();
            item.setTemplateId(templateId);
            items.add(item);
        }
        command.setItems(items);
        this.conditionTemplateDomainService.unbindConditionTemplate(command);
        // Asm：成功响应
        UnbindCommonDiagnosisResponse response = new UnbindCommonDiagnosisResponse();
        response.setSuccess(Boolean.TRUE);
        response.setUnboundCount(toUnbind.size());
        response.setMessage("常用诊断已移除");
        return response;
    }

    /**
     * 按归属对象与绑定类型批量绑定诊断定义。
     *
     * @param objectId      归属对象
     * @param bindingEnum   绑定类型
     * @param definitionIds 定义主键列表
     * @param operatorId    操作人
     * @return 新插入行主键
     */
    private List<Long> bindTemplateDefinitions(
        Long objectId, String bindingEnum, List<Long> definitionIds, Long operatorId) {
        BindConditionTemplateCommand command = new BindConditionTemplateCommand();
        command.setObjectId(objectId);
        command.setBindingEnum(bindingEnum);
        command.setOperatorId(operatorId);
        List<BindConditionTemplateCommand.BindConditionTemplateItemCommand> items = new ArrayList<>();
        for (Long definitionId : definitionIds) {
            BindConditionTemplateCommand.BindConditionTemplateItemCommand item =
                new BindConditionTemplateCommand.BindConditionTemplateItemCommand();
            item.setDefinitionId(definitionId);
            items.add(item);
        }
        command.setItems(items);
        return this.conditionTemplateDomainService.bindConditionTemplate(command);
    }

    /**
     * 删除单条住院诊断（幂等：已删仍返回成功）。
     *
     * @param request 待删 encounterDiagnosisId 与就诊上下文
     * @return 删除结果与提示文案
     * @throws BusinessException 仍有医嘱引用或门控失败时抛出
     */
    @Transactional(rollbackFor = Exception.class)
    public DeleteEncounterDiagnosisResponse delEncounterDiagnosis(DeleteEncounterDiagnosisRequest request) {
        Long encounterDiagnosisId = inpatientDoctorStationDiagnosisMapper.resolveDeleteEncounterDiagnosisId(request);
        // Gate：删除请求、住院类别、患者一致性（诊断允许后补，不按在院状态拦截）
        inpatientDoctorStationDiagnosisMapper.validateDeleteEncounterDiagnosisRequest(
            encounterDiagnosisId,
            request.getEncounterId());
        InpatientEncounterContextQueryModel snapshot;
        Long gatePatientId = request.getPatientId();
        if (gatePatientId != null) {
            snapshot = this.inpatientDoctorStationEncounterVisibilityResolver.assertVisible(
                request.getEncounterId(), gatePatientId);
        } else {
            snapshot = this.inpatientDoctorStationEncounterVisibilityResolver.assertVisibleEncounter(
                request.getEncounterId(),
                InpatientDoctorStationConstants.EX_IP_DOR_103,
                "当前患者不在本科室可见范围，请刷新左侧列表");
            gatePatientId = snapshot.getPatientId();
        }
        inpatientDoctorStationDiagnosisMapper.validateInpatientEncounterPatientGate(snapshot, gatePatientId);
        inpatientDoctorStationDiagnosisMapper.validateInpatientEncounterClassImp(snapshot);
        inpatientDoctorStationDiagnosisMapper.validateInpatientEncounterWritableGate(snapshot);
        // Gate：医嘱/账单引用计数（DD §8.1）
        encounterDiagnosisReferenceSupport.assertNotReferenced(encounterDiagnosisId);
        // Gate：禁止删光唯一入院主诊（BR-IP-DOD-013 / EX-IP-DOD-111）；须先新增并切主诊再删旧行
        admissionPrimaryDiagnosisRetentionGate.assertDeleteKeepsAdmissionPrimary(
            request.getEncounterId(),
            List.of(encounterDiagnosisId));
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT,
            "请先选择患者");
        // Pre：删除前入院主诊定义（删的是旧入院主诊且已有接替行时，删后对比才发得出去）
        Long admissionPrimaryBeforeDelete = this.resolveAdmissionPrimaryDefinitionId(request.getEncounterId());
        try {
            RemoveEncounterDiagnosisAssociationCommand rmCmd = new RemoveEncounterDiagnosisAssociationCommand();
            RemoveEncounterDiagnosisAssociationCommand.RemoveEncounterDiagnosisAssociationItemCommand item =
                new RemoveEncounterDiagnosisAssociationCommand.RemoveEncounterDiagnosisAssociationItemCommand();
            item.setEncounterId(request.getEncounterId());
            item.setEncounterDiagnosisId(encounterDiagnosisId);
            item.setRemoveReason(InpatientDoctorStationDiagnosisConstants.DELETE_REASON_INPATIENT_DOCTOR_STATION);
            rmCmd.setItem(item);
            rmCmd.setOperatorId(operatorId);
            encounterDomainService.removeEncounterDiagnosisAssociation(rmCmd);
        } catch (BusinessException ex) {
            if (ErrorCodeConstants.CONDITION_NOT_FOUND.equals(ex.getErrorCode())) {
                return inpatientDoctorStationDiagnosisMapper.toDeleteEncounterDiagnosisResponse(true, "删除成功");
            }
            if (ErrorCodeConstants.ENCOUNTER_NOT_FOUND.equals(ex.getErrorCode())) {
                return inpatientDoctorStationDiagnosisMapper.toDeleteEncounterDiagnosisResponse(true, "删除成功");
            }
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("delEncounterDiagnosis failed encounterDiagnosisId={}", encounterDiagnosisId, ex);
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_RULE_CONFLICT, "删除失败，请稍后重试或联系管理员");
        }
        // Cmd：删后入院主诊变了才发 2403（门禁已保证仍有入院主诊接替）；失败抛错并回滚本次删除
        this.syncAdmissionDiagnosisToInsuranceIfChanged(request.getEncounterId(), admissionPrimaryBeforeDelete);
        syncAdmissionDiagnosisToEmrIfEnabled(request.getEncounterId(), gatePatientId);
        return inpatientDoctorStationDiagnosisMapper.toDeleteEncounterDiagnosisResponse(true, "删除成功");
    }

    /**
     * 切换住院就诊主诊断：目标行（或中医病证组）设为主诊，同就诊仅保留这一条/一组主诊。
     *
     * @param request 就诊与目标就诊诊断行
     * @return 切换结果
     * @throws BusinessException 参数/可见性/持久化失败
     */
    @Transactional(rollbackFor = Exception.class)
    public SwitchMainEncounterDiagnosisResponse switchMainEncounterDiagnosis(
        SwitchMainEncounterDiagnosisRequest request) {
        // Gate：主键必填
        if (request == null || request.getEncounterId() == null) {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "就诊标识不能为空");
        }
        if (request.getEncounterDiagnosisId() == null) {
            throw new BusinessException(ErrorCodeConstants.CONDITION_INVALID_ARGUMENT, "诊断标识不能为空");
        }
        // Pre：住院可见性与患者门控
        InpatientEncounterContextQueryModel snapshot;
        Long gatePatientId = request.getPatientId();
        if (gatePatientId != null) {
            snapshot = this.inpatientDoctorStationEncounterVisibilityResolver.assertVisible(
                request.getEncounterId(), gatePatientId);
        } else {
            snapshot = this.inpatientDoctorStationEncounterVisibilityResolver.assertVisibleEncounter(
                request.getEncounterId(),
                InpatientDoctorStationConstants.EX_IP_DOR_103,
                "当前患者不在本科室可见范围，请刷新左侧列表");
            gatePatientId = snapshot.getPatientId();
        }
        inpatientDoctorStationDiagnosisMapper.validateInpatientEncounterPatientGate(snapshot, gatePatientId);
        inpatientDoctorStationDiagnosisMapper.validateInpatientEncounterClassImp(snapshot);
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "请先登录后再操作");
        // Pre：切换前入院主诊定义（目标行是入院类型时，切换后入院主诊即变）
        Long admissionPrimaryBeforeSwitch = this.resolveAdmissionPrimaryDefinitionId(request.getEncounterId());
        // Cmd：领域切换主诊
        try {
            SwitchPrimaryEncounterDiagnosisCommand cmd = new SwitchPrimaryEncounterDiagnosisCommand();
            cmd.setEncounterId(request.getEncounterId());
            cmd.setEncounterDiagnosisId(request.getEncounterDiagnosisId());
            cmd.setOperatorId(operatorId);
            this.encounterDomainService.switchPrimaryEncounterDiagnosis(cmd);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("switchMainEncounterDiagnosis failed encounterDiagnosisId={}",
                request.getEncounterDiagnosisId(), ex);
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_RULE_CONFLICT, "切换主诊断失败，请稍后重试或联系管理员");
        }
        // Cmd：入院主诊变了才发 2403；切到出院类型行时入院主诊不变，不发；失败抛错并回滚本次切换
        this.syncAdmissionDiagnosisToInsuranceIfChanged(request.getEncounterId(), admissionPrimaryBeforeSwitch);
        syncAdmissionDiagnosisToEmrIfEnabled(request.getEncounterId(), gatePatientId);
        // Asm：成功响应
        SwitchMainEncounterDiagnosisResponse response = new SwitchMainEncounterDiagnosisResponse();
        response.setSuccess(Boolean.TRUE);
        response.setMessage("已设为主诊断");
        return response;
    }

    /**
     * 西医全量保存：汇总本批保留行与定义变更，交引用门禁校验。
     *
     * @param request 保存请求
     */
    private void assertWesternBatchReferenceGate(SaveEncounterDiagnosisRequest request) {
        Set<Long> keepIds = new HashSet<>();
        Map<Long, Long> defByDxId = new HashMap<>();
        List<SaveEncounterDiagnosisChildRequest> children = request.getDiagnosisChildList();
        if (children != null) {
            for (SaveEncounterDiagnosisChildRequest child : children) {
                if (child == null) {
                    continue;
                }
                Long dxId = child.getEncounterDiagnosisId();
                if (dxId == null) {
                    continue;
                }
                keepIds.add(dxId);
                if (child.getConditionDefinitionId() != null) {
                    defByDxId.put(dxId, child.getConditionDefinitionId());
                }
            }
        }
        encounterDiagnosisReferenceSupport.assertWesternBatchSaveAllowed(
            request.getEncounterId(), keepIds, defByDxId);
    }

    /**
     * 保存后收集本次就诊西医诊断行主键。
     *
     * @param encounterId 就诊主键
     * @return 就诊诊断行 id 列表
     */
    private List<Long> collectWesternEncounterDiagnosisIds(Long encounterId) {
        List<EncounterDiagnosisQueryModel> rows = encounterQueryService.listEncounterDiagnoses(encounterId);
        rows.sort(Comparator
            .comparing(EncounterDiagnosisQueryModel::getRank, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(EncounterDiagnosisQueryModel::getDiagnosisId, Comparator.nullsLast(Comparator.naturalOrder())));
        List<Long> ids = new ArrayList<>();
        for (EncounterDiagnosisQueryModel row : rows) {
            if (Boolean.TRUE.equals(row.getTcmFlag())) {
                continue;
            }
            if (row.getDiagnosisId() != null) {
                ids.add(row.getDiagnosisId());
            }
        }
        return ids;
    }

    /**
     * 扩展启用时同步入院诊断至 EMR；失败仅 warn 不阻断主流程。
     *
     * @param encounterId 就诊 id
     * @param patientId   患者 id
     */
    private void syncAdmissionDiagnosisToEmrIfEnabled(Long encounterId, Long patientId) {
        if (!emrAdmissionDiagnosisSyncExtension.isEnabled()) {
            return;
        }
        try {
            emrAdmissionDiagnosisSyncExtension.syncAfterInpatientDiagnosisChanged(encounterId, patientId);
        } catch (RuntimeException ex) {
            log.warn("EMR admission diagnosis structured sync failed encounterId={}", encounterId, ex);
        }
    }

    /**
     * 解析当前入院主诊的诊断定义主键（入院类型 {@code 31}/{@code 3} 且带主诊标记的行）。
     *
     * <p>必须带主诊标记：2403 报文主诊来自「全就诊主诊标记行」，只有「标记行本身就是入院类型」时，
     * 报文内容才等于入院主诊；标记行是出院类型/空类型、或「删了重下」中间态暂无标记行时一律返回 null，
     * 调用方据此不发 2403，避免把出院诊断或回落行当入院诊断写进平台。</p>
     *
     * @param encounterId 就诊主键
     * @return 入院主诊定义主键；无符合条件的行或定义为空时返回 null
     */
    private Long resolveAdmissionPrimaryDefinitionId(Long encounterId) {
        // Pre：读本就诊全部有效诊断行（含西医与中医入院行，不按西医子集过滤）
        List<EncounterDiagnosisQueryModel> rows = encounterQueryService.listEncounterDiagnoses(encounterId);
        // Gate：无诊断行则无入院主诊，调用方据此跳过 2403
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        List<EncounterDiagnosisQueryModel> admissionPrimaryRows = new ArrayList<>();
        for (EncounterDiagnosisQueryModel row : rows) {
            // Branch：只收「入院类型 + 主诊标记」行；空类型与出院类型行即使带标记也不算入院主诊
            if (Boolean.TRUE.equals(row.getPrimaryFlag()) && this.isAdmissionDiagType(row.getDiagTypeCode())) {
                admissionPrimaryRows.add(row);
            }
        }
        // Gate：没有入院主诊行（未分型、主诊落在出院行、或删后待新增）则不参与同步
        if (admissionPrimaryRows.isEmpty()) {
            return null;
        }
        // Pre：中医病证组可能两行同标记，按 rank 升序（空排后）、主键兜底，保证前后两次取值稳定
        admissionPrimaryRows.sort(Comparator
            .comparing(EncounterDiagnosisQueryModel::getRank, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(EncounterDiagnosisQueryModel::getDiagnosisId, Comparator.nullsLast(Comparator.naturalOrder())));
        // Asm：取排序首条的诊断定义
        return admissionPrimaryRows.get(0).getConditionDefinitionId();
    }

    /**
     * 判断诊断类型码是否为入院侧类型（入院诊断 {@code 31} / 入院初步诊断 {@code 3}）。
     *
     * @param diagTypeCode 诊断类型码（可为空）
     * @return 入院侧类型为 true
     */
    private boolean isAdmissionDiagType(String diagTypeCode) {
        // Pre：空码无法归桶，与首页 matchesScope「入院范围无类型码不匹配」一致
        if (StringUtils.isBlank(diagTypeCode)) {
            return false;
        }
        IptPatientDiseaseDiagType type = EnumUtil.fromCode(IptPatientDiseaseDiagType.class, diagTypeCode.trim());
        // Branch：仅入院与入院初步进桶
        if (type == null) {
            return false;
        }
        return type == IptPatientDiseaseDiagType.ADMISSION
            || type == IptPatientDiseaseDiagType.ADMISSION_PRELIMINARY;
    }

    /**
     * 入院主诊变了才向医保发 2403（A 方案即时同步，不走结算兜底）。
     *
     * <p>仅当本次保存/切换/删除前后入院主诊定义不同、且删后仍有入院主诊时才发；未做过 2401 的就诊跳过，
     * 2401 办理时会按最新诊断组装。2403 失败抛错，由调用方事务回滚本地诊断（与科室变更失败回滚同策略）。</p>
     *
     * @param encounterId 就诊主键
     * @param beforeDefinitionId 保存前入院主诊定义主键（可为 null）
     * @throws BusinessException 已平台入院但 2403 所需资料缺失或平台调用失败时抛出
     */
    private void syncAdmissionDiagnosisToInsuranceIfChanged(Long encounterId, Long beforeDefinitionId) {
        // Pre：删后入院主诊（删了还没新增行的中间态为 null，此时不发，等新增行那次保存再发）
        Long afterDefinitionId = this.resolveAdmissionPrimaryDefinitionId(encounterId);
        // Gate：删后无入院主诊则无可同步内容
        if (afterDefinitionId == null) {
            return;
        }
        // Gate：入院主诊没变（只动了出院诊断或次诊）则不发 2403
        if (beforeDefinitionId != null && beforeDefinitionId.equals(afterDefinitionId)) {
            return;
        }
        // Gate：医保扩展未启用则只落本地，与 EMR 同步同策略
        if (!inpatientChargeInsuranceExtension.isEnabled()) {
            return;
        }
        // Pre：查平台入院快照（是否已 2401、人员编号、参保地、合同）
        List<InpatientChargeAdmissionPlatformQueryExtensionOut> snapshots =
            inpatientChargeInsuranceExtension.findAdmissionPlatformSnapshots(
                new InpatientChargeAdmissionPlatformQueryExtensionIn().setEncounterIds(List.of(encounterId)));
        InpatientChargeAdmissionPlatformQueryExtensionOut snapshot = null;
        // Branch：命中已平台入院的那条快照
        if (snapshots != null) {
            for (InpatientChargeAdmissionPlatformQueryExtensionOut row : snapshots) {
                if (row != null && Boolean.TRUE.equals(row.getPlatformAdmitted())) {
                    snapshot = row;
                    break;
                }
            }
        }
        // Gate：未做过 2401 则平台无入院记录可变更，2401 办理时自然带上最新诊断
        if (snapshot == null) {
            return;
        }
        // Gate：缺合同或人员编号时 2403 发不出去，抛错回滚本地诊断，避免院内已改、平台仍是旧值
        if (snapshot.getContractId() == null || StringUtils.isBlank(snapshot.getPsnNo())) {
            throw new BusinessException(
                ErrorCodeConstants.ENCOUNTER_RULE_CONFLICT,
                "医保入院信息变更缺少合同或人员编号，诊断未保存，请稍后重试或联系管理员");
        }
        // Cmd：组装 2403 命令（人员编号取入院映射、身份证当就诊凭证、不重新读卡，报文按当前科室与主诊组装）
        InpatientChargeAdmissionExtensionIn command = new InpatientChargeAdmissionExtensionIn();
        command.setEncounterId(encounterId);
        command.setContractId(snapshot.getContractId());
        command.setInsuredPersonNo(snapshot.getPsnNo());
        command.setInsuplcAdmdvs(snapshot.getInsuplcAdmdvs());
        command.setIdCardAsMdtrtCert(Boolean.TRUE);
        try {
            inpatientChargeInsuranceExtension.changeInpatientInfo(command);
        } catch (RuntimeException ex) {
            // Asm：平台/组包失败抛错并带上原因原话（缺医保编码、缺身份证等），由调用方事务回滚本地诊断
            log.warn("syncAdmissionDiagnosisToInsurance 2403 failed encounterId={}", encounterId, ex);
            throw new BusinessException(
                ErrorCodeConstants.ENCOUNTER_RULE_CONFLICT,
                "医保入院信息变更失败，诊断未保存：" + ex.getMessage(),
                ex);
        }
    }

    /**
     * 构建诊断目录来源码 → 展示文案映射（术语系统 CONDITION_DEFINITION_SOURCE）。
     *
     * @return 来源 code 到中文标签；术语缺失时返回空 Map
     */
    private Map<String, String> buildSourceLabelMap() {
        Map<String, String> map = new HashMap<>();
        List<OptionDto> options = codeSystemQueryService.getOptionListByCodeSystemName(
            TerminologyCodeSystemNameConstants.CONDITION_DEFINITION_SOURCE);
        if (options == null) {
            return map;
        }
        for (OptionDto option : options) {
            if (option.getValue() != null) {
                map.put(option.getValue(), option.getLabel());
            }
        }
        return map;
    }

    /**
     * 将模板绑定列表解析为可维护常用诊断行（带回 templateId）。
     *
     * @param templates    模板只读行
     * @param sourceLabels 来源展示映射
     * @return 可维护行列表
     */
    private List<MaintainableCommonDiagnosisRowDto> mapTemplatesToMaintainableRows(
        List<ConditionTemplateQueryModel> templates,
        Map<String, String> sourceLabels) {
        List<MaintainableCommonDiagnosisRowDto> rows = new ArrayList<>();
        if (templates == null || templates.isEmpty()) {
            return rows;
        }
        List<Long> ids = new ArrayList<>();
        for (ConditionTemplateQueryModel template : templates) {
            if (template.getDefinitionId() != null) {
                ids.add(template.getDefinitionId());
            }
        }
        List<DoctorStationConditionDefinitionRowModel> defs =
            this.conditionDefinitionQueryService.listActiveDoctorStationRowsByIds(ids);
        Map<Long, DoctorStationConditionDefinitionRowModel> byId = new HashMap<>();
        for (DoctorStationConditionDefinitionRowModel def : defs) {
            byId.put(def.getId(), def);
        }
        for (ConditionTemplateQueryModel template : templates) {
            DoctorStationConditionDefinitionRowModel def = byId.get(template.getDefinitionId());
            MaintainableCommonDiagnosisRowDto row = new MaintainableCommonDiagnosisRowDto();
            row.setTemplateId(template.getId());
            row.setConditionDefinitionId(template.getDefinitionId());
            row.setSortWeight(template.getSortWeight());
            if (def != null) {
                CommonDiagnosisRowDto common =
                    this.inpatientDoctorStationDiagnosisMapper.toCommonDiagnosisRowDto(def, sourceLabels);
                row.setConditionCode(common.getConditionCode());
                row.setConditionDefinitionName(common.getConditionDefinitionName());
                row.setDiagnosisKind(common.getDiagnosisKind());
                row.setDiagnosisKindText(common.getDiagnosisKindText());
                row.setYbNo(common.getYbNo());
            } else {
                row.setConditionDefinitionName("（目录已停用或不存在）");
            }
            rows.add(row);
        }
        return rows;
    }

    /**
     * 将模板行解析为常用诊断候选（批量装载定义元数据后去重装配）。
     *
     * @param templates    模板只读行
     * @param sourceLabels 目录来源展示映射
     * @return 常用诊断候选行；模板为空时返回空列表
     */
    private List<CommonDiagnosisRowDto> mapTemplatesToCommonRows(
        List<ConditionTemplateQueryModel> templates,
        Map<String, String> sourceLabels) {
        List<CommonDiagnosisRowDto> rows = new ArrayList<>();
        if (templates == null || templates.isEmpty()) {
            return rows;
        }
        List<Long> ids = new ArrayList<>();
        for (ConditionTemplateQueryModel template : templates) {
            if (template.getDefinitionId() != null) {
                ids.add(template.getDefinitionId());
            }
        }
        List<DoctorStationConditionDefinitionRowModel> defs =
            conditionDefinitionQueryService.listActiveDoctorStationRowsByIds(ids);
        Map<Long, DoctorStationConditionDefinitionRowModel> byId = new HashMap<>();
        for (DoctorStationConditionDefinitionRowModel def : defs) {
            byId.put(def.getId(), def);
        }
        for (ConditionTemplateQueryModel template : templates) {
            DoctorStationConditionDefinitionRowModel def = byId.get(template.getDefinitionId());
            if (def == null) {
                continue;
            }
            CommonDiagnosisRowDto row =
                inpatientDoctorStationDiagnosisMapper.toCommonDiagnosisRowDto(def, sourceLabels);
            // 个人/科室常用：回填模板主键，供快捷树就地解绑
            row.setTemplateId(template.getId());
            rows.add(row);
        }
        return rows;
    }

    /**
     * 患者历史诊断事实去重后，按定义 id 顺序装配常用诊断候选。
     *
     * @param patientId    患者主键
     * @param sourceLabels 目录来源展示映射
     * @return 去重后的历史诊断候选；无历史时返回空列表
     */
    private List<CommonDiagnosisRowDto> buildPatientHistoryCommonRows(Long patientId, Map<String, String> sourceLabels) {
        List<CommonDiagnosisRowDto> rows = new ArrayList<>();
        List<PatientHistoryCommonDiagnosisRow> historyRows =
            patientHistoryCommonDiagnosisAssembler.assemble(patientId);
        for (PatientHistoryCommonDiagnosisRow historyRow : historyRows) {
            CommonDiagnosisRowDto row = inpatientDoctorStationDiagnosisMapper.toCommonDiagnosisRowDto(historyRow, sourceLabels);
            if (row != null) {
                rows.add(row);
            }
        }
        return rows;
    }
}
