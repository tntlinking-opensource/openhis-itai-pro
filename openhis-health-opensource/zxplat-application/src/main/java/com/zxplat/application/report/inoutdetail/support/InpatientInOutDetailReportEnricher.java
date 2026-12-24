/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.inoutdetail.support;

import com.zxplat.application.report.inoutdetail.dto.InpatientInOutDetailRowDto;
import com.zxplat.application.shared.inpatient.BusinessDischargeTimeResolver;
import com.zxplat.application.shared.report.PatientSettlementContextRow;
import com.zxplat.application.shared.report.ReportPatientSettlementContextAssembler;
import com.zxplat.domain.administration.encounter.queries.model.InpatientAdmissionDischargeDiagnosisQueryModel;
import com.zxplat.domain.administration.encounter.queries.model.InpatientInOutDetailReportLineQueryModel;
import com.zxplat.domain.administration.encounter.queries.model.InpatientInOutDetailStayDaySourceQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.patient.entity.Patient;
import com.zxplat.domain.administration.patient.queries.model.PatientInpatientProjectionSnapshot;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.administration.patient.valueobject.Address;
import com.zxplat.domain.clinical.conditiondefinition.queries.model.ConditionDefinitionBatchItemQueryModel;
import com.zxplat.domain.clinical.conditiondefinition.service.ConditionDefinitionQueryService;
import com.zxplat.domain.mrms.caserecord.queries.model.HomepageAdmissionDischargeDiagnosisQueryModel;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordQueryService;
import com.zxplat.domain.share.constants.InpatientInOutDetailReportConstants;
import com.zxplat.domain.share.enums.AdministrativeGender;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.share.utils.InpatientStayDaysCalculator;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 住院患者入出明细报表展示 enrich（患者/科室/病区床位/转科/诊断/住院天数/入院身份费用性质/住院费用；AS-RPT-010）。
 *
 * <p>诊断列真源优先病案首页入院/出院主诊；无首页再回落就诊诊断关联。
 * 身份证号/手机号/住址取自主档实体批量（{@code loadPatientEntityMapByIds}），
 * 不写入住院人口学快照（对齐 BR-PAT-023）。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientInOutDetailReportEnricher {

    /** 患者人口学批量。 */
    private final PatientQueryService patientQueryService;

    /** 科室名称批量。 */
    private final OrganizationQueryService organizationQueryService;

    /** 位置实体/名称批量。 */
    private final LocationQueryService locationQueryService;

    /** 就诊诊断读侧（入院/出院主诊回落投影）。 */
    private final EncounterQueryService encounterQueryService;

    /** 病案首页入院/出院主诊名称（诊断列优先真源）。 */
    private final CaseRecordQueryService caseRecordQueryService;

    /** 诊断目录名称批量。 */
    private final ConditionDefinitionQueryService conditionDefinitionQueryService;

    /** 入院身份费用性质（就诊优先账户，与挂号明细/患者卡片同口径）。 */
    private final ReportPatientSettlementContextAssembler reportPatientSettlementContextAssembler;

    /** 业务出院时间（出院医嘱计划时间优先）。 */
    private final BusinessDischargeTimeResolver businessDischargeTimeResolver;

    /**
     * 领域行 → 展示行；住院费用无占用或合计 0 → inpatientFeeAmount 置 null。
     *
     * @param lines 领域投影行
     * @param inpatientFeeByEncounter 住院费用占用 Map（缺省键/0=无占用）
     * @return 展示行
     */
    public List<InpatientInOutDetailRowDto> enrichRows(
        List<InpatientInOutDetailReportLineQueryModel> lines,
        Map<Long, BigDecimal> inpatientFeeByEncounter) {
        List<InpatientInOutDetailRowDto> result = new ArrayList<>();
        // 空入参：直接空列表
        if (lines == null || lines.isEmpty()) {
            return result;
        }
        LinkedHashSet<Long> patientIds = new LinkedHashSet<>();
        LinkedHashSet<Long> locationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> organizationIds = new LinkedHashSet<>();
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        // 第一遍：收集批量 enrich 主键
        for (InpatientInOutDetailReportLineQueryModel line : lines) {
            // 跳过空投影行
            if (line == null) {
                continue;
            }
            // 有患者主键才参与人口学批量
            if (line.getPatientId() != null) {
                patientIds.add(line.getPatientId());
            }
            if (line.getEncounterId() != null) {
                encounterIds.add(line.getEncounterId());
            }
            this.collectLocationId(locationIds, line.getAdmissionWardLocationId());
            this.collectLocationId(locationIds, line.getCurrentWardLocationId());
            this.collectLocationId(locationIds, line.getCurrentHouseLocationId());
            this.collectLocationId(locationIds, line.getCurrentBedLocationId());
            // 转科后病区一并装载，供转往科室名拼接
            if (line.getTransferTargetWardLocationIds() != null) {
                for (Long transferWardId : line.getTransferTargetWardLocationIds()) {
                    this.collectLocationId(locationIds, transferWardId);
                }
            }
            // 领域兜底入院科室 id（未挂病区时展示用）
            if (line.getAdmissionOrganizationId() != null) {
                organizationIds.add(line.getAdmissionOrganizationId());
            }
        }
        Map<Long, PatientInpatientProjectionSnapshot> patientById =
            this.patientQueryService.mapInpatientProjectionSnapshotsByIds(patientIds);
        // Pre：主档实体批量 — 身份证/手机/住址（不经人口学快照，对齐 BR-PAT-023）
        Map<Long, Patient> patientEntityById =
            this.patientQueryService.loadPatientEntityMapByIds(patientIds);
        // Pre：入院身份费用性质（优先账户合同名，不跟账单行）
        Map<Long, PatientSettlementContextRow> feeNatureByEncounterId =
            this.reportPatientSettlementContextAssembler.mapContextsByEncounterIds(encounterIds);
        Map<Long, Location> locationById = this.locationQueryService.loadLocationEntityMapByIds(locationIds);
        // 入院病区/转往病区 → 科室 id（登记时科室以最早病区挂靠为准）
        for (Location location : locationById.values()) {
            // 位置挂靠科室写入批量名册
            if (location != null && location.getOrganizationId() != null) {
                organizationIds.add(location.getOrganizationId());
            }
        }
        Map<Long, String> organizationNameById = this.organizationQueryService.mapNamesByIds(organizationIds);
        Map<Long, String> locationNameById = this.locationQueryService.mapNamesByIds(locationIds);
        // Pre：诊断列优先病案首页；再回落就诊诊断 + 目录名
        Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDiagnosisByEncounter =
            this.caseRecordQueryService.mapHomepageAdmissionDischargeDiagnosisByEncounterIds(encounterIds);
        Map<Long, InpatientAdmissionDischargeDiagnosisQueryModel> encounterDiagnosisByEncounter =
            this.encounterQueryService.mapAdmissionDischargePrimaryDiagnosisByEncounterIds(encounterIds);
        Map<Long, String> conditionNameById = this.mapConditionDefinitionNames(encounterDiagnosisByEncounter);
        // Pre：本页业务出院时间（出院医嘱计划时间优先，覆盖脏 end_time）
        Map<Long, LocalDateTime> endTimeByEncounter = new HashMap<>();
        for (InpatientInOutDetailReportLineQueryModel line : lines) {
            if (line != null && line.getEncounterId() != null) {
                endTimeByEncounter.put(line.getEncounterId(), line.getEndTime());
            }
        }
        Map<Long, LocalDateTime> businessDscgByEncounter =
            this.businessDischargeTimeResolver.mapByEncounterIds(encounterIds, endTimeByEncounter);
        // 第二遍：装配展示字段
        for (InpatientInOutDetailReportLineQueryModel line : lines) {
            // 跳过空投影行
            if (line == null) {
                continue;
            }
            InpatientInOutDetailRowDto row = new InpatientInOutDetailRowDto();
            row.setEncounterId(line.getEncounterId());
            row.setBusNo(line.getBusNo());
            row.setPatientId(line.getPatientId());
            row.setStartTime(line.getStartTime());
            // 出院时间：业务真源（计划出院）；无计划嘱时回落 endTime
            LocalDateTime businessEnd = line.getEndTime();
            if (line.getEncounterId() != null && businessDscgByEncounter.containsKey(line.getEncounterId())) {
                businessEnd = businessDscgByEncounter.get(line.getEncounterId());
            }
            row.setEndTime(businessEnd);
            // Asm：住院天数（即进不计出；在院亦不计当日）— 用业务出院日重算
            row.setInpatientDays(
                InpatientStayDaysCalculator.calcDisplayStayDays(line.getStartTime(), businessEnd));
            row.setTransferred(line.isTransferred());
            PatientInpatientProjectionSnapshot patient = patientById.get(line.getPatientId());
            // 人口学：有快照则回填姓名性别年龄
            if (patient != null) {
                row.setPatientName(patient.getPatientName());
                row.setAgeText(patient.getAgeText());
                row.setGenderText(this.resolveGenderText(patient.getGenderEnum()));
            }
            // Asm：身份证/手机/住址 — 主档实体；缺实体则三列留空
            Patient patientEntity = patientEntityById.get(line.getPatientId());
            if (patientEntity != null) {
                row.setIdCard(StringUtils.trimToNull(patientEntity.getIdCard()));
                row.setPhone(StringUtils.trimToNull(patientEntity.getPhone()));
                row.setAddress(this.resolveAddressText(patientEntity.getAddress()));
            }
            // Asm：是否死亡 — 主档 deceased_date 非空（与死亡出院回写患者主档同真源）
            boolean deceased = patient != null && patient.getDeceasedDate() != null;
            row.setDeceased(deceased);
            // 已标记死亡 →「是」；否则「否」
            if (deceased) {
                row.setDeceasedText(InpatientInOutDetailReportConstants.DECEASED_TEXT_YES);
            } else {
                row.setDeceasedText(InpatientInOutDetailReportConstants.DECEASED_TEXT_NO);
            }
            Long admissionOrgId = this.resolveAdmissionOrganizationId(line, locationById);
            // 能解析入院科室才写名称（优先最早病区挂靠）
            if (admissionOrgId != null) {
                row.setAdmissionOrganizationName(organizationNameById.get(admissionOrgId));
            }
            String admissionWardName = locationNameById.get(line.getAdmissionWardLocationId());
            String currentWardName = locationNameById.get(line.getCurrentWardLocationId());
            row.setAdmissionWardName(admissionWardName);
            // 病区列：当前/末次优先；空则回落入院病区（避免与入院病区双列重复）
            if (StringUtils.isNotEmpty(currentWardName)) {
                row.setWardName(currentWardName);
            } else {
                row.setWardName(admissionWardName);
            }
            String houseName = locationNameById.get(line.getCurrentHouseLocationId());
            String bedName = locationNameById.get(line.getCurrentBedLocationId());
            row.setHouseName(houseName);
            row.setBedName(bedName);
            row.setHouseBedText(this.buildHouseBedText(houseName, bedName));
            row.setTransferTargetText(
                this.buildTransferTargetText(line.getTransferTargetWardLocationIds(), locationById, organizationNameById));
            // Asm：入院/出院诊断（首页优先，就诊诊断回落）
            if (line.getEncounterId() != null) {
                this.applyDiagnosisTexts(
                    row,
                    line.getEncounterId(),
                    homepageDiagnosisByEncounter,
                    encounterDiagnosisByEncounter,
                    conditionNameById);
            }
            // Asm：费用性质 = 入院身份（用什么入院就是什么）
            if (line.getEncounterId() != null) {
                PatientSettlementContextRow feeNature = feeNatureByEncounterId.get(line.getEncounterId());
                if (feeNature != null) {
                    row.setFeeNatureContractNo(feeNature.getFeeNatureContractNo());
                    row.setFeeNatureDisplay(feeNature.getFeeNatureDisplay());
                }
            }
            // Asm：住院费用占用；无 Map/无键/合计 0 → 空列（禁止写 0）
            row.setInpatientFeeAmount(
                this.resolveInpatientFeeAmount(line.getEncounterId(), inpatientFeeByEncounter));
            result.add(row);
        }
        return result;
    }

    /**
     * 当前页（或导出行）是否存在转科（最早入院 WARD 之后仍有其它 WARD 轨迹）。
     *
     * @param rows 展示行
     * @return true 表示应展示转科列
     */
    public boolean resolveShowTransferColumn(List<InpatientInOutDetailRowDto> rows) {
        // 空结果集：不展示转科列
        if (rows == null || rows.isEmpty()) {
            return false;
        }
        for (InpatientInOutDetailRowDto row : rows) {
            // 任一行已转科即打开动态列
            if (row != null && row.isTransferred()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按当前筛选全量源行合计住院天数（与明细列同口径：业务出院日优先、即进不计出）。
     *
     * @param sources 领域源行（含 encounterId/start/end）；可空
     * @return 天数合计；无有效天数时为 0
     */
    public long sumTotalInpatientDays(List<InpatientInOutDetailStayDaySourceQueryModel> sources) {
        // 无源行：合计 0
        if (sources == null || sources.isEmpty()) {
            return 0L;
        }
        List<Long> encounterIds = new ArrayList<>();
        Map<Long, LocalDateTime> endTimeByEncounter = new HashMap<>();
        for (InpatientInOutDetailStayDaySourceQueryModel source : sources) {
            // 跳过无效源行
            if (source == null || source.getEncounterId() == null) {
                continue;
            }
            encounterIds.add(source.getEncounterId());
            endTimeByEncounter.put(source.getEncounterId(), source.getEndTime());
        }
        // Pre：业务出院日批量（出院医嘱计划时间优先）
        Map<Long, LocalDateTime> businessDscgByEncounter =
            this.businessDischargeTimeResolver.mapByEncounterIds(encounterIds, endTimeByEncounter);
        long total = 0L;
        for (InpatientInOutDetailStayDaySourceQueryModel source : sources) {
            // 跳过无效源行
            if (source == null || source.getEncounterId() == null) {
                continue;
            }
            LocalDateTime businessEnd = source.getEndTime();
            // 有业务出院日则覆盖主档 end_time
            if (businessDscgByEncounter.containsKey(source.getEncounterId())) {
                businessEnd = businessDscgByEncounter.get(source.getEncounterId());
            }
            Integer days = InpatientStayDaysCalculator.calcDisplayStayDays(
                source.getStartTime(), businessEnd);
            // 算不出天数（无入院日）不计入合计
            if (days == null) {
                continue;
            }
            total = total + days.longValue();
        }
        return total;
    }

    /**
     * 写入入院/出院诊断：各取各的真源；没有就空，禁止互抄凑列。
     *
     * <p>入院：首页入院主诊 → 就诊入院分型；出院：首页出院主诊 → 就诊出院分型。
     * 一侧缺数据不拿另一侧顶上。</p>
     *
     * @param row                          展示行
     * @param encounterId                  就诊主键
     * @param homepageDiagnosisByEncounter 首页投影
     * @param encounterDiagnosisByEncounter 就诊诊断投影（已按分型拆开，无互抄）
     * @param conditionNameById            目录名册
     */
    private void applyDiagnosisTexts(
        InpatientInOutDetailRowDto row,
        Long encounterId,
        Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDiagnosisByEncounter,
        Map<Long, InpatientAdmissionDischargeDiagnosisQueryModel> encounterDiagnosisByEncounter,
        Map<Long, String> conditionNameById) {
        HomepageAdmissionDischargeDiagnosisQueryModel homepage = null;
        if (homepageDiagnosisByEncounter != null) {
            homepage = homepageDiagnosisByEncounter.get(encounterId);
        }
        InpatientAdmissionDischargeDiagnosisQueryModel encounterDx = null;
        if (encounterDiagnosisByEncounter != null) {
            encounterDx = encounterDiagnosisByEncounter.get(encounterId);
        }
        String admissionText = null;
        // 入院：仅首页入院 / 就诊入院分型
        if (homepage != null) {
            admissionText = StringUtils.trimToNull(homepage.getAdmissionDiagnosisText());
        }
        if (admissionText == null && encounterDx != null) {
            admissionText = this.resolveDiagnosisDisplayText(
                encounterDx.getAdmissionConditionDefinitionId(),
                encounterDx.getAdmissionDescription(),
                conditionNameById);
        }
        String dischargeText = null;
        // 出院：仅首页出院 / 就诊出院分型；无则空（不抄入院）
        if (homepage != null) {
            dischargeText = StringUtils.trimToNull(homepage.getDischargeDiagnosisText());
        }
        if (dischargeText == null && encounterDx != null) {
            dischargeText = this.resolveDiagnosisDisplayText(
                encounterDx.getDischargeConditionDefinitionId(),
                encounterDx.getDischargeDescription(),
                conditionNameById);
        }
        row.setAdmissionDiagnosisText(admissionText);
        row.setDischargeDiagnosisText(dischargeText);
    }

    /**
     * 收集本页诊断投影涉及的目录主键并批量解析名称。
     *
     * @param diagnosisByEncounter 入院/出院主诊投影
     * @return 目录 id → 名称
     */
    private Map<Long, String> mapConditionDefinitionNames(
        Map<Long, InpatientAdmissionDischargeDiagnosisQueryModel> diagnosisByEncounter) {
        Map<Long, String> nameById = new HashMap<>();
        // 无诊断投影：空名册
        if (diagnosisByEncounter == null || diagnosisByEncounter.isEmpty()) {
            return nameById;
        }
        LinkedHashSet<Long> definitionIds = new LinkedHashSet<>();
        for (InpatientAdmissionDischargeDiagnosisQueryModel diagnosis : diagnosisByEncounter.values()) {
            // 跳过空投影
            if (diagnosis == null) {
                continue;
            }
            if (diagnosis.getAdmissionConditionDefinitionId() != null) {
                definitionIds.add(diagnosis.getAdmissionConditionDefinitionId());
            }
            if (diagnosis.getDischargeConditionDefinitionId() != null) {
                definitionIds.add(diagnosis.getDischargeConditionDefinitionId());
            }
        }
        // 无目录主键：无需批量
        if (definitionIds.isEmpty()) {
            return nameById;
        }
        List<ConditionDefinitionBatchItemQueryModel> items =
            this.conditionDefinitionQueryService.getConditionDefinitionListByIds(new ArrayList<>(definitionIds));
        // 批量结果空：保留空 Map，后续回落描述
        if (items == null || items.isEmpty()) {
            return nameById;
        }
        for (ConditionDefinitionBatchItemQueryModel item : items) {
            // 跳过无效目录行
            if (item == null || item.getId() == null) {
                continue;
            }
            String name = StringUtils.trimToNull(item.getName());
            // 有名称才入名册
            if (name != null) {
                nameById.put(item.getId(), name);
            }
        }
        return nameById;
    }

    /**
     * 诊断展示文案：目录名优先，描述回落。
     *
     * @param conditionDefinitionId 目录主键
     * @param description           诊断行描述
     * @param conditionNameById     目录名册
     * @return 展示文案；皆空则 null
     */
    private String resolveDiagnosisDisplayText(
        Long conditionDefinitionId,
        String description,
        Map<Long, String> conditionNameById) {
        // 有目录名优先展示
        if (conditionDefinitionId != null && conditionNameById != null) {
            String name = conditionNameById.get(conditionDefinitionId);
            if (StringUtils.isNotEmpty(name)) {
                return name;
            }
        }
        return StringUtils.trimToNull(description);
    }

    /**
     * 解析住院费用占用展示值：无键或合计 0 → null。
     *
     * @param encounterId               就诊主键
     * @param inpatientFeeByEncounter   占用 Map
     * @return 展示金额；空则 null
     */
    private BigDecimal resolveInpatientFeeAmount(
        Long encounterId,
        Map<Long, BigDecimal> inpatientFeeByEncounter) {
        // 无就诊主键或无费用 Map → 空列
        if (encounterId == null || inpatientFeeByEncounter == null) {
            return null;
        }
        BigDecimal fee = inpatientFeeByEncounter.get(encounterId);
        // Map 缺键或金额空 → 空列
        if (fee == null) {
            return null;
        }
        // 合计 0 禁止写 0，与原已结费用空值口径一致
        if (fee.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return fee;
    }

    /**
     * 病房与床位合并展示：两边都有用 {@code -} 拼接；仅一侧则单侧；皆空则 null。
     *
     * @param houseName 病房名
     * @param bedName   床位名
     * @return 合并文案
     */
    private String buildHouseBedText(String houseName, String bedName) {
        String house = StringUtils.trimToNull(houseName);
        String bed = StringUtils.trimToNull(bedName);
        // 两边都有：病房-床位
        if (house != null && bed != null) {
            return house + "-" + bed;
        }
        // 仅病房
        if (house != null) {
            return house;
        }
        return bed;
    }

    /**
     * 收集非空位置主键。
     *
     * @param sink 目标集合
     * @param locationId 位置主键
     */
    private void collectLocationId(Set<Long> sink, Long locationId) {
        // 空 id 不入批量集合
        if (locationId != null) {
            sink.add(locationId);
        }
    }

    /**
     * 入院科室：优先最早病区挂靠科室；否则回落主档 organization_id。
     *
     * @param line 领域行
     * @param locationById 位置实体 Map
     * @return 入院科室 id；可空
     */
    private Long resolveAdmissionOrganizationId(
        InpatientInOutDetailReportLineQueryModel line,
        Map<Long, Location> locationById) {
        if (line.getAdmissionWardLocationId() != null) {
            Location admissionWard = locationById.get(line.getAdmissionWardLocationId());
            // 病区挂靠科室存在则用作入院科室展示
            if (admissionWard != null && admissionWard.getOrganizationId() != null) {
                return admissionWard.getOrganizationId();
            }
        }
        return line.getAdmissionOrganizationId();
    }

    /**
     * 转往文案：按转科后病区顺序拼接挂靠科室名（去重保序）；无名则跳过。
     *
     * @param transferWardIds 转科后病区 id
     * @param locationById 位置实体
     * @param organizationNameById 科室名
     * @return 拼接文案；无则 null
     */
    private String buildTransferTargetText(
        List<Long> transferWardIds,
        Map<Long, Location> locationById,
        Map<Long, String> organizationNameById) {
        // 无转科后病区 → 转往列空
        if (transferWardIds == null || transferWardIds.isEmpty()) {
            return null;
        }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (Long wardId : transferWardIds) {
            // 跳过空病区 id
            if (wardId == null) {
                continue;
            }
            Location ward = locationById.get(wardId);
            // 无病区实体则无法解析科室名
            if (ward == null || ward.getOrganizationId() == null) {
                continue;
            }
            String orgName = organizationNameById.get(ward.getOrganizationId());
            // 有科室名才入去重序列
            if (StringUtils.isNotEmpty(orgName)) {
                names.add(orgName);
            }
        }
        // 无任何可展示名 → 空列
        if (names.isEmpty()) {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        boolean first = true;
        for (String name : names) {
            // 多目标用顿号拼接
            if (!first) {
                builder.append('、');
            }
            builder.append(name);
            first = false;
        }
        return builder.toString();
    }

    /**
     * 性别枚举 code → 展示文案；未知回落原 code。
     *
     * @param genderEnum 性别 code
     * @return 展示文案
     */
    private String resolveGenderText(String genderEnum) {
        // 无性别码 → 空展示
        if (StringUtils.isEmpty(genderEnum)) {
            return null;
        }
        AdministrativeGender gender = EnumUtil.fromCode(AdministrativeGender.class, genderEnum);
        // 能解析枚举则用中文 display
        if (gender != null) {
            return gender.getDisplay();
        }
        return genderEnum;
    }

    /**
     * 主档住址全文：取地址值对象 {@code text}；无对象或空白则 null。
     *
     * @param address 患者主要地址值对象；可空
     * @return 住址展示文案；空则 null
     */
    private String resolveAddressText(Address address) {
        // 无地址对象 → 住址列空
        if (address == null) {
            return null;
        }
        return StringUtils.trimToNull(address.getText());
    }
}
