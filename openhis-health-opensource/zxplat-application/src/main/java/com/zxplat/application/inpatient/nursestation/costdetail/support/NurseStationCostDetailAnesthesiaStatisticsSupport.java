/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.costdetail.support;

import com.zxplat.application.shared.nursestation.InpatientNurseStationAnesthesiaApplyScopeSupport;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.InpatientNurseStationCostDetailChargeRow;
import com.zxplat.domain.medication.medicationrequest.entity.MedicationRequest;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.workflow.devicerequest.queries.model.DeviceRequestListModel;
import com.zxplat.domain.workflow.devicerequest.service.DeviceRequestQueryService;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 费用明细「麻醉统计」筛选：麻醉申请执行费用 + <strong>麻醉划价</strong>费用。
 *
 * <p>分码硬口径（与护士划价、手术划价互斥）：</p>
 * <ul>
 *   <li>{@code anesthesia-execute} / {@code anesthesia-pricing}：直接进统计；</li>
 *   <li>{@code nurse-pricing} / {@code surgery-pricing} / {@code surgery-execute}：
 *       <strong>永不</strong>进麻醉统计；</li>
 *   <li>其余来源：仍可按 AA 方号 / 麻醉父锚点 + based_on 子请求命中（存量执行等）。</li>
 * </ul>
 *
 * <p>绑定 **BR-IP-CDT-022** 麻醉侧 / **BR-IP-ANES-WS-007**；实现供麻醉工作站
 * {@code anesthesiaStatisticsOnly=true} 读路径复用。</p>
 */
@Component
@RequiredArgsConstructor
public class NurseStationCostDetailAnesthesiaStatisticsSupport {

    private final ServiceRequestQueryService serviceRequestQueryService;
    private final MedicationRequestQueryService medicationRequestQueryService;
    private final DeviceRequestQueryService deviceRequestQueryService;
    private final InpatientNurseStationAnesthesiaApplyScopeSupport anesthesiaApplyScopeSupport;

