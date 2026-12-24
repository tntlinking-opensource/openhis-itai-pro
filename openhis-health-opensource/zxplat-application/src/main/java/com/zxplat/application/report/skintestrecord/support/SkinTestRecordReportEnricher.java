/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.skintestrecord.support;

import com.zxplat.application.report.skintestrecord.dto.SkinTestRecordReportRowDto;
import com.zxplat.application.shared.report.PatientSettlementContextRow;
import com.zxplat.application.shared.report.ReportPatientSettlementContextAssembler;
import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.administration.encounter.queries.model.InpatientAdmissionDischargeDiagnosisQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.patient.queries.model.PatientInpatientProjectionSnapshot;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.clinical.allergyintolerance.queries.model.SkinTestRecordReportLineQueryModel;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureRecordQueryModel;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.medication.medicationrequest.entity.MedicationRequest;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.mrms.caserecord.queries.model.HomepageAdmissionDischargeDiagnosisQueryModel;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordQueryService;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.AdministrativeGender;
import com.zxplat.domain.share.enums.ClinicalStatus;
import com.zxplat.domain.share.enums.EncounterClass;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.share.utils.InpatientStayDaysCalculator;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 皮试记录报表展示 enrich（就诊/患者/科室/床位/诊断/药品/开立医生/执行状态/护士；AS-RPT-017）。
 */
@Component
@RequiredArgsConstructor
public class SkinTestRecordReportEnricher {

    /** 执行状态展示：已执行。 */
    private static final String EXECUTED_STATUS_TEXT_DONE = "已执行";

    /** 执行状态展示：未执行。 */
    private static final String EXECUTED_STATUS_TEXT_PENDING = "未执行";

    /** 患者人口学批量。 */
    private final PatientQueryService patientQueryService;

    /** 就诊主档批量。 */
    private final EncounterQueryService encounterQueryService;

    /** 科室名称批量。 */
    private final OrganizationQueryService organizationQueryService;

    /** 床位名称批量。 */
    private final LocationQueryService locationQueryService;

    /** 药品目录批量。 */
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;

    /** 皮试检查 SR 批量。 */
    private final ServiceRequestQueryService serviceRequestQueryService;

    /** 皮试药 MedicationRequest 批量。 */
    private final MedicationRequestQueryService medicationRequestQueryService;

    /** 净剩 COMPLETED Procedure 判定执行状态。 */
    private final ProcedureQueryService procedureQueryService;

    /** 执行/核对/开立人员姓名。 */
    private final PractitionerQueryService practitionerQueryService;

    /** 病案首页主诊优先。 */
    private final CaseRecordQueryService caseRecordQueryService;

    /** 费用性质（就诊优先账户）。 */
    private final ReportPatientSettlementContextAssembler reportPatientSettlementContextAssembler;

