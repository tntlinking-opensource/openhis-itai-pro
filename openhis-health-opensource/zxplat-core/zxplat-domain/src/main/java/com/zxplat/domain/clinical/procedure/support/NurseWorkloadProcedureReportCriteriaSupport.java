/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.clinical.procedure.support;

import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.clinical.procedure.entity.Procedure;
import com.zxplat.domain.clinical.procedure.entity.ProcedurePerformer;
import com.zxplat.domain.clinical.procedure.queries.NurseWorkloadPageQuery;
import com.zxplat.domain.share.constants.ClinicalProcedureConstants;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.NurseWorkloadConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.EventStatus;
import com.zxplat.domain.share.enums.OrganizationClassification;
import com.zxplat.domain.share.utils.IdInQueryChunkSupport;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.framework.core.application.util.StringUtils;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 护士/医技诊疗执行工作量报表 Procedure 根规约：净 COMPLETED + 时间窗 + 可选主执行人收窄。
 *
 * <p>对冲规则与 {@link ProcedureNetExecutionFilterSupport} 一致：存在同表 CANCEL/ABORTED 且
 * {@code refund_id} 指向本行则剔除。汇总、页脚、明细分页<strong>必须</strong>共用本规约（禁止 Java/SQL 双轨）。</p>
 *
 * <p>门诊/住院域优先 {@code resolvedEncounterClassCode} + Encounter.class EXISTS，
 * <strong>禁止</strong>住院月窗预装数万 IMP id 再巨型 {@code encounter_id IN}。</p>
 *
 * <p>按 {@code ServiceRequest.org_id} 组织 class 区分护士（排除 TECH）与医技（仅 TECH）；
 * 与执行人角色无关——护士代执行的 TECH 项目仍走医技报表（AS-RPT-019）。</p>
 */
public final class NurseWorkloadProcedureReportCriteriaSupport {

    /** JPA 属性：记录时间（{@code cln_procedure.recorded_time}）。 */
    private static final String RECORDED_TIME = "recordedTime";

    /** JPA 属性：申请表物理名（{@code cln_procedure.request_table}）。 */
    private static final String REQUEST_TABLE = "requestTable";

    /**
     * 禁止实例化。
     */
    private NurseWorkloadProcedureReportCriteriaSupport() {
    }

