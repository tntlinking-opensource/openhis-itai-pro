/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.devicedispense.support;

import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.clinical.procedure.queries.NurseWorkloadPageQuery;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.NurseWorkloadConstants;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.OrganizationClassification;
import com.zxplat.domain.share.utils.IdInQueryChunkSupport;
import com.zxplat.domain.workflow.devicedispense.entity.DeviceDispense;
import com.zxplat.framework.core.application.util.StringUtils;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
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
 * 护士/医技耗材使用量报表 DeviceDispense 根规约：状态 + 业务时间窗 + 归属人员收窄 + 发放房 TECH 轴。
 *
 * <p>业务时间与归属规则对齐 {@code DeviceDispenseQueryService#resolveNurseConsumableBusinessTime}
 * / {@code resolveNurseConsumableAttributedPractitionerId}。汇总、页脚、明细分页<strong>必须</strong>共用本规约。</p>
 *
 * <p>门诊/住院域优先 {@code resolvedEncounterClassCode} + Encounter.class EXISTS，
 * <strong>禁止</strong>住院月窗预装数万 IMP id 再巨型 {@code encounter_id IN}。</p>
 *
 * <p>发放房挂靠科室（或父科）class=TECH 时：护士报表排除、医技报表仅保留
 * （与 {@code serviceRequestOrgClassMode} 同切，对齐医技站可见性轴）。</p>
 */
public final class NurseWorkloadDeviceDispenseReportCriteriaSupport {

    /** JPA 属性：备药时间。 */
    private static final String PREPARE_TIME = "prepareTime";

    /** JPA 属性：发药时间。 */
    private static final String DISPENSE_TIME = "dispenseTime";

    /** JPA 属性：备药人。 */
    private static final String PREPARER_ID = "preparerId";

    /** JPA 属性：发药执行人。 */
    private static final String PERFORMER_ID = "performerId";

    /**
     * 禁止实例化。
     */
    private NurseWorkloadDeviceDispenseReportCriteriaSupport() {
    }

    /**
     * 构建护士耗材候选发放规约。
     *
     * @param query 预解析 scope + 日期 + 扣库开关 + 可选护士收窄
     * @return JPA 规约；无效 scope 时恒 false
     */
    public static Specification<DeviceDispense> buildCandidateSpecification(NurseWorkloadPageQuery query) {
        return (root, criteriaQuery, cb) -> {
            if (query == null || query.getDateFrom() == null || query.getDateTo() == null) {
                return cb.disjunction();
            }
            boolean hasClassCode = !StringUtils.isEmpty(query.getResolvedEncounterClassCode());
            boolean hasScope = query.getResolvedEncounterScope() != null
                && !query.getResolvedEncounterScope().isEmpty();
            // Gate：须有 class EXISTS 或显式 scope；二者皆无则恒空
            if (!hasClassCode && !hasScope) {
                return cb.disjunction();
            }
            // Gate：科室/总览岗池为空须空结果，禁止回落全院
            if (query.getPractitionerId() == null
                && query.getPractitionerIds() != null
                && query.getPractitionerIds().isEmpty()) {
                return cb.disjunction();
            }
            LocalDateTime windowFrom = query.getDateFrom().atStartOfDay();
            LocalDateTime windowTo = LocalDateTime.of(query.getDateTo(), LocalTime.of(23, 59, 59, 999_999_999));
            Boolean deductEnabled = query.getDeviceAutoInventoryDeductEnabled();
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            predicates.add(cb.equal(
                root.get(FieldNameConstants.STATUS_ENUM),
                resolveIncludedStatusCode(deductEnabled)));
            // Pre：优先 class EXISTS；无 class 时回落显式 scope IN
            if (hasClassCode) {
                predicates.add(buildEncounterClassExistsPredicate(
                    root, criteriaQuery, cb, query.getResolvedEncounterClassCode()));
            } else {
                predicates.add(buildEncounterScopePredicate(root, cb, query.getResolvedEncounterScope()));
            }
            Expression<LocalDateTime> businessTime = resolveBusinessTimeExpression(root, cb, deductEnabled);
            predicates.add(cb.isNotNull(businessTime));
            predicates.add(cb.greaterThanOrEqualTo(businessTime, windowFrom));
            predicates.add(cb.lessThanOrEqualTo(businessTime, windowTo));
            Predicate performerPredicate = buildAttributedPractitionerPredicate(root, cb, query, deductEnabled);
            if (performerPredicate != null) {
                predicates.add(performerPredicate);
            }
            // Pre：按发放房挂靠科 TECH 轴切开护士/医技（与 SR.org 切片同 mode）
            predicates.add(buildDispenseLocationOrgClassPredicate(root, criteriaQuery, cb, query));
            // Pre：医技已选工作科室 → 再按发放房挂靠本级/父级收窄（禁止用工号岗池冒充）
            Predicate locationOrgIdsPredicate =
                buildDispenseLocationOrganizationIdsPredicate(root, criteriaQuery, cb, query);
            if (locationOrgIdsPredicate != null) {
                predicates.add(locationOrgIdsPredicate);
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 发放房挂靠科室本级或父级命中指定 TECH 工作科室集合。
     *
     * @param root          DeviceDispense 根
     * @param criteriaQuery 外层查询
     * @param cb            CriteriaBuilder
     * @param query         含 {@code deviceDispenseLocationOrganizationIds}
     * @return 谓词；未指定集合时 {@code null}
     */
    private static Predicate buildDispenseLocationOrganizationIdsPredicate(
        Root<DeviceDispense> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        NurseWorkloadPageQuery query) {
        if (query.getDeviceDispenseLocationOrganizationIds() == null) {
            return null;
        }
        Set<Long> organizationIds = new HashSet<>();
        for (Long organizationId : query.getDeviceDispenseLocationOrganizationIds()) {
            if (organizationId != null) {
                organizationIds.add(organizationId);
            }
        }
        if (organizationIds.isEmpty()) {
            return cb.disjunction();
        }
        Subquery<Long> locationOrgSubquery = criteriaQuery.subquery(Long.class);
        Root<Location> locationRoot = locationOrgSubquery.from(Location.class);
        Root<Organization> organizationRoot = locationOrgSubquery.from(Organization.class);
        locationOrgSubquery.select(locationRoot.get(FieldNameConstants.ID));
        locationOrgSubquery.where(cb.and(
            cb.equal(locationRoot.get(FieldNameConstants.ID), root.get(FieldNameConstants.LOCATION_ID)),
            cb.isFalse(locationRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(
                locationRoot.get(FieldNameConstants.ORGANIZATION_ID),
                organizationRoot.get(FieldNameConstants.ID)),
            cb.isFalse(organizationRoot.get(FieldNameConstants.IS_DELETED)),
            cb.or(
                organizationRoot.get(FieldNameConstants.ID).in(organizationIds),
                organizationRoot.get(FieldNameConstants.PARENT_ID).in(organizationIds))));
        return cb.and(
            cb.isNotNull(root.get(FieldNameConstants.LOCATION_ID)),
            cb.exists(locationOrgSubquery));
    }

    /**
     * 按发放房 location 挂靠科室（或父科）class 收窄：护士排除 TECH，医技仅 TECH。
     *
     * <p>location_id 空：护士侧保留（兼容历史无库位行）；医技侧剔除。</p>
     *
     * @param root          DeviceDispense 根
     * @param criteriaQuery 外层查询
     * @param cb            CriteriaBuilder
     * @param query         含 {@code serviceRequestOrgClassMode}
     * @return TECH 轴谓词
     */
    private static Predicate buildDispenseLocationOrgClassPredicate(
        Root<DeviceDispense> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        NurseWorkloadPageQuery query) {
        boolean onlyTech = NurseWorkloadConstants.SR_ORG_CLASS_MODE_ONLY_TECH.equals(
            query.getServiceRequestOrgClassMode());
        if (onlyTech) {
            // 医技：发放房挂靠（或父科）必须为 TECH
            return existsTechOrganizationForDispenseLocation(
                root.get(FieldNameConstants.LOCATION_ID), cb, criteriaQuery);
        }
        // 护士：发放房非 TECH（空库位视为非 TECH）
        return notExistsTechOrganizationForDispenseLocation(
            root.get(FieldNameConstants.LOCATION_ID), cb, criteriaQuery);
    }

    /**
     * 断言发放房挂靠科室（或父科）是 TECH（location 空则假）。
     *
     * @param locationIdPath location_id 路径
     * @param cb             CriteriaBuilder
     * @param owningQuery    外层查询
     * @return EXISTS TECH 谓词
     */
    private static Predicate existsTechOrganizationForDispenseLocation(
        jakarta.persistence.criteria.Path<Long> locationIdPath,
        CriteriaBuilder cb,
        CriteriaQuery<?> owningQuery) {
        Subquery<Long> techLocSubquery = owningQuery.subquery(Long.class);
        Root<Location> locationRoot = techLocSubquery.from(Location.class);
        Root<Organization> organizationRoot = techLocSubquery.from(Organization.class);
        Root<Organization> parentOrganizationRoot = techLocSubquery.from(Organization.class);
        techLocSubquery.select(locationRoot.get(FieldNameConstants.ID));
        techLocSubquery.where(cb.and(
            cb.equal(locationRoot.get(FieldNameConstants.ID), locationIdPath),
            cb.isFalse(locationRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(locationRoot.get(FieldNameConstants.ORGANIZATION_ID), organizationRoot.get(FieldNameConstants.ID)),
            cb.isFalse(organizationRoot.get(FieldNameConstants.IS_DELETED)),
            orgSelfOrParentIsTech(cb, organizationRoot, parentOrganizationRoot)));
        return cb.and(cb.isNotNull(locationIdPath), cb.exists(techLocSubquery));
    }

    /**
     * 断言发放房挂靠科室（或父科）不是 TECH（location 空视为非 TECH）。
     *
     * @param locationIdPath location_id 路径
     * @param cb             CriteriaBuilder
     * @param owningQuery    外层查询
     * @return NOT EXISTS TECH 谓词
     */
    private static Predicate notExistsTechOrganizationForDispenseLocation(
        jakarta.persistence.criteria.Path<Long> locationIdPath,
        CriteriaBuilder cb,
        CriteriaQuery<?> owningQuery) {
        Subquery<Long> techLocSubquery = owningQuery.subquery(Long.class);
        Root<Location> locationRoot = techLocSubquery.from(Location.class);
        Root<Organization> organizationRoot = techLocSubquery.from(Organization.class);
        Root<Organization> parentOrganizationRoot = techLocSubquery.from(Organization.class);
        techLocSubquery.select(locationRoot.get(FieldNameConstants.ID));
        techLocSubquery.where(cb.and(
            cb.equal(locationRoot.get(FieldNameConstants.ID), locationIdPath),
            cb.isFalse(locationRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(locationRoot.get(FieldNameConstants.ORGANIZATION_ID), organizationRoot.get(FieldNameConstants.ID)),
            cb.isFalse(organizationRoot.get(FieldNameConstants.IS_DELETED)),
            orgSelfOrParentIsTech(cb, organizationRoot, parentOrganizationRoot)));
        return cb.or(cb.isNull(locationIdPath), cb.not(cb.exists(techLocSubquery)));
    }

    /**
     * 组织自身 class=TECH，或父组织 class=TECH。
     *
     * @param cb                      CriteriaBuilder
     * @param organizationRoot        挂靠科室
     * @param parentOrganizationRoot  父组织根
     * @return TECH 轴谓词
     */
    private static Predicate orgSelfOrParentIsTech(
        CriteriaBuilder cb,
        Root<Organization> organizationRoot,
        Root<Organization> parentOrganizationRoot) {
        Predicate selfTech = cb.equal(
            organizationRoot.get(FieldNameConstants.CLASS_ENUM), OrganizationClassification.TECH);
        Predicate parentTech = cb.and(
            cb.equal(
                organizationRoot.get(FieldNameConstants.PARENT_ID),
                parentOrganizationRoot.get(FieldNameConstants.ID)),
            cb.isFalse(parentOrganizationRoot.get(FieldNameConstants.IS_DELETED)),
            cb.equal(
                parentOrganizationRoot.get(FieldNameConstants.CLASS_ENUM),
                OrganizationClassification.TECH));
        return cb.or(selfTech, parentTech);
    }

    /**
     * 就诊类别 EXISTS：发放行 encounter_id 挂接 AMB/IMP。
     *
     * @param root               DeviceDispense 根
     * @param criteriaQuery      外层查询
     * @param cb                 CriteriaBuilder
     * @param encounterClassCode AMB / IMP
     * @return EXISTS 谓词
     */
    private static Predicate buildEncounterClassExistsPredicate(
        Root<DeviceDispense> root,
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
     * 解析业务时间表达式（扣库开：dispense_time 优先，否则 prepare_time；关：prepare_time）。
     *
     * @param root           DeviceDispense 根
     * @param cb             CriteriaBuilder
     * @param deductEnabled  扣库开关
     * @return 业务时间表达式
     */
    public static Expression<LocalDateTime> resolveBusinessTimeExpression(
        Root<DeviceDispense> root,
        CriteriaBuilder cb,
        Boolean deductEnabled) {
        if (Boolean.TRUE.equals(deductEnabled)) {
            return cb.coalesce(root.get(DISPENSE_TIME), root.get(PREPARE_TIME));
        }
        return root.get(PREPARE_TIME);
    }

    /**
     * 解析纳入状态码（扣库开=COMPLETED；关=PREPARED）。
     *
     * @param deductEnabled 扣库开关
     * @return 状态 code
     */
    public static String resolveIncludedStatusCode(Boolean deductEnabled) {
        if (Boolean.TRUE.equals(deductEnabled)) {
            return DispenseStatus.COMPLETED.getCode();
        }
        return DispenseStatus.PREPARED.getCode();
    }

    /**
     * 就诊 scope IN 谓词（超长按分批 OR；仅无 class 时回落）。
     *
     * @param root           DeviceDispense 根
     * @param cb             CriteriaBuilder
     * @param encounterScope 预解析就诊主键
     * @return encounter_id 命中谓词
     */
    private static Predicate buildEncounterScopePredicate(
        Root<DeviceDispense> root,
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
     * 归属护士收窄（扣库开=performer_id；关=preparer_id）。
     *
     * @param root          DeviceDispense 根
     * @param cb            CriteriaBuilder
     * @param query         护士筛选
     * @param deductEnabled 扣库开关
     * @return 归属护士谓词；无护士筛选时 null
     */
    private static Predicate buildAttributedPractitionerPredicate(
        Root<DeviceDispense> root,
        CriteriaBuilder cb,
        NurseWorkloadPageQuery query,
        Boolean deductEnabled) {
        if (query.getPractitionerId() == null && query.getPractitionerIds() == null) {
            return null;
        }
        Set<Long> allowedPractitionerIds = resolveAllowedPractitionerIds(query);
        if (allowedPractitionerIds.isEmpty()) {
            return cb.disjunction();
        }
        if (Boolean.TRUE.equals(deductEnabled)) {
            return root.get(PERFORMER_ID).in(allowedPractitionerIds);
        }
        return root.get(PREPARER_ID).in(allowedPractitionerIds);
    }

    /**
     * 解析允许计入的护士主键集合。
     *
     * @param query 护士工作量查询
     * @return 允许集合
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
