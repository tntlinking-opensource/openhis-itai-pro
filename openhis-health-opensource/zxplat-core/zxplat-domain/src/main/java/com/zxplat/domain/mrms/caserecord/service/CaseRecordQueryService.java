/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.mrms.caserecord.service;

import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.entity.HomepageDiagnosis;
import com.zxplat.domain.mrms.caserecord.queries.CaseRecordPageQuery;
import com.zxplat.domain.mrms.caserecord.queries.CaseRecordUploadPageQuery;
import com.zxplat.domain.mrms.caserecord.queries.model.CaseRecordListItemQueryModel;
import com.zxplat.domain.mrms.caserecord.queries.model.HomepageAdmissionDischargeDiagnosisQueryModel;
import com.zxplat.domain.mrms.caserecord.repository.CaseRecordRepository;
import com.zxplat.domain.mrms.caserecord.repository.HomepageDiagnosisRepository;
import com.zxplat.domain.share.constants.MrmsConstants;
import com.zxplat.domain.share.constants.MrmsSettleUploadFlags;
import com.zxplat.domain.share.enums.CaseRecordStatus;
import com.zxplat.domain.share.enums.ChsUploadStatus;
import com.zxplat.domain.share.enums.HomepageDiagType;
import com.zxplat.domain.share.utils.EnumUtil;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 病案主档读侧查询服务（不写库）。
 *
 * <p>仅注入本聚合 {@link CaseRecordRepository} / {@link HomepageDiagnosisRepository}；条件下推 DB，禁止内存分页。</p>
 *
 * <p>聚合边界：仅本聚合主档与首页诊断子表。</p>
 */
@Service
@RequiredArgsConstructor
public class CaseRecordQueryService {

    private final CaseRecordRepository caseRecordRepository;

    /** 首页诊断子表（入院/出院主诊名称批量）。 */
    private final HomepageDiagnosisRepository homepageDiagnosisRepository;