    /**
     * 领域行 → 展示行（BR-RPT-STR-008）。
     *
     * @param lines 领域投影行
     * @return 展示行
     */
    public List<SkinTestRecordReportRowDto> enrichRows(List<SkinTestRecordReportLineQueryModel> lines) {
        List<SkinTestRecordReportRowDto> result = new ArrayList<>();
        // 空入参：直接空列表
        if (lines == null || lines.isEmpty()) {
            return result;
        }
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        LinkedHashSet<Long> patientIds = new LinkedHashSet<>();
        LinkedHashSet<Long> medicationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> serviceRequestIds = new LinkedHashSet<>();
        LinkedHashSet<Long> practitionerIds = new LinkedHashSet<>();
        // 第一遍：收集批量 enrich 主键
        for (SkinTestRecordReportLineQueryModel line : lines) {
            // 跳过空投影行
            if (line == null) {
                continue;
            }
            if (line.getEncounterId() != null) {
                encounterIds.add(line.getEncounterId());
            }
            if (line.getPatientId() != null) {
                patientIds.add(line.getPatientId());
            }
            if (line.getMedicationId() != null) {
                medicationIds.add(line.getMedicationId());
            }
            if (line.getRequestId() != null) {
                serviceRequestIds.add(line.getRequestId());
            }
            if (line.getPractitionerId() != null) {
                practitionerIds.add(line.getPractitionerId());
            }
            if (line.getCheckPractitionerId() != null) {
                practitionerIds.add(line.getCheckPractitionerId());
            }
        }
        Map<Long, Encounter> encounterById = this.mapEncountersByIds(encounterIds);
        LinkedHashSet<Long> organizationIds = new LinkedHashSet<>();
        for (Encounter encounter : encounterById.values()) {
            // 收集就诊科室 id
            if (encounter != null && encounter.getOrganizationId() != null) {
                organizationIds.add(encounter.getOrganizationId());
            }
        }
        Map<Long, PatientInpatientProjectionSnapshot> patientById =
            this.patientQueryService.mapInpatientProjectionSnapshotsByIds(patientIds);
        Map<Long, String> organizationNameById = this.organizationQueryService.mapNamesByIds(organizationIds);
        Map<Long, Long> bedLocationIdByEncounterId =
            this.encounterQueryService.mapDisplayBedLocationIdByEncounterIds(encounterIds);
        LinkedHashSet<Long> bedLocationIds = new LinkedHashSet<>();
        for (Long bedLocationId : bedLocationIdByEncounterId.values()) {
            // 收集床位位置 id
            if (bedLocationId != null) {
                bedLocationIds.add(bedLocationId);
            }
        }
        Map<Long, String> bedNameByLocationId = this.locationQueryService.mapNamesByIds(bedLocationIds);
        Map<Long, PatientSettlementContextRow> feeNatureByEncounterId =
            this.reportPatientSettlementContextAssembler.mapContextsByEncounterIds(encounterIds);
        Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDiagnosisByEncounter =
            this.caseRecordQueryService.mapHomepageAdmissionDischargeDiagnosisByEncounterIds(encounterIds);
        Map<Long, InpatientAdmissionDischargeDiagnosisQueryModel> encounterDiagnosisByEncounter =
            this.encounterQueryService.mapAdmissionDischargePrimaryDiagnosisByEncounterIds(encounterIds);
        Map<Long, String> medicationNameById = this.mapMedicationNamesByIds(medicationIds);
        Map<Long, ServiceRequestListModel> serviceRequestById =
            this.serviceRequestQueryService.mapListModelsByIds(serviceRequestIds);
        Map<Long, Long> openDoctorIdByServiceRequestId =
            this.resolveOpenDoctorIdsByServiceRequest(serviceRequestById);
        LinkedHashSet<Long> openDoctorIds = new LinkedHashSet<>(openDoctorIdByServiceRequestId.values());
        for (Long openDoctorId : openDoctorIds) {
            // 开立医生并入人员批量
            if (openDoctorId != null) {
                practitionerIds.add(openDoctorId);
            }
        }
        Map<Long, String> practitionerNameById = this.practitionerQueryService.mapNamesByIds(practitionerIds);
        Map<Long, Map<Long, Boolean>> executedFlagByEncounterAndRequest =
            this.loadExecutedFlagByEncounterAndRequestIds(lines, encounterIds);
        // 第二遍：装配展示字段
        for (SkinTestRecordReportLineQueryModel line : lines) {
            // 跳过空投影行
            if (line == null) {
                continue;
            }
            SkinTestRecordReportRowDto row = new SkinTestRecordReportRowDto();
            row.setAllergyRecordId(line.getId());
            row.setEncounterId(line.getEncounterId());
            row.setPatientId(line.getPatientId());
            row.setMedicationId(line.getMedicationId());
            row.setRequestId(line.getRequestId());
            row.setLotNumber(line.getLotNumber());
            row.setClinicalStatusCode(line.getClinicalStatusEnum());
            row.setClinicalStatusText(this.resolveClinicalStatusText(line.getClinicalStatusEnum()));
            row.setPractitionerId(line.getPractitionerId());
            row.setCheckPractitionerId(line.getCheckPractitionerId());
            row.setRecordedDate(line.getRecordedDate());
            // 结束时间：库有 last_reaction_occurrence 用库值；空则与护士站一致按开始+观察窗回填
            row.setLastReactionOccurrence(
                this.resolveEndTime(line.getLastReactionOccurrence(), line.getRecordedDate()));
            row.setDescription(this.resolveReactionDescription(line.getDescription(), line.getNote()));
            // 执行/核对护士姓名
            if (line.getPractitionerId() != null) {
                row.setPractitionerName(practitionerNameById.get(line.getPractitionerId()));
            }
            if (line.getCheckPractitionerId() != null) {
                row.setCheckPractitionerName(practitionerNameById.get(line.getCheckPractitionerId()));
            }
            // 药品名称
            if (line.getMedicationId() != null) {
                row.setMedicationName(medicationNameById.get(line.getMedicationId()));
            }
            // 开立医生（经皮试检查 SR → 皮试药 MR）
            if (line.getRequestId() != null) {
                ServiceRequestListModel serviceRequest = serviceRequestById.get(line.getRequestId());
                if (serviceRequest != null
                    && TableNameConstants.MED_MEDICATION_REQUEST.equals(serviceRequest.getBasedOnTable())
                    && serviceRequest.getBasedOnId() != null) {
                    row.setMedicationRequestId(serviceRequest.getBasedOnId());
                }
                Long openDoctorId = openDoctorIdByServiceRequestId.get(line.getRequestId());
                row.setOpenDoctorId(openDoctorId);
                if (openDoctorId != null) {
                    row.setOpenDoctorName(practitionerNameById.get(openDoctorId));
                }
            }
            // 执行状态（净剩 COMPLETED Procedure）
            this.applyExecutedStatus(row, line, executedFlagByEncounterAndRequest);
            Encounter encounter = null;
            if (line.getEncounterId() != null) {
                encounter = encounterById.get(line.getEncounterId());
            }
            // 就诊侧展示
            if (encounter != null) {
                row.setEncounterClassCode(encounter.getClassEnum());
                row.setEncounterClassText(this.resolveEncounterClassText(encounter.getClassEnum()));
                row.setEncounterBusNo(encounter.getBusNo());
                row.setOrganizationId(encounter.getOrganizationId());
                if (encounter.getOrganizationId() != null) {
                    row.setOrganizationName(organizationNameById.get(encounter.getOrganizationId()));
                }
                row.setAdmissionOrVisitStartTime(encounter.getStartTime());
                // 住院：床位/住院天数；门诊：空列
                if (EncounterClass.IMP.getCode().equals(encounter.getClassEnum())) {
                    Long bedLocationId = bedLocationIdByEncounterId.get(line.getEncounterId());
                    if (bedLocationId != null) {
                        row.setBedDisplay(bedNameByLocationId.get(bedLocationId));
                    }
                    row.setInpatientDays(
                        InpatientStayDaysCalculator.calcDisplayStayDays(
                            encounter.getStartTime(),
                            encounter.getEndTime()));
                }
            }
            // 费用性质
            if (line.getEncounterId() != null) {
                PatientSettlementContextRow feeNature = feeNatureByEncounterId.get(line.getEncounterId());
                if (feeNature != null) {
                    row.setFeeNatureDisplay(feeNature.getFeeNatureDisplay());
                }
            }
            // 主诊：首页入院主诊优先，否则就诊入院描述
            if (line.getEncounterId() != null) {
                row.setDiagnosisText(this.resolveDiagnosisText(
                    line.getEncounterId(),
                    homepageDiagnosisByEncounter,
                    encounterDiagnosisByEncounter));
            }
            PatientInpatientProjectionSnapshot patient = patientById.get(line.getPatientId());
            // 人口学
            if (patient != null) {
                row.setPatientName(patient.getPatientName());
                row.setAgeText(patient.getAgeText());
                row.setGenderText(this.resolveGenderText(patient.getGenderEnum()));
            }
            result.add(row);
        }
        return result;
    }

