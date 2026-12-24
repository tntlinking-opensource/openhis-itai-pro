/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.encountermanage.mapper;

import static com.zxplat.framework.core.application.util.StringUtils.firstNonBlank;

import com.zxplat.application.shared.inpatient.AdmissionVitalSignSubmitDto;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.inpatient.nursestation.encountermanage.dto.*;
import com.zxplat.application.inpatient.nursestation.encountermanage.request.PagePatientQueueRequest;
import com.zxplat.application.inpatient.nursestation.encountermanage.request.SavePatientInfoRequest;
import com.zxplat.application.inpatient.nursestation.encountermanage.response.LoadAdmissionParticipantInitResponse;
import com.zxplat.application.inpatient.nursestation.encountermanage.response.LoadWardTreeResponse;
import com.zxplat.application.inpatient.nursestation.encountermanage.response.PagePatientQueueResponse;
import com.zxplat.application.inpatient.nursestation.encountermanage.response.SavePatientInfoResponse;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.application.shared.inpatient.AdmissionPrimaryDiagnosisAssembler;
import com.zxplat.application.shared.inpatient.InpatientInfoQueueDisplayAssembler;
import com.zxplat.domain.administration.encounter.command.SaveNurseStationPatientCommand;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.share.enums.AdministrativeGender;
import com.zxplat.domain.share.utils.EnumUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * {@link NurseStationEncounterManageMapper} 实现：字段映射与展示回落，不承载业务流程判断。
 */
@Component
@RequiredArgsConstructor
public class NurseStationEncounterManageMapperImpl implements NurseStationEncounterManageMapper {

    private final AdmissionPrimaryDiagnosisAssembler admissionPrimaryDiagnosisAssembler;

    /**
     * 病区与病房列表 → 树响应。
     *
     * @param wards           病区位置列表；调用方保证非 null
     * @param housesByWardId  病区 id → 子病房列表
     * @return 树响应
     */
    @Override
    public LoadWardTreeResponse toLoadWardTreeResponse(List<Location> wards, Map<Long, List<Location>> housesByWardId) {
        LoadWardTreeResponse response = new LoadWardTreeResponse();
        if (wards == null || wards.isEmpty()) {
            response.setWardNodes(Collections.emptyList());
            return response;
        }
        List<NurseStationWardTreeNodeDto> wardNodes = new ArrayList<>();
        for (Location ward : wards) {
            if (ward == null) {
                continue;
            }
            NurseStationWardTreeNodeDto wardNode = new NurseStationWardTreeNodeDto();
            wardNode.setLocationId(ward.getId());
            wardNode.setName(ward.getName());
            wardNode.setBusNo(ward.getBusNo());
            wardNode.setDisplayOrder(ward.getDisplayOrder());
            List<NurseStationHouseTreeNodeDto> houseNodes = new ArrayList<>();
            List<Location> houses = null;
            if (housesByWardId != null && ward.getId() != null) {
                houses = housesByWardId.get(ward.getId());
            }
            if (houses != null) {
                for (Location house : houses) {
                    if (house == null) {
                        continue;
                    }
                    NurseStationHouseTreeNodeDto houseNode = new NurseStationHouseTreeNodeDto();
                    houseNode.setLocationId(house.getId());
                    houseNode.setName(house.getName());
                    houseNode.setBusNo(house.getBusNo());
                    houseNode.setDisplayOrder(house.getDisplayOrder());
                    houseNodes.add(houseNode);
                }
            }
            wardNode.setHouseNodes(houseNodes);
            wardNodes.add(wardNode);
        }
        response.setWardNodes(wardNodes);
        return response;
    }

    /**
     * 住院医师与责任护士实体列表 → 分床下拉初始化响应。
     *
     * @param doctors            住院医师候选
     * @param nurses             责任护士候选
     * @param admCondCodeOptions 患者病情术语下拉
     * @return 初始化响应
     */
    @Override
    public LoadAdmissionParticipantInitResponse toLoadAdmissionParticipantInitResponse(
        List<Practitioner> doctors,
        List<Practitioner> nurses,
        List<OptionDto> admCondCodeOptions) {
        LoadAdmissionParticipantInitResponse response = new LoadAdmissionParticipantInitResponse();
        response.setDoctorOptions(toPractitionerOptionList(doctors));
        response.setPrimaryNurseOptions(toPractitionerOptionList(nurses));
        if (admCondCodeOptions == null) {
            response.setAdmCondCodeOptions(Collections.emptyList());
        } else {
            response.setAdmCondCodeOptions(admCondCodeOptions);
        }
        return response;
    }

