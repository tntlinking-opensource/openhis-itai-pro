/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.nurseworkload.support;

import com.zxplat.domain.administration.devicedefinition.entity.DeviceDefinition;
import com.zxplat.domain.administration.devicedefinition.service.DeviceDefinitionQueryService;
import com.zxplat.domain.clinical.procedure.queries.NurseWorkloadPageQuery;
import com.zxplat.domain.clinical.procedure.queries.model.NurseExecutionWorkloadDetailQueryModel;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.share.constants.NurseWorkloadConstants;
import com.zxplat.domain.share.enums.EncounterClass;
import com.zxplat.domain.workflow.devicedispense.entity.DeviceDispense;
import com.zxplat.domain.workflow.devicedispense.service.DeviceDispenseQueryService;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.application.shared.nursestation.DeviceAutoInventoryDeductSettingResolver;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 护士工作量读路径 scope 预解析（application/report/nurseworkload/support；AS-RPT-002 IF-RPT-NWL-02～05）。
 *
 * <p>编排 Procedure / ServiceRequest / DeviceDefinition / DeviceDispense 读侧；不写库。
 * 须在调用 {@code ProcedureQueryService} / {@code DeviceDispenseQueryService} 护士工作量方法前执行。
 * 诊疗与耗材 IF 可按需只 enrich 本侧 map，避免互扫无关聚合。</p>
 *
 * <p>门诊/住院域写 {@code resolvedEncounterClassCode}，事实扫描走 Encounter.class EXISTS；
 * <strong>禁止</strong>预装月窗相交的全部住院就诊 id 再巨型 IN。SR 类目按净执行事实 requestId 批量 enrich。</p>
 */
@Component
@RequiredArgsConstructor
public class NurseWorkloadLoader {

    private final ProcedureQueryService procedureQueryService;
    private final ServiceRequestQueryService serviceRequestQueryService;
    private final DeviceDefinitionQueryService deviceDefinitionQueryService;
    private final DeviceDispenseQueryService deviceDispenseQueryService;
    private final DeviceAutoInventoryDeductSettingResolver deviceAutoInventoryDeductSettingResolver;

    /**
     * 预解析就诊 class，并 enrich 诊疗类目与耗材 hvcm（兼容旧调用，两侧均加载）。
     *
     * @param query 须含 {@code encounterScope}、{@code dateFrom}/{@code dateTo}
     * @throws IllegalArgumentException 参数非法（与 AS EX-RPT-NWL-102 语义对齐，由应用层转换提示语）
     */
    public void prepareNurseWorkloadQueryScopes(NurseWorkloadPageQuery query) {
        this.prepareNurseWorkloadQueryScopes(query, true, true);
    }

    /**
     * 按需预解析：写 class 供 EXISTS；仅加载当前 IF 需要的跨聚合 enrich map。
     *
     * @param query                 须含 {@code encounterScope}、{@code dateFrom}/{@code dateTo}
     * @param needExecutionCategory {@code true} 时按净执行事实 requestId 批量 enrich SR.category_enum
     * @param needConsumableHvcm    {@code true} 时批量 enrich 耗材 hvcm_flag（耗材 IF）
     * @throws IllegalArgumentException 参数非法
     */
    public void prepareNurseWorkloadQueryScopes(
        NurseWorkloadPageQuery query,
        boolean needExecutionCategory,
        boolean needConsumableHvcm) {
        // Gate：报表必填筛选项，非法直接拒绝（Support 层抛 IAE，应用层映射用户提示）
        if (query == null) {
            throw new IllegalArgumentException("nurse workload query is required");
        }
        if (StringUtils.isEmpty(query.getEncounterScope())) {
            throw new IllegalArgumentException("encounterScope is required");
        }
        if (query.getDateFrom() == null || query.getDateTo() == null) {
            throw new IllegalArgumentException("dateFrom and dateTo are required");
        }
        if (query.getDateFrom().isAfter(query.getDateTo())) {
            throw new IllegalArgumentException("dateFrom must not be after dateTo");
        }
        // Pre：门诊/住院 → Encounter.class_enum；事实扫描走 EXISTS，禁止预装住院月窗数万 IMP id
        String encounterClassCode = this.resolveEncounterClassCode(query.getEncounterScope());
        query.setResolvedEncounterClassCode(encounterClassCode);
        query.setResolvedEncounterScope(Collections.emptyList());
        query.setDeviceAutoInventoryDeductEnabled(this.deviceAutoInventoryDeductSettingResolver.isEnabled());
        // Pre：未显式指定时默认排除 TECH 归属 SR（护士口径）；医技报表须事先写入 ONLY_TECH
        if (StringUtils.isEmpty(query.getServiceRequestOrgClassMode())) {
            query.setServiceRequestOrgClassMode(NurseWorkloadConstants.SR_ORG_CLASS_MODE_EXCLUDE_TECH);
        }
        // Pre：诊疗 IF 才按净执行事实 requestId 拉 SR.category_enum；禁月窗全就诊 SR
        if (needExecutionCategory) {
            query.setCategoryEnumByServiceRequestId(this.buildCategoryEnumMapFromNetProcedures(query));
        } else {
            query.setCategoryEnumByServiceRequestId(Map.of());
        }
        // Pre：耗材 IF 才拉候选发放 + hvcm；诊疗 IF 跳过
        if (needConsumableHvcm) {
            query.setHvcmFlagByDeviceDefId(this.buildHvcmFlagMapForConsumableCandidates(query));
        } else {
            query.setHvcmFlagByDeviceDefId(Map.of());
        }
    }

