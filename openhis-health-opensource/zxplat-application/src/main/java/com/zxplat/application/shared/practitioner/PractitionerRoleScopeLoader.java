/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.practitioner;

import com.zxplat.application.shared.validator.PlatformRoleResolver;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.administration.practitionerrole.service.PractitionerRoleQueryService;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.PlatformRoleCodeConstants;
import com.zxplat.domain.share.constants.PractitionerOptionConstants;
import com.zxplat.domain.share.enums.OrganizationClassification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 岗位分配 → 医务人员主键预解析（B.6.1.3 / B.6.1.3.1）。
 *
 * <p>业务查人统一经 {@code adm_pr_assign}：先解析 {@code zxplat_roles.id}，再查激活岗位分配。
 * 应用层禁止散落 {@code findRoleIdByCode} + 手工 IN 组合，须调用本 Loader。</p>
 *
 * <p>返回给业务选型下拉的人员列表默认剔除平台 admin（用户名 {@code admin}）及激活
 * {@code ROLE_ADMIN} 岗人员；日结等需保留「挂业务岗的 admin / 窗内实际经办人」时传
 * {@code excludePlatformAdmin=false}。</p>
 */
@Component
@RequiredArgsConstructor
public class PractitionerRoleScopeLoader {

    private final PractitionerRoleQueryService practitionerRoleQueryService;
    private final PractitionerQueryService practitionerQueryService;
    private final OrganizationQueryService organizationQueryService;
    private final PlatformRoleResolver platformRoleResolver;
    private final PractitionerPlatformAdminExcludeSupport platformAdminExcludeSupport;

    /**
     * 按平台角色 code 解析激活岗位上的医务人员主键（查 {@code adm_pr_assign}）。
     *
     * @param platformRoleCode {@code zxplat_roles.code}，如 {@code ROLE_DOCTOR}
     * @param orgId            科室主键；{@code null} 表示不按 {@code adm_pr_assign.org_id} 收窄
     * @return 医务人员主键集合
     */
    public Set<Long> resolvePractitionerIdsForActivePlatformRole(String platformRoleCode, Long orgId) {
        Long platformRoleId = platformRoleResolver.findRoleIdByCode(platformRoleCode);
        if (platformRoleId == null) {
            return Collections.emptySet();
        }
        return resolvePractitionerIdsForActiveRole(platformRoleId, orgId);
    }

    /**
     * 兼容旧语义码（如 {@code PHARMACIST}）或 {@code ROLE_*} 平台码，再查激活岗位。
     *
     * @param roleFilterCode 岗位过滤语义码
     * @param orgId          科室主键；可空
     * @return 医务人员主键集合
     */
    public Set<Long> resolvePractitionerIdsForActiveRoleFilter(String roleFilterCode, Long orgId) {
        Long platformRoleId = platformRoleResolver.resolvePlatformRoleId(roleFilterCode);
        if (platformRoleId == null) {
            return Collections.emptySet();
        }
        return resolvePractitionerIdsForActiveRole(platformRoleId, orgId);
    }

    /**
     * 解析拥有指定平台角色且岗位仍激活的医务人员主键集合。
     *
     * @param platformRoleId 平台角色主键（{@code zxplat_roles.id}）
     * @param orgId          科室主键；{@code null} 表示不按 {@code adm_pr_assign.org_id} 收窄
     * @return 医务人员主键集合；角色为空或无命中时返回空集合
     */
    public Set<Long> resolvePractitionerIdsForActiveRole(Long platformRoleId, Long orgId) {
        if (platformRoleId == null) {
            return Collections.emptySet();
        }
        return practitionerRoleQueryService.listPractitionerIdsWithActiveRoleId(platformRoleId, orgId);
    }

    /**
     * 按平台角色 code 加载激活岗位上的在职医务人员（不分页；默认剔除平台 admin）。
     *
     * @param platformRoleCode {@code zxplat_roles.code}
     * @param orgId            科室主键；可空
     * @return 人员列表
     */
    public List<Practitioner> listActivePractitionersForPlatformRole(String platformRoleCode, Long orgId) {
        return listActivePractitionersForPlatformRole(platformRoleCode, orgId, true);
    }