    /**
     * 医务人员实体列表 → 下拉选项。
     *
     * @param practitioners 医务人员列表
     * @return 下拉选项
     */
    private List<OptionDto> toPractitionerOptionList(List<Practitioner> practitioners) {
        if (practitioners == null || practitioners.isEmpty()) {
            return Collections.emptyList();
        }
        List<OptionDto> list = new ArrayList<>();
        for (Practitioner practitioner : practitioners) {
            if (practitioner == null || practitioner.getId() == null) {
                continue;
            }
            list.add(new OptionDto(
                practitioner.getId(),
                String.valueOf(practitioner.getId()),
                practitioner.getName()));
        }
        return list;
    }

    /**
     * 列表分页请求 → 住院信息读模型分页入参。
     *
     * @param request          HTTP 请求
     * @param managedWardIds   管理病区 id 列表
     * @param encounterIdsIn   任务筛选预收窄就诊集合；可 null
     * @return 读模型分页查询
     */
    @Override
    public InpatientEncounterPageQuery toInpatientEncounterPageQuery(
        PagePatientQueueRequest request,
        List<Long> managedWardIds,
        Collection<Long> encounterIdsIn) {
        InpatientEncounterPageQuery query = new InpatientEncounterPageQuery();
        if (request == null) {
            return query;
        }
        query.setNurseStationQueue(Boolean.TRUE);
        query.setWardId(request.getWardId());
        query.setHouseId(request.getHouseId());
        query.setNurseStationTaskFilter(request.getNurseStationTaskFilter());
        query.setNurseStationExecutionDate(request.getNurseStationExecutionDate());
        // 列表状态筛选已废止，始终走默认在院并集。
        query.setNurseStationStatusFilter(null);
        if (managedWardIds != null && !managedWardIds.isEmpty()) {
            query.setManagedWardIds(managedWardIds);
        }
        if (encounterIdsIn != null && !encounterIdsIn.isEmpty()) {
            query.setEncounterIdsIn(encounterIdsIn);
        }
        return query;
    }

