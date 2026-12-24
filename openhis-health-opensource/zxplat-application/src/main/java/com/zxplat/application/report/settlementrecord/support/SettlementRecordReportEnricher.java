/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.support;

import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportAmountBlockDto;
import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportRowDto;
import com.zxplat.application.shared.financial.ContractExpenseNatureAssembler;
import com.zxplat.application.shared.report.PatientSettlementContextRow;
import com.zxplat.application.shared.report.ReportPatientSettlementContextAssembler;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.administration.encounter.queries.model.EncounterPrimaryDiagnosisQueryModel;
import com.zxplat.domain.administration.encounter.queries.model.InpatientAdmissionDischargeDiagnosisQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.patient.entity.Patient;
import com.zxplat.domain.administration.patient.queries.model.PatientInpatientProjectionSnapshot;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.clinical.conditiondefinition.queries.model.ConditionDefinitionBatchItemQueryModel;
import com.zxplat.domain.clinical.conditiondefinition.service.ConditionDefinitionQueryService;
import com.zxplat.domain.financial.contract.service.ContractQueryService;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.SettlementRecordLedgerEncounterGroupQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.SettlementRecordLedgerLineQueryModel;
import com.zxplat.domain.mrms.caserecord.queries.model.HomepageAdmissionDischargeDiagnosisQueryModel;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordQueryService;
import com.zxplat.domain.share.constants.InsuranceFeeDetailReportConstants;
import com.zxplat.domain.share.constants.SettlementRecordReportConstants;
import com.zxplat.domain.share.enums.AdministrativeGender;
import com.zxplat.domain.share.enums.EncounterParticipantRole;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 门住结算记录四块列 enrich（AS-RPT-018）。
 *
 * <p>医生取就诊参与者展示口径（门诊接诊→挂号；住院主治→接诊→挂号），支付头 practitioner 仅回落。
 * 门诊诊断取就诊主诊；住院取病案首页出院主诊（无则回落就诊出院主诊描述）。
 * 费用性质优先结算合同分类文案（省/市医保）；人员类别取账户 {@code insutype}（职工/居民）。</p>
 */
@Component
@RequiredArgsConstructor
public class SettlementRecordReportEnricher {

    /** 金额块装配。 */
    private final SettlementRecordReportAmountAssembler amountAssembler;

    /** 就诊批量。 */
    private final EncounterQueryService encounterQueryService;

    /** 患者批量。 */
    private final PatientQueryService patientQueryService;

    /** 科室名称。 */
    private final OrganizationQueryService organizationQueryService;

    /** 医生姓名。 */
    private final PractitionerQueryService practitionerQueryService;

    /** 诊断目录名。 */
    private final ConditionDefinitionQueryService conditionDefinitionQueryService;

    /** 病案首页主诊。 */
    private final CaseRecordQueryService caseRecordQueryService;

    /** 费用性质（合同名回落）。 */
    private final ReportPatientSettlementContextAssembler reportPatientSettlementContextAssembler;

    /** 账户险种。 */
    private final AccountQueryService accountQueryService;

    /** 合同分类码。 */
    private final ContractQueryService contractQueryService;

    /** 合同分类文案。 */
    private final ContractExpenseNatureAssembler contractExpenseNatureAssembler;