    /**
     * 就诊主键 → 就诊实体 Map。
     *
     * @param encounterIds 就诊主键集合
     * @return 主键 → 实体
     */
    private Map<Long, Encounter> mapEncountersByIds(Set<Long> encounterIds) {
        Map<Long, Encounter> map = new HashMap<>();
        // 无就诊 id：空 Map
        if (encounterIds == null || encounterIds.isEmpty()) {
            return map;
        }
        List<Encounter> encounters = this.encounterQueryService.listEncounterEntitiesByIds(encounterIds);
        if (encounters == null || encounters.isEmpty()) {
            return map;
        }
        for (Encounter encounter : encounters) {
            // 跳过无主键脏行
            if (encounter == null || encounter.getId() == null) {
                continue;
            }
            map.put(encounter.getId(), encounter);
        }
        return map;
    }

    /**
     * 药品定义主键 → 名称 Map。
     *
     * @param medicationIds 药品 id 集合
     * @return 主键 → 名称
     */
    private Map<Long, String> mapMedicationNamesByIds(Set<Long> medicationIds) {
        Map<Long, String> nameById = new HashMap<>();
        // 无药品 id：空 Map
        if (medicationIds == null || medicationIds.isEmpty()) {
            return nameById;
        }
        List<MedicationDefinition> definitions =
            this.medicationDefinitionQueryService.findAllByIds(medicationIds);
        if (definitions == null || definitions.isEmpty()) {
            return nameById;
        }
        for (MedicationDefinition definition : definitions) {
            // 跳过无效行
            if (definition == null || definition.getId() == null) {
                continue;
            }
            String name = StringUtils.trimToNull(definition.getName());
            if (name != null) {
                nameById.put(definition.getId(), name);
            }
        }
        return nameById;
    }

