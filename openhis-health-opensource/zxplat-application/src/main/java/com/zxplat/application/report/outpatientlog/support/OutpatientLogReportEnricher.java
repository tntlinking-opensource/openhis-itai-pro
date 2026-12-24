/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.outpatientlog.support;

import com.zxplat.application.report.outpatientlog.dto.OutpatientLogReportRowDto;
import com.zxplat.application.report.outpatientlog.mapper.OutpatientLogReportMapper;
import com.zxplat.application.shared.report.PatientSettlementContextRow;
import com.zxplat.application.shared.report.ReportPatientSettlementContextAssembler;
import com.zxplat.domain.administration.account.entity.Account;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientLogReportLineQueryModel;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.patient.entity.Patient;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.patient.valueobject.Address;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.clinical.conditiondefinition.queries.model.ConditionDefinitionBatchItemQueryModel;
import com.zxplat.domain.clinical.conditiondefinition.service.ConditionDefinitionQueryService;
import com.zxplat.domain.infrastructure.integration.insurance.benefit.InsuranceRegisterBenefitQueryExtension;
import com.zxplat.domain.infrastructure.integration.insurance.platformdict.InsurancePlatformDictDisplayExtension;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.OutpatientLogReportConstants;
import com.zxplat.domain.share.enums.AdministrativeGender;
import com.zxplat.domain.share.enums.OccupationType;
import com.zxplat.domain.share.utils.AgeCalculatorUtil;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 门诊日志报表明细跨聚合 enrich（患者/险种/主诊/医生/科室；AS-RPT-016）。
 *
 * <p>只读；禁止写初复诊或回写患者。</p>
 */
@Component
@RequiredArgsConstructor
public class OutpatientLogReportEnricher {

    /** 领域行 → 展示行骨架。 */
    private final OutpatientLogReportMapper mapper;

    /** 患者实体批量。 */
    private final PatientQueryService patientQueryService;

    /** 科室名称批量。 */
    private final OrganizationQueryService organizationQueryService;

    /** 医师名称批量。 */
    private final PractitionerQueryService practitionerQueryService;

    /** 诊断目录名批量。 */
    private final ConditionDefinitionQueryService conditionDefinitionQueryService;

    /** 就诊优先费用性质（合同名回落人群分类）。 */
    private final ReportPatientSettlementContextAssembler reportPatientSettlementContextAssembler;

    /** 医保/自费账户（险种码）。 */
    private final AccountQueryService accountQueryService;

    /** 读卡/预结算参保地区划批量解析。 */
    private final InsuranceRegisterBenefitQueryExtension insuranceRegisterBenefitQueryExtension;

    /** 1901 参保地码 → 展示名。 */
    private final InsurancePlatformDictDisplayExtension platformDictDisplayExtension;