    /**
     * 领域就诊组 → SETTLEMENT 展示行（不含小计）。
     *
     * @param groups 过滤工伤且诊查费已归并后的就诊组
     * @param reportScope AMB/IMP
     * @param amountBlockByPaymentId 预载金额块
     * @return 结算行（就诊顺序）
     */
    public List<SettlementRecordReportRowDto> enrichSettlementRows(
        List<SettlementRecordLedgerEncounterGroupQueryModel> groups,
        String reportScope,
        Map<Long, SettlementRecordReportAmountBlockDto> amountBlockByPaymentId) {
        List<SettlementRecordReportRowDto> result = new ArrayList<>();
        if (groups == null || groups.isEmpty()) {
            return result;
        }
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        LinkedHashSet<Long> patientIds = new LinkedHashSet<>();
        LinkedHashSet<Long> organizationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> practitionerIds = new LinkedHashSet<>();
        LinkedHashSet<String> contractBusNos = new LinkedHashSet<>();
        List<SettlementRecordLedgerLineQueryModel> allLines = new ArrayList<>();
        for (SettlementRecordLedgerEncounterGroupQueryModel group : groups) {
            if (group == null || group.getPayments() == null) {
                continue;
            }
            if (group.getEncounterId() != null) {
                encounterIds.add(group.getEncounterId());
            }
            for (SettlementRecordLedgerLineQueryModel line : group.getPayments()) {
                if (line == null) {
                    continue;
                }
                allLines.add(line);
                if (line.getPatientId() != null) {
                    patientIds.add(line.getPatientId());
                }
                if (line.getPractitionerId() != null) {
                    practitionerIds.add(line.getPractitionerId());
                }
                String contractNo = StringUtils.trimToNull(line.getContractNo());
                if (contractNo != null) {
                    contractBusNos.add(contractNo);
                }
            }
        }
        Map<Long, Encounter> encounterById = this.mapEncountersByIds(encounterIds);
        for (Encounter encounter : encounterById.values()) {
            if (encounter != null && encounter.getOrganizationId() != null) {
                organizationIds.add(encounter.getOrganizationId());
            }
        }
        Map<Long, Long> displayDoctorByEncounter =
            this.mapDisplayDoctorByEncounterIds(encounterIds, reportScope);
        for (Long doctorId : displayDoctorByEncounter.values()) {
            if (doctorId != null) {
                practitionerIds.add(doctorId);
            }
        }
        Map<Long, PatientInpatientProjectionSnapshot> snapshotByPatientId =
            this.patientQueryService.mapInpatientProjectionSnapshotsByIds(patientIds);
        Map<Long, Patient> patientById = this.patientQueryService.loadPatientEntityMapByIds(patientIds);
        Map<Long, String> organizationNameById = this.organizationQueryService.mapNamesByIds(organizationIds);
        Map<Long, String> practitionerNameById = this.practitionerQueryService.mapNamesByIds(practitionerIds);
        Map<Long, PatientSettlementContextRow> feeNatureByEncounterId =
            this.reportPatientSettlementContextAssembler.mapContextsByEncounterIds(encounterIds);
        // Pre：就诊优先合同号一并装分类，供无结算合同号时回落省/市文案
        for (PatientSettlementContextRow feeNature : feeNatureByEncounterId.values()) {
            if (feeNature == null) {
                continue;
            }
            String preferredContractNo = StringUtils.trimToNull(feeNature.getFeeNatureContractNo());
            if (preferredContractNo != null) {
                contractBusNos.add(preferredContractNo);
            }
        }
        Map<String, String> categoryEnumByContractNo =
            this.contractQueryService.mapCategoryEnumByBusNoIn(contractBusNos);
        Map<Long, String> insutypeByEncounterId =
            this.accountQueryService.mapPreferredInsutypeByEncounterIds(encounterIds);
        Map<Long, String> diagnosisTextByEncounter =
            this.mapDiagnosisTextByEncounterIds(encounterIds, reportScope);
        int seqNo = 1;
        boolean inpatientScope = SettlementRecordReportConstants.REPORT_SCOPE_IMP.equals(reportScope);
        for (SettlementRecordLedgerEncounterGroupQueryModel group : groups) {
            if (group == null || group.getPayments() == null) {
                continue;
            }
            Encounter encounter = null;
            if (group.getEncounterId() != null) {
                encounter = encounterById.get(group.getEncounterId());
            }
            Long encounterDoctorId = null;
            if (group.getEncounterId() != null) {
                encounterDoctorId = displayDoctorByEncounter.get(group.getEncounterId());
            }
            for (SettlementRecordLedgerLineQueryModel line : group.getPayments()) {
                if (line == null) {
                    continue;
                }
                SettlementRecordReportRowDto row = new SettlementRecordReportRowDto();
                row.setRowKind(SettlementRecordReportConstants.ROW_KIND_SETTLEMENT);
                row.setSeqNo(seqNo);
                seqNo = seqNo + 1;
                row.setPaymentId(line.getPaymentId());
                row.setEncounterId(group.getEncounterId());
                row.setPatientId(line.getPatientId());
                row.setPaymentBusNo(line.getPaymentNo());
                row.setPaymentStatusCode(line.getStatusEnumCode());
                row.setSettlementTime(line.getBillDate());
                Long doctorId = encounterDoctorId;
                // 就诊无参与者时回落支付头医生，避免列全空
                if (doctorId == null) {
                    doctorId = line.getPractitionerId();
                }
                row.setDoctorId(doctorId);
                if (doctorId != null) {
                    row.setDoctorName(practitionerNameById.get(doctorId));
                }
                SettlementRecordReportAmountBlockDto block = null;
                if (amountBlockByPaymentId != null && line.getPaymentId() != null) {
                    block = amountBlockByPaymentId.get(line.getPaymentId());
                }
                // 缺金额块时用全 0，禁止 new 空 DTO（BigDecimal 为 null 会导致小计/页脚 NPE）
                if (block == null) {
                    block = this.amountAssembler.sumAmountBlocks(Collections.emptyList());
                }
                // 预交金已在金额块按 DEPOSIT_OFFSET 装配，与现金分列
                this.amountAssembler.copyFlatAmountFields(row, block);
                if (encounter != null) {
                    row.setEncounterBusNo(encounter.getBusNo());
                    row.setOrganizationId(encounter.getOrganizationId());
                    if (encounter.getOrganizationId() != null) {
                        row.setOrganizationName(organizationNameById.get(encounter.getOrganizationId()));
                    }
                    if (inpatientScope) {
                        row.setAdmissionTime(encounter.getStartTime());
                        row.setDischargeTime(encounter.getEndTime());
                    } else {
                        row.setVisitStartTime(encounter.getStartTime());
                    }
                }
                if (group.getEncounterId() != null) {
                    row.setDiagnosisText(diagnosisTextByEncounter.get(group.getEncounterId()));
                }
                // Asm：费用性质=结算合同分类文案（省/市医保）；合同名仅回落
                row.setFeeNatureDisplay(this.resolveFeeNatureDisplay(
                    line.getContractNo(),
                    categoryEnumByContractNo,
                    feeNatureByEncounterId.get(group.getEncounterId())));
                // Asm：人员类别=账户险种职工/居民
                row.setPersonnelTypeDisplay(this.resolvePersonnelTypeDisplay(
                    insutypeByEncounterId.get(group.getEncounterId())));
                PatientInpatientProjectionSnapshot snapshot = snapshotByPatientId.get(line.getPatientId());
                if (snapshot != null) {
                    row.setPatientName(snapshot.getPatientName());
                    row.setAgeText(snapshot.getAgeText());
                    row.setGenderText(this.resolveGenderText(snapshot.getGenderEnum()));
                }
                Patient patient = patientById.get(line.getPatientId());
                if (patient != null) {
                    row.setIdCardNo(StringUtils.trimToNull(patient.getIdCard()));
                    row.setPhone(StringUtils.trimToNull(patient.getPhone()));
                }
                result.add(row);
            }
        }
        return result;
    }