    /**
     * 按平台角色 code 加载激活岗位上的在职医务人员（不分页）。
     *
     * @param platformRoleCode     {@code zxplat_roles.code}
     * @param orgId                科室主键；可空
     * @param excludePlatformAdmin {@code true} 时剔除平台 admin / {@code ROLE_ADMIN} 岗
     * @return 人员列表
     */
    public List<Practitioner> listActivePractitionersForPlatformRole(
        String platformRoleCode,
        Long orgId,
        boolean excludePlatformAdmin) {
        Set<Long> resolvedIds = this.copyAndExcludePlatformAdmin(
            resolvePractitionerIdsForActivePlatformRole(platformRoleCode, orgId),
            excludePlatformAdmin);
        if (resolvedIds.isEmpty()) {
            return Collections.emptyList();
        }
        return practitionerQueryService.listActivePractitionersByResolvedRoleScope(resolvedIds);
    }

    /**
     * 住院护士站责任护士：在职且于指定病区（{@code adm_pr_assign.location_id}）挂了激活护士岗。
     *
     * @param platformRoleCode 平台角色 code，住院为 {@code ROLE_NURSE}
     * @param wardLocationId   病区位置主键；{@code null} 时返回空列表
     * @return 医务人员列表（已剔除平台 admin）
     */
    public List<Practitioner> listActivePractitionersForPlatformRoleAtWardLocation(
        String platformRoleCode,
        Long wardLocationId) {
        Long platformRoleId = platformRoleResolver.findRoleIdByCode(platformRoleCode);
        if (platformRoleId == null || wardLocationId == null) {
            return Collections.emptyList();
        }
        Set<Long> resolvedIds =
            practitionerRoleQueryService.listPractitionerIdsWithActiveRoleIdAtLocation(
                platformRoleId, wardLocationId);
        resolvedIds = this.copyAndExcludePlatformAdmin(resolvedIds, true);
        if (resolvedIds.isEmpty()) {
            return Collections.emptyList();
        }
        return practitionerQueryService.listActivePractitionersByResolvedRoleScope(resolvedIds);
    }

    /**
     * 门诊挂号可选医生：在职且于门诊科室（{@code OrganizationClassification.CLINIC}）挂了指定平台医师岗。
     *
     * <p>指定 {@code orgId} 时按该科室收窄；未指定时取全部门诊科室集合批量收窄，排除仅在住院科室挂医师岗的人员。</p>
     *
     * @param platformRoleCode 平台角色 code，门诊挂号为 {@code ROLE_DOCTOR}
     * @param orgId            挂号科室主键；可空
     * @return 医务人员列表（已剔除平台 admin）
     */
    public List<Practitioner> listActivePractitionersForOutpatientRegistration(String platformRoleCode, Long orgId) {
        Long platformRoleId = platformRoleResolver.findRoleIdByCode(platformRoleCode);
        if (platformRoleId == null) {
            return Collections.emptyList();
        }
        Set<Long> resolvedIds;
        if (orgId != null) {
            // 已选挂号科室：仅在该科室挂了激活医师岗的在职人员。
            resolvedIds = resolvePractitionerIdsForActiveRole(platformRoleId, orgId);
        } else {
            // 未选科室：限定在全部门诊科室范围内有激活医师岗，不把仅负责住院的医师带出。
            List<Organization> outpatientOrganizations =
                organizationQueryService.listOrganizationsForOutpatientRegistration();
            List<Long> outpatientOrganizationIds = new ArrayList<>();
            for (Organization organization : outpatientOrganizations) {
                if (organization != null && organization.getId() != null) {
                    outpatientOrganizationIds.add(organization.getId());
                }
            }
            if (outpatientOrganizationIds.isEmpty()) {
                return Collections.emptyList();
            }
            resolvedIds = practitionerRoleQueryService.listPractitionerIdsWithActiveRoleIdInOrganizations(
                platformRoleId, outpatientOrganizationIds);
        }
        resolvedIds = this.copyAndExcludePlatformAdmin(resolvedIds, true);
        if (resolvedIds.isEmpty()) {
            return Collections.emptyList();
        }
        return practitionerQueryService.listActivePractitionersByResolvedRoleScope(resolvedIds);
    }

