/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.anesthesiaworkstation.service;

import com.zxplat.application.inpatient.anesthesiaworkstation.constants.InpatientAnesthesiaWorkstationConstants;
import com.zxplat.application.inpatient.anesthesiaworkstation.request.PageAnesthesiaWorkstationPatientQueueRequest;
import com.zxplat.application.inpatient.anesthesiaworkstation.response.PageAnesthesiaWorkstationPatientQueueResponse;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationOrgScopeSupport;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationPatientQueueAssembler;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationPatientQueueSupport;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationPatientQueueSupport.SurgeryPresenceFilter;
import com.zxplat.application.shared.surgeryanesthworkstation.dto.SurgeryAnesthWorkstationPatientQueueItemDto;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.paging.PagedResultBuilder;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 住院麻醉工作站（麻醉师）：手麻科室筛选队列；仅巡回已校手术的患者（默认可）。
 *
 * <p>手术本体只读；麻醉开立/签发/发药后续挂接
 * {@code InpatientDoctorStationSurgeryAnesthAppService}。HTTP：
 * {@code POST /api/app/inpatientAnesthesiaWorkstation/{methodName}}。</p>
 */
@Service
@RequiredArgsConstructor
public class InpatientAnesthesiaWorkstationAppService {

    /** 当前医务人员。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;

    /** 手麻科室管辖与选项。 */
    private final SurgeryAnesthWorkstationOrgScopeSupport surgeryAnesthWorkstationOrgScopeSupport;

    /** 手麻队列读侧。 */
    private final SurgeryAnesthWorkstationPatientQueueSupport surgeryAnesthWorkstationPatientQueueSupport;

    /** 患者卡片组装。 */
    private final SurgeryAnesthWorkstationPatientQueueAssembler surgeryAnesthWorkstationPatientQueueAssembler;

    /**
     * 列出当前人员已配手麻科室（左侧筛选，与手术站同源）。
     *
     * @return 科室 Option；未配置时为空列表（不抛）
     */
    public List<OptionDto> listSurgeryAnesthOrganizations() {
        // Gate：须绑定医务人员
        Long practitionerId = this.currentPractitionerResolver.requirePractitionerId(
            InpatientAnesthesiaWorkstationConstants.EX_IP_ANES_WS_101,
            "未绑定医务人员，无法打开麻醉工作站");
        // Asm：手麻科室 Option
        return this.surgeryAnesthWorkstationOrgScopeSupport.listSurgeryAnesthOrganizationOptions(
            practitionerId);
    }

    /**
     * 分页患者队列：勾选手麻科室；默认在科 + 仅有巡回已校手术。
     *
     * <p>未配手麻科室返回空页（不抛）。{@code stayScope} 可切换查离院（对齐护士站在科、类预交金分段）。</p>
     *
     * @param request 分页、勾选科室、是否看全部、在院范围
     * @return 患者卡片分页
     */
    public PageAnesthesiaWorkstationPatientQueueResponse pagePatientQueue(
        PageAnesthesiaWorkstationPatientQueueRequest request) {
        // Gate：须绑定医务人员
        Long practitionerId = this.currentPractitionerResolver.requirePractitionerId(
            InpatientAnesthesiaWorkstationConstants.EX_IP_ANES_WS_101,
            "未绑定医务人员，无法打开麻醉工作站");
        boolean includeAll = request != null && Boolean.TRUE.equals(request.getIncludeAllPatients());
        List<Long> requestedOrgIds = null;
        String stayScope = null;
        // Pre：清洗勾选手麻科室 + 透传在院范围
        if (request != null) {
            requestedOrgIds = this.surgeryAnesthWorkstationPatientQueueSupport
                .normalizeRequestedOrganizationIds(request.getOrganizationIds());
            stayScope = request.getStayScope();
        }
        SurgeryPresenceFilter filter = SurgeryPresenceFilter.VERIFIED_SURGERY;
        // Pre：全部患者=不按已校手术门槛收窄（右侧仍只读已校手术）
        if (includeAll) {
            filter = SurgeryPresenceFilter.NONE;
        }
        // Pre：手麻科室轴分页（在科默认；stayScope 可查离院）
        Page<InpatientEncounterContextQueryModel> page =
            this.surgeryAnesthWorkstationPatientQueueSupport.pagePatientQueue(
                practitionerId, requestedOrgIds, filter, stayScope, request);
        // Asm：卡片行
        List<SurgeryAnesthWorkstationPatientQueueItemDto> rows =
            this.surgeryAnesthWorkstationPatientQueueAssembler.toPatientQueueItems(page.getContent());
        return PagedResultBuilder.build(new PageAnesthesiaWorkstationPatientQueueResponse(), rows, page);
    }
}