    /**
     * 收集本批全部结算投影行。
     *
     * @param groups 就诊组
     * @return 结算行列表
     */
    public List<SettlementRecordLedgerLineQueryModel> flattenPaymentLines(
        List<SettlementRecordLedgerEncounterGroupQueryModel> groups) {
        List<SettlementRecordLedgerLineQueryModel> lines = new ArrayList<>();
        if (groups == null) {
            return lines;
        }
        for (SettlementRecordLedgerEncounterGroupQueryModel group : groups) {
            if (group == null || group.getPayments() == null) {
                continue;
            }
            for (SettlementRecordLedgerLineQueryModel line : group.getPayments()) {
                if (line != null) {
                    lines.add(line);
                }
            }
        }
        return lines;
    }

    /**
     * 就诊 id → 实体 Map。
     *
     * @param encounterIds 就诊主键
     * @return Map
     */
    private Map<Long, Encounter> mapEncountersByIds(Set<Long> encounterIds) {
        Map<Long, Encounter> map = new HashMap<>();
        if (encounterIds == null || encounterIds.isEmpty()) {
            return map;
        }
        List<Encounter> encounters = this.encounterQueryService.listEncounterEntitiesByIds(encounterIds);
        if (encounters == null) {
            return map;
        }
        for (Encounter encounter : encounters) {
            if (encounter != null && encounter.getId() != null) {
                map.put(encounter.getId(), encounter);
            }
        }
        return map;
    }