    /**
     * 住院出诊可选医生：在职且于住院科室（{@code OrganizationClassification.INPATIENT}）挂了指定平台医师岗。
     *
     * <p>指定 {@code orgId} 时按该科室收窄；未指定时取全部住院科室集合批量收窄，
     * 排除仅在门诊科室挂医师岗的人员。供局麻等场景把临床住院医生并入麻醉医师下拉。</p>
     *
     * @param platformRoleCode 平台角色 code，住院出诊为 {@code ROLE_DOCTOR}
     * @param orgId            住院科室主键；可空
     * @return 医务人员列表（已剔除平台 admin）
     */
    public List<Practitioner> listActivePractitionersForInpatientDoctorDuty(
        String platformRoleCode,
        Long orgId) {
        Long platformRoleId = platformRoleResolver.findRoleIdByCode(platformRoleCode);
        if (platformRoleId == null) {
            return Collections.emptyList();
        }
        Set<Long> resolvedIds;
        if (orgId != null) {
            // 已选住院科室：仅在该科室挂了激活医师岗的在职人员。
            resolvedIds = resolvePractitionerIdsForActiveRole(platformRoleId, orgId);
        } else {
            // 未选科室：限定在全部住院科室范围内有激活医师岗，不把仅门诊挂号的医师带出。
            List<Organization> inpatientOrganizations =
                organizationQueryService.listOrganizationsForInpatientAdmission();
            List<Long> inpatientOrganizationIds = new ArrayList<>();
            for (Organization organization : inpatientOrganizations) {
                if (organization != null && organization.getId() != null) {
                    inpatientOrganizationIds.add(organization.getId());
                }
            }
            if (inpatientOrganizationIds.isEmpty()) {
                return Collections.emptyList();
            }
            resolvedIds = practitionerRoleQueryService.listPractitionerIdsWithActiveRoleIdInOrganizations(
                platformRoleId, inpatientOrganizationIds);
        }
        resolvedIds = this.copyAndExcludePlatformAdmin(resolvedIds, true);
        if (resolvedIds.isEmpty()) {
            return Collections.emptyList();
        }
        return practitionerQueryService.listActivePractitionersByResolvedRoleScope(resolvedIds);
    }

    /**
     * 护士工作量岗位族：一次批量解析 {@code orgId → 护士/巡回护士主键}（**禁止**按科室循环查岗）。
     *
     * <p>普通护士按岗位 {@code adm_pr_assign.org_id}；
     * <strong>巡回护士也是护士</strong>，按登录科室 {@code Practitioner.org_id} 归属，
     * 且登录科室须为护士站（{@code NS}），<strong>禁止</strong>用手麻岗 {@code adm_pr_assign.org_id}。
     * <strong>不含</strong> {@code ROLE_MEDICAL_TECH}（医技另走 AS-RPT-019）。
     * 供 AS-RPT-002 **BR-RPT-NWL-024** 等只读场景。</p>
     *
     * @param orgIds 工作科室/护士站主键集合；空则空 Map
     * @return {@code orgId → practitionerIds}；无人员科室不入键
     */
    public Map<Long, Set<Long>> mapNurseAndMedicalTechPractitionerIdsByWorkDepartment(
        Collection<Long> orgIds) {
        // 兼容旧方法名：现仅护士族（普通+巡回），医技已单拎
        return this.mapNursePractitionerIdsByWorkDepartment(orgIds);
    }