    /**
     * 皮试检查 SR → 开立医生 id（经 based_on 皮试药 MedicationRequest.requester）。
     *
     * @param serviceRequestById SR 投影 Map
     * @return SR id → 开立医生 id
     */
    private Map<Long, Long> resolveOpenDoctorIdsByServiceRequest(
        Map<Long, ServiceRequestListModel> serviceRequestById) {
        Map<Long, Long> openDoctorByServiceRequestId = new HashMap<>();
        // 无 SR：无法解析开立医生
        if (serviceRequestById == null || serviceRequestById.isEmpty()) {
            return openDoctorByServiceRequestId;
        }
        LinkedHashSet<Long> medicationRequestIds = new LinkedHashSet<>();
        Map<Long, Long> medReqIdByServiceRequestId = new HashMap<>();
        for (Map.Entry<Long, ServiceRequestListModel> entry : serviceRequestById.entrySet()) {
            ServiceRequestListModel model = entry.getValue();
            // 跳过空投影
            if (model == null) {
                continue;
            }
            // 仅 based_on 为皮试药 MR 时解析开立医生
            if (TableNameConstants.MED_MEDICATION_REQUEST.equals(model.getBasedOnTable())
                && model.getBasedOnId() != null) {
                medicationRequestIds.add(model.getBasedOnId());
                medReqIdByServiceRequestId.put(entry.getKey(), model.getBasedOnId());
            }
        }
        // 无皮试药锚定：开立医生皆空
        if (medicationRequestIds.isEmpty()) {
            return openDoctorByServiceRequestId;
        }
        Map<Long, MedicationRequest> medReqById =
            this.medicationRequestQueryService.mapEntitiesByIds(medicationRequestIds);
        for (Map.Entry<Long, Long> entry : medReqIdByServiceRequestId.entrySet()) {
            Long serviceRequestId = entry.getKey();
            Long medReqId = entry.getValue();
            MedicationRequest medReq = medReqById.get(medReqId);
            // 有 MR 且含开立人则写入
            if (medReq != null && medReq.getRequesterId() != null) {
                openDoctorByServiceRequestId.put(serviceRequestId, medReq.getRequesterId());
            }
        }
        return openDoctorByServiceRequestId;
    }

