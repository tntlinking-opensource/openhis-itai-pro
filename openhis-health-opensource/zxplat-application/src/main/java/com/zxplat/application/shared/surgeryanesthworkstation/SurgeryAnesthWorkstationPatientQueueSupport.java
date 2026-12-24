/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.surgeryanesthworkstation;

import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.share.constants.SurgeryAnesthWorkstationStayScope;
import com.zxplat.domain.share.enums.EncounterStatus;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.framework.core.application.paging.AbstractPageQuery;
import com.zxplat.framework.core.application.paging.PageQueryBinder;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 手麻工作站患者队列读侧：手麻科室轴 + 在院范围（stayScope）+ 可选「有手术」EXISTS 门槛。
 *
 * <p>状态口径对齐护士站「在科」：默认不含待入科 {@code REGISTERED}；
 * {@code stayScope=NOT_IN_HOSPITAL} 可查已离院 {@code DISCHARGED}。
 * 手术门槛下推 Criteria EXISTS（禁止先扫全历史 IMP 再灌 ServiceRequest 实体）。
 * 未配手麻科室时返回空页，禁止扫全院。</p>
 */
@Component
@RequiredArgsConstructor
public class SurgeryAnesthWorkstationPatientQueueSupport {

    /**
     * 队列手术门槛。
     */
    public enum SurgeryPresenceFilter {
        /** 手术站：存在手术本体（ACTIVE/VERIFIED/COMPLETED）。 */
        SIGNED_SURGERY,
        /** 麻醉站：存在巡回已校手术（VERIFIED/COMPLETED）。 */
        VERIFIED_SURGERY,
        /** 看全部患者：不按手术收窄。 */
        NONE
    }

    /** 手麻科室管辖。 */
    private final SurgeryAnesthWorkstationOrgScopeSupport surgeryAnesthWorkstationOrgScopeSupport;

    /** 住院就诊上下文分页。 */
    private final EncounterContextReader encounterContextReader;

    /**
     * 按手麻科室（可勾选子集）分页患者；默认在科态；可选手术门槛与离院查阅。
     *
     * @param practitionerId           当前医务人员
     * @param requestedOrganizationIds 前端勾选手麻科室；空=管辖内全部
     * @param surgeryPresenceFilter    手术门槛
     * @param stayScope                在院范围（{@link SurgeryAnesthWorkstationStayScope}）；空=在科
     * @param pageRequest              分页/关键字（可为 null）
     * @return 就诊上下文分页；无管辖或无命中时为空页
     */
    public Page<InpatientEncounterContextQueryModel> pagePatientQueue(
        Long practitionerId,
        List<Long> requestedOrganizationIds,
        SurgeryPresenceFilter surgeryPresenceFilter,
        String stayScope,
        AbstractPageQuery pageRequest) {
        // Pre：勾选收窄到管辖内；未配手麻科室 → 空页（不抛，前端提示配置）
        List<Long> orgIds = this.surgeryAnesthWorkstationOrgScopeSupport.resolveEffectiveOrganizationIds(
            practitionerId, requestedOrganizationIds);
        if (orgIds.isEmpty()) {
            return Page.empty();
        }
        SurgeryPresenceFilter filter = surgeryPresenceFilter;
        // Pre：未传门槛时默认不按手术收窄（全部患者）
        if (filter == null) {
            filter = SurgeryPresenceFilter.NONE;
        }
        // Pre：组装多科 IN + stayScope 状态 + 可选手术 EXISTS（单次分页 Spec，无预扫白名单）
        InpatientEncounterPageQuery pageQuery = new InpatientEncounterPageQuery();
        pageQuery.setOrganizationIds(orgIds);
        pageQuery.setStatusEnumIn(this.resolveStayScopeStatusEnumIn(stayScope));
        pageQuery.setSurgeryPresenceStatusEnumIn(this.resolveSurgeryPresenceStatusEnumIn(filter));
        // Pre：与护士站队列同口径加载 diagnosisJson，供卡片诊断摘要回显
        pageQuery.setIncludeDiagnosisSnapshot(Boolean.TRUE);
        PageQueryBinder.bind(pageRequest, pageQuery);
        return this.encounterContextReader.pageInpatientEncounterContexts(pageQuery);
    }

