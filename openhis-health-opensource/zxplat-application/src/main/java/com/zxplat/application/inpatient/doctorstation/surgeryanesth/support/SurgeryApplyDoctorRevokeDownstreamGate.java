/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.surgeryanesth.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.application.shared.nursestation.InpatientNurseStationSurgeryApplyScopeSupport;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.SurgeryAnesthApplyConstants;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 医生撤回/删除手术前的下游门控（BR-IP-SUR-REVOKE-001）。
 *
 * <p>手术室已校对/执行，或关联麻醉单已开立麻醉项目/药品（非草稿）时，
 * 须先<strong>撤回麻醉</strong>并由<strong>手术室取消执行</strong>，医生才可撤回或删除手术。
 * 不替代既有 ACTIVE 可撤回 / 仅草稿可删 / 医嘱签退 EX-IP-ORD-103（已执行/出院等）门控。</p>
 */
@Component
@RequiredArgsConstructor
public class SurgeryApplyDoctorRevokeDownstreamGate {

    /** 手术本体谓词（类目 24 / PD / 52+SURGERY）。 */
    private final InpatientNurseStationSurgeryApplyScopeSupport surgeryApplyScopeSupport;

    /** 诊疗申请只读（按 id 装载医嘱 Tab 签退目标）。 */
    private final ServiceRequestQueryService serviceRequestQueryService;

    /** 麻醉药品只读（按 AA 单号）。 */
    private final MedicationRequestQueryService medicationRequestQueryService;

    /**
     * 按手术申请行断言可撤回/删除（手麻申请单路径）。
     *
     * @param encounterId 就诊主键
     * @param surgeryRows 手术单行（可含术前嘱托；门控只认手术本体与嵌套麻醉号）
     */
    public void assertSurgeryRowsRevokeOrDeleteAllowed(
        Long encounterId, List<ServiceRequestListModel> surgeryRows) {
        if (surgeryRows == null || surgeryRows.isEmpty()) {
            return;
        }
        // Gate：关联麻醉已开立（非草稿）→ 须先撤回麻醉
        this.assertLinkedAnesthesiaNotOpened(encounterId, surgeryRows);
        // Gate：手术室已校对或执行 → 须先取消执行
        this.assertSurgeryRoomNotVerifiedOrCompleted(surgeryRows);
    }