    /**
     * 先 EXISTS 扫净执行事实，再按 requestId 批量解析 SR 类目（写入 query 供汇总/明细复用缓存）。
     *
     * @param query 已写 class / 空 scope / 扣库开关的预解析查询
     * @return serviceRequestId → categoryEnum
     */
    private Map<Long, String> buildCategoryEnumMapFromNetProcedures(NurseWorkloadPageQuery query) {
        // Pre：空 map 先扫事实（list 会写入同窗缓存，后续汇总/页脚直接复用）
        query.setCategoryEnumByServiceRequestId(Map.of());
        List<NurseExecutionWorkloadDetailQueryModel> details =
            this.procedureQueryService.listNurseExecutionWorkloadDetail(query);
        Set<Long> serviceRequestIds = new LinkedHashSet<>();
        for (NurseExecutionWorkloadDetailQueryModel detail : details) {
            if (detail != null && detail.getServiceRequestId() != null) {
                serviceRequestIds.add(detail.getServiceRequestId());
            }
        }
        if (serviceRequestIds.isEmpty()) {
            return Map.of();
        }
        return this.serviceRequestQueryService.mapCategoryEnumByServiceRequestIds(serviceRequestIds);
    }

    /**
     * 按候选耗材发放行收集 deviceDefId 并批量解析 hvcm_flag。
     *
     * @param query 已写入 class / 空 scope 与耗材开关的预解析查询
     * @return deviceDefId → hvcmFlag
     */
    private Map<Long, Boolean> buildHvcmFlagMapForConsumableCandidates(NurseWorkloadPageQuery query) {
        List<DeviceDispense> candidates =
            this.deviceDispenseQueryService.listNurseConsumableWorkloadCandidateDispenses(query);
        Set<Long> deviceDefIds = new LinkedHashSet<>();
        for (DeviceDispense row : candidates) {
            if (row != null && row.getDeviceDefId() != null) {
                deviceDefIds.add(row.getDeviceDefId());
            }
        }
        if (deviceDefIds.isEmpty()) {
            return Map.of();
        }
        List<DeviceDefinition> definitions = this.deviceDefinitionQueryService.getAllDeviceDefinitions(deviceDefIds);
        Map<Long, Boolean> hvcmByDeviceDefId = new HashMap<>();
        for (DeviceDefinition definition : definitions) {
            if (definition == null || definition.getId() == null) {
                continue;
            }
            hvcmByDeviceDefId.put(definition.getId(), definition.getHvcmFlag());
        }
        return hvcmByDeviceDefId;
    }

    /**
     * 将页面 encounterScope 映射为 Encounter 存储码。
     *
     * @param encounterScope OUTPATIENT / INPATIENT
     * @return AMB / IMP
     */
    private String resolveEncounterClassCode(String encounterScope) {
        if (NurseWorkloadConstants.ENCOUNTER_SCOPE_INPATIENT.equals(encounterScope)) {
            return EncounterClass.IMP.getCode();
        }
        if (NurseWorkloadConstants.ENCOUNTER_SCOPE_OUTPATIENT.equals(encounterScope)) {
            return EncounterClass.AMB.getCode();
        }
        throw new IllegalArgumentException("unsupported encounterScope: " + encounterScope);
    }
}