    /**
     * 构建净 COMPLETED 执行记录规约（诊疗 {@code wkf_service_request} 锚点）。
     *
     * <p>默认排除 TECH 归属申请；医技报表写入
     * {@link NurseWorkloadConstants#SR_ORG_CLASS_MODE_ONLY_TECH} 后仅保留 TECH。</p>
     *
     * @param query 预解析 scope + 日期 + 可选人员收窄；无效时返回恒 false 规约
     * @return JPA 规约；{@code query} 为 null 时恒 false
     */
    public static Specification<Procedure> buildNetCompletedSpecification(NurseWorkloadPageQuery query) {
        return (root, criteriaQuery, cb) -> {
            if (query == null || query.getDateFrom() == null || query.getDateTo() == null) {
                return cb.disjunction();
            }
            boolean hasClassCode = !StringUtils.isEmpty(query.getResolvedEncounterClassCode());
            boolean hasScope = query.getResolvedEncounterScope() != null
                && !query.getResolvedEncounterScope().isEmpty();
            // Gate：须有 class EXISTS 或显式 scope；二者皆无则恒空（禁止无域全表扫）
            if (!hasClassCode && !hasScope) {
                return cb.disjunction();
            }
            // Gate：科室下无人员须空结果，禁止回落全院
            if (query.getPractitionerId() == null
                && query.getPractitionerIds() != null
                && query.getPractitionerIds().isEmpty()) {
                return cb.disjunction();
            }
            LocalDateTime recordedFrom = query.getDateFrom().atStartOfDay();
            LocalDateTime recordedTo = LocalDateTime.of(query.getDateTo(), LocalTime.of(23, 59, 59, 999_999_999));
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            predicates.add(cb.equal(root.get(FieldNameConstants.STATUS_ENUM), EventStatus.COMPLETED.getCode()));
            predicates.add(cb.equal(root.get(REQUEST_TABLE), TableNameConstants.WKF_SERVICE_REQUEST));
            predicates.add(cb.greaterThanOrEqualTo(root.get(RECORDED_TIME), recordedFrom));
            predicates.add(cb.lessThanOrEqualTo(root.get(RECORDED_TIME), recordedTo));
            // Pre：优先 class EXISTS（住院月窗禁巨型 IN）；无 class 时回落显式 scope IN
            if (hasClassCode) {
                predicates.add(buildEncounterClassExistsPredicate(
                    root, criteriaQuery, cb, query.getResolvedEncounterClassCode()));
            } else {
                predicates.add(buildEncounterScopePredicate(root, cb, query.getResolvedEncounterScope()));
            }
            predicates.add(buildNotOffsetByCancelPredicate(root, criteriaQuery, cb));
            // Pre：按 SR.org_id 组织 class 切开护士/医技（与执行人角色无关）
            predicates.add(buildServiceRequestOrgClassPredicate(root, criteriaQuery, cb, query));
            Predicate performerPredicate = buildAttributedPerformerPredicate(root, criteriaQuery, cb, query);
            if (performerPredicate != null) {
                predicates.add(performerPredicate);
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 构建药品执行净 COMPLETED 规约（{@code med_medication_request} 锚点）。
     *
     * <p>时间窗/就诊域/执行人收窄与诊疗同口径；<strong>不</strong>按 SR.org TECH 切片
     * （药品申请无医技执行科轴）。供护士/医技工作量「药品合计」独立块。</p>
     *
     * @param query 预解析 scope + 日期 + 可选人员收窄
     * @return JPA 规约；无效时恒 false
     */
    public static Specification<Procedure> buildNetCompletedMedicationSpecification(
        NurseWorkloadPageQuery query) {
        return (root, criteriaQuery, cb) -> {
            if (query == null || query.getDateFrom() == null || query.getDateTo() == null) {
                return cb.disjunction();
            }
            boolean hasClassCode = !StringUtils.isEmpty(query.getResolvedEncounterClassCode());
            boolean hasScope = query.getResolvedEncounterScope() != null
                && !query.getResolvedEncounterScope().isEmpty();
            // Gate：须有 class EXISTS 或显式 scope
            if (!hasClassCode && !hasScope) {
                return cb.disjunction();
            }
            // Gate：空岗池须空结果
            if (query.getPractitionerId() == null
                && query.getPractitionerIds() != null
                && query.getPractitionerIds().isEmpty()) {
                return cb.disjunction();
            }
            LocalDateTime recordedFrom = query.getDateFrom().atStartOfDay();
            LocalDateTime recordedTo = LocalDateTime.of(query.getDateTo(), LocalTime.of(23, 59, 59, 999_999_999));
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            predicates.add(cb.equal(root.get(FieldNameConstants.STATUS_ENUM), EventStatus.COMPLETED.getCode()));
            predicates.add(cb.equal(root.get(REQUEST_TABLE), TableNameConstants.MED_MEDICATION_REQUEST));
            predicates.add(cb.greaterThanOrEqualTo(root.get(RECORDED_TIME), recordedFrom));
            predicates.add(cb.lessThanOrEqualTo(root.get(RECORDED_TIME), recordedTo));
            if (hasClassCode) {
                predicates.add(buildEncounterClassExistsPredicate(
                    root, criteriaQuery, cb, query.getResolvedEncounterClassCode()));
            } else {
                predicates.add(buildEncounterScopePredicate(root, cb, query.getResolvedEncounterScope()));
            }
            predicates.add(buildNotOffsetByCancelPredicate(root, criteriaQuery, cb));
            Predicate performerPredicate = buildAttributedPerformerPredicate(root, criteriaQuery, cb, query);
            if (performerPredicate != null) {
                predicates.add(performerPredicate);
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 按 ServiceRequest.org_id 组织 class 收窄：护士排除 TECH，医技仅 TECH。
     *
     * <p>无匹配 SR（脏 request_id）→ 不计入任一侧。org_id 空：护士侧保留（划价等非 TECH 轴），医技侧剔除。</p>
     *
     * @param root          Procedure 根
     * @param criteriaQuery 外层查询
     * @param cb            CriteriaBuilder
     * @param query         含 {@code serviceRequestOrgClassMode}
     * @return EXISTS/NOT EXISTS 组合谓词
     */
    private static Predicate buildServiceRequestOrgClassPredicate(
        Root<Procedure> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        NurseWorkloadPageQuery query) {
        boolean onlyTech = NurseWorkloadConstants.SR_ORG_CLASS_MODE_ONLY_TECH.equals(
            query.getServiceRequestOrgClassMode());
        Subquery<Long> serviceRequestSubquery = criteriaQuery.subquery(Long.class);
        Root<ServiceRequest> serviceRequestRoot = serviceRequestSubquery.from(ServiceRequest.class);
        serviceRequestSubquery.select(serviceRequestRoot.get(FieldNameConstants.ID));
        List<Predicate> serviceRequestPredicates = new ArrayList<>();
        serviceRequestPredicates.add(cb.isFalse(serviceRequestRoot.get(FieldNameConstants.IS_DELETED)));
        serviceRequestPredicates.add(
            cb.equal(serviceRequestRoot.get(FieldNameConstants.ID), root.get(FieldNameConstants.REQUEST_ID)));
        if (onlyTech) {
            // 医技：SR.org_id 必须落在 TECH 组织
            serviceRequestPredicates.add(
                existsTechOrganizationForOrgId(
                    serviceRequestRoot.get(FieldNameConstants.ORG_ID), cb, criteriaQuery));
            // 已选工作科室：再按申请执行科室主键收窄（禁止用执行人岗池冒充）
            Collection<Long> serviceRequestOrganizationIds = query.getServiceRequestOrganizationIds();
            if (serviceRequestOrganizationIds != null) {
                if (serviceRequestOrganizationIds.isEmpty()) {
                    serviceRequestPredicates.add(cb.disjunction());
                } else {
                    serviceRequestPredicates.add(
                        serviceRequestRoot.get(FieldNameConstants.ORG_ID).in(serviceRequestOrganizationIds));
                }
            }
        } else {
            // 护士：SR.org_id 空或非 TECH（划价/护理等保留；TECH 项目整段剔除）
            serviceRequestPredicates.add(
                notExistsTechOrganizationForOrgId(
                    serviceRequestRoot.get(FieldNameConstants.ORG_ID), cb, criteriaQuery));
        }
        serviceRequestSubquery.where(serviceRequestPredicates.toArray(new Predicate[0]));
        return cb.exists(serviceRequestSubquery);
    }

    /**
     * 断言 orgId 对应组织是 TECH（orgId 空则假）。
     *
     * @param orgIdPath     ServiceRequest.orgId 路径
     * @param cb            CriteriaBuilder
     * @param owningQuery   外层查询
     * @return EXISTS TECH 组织谓词
     */
    private static Predicate existsTechOrganizationForOrgId(
        jakarta.persistence.criteria.Path<Long> orgIdPath,
        CriteriaBuilder cb,
        CriteriaQuery<?> owningQuery) {
        Subquery<Long> techOrgSubquery = owningQuery.subquery(Long.class);
        Root<Organization> organizationRoot = techOrgSubquery.from(Organization.class);
        techOrgSubquery.select(organizationRoot.get(FieldNameConstants.ID));
        techOrgSubquery.where(cb.and(
            cb.equal(organizationRoot.get(FieldNameConstants.ID), orgIdPath),
            cb.equal(organizationRoot.get(FieldNameConstants.CLASS_ENUM), OrganizationClassification.TECH),
            cb.isFalse(organizationRoot.get(FieldNameConstants.IS_DELETED))));
        return cb.and(cb.isNotNull(orgIdPath), cb.exists(techOrgSubquery));
    }

    /**
     * 断言 orgId 对应组织不是 TECH（orgId 空视为非 TECH，护士侧可保留）。
     *
     * @param orgIdPath     ServiceRequest.orgId 路径
     * @param cb            CriteriaBuilder
     * @param owningQuery   外层查询
     * @return NOT EXISTS TECH 组织谓词
     */
    private static Predicate notExistsTechOrganizationForOrgId(
        jakarta.persistence.criteria.Path<Long> orgIdPath,
        CriteriaBuilder cb,
        CriteriaQuery<?> owningQuery) {
        Subquery<Long> techOrgSubquery = owningQuery.subquery(Long.class);
        Root<Organization> organizationRoot = techOrgSubquery.from(Organization.class);
        techOrgSubquery.select(organizationRoot.get(FieldNameConstants.ID));
        techOrgSubquery.where(cb.and(
            cb.equal(organizationRoot.get(FieldNameConstants.ID), orgIdPath),
            cb.equal(organizationRoot.get(FieldNameConstants.CLASS_ENUM), OrganizationClassification.TECH),
            cb.isFalse(organizationRoot.get(FieldNameConstants.IS_DELETED))));
        return cb.or(cb.isNull(orgIdPath), cb.not(cb.exists(techOrgSubquery)));
    }

    /**
     * 就诊类别 EXISTS：{@code adm_encounter.id = procedure.encounter_id AND class_enum = ?}。
     *
     * <p>按执行行挂接就诊主键探测 AMB/IMP，避免把月窗相交的全部住院就诊 id 塞进 IN。</p>
     *
     * @param root               Procedure 根
     * @param criteriaQuery      外层查询
     * @param cb                 CriteriaBuilder
     * @param encounterClassCode AMB / IMP 存储码
     * @return EXISTS 谓词
     */
    private static Predicate buildEncounterClassExistsPredicate(
        Root<Procedure> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        String encounterClassCode) {
        Subquery<Long> encounterSubquery = criteriaQuery.subquery(Long.class);
        Root<Encounter> encounterRoot = encounterSubquery.from(Encounter.class);
        encounterSubquery.select(encounterRoot.get(FieldNameConstants.ID));
        encounterSubquery.where(
            cb.isFalse(encounterRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(encounterRoot.get(FieldNameConstants.ID), root.get(FieldNameConstants.ENCOUNTER_ID)),
            cb.equal(encounterRoot.get(FieldNameConstants.CLASS_ENUM), encounterClassCode));
        return cb.exists(encounterSubquery);
    }

    /**
     * 就诊 scope IN 谓词（超长按 {@link GeneralSharedConstants#ID_IN_QUERY_CHUNK_SIZE} 拆 OR）。
     *
     * <p>仅当未写 {@code resolvedEncounterClassCode} 时作为回落路径。</p>
     *
     * @param root           Procedure 根
     * @param cb             CriteriaBuilder
     * @param encounterScope 预解析就诊主键
     * @return encounter_id 命中谓词
     */
    private static Predicate buildEncounterScopePredicate(
        Root<Procedure> root,
        CriteriaBuilder cb,
        Collection<Long> encounterScope) {
        List<Long> encounterIds = IdInQueryChunkSupport.distinctNonNullIds(encounterScope);
        if (encounterIds.isEmpty()) {
            return cb.disjunction();
        }
        int chunkSize = GeneralSharedConstants.ID_IN_QUERY_CHUNK_SIZE;
        if (encounterIds.size() <= chunkSize) {
            return root.get(FieldNameConstants.ENCOUNTER_ID).in(encounterIds);
        }
        List<Predicate> chunkPredicates = new ArrayList<>();
        for (int fromIndex = 0; fromIndex < encounterIds.size(); fromIndex += chunkSize) {
            int toIndex = Math.min(fromIndex + chunkSize, encounterIds.size());
            chunkPredicates.add(root.get(FieldNameConstants.ENCOUNTER_ID).in(encounterIds.subList(fromIndex, toIndex)));
        }
        return cb.or(chunkPredicates.toArray(new Predicate[0]));
    }

    /**
     * 净 COMPLETED：不存在同表 CANCEL/ABORTED 且 refund_id 指向本行的对冲行。
     *
     * @param root          COMPLETED 根
     * @param criteriaQuery 外层查询
     * @param cb            CriteriaBuilder
     * @return NOT EXISTS 谓词
     */
    private static Predicate buildNotOffsetByCancelPredicate(
        Root<Procedure> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb) {
        Subquery<Long> cancelSubquery = criteriaQuery.subquery(Long.class);
        Root<Procedure> cancelRoot = cancelSubquery.from(Procedure.class);
        cancelSubquery.select(cancelRoot.get(FieldNameConstants.ID));
        List<Predicate> cancelPredicates = new ArrayList<>();
        cancelPredicates.add(cb.isFalse(cancelRoot.get(FieldNameConstants.IS_DELETED)));
        cancelPredicates.add(cb.equal(cancelRoot.get(REQUEST_TABLE), root.get(REQUEST_TABLE)));
        cancelPredicates.add(cb.equal(cancelRoot.get(FieldNameConstants.REFUND_ID), root.get(FieldNameConstants.ID)));
        Predicate cancelStatus = cb.or(
            cb.equal(cancelRoot.get(FieldNameConstants.STATUS_ENUM), EventStatus.CANCEL.getCode()),
            cb.equal(
                cancelRoot.get(FieldNameConstants.STATUS_ENUM),
                GeneralSharedConstants.EVENT_STATUS_LEGACY_ABORTED_CODE));
        cancelPredicates.add(cancelStatus);
        cancelSubquery.where(cancelPredicates.toArray(new Predicate[0]));
        return cb.not(cb.exists(cancelSubquery));
    }

    /**
     * 主执行人收窄（PRIMARY 优先，否则首条执行人；与 {@code mapPrimaryPractitionerIdByProcedureIds} 同口径）。
     *
     * <p>有护士集合时优先 {@code procedure.id IN (SELECT procedure_id FROM performer WHERE
     * practitioner_id IN (…) AND function=PRIMARY)}，走执行人侧索引，避免逐行相关 EXISTS 拖垮住院月窗。</p>
     *
     * @param root          Procedure 根
     * @param criteriaQuery 外层查询
     * @param cb            CriteriaBuilder
     * @param query         护士筛选；未设护士时返回 null（不过滤）
     * @return 执行人谓词；无护士筛选时 null
     */
    private static Predicate buildAttributedPerformerPredicate(
        Root<Procedure> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        NurseWorkloadPageQuery query) {
        if (query.getPractitionerId() == null && query.getPractitionerIds() == null) {
            return null;
        }
        Set<Long> allowedPractitionerIds = resolveAllowedPractitionerIds(query);
        if (allowedPractitionerIds.isEmpty()) {
            return cb.disjunction();
        }
        // Pre：PRIMARY 命中 → procedure_id IN 子查询（执行人侧 practitioner_id 索引）
        Subquery<Long> primaryProcedureIdSubquery = criteriaQuery.subquery(Long.class);
        Root<ProcedurePerformer> primaryRoot = primaryProcedureIdSubquery.from(ProcedurePerformer.class);
        primaryProcedureIdSubquery.select(primaryRoot.get("procedureId")).distinct(true);
        primaryProcedureIdSubquery.where(
            cb.isFalse(primaryRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(
                primaryRoot.get("functionCode"),
                ClinicalProcedureConstants.PROCEDURE_PERFORMER_FUNCTION_PRIMARY),
            primaryRoot.get("practitionerId").in(allowedPractitionerIds));
        Predicate primaryHit = root.get(FieldNameConstants.ID).in(primaryProcedureIdSubquery);
        // Pre：无 PRIMARY 时回落首条执行人（相关 EXISTS，命中面远小于 PRIMARY）
        Subquery<Long> anyPrimarySubquery = criteriaQuery.subquery(Long.class);
        Root<ProcedurePerformer> anyPrimaryRoot = anyPrimarySubquery.from(ProcedurePerformer.class);
        anyPrimarySubquery.select(anyPrimaryRoot.get(FieldNameConstants.ID));
        anyPrimarySubquery.where(
            cb.isFalse(anyPrimaryRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(anyPrimaryRoot.get("procedureId"), root.get(FieldNameConstants.ID)),
            cb.equal(
                anyPrimaryRoot.get("functionCode"),
                ClinicalProcedureConstants.PROCEDURE_PERFORMER_FUNCTION_PRIMARY));
        Subquery<Long> minPerformerIdSubquery = criteriaQuery.subquery(Long.class);
        Root<ProcedurePerformer> minPerformerRoot = minPerformerIdSubquery.from(ProcedurePerformer.class);
        minPerformerIdSubquery.select(cb.min(minPerformerRoot.get(FieldNameConstants.ID)));
        minPerformerIdSubquery.where(
            cb.isFalse(minPerformerRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(minPerformerRoot.get("procedureId"), root.get(FieldNameConstants.ID)));
        Subquery<Long> fallbackSubquery = criteriaQuery.subquery(Long.class);
        Root<ProcedurePerformer> fallbackRoot = fallbackSubquery.from(ProcedurePerformer.class);
        fallbackSubquery.select(fallbackRoot.get(FieldNameConstants.ID));
        fallbackSubquery.where(
            cb.isFalse(fallbackRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(fallbackRoot.get("procedureId"), root.get(FieldNameConstants.ID)),
            fallbackRoot.get("practitionerId").in(allowedPractitionerIds),
            cb.equal(fallbackRoot.get(FieldNameConstants.ID), minPerformerIdSubquery));
        Predicate noPrimary = cb.not(cb.exists(anyPrimarySubquery));
        Predicate fallbackHit = cb.exists(fallbackSubquery);
        return cb.or(primaryHit, cb.and(noPrimary, fallbackHit));
    }

    /**
     * 解析允许计入的护士主键集合（单护士优先；否则科室护士集合）。
     *
     * @param query 护士工作量查询
     * @return 非空允许集合；无收窄时空集
     */
    private static Set<Long> resolveAllowedPractitionerIds(NurseWorkloadPageQuery query) {
        if (query.getPractitionerId() != null) {
            return Collections.singleton(query.getPractitionerId());
        }
        Set<Long> allowed = new HashSet<>();
        if (query.getPractitionerIds() != null) {
            for (Long practitionerId : query.getPractitionerIds()) {
                if (practitionerId != null) {
                    allowed.add(practitionerId);
                }
            }
        }
        return allowed;
    }
}