    /**
     * 按诊疗申请 id 断言（医嘱 Tab 签退/删草稿命中术式或手术嘱托时）。
     *
     * @param encounterId       就诊主键
     * @param serviceRequestIds 本批诊疗申请 id
     */
    public void assertSurgeryRequestIdsRevokeOrDeleteAllowed(
        Long encounterId, Collection<Long> serviceRequestIds) {
        if (encounterId == null || serviceRequestIds == null || serviceRequestIds.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (Long id : serviceRequestIds) {
            if (id != null) {
                ids.add(id);
            }
        }
        // 无有效 id：跳过
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, ServiceRequestListModel> byId = this.serviceRequestQueryService.mapListModelsByIds(ids);
        List<ServiceRequestListModel> surgeryBodies = new ArrayList<>();
        for (Long id : ids) {
            ServiceRequestListModel row = byId.get(id);
            // 已软删或找不到：跳过
            if (row == null) {
                continue;
            }
            // 仅手术本体进下游门控；术前嘱托/普通诊嘱不触发
            if (this.surgeryApplyScopeSupport.matchesSurgeryApply(row)) {
                surgeryBodies.add(row);
            }
        }
        // 本批无手术本体：下游门控不适用
        if (surgeryBodies.isEmpty()) {
            return;
        }
        this.assertSurgeryRowsRevokeOrDeleteAllowed(encounterId, surgeryBodies);
    }

    /**
     * 关联麻醉 AA 是否已开立项目或药品（状态非草稿且非取消）。
     *
     * @param encounterId 就诊
     * @param surgeryRows 手术行（读 nestedAnesthesiaPrescriptionNo）
     */
    private void assertLinkedAnesthesiaNotOpened(
        Long encounterId, List<ServiceRequestListModel> surgeryRows) {
        Set<String> anesthesiaNos = this.collectLinkedAnesthesiaPrescriptionNos(surgeryRows);
        // 无关联麻醉号：不查麻醉侧
        if (anesthesiaNos.isEmpty()) {
            return;
        }
        for (String anesthesiaNo : anesthesiaNos) {
            // 麻醉诊疗行已签发/校对/执行等非草稿 → 拦
            if (this.hasOpenedAnesthesiaServiceRows(encounterId, anesthesiaNo)) {
                throw new BusinessException(
                    ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                    SurgeryAnesthApplyConstants.MSG_SURGERY_REVOKE_NEED_ANESTHESIA_WITHDRAW);
            }
            // 同号麻醉药品已签发等非草稿 → 拦（含仅开药 AA）
            if (this.hasOpenedAnesthesiaMedications(anesthesiaNo)) {
                throw new BusinessException(
                    ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                    SurgeryAnesthApplyConstants.MSG_SURGERY_REVOKE_NEED_ANESTHESIA_WITHDRAW);
            }
        }
    }

    /**
     * 手术本体是否已被巡回校对或执行（VERIFIED / COMPLETED）。
     *
     * @param surgeryRows 手术行
     */
    private void assertSurgeryRoomNotVerifiedOrCompleted(List<ServiceRequestListModel> surgeryRows) {
        for (ServiceRequestListModel row : surgeryRows) {
            if (row == null) {
                continue;
            }
            // 术前嘱托等非本体不认作手术室校执
            if (!this.surgeryApplyScopeSupport.matchesSurgeryApply(row)) {
                continue;
            }
            String status = trimToNull(row.getStatusEnum());
            // 已校对或已完成：须手术室先取消执行
            if (RequestStatus.VERIFIED.getCode().equals(status)
                || RequestStatus.COMPLETED.getCode().equals(status)) {
                throw new BusinessException(
                    ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                    SurgeryAnesthApplyConstants.MSG_SURGERY_REVOKE_NEED_CANCEL_EXECUTE);
            }
        }
    }

    /**
     * 收集手术行上的关联麻醉 AR 号。
     *
     * @param surgeryRows 手术行
     * @return 去重保序的 AA 号
     */
    private Set<String> collectLinkedAnesthesiaPrescriptionNos(List<ServiceRequestListModel> surgeryRows) {
        LinkedHashSet<String> nos = new LinkedHashSet<>();
        for (ServiceRequestListModel row : surgeryRows) {
            if (row == null) {
                continue;
            }
            String nested = trimToNull(row.getNestedAnesthesiaPrescriptionNo());
            // 无嵌套号跳过
            if (nested != null) {
                nos.add(nested);
            }
        }
        return nos;
    }

    /**
     * 指定 AA 下是否存在已开立（非草稿、非取消）的麻醉诊疗 SR。
     *
     * @param encounterId  就诊
     * @param anesthesiaNo 麻醉 AR
     * @return true=已开立
     */
    private boolean hasOpenedAnesthesiaServiceRows(Long encounterId, String anesthesiaNo) {
        if (encounterId == null || isEmpty(anesthesiaNo)) {
            return false;
        }
        List<ServiceRequestListModel> all =
            this.serviceRequestQueryService.listServiceRequestsByEncounter(encounterId);
        if (all == null || all.isEmpty()) {
            return false;
        }
        for (ServiceRequestListModel row : all) {
            if (row == null) {
                continue;
            }
            // 单号须与关联 AA 一致
            if (!anesthesiaNo.equals(trimToNull(row.getPrescriptionNo()))) {
                continue;
            }
            // 非草稿且非取消即视为麻醉室已开立
            if (this.isOpenedClinicalStatus(row.getStatusEnum())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 指定 AA 下是否存在已开立（非草稿、非取消）的麻醉药品。
     *
     * @param anesthesiaNo 麻醉 AR
     * @return true=已开立
     */
    private boolean hasOpenedAnesthesiaMedications(String anesthesiaNo) {
        if (isEmpty(anesthesiaNo)) {
            return false;
        }
        List<MedicationRequestListQueryModel> meds =
            this.medicationRequestQueryService.listMedicationRequestListModelsByPrescriptionNos(
                List.of(anesthesiaNo));
        if (meds == null || meds.isEmpty()) {
            return false;
        }
        for (MedicationRequestListQueryModel med : meds) {
            if (med == null) {
                continue;
            }
            // 非草稿且非取消即视为麻醉室已开立药品
            if (this.isOpenedClinicalStatus(med.getStatusEnum())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 是否临床已开立态（草稿/取消不算「已开」）。
     *
     * @param statusEnum 请求状态 code
     * @return true=已开立
     */
    private boolean isOpenedClinicalStatus(String statusEnum) {
        String status = trimToNull(statusEnum);
        // 空态不认作已开立
        if (status == null) {
            return false;
        }
        // 草稿可删可不撤回；取消视为已解除
        if (RequestStatus.DRAFT.getCode().equals(status)
            || RequestStatus.CANCELLED.getCode().equals(status)) {
            return false;
        }
        return true;
    }
}