    /**
     * 住院自动提交归档：按就诊集合筛出仍为草稿的病案主档。
     *
     * <p>仅本聚合；调用方须控制 {@code encounterIds} 体量（自动提交回看窗口内）。</p>
     *
     * @param tenantId     租户；空则返回空列表
     * @param encounterIds 就诊主键集合；空则返回空列表
     * @return 状态为 {@link CaseRecordStatus#DRAFT} 的未删除主档
     */
    public List<CaseRecord> listDraftByEncounterIds(Long tenantId, Collection<Long> encounterIds) {
        if (tenantId == null || encounterIds == null || encounterIds.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> idSet = new LinkedHashSet<>();
        for (Long encounterId : encounterIds) {
            // 跳过空主键
            if (encounterId != null) {
                idSet.add(encounterId);
            }
        }
        if (idSet.isEmpty()) {
            return Collections.emptyList();
        }
        List<CaseRecord> records =
                caseRecordRepository.findByTenantIdAndEncounterIdInAndIsDeletedFalse(tenantId, idSet);
        List<CaseRecord> drafts = new ArrayList<>();
        for (CaseRecord record : records) {
            // 仅草稿可自动提交归档审批
            if (record != null && record.getStatusEnum() == CaseRecordStatus.DRAFT) {
                drafts.add(record);
            }
        }
        return drafts;
    }

    /**
     * 按租户 + 就诊主键集合批量映射主档（仅本聚合 {@link CaseRecordRepository}）。
     *
     * <p>用于首页列表以住院就诊为数据源时 left join 回填病案号/状态/上传态；无档就诊不出现在 Map。</p>
     *
     * @param tenantId     租户
     * @param encounterIds 就诊主键集合；空则返回空 Map
     * @return encounterId → 未删除主档
     */
    public Map<Long, CaseRecord> mapByEncounterIds(Long tenantId, Collection<Long> encounterIds) {
        if (tenantId == null || encounterIds == null || encounterIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> idSet = new LinkedHashSet<>();
        for (Long encounterId : encounterIds) {
            // 跳过空主键，避免 IN 含 null
            if (encounterId != null) {
                idSet.add(encounterId);
            }
        }
        if (idSet.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CaseRecord> records =
                caseRecordRepository.findByTenantIdAndEncounterIdInAndIsDeletedFalse(tenantId, idSet);
        Map<Long, CaseRecord> result = new HashMap<>(records.size());
        for (CaseRecord record : records) {
            // 同就诊多档理论上不应出现；后写覆盖前写，便于排查脏数据
            if (record != null && record.getEncounterId() != null) {
                result.put(record.getEncounterId(), record);
            }
        }
        return result;
    }

    /**
     * 批量映射就诊 → 病案首页入院/出院主诊断名称。
     *
     * <p>消费方：AS-RPT-010 入出明细诊断列；病案首页 / 住院病例查询列表「出院诊断」列
     * （仅取出院侧 {@code dischargeDiagnosisText}，禁止入院诊断互抄）。</p>
     *
     * <p>入院优先 {@link HomepageDiagType#ADMISSION_MAIN}，无则 {@link HomepageDiagType#ADMISSION_OTHER}；
     * 出院优先 {@link HomepageDiagType#DISCHARGE_MAIN}，无则 {@link HomepageDiagType#DISCHARGE_OTHER}。
     * 同类型内按 {@code sort_no}/id 取首条有名称行。无主档或两侧皆空则不含该键。</p>
     *
     * @param encounterIds 就诊主键集合
     * @return encounterId → 首页入出院主诊名称
     */
    public Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> mapHomepageAdmissionDischargeDiagnosisByEncounterIds(
            Collection<Long> encounterIds) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            return Collections.emptyMap();
        }
        LinkedHashSet<Long> unique = new LinkedHashSet<>();
        for (Long encounterId : encounterIds) {
            // 跳过空主键
            if (encounterId != null) {
                unique.add(encounterId);
            }
        }
        if (unique.isEmpty()) {
            return Collections.emptyMap();
        }
        List<CaseRecord> records = this.caseRecordRepository.findByEncounterIdInAndIsDeletedFalse(unique);
        // 无任何主档：整批空
        if (records == null || records.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, CaseRecord> recordByEncounter = new HashMap<>();
        LinkedHashSet<Long> caseRecordIds = new LinkedHashSet<>();
        for (CaseRecord record : records) {
            if (record == null || record.getId() == null || record.getEncounterId() == null) {
                continue;
            }
            recordByEncounter.put(record.getEncounterId(), record);
            caseRecordIds.add(record.getId());
        }
        if (caseRecordIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<HomepageDiagnosis> diagnosisRows =
                this.homepageDiagnosisRepository.findByCaseRecordIdInAndIsDeletedFalse(caseRecordIds);
        Map<Long, List<HomepageDiagnosis>> rowsByCaseRecord = new HashMap<>();
        // 按主档分组首页诊断行
        if (diagnosisRows != null) {
            for (HomepageDiagnosis row : diagnosisRows) {
                if (row == null || row.getCaseRecordId() == null) {
                    continue;
                }
                // 软删行仓储已排除；再防空类型
                if (trimToNull(row.getDiagTypeCode()) == null) {
                    continue;
                }
                rowsByCaseRecord
                        .computeIfAbsent(row.getCaseRecordId(), ignored -> new ArrayList<>())
                        .add(row);
            }
        }
        Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> out = new HashMap<>(unique.size() * 2);
        for (Long encounterId : unique) {
            CaseRecord record = recordByEncounter.get(encounterId);
            // 无主档：跳过
            if (record == null) {
                continue;
            }
            List<HomepageDiagnosis> rows = rowsByCaseRecord.get(record.getId());
            String admissionText = this.pickHomepageDiagnosisName(
                    rows,
                    HomepageDiagType.ADMISSION_MAIN.getCode(),
                    HomepageDiagType.ADMISSION_OTHER.getCode());
            String dischargeText = this.pickHomepageDiagnosisName(
                    rows,
                    HomepageDiagType.DISCHARGE_MAIN.getCode(),
                    HomepageDiagType.DISCHARGE_OTHER.getCode());
            // 两侧皆空：不占 Map（由应用层回落就诊诊断）
            if (admissionText == null && dischargeText == null) {
                continue;
            }
            HomepageAdmissionDischargeDiagnosisQueryModel model =
                    new HomepageAdmissionDischargeDiagnosisQueryModel();
            model.setEncounterId(encounterId);
            model.setCaseRecordId(record.getId());
            model.setAdmissionDiagnosisText(admissionText);
            model.setDischargeDiagnosisText(dischargeText);
            out.put(encounterId, model);
        }
        return out;
    }

    /**
     * 从首页诊断行中挑选主类型名称，无则回落其他类型首条有名称行。
     *
     * @param rows           同一主档诊断行；可空
     * @param primaryType    优先类型 code（主诊）
     * @param fallbackType   回落类型 code（其他诊）
     * @return 诊断名称；无则 null
     */
    private String pickHomepageDiagnosisName(
            List<HomepageDiagnosis> rows,
            String primaryType,
            String fallbackType) {
        // 无行：空
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        String primary = this.firstHomepageDiagnosisNameByType(rows, primaryType);
        // 主诊有名则用主诊
        if (primary != null) {
            return primary;
        }
        return this.firstHomepageDiagnosisNameByType(rows, fallbackType);
    }

    /**
     * 指定类型下按 sort_no/id 取首条非空诊断名。
     *
     * @param rows     诊断行
     * @param typeCode 首页诊断类型 code
     * @return 名称；无则 null
     */
    private String firstHomepageDiagnosisNameByType(List<HomepageDiagnosis> rows, String typeCode) {
        List<HomepageDiagnosis> matched = new ArrayList<>();
        for (HomepageDiagnosis row : rows) {
            // 类型不匹配则跳过
            if (row == null || !typeCode.equals(trimToNull(row.getDiagTypeCode()))) {
                continue;
            }
            matched.add(row);
        }
        if (matched.isEmpty()) {
            return null;
        }
        matched.sort(Comparator
                .comparing(HomepageDiagnosis::getSortNo, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(HomepageDiagnosis::getId, Comparator.nullsLast(Comparator.naturalOrder())));
        for (HomepageDiagnosis row : matched) {
            String name = trimToNull(row.getDiagName());
            // 有名称才返回
            if (name != null) {
                return name;
            }
        }
        return null;
    }

    /**
     * 分页检索病案列表，返回列表行 QueryModel（含列表冗余摘要字段）。
     *
     * @param query 租户、关键字、状态、科室、入/出院区间、出院标记、4401 上传状态等过滤条件
     * @param pageable 分页与排序（由应用层传入）
     * @return 分页 QueryModel
     */
    public Page<CaseRecordListItemQueryModel> queryPage(CaseRecordPageQuery query, Pageable pageable) {
        Specification<CaseRecord> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));
            predicates.add(cb.equal(root.get("tenantId"), query.getTenantId()));
            String kw = trimToNull(query.getKeyword());
            // 关键字：姓名/住院号/病案号/证件号任一模糊匹配
            if (kw != null) {
                String pattern = "%" + kw.toLowerCase() + "%";
                Predicate nameLike = cb.like(cb.lower(root.get("psnName")), pattern);
                Predicate iptLike = cb.like(cb.lower(root.get("iptNo")), pattern);
                Predicate medLike = cb.like(cb.lower(root.get("medcasno")), pattern);
                Predicate certLike = cb.like(cb.lower(root.get("certno")), pattern);
                predicates.add(cb.or(nameLike, iptLike, medLike, certLike));
            }
            List<CaseRecordStatus> statuses = normalizeStatusCodes(query.getStatusCode(), query.getStatusCodes());
            // 状态过滤：单值 eq / 多值 in
            if (!statuses.isEmpty()) {
                if (statuses.size() == 1) {
                    predicates.add(cb.equal(root.get("statusEnum"), statuses.get(0)));
                } else {
                    predicates.add(root.get("statusEnum").in(statuses));
                }
            }
            String dept = trimToNull(query.getAdmCatyName());
            // 入院科室精确匹配
            if (dept != null) {
                predicates.add(cb.equal(root.get("admCatyName"), dept));
            }
            // 主治医师过滤
            if (query.getAttendingPractitionerId() != null) {
                predicates.add(cb.equal(root.get("atddrPractitionerId"), query.getAttendingPractitionerId()));
            }
            // 入院日起（含当日，主档冗余 adm_time）
            if (query.getAdmFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("admTime"), query.getAdmFrom()));
            }
            // 入院日止（含当日）
            if (query.getAdmTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("admTime"), query.getAdmTo()));
            }
            // 出院日起（含当日）
            if (query.getDscgFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dscgTime"), query.getDscgFrom()));
            }
            // 出院日止（含当日）
            if (query.getDscgTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dscgTime"), query.getDscgTo()));
            }
            String dischargedCode = trimToNull(query.getDischargedCode());
            // 是否出院：LIST_FLAG_YES=dscg_time 非空；LIST_FLAG_NO=空
            if (MrmsConstants.LIST_FLAG_YES.equals(dischargedCode)) {
                predicates.add(cb.isNotNull(root.get("dscgTime")));
            } else if (MrmsConstants.LIST_FLAG_NO.equals(dischargedCode)) {
                predicates.add(cb.isNull(root.get("dscgTime")));
            }
            String uploadFilter = trimToNull(query.getChsUploadStatusCode());
            // 4401 上传状态：LIST_STATUS_CODE_NONE=未上传（null/空串）；其余精确匹配
            if (uploadFilter != null) {
                if (MrmsConstants.LIST_STATUS_CODE_NONE.equals(uploadFilter)) {
                    Predicate nullStatus = cb.isNull(root.get("chsUploadStatusCode"));
                    Predicate emptyStatus = cb.equal(root.get("chsUploadStatusCode"), "");
                    predicates.add(cb.or(nullStatus, emptyStatus));
                } else {
                    predicates.add(cb.equal(root.get("chsUploadStatusCode"), uploadFilter));
                }
            }
            // 结算上传：与首页工作台 matchesSettleUploadStatus 同口径，必须下推后再分页
            this.appendHomepageSettleUploadStatusFilter(
                    predicates, cb, root, query.getSettleUploadStatus());
            // 是否结算：按就诊 status_enum 子查询下推（禁止先分页再内存滤）
            this.appendEncounterStatusEnumInFilter(
                    predicates, cq, cb, root, query.getEncounterStatusEnumIn());
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return caseRecordRepository.findAll(spec, pageable).map(this::toListItemQueryModel);
    }

    /**
     * 待归档审批分页：强制 status=PENDING_ARCHIVE（DM-MRMS-001 §6.3）。
     *
     * <p>复用 {@link #queryPage} 条件装配；调用方仍可传关键字/科室/出院日等。</p>
     *
     * @param query 列表查询入参（status 字段会被覆盖为 PENDING_ARCHIVE）
     * @param pageable 分页排序
     * @return 待审病案列表
     */
    public Page<CaseRecordListItemQueryModel> pageForArchiveApproval(
            CaseRecordPageQuery query, Pageable pageable) {
        // Gate：待审列表固定状态，忽略调用方传入的其他 status 以免混入草稿/已归档
        CaseRecordPageQuery pendingQuery = query;
        if (pendingQuery == null) {
            pendingQuery = new CaseRecordPageQuery();
        }
        pendingQuery.setStatusCode(CaseRecordStatus.PENDING_ARCHIVE.getCode());
        pendingQuery.setStatusCodes(null);
        return queryPage(pendingQuery, pageable);
    }

    /**
     * 病案实体 → 列表项读模型。
     *
     * @param record 病案聚合根
     * @return 列表读模型
     */
    private CaseRecordListItemQueryModel toListItemQueryModel(CaseRecord record) {
        CaseRecordListItemQueryModel model = new CaseRecordListItemQueryModel();
        model.setId(record.getId());
        model.setEncounterId(record.getEncounterId());
        // 患者主键：上传态/质控主档分页也须带回，否则前端「更多」临床入口缺 patientId
        model.setPatientId(record.getPatientId());
        model.setMedcasno(record.getMedcasno());
        model.setPsnName(record.getPsnName());
        model.setIptNo(record.getIptNo());
        model.setGendCode(record.getGendCode());
        model.setCertno(record.getCertno());
        model.setAdmTime(record.getAdmTime());
        model.setDscgTime(record.getDscgTime());
        model.setAdmCatyName(record.getAdmCatyName());
        model.setDscgCatyName(record.getDscgCatyName());
        model.setChfdrName(record.getChfdrName());
        model.setMainDiagName(record.getMainDiagName());
        model.setStatusCode(record.getStatusCode());
        model.setUpdatedBy(record.getUpdatedBy());
        model.setChsUploadStatusCode(record.getChsUploadStatusCode());
        model.setSettleUploadStatusCode(record.getSettleUploadStatusCode());
        return model;
    }

    /**
     * 将单状态或多状态入参归一为枚举列表；非法 code 静默忽略。
     *
     * @param statusCode  单状态 code；多状态为空时回落使用
     * @param statusCodes 多状态 code 列表，优先
     * @return 去重后的合法状态枚举列表，可能为空
     */
    private List<CaseRecordStatus> normalizeStatusCodes(String statusCode, List<String> statusCodes) {
        List<CaseRecordStatus> normalized = new ArrayList<>();
        if (statusCodes != null) {
            for (String code : statusCodes) {
                CaseRecordStatus status = EnumUtil.fromCode(CaseRecordStatus.class, trimToNull(code));
                // 合法 code 去重入列表，非法 code 静默忽略
                if (status != null && !normalized.contains(status)) {
                    normalized.add(status);
                }
            }
        }
        // 多状态为空时回落单状态入参
        if (normalized.isEmpty()) {
            CaseRecordStatus single = EnumUtil.fromCode(CaseRecordStatus.class, trimToNull(statusCode));
            if (single != null) {
                normalized.add(single);
            }
        }
        return normalized;
    }

    /**
     * 医保办上报台分页：按交易号分流 4401（归档+CHS 态）与 4101A/4102（结算上传标志）。
     *
     * @param query 租户、交易号、上传状态、出院区间、关键字
     * @param pageable 分页排序
     * @return 病案主档分页
     */
    public Page<CaseRecord> queryUploadPage(CaseRecordUploadPageQuery query, Pageable pageable) {
        Specification<CaseRecord> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));
            predicates.add(cb.equal(root.get("tenantId"), query.getTenantId()));
            String infno = trimToNull(query.getInfno());
            boolean homepage4401 = "4401".equals(infno);
            // 4401：仅已归档可上报；结算清单不要求归档
            if (homepage4401) {
                predicates.add(cb.equal(root.get("statusEnum"), CaseRecordStatus.ARCHIVED));
                this.appendChsUploadStatusFilter(predicates, cb, root, query.getUploadStatusCode());
            } else {
                this.appendSettleUploadStatusFilter(predicates, cb, root, query.getUploadStatusCode(), infno);
            }
            // 出院时间窗口
            if (query.getDscgTimeFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dscgTime"), query.getDscgTimeFrom()));
            }
            if (query.getDscgTimeTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dscgTime"), query.getDscgTimeTo()));
            }
            String kw = trimToNull(query.getKeyword());
            // 关键字：姓名 / 住院号 / 病案号
            if (kw != null) {
                String pattern = "%" + kw.toLowerCase() + "%";
                Predicate nameLike = cb.like(cb.lower(root.get("psnName")), pattern);
                Predicate iptLike = cb.like(cb.lower(root.get("iptNo")), pattern);
                Predicate medLike = cb.like(cb.lower(root.get("medcasno")), pattern);
                predicates.add(cb.or(nameLike, iptLike, medLike));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return caseRecordRepository.findAll(spec, pageable);
    }

    /**
     * 首页工作台结算上传筛选下推（none/0/1/2；与列表 Tag 口径一致）。
     *
     * @param predicates 谓词累加
     * @param cb CriteriaBuilder
     * @param root 病案根
     * @param settleUploadFilter 前端 settleUploadStatus；空不过滤
     */
    private void appendHomepageSettleUploadStatusFilter(
            List<Predicate> predicates,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            Root<CaseRecord> root,
            String settleUploadFilter) {
        String filter = trimToNull(settleUploadFilter);
        if (filter == null) {
            return;
        }
        // none/0：未上传（null、空串或显式 MrmsSettleUploadFlags.NONE）
        if (MrmsConstants.LIST_STATUS_CODE_NONE.equals(filter) || MrmsSettleUploadFlags.NONE.equals(filter)) {
            Predicate flagNull = cb.isNull(root.get("settleUploadStatusCode"));
            Predicate flagEmpty = cb.equal(root.get("settleUploadStatusCode"), "");
            Predicate flagNone = cb.equal(root.get("settleUploadStatusCode"), MrmsSettleUploadFlags.NONE);
            predicates.add(cb.or(flagNull, flagEmpty, flagNone));
            return;
        }
        // 1/2 等：精确匹配主档冗余码
        predicates.add(cb.equal(root.get("settleUploadStatusCode"), filter));
    }

    /**
     * 按就诊 status_enum IN 子查询下推（是否结算等）。
     *
     * @param predicates 谓词累加
     * @param cq 外层 CriteriaQuery
     * @param cb CriteriaBuilder
     * @param root 病案根
     * @param statusEnumIn 就诊状态 code；空不过滤
     */
    private void appendEncounterStatusEnumInFilter(
            List<Predicate> predicates,
            jakarta.persistence.criteria.CriteriaQuery<?> cq,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            Root<CaseRecord> root,
            List<String> statusEnumIn) {
        if (statusEnumIn == null || statusEnumIn.isEmpty()) {
            return;
        }
        // 矛盾条件（交集为空）时直接无命中，避免误查全表
        Subquery<Long> encounterIds = cq.subquery(Long.class);
        Root<Encounter> encounterRoot = encounterIds.from(Encounter.class);
        encounterIds.select(encounterRoot.get("id"));
        encounterIds.where(
                cb.equal(encounterRoot.get("isDeleted"), false),
                encounterRoot.get("statusEnum").in(statusEnumIn));
        predicates.add(root.get("encounterId").in(encounterIds));
    }

    /**
     * 4401 CHS 上传状态条件下推。
     *
     * @param predicates 谓词累加
     * @param cb CriteriaBuilder
     * @param root 根实体
     * @param uploadFilter 状态 code；空不过滤
     */
    private void appendChsUploadStatusFilter(
            List<Predicate> predicates,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            jakarta.persistence.criteria.Root<CaseRecord> root,
            String uploadFilter) {
        String filter = trimToNull(uploadFilter);
        if (filter == null) {
            return;
        }
        if (ChsUploadStatus.PENDING.getCode().equals(filter)) {
            // pending：未传/待传/失败可重试
            Predicate nullStatus = cb.isNull(root.get("chsUploadStatusCode"));
            Predicate pending = cb.equal(root.get("chsUploadStatusCode"), ChsUploadStatus.PENDING.getCode());
            Predicate failed = cb.equal(root.get("chsUploadStatusCode"), ChsUploadStatus.FAILED.getCode());
            predicates.add(cb.or(nullStatus, pending, failed));
            return;
        }
        if (MrmsConstants.LIST_STATUS_CODE_NONE.equals(filter)) {
            Predicate nullStatus = cb.isNull(root.get("chsUploadStatusCode"));
            Predicate emptyStatus = cb.equal(root.get("chsUploadStatusCode"), "");
            predicates.add(cb.or(nullStatus, emptyStatus));
            return;
        }
        predicates.add(cb.equal(root.get("chsUploadStatusCode"), filter));
    }

    /**
     * 4101A/4102 结算上传标志条件下推（对齐运维台 none/failed/success/pending）。
     *
     * @param predicates 谓词累加
     * @param cb CriteriaBuilder
     * @param root 根实体
     * @param uploadFilter 前端状态 code；空不过滤
     * @param infno 交易号；4102 时 success 仅已提交
     */
    private void appendSettleUploadStatusFilter(
            List<Predicate> predicates,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            jakarta.persistence.criteria.Root<CaseRecord> root,
            String uploadFilter,
            String infno) {
        String filter = trimToNull(uploadFilter);
        if (filter == null) {
            return;
        }
        Predicate flagNull = cb.isNull(root.get("settleUploadStatusCode"));
        Predicate flagEmpty = cb.equal(root.get("settleUploadStatusCode"), "");
        Predicate flagNone = cb.equal(root.get("settleUploadStatusCode"), MrmsSettleUploadFlags.NONE);
        Predicate notUploaded = cb.or(flagNull, flagEmpty, flagNone);
        Predicate uploaded = cb.equal(root.get("settleUploadStatusCode"), MrmsSettleUploadFlags.UPLOADED);
        Predicate committed = cb.equal(root.get("settleUploadStatusCode"), MrmsSettleUploadFlags.COMMITTED);
        Predicate hasError = cb.and(
                cb.isNotNull(root.get("settleUploadError")),
                cb.notEqual(root.get("settleUploadError"), ""));
        if (MrmsConstants.LIST_STATUS_CODE_NONE.equals(filter)) {
            // 未上传且无失败摘要
            predicates.add(cb.and(notUploaded, cb.not(hasError)));
            return;
        }
        if (ChsUploadStatus.FAILED.getCode().equals(filter)) {
            // 有失败摘要（无论当前标志，便于补传排查）
            predicates.add(hasError);
            return;
        }
        if (ChsUploadStatus.SUCCESS.getCode().equals(filter)) {
            // 4102：仅已正式提交；4101A/全部：已传或已提交
            if ("4102".equals(infno)) {
                predicates.add(committed);
            } else {
                predicates.add(cb.or(uploaded, committed));
            }
            return;
        }
        if (ChsUploadStatus.PENDING.getCode().equals(filter)) {
            // 待传：未上传，或 4102 场景下已传未提交
            if ("4102".equals(infno)) {
                predicates.add(uploaded);
            } else {
                predicates.add(cb.and(notUploaded, cb.not(hasError)));
            }
            return;
        }
        // 精确匹配 0/1/2
        predicates.add(cb.equal(root.get("settleUploadStatusCode"), filter));
    }

    /**
     * 按租户 + 病案号精确查未删除主档。
     *
     * @param tenantId 租户
     * @param medcasno 院内病案号
     * @return 主档；未命中 empty
     */
    public Optional<CaseRecord> findOptionalByMedcasno(Long tenantId, String medcasno) {
        String no = trimToNull(medcasno);
        if (tenantId == null || no == null) {
            return Optional.empty();
        }
        return caseRecordRepository.findByTenantIdAndMedcasnoAndIsDeletedFalse(tenantId, no);
    }

}