    /**
     * 按就诊批量加载皮试检查 SR 是否已执行（净剩 COMPLETED Procedure）。
     *
     * @param lines 本批领域行
     * @param encounterIds 本批就诊 id
     * @return encounterId → (requestId → executed)
     */
    private Map<Long, Map<Long, Boolean>> loadExecutedFlagByEncounterAndRequestIds(
        List<SkinTestRecordReportLineQueryModel> lines,
        Set<Long> encounterIds) {
        Map<Long, Map<Long, Boolean>> result = new HashMap<>();
        // 无就诊：无需 Procedure 批量
        if (encounterIds == null || encounterIds.isEmpty()) {
            return result;
        }
        Map<Long, Set<Long>> requestIdsByEncounterId = new HashMap<>();
        for (SkinTestRecordReportLineQueryModel line : lines) {
            // 跳过空行或无 SR
            if (line == null || line.getEncounterId() == null || line.getRequestId() == null) {
                continue;
            }
            Set<Long> requestIds = requestIdsByEncounterId.get(line.getEncounterId());
            if (requestIds == null) {
                requestIds = new HashSet<>();
                requestIdsByEncounterId.put(line.getEncounterId(), requestIds);
            }
            requestIds.add(line.getRequestId());
        }
        for (Long encounterId : encounterIds) {
            Set<Long> trackedRequestIds = requestIdsByEncounterId.get(encounterId);
            Map<Long, Boolean> executedByRequestId = new HashMap<>();
            // 本就诊无皮试 SR：跳过 Procedure 读
            if (trackedRequestIds == null || trackedRequestIds.isEmpty()) {
                result.put(encounterId, executedByRequestId);
                continue;
            }
            for (Long requestId : trackedRequestIds) {
                executedByRequestId.put(requestId, Boolean.FALSE);
            }
            List<ProcedureRecordQueryModel> netRows =
                this.procedureQueryService.listNetRemainingCompletedProcedureRecords(encounterId, null, null);
            if (netRows != null) {
                for (ProcedureRecordQueryModel procedureRow : netRows) {
                    // 跳过空行或非 SR 锚定
                    if (procedureRow == null || procedureRow.getRequestId() == null) {
                        continue;
                    }
                    if (!TableNameConstants.WKF_SERVICE_REQUEST.equals(procedureRow.getRequestTable())) {
                        continue;
                    }
                    if (executedByRequestId.containsKey(procedureRow.getRequestId())) {
                        executedByRequestId.put(procedureRow.getRequestId(), Boolean.TRUE);
                    }
                }
            }
            result.put(encounterId, executedByRequestId);
        }
        return result;
    }

    /**
     * 写入执行状态展示字段。
     *
     * @param row 展示行
     * @param line 领域行
     * @param executedFlagByEncounterAndRequest 执行判定 Map
     */
    private void applyExecutedStatus(
        SkinTestRecordReportRowDto row,
        SkinTestRecordReportLineQueryModel line,
        Map<Long, Map<Long, Boolean>> executedFlagByEncounterAndRequest) {
        // 无 SR 锚定：执行状态空
        if (line.getRequestId() == null || line.getEncounterId() == null) {
            return;
        }
        Map<Long, Boolean> byRequest = executedFlagByEncounterAndRequest.get(line.getEncounterId());
        // 本就诊无 Procedure 批量结果：视为未执行
        if (byRequest == null) {
            row.setExecutedFlag(Boolean.FALSE);
            row.setExecutedStatusText(EXECUTED_STATUS_TEXT_PENDING);
            return;
        }
        Boolean executed = byRequest.get(line.getRequestId());
        // Map 缺键：未执行
        if (executed == null || !executed.booleanValue()) {
            row.setExecutedFlag(Boolean.FALSE);
            row.setExecutedStatusText(EXECUTED_STATUS_TEXT_PENDING);
        } else {
            row.setExecutedFlag(Boolean.TRUE);
            row.setExecutedStatusText(EXECUTED_STATUS_TEXT_DONE);
        }
    }