    /**
     * 护士工作量岗池：{@code orgId → 普通护士 + 巡回护士}（不含医技）。
     *
     * @param orgIds 护士站主键集合；空则空 Map
     * @return {@code orgId → practitionerIds}
     */
    public Map<Long, Set<Long>> mapNursePractitionerIdsByWorkDepartment(Collection<Long> orgIds) {
        if (orgIds == null || orgIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Set<Long>> result = new LinkedHashMap<>();
        this.mergeActiveRolePractitionerIdsByOrg(
            result, PlatformRoleCodeConstants.ROLE_NURSE, orgIds);
        // 巡回护士：按登录科室（须 NS）并入，禁止手麻岗 org
        this.mergeCirculatingNursePractitionerIdsByLoginOrganization(result, orgIds);
        // Gate：剔除平台 admin / ROLE_ADMIN
        this.stripPlatformAdminFromOrgPractitionerMap(result);
        return result;
    }

    /**
     * 医技工作量岗池：一次批量 {@code orgId → ROLE_MEDICAL_TECH}（**禁止**按科循环查岗）。
     *
     * @param orgIds 医技科室主键集合；空则空 Map
     * @return {@code orgId → practitionerIds}
     */
    public Map<Long, Set<Long>> mapMedicalTechPractitionerIdsByWorkDepartment(Collection<Long> orgIds) {
        if (orgIds == null || orgIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Set<Long>> result = new LinkedHashMap<>();
        this.mergeActiveRolePractitionerIdsByOrg(
            result, PlatformRoleCodeConstants.ROLE_MEDICAL_TECH, orgIds);
        this.stripPlatformAdminFromOrgPractitionerMap(result);
        return result;
    }

    /**
     * 业务岗池主键剔除平台 admin（护士工作量站卡/科室收窄共用）。
     *
     * @param practitionerIds 原始主键；可空
     * @return 剔除后的集合；空入参返回空集
     */
    public Set<Long> excludePlatformAdminForBusinessPool(Collection<Long> practitionerIds) {
        if (practitionerIds == null || practitionerIds.isEmpty()) {
            return Collections.emptySet();
        }
        return this.copyAndExcludePlatformAdmin(new LinkedHashSet<>(practitionerIds), true);
    }

    /**
     * 从 {@code orgId → 人员} 中剔除平台 admin，并去掉剔空后的科室键。
     *
     * @param byOrg 就地修改
     */
    private void stripPlatformAdminFromOrgPractitionerMap(Map<Long, Set<Long>> byOrg) {
        if (byOrg == null || byOrg.isEmpty()) {
            return;
        }
        Long adminPractitionerId =
            this.platformAdminExcludeSupport.findPlatformAdminPractitionerIdOrNull();
        Set<Long> adminRolePractitionerIds =
            this.resolvePractitionerIdsForActivePlatformRole(PlatformRoleCodeConstants.ROLE_ADMIN, null);
        java.util.Iterator<Map.Entry<Long, Set<Long>>> iterator = byOrg.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Long, Set<Long>> entry = iterator.next();
            Set<Long> practitionerIds = entry.getValue();
            if (practitionerIds == null || practitionerIds.isEmpty()) {
                iterator.remove();
                continue;
            }
            if (adminPractitionerId != null) {
                practitionerIds.remove(adminPractitionerId);
            }
            if (adminRolePractitionerIds != null && !adminRolePractitionerIds.isEmpty()) {
                practitionerIds.removeAll(adminRolePractitionerIds);
            }
            // 该科剔 admin 后无人 → 不入站卡
            if (practitionerIds.isEmpty()) {
                iterator.remove();
            }
        }
    }

    /**
     * 解析登录科室落在指定护士站的巡回护士主键（有激活 {@code ROLE_CIRCULATING_NURSE}）。
     *
     * <p>登录科室非 NS 或未设登录科室 → 不计入。</p>
     *
     * @param loginOrganizationId 登录科室（通常为护士站）；空则空集
     * @return 巡回护士主键；无命中时空集
     */
    public Set<Long> resolveCirculatingNursePractitionerIdsByLoginOrganization(Long loginOrganizationId) {
        if (loginOrganizationId == null) {
            return Collections.emptySet();
        }
        Map<Long, Set<Long>> byOrg = new LinkedHashMap<>();
        this.mergeCirculatingNursePractitionerIdsByLoginOrganization(
            byOrg, Collections.singleton(loginOrganizationId));
        Set<Long> ids = byOrg.get(loginOrganizationId);
        if (ids == null || ids.isEmpty()) {
            return Collections.emptySet();
        }
        return ids;
    }

    /**
     * 加载巡回护士实体：未选科室=全部激活巡回岗；已选=登录科室等于该科且该科为 NS。
     *
     * @param loginOrganizationId 登录科室；空表示不按登录科室收窄
     * @return 在职巡回护士列表（默认剔除平台 admin）
     */
    public List<Practitioner> listActiveCirculatingNursesByLoginOrganization(Long loginOrganizationId) {
        Long roleId = this.platformRoleResolver.findRoleIdByCode(
            PlatformRoleCodeConstants.ROLE_CIRCULATING_NURSE);
        // 角色未种子 → 空
        if (roleId == null) {
            return Collections.emptyList();
        }
        Set<Long> circulatingIds =
            this.practitionerRoleQueryService.listPractitionerIdsWithActiveRoleId(roleId, null);
        if (circulatingIds == null || circulatingIds.isEmpty()) {
            return Collections.emptyList();
        }
        // 已选科室：登录科室须为护士站，再按 org_id 收窄
        Set<Long> scopedIds = circulatingIds;
        if (loginOrganizationId != null) {
            if (!this.isNurseStationOrganization(loginOrganizationId)) {
                return Collections.emptyList();
            }
            List<Practitioner> people = this.practitionerQueryService.findAllByIds(circulatingIds);
            LinkedHashSet<Long> matchedIds = new LinkedHashSet<>();
            if (people != null) {
                for (Practitioner practitioner : people) {
                    if (practitioner == null || practitioner.getId() == null) {
                        continue;
                    }
                    // 登录科室不等于所选护士站 → 跳过
                    if (!loginOrganizationId.equals(practitioner.getOrgId())) {
                        continue;
                    }
                    matchedIds.add(practitioner.getId());
                }
            }
            scopedIds = matchedIds;
        }
        Set<Long> resolvedIds = this.copyAndExcludePlatformAdmin(scopedIds, true);
        if (resolvedIds.isEmpty()) {
            return Collections.emptyList();
        }
        return this.practitionerQueryService.listActivePractitionersByResolvedRoleScope(resolvedIds);
    }

    /**
     * 把激活巡回护士按 {@code Practitioner.org_id}（登录科室）并入 {@code orgId → 人员}。
     *
     * <p>仅当登录科室落在 {@code loginOrgIds} 且机构分类为 {@code NS} 时计入；
     * <strong>禁止</strong>读手麻岗 {@code adm_pr_assign.org_id}。</p>
     *
     * @param acc         累积 Map（就地写入）
     * @param loginOrgIds 允许的登录科室主键（通常为护士站集合）
     */
    private void mergeCirculatingNursePractitionerIdsByLoginOrganization(
        Map<Long, Set<Long>> acc,
        Collection<Long> loginOrgIds) {
        if (acc == null || loginOrgIds == null || loginOrgIds.isEmpty()) {
            return;
        }
        Set<Long> allowedLoginOrgIds = new HashSet<>();
        for (Long orgId : loginOrgIds) {
            if (orgId != null) {
                allowedLoginOrgIds.add(orgId);
            }
        }
        if (allowedLoginOrgIds.isEmpty()) {
            return;
        }
        Long roleId = this.platformRoleResolver.findRoleIdByCode(
            PlatformRoleCodeConstants.ROLE_CIRCULATING_NURSE);
        // 角色未配置 → 跳过
        if (roleId == null) {
            return;
        }
        // Pre：激活巡回岗全员（不按手麻岗 org 收窄）
        Set<Long> circulatingIds =
            this.practitionerRoleQueryService.listPractitionerIdsWithActiveRoleId(roleId, null);
        if (circulatingIds == null || circulatingIds.isEmpty()) {
            return;
        }
        List<Practitioner> people = this.practitionerQueryService.findAllByIds(circulatingIds);
        if (people == null || people.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> loginOrgIdsToLoad = new LinkedHashSet<>();
        for (Practitioner practitioner : people) {
            if (practitioner != null && practitioner.getOrgId() != null) {
                loginOrgIdsToLoad.add(practitioner.getOrgId());
            }
        }
        Map<Long, Organization> organizationById =
            this.organizationQueryService.mapByIds(loginOrgIdsToLoad);
        for (Practitioner practitioner : people) {
            if (practitioner == null || practitioner.getId() == null || practitioner.getOrgId() == null) {
                continue;
            }
            Long loginOrgId = practitioner.getOrgId();
            // 登录科室不在本次站/科集合 → 跳过
            if (!allowedLoginOrgIds.contains(loginOrgId)) {
                continue;
            }
            Organization loginOrganization = organizationById.get(loginOrgId);
            // 登录科室不是护士站 → 不计入护士工作量站卡/科室池
            if (loginOrganization == null
                || loginOrganization.getClassEnum() != OrganizationClassification.NS) {
                continue;
            }
            Set<Long> merged = acc.get(loginOrgId);
            if (merged == null) {
                merged = new LinkedHashSet<>();
                acc.put(loginOrgId, merged);
            }
            merged.add(practitioner.getId());
        }
    }

    /**
     * 判断机构是否为启用护士站（分类 {@code NS}）。
     *
     * @param organizationId 机构主键
     * @return true=护士站
     */
    private boolean isNurseStationOrganization(Long organizationId) {
        if (organizationId == null) {
            return false;
        }
        Map<Long, Organization> byId = this.organizationQueryService.mapByIds(List.of(organizationId));
        Organization organization = byId.get(organizationId);
        if (organization == null) {
            return false;
        }
        return organization.getClassEnum() == OrganizationClassification.NS;
    }

    /**
     * 把某一平台角色在给定科室集合内的激活岗位并入 {@code orgId → practitionerIds}。
     *
     * @param acc              累积 Map（就地写入）
     * @param platformRoleCode 平台角色 code
     * @param orgIds           科室主键集合
     */
    private void mergeActiveRolePractitionerIdsByOrg(
        Map<Long, Set<Long>> acc,
        String platformRoleCode,
        Collection<Long> orgIds) {
        Long platformRoleId = this.platformRoleResolver.findRoleIdByCode(platformRoleCode);
        // 角色未配置 → 跳过该角色
        if (platformRoleId == null) {
            return;
        }
        Map<Long, Set<Long>> byOrg =
            this.practitionerRoleQueryService.mapPractitionerIdsByOrgIdForActiveRole(
                platformRoleId, orgIds);
        if (byOrg == null || byOrg.isEmpty()) {
            return;
        }
        for (Map.Entry<Long, Set<Long>> entry : byOrg.entrySet()) {
            Long orgId = entry.getKey();
            Set<Long> practitionerIds = entry.getValue();
            // 缺键或空集合跳过
            if (orgId == null || practitionerIds == null || practitionerIds.isEmpty()) {
                continue;
            }
            Set<Long> merged = acc.get(orgId);
            // 该科首次出现 → 新建
            if (merged == null) {
                merged = new LinkedHashSet<>();
                acc.put(orgId, merged);
            }
            merged.addAll(practitionerIds);
        }
    }

    /**
     * 解析拥有指定平台角色、岗位仍激活且挂在给定药房/库位上的医务人员主键集合。
     *
     * @param platformRoleCode 平台角色 code，发药调配为 {@code ROLE_PHARMACIST}
     * @param locationIds      药房 Location 主键集合；空时返回空集合
     * @return 医务人员主键集合
     */
    public Set<Long> resolvePractitionerIdsForActivePlatformRoleInLocations(
        String platformRoleCode,
        Collection<Long> locationIds) {
        Long platformRoleId = platformRoleResolver.findRoleIdByCode(platformRoleCode);
        if (platformRoleId == null) {
            return Collections.emptySet();
        }
        return practitionerRoleQueryService.listPractitionerIdsWithActiveRoleIdInLocations(
            platformRoleId, locationIds);
    }

    /**
     * 分页加载：在职且于给定药房/库位挂了激活平台角色的医务人员（默认剔除平台 admin）。
     *
     * <p>发药调配药师下拉：须同时具备药师岗且 {@code adm_pr_assign.location_id} 落在目标药房集合。</p>
     *
     * @param platformRoleCode 平台角色 code
     * @param locationIds      药房 Location 主键集合；空时返回空分页
     * @param searchKey        关键字
     * @param pageable         分页
     * @param includeInactive  是否含停用主档
     * @return 分页结果
     */
    public Page<Practitioner> pageActivePractitionersForPlatformRoleInLocations(
        String platformRoleCode,
        Collection<Long> locationIds,
        String searchKey,
        Pageable pageable,
        boolean includeInactive) {
        Set<Long> resolvedIds = this.copyAndExcludePlatformAdmin(
            this.resolvePractitionerIdsForActivePlatformRoleInLocations(platformRoleCode, locationIds),
            true);
        if (resolvedIds.isEmpty()) {
            return Page.empty(pageable);
        }
        return practitionerQueryService.pageActivePractitionersForPosition(
            resolvedIds, searchKey, pageable, includeInactive);
    }

    /**
     * 分页加载激活岗位上的在职医务人员（默认剔除平台 admin）。
     *
     * @param platformRoleCode 平台角色 code
     * @param orgId            科室主键；可空
     * @param searchKey        关键字
     * @param pageable         分页
     * @param includeInactive  是否含停用主档
     * @return 分页结果
     */
    public Page<Practitioner> pageActivePractitionersForPlatformRole(
        String platformRoleCode,
        Long orgId,
        String searchKey,
        Pageable pageable,
        boolean includeInactive) {
        return pageActivePractitionersForPlatformRole(
            platformRoleCode, orgId, searchKey, pageable, includeInactive, true);
    }

    /**
     * 分页加载激活岗位上的在职医务人员。
     *
     * @param platformRoleCode     平台角色 code
     * @param orgId                科室主键；可空
     * @param searchKey            关键字
     * @param pageable             分页
     * @param includeInactive      是否含停用主档
     * @param excludePlatformAdmin {@code true} 时剔除平台 admin / {@code ROLE_ADMIN} 岗；
     *                             日结岗池传 {@code false}，保留挂了业务岗的 admin
     * @return 分页结果
     */
    public Page<Practitioner> pageActivePractitionersForPlatformRole(
        String platformRoleCode,
        Long orgId,
        String searchKey,
        Pageable pageable,
        boolean includeInactive,
        boolean excludePlatformAdmin) {
        Set<Long> resolvedIds = this.copyAndExcludePlatformAdmin(
            resolvePractitionerIdsForActivePlatformRole(platformRoleCode, orgId),
            excludePlatformAdmin);
        if (resolvedIds.isEmpty()) {
            return Page.empty(pageable);
        }
        return practitionerQueryService.pageActivePractitionersForPosition(
            resolvedIds, searchKey, pageable, includeInactive);
    }

    /**
     * 库存初始化下拉：在职且于指定机构挂了该平台角色的医务人员。
     *
     * @param platformRoleCode {@code zxplat_roles.code}
     * @param organizationId   机构主键；{@code null} 时返回空列表
     * @return 人员实体列表（已剔除平台 admin）
     */
    public List<Practitioner> listActivePractitionersForPlatformRoleInOrganization(
        String platformRoleCode,
        Long organizationId) {
        Long platformRoleId = platformRoleResolver.findRoleIdByCode(platformRoleCode);
        if (platformRoleId == null) {
            return Collections.emptyList();
        }
        return listActivePractitionersForRoleInOrganization(platformRoleId, organizationId);
    }

    /**
     * 库存初始化下拉：在职且于指定机构挂了该平台角色的医务人员。
     *
     * <p>机构口径：{@code adm_pr_assign.org_id = organizationId} 且岗位仍激活。</p>
     *
     * @param platformRoleId 平台角色主键 {@code zxplat_roles.id}
     * @param organizationId 机构主键；{@code null} 时返回空列表
     * @return 人员实体列表，永不为 null（已剔除平台 admin）
     */
    public List<Practitioner> listActivePractitionersForRoleInOrganization(
        Long platformRoleId,
        Long organizationId) {
        if (organizationId == null || platformRoleId == null) {
            return Collections.emptyList();
        }
        Set<Long> resolvedPractitionerIds = this.copyAndExcludePlatformAdmin(
            resolvePractitionerIdsForActiveRole(platformRoleId, organizationId),
            true);
        if (resolvedPractitionerIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<Practitioner> acc = new ArrayList<>();
        int pageIndex = 0;
        while (true) {
            Page<Practitioner> page = practitionerQueryService.pageActivePractitionersForPosition(
                resolvedPractitionerIds,
                "",
                PageRequest.of(
                    pageIndex,
                    PractitionerOptionConstants.OPTION_SCAN_PAGE_SIZE,
                    Sort.by(Sort.Direction.ASC, FieldNameConstants.ID)));
            if (!page.hasContent()) {
                break;
            }
            for (Practitioner practitioner : page.getContent()) {
                if (practitioner == null || practitioner.getId() == null) {
                    continue;
                }
                acc.add(practitioner);
            }
            if (!page.hasNext()) {
                break;
            }
            pageIndex++;
        }
        return acc;
    }

    /**
     * 库存单据经手人下拉：按平台角色装载在职人员。
     *
     * <p>优先认 {@code adm_pr_assign} 且 {@code org_id = organizationId} 的会话科室命中；
     * 会话科室无命中时回退为「该角色全院激活岗位」（{@code org_id} 不收窄），
     * 避免前端仅注入登录人导致经手人下拉只剩一项。</p>
     *
     * @param platformRoleCode {@code zxplat_roles.code}
     * @param organizationId   会话机构主键；空则返回空列表
     * @return 人员列表，永不为 null（已剔除平台 admin）
     */
    public List<Practitioner> listActivePractitionersForInventoryDocHandlerRole(
        String platformRoleCode,
        Long organizationId) {
        if (organizationId == null) {
            return Collections.emptyList();
        }
        List<Practitioner> scoped =
            listActivePractitionersForPlatformRoleInOrganization(platformRoleCode, organizationId);
        if (!scoped.isEmpty()) {
            return scoped;
        }
        // 会话科室无岗位命中：回退角色全院激活人员，保证经手人下拉可用
        return listActivePractitionersForPlatformRole(platformRoleCode, null);
    }

    /**
     * 科室库存单据经手人下拉：全体在职医务人员（不按药师/库管岗位收窄）。
     *
     * <p>分页拉取在职主档，供科室盘点等场景下拉 + 拼音检索；剔除平台 admin。</p>
     *
     * @return 人员列表，永不为 null
     */
    public List<Practitioner> listAllActivePractitionersForInventoryDocHandlerSelect() {
        List<Practitioner> acc = new ArrayList<>();
        int pageIndex = 0;
        while (true) {
            Page<Practitioner> page = practitionerQueryService.pageActivePractitionersForPosition(
                null,
                "",
                PageRequest.of(
                    pageIndex,
                    PractitionerOptionConstants.OPTION_SCAN_PAGE_SIZE,
                    Sort.by(Sort.Direction.ASC, FieldNameConstants.ID)),
                false);
            if (!page.hasContent()) {
                break;
            }
            for (Practitioner practitioner : page.getContent()) {
                if (practitioner == null || practitioner.getId() == null) {
                    continue;
                }
                acc.add(practitioner);
            }
            if (!page.hasNext()) {
                break;
            }
            pageIndex++;
        }
        return this.platformAdminExcludeSupport.excludePlatformAdmin(acc);
    }

    /**
     * 业务选型下拉：从岗位命中主键集合中剔除平台 admin 与激活 {@code ROLE_ADMIN} 岗。
     *
     * @param resolvedIds          岗位命中主键；可空
     * @param excludePlatformAdmin {@code false} 时原样返回（日结岗池）
     * @return 可查询主键集合；空输入或剔空后返回空集合
     */
    private Set<Long> copyAndExcludePlatformAdmin(Set<Long> resolvedIds, boolean excludePlatformAdmin) {
        if (resolvedIds == null || resolvedIds.isEmpty()) {
            return Collections.emptySet();
        }
        if (!excludePlatformAdmin) {
            return resolvedIds;
        }
        LinkedHashSet<Long> copy = new LinkedHashSet<>(resolvedIds);
        // 激活系统管理员岗人员不入业务选型下拉（与发药调配/麻醉医师同口径）
        Set<Long> adminRolePractitionerIds =
            this.resolvePractitionerIdsForActivePlatformRole(PlatformRoleCodeConstants.ROLE_ADMIN, null);
        if (adminRolePractitionerIds != null && !adminRolePractitionerIds.isEmpty()) {
            copy.removeAll(adminRolePractitionerIds);
        }
        // 平台用户名 admin 绑定医务人员兜底（未挂 ROLE_ADMIN 岗时仍剔除）
        Long adminPractitionerId = this.platformAdminExcludeSupport.findPlatformAdminPractitionerIdOrNull();
        if (adminPractitionerId != null) {
            copy.remove(adminPractitionerId);
        }
        if (copy.isEmpty()) {
            return Collections.emptySet();
        }
        return copy;
    }
}
