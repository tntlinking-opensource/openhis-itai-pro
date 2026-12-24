/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.clinical.allergyintolerance.support;

import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.clinical.allergyintolerance.entity.AllergyIntolerance;
import com.zxplat.domain.clinical.allergyintolerance.queries.SkinTestRecordReportPageQuery;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.SkinTestRecordReportConstants;
import com.zxplat.domain.share.enums.AllergyRecordType;
import com.zxplat.domain.share.utils.IdInQueryChunkSupport;
import com.zxplat.framework.core.application.util.StringUtils;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 皮试记录报表（AS-RPT-017）过敏根规约：皮试来源 + 时间窗 + 可选 AMB/IMP EXISTS + 阴阳性 + 关键字 scope。
 *
 * <p>门诊/住院域优先 Encounter.class EXISTS，禁止月窗预装数万就诊 id 再巨型 {@code encounter_id IN}。</p>
 */
public final class SkinTestRecordReportCriteriaSupport {

    /**
     * 禁止实例化。
     */
    private SkinTestRecordReportCriteriaSupport() {
    }

    /**
     * 构建皮试记录报表明细规约。
     *
     * @param query 预解析筛选；日期缺失时返回恒 false
     * @return JPA 规约
     */
    public static Specification<AllergyIntolerance> buildSpecification(SkinTestRecordReportPageQuery query) {
        return (root, criteriaQuery, cb) -> {
            // Gate：时间窗缺失禁止全表扫
            if (query == null || query.getDateFrom() == null || query.getDateTo() == null) {
                return cb.disjunction();
            }
            // Gate：关键字两臂皆已解析且均无命中 → 空结果
            if (isKeywordScopeEmptyHit(query)) {
                return cb.disjunction();
            }
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            predicates.add(buildSkinTestSourcePredicate(root, cb));
            predicates.add(cb.greaterThanOrEqualTo(
                root.get(FieldNameConstants.RECORDED_DATE), query.getDateFrom()));
            predicates.add(cb.lessThanOrEqualTo(
                root.get(FieldNameConstants.RECORDED_DATE), query.getDateTo()));
            // Pre：可选 AMB/IMP EXISTS
            Predicate classPredicate = buildEncounterClassPredicate(root, criteriaQuery, cb, query);
            if (classPredicate != null) {
                predicates.add(classPredicate);
            }
            // Pre：可选阴阳性
            Predicate clinicalPredicate = buildClinicalStatusPredicate(root, cb, query);
            if (clinicalPredicate != null) {
                predicates.add(clinicalPredicate);
            }
            // Pre：可选关键字 patient OR encounter
            Predicate keywordPredicate = buildKeywordScopePredicate(root, cb, query);
            if (keywordPredicate != null) {
                predicates.add(keywordPredicate);
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 关键字预解析两臂均非 null 且皆空列表时视为无命中。
     *
     * @param query 分页查询
     * @return true 表示应直接空页
     */
    private static boolean isKeywordScopeEmptyHit(SkinTestRecordReportPageQuery query) {
        boolean patientArmApplied = query.getResolvedPatientIds() != null;
        boolean encounterArmApplied = query.getResolvedEncounterIds() != null;
        // 未进入关键字模式
        if (!patientArmApplied && !encounterArmApplied) {
            return false;
        }
        boolean patientEmpty = !patientArmApplied || query.getResolvedPatientIds().isEmpty();
        boolean encounterEmpty = !encounterArmApplied || query.getResolvedEncounterIds().isEmpty();
        // 两臂皆无命中
        if (patientEmpty && encounterEmpty) {
            return true;
        }
        return false;
    }

    /**
     * 皮试来源：显式 skin_test，或历史空类型且绑了申请（对齐实体 {@code isSkinTestRecord}）。
     *
     * @param root 过敏根
     * @param cb   CriteriaBuilder
     * @return 皮试来源谓词
     */
    private static Predicate buildSkinTestSourcePredicate(Root<AllergyIntolerance> root, CriteriaBuilder cb) {
        Predicate explicitSkinTest = cb.equal(
            root.get(FieldNameConstants.TYPE_ENUM), AllergyRecordType.SKIN_TEST.getCode());
        Predicate legacySkinTest = cb.and(
            cb.or(
                cb.isNull(root.get(FieldNameConstants.TYPE_ENUM)),
                cb.equal(root.get(FieldNameConstants.TYPE_ENUM), "")),
            cb.isNotNull(root.get(FieldNameConstants.REQUEST_ID)));
        return cb.or(explicitSkinTest, legacySkinTest);
    }

    /**
     * 就诊类别 EXISTS；ALL/空则不收窄。
     *
     * @param root          过敏根
     * @param criteriaQuery 外层查询
     * @param cb            CriteriaBuilder
     * @param query         分页入参
     * @return EXISTS 谓词；不收窄时 null
     */
    private static Predicate buildEncounterClassPredicate(
        Root<AllergyIntolerance> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        SkinTestRecordReportPageQuery query) {
        String classCode = query.getResolvedEncounterClassCode();
        // ALL / 空：不按就诊类过滤
        if (StringUtils.isEmpty(classCode)
            || SkinTestRecordReportConstants.ENCOUNTER_SCOPE_ALL.equals(classCode)) {
            return null;
        }
        Subquery<Long> encounterSubquery = criteriaQuery.subquery(Long.class);
        Root<Encounter> encounterRoot = encounterSubquery.from(Encounter.class);
        encounterSubquery.select(encounterRoot.get(FieldNameConstants.ID));
        encounterSubquery.where(
            cb.isFalse(encounterRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(encounterRoot.get(FieldNameConstants.ID), root.get(FieldNameConstants.ENCOUNTER_ID)),
            cb.equal(encounterRoot.get(FieldNameConstants.CLASS_ENUM), classCode));
        return cb.exists(encounterSubquery);
    }

    /**
     * 阴阳性 clinical_status；ALL/空则不收窄。
     *
     * @param root  过敏根
     * @param cb    CriteriaBuilder
     * @param query 分页入参
     * @return 等值谓词；不收窄时 null
     */
    private static Predicate buildClinicalStatusPredicate(
        Root<AllergyIntolerance> root,
        CriteriaBuilder cb,
        SkinTestRecordReportPageQuery query) {
        String clinicalStatus = query.getClinicalStatusEnum();
        // ALL / 空：不按阴阳性过滤
        if (StringUtils.isEmpty(clinicalStatus)
            || SkinTestRecordReportConstants.CLINICAL_STATUS_ALL.equals(clinicalStatus)) {
            return null;
        }
        return cb.equal(root.get(FieldNameConstants.CLINICAL_STATUS_ENUM), clinicalStatus);
    }

    /**
     * 关键字 scope：patient_id IN ∪ encounter_id IN（OR）；未进入关键字模式返回 null。
     *
     * @param root  过敏根
     * @param cb    CriteriaBuilder
     * @param query 分页入参
     * @return OR 谓词或 null
     */
    private static Predicate buildKeywordScopePredicate(
        Root<AllergyIntolerance> root,
        CriteriaBuilder cb,
        SkinTestRecordReportPageQuery query) {
        boolean patientArmApplied = query.getResolvedPatientIds() != null;
        boolean encounterArmApplied = query.getResolvedEncounterIds() != null;
        // 未进入关键字模式
        if (!patientArmApplied && !encounterArmApplied) {
            return null;
        }
        List<Predicate> orPredicates = new ArrayList<>();
        // 患者臂有命中
        if (patientArmApplied && !query.getResolvedPatientIds().isEmpty()) {
            orPredicates.add(buildIdInPredicate(
                root, cb, FieldNameConstants.PATIENT_ID, query.getResolvedPatientIds()));
        }
        // 就诊业务号臂有命中
        if (encounterArmApplied && !query.getResolvedEncounterIds().isEmpty()) {
            orPredicates.add(buildIdInPredicate(
                root, cb, FieldNameConstants.ENCOUNTER_ID, query.getResolvedEncounterIds()));
        }
        // 两臂皆空已在 Gate 拦截；此处兜底恒 false
        if (orPredicates.isEmpty()) {
            return cb.disjunction();
        }
        return cb.or(orPredicates.toArray(new Predicate[0]));
    }

    /**
     * 主键 IN 谓词（超长按块拆 OR）。
     *
     * @param root      过敏根
     * @param cb        CriteriaBuilder
     * @param fieldName JPA 属性名
     * @param ids       主键集合
     * @return IN 谓词
     */
    private static Predicate buildIdInPredicate(
        Root<AllergyIntolerance> root,
        CriteriaBuilder cb,
        String fieldName,
        Collection<Long> ids) {
        List<Long> distinctIds = IdInQueryChunkSupport.distinctNonNullIds(ids);
        if (distinctIds.isEmpty()) {
            return cb.disjunction();
        }
        int chunkSize = GeneralSharedConstants.ID_IN_QUERY_CHUNK_SIZE;
        if (distinctIds.size() <= chunkSize) {
            return root.get(fieldName).in(distinctIds);
        }
        List<Predicate> chunkPredicates = new ArrayList<>();
        for (int fromIndex = 0; fromIndex < distinctIds.size(); fromIndex += chunkSize) {
            int toIndex = Math.min(fromIndex + chunkSize, distinctIds.size());
            chunkPredicates.add(root.get(fieldName).in(distinctIds.subList(fromIndex, toIndex)));
        }
        return cb.or(chunkPredicates.toArray(new Predicate[0]));
    }
}