    /**
     * 读模型行 + 任务计数 → 列表卡片 DTO。
     *
     * @param row               住院信息读模型
     * @param counts            任务计数；可 null 时按 0
     * @param enrichment        展示增补；可 null
     * @param displayOverlay    队列展示覆盖；可 null
     * @param priorityEnum      病情/优先级 code；可 null
     * @param accountId         就诊默认挂账账户主键（医保优先）；未开立可 null
     * @return 列表行 DTO；row 为 null 时返回 null
     */
    @Override
    public PatientQueueItemDto toPatientQueueItemDto(
        InpatientEncounterContextQueryModel row,
        NurseStationTaskCountBundle counts,
        NurseStationQueueDisplayEnrichment enrichment,
        InpatientInfoQueueDisplayAssembler.InpatientQueueDisplayOverlay displayOverlay,
        String priorityEnum,
        Long accountId) {
        if (row == null) {
            return null;
        }
        String overlayBusNo = null;
        String overlayPatientName = null;
        String overlayOrgName = null;
        String overlayWardName = null;
        String overlayBedName = null;
        String overlayStatusText = null;
        if (displayOverlay != null) {
            overlayBusNo = displayOverlay.getEncounterBusNo();
            overlayPatientName = displayOverlay.getPatientName();
            overlayOrgName = displayOverlay.getOrganizationName();
            overlayWardName = displayOverlay.getWardName();
            overlayBedName = displayOverlay.getBedName();
            overlayStatusText = displayOverlay.getStatusEnumText();
        }
        String enrichmentHouseName = null;
        String enrichmentPinyin = null;
        String enrichmentWubi = null;
        String enrichmentIdCardNo = null;
        String enrichmentInsuranceNo = null;
        String enrichmentAddress = null;
        String enrichmentPatientPhone = null;
        String enrichmentPatientBusNo = null;
        String enrichmentInWayCode = null;
        String enrichmentInWayCodeText = null;
        String enrichmentInsutype = null;
        String enrichmentMedType = null;
        String enrichmentMedTypeDisplay = null;
        if (enrichment != null) {
            enrichmentHouseName = enrichment.getHouseName();
            enrichmentPinyin = enrichment.getPinyinCode();
            enrichmentWubi = enrichment.getWubiCode();
            enrichmentIdCardNo = enrichment.getIdCardNo();
            enrichmentInsuranceNo = enrichment.getInsuranceNo();
            enrichmentAddress = enrichment.getAddress();
            enrichmentPatientPhone = enrichment.getPatientPhone();
            enrichmentPatientBusNo = enrichment.getPatientBusNo();
            enrichmentInWayCode = enrichment.getInWayCode();
            enrichmentInWayCodeText = enrichment.getInWayCodeText();
            enrichmentInsutype = enrichment.getInsutype();
            enrichmentMedType = enrichment.getMedType();
            enrichmentMedTypeDisplay = enrichment.getMedTypeDisplay();
        }
        PatientQueueItemDto dto = new PatientQueueItemDto();
        dto.setEncounterId(row.getEncounterId());
        dto.setAccountId(accountId);
        dto.setEncounterBusNo(firstNonBlank(row.getEncounterBusNo(), overlayBusNo));
        dto.setStatusEnum(row.getStatusEnum());
        dto.setStatusEnumText(firstNonBlank(row.getStatusEnumText(), overlayStatusText));
        dto.setPatientId(row.getPatientId());
        dto.setPatientName(firstNonBlank(row.getPatientName(), overlayPatientName));
        String genderCode = row.getGenderEnum();
        if (displayOverlay != null) {
            genderCode = firstNonBlank(genderCode, displayOverlay.getGenderEnum());
        }
        dto.setGenderEnum(genderCode);
        AdministrativeGender gender = EnumUtil.fromCode(AdministrativeGender.class, genderCode);
        if (gender != null) {
            dto.setGenderEnumText(gender.getDisplay());
        }
        dto.setAgeText(row.getAgeText());
        dto.setWardId(row.getWardId());
        dto.setWardName(firstNonBlank(row.getWardName(), overlayWardName));
        dto.setHouseName(enrichmentHouseName);
        dto.setBedId(row.getBedId());
        dto.setBedName(firstNonBlank(row.getBedName(), overlayBedName));
        dto.setOrganizationId(row.getOrganizationId());
        dto.setOrganizationName(firstNonBlank(row.getOrganizationName(), overlayOrgName));
        // 费用性质：overlay 由账户优先合同号解析，禁止用科室名冒充
        if (displayOverlay != null) {
            dto.setContractDisplay(displayOverlay.getContractDisplay());
        }
        dto.setIdCardNo(enrichmentIdCardNo);
        dto.setInsuranceNo(enrichmentInsuranceNo);
        dto.setAddress(enrichmentAddress);
        dto.setPatientPhone(enrichmentPatientPhone);
        dto.setPatientBusNo(enrichmentPatientBusNo);
        dto.setInWayCode(enrichmentInWayCode);
        dto.setInWayCodeText(enrichmentInWayCodeText);
        dto.setInsutype(enrichmentInsutype);
        dto.setMedType(enrichmentMedType);
        dto.setMedTypeDisplay(enrichmentMedTypeDisplay);
        dto.setPriorityEnum(priorityEnum);
        dto.setStartTime(row.getStartTime());
        // 入科时间：读模型未单独投影时与入院时间同源，供详情/表单回显。
        dto.setAdmissionTime(row.getStartTime());
        dto.setEndTime(row.getEndTime());
        dto.setTotalAmount(row.getTotalAmount());
        dto.setPaidAmount(row.getPaidAmount());
        dto.setArrearsAmount(row.getArrearsAmount());
        int pendingAudit = 0;
        int pendingExecute = 0;
        if (counts != null) {
            if (counts.getPendingAuditCount() != null) {
                pendingAudit = counts.getPendingAuditCount();
            }
            if (counts.getPendingExecuteCount() != null) {
                pendingExecute = counts.getPendingExecuteCount();
            }
        }
        dto.setPendingAuditCount(pendingAudit);
        dto.setPendingExecuteCount(pendingExecute);
        dto.setAttendingDoctorName(row.getAttendingDoctorName());
        dto.setPrimaryNurseName(row.getPrimaryNurseName());
        List<String> diagnosisLines =
            admissionPrimaryDiagnosisAssembler.resolveDiagnosisDisplayLines(row.getDiagnosisJson());
        dto.setDiagnosisList(diagnosisLines);
        dto.setWesternDiagnosisList(
            admissionPrimaryDiagnosisAssembler.resolveWesternDiagnosisDisplayLines(row.getDiagnosisJson()));
        dto.setTcmDiagnosisList(
            admissionPrimaryDiagnosisAssembler.resolveTcmDiagnosisDisplayLines(row.getDiagnosisJson()));
        dto.setDiagnosisSummary(
            admissionPrimaryDiagnosisAssembler.joinDiagnosisDisplayLines(diagnosisLines));
        dto.setPinyinCode(enrichmentPinyin);
        dto.setWubiCode(enrichmentWubi);
        return dto;
    }

