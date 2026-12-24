/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.diagnosis.support;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.domain.administration.encounter.queries.model.EncounterDiagnosisQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.clinical.conditiondefinition.queries.model.DoctorStationConditionDefinitionRowModel;
import com.zxplat.domain.clinical.conditiondefinition.service.ConditionDefinitionQueryService;
import com.zxplat.domain.share.constants.DoctorStationDiagnosisConstants;
import com.zxplat.domain.share.constants.DoctorStationTcmConstants;
import com.zxplat.domain.share.utils.TcmDiagnosisPresentationUtil;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * IF-DOR-06A 患者历史分支：就诊诊断行反查中医病证组，合并为快捷树候选行（不经 Condition）。
 */
@Component
@RequiredArgsConstructor
public class PatientHistoryCommonDiagnosisAssembler {

    private final EncounterQueryService encounterQueryService;
    private final ConditionDefinitionQueryService conditionDefinitionQueryService;

    /**
     * 装配患者历史常用诊断候选（西医按定义去重；中医按组去重，允许仅病或仅证）。
     *
     * @param patientId 患者主键
     * @return 历史候选行；无历史时返回空列表
     */
    public List<PatientHistoryCommonDiagnosisRow> assemble(Long patientId) {
        // Gate：无患者主键时不查库，避免全表扫描
        if (patientId == null) {
            return List.of();
        }
        List<Long> encounterIds = this.encounterQueryService.listEncounterIdsByPatientIds(List.of(patientId));
        if (encounterIds.isEmpty()) {
            return List.of();
        }
        List<EncounterDiagnosisQueryModel> allAssociations = new ArrayList<>();
        for (Long encounterId : encounterIds) {
            allAssociations.addAll(this.encounterQueryService.listEncounterDiagnoses(encounterId));
        }
        if (allAssociations.isEmpty()) {
            return List.of();
        }
        allAssociations.sort(Comparator
            .comparing(EncounterDiagnosisQueryModel::getEncounterId, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(EncounterDiagnosisQueryModel::getRank, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(EncounterDiagnosisQueryModel::getDiagnosisId, Comparator.nullsLast(Comparator.naturalOrder())));
        Map<String, List<EncounterDiagnosisQueryModel>> membersByEncounterGroup = new HashMap<>();
        for (EncounterDiagnosisQueryModel association : allAssociations) {
            if (!Boolean.TRUE.equals(association.getTcmFlag())) {
                continue;
            }
            if (StringUtils.isEmpty(association.getTcmSyndromeGroup())) {
                continue;
            }
            if (association.getEncounterId() == null) {
                continue;
            }
            String groupKey = this.buildEncounterGroupKey(
                association.getEncounterId(), association.getTcmSyndromeGroup());
            List<EncounterDiagnosisQueryModel> bucket = membersByEncounterGroup.get(groupKey);
            if (bucket == null) {
                bucket = new ArrayList<>();
                membersByEncounterGroup.put(groupKey, bucket);
            }
            bucket.add(association);
        }
        Set<String> processedEncounterGroups = new HashSet<>();
        Set<String> processedTcmPairs = new LinkedHashSet<>();
        Set<Long> processedWesternDefinitionIds = new LinkedHashSet<>();
        List<PatientHistoryCommonDiagnosisRow> rows = new ArrayList<>();
        for (EncounterDiagnosisQueryModel association : allAssociations) {
            if (Boolean.TRUE.equals(association.getTcmFlag())
                && StringUtils.isNotEmpty(association.getTcmSyndromeGroup())
                && association.getEncounterId() != null) {
                String encounterGroupKey = this.buildEncounterGroupKey(
                    association.getEncounterId(), association.getTcmSyndromeGroup());
                if (processedEncounterGroups.contains(encounterGroupKey)) {
                    continue;
                }
                List<EncounterDiagnosisQueryModel> members = membersByEncounterGroup.get(encounterGroupKey);
                PatientHistoryCommonDiagnosisRow merged = this.buildTcmGroupRow(members, association.getTcmSyndromeGroup());
                if (merged != null) {
                    processedEncounterGroups.add(encounterGroupKey);
                    String pairKey = String.valueOf(merged.getConditionDefinitionId())
                        + "|" + String.valueOf(merged.getSyndromeDefinitionId());
                    if (processedTcmPairs.add(pairKey)) {
                        rows.add(merged);
                    }
                    continue;
                }
            }
            if (association.getConditionDefinitionId() == null || Boolean.TRUE.equals(association.getTcmFlag())) {
                continue;
            }
            if (processedWesternDefinitionIds.add(association.getConditionDefinitionId())) {
                PatientHistoryCommonDiagnosisRow western = this.buildWesternRow(association.getConditionDefinitionId());
                if (western != null) {
                    rows.add(western);
                }
            }
        }
        return rows;
    }

    /**
     * 就诊内中医病证组去重键：就诊 id + 组号（trim 后拼接）。
     *
     * @param encounterId      就诊主键
     * @param tcmSyndromeGroup 中医证候组号
     * @return 组内唯一键
     */
    private String buildEncounterGroupKey(Long encounterId, String tcmSyndromeGroup) {
        return encounterId + "|" + tcmSyndromeGroup.trim();
    }

    /**
     * 西医单行：按 conditionDefinitionId 加载活跃目录并投影历史树行。
     *
     * @param definitionId 诊断定义主键
     * @return 历史诊断行；目录不存在时 null
     */
    private PatientHistoryCommonDiagnosisRow buildWesternRow(Long definitionId) {
        List<DoctorStationConditionDefinitionRowModel> definitions =
            this.conditionDefinitionQueryService.listActiveDoctorStationRowsByIds(List.of(definitionId));
        if (definitions.isEmpty()) {
            return null;
        }
        DoctorStationConditionDefinitionRowModel definition = definitions.get(0);
        PatientHistoryCommonDiagnosisRow row = new PatientHistoryCommonDiagnosisRow();
        row.setConditionDefinitionId(definition.getId());
        row.setConditionCode(definition.getConditionCode());
        row.setConditionDefinitionName(definition.getName());
        row.setDiagnosisKind(DoctorStationDiagnosisConstants.resolveDiagnosisKindFromSource(definition.getSourceEnum()));
        row.setSourceEnumCode(definition.getSourceEnum());
        row.setSourceEnum(this.tryParseInt(definition.getSourceEnum()));
        row.setYbNo(definition.getYbNo());
        return row;
    }

    /**
     * 中医病证合并行：同组内解析病名与证候定义，允许仅病或仅证。
     *
     * @param members          同就诊同组号下的诊断成员
     * @param tcmSyndromeGroup 证候组号（展示用）
     * @return 合并后的 TCM 行；两侧目录都解析不到时 null
     */
    private PatientHistoryCommonDiagnosisRow buildTcmGroupRow(
        List<EncounterDiagnosisQueryModel> members,
        String tcmSyndromeGroup) {
        if (members == null || members.isEmpty()) {
            return null;
        }
        List<Long> definitionIds = new ArrayList<>();
        for (EncounterDiagnosisQueryModel member : members) {
            if (member.getConditionDefinitionId() != null) {
                definitionIds.add(member.getConditionDefinitionId());
            }
        }
        if (definitionIds.isEmpty()) {
            return null;
        }
        Map<Long, DoctorStationConditionDefinitionRowModel> definitionById = new HashMap<>();
        for (DoctorStationConditionDefinitionRowModel definition
            : this.conditionDefinitionQueryService.listActiveDoctorStationRowsByIds(definitionIds)) {
            definitionById.put(definition.getId(), definition);
        }
        DoctorStationConditionDefinitionRowModel diseaseDefinition = null;
        DoctorStationConditionDefinitionRowModel syndromeDefinition = null;
        for (EncounterDiagnosisQueryModel member : members) {
            if (member.getConditionDefinitionId() == null) {
                continue;
            }
            DoctorStationConditionDefinitionRowModel definition = definitionById.get(member.getConditionDefinitionId());
            if (definition == null) {
                continue;
            }
            if (DoctorStationTcmConstants.TCM_SOURCE_DISEASE.equals(definition.getSourceEnum())) {
                diseaseDefinition = definition;
            }
            if (DoctorStationTcmConstants.TCM_SOURCE_SYNDROME.equals(definition.getSourceEnum())) {
                syndromeDefinition = definition;
            }
        }
        if (diseaseDefinition == null && syndromeDefinition == null) {
            return null;
        }
        PatientHistoryCommonDiagnosisRow row = new PatientHistoryCommonDiagnosisRow();
        if (diseaseDefinition != null) {
            row.setConditionDefinitionId(diseaseDefinition.getId());
            row.setConditionCode(diseaseDefinition.getConditionCode());
            row.setSourceEnumCode(diseaseDefinition.getSourceEnum());
            row.setSourceEnum(this.tryParseInt(diseaseDefinition.getSourceEnum()));
            row.setYbNo(diseaseDefinition.getYbNo());
        } else {
            if (syndromeDefinition == null) {
                return null;
            }
            row.setConditionDefinitionId(syndromeDefinition.getId());
            row.setConditionCode(syndromeDefinition.getConditionCode());
            row.setSourceEnumCode(syndromeDefinition.getSourceEnum());
            row.setSourceEnum(this.tryParseInt(syndromeDefinition.getSourceEnum()));
            row.setYbNo(syndromeDefinition.getYbNo());
        }
        if (diseaseDefinition != null && syndromeDefinition != null) {
            row.setSyndromeDefinitionId(syndromeDefinition.getId());
        }
        String diseaseName = null;
        if (diseaseDefinition != null) {
            diseaseName = diseaseDefinition.getName();
        }
        String syndromeName = null;
        if (syndromeDefinition != null) {
            syndromeName = syndromeDefinition.getName();
        }
        row.setConditionDefinitionName(TcmDiagnosisPresentationUtil.formatGroupDisplayName(
            diseaseName, syndromeName));
        row.setDiagnosisKind(DoctorStationDiagnosisConstants.DIAGNOSIS_KIND_TAG_TCM);
        row.setTcmSyndromeGroup(trimToNull(tcmSyndromeGroup));
        return row;
    }

    /**
     * 将纯数字 source_enum 字符串解析为 Integer；含非数字或溢出时返回 null。
     *
     * @param raw 目录 source_enum 原值
     * @return 解析结果；不可解析时 null
     */
    private Integer tryParseInt(String raw) {
        if (StringUtils.isEmpty(raw)) {
            return null;
        }
        String trimmed = raw.trim();
        for (int i = 0; i < trimmed.length(); i++) {
            if (!Character.isDigit(trimmed.charAt(i))) {
                return null;
            }
        }
        try {
            return Integer.valueOf(trimmed);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