    /**
     * 领域投影行 → 产品全集展示行。
     *
     * @param lines 领域投影；可空
     * @return 展示行；空入参返回空列表
     */
    public List<OutpatientLogReportRowDto> enrichRows(List<OutpatientLogReportLineQueryModel> lines) {
        List<OutpatientLogReportRowDto> result = new ArrayList<>();
        // 空入参：直接空列表
        if (lines == null || lines.isEmpty()) {
            return result;
        }
        LinkedHashSet<Long> patientIds = new LinkedHashSet<>();
        LinkedHashSet<Long> organizationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> practitionerIds = new LinkedHashSet<>();
        LinkedHashSet<Long> conditionDefinitionIds = new LinkedHashSet<>();
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        // 第一遍：收集批量 enrich 主键
        for (OutpatientLogReportLineQueryModel line : lines) {
            // 跳过空投影行
            if (line == null) {
                continue;
            }
            if (line.getPatientId() != null) {
                patientIds.add(line.getPatientId());
            }
            if (line.getOrganizationId() != null) {
                organizationIds.add(line.getOrganizationId());
            }
            if (line.getAdmitterPractitionerId() != null) {
                practitionerIds.add(line.getAdmitterPractitionerId());
            }
            if (line.getPrimaryConditionDefinitionId() != null) {
                conditionDefinitionIds.add(line.getPrimaryConditionDefinitionId());
            }
            if (line.getEncounterId() != null) {
                encounterIds.add(line.getEncounterId());
            }
        }
        Map<Long, Patient> patientById = this.patientQueryService.loadPatientEntityMapByIds(patientIds);
        Map<Long, String> organizationNameById = this.organizationQueryService.mapNamesByIds(organizationIds);
        Map<Long, String> practitionerNameById = this.practitionerQueryService.mapNamesByIds(practitionerIds);
        Map<Long, String> conditionNameById = this.mapConditionNamesByIds(conditionDefinitionIds);
        Map<Long, PatientSettlementContextRow> settlementByEncounter =
            this.reportPatientSettlementContextAssembler.mapContextsByEncounterIds(encounterIds);
        Map<Long, Account> insuranceByEncounter =
            this.accountQueryService.mapMedicalInsuranceAccountsByEncounterIds(encounterIds);
        Map<Long, Account> cashByEncounter =
            this.accountQueryService.mapRegistrationAccountsByEncounterIds(encounterIds);
        // Pre：批量参保地区划（供主档现住址空时回显）
        Map<Long, String> insuplcByEncounter =
            this.insuranceRegisterBenefitQueryExtension.mapInsuplcAdmdvsByEncounterIds(encounterIds);
        Map<String, String> insuplcLabelByCode = this.mapInsuplcLabels(insuplcByEncounter);

        // 第二遍：骨架 + 跨聚合字段
        for (OutpatientLogReportLineQueryModel line : lines) {
            // 跳过空投影行
            if (line == null) {
                continue;
            }
            OutpatientLogReportRowDto row = this.mapper.toRowDto(line);
            // 骨架为空：跳过脏行
            if (row == null) {
                continue;
            }
            this.fillPatientFields(row, patientById.get(line.getPatientId()));
            // Asm：主档现住址空 → 参保地中文名回显（与医生站日志同口径）
            this.applyInsuplcAddressFallback(row, line.getEncounterId(), insuplcByEncounter, insuplcLabelByCode);
            row.setOrganizationName(organizationNameById.get(line.getOrganizationId()));
            row.setDoctorName(practitionerNameById.get(line.getAdmitterPractitionerId()));
            // 主诊：目录名优先，描述回落已在骨架
            String conditionName = conditionNameById.get(line.getPrimaryConditionDefinitionId());
            if (StringUtils.isNotEmpty(conditionName)) {
                row.setPreliminaryDiagnosis(conditionName);
            }
            row.setPopulationCategoryText(this.resolvePopulationCategoryText(
                line.getEncounterId(),
                insuranceByEncounter,
                cashByEncounter,
                settlementByEncounter));
            result.add(row);
        }
        return result;
    }

    /**
     * 回填患者人口学展示字段。
     *
     * @param row     展示行（非空）
     * @param patient 患者实体；可空
     */
    private void fillPatientFields(OutpatientLogReportRowDto row, Patient patient) {
        // 无患者：人口学保持空
        if (patient == null) {
            return;
        }
        row.setPatientName(StringUtils.trimToNull(patient.getName()));
        row.setGenderEnumText(this.resolveGenderText(patient.getGenderEnum()));
        row.setAgeText(this.resolveAgeText(patient.getBirthDate()));
        row.setIdCard(StringUtils.trimToNull(patient.getIdCard()));
        row.setPrfsEnumText(this.resolveOccupationText(patient.getPrfsEnum()));
        row.setPhone(StringUtils.trimToNull(patient.getPhone()));
        row.setAddress(this.resolveAddressText(patient.getAddress()));
    }