    /**
     * 将请求勾选主键去重（忽略 null）；供 AppService 透传前清洗。
     *
     * @param organizationIds 原始勾选
     * @return 去重列表（可能空）
     */
    public List<Long> normalizeRequestedOrganizationIds(List<Long> organizationIds) {
        if (organizationIds == null || organizationIds.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> distinct = new LinkedHashSet<>();
        for (Long orgId : organizationIds) {
            if (orgId != null) {
                distinct.add(orgId);
            }
        }
        return new ArrayList<>(distinct);
    }

    /**
     * 按站别解析手术门槛对应的 ServiceRequest 状态集合；{@code NONE} 返回 null（不加 EXISTS）。
     *
     * @param filter 手术门槛
     * @return 状态码集合；null 表示不按手术收窄
     */
    private Collection<String> resolveSurgeryPresenceStatusEnumIn(SurgeryPresenceFilter filter) {
        if (filter == null || filter == SurgeryPresenceFilter.NONE) {
            return null;
        }
        if (filter == SurgeryPresenceFilter.SIGNED_SURGERY) {
            // 手术站：已签即可（含待巡回校对）
            List<String> signed = new ArrayList<>();
            signed.add(RequestStatus.ACTIVE.getCode());
            signed.add(RequestStatus.VERIFIED.getCode());
            signed.add(RequestStatus.COMPLETED.getCode());
            return signed;
        }
        // 麻醉站：须巡回已校
        List<String> verified = new ArrayList<>();
        verified.add(RequestStatus.VERIFIED.getCode());
        verified.add(RequestStatus.COMPLETED.getCode());
        return verified;
    }

    /**
     * 解析 stayScope 为就诊状态码集合（对齐护士站「在科」+ 预交金式离院查阅）。
     *
     * <p>空/未知按在科；{@code ALL} 为在科 ∪ 已离院。不含 {@code REGISTERED}（手麻不看待入科）。</p>
     *
     * @param stayScope 在院范围码（{@link SurgeryAnesthWorkstationStayScope}）
     * @return 非空状态码集合（供 {@code statusEnumIn} 下推）
     */
    private Collection<String> resolveStayScopeStatusEnumIn(String stayScope) {
        List<String> inWard = this.buildInWardStatusCodes();
        if (!StringUtils.hasText(stayScope)) {
            // 缺省：在科（已入科轨 + 待清床 COMPLETED）
            return inWard;
        }
        String scope = stayScope.trim();
        if (SurgeryAnesthWorkstationStayScope.IN_HOSPITAL.equals(scope)) {
            return inWard;
        }
        if (SurgeryAnesthWorkstationStayScope.NOT_IN_HOSPITAL.equals(scope)) {
            // 离院查阅：仅清床离院
            List<String> discharged = new ArrayList<>();
            discharged.add(EncounterStatus.DISCHARGED.getCode());
            return discharged;
        }
        if (SurgeryAnesthWorkstationStayScope.ALL.equals(scope)) {
            List<String> all = new ArrayList<>(inWard);
            all.add(EncounterStatus.DISCHARGED.getCode());
            return all;
        }
        // 未知码：按在科，避免误空列表或混入待入科
        return inWard;
    }

    /**
     * 护士站「在科」等价状态：已入科 / 待转科或待出院 / 待结算 / 已结算待清床。
     *
     * @return 在科状态码列表（不含待入科、不含已离院）
     */
    private List<String> buildInWardStatusCodes() {
        List<String> inWard = new ArrayList<>();
        inWard.add(EncounterStatus.IN_PROGRESS.getCode());
        inWard.add(EncounterStatus.ON_HOLD.getCode());
        inWard.add(EncounterStatus.PENDING.getCode());
        inWard.add(EncounterStatus.COMPLETED.getCode());
        return inWard;
    }
}
