/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.outpatientlog.service;

import com.zxplat.application.outpatient.doctorstation.diagnosis.dto.EncounterDiagnosisRowDto;
import com.zxplat.application.outpatient.doctorstation.diagnosis.request.GetEncounterDiagnosisRequest;
import com.zxplat.application.outpatient.doctorstation.diagnosis.request.SaveEncounterDiagnosisChildRequest;
import com.zxplat.application.outpatient.doctorstation.diagnosis.request.SaveEncounterDiagnosisRequest;
import com.zxplat.application.outpatient.doctorstation.diagnosis.response.EncounterDiagnosisResponse;
import com.zxplat.application.outpatient.doctorstation.diagnosis.service.DoctorStationDiagnosisAppService;
import com.zxplat.application.outpatient.doctorstation.outpatientlog.dto.OutpatientLogDetailDto;
import com.zxplat.application.outpatient.doctorstation.outpatientlog.mapper.DoctorStationOutpatientLogMapper;
import com.zxplat.application.outpatient.doctorstation.outpatientlog.request.GetOutpatientLogRequest;
import com.zxplat.application.outpatient.doctorstation.outpatientlog.request.SaveOutpatientLogRequest;
import com.zxplat.application.outpatient.doctorstation.outpatientlog.response.GetOutpatientLogResponse;
import com.zxplat.application.outpatient.doctorstation.outpatientlog.response.SaveOutpatientLogResponse;
import com.zxplat.application.shared.financial.EncounterInsutypeDisplayAssembler;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.domain.administration.encounter.command.EnsureOutpatientFirstEnumCommand;
import com.zxplat.domain.administration.encounter.command.SaveOutpatientLogCommand;
import com.zxplat.domain.administration.encounter.queries.HistoricalFollowUpEligibilityQuery;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientLogQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterDomainService;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.patient.command.ModifyPatientProfileCommand;
import com.zxplat.domain.administration.patient.queries.model.PatientCoreQueryModel;
import com.zxplat.domain.administration.patient.queries.model.PatientDetailQueryModel;
import com.zxplat.domain.administration.patient.service.PatientDomainService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.clinical.conditiondefinition.queries.model.ConditionDefinitionDetailQueryModel;
import com.zxplat.domain.clinical.conditiondefinition.service.ConditionDefinitionQueryService;
import com.zxplat.domain.infrastructure.integration.insurance.benefit.InsuranceRegisterBenefitQueryExtension;
import com.zxplat.domain.infrastructure.integration.insurance.platformdict.InsurancePlatformDictDisplayExtension;
import com.zxplat.domain.share.constants.DoctorStationDiagnosisConstants;
import com.zxplat.domain.share.constants.DoctorStationOutpatientLogConstants;
import com.zxplat.domain.share.constants.EncounterConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.OutpatientLogReportConstants;
import com.zxplat.domain.share.enums.OccupationType;
import com.zxplat.domain.share.utils.AdministrativeGenderDisplayUtil;
import com.zxplat.domain.share.utils.AgeCalculatorUtil;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.share.utils.GatewayIdParseUtil;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 门诊医生站「日志」页签编排：加载（空初复诊一次性判定落库）与保存（患者回写 + 就诊扩展 + 初步诊断对齐）。
 *
 * <p>对应 AS-OP-DOR-012 / AS-SDD：IF-DOR-40～41。险种人群分类只读；诊断写复用
 * {@link DoctorStationDiagnosisAppService#saveDoctorDiagnosis}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DoctorStationOutpatientLogAppService {

    private final EncounterQueryService encounterQueryService;
    private final EncounterDomainService encounterDomainService;
    private final PatientQueryService patientQueryService;
    private final PatientDomainService patientDomainService;
    private final PractitionerQueryService practitionerQueryService;
    private final OrganizationQueryService organizationQueryService;
    private final ConditionDefinitionQueryService conditionDefinitionQueryService;
    private final EncounterInsutypeDisplayAssembler encounterInsutypeDisplayAssembler;
    private final InsuranceRegisterBenefitQueryExtension insuranceRegisterBenefitQueryExtension;
    private final InsurancePlatformDictDisplayExtension platformDictDisplayExtension;
    private final DoctorStationDiagnosisAppService doctorStationDiagnosisAppService;
    private final DoctorStationOutpatientLogMapper doctorStationOutpatientLogMapper;
    private final CurrentPractitionerResolver currentPractitionerResolver;
    private final PlatformTransactionManager platformTransactionManager;

    /**
     * IF-DOR-40：加载本就诊门诊日志；空初复诊时按复诊资格判定并写一次。
     *
     * <p>对外方法名用 {@code load*}（避免 {@code get*} 被只读事务切面包裹）。空初复诊写仍走
     * {@code REQUIRES_NEW}，即使误走只读外层事务也能落库。</p>
     *
     * @param request 就诊与患者主键（字符串雪花 ID）
     * @return 含产品全集详情的响应
     * @throws BusinessException 未选就诊/患者、串患者或加载失败
     */
    public GetOutpatientLogResponse loadOutpatientLog(GetOutpatientLogRequest request) {
        // Gate：须已选定就诊与患者，否则无法进入日志页签上下文
        if (request == null) {
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_101,
                DoctorStationOutpatientLogConstants.MSG_SELECT_PATIENT);
        }
        long encounterId = GatewayIdParseUtil.parseRequiredLong(
            request.getEncounterId(), DoctorStationOutpatientLogConstants.MSG_SELECT_PATIENT);
        long patientId = GatewayIdParseUtil.parseRequiredLong(
            request.getPatientId(), DoctorStationOutpatientLogConstants.MSG_SELECT_PATIENT);
        try {
            // Pre：加载就诊日志读模型并校验患者归属
            OutpatientLogQueryModel logModel = this.requireOutpatientLogModel(encounterId, patientId);
            // Pre：空初复诊 → 同科室 72h 复诊资格判定后一次性写库（BR-DOR-LOG-006）
            logModel = this.ensureFirstEnumIfBlank(logModel, encounterId, patientId);
            // Asm：装配患者/险种/医生/主诊名等展示字段
            OutpatientLogDetailDto detail = this.assembleDetail(logModel);
            GetOutpatientLogResponse response = new GetOutpatientLogResponse();
            response.setDetail(detail);
            return response;
        } catch (BusinessException ex) {
            // 业务异常原样上抛（含 Gate 串患者）
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("loadOutpatientLog failed encounterId={}", encounterId, ex);
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_102,
                DoctorStationOutpatientLogConstants.MSG_LOAD_FAILED);
        }
    }

    /**
     * 兼容旧前端路径：委托 {@link #loadOutpatientLog}（切面仍可能只读，写库靠 REQUIRES_NEW）。
     *
     * @param request 同 {@link #loadOutpatientLog}
     * @return 同 {@link #loadOutpatientLog}
     */
    public GetOutpatientLogResponse getOutpatientLog(GetOutpatientLogRequest request) {
        return this.loadOutpatientLog(request);
    }

    /**
     * IF-DOR-41：保存门诊日志（可见必填 → 患者回写 → 就诊扩展 → 初步诊断对齐 → 刷新详情）。
     *
     * @param request 日志可写字段与 requiredFieldKeys
     * @return 写后刷新的详情
     * @throws BusinessException 必填缺失、主档校验失败或保存失败
     */
    public SaveOutpatientLogResponse saveOutpatientLog(SaveOutpatientLogRequest request) {
        // Gate：须已选定就诊与患者
        if (request == null) {
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_101,
                DoctorStationOutpatientLogConstants.MSG_SELECT_PATIENT);
        }
        long encounterId = GatewayIdParseUtil.parseRequiredLong(
            request.getEncounterId(), DoctorStationOutpatientLogConstants.MSG_SELECT_PATIENT);
        long patientId = GatewayIdParseUtil.parseRequiredLong(
            request.getPatientId(), DoctorStationOutpatientLogConstants.MSG_SELECT_PATIENT);
        // Gate：院点可见必填键对应字段非空；初复诊仅允许 1/0
        this.assertRequiredFields(request);
        this.assertFirstEnumAllowed(request.getFirstEnum());
        try {
            // Pre：串患者/存在性校验
            OutpatientLogQueryModel logModel = this.requireOutpatientLogModel(encounterId, patientId);
            // BR-DOR-012：门诊日志不产生收费项，过期不经收费开立 Gate
            // Cmd：患者人口学有变更才回写主档（BR-DOR-LOG-003）
            this.modifyPatientProfileIfChanged(patientId, request);
            // Cmd：就诊扩展（发病日期/治疗/健康指导/医生显式初复诊）
            this.saveEncounterOutpatientLog(encounterId, request);
            // Cmd：初步诊断对齐诊断页（复用 IF-DOR-08；无文案且无定义则跳过）
            this.alignPreliminaryDiagnosis(encounterId, patientId, request);
            // Pre + Asm：写后重读并装配响应
            OutpatientLogQueryModel refreshed = this.requireOutpatientLogModel(encounterId, patientId);
            OutpatientLogDetailDto detail = this.assembleDetail(refreshed);
            return this.doctorStationOutpatientLogMapper.toSaveResponse(detail);
        } catch (BusinessException ex) {
            // 主档唯一性等业务失败映射为日志侧提示码
            if (this.isPatientProfileBizFailure(ex)) {
                throw new BusinessException(
                    DoctorStationOutpatientLogConstants.EX_DOR_LOG_104,
                    DoctorStationOutpatientLogConstants.MSG_PATIENT_PROFILE_FAILED);
            }
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("saveOutpatientLog failed encounterId={}", encounterId, ex);
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_105,
                DoctorStationOutpatientLogConstants.MSG_SAVE_FAILED);
        }
    }

    /**
     * 加载门诊日志读模型并断言患者归属一致。
     *
     * @param encounterId 就诊主键
     * @param patientId   请求患者主键
     * @return 非空读模型
     */
    private OutpatientLogQueryModel requireOutpatientLogModel(long encounterId, long patientId) {
        OutpatientLogQueryModel logModel = this.encounterQueryService.getOutpatientLogByEncounterId(encounterId);
        // 串患者：拒绝跨就诊卡片误读/误写
        if (logModel.getPatientId() == null || !logModel.getPatientId().equals(patientId)) {
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_101,
                DoctorStationOutpatientLogConstants.MSG_SELECT_PATIENT);
        }
        return logModel;
    }

    /**
     * 空初复诊时按复诊资格判定并 {@code ensureOutpatientFirstEnum}；已有值直接返回原模型。
     *
     * @param logModel    当前读模型
     * @param encounterId 就诊主键
     * @param patientId   患者主键
     * @return 写后重读或原模型
     */
    private OutpatientLogQueryModel ensureFirstEnumIfBlank(
        OutpatientLogQueryModel logModel,
        long encounterId,
        long patientId
    ) {
        String currentFirst = trimToNull(logModel.getFirstEnum());
        // 已有初复诊：禁止自动重判覆盖（BR-DOR-LOG-006）
        if (currentFirst != null) {
            return logModel;
        }
        // Pre：同科室窗内是否存在已接诊前次 → 复诊 0，否则初诊 1
        String resolvedFirstEnum = EncounterConstants.FIRST_ENUM_FIRST_VISIT;
        if (logModel.getOrganizationId() != null) {
            HistoricalFollowUpEligibilityQuery eligibilityQuery = new HistoricalFollowUpEligibilityQuery();
            eligibilityQuery.setPatientId(patientId);
            eligibilityQuery.setOrganizationId(logModel.getOrganizationId());
            LocalDateTime asOf = logModel.getReceptionTime();
            // 未接诊时用当前时刻作参照窗
            if (asOf == null) {
                asOf = LocalDateTime.now();
            }
            eligibilityQuery.setAsOf(asOf);
            boolean qualified =
                this.encounterQueryService.existsQualifyingHistoricalFollowUpPriorVisit(eligibilityQuery);
            // 有资格：记为复诊
            if (qualified) {
                resolvedFirstEnum = EncounterConstants.FIRST_ENUM_FOLLOW_UP;
            }
        }
        // Cmd：空初复诊一次性落库（REQUIRES_NEW：避开 get* 只读外层事务）
        EnsureOutpatientFirstEnumCommand ensureCmd = new EnsureOutpatientFirstEnumCommand();
        ensureCmd.setEncounterId(encounterId);
        ensureCmd.setFirstEnum(resolvedFirstEnum);
        Long operatorId = this.currentPractitionerResolver.findOperatorIdOrNull();
        ensureCmd.setOperatorId(operatorId);
        TransactionTemplate writeTx = new TransactionTemplate(this.platformTransactionManager);
        writeTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        writeTx.setReadOnly(false);
        writeTx.executeWithoutResult(status -> this.encounterDomainService.ensureOutpatientFirstEnum(ensureCmd));
        // Pre：重读；外层只读会话可能仍缓存写前实体，故显式叠回刚落库的初复诊码
        OutpatientLogQueryModel refreshed = this.requireOutpatientLogModel(encounterId, patientId);
        refreshed.setFirstEnum(resolvedFirstEnum);
        return refreshed;
    }

    /**
     * 装配日志详情：患者档案、险种人群分类、医生/科室名、主诊名。
     *
     * @param logModel 就诊日志读模型
     * @return 详情 DTO
     */
    private OutpatientLogDetailDto assembleDetail(OutpatientLogQueryModel logModel) {
        PatientCoreQueryModel patient = null;
        String ageText = null;
        String genderEnumText = null;
        String prfsEnumText = null;
        // Pre：患者人口学
        if (logModel.getPatientId() != null) {
            PatientDetailQueryModel detail = this.patientQueryService.loadPatientDetail(logModel.getPatientId());
            // 档案存在则派生性别/职业/年龄文案
            if (detail != null && detail.getPatient() != null) {
                patient = detail.getPatient();
                genderEnumText = AdministrativeGenderDisplayUtil.toDisplayText(patient.getGenderEnum());
                prfsEnumText = this.resolvePrfsEnumText(patient.getPrfsEnum());
                ageText = this.resolveAgeText(patient.getBirthDate());
            }
        }
        // Pre：险种码 + 人群分类文案（无医保账户则空）
        String insutype = null;
        String populationCategoryText = null;
        if (logModel.getEncounterId() != null) {
            Map<Long, String> insutypeByEncounter =
                this.encounterInsutypeDisplayAssembler.mapInsutypeByEncounterIds(
                    Collections.singletonList(logModel.getEncounterId()));
            insutype = insutypeByEncounter.get(logModel.getEncounterId());
            populationCategoryText = this.resolveInsutypeLabel(insutype);
        }
        // Pre：接诊医生姓名
        String doctorName = null;
        if (logModel.getAdmitterPractitionerId() != null) {
            Map<Long, String> names = this.practitionerQueryService.mapNamesByIds(
                Collections.singletonList(logModel.getAdmitterPractitionerId()));
            doctorName = names.get(logModel.getAdmitterPractitionerId());
        }
        // Pre：科室名
        String organizationName = null;
        if (logModel.getOrganizationId() != null) {
            Map<Long, String> orgNames = this.organizationQueryService.mapNamesByIds(
                Collections.singletonList(logModel.getOrganizationId()));
            organizationName = orgNames.get(logModel.getOrganizationId());
        }
        // Pre：初步诊断=本诊全部已开立诊断名，主诊优先、按序换行
        String preliminaryDiagnosis = this.resolvePreliminaryDiagnosisName(logModel);
        // Asm：Mapper 装配主档现住址等字段
        OutpatientLogDetailDto detail = this.doctorStationOutpatientLogMapper.toDetailDto(
            logModel,
            patient,
            populationCategoryText,
            insutype,
            doctorName,
            organizationName,
            ageText,
            genderEnumText,
            prfsEnumText,
            preliminaryDiagnosis
        );
        // Asm：主档现住址为空时，医保读卡/预结算参保地中文名回显进 address
        this.applyInsuplcAddressFallback(detail, logModel.getEncounterId());
        return detail;
    }

    /**
     * 主档现住址为空时，用就诊读卡/预结算参保地展示名回填 {@code address}（仅展示回落，本方法不写主档）。
     *
     * <p>主档已有住址不覆盖；无参保地区划（自费或未读卡）保持空。</p>
     *
     * @param detail      已装配详情；可空
     * @param encounterId 就诊主键；可空
     */
    private void applyInsuplcAddressFallback(OutpatientLogDetailDto detail, Long encounterId) {
        // 无详情或无就诊：无法回落
        if (detail == null || encounterId == null) {
            return;
        }
        // 主档已有现住址：保留，禁止参保地覆盖
        if (trimToNull(detail.getAddress()) != null) {
            return;
        }
        Map<Long, String> admdvsByEncounter =
            this.insuranceRegisterBenefitQueryExtension.mapInsuplcAdmdvsByEncounterIds(
                Collections.singletonList(encounterId));
        String admdvs = trimToNull(admdvsByEncounter.get(encounterId));
        // 无参保地区划：非医保或未读卡，现住址保持空
        if (admdvs == null) {
            return;
        }
        String label = this.resolveInsuplcAdmdvsLabel(admdvs);
        // 字典未命中中文名：现住址保持空，禁止把区划码当住址回显
        if (label == null) {
            return;
        }
        detail.setAddress(label);
    }

    /**
     * 参保地医保区划码 → 1901 平台字典展示名。
     *
     * @param admdvsCode 参保地区划码
     * @return 中文展示名；字典未启用或未命中返回 null
     */
    private String resolveInsuplcAdmdvsLabel(String admdvsCode) {
        String code = trimToNull(admdvsCode);
        // 空码无法查字典
        if (code == null) {
            return null;
        }
        // 字典扩展未启用：不解析 label，由调用方回落码
        if (!this.platformDictDisplayExtension.isEnabled()) {
            return null;
        }
        Map<String, String> labels =
            this.platformDictDisplayExtension.lookupInsuplcAdmdvsLabels(Collections.singletonList(code));
        return trimToNull(labels.get(code));
    }

    /**
     * 解析初步诊断展示文案：本诊全部已开立诊断，每行一个（主诊优先、同序按排序号）。
     *
     * <p>名称口径与诊断录入一致：目录名优先，描述回落。加载失败时回落仅主诊名，不阻断日志。</p>
     *
     * @param logModel 日志读模型
     * @return 换行拼接的诊断名；无诊断则 null
     */
    private String resolvePreliminaryDiagnosisName(OutpatientLogQueryModel logModel) {
        // Gate：无就诊/患者无法拉诊断批次
        if (logModel.getEncounterId() == null || logModel.getPatientId() == null) {
            return this.resolvePrimaryDiagnosisNameFallback(logModel);
        }
        try {
            GetEncounterDiagnosisRequest getReq = new GetEncounterDiagnosisRequest();
            getReq.setEncounterId(logModel.getEncounterId());
            getReq.setPatientId(logModel.getPatientId());
            EncounterDiagnosisResponse existingResp =
                this.doctorStationDiagnosisAppService.getEncounterDiagnosis(getReq);
            // 无响应：回落主诊
            if (existingResp == null) {
                return this.resolvePrimaryDiagnosisNameFallback(logModel);
            }
            List<EncounterDiagnosisRowDto> rows = existingResp.getDiagnosisList();
            if (rows == null || rows.isEmpty()) {
                return null;
            }
            List<EncounterDiagnosisRowDto> ordered = new ArrayList<>(rows);
            // Asm：主诊置顶，其余按排序号升序（空排序号靠后）
            ordered.sort(this::compareDiagnosisRowForLogDisplay);
            List<String> names = new ArrayList<>();
            for (EncounterDiagnosisRowDto row : ordered) {
                // 跳过空行
                if (row == null) {
                    continue;
                }
                String name = trimToNull(row.getConditionDefinitionName());
                if (name == null) {
                    name = trimToNull(row.getDiagnosisDesc());
                }
                // 无名行不展示
                if (name == null) {
                    continue;
                }
                names.add(name);
            }
            if (names.isEmpty()) {
                return null;
            }
            return String.join("\n", names);
        } catch (RuntimeException ex) {
            // 诊断列表失败：回落主诊单名，保证日志页可进
            log.debug("resolve all diagnoses failed encounterId={}", logModel.getEncounterId(), ex);
            return this.resolvePrimaryDiagnosisNameFallback(logModel);
        }
    }

    /**
     * 日志初步诊断行排序：主诊优先，其次排序号升序（空排序号靠后）。
     *
     * @param left  左行
     * @param right 右行
     * @return 比较结果
     */
    private int compareDiagnosisRowForLogDisplay(
        EncounterDiagnosisRowDto left,
        EncounterDiagnosisRowDto right
    ) {
        int leftPrimary = 1;
        if (left != null
            && left.getMainDiagnosisFlag() != null
            && left.getMainDiagnosisFlag() == DoctorStationDiagnosisConstants.MAIN_DIAGNOSIS_FLAG_YES) {
            leftPrimary = 0;
        }
        int rightPrimary = 1;
        if (right != null
            && right.getMainDiagnosisFlag() != null
            && right.getMainDiagnosisFlag() == DoctorStationDiagnosisConstants.MAIN_DIAGNOSIS_FLAG_YES) {
            rightPrimary = 0;
        }
        if (leftPrimary != rightPrimary) {
            return Integer.compare(leftPrimary, rightPrimary);
        }
        int leftSort = Integer.MAX_VALUE;
        if (left != null && left.getDiagnosisSortNo() != null) {
            leftSort = left.getDiagnosisSortNo();
        }
        int rightSort = Integer.MAX_VALUE;
        if (right != null && right.getDiagnosisSortNo() != null) {
            rightSort = right.getDiagnosisSortNo();
        }
        return Integer.compare(leftSort, rightSort);
    }

    /**
     * 仅主诊名回落：目录标准名优先，否则读模型 description。
     *
     * @param logModel 日志读模型
     * @return 主诊名；无则 null
     */
    private String resolvePrimaryDiagnosisNameFallback(OutpatientLogQueryModel logModel) {
        // 有定义主键：优先目录标准名
        if (logModel.getPrimaryConditionDefinitionId() != null) {
            try {
                ConditionDefinitionDetailQueryModel def =
                    this.conditionDefinitionQueryService.getConditionDefinitionListById(
                        logModel.getPrimaryConditionDefinitionId());
                // 目录命中且有名
                if (def != null && trimToNull(def.getName()) != null) {
                    return def.getName();
                }
            } catch (BusinessException ex) {
                // 目录缺失时回落描述，不阻断日志加载
                log.debug("primary condition definition missing id={}",
                    logModel.getPrimaryConditionDefinitionId());
            }
        }
        return trimToNull(logModel.getPrimaryDiagnosisDescription());
    }

    /**
     * 险种码 → 人群分类短标（与报表/收银同口径：职工医保/居民医保/离休）；再回落平台字典。
     *
     * @param insutype 险种码
     * @return 展示文案或 null
     */
    private String resolveInsutypeLabel(String insutype) {
        String code = trimToNull(insutype);
        // 无险种：人群分类空
        if (code == null) {
            return null;
        }
        // 短标优先（避免字典未配时页面只显示 310）
        if (OutpatientLogReportConstants.INSUTYPE_CODE_EMPLOYEE.equals(code)) {
            return OutpatientLogReportConstants.INSUTYPE_TEXT_EMPLOYEE;
        }
        if (OutpatientLogReportConstants.INSUTYPE_CODE_RESIDENT.equals(code)) {
            return OutpatientLogReportConstants.INSUTYPE_TEXT_RESIDENT;
        }
        if (OutpatientLogReportConstants.INSUTYPE_CODE_RETIRED.equals(code)) {
            return OutpatientLogReportConstants.INSUTYPE_TEXT_RETIRED;
        }
        Map<String, String> labels =
            this.platformDictDisplayExtension.lookupInsutypeLabels(Collections.singletonList(code));
        String label = labels.get(code);
        // 字典未命中：回落码
        if (trimToNull(label) == null) {
            return code;
        }
        return label;
    }

    /**
     * 职业码 → 展示文案。
     *
     * @param prfsEnum 职业码
     * @return 文案或码/空
     */
    private String resolvePrfsEnumText(String prfsEnum) {
        String code = trimToNull(prfsEnum);
        // 无职业码
        if (code == null) {
            return null;
        }
        OccupationType type = EnumUtil.fromCode(OccupationType.class, code);
        // 命中枚举取 display
        if (type != null) {
            return type.getDisplay();
        }
        return code;
    }

    /**
     * 生日 → 年龄展示串。
     *
     * @param birthDate 出生日期
     * @return 年龄文案；空生日返回 null
     */
    private String resolveAgeText(LocalDate birthDate) {
        // 无生日无法派生年龄
        if (birthDate == null) {
            return null;
        }
        Date birth = Date.from(birthDate.atStartOfDay(ZoneId.systemDefault()).toInstant());
        String age = AgeCalculatorUtil.getAge(birth);
        return trimToNull(age);
    }

    /**
     * 校验 requiredFieldKeys 中声明的字段在请求体非空。
     *
     * @param request 保存请求
     */
    private void assertRequiredFields(SaveOutpatientLogRequest request) {
        List<String> keys = request.getRequiredFieldKeys();
        // 未声明必填键：仍允许保存（院点前端应始终提交列表）
        if (keys == null || keys.isEmpty()) {
            return;
        }
        List<String> missing = new ArrayList<>();
        // 逐键检查可见必填
        for (String rawKey : keys) {
            String key = trimToNull(rawKey);
            // 空白键忽略
            if (key == null) {
                continue;
            }
            String value = this.resolveRequiredFieldValue(request, key);
            // 缺值则记入缺失列表
            if (trimToNull(value) == null) {
                missing.add(key);
            }
        }
        // 任一可见必填缺失 → 拒绝保存
        if (!missing.isEmpty()) {
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_103,
                DoctorStationOutpatientLogConstants.MSG_REQUIRED_MISSING);
        }
    }

    /**
     * 按字段键从请求取待校验字符串值。
     *
     * @param request 保存请求
     * @param key     字段键（与 JSON 属性名对齐）
     * @return 字段值；未知键返回占位非空以免误报（未知键不参与必填）
     */
    private String resolveRequiredFieldValue(SaveOutpatientLogRequest request, String key) {
        // 姓名
        if ("patientName".equals(key)) {
            return request.getPatientName();
        }
        // 性别
        if ("genderEnum".equals(key)) {
            return request.getGenderEnum();
        }
        // 生日
        if ("birthDate".equals(key)) {
            return request.getBirthDate();
        }
        // 身份证
        if ("idCard".equals(key)) {
            return request.getIdCard();
        }
        // 职业
        if ("prfsEnum".equals(key)) {
            return request.getPrfsEnum();
        }
        // 现住址
        if ("address".equals(key)) {
            return request.getAddress();
        }
        // 电话
        if ("phone".equals(key)) {
            return request.getPhone();
        }
        // 发病日期
        if ("onsetText".equals(key)) {
            return request.getOnsetText();
        }
        // 初复诊
        if ("firstEnum".equals(key)) {
            return request.getFirstEnum();
        }
        // 初步诊断
        if ("preliminaryDiagnosis".equals(key)) {
            return request.getPreliminaryDiagnosis();
        }
        // 治疗方法
        if ("treatmentMethod".equals(key)) {
            return request.getTreatmentMethod();
        }
        // 健康指导
        if ("healthGuidance".equals(key)) {
            return request.getHealthGuidance();
        }
        // 只读/派生列与未知键：不纳入必填（就诊日/年龄/人群分类/医师由装配带出，人群分类允许空）
        if ("visitDate".equals(key)
            || "ageText".equals(key)
            || "populationCategoryText".equals(key)
            || "doctorName".equals(key)
            || "organizationName".equals(key)) {
            return "_";
        }
        // 其它未知键：同样不纳入必填失败
        return "_";
    }

    /**
     * 显式初复诊仅允许术语 1/0；空表示本请求不改初复诊。
     *
     * @param firstEnum 请求初复诊码
     */
    private void assertFirstEnumAllowed(String firstEnum) {
        String code = trimToNull(firstEnum);
        // 未传：保存时不覆盖初复诊
        if (code == null) {
            return;
        }
        // 非法码拒绝
        if (!EncounterConstants.FIRST_ENUM_FIRST_VISIT.equals(code)
            && !EncounterConstants.FIRST_ENUM_FOLLOW_UP.equals(code)) {
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_103,
                DoctorStationOutpatientLogConstants.MSG_REQUIRED_MISSING);
        }
    }

    /**
     * 相对库值有人口学变更时调用 {@code modifyPatientProfile}；无变更跳过。
     *
     * @param patientId 患者主键
     * @param request   保存请求
     */
    private void modifyPatientProfileIfChanged(long patientId, SaveOutpatientLogRequest request) {
        PatientDetailQueryModel detail = this.patientQueryService.loadPatientDetail(patientId);
        // 档案不存在：无法回写
        if (detail == null || detail.getPatient() == null) {
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_104,
                DoctorStationOutpatientLogConstants.MSG_PATIENT_PROFILE_FAILED);
        }
        PatientCoreQueryModel existing = detail.getPatient();
        ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item =
            this.buildModifyProfileItemFromExisting(existing);
        // 叠写日志可改人口学
        this.overlayLogPatientFields(item, request);
        // 无变更：跳过写库（BR 关键分支）
        if (!this.hasPatientProfileChange(existing, item)) {
            return;
        }
        // 证件子表不传（null=不变更），避免空列表误删
        item.setIdentifierItems(null);
        ModifyPatientProfileCommand command = new ModifyPatientProfileCommand();
        command.setItem(item);
        this.patientDomainService.modifyPatientProfile(command);
    }

    /**
     * 以主档现值为底组装改档项，避免未采字段被 null 清空。
     *
     * @param existing 现有核心档案
     * @return 改档子命令
     */
    private ModifyPatientProfileCommand.ModifyPatientProfileItemCommand buildModifyProfileItemFromExisting(
        PatientCoreQueryModel existing
    ) {
        ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item =
            new ModifyPatientProfileCommand.ModifyPatientProfileItemCommand();
        item.setPatientId(existing.getId());
        item.setName(existing.getName());
        item.setNameJson(existing.getNameJson());
        item.setGenderEnum(existing.getGenderEnum());
        item.setBirthDate(existing.getBirthDate());
        item.setIdCard(existing.getIdCard());
        item.setMaritalStatusEnum(existing.getMaritalStatusEnum());
        item.setPrfsEnum(existing.getPrfsEnum());
        item.setPhone(existing.getPhone());
        item.setAddress(existing.getAddress());
        item.setAddressProvince(existing.getAddressProvince());
        item.setAddressCity(existing.getAddressCity());
        item.setAddressDistrict(existing.getAddressDistrict());
        item.setAddressStreet(existing.getAddressStreet());
        item.setAddressExtendJson(existing.getAddressExtendJson());
        item.setNationalityCode(existing.getNationalityCode());
        item.setEducationLevelCode(existing.getEducationLevelCode());
        item.setWorkCompany(existing.getWorkCompany());
        item.setNativePlace(existing.getNativePlace());
        item.setCountryCode(existing.getCountryCode());
        item.setLinkName(existing.getLinkName());
        item.setLinkRelationCode(existing.getLinkRelationCode());
        item.setLinkTelcom(existing.getLinkTelcom());
        item.setLinkAddr(existing.getLinkAddr());
        item.setLinkJsons(existing.getLinkJsons());
        item.setBloodTypeAbo(existing.getBloodTypeAbo());
        item.setBloodTypeRh(existing.getBloodTypeRh());
        return item;
    }

    /**
     * 将请求中的日志可改人口学叠写到改档项。
     *
     * @param item    改档项（已含主档底）
     * @param request 保存请求
     */
    private void overlayLogPatientFields(
        ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item,
        SaveOutpatientLogRequest request
    ) {
        // null=请求未带该字段，保留主档底；非 null（含空串）按 trim 叠写（可清空）
        if (request.getPatientName() != null) {
            item.setName(trimToNull(request.getPatientName()));
        }
        if (request.getGenderEnum() != null) {
            item.setGenderEnum(trimToNull(request.getGenderEnum()));
        }
        if (request.getIdCard() != null) {
            item.setIdCard(trimToNull(request.getIdCard()));
        }
        if (request.getPrfsEnum() != null) {
            item.setPrfsEnum(trimToNull(request.getPrfsEnum()));
        }
        if (request.getAddress() != null) {
            item.setAddress(trimToNull(request.getAddress()));
        }
        if (request.getPhone() != null) {
            item.setPhone(trimToNull(request.getPhone()));
        }
        if (request.getBirthDate() != null) {
            item.setBirthDate(this.parseBirthDateOrNull(request.getBirthDate()));
        }
    }

    /**
     * 解析 yyyy-MM-dd 生日；空白返回 null；非法格式抛主档校验失败。
     *
     * @param raw 生日字符串
     * @return LocalDate 或 null
     */
    private LocalDate parseBirthDateOrNull(String raw) {
        String text = trimToNull(raw);
        // 未填生日
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_104,
                DoctorStationOutpatientLogConstants.MSG_PATIENT_PROFILE_FAILED);
        }
    }

    /**
     * 判断日志可改人口学相对库值是否有变更。
     *
     * @param existing 库中核心
     * @param item     拟写改档项
     * @return true 表示需调用 modifyPatientProfile
     */
    private boolean hasPatientProfileChange(
        PatientCoreQueryModel existing,
        ModifyPatientProfileCommand.ModifyPatientProfileItemCommand item
    ) {
        if (!Objects.equals(trimToNull(existing.getName()), trimToNull(item.getName()))) {
            return true;
        }
        if (!Objects.equals(trimToNull(existing.getGenderEnum()), trimToNull(item.getGenderEnum()))) {
            return true;
        }
        if (!Objects.equals(existing.getBirthDate(), item.getBirthDate())) {
            return true;
        }
        if (!Objects.equals(trimToNull(existing.getIdCard()), trimToNull(item.getIdCard()))) {
            return true;
        }
        if (!Objects.equals(trimToNull(existing.getPrfsEnum()), trimToNull(item.getPrfsEnum()))) {
            return true;
        }
        if (!Objects.equals(trimToNull(existing.getAddress()), trimToNull(item.getAddress()))) {
            return true;
        }
        if (!Objects.equals(trimToNull(existing.getPhone()), trimToNull(item.getPhone()))) {
            return true;
        }
        return false;
    }

    /**
     * 写就诊日志扩展字段。
     *
     * @param encounterId 就诊主键
     * @param request     保存请求
     */
    private void saveEncounterOutpatientLog(long encounterId, SaveOutpatientLogRequest request) {
        SaveOutpatientLogCommand command = new SaveOutpatientLogCommand();
        command.setEncounterId(encounterId);
        // 领域约定：非 null 表示叠写该项（含空串可清空）；null 表示本项不叠写
        command.setOnsetText(request.getOnsetText());
        command.setTreatmentMethod(request.getTreatmentMethod());
        command.setHealthGuidance(request.getHealthGuidance());
        // 医生显式初复诊：有值才覆盖
        String firstEnum = trimToNull(request.getFirstEnum());
        command.setFirstEnum(firstEnum);
        command.setOperatorId(this.currentPractitionerResolver.findOperatorIdOrNull());
        this.encounterDomainService.saveOutpatientLog(command);
    }

    /**
     * 初步诊断对齐：复用诊断全量保存；无文案且无定义则跳过；与现有主诊一致则跳过。
     *
     * @param encounterId 就诊主键
     * @param patientId   患者主键
     * @param request     保存请求
     */
    private void alignPreliminaryDiagnosis(long encounterId, long patientId, SaveOutpatientLogRequest request) {
        String preliminaryText = trimToNull(request.getPreliminaryDiagnosis());
        Long definitionId = this.parseOptionalLong(request.getConditionDefinitionId());
        // 加载侧多行展示文案不可回写为主诊描述（含换行即视为只读展示）
        if (preliminaryText != null && preliminaryText.indexOf('\n') >= 0) {
            preliminaryText = null;
        }
        // 无诊断文案且无定义：跳过诊断写
        if (preliminaryText == null && definitionId == null) {
            return;
        }
        // Pre：加载现有诊断批次
        GetEncounterDiagnosisRequest getReq = new GetEncounterDiagnosisRequest();
        getReq.setEncounterId(encounterId);
        getReq.setPatientId(patientId);
        EncounterDiagnosisResponse existingResp = this.doctorStationDiagnosisAppService.getEncounterDiagnosis(getReq);
        List<EncounterDiagnosisRowDto> existingRows = existingResp.getDiagnosisList();
        if (existingRows == null) {
            existingRows = Collections.emptyList();
        }
        EncounterDiagnosisRowDto primary = this.findPrimaryRow(existingRows);
        // 有定义：按定义挂/换主诊
        if (definitionId != null) {
            // 主诊定义未变且文案一致（或未传文案）→ 无需重复插入
            if (primary != null
                && definitionId.equals(primary.getConditionDefinitionId())
                && (preliminaryText == null
                || preliminaryText.equals(trimToNull(primary.getConditionDefinitionName()))
                || preliminaryText.equals(trimToNull(primary.getDiagnosisDesc())))) {
                return;
            }
            this.saveDiagnosisBatchWithPrimaryDefinition(
                encounterId, patientId, existingRows, primary, definitionId, preliminaryText);
            return;
        }
        // 仅文案：无主诊且无定义无法新建诊断行 → 拒绝（禁止静默丢弃，BR-DOR-LOG-007）
        if (primary == null) {
            throw new BusinessException(
                DoctorStationOutpatientLogConstants.EX_DOR_LOG_105,
                DoctorStationOutpatientLogConstants.MSG_PRELIMINARY_DEFINITION_REQUIRED);
        }
        String existingName = trimToNull(primary.getConditionDefinitionName());
        String existingDesc = trimToNull(primary.getDiagnosisDesc());
        // 与现有主诊名/描述一致 → 跳过
        if (preliminaryText.equals(existingName) || preliminaryText.equals(existingDesc)) {
            return;
        }
        this.saveDiagnosisBatchUpdatePrimaryDesc(encounterId, patientId, existingRows, primary, preliminaryText);
    }

    /**
     * 在现有批次上按定义设置/替换主诊后全量保存。
     *
     * @param encounterId      就诊主键
     * @param patientId        患者主键
     * @param existingRows     现有诊断行
     * @param primary          现有主诊行；可空
     * @param definitionId     目标定义主键
     * @param preliminaryText  可选描述/展示名
     */
    private void saveDiagnosisBatchWithPrimaryDefinition(
        long encounterId,
        long patientId,
        List<EncounterDiagnosisRowDto> existingRows,
        EncounterDiagnosisRowDto primary,
        Long definitionId,
        String preliminaryText
    ) {
        ConditionDefinitionDetailQueryModel def =
            this.conditionDefinitionQueryService.getConditionDefinitionListById(definitionId);
        List<SaveEncounterDiagnosisChildRequest> children = new ArrayList<>();
        // 保留非主诊行；旧主诊若定义变更则降为非主诊保留（同定义则由下方主诊行覆盖）
        for (EncounterDiagnosisRowDto row : existingRows) {
            // 跳过空行
            if (row == null) {
                continue;
            }
            // 旧主诊且定义将被替换：降为非主诊保留历史行
            if (primary != null
                && row.getEncounterDiagnosisId() != null
                && row.getEncounterDiagnosisId().equals(primary.getEncounterDiagnosisId())
                && !definitionId.equals(row.getConditionDefinitionId())) {
                SaveEncounterDiagnosisChildRequest demoted = this.toSaveChild(row);
                demoted.setMainDiagnosisFlag(DoctorStationDiagnosisConstants.MAIN_DIAGNOSIS_FLAG_NO);
                children.add(demoted);
                continue;
            }
            // 旧主诊同定义：稍后用新主诊行覆盖，此处跳过
            if (primary != null
                && row.getEncounterDiagnosisId() != null
                && row.getEncounterDiagnosisId().equals(primary.getEncounterDiagnosisId())) {
                continue;
            }
            // 其它行：取消主诊标记后透传，保证批次仅一个主诊
            SaveEncounterDiagnosisChildRequest child = this.toSaveChild(row);
            child.setMainDiagnosisFlag(DoctorStationDiagnosisConstants.MAIN_DIAGNOSIS_FLAG_NO);
            children.add(child);
        }
        SaveEncounterDiagnosisChildRequest primaryChild = new SaveEncounterDiagnosisChildRequest();
        // 同定义更新时保留原关联主键
        if (primary != null && definitionId.equals(primary.getConditionDefinitionId())) {
            primaryChild.setEncounterDiagnosisId(primary.getEncounterDiagnosisId());
        }
        primaryChild.setConditionDefinitionId(definitionId);
        primaryChild.setConditionCode(def.getConditionCode());
        primaryChild.setConditionDefinitionName(def.getName());
        primaryChild.setMainDiagnosisFlag(DoctorStationDiagnosisConstants.MAIN_DIAGNOSIS_FLAG_YES);
        primaryChild.setDiagnosisSortNo(1);
        primaryChild.setDiagnosisDesc(preliminaryText);
        children.add(primaryChild);
        this.invokeSaveDoctorDiagnosis(encounterId, patientId, children);
    }

    /**
     * 仅更新主诊描述后全量保存。
     *
     * @param encounterId     就诊主键
     * @param patientId       患者主键
     * @param existingRows    现有行
     * @param primary         主诊行
     * @param preliminaryText 新描述
     */
    private void saveDiagnosisBatchUpdatePrimaryDesc(
        long encounterId,
        long patientId,
        List<EncounterDiagnosisRowDto> existingRows,
        EncounterDiagnosisRowDto primary,
        String preliminaryText
    ) {
        List<SaveEncounterDiagnosisChildRequest> children = new ArrayList<>();
        for (EncounterDiagnosisRowDto row : existingRows) {
            // 跳过空行
            if (row == null) {
                continue;
            }
            SaveEncounterDiagnosisChildRequest child = this.toSaveChild(row);
            // 主诊行叠写描述
            if (row.getEncounterDiagnosisId() != null
                && row.getEncounterDiagnosisId().equals(primary.getEncounterDiagnosisId())) {
                child.setDiagnosisDesc(preliminaryText);
                child.setMainDiagnosisFlag(DoctorStationDiagnosisConstants.MAIN_DIAGNOSIS_FLAG_YES);
            } else {
                child.setMainDiagnosisFlag(DoctorStationDiagnosisConstants.MAIN_DIAGNOSIS_FLAG_NO);
            }
            children.add(child);
        }
        this.invokeSaveDoctorDiagnosis(encounterId, patientId, children);
    }

    /**
     * 诊断行 → 保存子请求（字段透传）。
     *
     * @param row 现有诊断行
     * @return 保存子请求
     */
    private SaveEncounterDiagnosisChildRequest toSaveChild(EncounterDiagnosisRowDto row) {
        SaveEncounterDiagnosisChildRequest child = new SaveEncounterDiagnosisChildRequest();
        child.setEncounterDiagnosisId(row.getEncounterDiagnosisId());
        child.setConditionDefinitionId(row.getConditionDefinitionId());
        child.setConditionCode(row.getConditionCode());
        child.setConditionDefinitionName(row.getConditionDefinitionName());
        child.setVerificationStatusEnum(row.getVerificationStatusEnum());
        child.setYbNo(row.getYbNo());
        child.setMainDiagnosisFlag(row.getMainDiagnosisFlag());
        child.setDiagnosisSortNo(row.getDiagnosisSortNo());
        child.setMedicalTypeCode(row.getMedicalTypeCode());
        child.setDiagnosisDesc(row.getDiagnosisDesc());
        child.setIptDiseaseTypeCode(row.getIptDiseaseTypeCode());
        return child;
    }

    /**
     * 在现有行中找主诊（mainDiagnosisFlag=1）；没有则返回 null。
     *
     * @param rows 诊断行
     * @return 主诊行或 null
     */
    private EncounterDiagnosisRowDto findPrimaryRow(List<EncounterDiagnosisRowDto> rows) {
        for (EncounterDiagnosisRowDto row : rows) {
            // 跳过空行
            if (row == null) {
                continue;
            }
            // 主诊标记命中
            if (row.getMainDiagnosisFlag() != null
                && row.getMainDiagnosisFlag() == DoctorStationDiagnosisConstants.MAIN_DIAGNOSIS_FLAG_YES) {
                return row;
            }
        }
        return null;
    }

    /**
     * 调用诊断 AppService 全量保存。
     *
     * @param encounterId 就诊主键
     * @param patientId   患者主键
     * @param children    诊断批次
     */
    private void invokeSaveDoctorDiagnosis(
        long encounterId,
        long patientId,
        List<SaveEncounterDiagnosisChildRequest> children
    ) {
        // 批次为空无法满足诊断保存 NotEmpty
        if (children == null || children.isEmpty()) {
            return;
        }
        SaveEncounterDiagnosisRequest saveReq = new SaveEncounterDiagnosisRequest();
        saveReq.setEncounterId(encounterId);
        saveReq.setPatientId(patientId);
        saveReq.setDiagnosisChildList(children);
        this.doctorStationDiagnosisAppService.saveDoctorDiagnosis(saveReq);
    }

    /**
     * 可选字符串雪花 ID → Long；空白返回 null。
     *
     * @param raw 原始字符串
     * @return Long 或 null
     */
    private Long parseOptionalLong(String raw) {
        String text = trimToNull(raw);
        // 未传
        if (text == null) {
            return null;
        }
        return GatewayIdParseUtil.parseRequiredLong(text, "诊断定义标识格式不正确");
    }

    /**
     * 是否为患者主档类业务失败（映射 EX-DOR-LOG-104）。
     *
     * @param ex 业务异常
     * @return true 表示主档校验类
     */
    private boolean isPatientProfileBizFailure(BusinessException ex) {
        String code = ex.getErrorCode();
        // 患者领域常见校验码
        if (ErrorCodeConstants.PATIENT_INVALID_ARGUMENT.equals(code)) {
            return true;
        }
        if (ErrorCodeConstants.PATIENT_ID_CARD_CONFLICT.equals(code)) {
            return true;
        }
        if (ErrorCodeConstants.PATIENT_IDENTIFIER_CONFLICT.equals(code)) {
            return true;
        }
        if (ErrorCodeConstants.PATIENT_INVALID_STATUS.equals(code)) {
            return true;
        }
        // 文案含身份证冲突等
        String message = ex.getMessage();
        if (message != null && message.contains("身份证")) {
            return true;
        }
        return false;
    }
}