    /**
     * 批量解析展示医生：门诊接诊→挂号；住院主治→接诊→挂号。
     *
     * @param encounterIds 就诊主键
     * @param reportScope  AMB/IMP
     * @return encounterId → practitionerId
     */
    private Map<Long, Long> mapDisplayDoctorByEncounterIds(
        Set<Long> encounterIds,
        String reportScope) {
        List<String> roles = new ArrayList<>();
        // 住院：主治优先，再接诊/挂号
        if (SettlementRecordReportConstants.REPORT_SCOPE_IMP.equals(reportScope)) {
            roles.add(EncounterParticipantRole.ATTENDING_DOCTOR.getCode());
            roles.add(EncounterParticipantRole.ADMITTER.getCode());
            roles.add(EncounterParticipantRole.REGISTRATION_DOCTOR.getCode());
        } else {
            // 门诊：接诊优先，未接诊回落挂号医生
            roles.add(EncounterParticipantRole.ADMITTER.getCode());
            roles.add(EncounterParticipantRole.REGISTRATION_DOCTOR.getCode());
        }
        return this.encounterQueryService.mapDisplayPractitionerIdByEncounterIdsPreferringRoles(
            encounterIds,
            roles);
    }

    /**
     * 批量解析诊断展示文案。
     *
     * <p>门诊：就诊主诊目录名（描述回落）。住院：病案首页出院主诊优先，无则回落就诊出院主诊。</p>
     *
     * @param encounterIds 就诊主键
     * @param reportScope  AMB/IMP
     * @return encounterId → 诊断文案
     */
    private Map<Long, String> mapDiagnosisTextByEncounterIds(
        Set<Long> encounterIds,
        String reportScope) {
        Map<Long, String> result = new HashMap<>();
        if (encounterIds == null || encounterIds.isEmpty()) {
            return result;
        }
        // 住院：病案首页出院主诊（出院病人费用统计口径）
        if (SettlementRecordReportConstants.REPORT_SCOPE_IMP.equals(reportScope)) {
            return this.mapInpatientDischargeDiagnosisTextByEncounterIds(encounterIds);
        }
        // 门诊：就诊主诊
        Map<Long, EncounterPrimaryDiagnosisQueryModel> primaryByEncounter =
            this.encounterQueryService.mapPrimaryDiagnosisByEncounterIds(encounterIds);
        Set<Long> definitionIds = new LinkedHashSet<>();
        if (primaryByEncounter != null) {
            for (EncounterPrimaryDiagnosisQueryModel hint : primaryByEncounter.values()) {
                if (hint != null && hint.getConditionDefinitionId() != null) {
                    definitionIds.add(hint.getConditionDefinitionId());
                }
            }
        }
        Map<Long, String> nameByDefinitionId = this.mapConditionDefinitionNames(definitionIds);
        if (primaryByEncounter == null) {
            return result;
        }
        for (Map.Entry<Long, EncounterPrimaryDiagnosisQueryModel> entry : primaryByEncounter.entrySet()) {
            if (entry == null || entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            String text = this.resolvePrimaryDiagnosisDisplay(entry.getValue(), nameByDefinitionId);
            if (text != null) {
                result.put(entry.getKey(), text);
            }
        }
        return result;
    }

    /**
     * 住院诊断：病案首页出院主诊 → 就诊出院主诊目录名/描述。
     *
     * @param encounterIds 就诊主键
     * @return encounterId → 出院主诊文案
     */
    private Map<Long, String> mapInpatientDischargeDiagnosisTextByEncounterIds(Set<Long> encounterIds) {
        Map<Long, String> result = new HashMap<>();
        Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDiagnosisByEncounter =
            this.caseRecordQueryService.mapHomepageAdmissionDischargeDiagnosisByEncounterIds(encounterIds);
        Map<Long, InpatientAdmissionDischargeDiagnosisQueryModel> encounterDiagnosisByEncounter =
            this.encounterQueryService.mapAdmissionDischargePrimaryDiagnosisByEncounterIds(encounterIds);
        Set<Long> definitionIds = new LinkedHashSet<>();
        if (encounterDiagnosisByEncounter != null) {
            for (InpatientAdmissionDischargeDiagnosisQueryModel hint : encounterDiagnosisByEncounter.values()) {
                if (hint != null && hint.getDischargeConditionDefinitionId() != null) {
                    definitionIds.add(hint.getDischargeConditionDefinitionId());
                }
            }
        }
        Map<Long, String> nameByDefinitionId = this.mapConditionDefinitionNames(definitionIds);
        for (Long encounterId : encounterIds) {
            if (encounterId == null) {
                continue;
            }
            String text = this.resolveInpatientDischargeDiagnosisDisplay(
                encounterId,
                homepageDiagnosisByEncounter,
                encounterDiagnosisByEncounter,
                nameByDefinitionId);
            if (text != null) {
                result.put(encounterId, text);
            }
        }
        return result;
    }

    /**
     * 诊断目录 id → 名称。
     *
     * @param definitionIds 目录主键
     * @return id → name
     */
    private Map<Long, String> mapConditionDefinitionNames(Set<Long> definitionIds) {
        Map<Long, String> nameByDefinitionId = new HashMap<>();
        if (definitionIds == null || definitionIds.isEmpty()) {
            return nameByDefinitionId;
        }
        List<ConditionDefinitionBatchItemQueryModel> definitions =
            this.conditionDefinitionQueryService.getConditionDefinitionListByIds(
                new ArrayList<>(definitionIds));
        if (definitions == null) {
            return nameByDefinitionId;
        }
        for (ConditionDefinitionBatchItemQueryModel definition : definitions) {
            if (definition == null || definition.getId() == null) {
                continue;
            }
            String name = StringUtils.trimToNull(definition.getName());
            if (name != null) {
                nameByDefinitionId.put(definition.getId(), name);
            }
        }
        return nameByDefinitionId;
    }

    /**
     * 主诊摘要 → 展示文案（目录名优先，描述回落）。
     *
     * @param hint                 主诊摘要
     * @param nameByDefinitionId   目录名
     * @return 展示文案；皆空则 null
     */
    private String resolvePrimaryDiagnosisDisplay(
        EncounterPrimaryDiagnosisQueryModel hint,
        Map<Long, String> nameByDefinitionId) {
        if (hint == null) {
            return null;
        }
        if (hint.getConditionDefinitionId() != null && nameByDefinitionId != null) {
            String catalogName = nameByDefinitionId.get(hint.getConditionDefinitionId());
            if (catalogName != null) {
                return catalogName;
            }
        }
        return StringUtils.trimToNull(hint.getDescription());
    }

    /**
     * 住院出院主诊展示：首页出院主诊优先，回落就诊出院主诊目录名/描述。
     *
     * @param encounterId                   就诊主键
     * @param homepageDiagnosisByEncounter  首页投影
     * @param encounterDiagnosisByEncounter 就诊入出院投影
     * @param nameByDefinitionId            出院主诊目录名
     * @return 展示文案
     */
    private String resolveInpatientDischargeDiagnosisDisplay(
        Long encounterId,
        Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDiagnosisByEncounter,
        Map<Long, InpatientAdmissionDischargeDiagnosisQueryModel> encounterDiagnosisByEncounter,
        Map<Long, String> nameByDefinitionId) {
        HomepageAdmissionDischargeDiagnosisQueryModel homepage = null;
        if (homepageDiagnosisByEncounter != null) {
            homepage = homepageDiagnosisByEncounter.get(encounterId);
        }
        // 病案首页出院主诊（discharge_main，无则 discharge_other）
        if (homepage != null) {
            String dischargeText = StringUtils.trimToNull(homepage.getDischargeDiagnosisText());
            if (dischargeText != null) {
                return dischargeText;
            }
        }
        InpatientAdmissionDischargeDiagnosisQueryModel encounterDx = null;
        if (encounterDiagnosisByEncounter != null) {
            encounterDx = encounterDiagnosisByEncounter.get(encounterId);
        }
        if (encounterDx == null) {
            return null;
        }
        // 就诊出院主诊：目录名优先，描述回落
        if (encounterDx.getDischargeConditionDefinitionId() != null && nameByDefinitionId != null) {
            String catalogName = nameByDefinitionId.get(encounterDx.getDischargeConditionDefinitionId());
            if (catalogName != null) {
                return catalogName;
            }
        }
        return StringUtils.trimToNull(encounterDx.getDischargeDescription());
    }

    /**
     * 费用性质展示：结算合同分类文案优先，回落就诊优先合同名。
     *
     * @param paymentContractNo         结算合同 bus_no
     * @param categoryEnumByContractNo  合同 → category_enum
     * @param feeNatureContext          就诊费用性质上下文
     * @return 展示文案
     */
    private String resolveFeeNatureDisplay(
        String paymentContractNo,
        Map<String, String> categoryEnumByContractNo,
        PatientSettlementContextRow feeNatureContext) {
        String contractNo = StringUtils.trimToNull(paymentContractNo);
        if (contractNo != null && categoryEnumByContractNo != null) {
            String categoryText = this.contractExpenseNatureAssembler.resolveCategoryText(
                categoryEnumByContractNo.get(contractNo));
            if (categoryText != null) {
                return categoryText;
            }
        }
        if (feeNatureContext != null) {
            String preferredContractNo = StringUtils.trimToNull(feeNatureContext.getFeeNatureContractNo());
            if (preferredContractNo != null && categoryEnumByContractNo != null) {
                String preferredCategoryText = this.contractExpenseNatureAssembler.resolveCategoryText(
                    categoryEnumByContractNo.get(preferredContractNo));
                if (preferredCategoryText != null) {
                    return preferredCategoryText;
                }
            }
            return StringUtils.trimToNull(feeNatureContext.getFeeNatureDisplay());
        }
        return null;
    }

    /**
     * 账户险种码 → 职工/居民。
     *
     * @param insutype 平台险种码
     * @return 职工/居民；未知 null
     */
    private String resolvePersonnelTypeDisplay(String insutype) {
        String code = StringUtils.trimToNull(insutype);
        if (code == null) {
            return null;
        }
        if (InsuranceFeeDetailReportConstants.INSUTYPE_EMPLOYEE_BASIC.equals(code)
            || InsuranceFeeDetailReportConstants.INSUTYPE_EMPLOYEE_CIVIL.equals(code)
            || InsuranceFeeDetailReportConstants.INSUTYPE_EMPLOYEE_LARGE.equals(code)) {
            return "职工";
        }
        if (InsuranceFeeDetailReportConstants.INSUTYPE_RESIDENT.equals(code)) {
            return "居民";
        }
        return null;
    }

    /**
     * 性别 code → 展示。
     *
     * @param genderEnum 性别 code
     * @return 展示文案
     */
    private String resolveGenderText(String genderEnum) {
        String code = StringUtils.trimToNull(genderEnum);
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