    /**
     * 人群分类：优先医保账户险种短标，其次自费户险种，再回落费用性质合同名。
     *
     * @param encounterId          就诊主键
     * @param insuranceByEncounter 医保账户
     * @param cashByEncounter      自费登记账户
     * @param settlementByEncounter 费用性质上下文
     * @return 展示文案；皆空则 null
     */
    private String resolvePopulationCategoryText(
        Long encounterId,
        Map<Long, Account> insuranceByEncounter,
        Map<Long, Account> cashByEncounter,
        Map<Long, PatientSettlementContextRow> settlementByEncounter) {
        // 无就诊：无法解析人群分类
        if (encounterId == null) {
            return null;
        }
        Account preferred = insuranceByEncounter.get(encounterId);
        // 无医保户：回落登记自费户
        if (preferred == null) {
            preferred = cashByEncounter.get(encounterId);
        }
        // 有账户：险种短标优先
        if (preferred != null) {
            String insutypeText = this.resolveInsutypeShortLabel(preferred.getInsutype());
            if (StringUtils.isNotEmpty(insutypeText)) {
                return insutypeText;
            }
        }
        PatientSettlementContextRow settlement = settlementByEncounter.get(encounterId);
        // 无险种短标：合同名（省/市医保/自费）作人群分类回落
        if (settlement != null) {
            return StringUtils.trimToNull(settlement.getFeeNatureDisplay());
        }
        return null;
    }

    /**
     * 险种码 → 短标（与收银/病案列表同口径）。
     *
     * @param insutype 险种码
     * @return 短标；未知码返回 null
     */
    private String resolveInsutypeShortLabel(String insutype) {
        String code = StringUtils.trimToNull(insutype);
        // 空码：无展示
        if (code == null) {
            return null;
        }
        // 职工基本医疗保险
        if (OutpatientLogReportConstants.INSUTYPE_CODE_EMPLOYEE.equals(code)) {
            return OutpatientLogReportConstants.INSUTYPE_TEXT_EMPLOYEE;
        }
        // 城乡居民基本医疗保险
        if (OutpatientLogReportConstants.INSUTYPE_CODE_RESIDENT.equals(code)) {
            return OutpatientLogReportConstants.INSUTYPE_TEXT_RESIDENT;
        }
        // 离休人员医疗保障
        if (OutpatientLogReportConstants.INSUTYPE_CODE_RETIRED.equals(code)) {
            return OutpatientLogReportConstants.INSUTYPE_TEXT_RETIRED;
        }
        return null;
    }

    /**
     * 性别码 → 展示文案。
     *
     * @param genderEnum 性别 code
     * @return 展示名；未知则原码或 null
     */
    private String resolveGenderText(String genderEnum) {
        // 空码：无展示
        if (StringUtils.isEmpty(genderEnum)) {
            return null;
        }
        AdministrativeGender gender = EnumUtil.fromCode(AdministrativeGender.class, genderEnum);
        // 可解析枚举：用 display
        if (gender != null) {
            return gender.getDisplay();
        }
        return genderEnum;
    }

    /**
     * 职业码 → 展示文案。
     *
     * @param prfsEnum 职业 code
     * @return 展示名；未知则原码或 null
     */
    private String resolveOccupationText(String prfsEnum) {
        String code = StringUtils.trimToNull(prfsEnum);
        // 空码：无展示
        if (code == null) {
            return null;
        }
        OccupationType occupation = EnumUtil.fromCode(OccupationType.class, code);
        // 可解析枚举：用 display
        if (occupation != null) {
            return occupation.getDisplay();
        }
        return code;
    }

    /**
     * 出生日期 → 年龄展示（复用 AgeCalculatorUtil 口径）。
     *
     * @param birthDate 出生日期
     * @return 年龄文案；无法计算则 null
     */
    private String resolveAgeText(LocalDate birthDate) {
        // 无生日：无法计算
        if (birthDate == null) {
            return null;
        }
        Date date = Date.from(birthDate.atStartOfDay(ZoneId.systemDefault()).toInstant());
        String age = AgeCalculatorUtil.getAge(date);
        // 工具返回空串时统一为 null
        if (StringUtils.isEmpty(age) || GeneralSharedConstants.EMPTY_STRING.equals(age)) {
            return null;
        }
        return age;
    }

