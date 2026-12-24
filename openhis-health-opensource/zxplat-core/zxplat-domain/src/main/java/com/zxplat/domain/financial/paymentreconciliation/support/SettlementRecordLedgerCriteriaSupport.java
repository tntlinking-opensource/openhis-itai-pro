/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.financial.paymentreconciliation.support;

import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.administration.encounter.entity.EncounterParticipant;
import com.zxplat.domain.financial.paymentreconciliation.entity.PaymentReconciliation;
import com.zxplat.domain.financial.paymentreconciliation.queries.SettlementRecordLedgerPageQuery;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.SettlementRecordReportConstants;
import com.zxplat.domain.share.enums.EncounterActivityStatus;
import com.zxplat.domain.share.enums.EncounterClass;
import com.zxplat.domain.share.enums.EncounterParticipantRole;
import com.zxplat.domain.share.enums.PaymentKind;
import com.zxplat.domain.share.enums.PaymentStatus;
import com.zxplat.domain.share.utils.IdInQueryChunkSupport;
import com.zxplat.framework.core.application.util.StringUtils;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * 门住结算台账（AS-RPT-018）支付根谓词：bill_date 窗 + 临床 kind + SUCCESS/REFUNDED + 排除体检 + 可选科室/医生/关键字。
 *
 * <p>与交账无关；不含预交金；科室走 Encounter EXISTS，禁止月窗预装巨型 encounter IN。</p>
 */
public final class SettlementRecordLedgerCriteriaSupport {

    /** 纳入台账的支付状态。 */
    private static final List<PaymentStatus> LEDGER_STATUSES =
        Arrays.asList(PaymentStatus.SUCCESS, PaymentStatus.REFUNDED);

    /**
     * 禁止实例化。
     */
    private SettlementRecordLedgerCriteriaSupport() {
    }

    /**
     * 解析报表范围对应的临床 {@link PaymentKind}；非法返回 null。
     *
     * @param reportScope AMB / IMP
     * @return 门诊或住院临床 kind；非法 null
     */
    public static PaymentKind resolveClinicalKind(String reportScope) {
        if (SettlementRecordReportConstants.REPORT_SCOPE_AMB.equals(reportScope)) {
            return PaymentKind.OUTPATIENT_CLINIC;
        }
        if (SettlementRecordReportConstants.REPORT_SCOPE_IMP.equals(reportScope)) {
            return PaymentKind.INPATIENT_CLINIC;
        }
        return null;
    }