    /**
     * 已装配列表行 + Spring 分页 → 分页响应。
     *
     * @param rows 当前页 DTO
     * @param page 读模型分页
     * @return 分页响应
     */
    @Override
    public PagePatientQueueResponse toPagePatientQueueResponse(
        List<PatientQueueItemDto> rows,
        Page<InpatientEncounterContextQueryModel> page) {
        return PagedResultBuilder.build(new PagePatientQueueResponse(), rows, page);
    }

    /**
     * 列表行 + 详情扩展 → 全景详情 DTO。
     *
     * @param base          列表同源字段
     * @param patientPhone  电话
     * @param idCardNo      证件号（完整号，不脱敏）
     * @param participants        全角色参与者
     * @param admissionVitalSigns 入科时点体征回填；未入科可 null
     * @return 详情 DTO
     */
    @Override
    public PatientDetailDto toPatientDetailDto(
        PatientQueueItemDto base,
        String patientPhone,
        String idCardNo,
        List<ParticipantDto> participants,
        AdmissionVitalSignSubmitDto admissionVitalSigns) {
        if (base == null) {
            return null;
        }
        PatientDetailDto detail = new PatientDetailDto();
        detail.setEncounterId(base.getEncounterId());
        detail.setEncounterBusNo(base.getEncounterBusNo());
        detail.setStatusEnum(base.getStatusEnum());
        detail.setStatusEnumText(base.getStatusEnumText());
        detail.setPatientId(base.getPatientId());
        detail.setPatientName(base.getPatientName());
        detail.setGenderEnum(base.getGenderEnum());
        detail.setGenderEnumText(base.getGenderEnumText());
        detail.setAgeText(base.getAgeText());
        detail.setWardId(base.getWardId());
        detail.setWardName(base.getWardName());
        detail.setHouseName(base.getHouseName());
        detail.setBedId(base.getBedId());
        detail.setBedName(base.getBedName());
        detail.setOrganizationId(base.getOrganizationId());
        detail.setOrganizationName(base.getOrganizationName());
        detail.setPriorityEnum(base.getPriorityEnum());
        detail.setStartTime(base.getStartTime());
        detail.setAdmissionTime(base.getAdmissionTime());
        detail.setEndTime(base.getEndTime());
        detail.setTotalAmount(base.getTotalAmount());
        detail.setPaidAmount(base.getPaidAmount());
        detail.setArrearsAmount(base.getArrearsAmount());
        // 账户余额展示字段与队列同源（含预交金净值；漏拷会导致详情「预交金」空白）
        detail.setAccountBalance(base.getAccountBalance());
        detail.setAccountBalanceDisplayMode(base.getAccountBalanceDisplayMode());
        detail.setPrepayNetBalance(base.getPrepayNetBalance());
        detail.setPendingSettlementTotal(base.getPendingSettlementTotal());
        detail.setAvailableBalance(base.getAvailableBalance());
        detail.setAccountBalanceSummaryText(base.getAccountBalanceSummaryText());
        detail.setAccountBalanceSubText(base.getAccountBalanceSubText());
        detail.setLowBalanceWarning(base.getLowBalanceWarning());
        detail.setPendingAuditCount(base.getPendingAuditCount());
        detail.setPendingExecuteCount(base.getPendingExecuteCount());
        detail.setAttendingDoctorName(base.getAttendingDoctorName());
        detail.setPrimaryNurseName(base.getPrimaryNurseName());
        detail.setDiagnosisSummary(base.getDiagnosisSummary());
        detail.setDiagnosisList(base.getDiagnosisList());
        detail.setWesternDiagnosisList(base.getWesternDiagnosisList());
        detail.setTcmDiagnosisList(base.getTcmDiagnosisList());
        detail.setPinyinCode(base.getPinyinCode());
        detail.setWubiCode(base.getWubiCode());
        detail.setNursingLevelServiceRequestId(base.getNursingLevelServiceRequestId());
        detail.setNursingLevelActivityId(base.getNursingLevelActivityId());
        detail.setNursingLevelName(base.getNursingLevelName());
        detail.setNursingLevelStatusEnum(base.getNursingLevelStatusEnum());
        detail.setContractDisplay(base.getContractDisplay());
        detail.setInsuranceNo(base.getInsuranceNo());
        detail.setAddress(base.getAddress());
        // 队列 enrichment 字段：病人ID / 入院途径 / 入院状态 / 险种等
        detail.setAccountId(base.getAccountId());
        detail.setPatientBusNo(base.getPatientBusNo());
        detail.setInWayCode(base.getInWayCode());
        detail.setInWayCodeText(base.getInWayCodeText());
        detail.setPriorityEnumText(base.getPriorityEnumText());
        detail.setInsutype(base.getInsutype());
        detail.setMedType(base.getMedType());
        detail.setMedTypeDisplay(base.getMedTypeDisplay());
        detail.setPatientPhone(patientPhone);
        detail.setIdCardNo(idCardNo);
        detail.setParticipants(participants);
        detail.setAdmissionVitalSigns(admissionVitalSigns);
        return detail;
    }