    /**
     * 主诊展示：住院优先病案首页入院主诊，否则就诊入院描述。
     *
     * @param encounterId 就诊主键
     * @param homepageDiagnosisByEncounter 首页投影
     * @param encounterDiagnosisByEncounter 就诊诊断投影
     * @return 展示文案；无则 null
     */
    private String resolveDiagnosisText(
        Long encounterId,
        Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDiagnosisByEncounter,
        Map<Long, InpatientAdmissionDischargeDiagnosisQueryModel> encounterDiagnosisByEncounter) {
        HomepageAdmissionDischargeDiagnosisQueryModel homepage = null;
        if (homepageDiagnosisByEncounter != null) {
            homepage = homepageDiagnosisByEncounter.get(encounterId);
        }
        // 首页入院主诊优先
        if (homepage != null) {
            String admissionText = StringUtils.trimToNull(homepage.getAdmissionDiagnosisText());
            if (admissionText != null) {
                return admissionText;
            }
        }
        InpatientAdmissionDischargeDiagnosisQueryModel encounterDx = null;
        if (encounterDiagnosisByEncounter != null) {
            encounterDx = encounterDiagnosisByEncounter.get(encounterId);
        }
        // 回落就诊入院描述
        if (encounterDx != null) {
            return StringUtils.trimToNull(encounterDx.getAdmissionDescription());
        }
        return null;
    }

    /**
     * 结束时间：库值优先；空则按开始时间 + 皮试观察窗回填（与护士站登记页同口径）。
     *
     * @param storedEnd 库中 last_reaction_occurrence
     * @param startTime 开始时间 recorded_date
     * @return 展示用结束时间；开始亦空则 null
     */
    private LocalDateTime resolveEndTime(LocalDateTime storedEnd, LocalDateTime startTime) {
        // 库已有结束时间
        if (storedEnd != null) {
            return storedEnd;
        }
        // 无开始时间无法回填
        if (startTime == null) {
            return null;
        }
        return startTime.plusMinutes(GeneralSharedConstants.SKIN_TEST_OBSERVE_MINUTES);
    }

    /**
     * 反应描述：description 优先；note 非空则拼接。
     *
     * @param description 反应描述
     * @param note 备注
     * @return 展示列文案
     */
    private String resolveReactionDescription(String description, String note) {
        String desc = StringUtils.trimToNull(description);
        String noteText = StringUtils.trimToNull(note);
        // 两者皆有：分号拼接
        if (desc != null && noteText != null) {
            return desc + "；" + noteText;
        }
        // 仅 description
        if (desc != null) {
            return desc;
        }
        return noteText;
    }

    /**
     * 就诊类别 code → 门诊/住院展示。
     *
     * @param classEnum 就诊类 code
     * @return 展示文案；未知则 null
     */
    private String resolveEncounterClassText(String classEnum) {
        String code = StringUtils.trimToNull(classEnum);
        // 空 code
        if (code == null) {
            return null;
        }
        if (EncounterClass.AMB.getCode().equals(code)) {
            return EncounterClass.AMB.getDisplay();
        }
        if (EncounterClass.IMP.getCode().equals(code)) {
            return EncounterClass.IMP.getDisplay();
        }
        EncounterClass encounterClass = EnumUtil.fromCode(EncounterClass.class, code);
        // 其他枚举：用 display
        if (encounterClass != null) {
            return encounterClass.getDisplay();
        }
        return code;
    }

    /**
     * 临床状态 code → 展示文案。
     *
     * @param clinicalStatusEnum 临床状态 code
     * @return 展示文案
     */
    private String resolveClinicalStatusText(String clinicalStatusEnum) {
        String code = StringUtils.trimToNull(clinicalStatusEnum);
        // 空 code
        if (code == null) {
            return null;
        }
        ClinicalStatus status = EnumUtil.fromCode(ClinicalStatus.class, code);
        if (status != null) {
            return status.getDisplay();
        }
        return code;
    }

    /**
     * 性别 code → 展示文案。
     *
     * @param genderEnum 性别 code
     * @return 展示文案
     */
    private String resolveGenderText(String genderEnum) {
        String code = StringUtils.trimToNull(genderEnum);
        // 空 code
        if (code == null) {
            return null;
        }
        AdministrativeGender gender = EnumUtil.fromCode(AdministrativeGender.class, code);
        if (gender != null) {
            return gender.getDisplay();
        }
        return code;
    }
}