    /**
     * 关键字两臂均非 null 且皆空列表时视为无命中。
     *
     * @param query 分页查询
     * @return true 表示应直接空页
     */
    public static boolean isKeywordScopeEmptyHit(SettlementRecordLedgerPageQuery query) {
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
     * 构建台账命中谓词（count / group / 本页装载共用）。
     *
     * @param root          payment 根
     * @param criteriaQuery 外层查询（供 EXISTS）
     * @param cb            CriteriaBuilder
     * @param query         分页入参
     * @param clinicalKind  已解析临床 kind
     * @return AND 谓词；入参不全时恒 false
     */
    public static Predicate buildLedgerPredicate(
        Root<PaymentReconciliation> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        SettlementRecordLedgerPageQuery query,
        PaymentKind clinicalKind) {
        // Gate：缺窗或 kind 禁止全表扫
        if (query == null
            || query.getDateFrom() == null
            || query.getDateTo() == null
            || clinicalKind == null) {
            return cb.disjunction();
        }
        // Gate：关键字两臂皆空 → 空结果
        if (isKeywordScopeEmptyHit(query)) {
            return cb.disjunction();
        }
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
        predicates.add(cb.equal(root.get(FieldNameConstants.KIND_ENUM), clinicalKind));
        predicates.add(root.get(FieldNameConstants.STATUS_ENUM).in(LEDGER_STATUSES));
        // Pre：仅认已写 bill_date 的临床结算（排除空 bill_date 预交金残留）
        predicates.add(cb.isNotNull(root.get(FieldNameConstants.BILL_DATE)));
        LocalDateTime windowStart = query.getDateFrom();
        LocalDateTime windowEndExclusive = query.getDateTo().plusSeconds(1);
        predicates.add(cb.greaterThanOrEqualTo(root.get(FieldNameConstants.BILL_DATE), windowStart));
        predicates.add(cb.lessThan(root.get(FieldNameConstants.BILL_DATE), windowEndExclusive));
        // Pre：排除体检就诊（个检 payment kind 常落门诊收费）
        predicates.add(buildExcludePhysicalExamPredicate(root, criteriaQuery, cb));
        // Pre：可选科室 EXISTS
        Predicate organizationPredicate = buildOrganizationPredicate(root, criteriaQuery, cb, query);
        if (organizationPredicate != null) {
            predicates.add(organizationPredicate);
        }
        // Pre：可选医生（就诊参与者展示口径 ∪ payment.practitioner_id 回落）
        Predicate doctorPredicate = buildDoctorPredicate(root, criteriaQuery, cb, query);
        if (doctorPredicate != null) {
            predicates.add(doctorPredicate);
        }
        // Pre：可选关键字 patient OR encounter
        Predicate keywordPredicate = buildKeywordScopePredicate(root, cb, query);
        if (keywordPredicate != null) {
            predicates.add(keywordPredicate);
        }
        // Pre：可选费用性质（省/市医保 → contract_no IN）
        Predicate contractNosPredicate = buildContractNosFilterPredicate(root, cb, query);
        if (contractNosPredicate != null) {
            predicates.add(contractNosPredicate);
        }
        // Pre：可选职工/居民（encounter_id IN）
        Predicate insutypeEncounterPredicate = buildInsutypeEncounterFilterPredicate(root, cb, query);
        if (insutypeEncounterPredicate != null) {
            predicates.add(insutypeEncounterPredicate);
        }
        return cb.and(predicates.toArray(new Predicate[0]));
    }

    /**
     * 费用性质合同号过滤；{@code null}=不收窄；空列表且不含空白合同号=恒 false。
     *
     * <p>自费可叠加空 {@code contract_no}（{@link SettlementRecordLedgerPageQuery#includeBlankContractNo}）。</p>
     *
     * @param root  payment 根
     * @param cb    CriteriaBuilder
     * @param query 分页入参
     * @return 谓词或 null
     */
    private static Predicate buildContractNosFilterPredicate(
        Root<PaymentReconciliation> root,
        CriteriaBuilder cb,
        SettlementRecordLedgerPageQuery query) {
        // 未选费用性质：不收窄
        if (query.getContractNosFilter() == null) {
            return null;
        }
        boolean includeBlank = Boolean.TRUE.equals(query.getIncludeBlankContractNo());
        List<String> distinct = new ArrayList<>();
        for (String busNo : query.getContractNosFilter()) {
            String normalized = StringUtils.trimToNull(busNo);
            // 空白 bus_no 丢弃
            if (normalized == null) {
                continue;
            }
            if (!distinct.contains(normalized)) {
                distinct.add(normalized);
            }
        }
        // 无合同号且不允许空白：空结果
        if (distinct.isEmpty() && !includeBlank) {
            return cb.disjunction();
        }
        List<Predicate> orPredicates = new ArrayList<>();
        // 命中费用性质合同号
        if (!distinct.isEmpty()) {
            int chunkSize = GeneralSharedConstants.ID_IN_QUERY_CHUNK_SIZE;
            if (distinct.size() <= chunkSize) {
                orPredicates.add(root.get(FieldNameConstants.CONTRACT_NO).in(distinct));
            } else {
                // 超长 IN 拆块 OR，避免单次谓词过长
                for (int fromIndex = 0; fromIndex < distinct.size(); fromIndex += chunkSize) {
                    int toIndex = Math.min(fromIndex + chunkSize, distinct.size());
                    orPredicates.add(
                        root.get(FieldNameConstants.CONTRACT_NO)
                            .in(distinct.subList(fromIndex, toIndex)));
                }
            }
        }
        // 自费：无合同号结算并入
        if (includeBlank) {
            orPredicates.add(cb.isNull(root.get(FieldNameConstants.CONTRACT_NO)));
            orPredicates.add(cb.equal(root.get(FieldNameConstants.CONTRACT_NO), ""));
        }
        // 防御：无任何 OR 臂
        if (orPredicates.isEmpty()) {
            return cb.disjunction();
        }
        return cb.or(orPredicates.toArray(new Predicate[0]));
    }

    /**
     * 职工/居民就诊过滤；{@code null}=不收窄；空列表=恒 false。
     *
     * @param root  payment 根
     * @param cb    CriteriaBuilder
     * @param query 分页入参
     * @return 谓词或 null
     */
    private static Predicate buildInsutypeEncounterFilterPredicate(
        Root<PaymentReconciliation> root,
        CriteriaBuilder cb,
        SettlementRecordLedgerPageQuery query) {
        if (query.getInsutypeEncounterIdsFilter() == null) {
            return null;
        }
        if (query.getInsutypeEncounterIdsFilter().isEmpty()) {
            return cb.disjunction();
        }
        return buildIdInPredicate(
            root, cb, FieldNameConstants.ENCOUNTER_ID, query.getInsutypeEncounterIdsFilter());
    }

    /**
     * 排除 Encounter.class=PE。
     *
     * @param root          payment 根
     * @param criteriaQuery 外层查询
     * @param cb            CriteriaBuilder
     * @return NOT EXISTS 谓词
     */
    private static Predicate buildExcludePhysicalExamPredicate(
        Root<PaymentReconciliation> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb) {
        Subquery<Long> peEncounter = criteriaQuery.subquery(Long.class);
        Root<Encounter> encounterRoot = peEncounter.from(Encounter.class);
        peEncounter.select(encounterRoot.get(FieldNameConstants.ID));
        peEncounter.where(
            cb.equal(encounterRoot.get(FieldNameConstants.ID), root.get(FieldNameConstants.ENCOUNTER_ID)),
            cb.equal(encounterRoot.get(FieldNameConstants.CLASS_ENUM), EncounterClass.PE.getCode()));
        return cb.not(cb.exists(peEncounter));
    }

    /**
     * 科室 EXISTS；空 {@code organizationIds} 不收窄。
     *
     * @param root          payment 根
     * @param criteriaQuery 外层查询
     * @param cb            CriteriaBuilder
     * @param query         分页入参
     * @return EXISTS 谓词；不收窄时 null
     */
    private static Predicate buildOrganizationPredicate(
        Root<PaymentReconciliation> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        SettlementRecordLedgerPageQuery query) {
        List<Long> organizationIds = IdInQueryChunkSupport.distinctNonNullIds(query.getOrganizationIds());
        // 未选科室：不收窄
        if (organizationIds.isEmpty()) {
            return null;
        }
        Subquery<Long> orgEncounter = criteriaQuery.subquery(Long.class);
        Root<Encounter> encounterRoot = orgEncounter.from(Encounter.class);
        List<Predicate> orgPredicates = new ArrayList<>();
        orgPredicates.add(cb.isFalse(encounterRoot.get(FieldNameConstants.IS_DELETED)));
        orgPredicates.add(
            cb.equal(encounterRoot.get(FieldNameConstants.ID), root.get(FieldNameConstants.ENCOUNTER_ID)));
        int chunkSize = GeneralSharedConstants.ID_IN_QUERY_CHUNK_SIZE;
        if (organizationIds.size() <= chunkSize) {
            orgPredicates.add(encounterRoot.get(FieldNameConstants.ORGANIZATION_ID).in(organizationIds));
        } else {
            List<Predicate> chunkOr = new ArrayList<>();
            for (int fromIndex = 0; fromIndex < organizationIds.size(); fromIndex += chunkSize) {
                int toIndex = Math.min(fromIndex + chunkSize, organizationIds.size());
                chunkOr.add(
                    encounterRoot.get(FieldNameConstants.ORGANIZATION_ID)
                        .in(organizationIds.subList(fromIndex, toIndex)));
            }
            orgPredicates.add(cb.or(chunkOr.toArray(new Predicate[0])));
        }
        orgEncounter.select(encounterRoot.get(FieldNameConstants.ID));
        orgEncounter.where(orgPredicates.toArray(new Predicate[0]));
        return cb.exists(orgEncounter);
    }

    /**
     * 医生收窄：就诊参与者（展示口径角色 ∪ ACTIVE/COMPLETED）或支付头 practitioner_id。
     *
     * <p>与报表医生列回显同锚：门诊 ADMITTER→REGISTRATION_DOCTOR；住院
     * ATTENDING→ADMITTER→REGISTRATION_DOCTOR。支付头仅作无参与者时的回落。</p>
     *
     * @param root          payment 根
     * @param criteriaQuery 外层查询
     * @param cb            CriteriaBuilder
     * @param query         分页入参
     * @return OR 谓词；practitionerId 空时 null
     */
    private static Predicate buildDoctorPredicate(
        Root<PaymentReconciliation> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        SettlementRecordLedgerPageQuery query) {
        if (query.getPractitionerId() == null) {
            return null;
        }
        List<String> roleCodes = resolveDisplayDoctorRoleCodes(query.getReportScope());
        Subquery<Long> participantExists = criteriaQuery.subquery(Long.class);
        Root<EncounterParticipant> participantRoot = participantExists.from(EncounterParticipant.class);
        participantExists.select(participantRoot.get(FieldNameConstants.ID));
        List<Predicate> participantPredicates = new ArrayList<>();
        participantPredicates.add(cb.isFalse(participantRoot.get(FieldNameConstants.IS_DELETED)));
        participantPredicates.add(cb.equal(
            participantRoot.get(FieldNameConstants.ENCOUNTER_ID),
            root.get(FieldNameConstants.ENCOUNTER_ID)));
        participantPredicates.add(cb.equal(
            participantRoot.get(FieldNameConstants.PRACTITIONER_ID),
            query.getPractitionerId()));
        participantPredicates.add(participantRoot.get(FieldNameConstants.STATUS_ENUM).in(
            EncounterActivityStatus.ACTIVE.getCode(),
            EncounterActivityStatus.COMPLETED.getCode()));
        // 有角色白名单时按角色收窄；无白名单（非法 scope）仍允许参与者命中
        if (!roleCodes.isEmpty()) {
            participantPredicates.add(participantRoot.get(FieldNameConstants.ROLE_CODE).in(roleCodes));
        }
        participantExists.where(participantPredicates.toArray(new Predicate[0]));
        Predicate byParticipant = cb.exists(participantExists);
        Predicate byPaymentDoctor = cb.equal(
            root.get(FieldNameConstants.PRACTITIONER_ID),
            query.getPractitionerId());
        return cb.or(byParticipant, byPaymentDoctor);
    }

    /**
     * 报表范围 → 展示医生角色白名单（与 Enricher 优先级同集，无序 IN）。
     *
     * @param reportScope AMB/IMP
     * @return 角色 code 列表；非法 scope 空列表
     */
    private static List<String> resolveDisplayDoctorRoleCodes(String reportScope) {
        List<String> roles = new ArrayList<>();
        if (SettlementRecordReportConstants.REPORT_SCOPE_IMP.equals(reportScope)) {
            roles.add(EncounterParticipantRole.ATTENDING_DOCTOR.getCode());
            roles.add(EncounterParticipantRole.ADMITTER.getCode());
            roles.add(EncounterParticipantRole.REGISTRATION_DOCTOR.getCode());
            return roles;
        }
        if (SettlementRecordReportConstants.REPORT_SCOPE_AMB.equals(reportScope)) {
            roles.add(EncounterParticipantRole.ADMITTER.getCode());
            roles.add(EncounterParticipantRole.REGISTRATION_DOCTOR.getCode());
            return roles;
        }
        return roles;
    }

    /**
     * 关键字 scope：patient_id IN ∪ encounter_id IN（OR）；未进入关键字模式返回 null。
     *
     * @param root  payment 根
     * @param cb    CriteriaBuilder
     * @param query 分页入参
     * @return OR 谓词或 null
     */
    private static Predicate buildKeywordScopePredicate(
        Root<PaymentReconciliation> root,
        CriteriaBuilder cb,
        SettlementRecordLedgerPageQuery query) {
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
     * @param root      payment 根
     * @param cb        CriteriaBuilder
     * @param fieldName JPA 属性名
     * @param ids       主键集合
     * @return IN 谓词
     */
    private static Predicate buildIdInPredicate(
        Root<PaymentReconciliation> root,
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

    /**
     * 本页就诊 IN 谓词（与台账窗/kind/status 叠加）。
     *
     * @param root             payment 根
     * @param criteriaQuery    外层查询
     * @param cb               CriteriaBuilder
     * @param query            分页入参
     * @param clinicalKind     临床 kind
     * @param pageEncounterIds 本页就诊主键；空则恒 false
     * @return AND 谓词
     */
    public static Predicate buildPageEncounterPaymentsPredicate(
        Root<PaymentReconciliation> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        SettlementRecordLedgerPageQuery query,
        PaymentKind clinicalKind,
        Collection<Long> pageEncounterIds) {
        Predicate base = buildLedgerPredicate(root, criteriaQuery, cb, query, clinicalKind);
        if (pageEncounterIds == null || pageEncounterIds.isEmpty()) {
            return cb.disjunction();
        }
        return cb.and(base, buildIdInPredicate(root, cb, FieldNameConstants.ENCOUNTER_ID, pageEncounterIds));
    }

    /**
     * 报表范围是否合法（非空 AMB/IMP）。
     *
     * @param reportScope 范围 code
     * @return true=合法
     */
    public static boolean isValidReportScope(String reportScope) {
        if (StringUtils.isEmpty(reportScope)) {
            return false;
        }
        if (SettlementRecordReportConstants.REPORT_SCOPE_AMB.equals(reportScope)) {
            return true;
        }
        if (SettlementRecordReportConstants.REPORT_SCOPE_IMP.equals(reportScope)) {
            return true;
        }
        return false;
    }
}
