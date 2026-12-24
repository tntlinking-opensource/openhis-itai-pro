/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.surgeryanesth.support;

import com.zxplat.application.shared.practitioner.PractitionerRoleScopeLoader;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.share.constants.PlatformRoleCodeConstants;
import com.zxplat.domain.share.utils.SearchCodeUtil;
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
 * 麻醉医师下拉：激活 {@code ROLE_ANESTHETIST}（麻醉师）+ 有住院出诊科室的 {@code ROLE_DOCTOR}。
 *
 * <p>局麻由术者/临床医生完成（含内科穿刺），故除麻醉师岗外并入住院科室挂医师岗的临床医生。
 * 院点全院按角色/住院出诊收窄；默认剔除平台 admin / {@code ROLE_ADMIN} 岗，
 * 并兜底排除展示名为 admin 的人员。选项透出 {@code pyStr}/{@code wbStr} 供拼音/五笔检索。</p>
 */
@Component
@RequiredArgsConstructor
public class SurgeryAnesthAnesthetistOptionSupport {

    /** 岗位 → 人员（含平台 admin 剔除）。 */
    private final PractitionerRoleScopeLoader practitionerRoleScopeLoader;

    /**
     * 加载麻醉医师下拉（麻醉师岗 ∪ 住院出诊医师岗，排除 admin）。
     *
     * @return 选项；无人命中时为空列表
     */
    public List<OptionDto> loadAnesthetistOptions() {
        // Pre：激活 ROLE_ANESTHETIST，不按出诊科室收窄；Loader 已剔 ROLE_ADMIN / 用户名 admin
        List<Practitioner> anesthetists =
            this.practitionerRoleScopeLoader.listActivePractitionersForPlatformRole(
                PlatformRoleCodeConstants.ROLE_ANESTHETIST, null, true);
        // Pre：有住院出诊科室的临床医生（ROLE_DOCTOR @ INPATIENT），供局麻/内科穿刺选术者
        List<Practitioner> inpatientDoctors =
            this.practitionerRoleScopeLoader.listActivePractitionersForInpatientDoctorDuty(
                PlatformRoleCodeConstants.ROLE_DOCTOR, null);
        // Asm：去重保序——先麻醉师、再住院出诊医生；姓名 admin 再兜底剔除
        LinkedHashMap<Long, Practitioner> byId = new LinkedHashMap<>();
        this.mergePractitioners(byId, anesthetists);
        this.mergePractitioners(byId, inpatientDoctors);
        return this.toOptions(byId);
    }

    /**
     * 将人员列表并入有序 map（跳过空实体、admin 展示名、已收录主键）。
     *
     * @param byId          有序人员 map
     * @param practitioners 待并入列表；可空
     */
    private void mergePractitioners(
        LinkedHashMap<Long, Practitioner> byId,
        List<Practitioner> practitioners) {
        if (practitioners == null) {
            return;
        }
        for (Practitioner practitioner : practitioners) {
            // 空实体或无主键跳过
            if (practitioner == null || practitioner.getId() == null) {
                continue;
            }
            // 平台内置 admin 展示名不入业务下拉
            if (this.isPlatformAdminDisplayName(practitioner.getName())) {
                continue;
            }
            // 已收录则跳过，避免麻醉师兼住院出诊岗重复
            if (!byId.containsKey(practitioner.getId())) {
                byId.put(practitioner.getId(), practitioner);
            }
        }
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
     * 医务人员 → 下拉选项（含拼音/五笔检索码）。
     *
     * @param byId 有序人员 map
     * @return 选项列表
     */
    private List<OptionDto> toOptions(Map<Long, Practitioner> byId) {
        List<OptionDto> options = new ArrayList<>();
        Set<Map.Entry<Long, Practitioner>> entries = byId.entrySet();
        for (Map.Entry<Long, Practitioner> entry : entries) {
            Practitioner practitioner = entry.getValue();
            OptionDto option = new OptionDto(
                practitioner.getId(),
                String.valueOf(practitioner.getId()),
                practitioner.getName());
            // 检索码：主档优先；空则按姓名即时生成，供前端拼音/五笔 filterable
            option.setPyStr(this.resolvePyStr(practitioner));
            option.setWbStr(this.resolveWbStr(practitioner));
            options.add(option);
        }
        return options;
    }

    /**
     * 解析拼音检索码：主档非空用主档，否则按姓名生成。
     *
     * @param practitioner 医务人员
     * @return 拼音码；姓名空时为空串
     */
    private String resolvePyStr(Practitioner practitioner) {
        if (practitioner == null) {
            return "";
        }
        if (StringUtils.isNotEmpty(practitioner.getPyStr())) {
            return practitioner.getPyStr().trim();
        }
        String name = practitioner.getName();
        if (StringUtils.isEmpty(name)) {
            return "";
        }
        return SearchCodeUtil.toPyStr(name.trim());
    }

    /**
     * 解析五笔检索码：主档非空用主档，否则按姓名生成。
     *
     * @param practitioner 医务人员
     * @return 五笔码；姓名空时为空串
     */
    private String resolveWbStr(Practitioner practitioner) {
        if (practitioner == null) {
            return "";
        }
        if (StringUtils.isNotEmpty(practitioner.getWbStr())) {
            return practitioner.getWbStr().trim();
        }
        String name = practitioner.getName();
        if (StringUtils.isEmpty(name)) {
            return "";
        }
        return SearchCodeUtil.toWbStr(name.trim());
    }
}
