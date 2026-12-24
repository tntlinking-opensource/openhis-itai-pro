/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.returnmedicine.support;

import com.zxplat.application.shared.advice.OrderCatalogDisplayAssembler;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.queries.model.ReturnMedicineDetailReadRow;
import com.zxplat.domain.medication.medicationdispense.query.ReturnMedicineDetailQuery;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.medication.medicationrequest.entity.MedicationRequest;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 住院退药明细读组装：以待退/已退<strong>发放行</strong>为主（AS-IP-PHA-003 IF-IPR-03）。
 *
 * <p>退药与原正向发药单<strong>无</strong>读写关联：待退 REFUND 行在 {@code createPendingRefundDispense} 时已复制批号/追溯码；
 * 药名/批号/数量取自发放行 + 药品定义。原药嘱（{@code med_req_id}）仅用于补开立医生名：
 * 药嘱已删、软删或不存在时<strong>不报错</strong>，医生名回落空串，明细行仍返回。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientReturnMedicineDetailLoader {

    private final MedicationDispenseQueryService medicationDispenseQueryService;
    private final MedicationRequestQueryService medicationRequestQueryService;
    private final PractitionerQueryService practitionerQueryService;
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;
    private final TerminologyOptionLoader terminologyOptionLoader;

    /**
     * 查询住院退药明细行列表。
     *
     * @param query 就诊主键与可选退药状态过滤
     * @return 明细行；就诊为空时返回空列表
     */
    public List<ReturnMedicineDetailReadRow> listReturnMedicineDetails(ReturnMedicineDetailQuery query) {
        if (query == null || query.getEncounterId() == null) {
            return new ArrayList<>();
        }
        // Pre：按就诊 + 退药态 + 库房 + 申请退药时段（created_at）拉待退/已退发放事实
        List<MedicationDispense> filtered = this.medicationDispenseQueryService.listInpatientReturnMedicationDispensesForDetail(
            query.getEncounterId(),
            query.getRefundStatus(),
            query.getLocationIds(),
            query.getStartDate(),
            query.getEndDate());
        if (filtered.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> medReqIds = new LinkedHashSet<>();
        Set<Long> applicantUserIds = new LinkedHashSet<>();
        for (MedicationDispense md : filtered) {
            if (md.getMedReqId() != null) {
                medReqIds.add(md.getMedReqId());
            }
            if (md.getCreatedBy() != null) {
                applicantUserIds.add(md.getCreatedBy());
            }
        }
        // Pre：原药嘱仅富化开立医生；map 已排除软删/缺失，缺键不抛错
        Map<Long, MedicationRequest> medReqById = this.medicationRequestQueryService.mapEntitiesByIds(medReqIds);
        Set<Long> practitionerIds = new HashSet<>();
        for (MedicationRequest req : medReqById.values()) {
            this.collectRequesterId(practitionerIds, req);
        }
        Map<Long, Practitioner> practitionerById = this.loadPractitioners(practitionerIds);
        // Pre：申请退药人——created_by 为平台用户 id，经绑定医务人员回落姓名；兼兼容误存 practitionerId
        Map<Long, String> applicantNameByCreatedBy = this.mapApplicantNameByCreatedByIds(applicantUserIds);
        Map<Long, MedicationDefinition> medicationById = this.loadMedicationDefinitions(filtered);
        Map<String, String> unitLabelByCode =
            this.terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.UNIT_CODE);
        List<ReturnMedicineDetailReadRow> rows = new ArrayList<>();
        for (MedicationDispense md : filtered) {
            ReturnMedicineDetailReadRow row = new ReturnMedicineDetailReadRow();
            row.setDispenseId(md.getId());
            row.setRequestId(md.getMedReqId());
            row.setItemId(md.getMedicationId());
            row.setItemBusNo(this.resolveMedicationBusNo(medicationById, md.getMedicationId()));
            row.setItemName(this.resolveMedicationName(medicationById, md.getMedicationId()));
            row.setLotNumber(this.resolveLotNumber(md));
            row.setQuantity(this.absReturnMedicineQuantity(md.getDispenseQuantity(), md.getQuantity()));
            String unitCode = StringUtils.defaultString(md.getUnitCode());
            row.setUnitCode(unitCode);
            row.setUnitCodeText(OrderCatalogDisplayAssembler.resolveCategoryDisplay(unitLabelByCode, unitCode));
            row.setDoctorName(this.resolveDoctorName(practitionerById, medReqById.get(md.getMedReqId())));
            row.setApplicantName(this.resolveApplicantName(applicantNameByCreatedBy, md.getCreatedBy()));
            // 申请退药时间：退药单生成 created_at，供前端按日分块
            row.setApplyTime(md.getCreatedAt());
            DispenseStatus st = md.getStatusEnum();
            if (st != null) {
                row.setRefundEnum(st.getCode());
                // 枚举文案是「拒绝发药」，住院退药驳回对药房展示「已驳回」并带原因
                if (DispenseStatus.DECLINED.equals(st)
                    && MedicationDispenseType.REFUND.equals(md.getDispenseEnum())) {
                    row.setRefundEnumText("已驳回");
                    row.setRejectReasonText(StringUtils.defaultString(md.getNotPerformedReasonEnum()));
                } else {
                    row.setRefundEnumText(st.getDisplay());
                    row.setRejectReasonText(GeneralSharedConstants.EMPTY_STRING);
                }
            } else {
                row.setRefundEnum(GeneralSharedConstants.EMPTY_STRING);
                row.setRefundEnumText(GeneralSharedConstants.EMPTY_STRING);
                row.setRejectReasonText(GeneralSharedConstants.EMPTY_STRING);
            }
            row.setServiceTable(TableNameConstants.MED_MEDICATION_REQUEST);
            row.setTraceNo(this.resolveTraceNo(md));
            row.setBusNo(this.resolveBusNo(md));
            rows.add(row);
        }
        return rows;
    }

    /**
     * 按待退行 {@code created_by} 批量解析申请退药人姓名。
     *
     * <p>优先按用户绑定医务人员；未命中时再按医务人员主键回落（历史误存兼容）。</p>
     *
     * @param createdByIds 审计 created_by 集合
     * @return createdBy → 姓名
     */
    private Map<Long, String> mapApplicantNameByCreatedByIds(Set<Long> createdByIds) {
        Map<Long, String> nameByCreatedBy = new HashMap<>();
        if (createdByIds == null || createdByIds.isEmpty()) {
            return nameByCreatedBy;
        }
        // Pre：用户 id → 绑定医务人员姓名
        for (Practitioner p : this.practitionerQueryService.listActivePractitionersByBoundUserIds(createdByIds)) {
            if (p == null || p.getUserId() == null || StringUtils.isEmpty(p.getName())) {
                continue;
            }
            if (!nameByCreatedBy.containsKey(p.getUserId())) {
                nameByCreatedBy.put(p.getUserId(), p.getName());
            }
        }
        // Pre：剩余未命中键按医务人员主键再试
        Set<Long> unresolved = new LinkedHashSet<>();
        for (Long id : createdByIds) {
            if (id != null && !nameByCreatedBy.containsKey(id)) {
                unresolved.add(id);
            }
        }
        if (unresolved.isEmpty()) {
            return nameByCreatedBy;
        }
        Map<Long, String> byPractitionerId = this.practitionerQueryService.mapNamesByIds(unresolved);
        for (Map.Entry<Long, String> entry : byPractitionerId.entrySet()) {
            if (entry.getKey() != null && StringUtils.isNotEmpty(entry.getValue())) {
                nameByCreatedBy.put(entry.getKey(), entry.getValue());
            }
        }
        return nameByCreatedBy;
    }

    /**
     * 解析申请退药人展示名。
     *
     * @param nameByCreatedBy createdBy → 姓名
     * @param createdBy       发放行审计创建人
     * @return 姓名或空串
     */
    private String resolveApplicantName(Map<Long, String> nameByCreatedBy, Long createdBy) {
        if (createdBy == null || nameByCreatedBy == null) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        String name = nameByCreatedBy.get(createdBy);
        if (StringUtils.isNotEmpty(name)) {
            return name;
        }
        return GeneralSharedConstants.EMPTY_STRING;
    }

    /**
     * 药品业务编号（定义 bus_no）。
     *
     * @param medicationById 药品定义缓存
     * @param medicationId   药品定义主键
     * @return 编号或空串
     */
    private String resolveMedicationBusNo(Map<Long, MedicationDefinition> medicationById, Long medicationId) {
        if (medicationId == null || medicationById == null) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        MedicationDefinition med = medicationById.get(medicationId);
        if (med != null && StringUtils.isNotEmpty(med.getBusNo())) {
            return med.getBusNo().trim();
        }
        return GeneralSharedConstants.EMPTY_STRING;
    }

    /** 收集开立医生主键。 */
    private void collectRequesterId(Set<Long> practitionerIds, MedicationRequest req) {
        if (req != null && req.getRequesterId() != null) {
            practitionerIds.add(req.getRequesterId());
        }
    }

    /** 批号：取自待退/已退发放行（创建待退时已从原单复制）。 */
    private String resolveLotNumber(MedicationDispense current) {
        if (current != null && StringUtils.isNotEmpty(current.getLotNumber())) {
            return current.getLotNumber().trim();
        }
        return GeneralSharedConstants.EMPTY_STRING;
    }

    /** 追溯码：规则同 {@link #resolveLotNumber}。 */
    private String resolveTraceNo(MedicationDispense current) {
        if (current != null && StringUtils.isNotEmpty(current.getTraceNo())) {
            return current.getTraceNo().trim();
        }
        return GeneralSharedConstants.EMPTY_STRING;
    }

    /**
     * 退药发放 busNo（码上放心 116 / TraceNumber 退药 IN 组码键）。
     *
     * @param current 退药发放行
     * @return 非空 busNo；无则空串
     */
    private String resolveBusNo(MedicationDispense current) {
        if (current != null && StringUtils.isNotEmpty(current.getBusNo())) {
            return current.getBusNo().trim();
        }
        return GeneralSharedConstants.EMPTY_STRING;
    }

    /**
     * 开立医生展示名；原药嘱缺失（已删/软删/无 med_req）时返回空串，不抛错。
     *
     * @param practitionerById 医务人员缓存
     * @param originReq        原药嘱；可为 null
     * @return 姓名或空串
     */
    private String resolveDoctorName(Map<Long, Practitioner> practitionerById, MedicationRequest originReq) {
        // 无药嘱锚点：退药仍以发放行为准，医生名留空
        if (originReq == null) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        return this.resolvePractitionerName(practitionerById, originReq.getRequesterId());
    }

    /** 退药数量展示绝对值。 */
    private BigDecimal absReturnMedicineQuantity(BigDecimal dispenseQuantity, BigDecimal quantity) {
        BigDecimal base = dispenseQuantity;
        if (base == null) {
            base = quantity;
        }
        if (base == null) {
            return BigDecimal.ZERO;
        }
        return base.abs();
    }

    /** 批量加载医务人员。 */
    private Map<Long, Practitioner> loadPractitioners(Set<Long> ids) {
        Map<Long, Practitioner> map = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return map;
        }
        for (Practitioner row : this.practitionerQueryService.findAllByIds(ids)) {
            if (row != null && row.getId() != null) {
                map.put(row.getId(), row);
            }
        }
        return map;
    }

    /** 批量加载药品定义。 */
    private Map<Long, MedicationDefinition> loadMedicationDefinitions(List<MedicationDispense> dispenses) {
        Set<Long> ids = new LinkedHashSet<>();
        for (MedicationDispense md : dispenses) {
            if (md != null && md.getMedicationId() != null) {
                ids.add(md.getMedicationId());
            }
        }
        Map<Long, MedicationDefinition> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (MedicationDefinition med : this.medicationDefinitionQueryService.findAllByIds(ids)) {
            if (med != null && med.getId() != null) {
                map.put(med.getId(), med);
            }
        }
        return map;
    }

    /** 药品名称回落。 */
    private String resolveMedicationName(Map<Long, MedicationDefinition> medicationById, Long medicationId) {
        if (medicationId == null || medicationById == null) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        MedicationDefinition med = medicationById.get(medicationId);
        if (med != null && StringUtils.isNotEmpty(med.getName())) {
            return med.getName();
        }
        return GeneralSharedConstants.EMPTY_STRING;
    }

    /** 医生姓名回落。 */
    private String resolvePractitionerName(Map<Long, Practitioner> practitionerById, Long practitionerId) {
        if (practitionerId == null) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        Practitioner p = practitionerById.get(practitionerId);
        if (p != null && StringUtils.isNotEmpty(p.getName())) {
            return p.getName();
        }
        return GeneralSharedConstants.EMPTY_STRING;
    }
}
