/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.surgeryanesth.support;

import com.zxplat.application.shared.practitioner.PractitionerRoleScopeLoader;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.share.constants.PlatformRoleCodeConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.util.StringUtils;
import com.zxplat.framework.identity.application.RolePlatformConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 巡回护士下拉：激活 {@code ROLE_CIRCULATING_NURSE} 岗位的医务人员。
 *
 * <p>院点全院按角色收窄，与麻醉医师下拉同口径。默认剔除平台 admin /
 * {@code ROLE_ADMIN} 岗，并兜底排除展示名为 admin 的人员。</p>
 *
 * <p>供手麻 Init 与病案首页手术行等场景复用。</p>
 */
@Component
@RequiredArgsConstructor
public class CirculatingNurseOptionSupport {

    /** 岗位 → 人员（含平台 admin 剔除）。 */
    private final PractitionerRoleScopeLoader practitionerRoleScopeLoader;

    /**
     * 加载巡回护士下拉（角色=巡回护士，排除 admin）。
     *
     * @return 选项；无巡回护士岗时为空列表
     */
    public List<OptionDto> loadCirculatingNurseOptions() {
        // Pre：激活 ROLE_CIRCULATING_NURSE，不按科室收窄；Loader 已剔 ROLE_ADMIN / 用户名 admin
        List<Practitioner> nurses =
            this.practitionerRoleScopeLoader.listActivePractitionersForPlatformRole(
                PlatformRoleCodeConstants.ROLE_CIRCULATING_NURSE, null, true);
        // Asm：去重保序；姓名 admin 再兜底剔除（无 ROLE_ADMIN 挂岗时）
        LinkedHashMap<Long, Practitioner> byId = new LinkedHashMap<>();
        if (nurses != null) {
            for (Practitioner practitioner : nurses) {
                // 空实体或无主键跳过
                if (practitioner == null || practitioner.getId() == null) {
                    continue;
                }
                // 平台内置 admin 展示名不入业务下拉
                if (this.isPlatformAdminDisplayName(practitioner.getName())) {
                    continue;
                }
                // 已收录则跳过，避免多岗位分配重复
                if (!byId.containsKey(practitioner.getId())) {
                    byId.put(practitioner.getId(), practitioner);
                }
            }
        }
        return this.toOptions(byId);
    }

    /**
     * 是否平台内置运维展示名（忽略大小写、首尾空白）。
     *
     * @param name 医务人员姓名
     * @return 是 admin 展示名时 true
     */
    private boolean isPlatformAdminDisplayName(String name) {
        if (StringUtils.isEmpty(name)) {
            return false;
        }
        return RolePlatformConstants.ADMIN_USERNAME.equalsIgnoreCase(name.trim());
    }

    /**
     * 医务人员 → 下拉选项。
     *
     * @param byId 有序人员 map
     * @return 选项列表
     */
    private List<OptionDto> toOptions(Map<Long, Practitioner> byId) {
        List<OptionDto> options = new ArrayList<>();
        Set<Map.Entry<Long, Practitioner>> entries = byId.entrySet();
        for (Map.Entry<Long, Practitioner> entry : entries) {
            Practitioner practitioner = entry.getValue();
            options.add(new OptionDto(
                practitioner.getId(),
                String.valueOf(practitioner.getId()),
                practitioner.getName()));
        }
        return options;
    }
}