    /**
     * 维护请求 + 操作人 → 领域保存命令。
     *
     * @param request    维护请求
     * @param operatorId 操作人主键
     * @return 领域命令
     */
    @Override
    public SaveNurseStationPatientCommand toSaveNurseStationPatientCommand(
        SavePatientInfoRequest request,
        Long operatorId) {
        if (request == null) {
            return null;
        }
        SaveNurseStationPatientCommand command = new SaveNurseStationPatientCommand();
        command.setOperatorId(operatorId);
        SaveNurseStationPatientCommand.ItemCommand item = new SaveNurseStationPatientCommand.ItemCommand();
        item.setEncounterId(request.getEncounterId());
        item.setPriorityEnum(request.getPriorityEnum());
        List<SaveNurseStationPatientCommand.ParticipantLine> lines = new ArrayList<>();
        if (request.getParticipants() != null) {
            for (ParticipantSubmitDto row : request.getParticipants()) {
                if (row == null) {
                    continue;
                }
                SaveNurseStationPatientCommand.ParticipantLine line = new SaveNurseStationPatientCommand.ParticipantLine();
                line.setRoleCode(row.getRoleCode());
                line.setPractitionerId(row.getPractitionerId());
                lines.add(line);
            }
        }
        item.setParticipants(lines);
        command.setItem(item);
        return command;
    }

    /**
     * 就诊主键 → 维护成功响应。
     *
     * @param encounterId 就诊主键
     * @return 维护响应
     */
    @Override
    public SavePatientInfoResponse toSavePatientInfoResponse(Long encounterId) {
        SavePatientInfoResponse response = new SavePatientInfoResponse();
        response.setEncounterId(encounterId);
        response.setSaved(Boolean.TRUE);
        return response;
    }
}
