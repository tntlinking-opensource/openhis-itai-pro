/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.surgeryanesthworkstation;

import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitionerrole.service.PractitionerRoleQueryService;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 手麻工作站科室管辖：从人员维护「手麻科室」岗位块解析可见入院科室主键。
 *
 * <p>与登录科室分轨：不切换登录即可看配置科室下患者；空配置时工作站队列无患者。
 * 左侧筛选类比护士站病区：勾选子集收窄，未勾选=管辖内全部。</p>
 */
@Component
@RequiredArgsConstructor
public class SurgeryAnesthWorkstationOrgScopeSupport {

    /** 岗位读服务：收集 {@code SURGERY_ANESTH_ORG} 管辖科室。 */
    private final PractitionerRoleQueryService practitionerRoleQueryService;

    /** 机构读服务：手麻科室选项名称。 */
    private final OrganizationQueryService organizationQueryService;

    /**
     * 解析当前医务人员手麻科室管辖主键（去重保序）。
     *
     * @param practitionerId 医务人员主键
     * @return 手麻科室主键列表；无配置时为空列表（非 null）
     */
    public List<Long> resolveSurgeryAnesthOrganizationIds(Long practitionerId) {
        if (practitionerId == null) {
            return List.of();
        }
        List<Long> raw = this.practitionerRoleQueryService.collectSurgeryAnesthOrganizationIds(practitionerId);
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> distinct = new LinkedHashSet<>();
        for (Long orgId : raw) {
            if (orgId != null) {
                distinct.add(orgId);
            }
        }
        return new ArrayList<>(distinct);
    }

    /**
     * 生效手麻科室：勾选与管辖求交；未勾选则用全部管辖。
     *
     * <p>类护士站：未选病区看管辖并集；勾选后仅看勾选科室。越权勾选会被丢掉。</p>
     *
     * @param practitionerId           医务人员主键
     * @param requestedOrganizationIds 前端勾选；空/null=管辖内全部
     * @return 生效科室主键；无管辖或求交空则为空列表
     */
    public List<Long> resolveEffectiveOrganizationIds(
        Long practitionerId, List<Long> requestedOrganizationIds) {
        List<Long> allowed = this.resolveSurgeryAnesthOrganizationIds(practitionerId);
        // 未配手麻科室：队列应空，禁止扫全院
        if (allowed.isEmpty()) {
            return List.of();
        }
        // 未勾选：与护士站未选病区一致，看管辖全部
        if (requestedOrganizationIds == null || requestedOrganizationIds.isEmpty()) {
            return allowed;
        }
        LinkedHashSet<Long> allowedSet = new LinkedHashSet<>(allowed);
        List<Long> effective = new ArrayList<>();
        for (Long orgId : requestedOrganizationIds) {
            // 仅保留管辖内勾选，防止前端伪造科室扫全院
            if (orgId != null && allowedSet.contains(orgId)) {
                effective.add(orgId);
            }
        }
        return effective;
    }

    /**
     * 手麻科室下拉选项（人员配置顺序；缺名机构跳过）。
     *
     * @param practitionerId 医务人员主键
     * @return OptionDto 列表；未配置时为空
     */
    public List<OptionDto> listSurgeryAnesthOrganizationOptions(Long practitionerId) {
        List<Long> orgIds = this.resolveSurgeryAnesthOrganizationIds(practitionerId);
        if (orgIds.isEmpty()) {
            return List.of();
        }
        Map<Long, Organization> orgById = this.organizationQueryService.mapByIds(orgIds);
        List<OptionDto> options = new ArrayList<>();
        long sort = 1L;
        for (Long orgId : orgIds) {
            Organization org = orgById.get(orgId);
            // 机构已删或越租户：跳过，避免空白选项
            if (org == null) {
                continue;
            }
            String name = org.getName();
            if (name == null || name.isBlank()) {
                continue;
            }
            OptionDto option = new OptionDto(sort, String.valueOf(orgId), name);
            option.setPyStr(org.getPyStr());
            option.setWbStr(org.getWbStr());
            options.add(option);
            sort++;
        }
        return options;
    }

    /**
     * 要求已配置至少一家手麻科室；写路径（校对/执行）禁止空管辖。
     *
     * @param practitionerId 医务人员主键
     * @param errorCode      业务错误码
     * @return 非空手麻科室主键列表
     * @throws BusinessException 未配置手麻科室
     */
    public List<Long> requireSurgeryAnesthOrganizationIds(Long practitionerId, String errorCode) {
        List<Long> orgIds = this.resolveSurgeryAnesthOrganizationIds(practitionerId);
        // 写路径必须有管辖边界，否则拒绝
        if (orgIds.isEmpty()) {
            throw new BusinessException(errorCode, "请先在人员维护中配置手麻科室");
        }
        return orgIds;
    }

    /**
     * 就诊入院科室是否落在手麻管辖内。
     *
     * @param organizationId 就诊 organization_id
     * @param allowedOrgIds  手麻科室集合
     * @return 命中时 true
     */
    public boolean isOrganizationInScope(Long organizationId, List<Long> allowedOrgIds) {
        if (organizationId == null || allowedOrgIds == null || allowedOrgIds.isEmpty()) {
            return false;
        }
        return allowedOrgIds.contains(organizationId);
    }
}