    /**
     * 地址值对象 → 现住址文本。
     *
     * @param address 地址；可空
     * @return 文本；空则 null
     */
    private String resolveAddressText(Address address) {
        // 无地址对象
        if (address == null) {
            return null;
        }
        return StringUtils.trimToNull(address.getText());
    }

    /**
     * 主档现住址为空时，用就诊参保地展示名回填（只读展示，不写主档）。
     *
     * @param row                 展示行
     * @param encounterId         就诊主键
     * @param insuplcByEncounter  就诊 → 参保地区划码
     * @param insuplcLabelByCode  区划码 → 中文名
     */
    private void applyInsuplcAddressFallback(
        OutpatientLogReportRowDto row,
        Long encounterId,
        Map<Long, String> insuplcByEncounter,
        Map<String, String> insuplcLabelByCode
    ) {
        // 无行或无就诊：无法回落
        if (row == null || encounterId == null) {
            return;
        }
        // 主档已有现住址：不覆盖
        if (StringUtils.isNotEmpty(row.getAddress())) {
            return;
        }
        String admdvs = null;
        if (insuplcByEncounter != null) {
            admdvs = StringUtils.trimToNull(insuplcByEncounter.get(encounterId));
        }
        // 无参保地区划：保持空
        if (admdvs == null) {
            return;
        }
        String label = null;
        if (insuplcLabelByCode != null) {
            label = StringUtils.trimToNull(insuplcLabelByCode.get(admdvs));
        }
        // 字典未命中中文名：现住址保持空，禁止把区划码当住址回显
        if (label == null) {
            return;
        }
        row.setAddress(label);
    }

    /**
     * 批量解析参保地区划展示名（1901）。
     *
     * @param insuplcByEncounter 就诊 → 区划码
     * @return 区划码 → 中文名；字典未启用返回空 Map
     */
    private Map<String, String> mapInsuplcLabels(Map<Long, String> insuplcByEncounter) {
        // 无区划或字典未启用：空映射
        if (insuplcByEncounter == null || insuplcByEncounter.isEmpty()) {
            return new HashMap<>();
        }
        if (!this.platformDictDisplayExtension.isEnabled()) {
            return new HashMap<>();
        }
        LinkedHashSet<String> codes = new LinkedHashSet<>();
        for (String code : insuplcByEncounter.values()) {
            String trimmed = StringUtils.trimToNull(code);
            // 空白区划跳过
            if (trimmed != null) {
                codes.add(trimmed);
            }
        }
        // 无有效码
        if (codes.isEmpty()) {
            return new HashMap<>();
        }
        Map<String, String> labels = this.platformDictDisplayExtension.lookupInsuplcAdmdvsLabels(codes);
        if (labels == null) {
            return new HashMap<>();
        }
        return labels;
    }

    /**
     * 诊断目录主键 → 名称映射。
     *
     * @param conditionDefinitionIds 目录主键集合
     * @return 主键 → 名称
     */
    private Map<Long, String> mapConditionNamesByIds(LinkedHashSet<Long> conditionDefinitionIds) {
        Map<Long, String> out = new HashMap<>();
        // 无主键：空映射
        if (conditionDefinitionIds == null || conditionDefinitionIds.isEmpty()) {
            return out;
        }
        List<ConditionDefinitionBatchItemQueryModel> items =
            this.conditionDefinitionQueryService.getConditionDefinitionListByIds(
                new ArrayList<>(conditionDefinitionIds));
        // 批量结果为空：保持空映射
        if (items == null || items.isEmpty()) {
            return out;
        }
        for (ConditionDefinitionBatchItemQueryModel item : items) {
            // 跳过无主键或无名脏行
            if (item == null || item.getId() == null) {
                continue;
            }
            String name = StringUtils.trimToNull(item.getName());
            if (name != null) {
                out.put(item.getId(), name);
            }
        }
        return out;
    }
}