    /**
     * 按麻醉统计开关收窄费用行。
     *
     * @param rows                      已进窗收费行
     * @param encounterId               当前就诊
     * @param anesthesiaStatisticsOnly  true=仅麻醉统计口径；false/空=不过滤
     * @return 收窄后的行（新列表）；未开启时原样返回
     */
    public List<InpatientNurseStationCostDetailChargeRow> filterChargeRowsByAnesthesiaStatistics(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Long encounterId,
        Boolean anesthesiaStatisticsOnly) {
        // 未勾选：保持全量费用口径
        if (!Boolean.TRUE.equals(anesthesiaStatisticsOnly)) {
            if (rows == null) {
                return new ArrayList<>();
            }
            return rows;
        }
        if (rows == null || rows.isEmpty() || encounterId == null) {
            return new ArrayList<>();
        }
        // Pre：AA 父锚点 + based_on 子请求（仅辅助存量命中；类型直命中不依赖本集合）
        Set<Long> eligibleServiceIds = this.resolveEligibleServiceIds(encounterId);
        List<InpatientNurseStationCostDetailChargeRow> kept = new ArrayList<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            if (charge == null) {
                continue;
            }
            String generateSource = charge.getGenerateSourceEnum();
            // 异域分码：护士划价 / 手术划价 / 手术执行永不进麻醉统计
            if (GenerateSource.NURSE_PRICING.getCode().equals(generateSource)
                || GenerateSource.SURGERY_PRICING.getCode().equals(generateSource)
                || GenerateSource.SURGERY_EXECUTE.getCode().equals(generateSource)) {
                continue;
            }
            // 麻醉执行 / 麻醉划价：类型直命中，进统计（不依赖 AA 父锚点集合）
            if (GenerateSource.ANESTHESIA_EXECUTE.getCode().equals(generateSource)
                || GenerateSource.ANESTHESIA_PRICING.getCode().equals(generateSource)) {
                kept.add(row);
                continue;
            }
            // 方号已落 AA：存量执行等（已排除护士/手术分码）仍可进统计
            if (anesthesiaApplyScopeSupport.matchesAnesthesiaApply(charge.getPrescriptionNo())) {
                kept.add(row);
                continue;
            }
            Long serviceId = charge.getServiceId();
            // 麻醉父锚点或 based_on 子请求：异域分码已剔除后按 service_id 命中
            if (serviceId != null && eligibleServiceIds.contains(serviceId)) {
                kept.add(row);
            }
        }
        return kept;
    }

    /**
     * 解析麻醉统计可展示的 service_id 集合（AA 父申请 + based_on 子请求）。
     *
     * <p>子请求仅用于 service_id 命中；其上若 Charge 为护士/手术分码，
     * 仍由 {@link #filterChargeRowsByAnesthesiaStatistics} 按类型剔除。</p>
     *
     * @param encounterId 就诊主键
     * @return 可命中的上游业务主键集合
     */
    private Set<Long> resolveEligibleServiceIds(Long encounterId) {
        LinkedHashSet<Long> anesthServiceRequestIds = new LinkedHashSet<>();
        LinkedHashSet<Long> anesthMedicationRequestIds = new LinkedHashSet<>();
        // Pre：就诊下全部 SR，按 AA 方号收麻醉申请父项
        List<ServiceRequest> serviceRequests =
            serviceRequestQueryService.listByEncounterIds(Collections.singletonList(encounterId));
        for (ServiceRequest serviceRequest : serviceRequests) {
            if (serviceRequest == null || serviceRequest.getId() == null) {
                continue;
            }
            if (anesthesiaApplyScopeSupport.matchesAnesthesiaApply(serviceRequest.getPrescriptionNo())) {
                anesthServiceRequestIds.add(serviceRequest.getId());
            }
        }
        // Pre：就诊下药嘱，按 AA 方号收麻醉申请药品父项
        List<MedicationRequestListQueryModel> medicationRequests =
            medicationRequestQueryService.listMedicationRequestsByEncounter(encounterId);
        for (MedicationRequestListQueryModel medicationRequest : medicationRequests) {
            if (medicationRequest == null || medicationRequest.getId() == null) {
                continue;
            }
            if (anesthesiaApplyScopeSupport.matchesAnesthesiaApply(medicationRequest.getPrescriptionNo())) {
                anesthMedicationRequestIds.add(medicationRequest.getId());
            }
        }
        LinkedHashSet<Long> eligible = new LinkedHashSet<>();
        eligible.addAll(anesthServiceRequestIds);
        eligible.addAll(anesthMedicationRequestIds);
        // Pre：手麻计费挂父——based_on 指向麻醉申请父项的子请求
        this.appendBasedOnChildServiceIds(
            eligible, TableNameConstants.WKF_SERVICE_REQUEST, anesthServiceRequestIds);
        this.appendBasedOnChildServiceIds(
            eligible, TableNameConstants.MED_MEDICATION_REQUEST, anesthMedicationRequestIds);
        return eligible;
    }

    /**
     * 追加 based_on 挂靠指定父表/父主键集合的子诊疗、耗材、药嘱主键。
     *
     * @param eligible       结果集合（就地追加）
     * @param basedOnTable   父申请物理表
     * @param basedOnIds     父申请主键集合
     */
    private void appendBasedOnChildServiceIds(
        Set<Long> eligible,
        String basedOnTable,
        Set<Long> basedOnIds) {
        if (eligible == null || StringUtils.isEmpty(basedOnTable) || basedOnIds == null || basedOnIds.isEmpty()) {
            return;
        }
        HashSet<Long> distinctParentIds = new HashSet<>();
        for (Long basedOnId : basedOnIds) {
            if (basedOnId != null) {
                distinctParentIds.add(basedOnId);
            }
        }
        if (distinctParentIds.isEmpty()) {
            return;
        }
        // 诊疗划价子请求
        List<ServiceRequest> childServices =
            serviceRequestQueryService.listServiceRequestsByBasedOnAnchors(basedOnTable, distinctParentIds);
        for (ServiceRequest child : childServices) {
            if (child != null && child.getId() != null) {
                eligible.add(child.getId());
            }
        }
        // 耗材划价子请求
        List<DeviceRequestListModel> childDevices =
            deviceRequestQueryService.listDeviceRequestsByBasedOnAnchors(basedOnTable, distinctParentIds);
        for (DeviceRequestListModel child : childDevices) {
            if (child != null && child.getId() != null) {
                eligible.add(child.getId());
            }
        }
        // 药品划价子请求（若存在挂麻醉申请父项的药嘱补费）
        List<MedicationRequest> childMedications =
            medicationRequestQueryService.listByBasedOnAnchors(basedOnTable, distinctParentIds);
        for (MedicationRequest child : childMedications) {
            if (child != null && child.getId() != null) {
                eligible.add(child.getId());
            }
        }
    }
}
