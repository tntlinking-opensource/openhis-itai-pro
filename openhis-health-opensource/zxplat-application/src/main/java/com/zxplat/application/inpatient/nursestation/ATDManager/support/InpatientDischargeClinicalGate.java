/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.ATDManager.support;

import com.zxplat.application.shared.advice.policy.InpatientPendingDispenseClinicalBindingPolicy;
import com.zxplat.application.shared.advice.policy.InpatientPendingRefundClinicalBindingPolicy;
import com.zxplat.application.shared.medicaltech.MedicalTechBilateralHomologySupport;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.NurseStationOrderExecuteListReadAssembler;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.clinical.procedure.entity.Procedure;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationdispense.queries.model.MedicationDispenseListQueryModel;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.enums.OrganizationClassification;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.enums.TherapyType;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 住院出院临床门禁（AS-IP-NUR-002 ATD-03/04/05 与 AS-IP-FIN-003 出院全结 Pre 共用）。
 *
 * <p>口径：长期未停嘱、长期已停嘱未停嘱校对、临时未完结（诊疗仅护士侧 Procedure）、待取/待退按院点策略，
 * 且医技执行科项目须医技侧净剩执行（非自动扣库时医技划价耗材须已发放），方可办理出院或出院全结。
 * 长期「真正停嘱」= {@code STOPPED} 且 {@code stop_performer_check_id} 非空（护士停嘱校对完成）。
 * 出 Tab ATD-04 <strong>恒展示</strong>待取/待退行；是否<strong>硬拦</strong>办理出院分别由
 * {@link InpatientPendingDispenseClinicalBindingPolicy}、{@link InpatientPendingRefundClinicalBindingPolicy}
 * 决定（产品默认硬拦；院点如国基可放开）。拦与看解耦。
 * 已核发缺追溯码改为前端软提示（{@code listMissingDispenseTraceTips}），本门禁不再硬拦。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientDischargeClinicalGate {

    private final MedicationRequestQueryService medicationRequestQueryService;
    private final ServiceRequestQueryService serviceRequestQueryService;
    private final ProcedureQueryService procedureQueryService;
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    private final NurseStationOrderExecuteListReadAssembler nurseStationOrderExecuteListReadAssembler;
    /** 出院门禁：医技执行净态 / 医技划价耗材发放（BR-IP-ATD-011⑤）。 */
    private final MedicalTechBilateralHomologySupport medicalTechBilateralHomologySupport;
    /** 组织只读：临时净态仅计护士侧 Procedure。 */
    private final OrganizationQueryService organizationQueryService;
    /** 待发药（待取）是否硬拦办理出院（院点可 @Primary 放开；不影响 ATD-04 列表可见）。 */
    private final InpatientPendingDispenseClinicalBindingPolicy pendingDispenseClinicalBindingPolicy;
    /** 待退药是否硬拦办理出院（院点可 @Primary 放开；不影响 ATD-04 列表可见）。 */
    private final InpatientPendingRefundClinicalBindingPolicy pendingRefundClinicalBindingPolicy;

    /**
     * 断言就诊已通过出院临床门禁（办理出院 / 出院全结结算写路径）。
     *
     * @param encounterId 就诊主键
     * @throws BusinessException EX-IP-ATD-301/302/303/307/309/312
     */
    public void assertDischargeClinicalGatePassed(Long encounterId) {
        if (encounterId == null) {
            return;
        }
        // Pre：与 ATD-03 待办列表同数据源——存在阻塞项则拒绝写路径。
        DischargePendingExecutionScan scan = this.loadDischargePendingExecutionScan(encounterId);
        String blockingReason = this.findFirstDischargeExecutionBlockingReason(scan);
        if (blockingReason != null) {
            this.throwDischargeGateExceptionForBlockingReason(blockingReason);
        }
        // Gate：仅策略仍绑定的待取/待退未清零则拒绝；ATD-04 列表可见与是否硬拦解耦
        if (this.hasDischargeBlockingMedicationRows(encounterId)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_ATD_303,
                "患者有待取的药品，请先取药");
        }
        // 追溯码缺码：不再硬拦；由前端 listMissingDispenseTraceTips 提示后仍可清床
        // Pre：医技执行净态 / 非自动扣库耗材发放（BR-IP-ATD-011⑤ → EX-IP-ATD-309）
        this.medicalTechBilateralHomologySupport.assertDischargeTechPending(encounterId);
    }

    /**
     * ATD-03/05 共用：加载出院前医嘱扫描上下文。
     *
     * @param encounterId 就诊主键
     * @return 药品/诊疗请求与 Procedure 分组
     */
    public DischargePendingExecutionScan loadDischargePendingExecutionScan(Long encounterId) {
        List<MedicationRequestListQueryModel> medicationRequests =
            medicationRequestQueryService.listMedicationRequestsByEncounter(encounterId);
        List<ServiceRequestListModel> serviceRequests =
            serviceRequestQueryService.listServiceRequestsByEncounter(encounterId);
        List<Procedure> procedures =
            procedureQueryService.listByEncounterIds(Collections.singleton(encounterId));
        Map<String, List<Procedure>> proceduresByRequestKey =
            this.buildProceduresByRequestKey(procedures);
        LocalDateTime executionDeadline = LocalDateTime.now();
        return new DischargePendingExecutionScan(
            medicationRequests,
            serviceRequests,
            proceduresByRequestKey,
            executionDeadline);
    }

    /**
     * ATD-04 读列表：出院前待发/待退药行（BR-IP-ATD-015）。
     *
     * <p>恒展示 {@code PREPARATION}/{@code SUMMARIZED}/{@code PENDING_REFUND}，
     * <strong>不</strong>受院点「是否硬拦出院」策略影响——拦与看解耦。</p>
     *
     * @param encounterId 就诊主键
     * @return 待发/待退展示行；无则空列表
     */
    public List<MedicationDispenseListQueryModel> listDischargePendingMedicationRows(Long encounterId) {
        List<MedicationDispenseListQueryModel> dispenseRows =
            medicationDispenseQueryService.listMedicationDispensesByEncounter(encounterId);
        List<MedicationDispenseListQueryModel> pendingRows = new ArrayList<>();
        for (MedicationDispenseListQueryModel row : dispenseRows) {
            if (row == null || row.getStatusEnum() == null) {
                continue;
            }
            // 仅读展示口径：待取/已汇总待发/待退一律可见
            if (!this.isVisibleDischargePendingDispenseStatus(row.getStatusEnum().getCode())) {
                continue;
            }
            pendingRows.add(row);
        }
        return pendingRows;
    }

    /**
     * 办理出院 / 出院全结：是否存在策略仍绑定的待发/待退行。
     *
     * @param encounterId 就诊主键
     * @return true 表示应抛 EX-IP-ATD-303
     */
    private boolean hasDischargeBlockingMedicationRows(Long encounterId) {
        List<MedicationDispenseListQueryModel> dispenseRows =
            medicationDispenseQueryService.listMedicationDispensesByEncounter(encounterId);
        for (MedicationDispenseListQueryModel row : dispenseRows) {
            if (row == null || row.getStatusEnum() == null) {
                continue;
            }
            // 仅硬拦口径：待发/待退分别受院点策略
            if (this.isBlockingDischargeDispenseStatus(row.getStatusEnum().getCode())) {
                return true;
            }
        }
        return false;
    }

    /**
     * ATD-03 列表候选：已校对医生开立药品，排除退药关联。
     *
     * @param row 药品请求
     * @return true 表示可参与待执行筛选
     */
    public boolean isDischargePendingListCandidateMedication(MedicationRequestListQueryModel row) {
        if (row == null) {
            return false;
        }
        if (!this.isDischargePendingRequestStatusEligible(row.getStatusEnum())) {
            return false;
        }
        if (!GenerateSource.DOCTOR_PRESCRIPTION.getCode().equals(row.getGenerateSourceEnum())) {
            return false;
        }
        if (this.isRefundDerivativeMedication(row)) {
            return false;
        }
        return true;
    }

    /**
     * ATD-03 列表候选：已校对医生开立诊疗，排除转科/出院/护理及子项、退药关联。
     *
     * @param row 诊疗请求
     * @return true 表示可参与待执行筛选
     */
    public boolean isDischargePendingListCandidateService(ServiceRequestListModel row) {
        if (row == null) {
            return false;
        }
        if (!this.isDischargePendingRequestStatusEligible(row.getStatusEnum())) {
            return false;
        }
        if (!GenerateSource.DOCTOR_PRESCRIPTION.getCode().equals(row.getGenerateSourceEnum())) {
            return false;
        }
        if (this.isExcludedDischargeServiceCategory(row.getCategoryEnum())) {
            return false;
        }
        if (row.getParentId() != null) {
            return false;
        }
        if (this.isRefundDerivativeService(row)) {
            return false;
        }
        return true;
    }

    /**
     * 待执行列表阻塞原因：长期未停嘱、长期未停嘱校对、长期已停嘱仍有待执行时点、或临时未完结。
     *
     * @param therapyEnum            长临 code
     * @param statusEnum             状态 code
     * @param requestTable           来源表
     * @param requestId              请求主键
     * @param proceduresByRequestKey 按 requestTable+requestId 分组的执行记录
     * @param medRow                 药品请求；非药嘱传 null
     * @param svcRow                 诊疗请求；非诊嘱传 null
     * @param executionDeadline      槽位截止时刻
     * @return 阻塞原因码；无须展示时 null
     */
    public String resolveDischargeListBlockingReason(
        String therapyEnum,
        String statusEnum,
        String requestTable,
        Long requestId,
        Map<String, List<Procedure>> proceduresByRequestKey,
        MedicationRequestListQueryModel medRow,
        ServiceRequestListModel svcRow,
        LocalDateTime executionDeadline) {
        // Gate：长期仍在执（未 STOPPED）→ 出 Tab 标未停嘱，办理出院拒
        if (this.isLongTermNotStopped(therapyEnum, statusEnum)) {
            return InpatientNurseStationConstants.DISCHARGE_BLOCKING_LONG_NOT_STOPPED;
        }
        // Gate：医生点停不够，须护士停嘱校对写 stop_performer_check_id 才算真正停嘱
        if (this.isLongTermStoppedWithoutStopAudit(therapyEnum, statusEnum, medRow, svcRow)) {
            return InpatientNurseStationConstants.DISCHARGE_BLOCKING_LONG_STOP_AUDIT_PENDING;
        }
        // Gate：已停嘱校对后仍有停嘱前 pending 槽 → 须先执行/不执行
        if (this.isLongTermStoppedWithPendingExecutionSlots(
            medRow,
            svcRow,
            proceduresByRequestKey,
            executionDeadline)) {
            return InpatientNurseStationConstants.DISCHARGE_BLOCKING_LONG_PENDING_SLOTS;
        }
        // Gate：临时医嘱净态未完结 → 须先执行
        if (this.isTemporaryNotCompleted(
            therapyEnum, requestTable, requestId, proceduresByRequestKey, svcRow)) {
            return InpatientNurseStationConstants.DISCHARGE_BLOCKING_TEMP_NOT_COMPLETED;
        }
        return null;
    }

    /**
     * ATD-05：取 ATD-03 口径下第一条医嘱阻塞原因；无阻塞时 null。
     *
     * @param scan 医嘱扫描上下文
     * @return 阻塞原因码；无则 null
     */
    public String findFirstDischargeExecutionBlockingReason(DischargePendingExecutionScan scan) {
        if (scan == null) {
            return null;
        }
        for (MedicationRequestListQueryModel row : scan.getMedicationRequests()) {
            if (row == null || !this.isDischargePendingListCandidateMedication(row)) {
                continue;
            }
            String blockingReason = this.resolveDischargeListBlockingReason(
                row.getTherapyEnum(),
                row.getStatusEnum(),
                TableNameConstants.MED_MEDICATION_REQUEST,
                row.getId(),
                scan.getProceduresByRequestKey(),
                row,
                null,
                scan.getExecutionDeadline());
            if (blockingReason != null) {
                return blockingReason;
            }
        }
        for (ServiceRequestListModel row : scan.getServiceRequests()) {
            if (row == null || !this.isDischargePendingListCandidateService(row)) {
                continue;
            }
            String blockingReason = this.resolveDischargeListBlockingReason(
                row.getTherapyEnum(),
                row.getStatusEnum(),
                TableNameConstants.WKF_SERVICE_REQUEST,
                row.getId(),
                scan.getProceduresByRequestKey(),
                null,
                row,
                scan.getExecutionDeadline());
            if (blockingReason != null) {
                return blockingReason;
            }
        }
        return null;
    }

    /**
     * 阻塞原因码 → 业务异常（与 ATD-03 blockingReason 一一对应）。
     *
     * @param blockingReason {@link InpatientNurseStationConstants#DISCHARGE_BLOCKING_*} 码
     * @throws BusinessException EX-IP-ATD-301/302/307/312
     */
    public void throwDischargeGateExceptionForBlockingReason(String blockingReason) {
        // 长期未停嘱 → EX-IP-ATD-301
        if (InpatientNurseStationConstants.DISCHARGE_BLOCKING_LONG_NOT_STOPPED.equals(blockingReason)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_ATD_301,
                "长期医嘱需要先停嘱");
        }
        // 长期已停嘱未停嘱校对 → EX-IP-ATD-312
        if (InpatientNurseStationConstants.DISCHARGE_BLOCKING_LONG_STOP_AUDIT_PENDING.equals(blockingReason)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_ATD_312,
                "长期医嘱需要先完成停嘱校对");
        }
        // 长期已停嘱仍有 pending 槽 → EX-IP-ATD-307
        if (InpatientNurseStationConstants.DISCHARGE_BLOCKING_LONG_PENDING_SLOTS.equals(blockingReason)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_ATD_307,
                "长期医嘱仍有待执行时点，请先执行或不执行登记");
        }
        // 临时未完结 → EX-IP-ATD-302
        if (InpatientNurseStationConstants.DISCHARGE_BLOCKING_TEMP_NOT_COMPLETED.equals(blockingReason)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_ATD_302,
                "存在未执行或未完成的临时医嘱，请先执行");
        }
        // 未知阻塞码：回落通用出院失败，避免静默放行
        throw new BusinessException(
            InpatientNurseStationConstants.EX_IP_ATD_306,
            "出院失败，请刷新后重试");
    }

    /**
     * ATD-03/05 出院前医嘱扫描上下文（唯一数据源）。
     */
    public static final class DischargePendingExecutionScan {

        private final List<MedicationRequestListQueryModel> medicationRequests;
        private final List<ServiceRequestListModel> serviceRequests;
        private final Map<String, List<Procedure>> proceduresByRequestKey;
        private final LocalDateTime executionDeadline;

        /**
         * @param medicationRequests     就诊下全部药品请求读模型
         * @param serviceRequests        就诊下全部诊疗请求读模型
         * @param proceduresByRequestKey 按 request 键分组的执行记录
         * @param executionDeadline      长期槽位截止时刻
         */
        public DischargePendingExecutionScan(
            List<MedicationRequestListQueryModel> medicationRequests,
            List<ServiceRequestListModel> serviceRequests,
            Map<String, List<Procedure>> proceduresByRequestKey,
            LocalDateTime executionDeadline) {
            this.medicationRequests = medicationRequests;
            this.serviceRequests = serviceRequests;
            this.proceduresByRequestKey = proceduresByRequestKey;
            this.executionDeadline = executionDeadline;
        }

        /** @return 药品请求读模型列表 */
        public List<MedicationRequestListQueryModel> getMedicationRequests() {
            return medicationRequests;
        }

        /** @return 诊疗请求读模型列表 */
        public List<ServiceRequestListModel> getServiceRequests() {
            return serviceRequests;
        }

        /** @return 按 request 键分组的 Procedure */
        public Map<String, List<Procedure>> getProceduresByRequestKey() {
            return proceduresByRequestKey;
        }

        /** @return 长期槽位截止时刻 */
        public LocalDateTime getExecutionDeadline() {
            return executionDeadline;
        }
    }

    /**
     * ATD-03/05 候选：已校对或已停嘱（STOPPED 长期仍须判定待执行时点）。
     *
     * @param statusEnum 请求状态 code
     * @return true 表示可参与待执行筛选
     */
    private boolean isDischargePendingRequestStatusEligible(String statusEnum) {
        if (RequestStatus.VERIFIED.getCode().equals(statusEnum)) {
            return true;
        }
        if (RequestStatus.STOPPED.getCode().equals(statusEnum)) {
            return true;
        }
        return false;
    }

    /**
     * 长期已停嘱且停嘱时刻前仍有待执行槽位（与 Q-IP-EXE-001 同源，含一盒一点/拆零下限切批）。
     *
     * @param medRow                 药品请求；非药嘱传 null
     * @param svcRow                 诊疗请求；非诊嘱传 null
     * @param proceduresByRequestKey 按 request 分组的 Procedure
     * @param executionDeadline      截止时刻
     * @return true 表示阻塞出院
     */
    private boolean isLongTermStoppedWithPendingExecutionSlots(
        MedicationRequestListQueryModel medRow,
        ServiceRequestListModel svcRow,
        Map<String, List<Procedure>> proceduresByRequestKey,
        LocalDateTime executionDeadline) {
        String therapyEnum = null;
        String statusEnum = null;
        String requestTable = null;
        Long requestId = null;
        if (medRow != null) {
            therapyEnum = medRow.getTherapyEnum();
            statusEnum = medRow.getStatusEnum();
            requestTable = TableNameConstants.MED_MEDICATION_REQUEST;
            requestId = medRow.getId();
        } else if (svcRow != null) {
            therapyEnum = svcRow.getTherapyEnum();
            statusEnum = svcRow.getStatusEnum();
            requestTable = TableNameConstants.WKF_SERVICE_REQUEST;
            requestId = svcRow.getId();
        }
        if (!TherapyType.LONG_TERM.getCode().equals(therapyEnum)) {
            return false;
        }
        if (!RequestStatus.STOPPED.getCode().equals(statusEnum)) {
            return false;
        }
        if (requestId == null || StringUtils.isBlank(requestTable)) {
            return false;
        }
        String key = this.buildRequestKey(requestTable, requestId);
        List<Procedure> procedures = null;
        if (proceduresByRequestKey != null) {
            procedures = proceduresByRequestKey.get(key);
        }
        List<LocalDateTime> pendingPlanTimes =
            nurseStationOrderExecuteListReadAssembler.listLongTermStoppedPendingPlanTimes(
                medRow,
                svcRow,
                procedures,
                executionDeadline);
        if (pendingPlanTimes == null || pendingPlanTimes.isEmpty()) {
            // 与 ATD-03 pendingPlanTimes 空列表同口径：不拦出院
            return false;
        }
        return true;
    }

    /**
     * ATD-03：长期已停嘱 pending 计划点（与门禁 {@link #isLongTermStoppedWithPendingExecutionSlots} 同源）。
     *
     * @param medRow                 药品请求；非药嘱传 null
     * @param svcRow                 诊疗请求；非诊嘱传 null
     * @param proceduresByRequestKey 按 request 分组的 Procedure
     * @param executionDeadline      截止时刻
     * @return pending planTime；非长期已停嘱或无 pending 时为空列表
     */
    public List<LocalDateTime> listLongTermStoppedPendingPlanTimes(
        MedicationRequestListQueryModel medRow,
        ServiceRequestListModel svcRow,
        Map<String, List<Procedure>> proceduresByRequestKey,
        LocalDateTime executionDeadline) {
        String requestTable = null;
        Long requestId = null;
        if (medRow != null) {
            requestTable = TableNameConstants.MED_MEDICATION_REQUEST;
            requestId = medRow.getId();
        } else if (svcRow != null) {
            requestTable = TableNameConstants.WKF_SERVICE_REQUEST;
            requestId = svcRow.getId();
        }
        if (requestId == null || StringUtils.isBlank(requestTable)) {
            // 无请求锚点：无法对 Procedure 分组键
            return Collections.emptyList();
        }
        String key = this.buildRequestKey(requestTable, requestId);
        List<Procedure> procedures = null;
        if (proceduresByRequestKey != null) {
            procedures = proceduresByRequestKey.get(key);
        }
        List<LocalDateTime> pendingPlanTimes =
            nurseStationOrderExecuteListReadAssembler.listLongTermStoppedPendingPlanTimes(
                medRow,
                svcRow,
                procedures,
                executionDeadline);
        if (pendingPlanTimes == null) {
            return Collections.emptyList();
        }
        return pendingPlanTimes;
    }

    /**
     * 长期医嘱且尚未停嘱。
     *
     * @param therapyEnum 长临 code
     * @param statusEnum  状态 code
     * @return true 表示长期未停
     */
    private boolean isLongTermNotStopped(String therapyEnum, String statusEnum) {
        // 非长期：不参与「未停嘱」门禁
        if (!TherapyType.LONG_TERM.getCode().equals(therapyEnum)) {
            return false;
        }
        // 已 STOPPED：交给停嘱校对/pending 槽后续判定
        if (RequestStatus.STOPPED.getCode().equals(statusEnum)) {
            return false;
        }
        // 长期非 STOPPED（含 VERIFIED）：视为未停嘱
        return true;
    }

    /**
     * 长期已停嘱但护士尚未停嘱校对（{@code stop_performer_check_id} 为空）。
     *
     * <p>医生点停只落 {@code STOPPED}；出院认真正停嘱须停嘱校对完成。</p>
     *
     * @param therapyEnum 长临 code
     * @param statusEnum  状态 code
     * @param medRow      药品请求；非药嘱传 null
     * @param svcRow      诊疗请求；非诊嘱传 null
     * @return true 表示停嘱待校，阻塞出院
     */
    private boolean isLongTermStoppedWithoutStopAudit(
        String therapyEnum,
        String statusEnum,
        MedicationRequestListQueryModel medRow,
        ServiceRequestListModel svcRow) {
        // 非长期：不参与停嘱校对门禁
        if (!TherapyType.LONG_TERM.getCode().equals(therapyEnum)) {
            return false;
        }
        // 未停嘱：由 isLongTermNotStopped 拦，此处不重复
        if (!RequestStatus.STOPPED.getCode().equals(statusEnum)) {
            return false;
        }
        Long stopPerformerCheckId = null;
        // 药嘱：停嘱校对人取 MedicationRequest.stopPerformerCheckId
        if (medRow != null) {
            stopPerformerCheckId = medRow.getStopPerformerCheckId();
        } else if (svcRow != null) {
            // 诊嘱：停嘱校对人取 ServiceRequest.stopPerformerCheckId
            stopPerformerCheckId = svcRow.getStopPerformerCheckId();
        }
        // 已写停嘱校对痕迹：真正停嘱完成，本条不拦
        if (stopPerformerCheckId != null) {
            return false;
        }
        // STOPPED 且未停嘱校对：阻塞出院 / 出 Tab 待办
        return true;
    }

    /**
     * 临时医嘱净态未完结（与 AS-IP-NUR-004 BR-IP-EXE-006/008 同源）。
     *
     * <p>医技执行科诊疗不走本判定（由 {@link MedicalTechBilateralHomologySupport#assertDischargeTechPending}
     * / BR-IP-ATD-011⑤ 卡医技侧净剩）；诊疗临时净态仅计护士侧 Procedure。</p>
     *
     * @param therapyEnum            长临 code
     * @param requestTable           来源表
     * @param requestId              请求主键
     * @param proceduresByRequestKey 按 requestTable+requestId 分组的执行记录
     * @param svcRow                 诊疗请求；药嘱传 null
     * @return true 表示临时未完结
     */
    private boolean isTemporaryNotCompleted(
        String therapyEnum,
        String requestTable,
        Long requestId,
        Map<String, List<Procedure>> proceduresByRequestKey,
        ServiceRequestListModel svcRow) {
        if (!TherapyType.TEMPORARY.getCode().equals(therapyEnum)) {
            return false;
        }
        if (requestId == null || StringUtils.isBlank(requestTable)) {
            return true;
        }
        // 医技执行科临时诊疗：护士侧不要求执行完结，出院由 BR-IP-ATD-011⑤ 卡医技净态（EX-IP-ATD-309）
        if (TableNameConstants.WKF_SERVICE_REQUEST.equals(requestTable)
            && this.isTechExecutionOrgServiceRequest(svcRow)) {
            return false;
        }
        String key = this.buildRequestKey(requestTable, requestId);
        List<Procedure> procedures = proceduresByRequestKey.get(key);
        if (procedures == null || procedures.isEmpty()) {
            // 临时嘱尚无执行记录 → 待执行，阻塞出院/结算
            return true;
        }
        // 诊疗：仅护士侧 Procedure 参与临时净态（医技 TECH 行另由 BR-IP-ATD-011⑤ 校验）
        List<Procedure> nurseSideProcedures = procedures;
        if (TableNameConstants.WKF_SERVICE_REQUEST.equals(requestTable)) {
            Set<Long> orgIds = new HashSet<>();
            for (Procedure procedure : procedures) {
                if (procedure != null && procedure.getOrgId() != null) {
                    orgIds.add(procedure.getOrgId());
                }
            }
            Map<Long, Organization> orgById = this.organizationQueryService.mapByIds(orgIds);
            nurseSideProcedures =
                this.medicalTechBilateralHomologySupport.filterNurseSideProcedures(procedures, orgById);
        }
        // 过滤后无护士侧：仅剩医技侧记录 → 护士临时净态不拦
        if (nurseSideProcedures == null || nurseSideProcedures.isEmpty()) {
            return false;
        }
        return nurseStationOrderExecuteListReadAssembler.isTemporaryOrderNetPendingForDischarge(nurseSideProcedures);
    }

    /**
     * 诊疗请求执行科室是否为 TECH（出院临时净态跳过，改由 BR-IP-ATD-011⑤）。
     *
     * @param svcRow 诊疗请求
     * @return 执行科室 class_enum=TECH 时 true
     */
    private boolean isTechExecutionOrgServiceRequest(ServiceRequestListModel svcRow) {
        if (svcRow == null || svcRow.getOrgId() == null) {
            return false;
        }
        Map<Long, Organization> orgById = this.organizationQueryService.mapByIds(Set.of(svcRow.getOrgId()));
        Organization org = orgById.get(svcRow.getOrgId());
        // 未知组织不当 TECH，避免误跳过护士临时门禁
        if (org == null || org.getClassEnum() == null) {
            return false;
        }
        return org.getClassEnum() == OrganizationClassification.TECH;
    }

    /**
     * ATD-04 展示：是否为待发/待退可见状态（与是否硬拦无关）。
     *
     * @param statusCode 发放状态 code
     * @return true 表示进入出 Tab 待发/待退列表
     */
    private boolean isVisibleDischargePendingDispenseStatus(String statusCode) {
        if (DispenseStatus.PREPARATION.getCode().equals(statusCode)) {
            return true;
        }
        if (DispenseStatus.SUMMARIZED.getCode().equals(statusCode)) {
            return true;
        }
        if (DispenseStatus.PENDING_REFUND.getCode().equals(statusCode)) {
            return true;
        }
        return false;
    }

    /**
     * 办理出院硬拦：待发/待退是否纳入门禁（受院点策略）。
     *
     * <p>{@code PREPARATION}/{@code SUMMARIZED} 读
     * {@link InpatientPendingDispenseClinicalBindingPolicy#blocksDischargeOnPendingDispense()}；
     * {@code PENDING_REFUND} 读
     * {@link InpatientPendingRefundClinicalBindingPolicy#blocksDischargeOnPendingRefund()}。</p>
     *
     * @param statusCode 发放状态 code
     * @return true 表示该态未清零时拒绝办理出院
     */
    private boolean isBlockingDischargeDispenseStatus(String statusCode) {
        // 待取：产品默认硬拦；国基等院点可放开后置发药，列表仍可见
        if (DispenseStatus.PREPARATION.getCode().equals(statusCode)) {
            return this.pendingDispenseClinicalBindingPolicy.blocksDischargeOnPendingDispense();
        }
        // 已汇总待发：与 PREPARATION 同硬拦策略
        if (DispenseStatus.SUMMARIZED.getCode().equals(statusCode)) {
            return this.pendingDispenseClinicalBindingPolicy.blocksDischargeOnPendingDispense();
        }
        // 待退：产品默认硬拦；国基等院点可放开后置确认，列表仍可见
        if (DispenseStatus.PENDING_REFUND.getCode().equals(statusCode)) {
            return this.pendingRefundClinicalBindingPolicy.blocksDischargeOnPendingRefund();
        }
        return false;
    }

    /**
     * 排除转科/出院/护理类诊疗类目。
     *
     * @param categoryEnum 诊疗类目 code
     * @return true 表示应排除
     */
    private boolean isExcludedDischargeServiceCategory(String categoryEnum) {
        if (InpatientNurseStationConstants.SERVICE_CATEGORY_TRANSFER.equals(categoryEnum)) {
            return true;
        }
        if (InpatientNurseStationConstants.SERVICE_CATEGORY_DISCHARGE.equals(categoryEnum)) {
            return true;
        }
        if (InpatientNurseStationConstants.SERVICE_CATEGORY_NURSING.equals(categoryEnum)) {
            return true;
        }
        return false;
    }

    /**
     * 药品退药负向 Request 防御识别（住院退药不造负向药嘱；认 {@code refund_medicine_id}；禁止用 based_on）。
     *
     * @param row 药品请求
     * @return true 表示负向药嘱行（住院正常数据通常不命中）
     */
    private boolean isRefundDerivativeMedication(MedicationRequestListQueryModel row) {
        return row.getRefundMedicineId() != null;
    }

    /**
     * 诊疗退诊疗负向 Request 防御识别（住院取消执行回退账单，不造负向诊嘱；认 {@code refund_service_id}/负数量；禁止用 based_on）。
     *
     * @param row 诊疗请求
     * @return true 表示负向诊嘱行（住院正常数据通常不命中）
     */
    private boolean isRefundDerivativeService(ServiceRequestListModel row) {
        if (row.getRefundServiceId() != null) {
            return true;
        }
        if (row.getQuantity() != null && row.getQuantity().signum() < 0) {
            return true;
        }
        return false;
    }

    /**
     * 按 requestTable+requestId 分组全部 Procedure（出院门禁净态判定用）。
     *
     * @param procedures 执行记录列表
     * @return 请求键 → 该请求下全部 Procedure
     */
    private Map<String, List<Procedure>> buildProceduresByRequestKey(List<Procedure> procedures) {
        Map<String, List<Procedure>> grouped = new HashMap<>();
        if (procedures == null) {
            return grouped;
        }
        for (Procedure procedure : procedures) {
            if (procedure == null || procedure.getRequestId() == null
                || StringUtils.isBlank(procedure.getRequestTable())) {
                continue;
            }
            String key = this.buildRequestKey(procedure.getRequestTable(), procedure.getRequestId());
            List<Procedure> bucket = grouped.get(key);
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(key, bucket);
            }
            bucket.add(procedure);
        }
        return grouped;
    }

    /**
     * 请求自然键（requestTable + requestId）。
     *
     * @param requestTable 来源表
     * @param requestId    主键
     * @return 复合键
     */
    private String buildRequestKey(String requestTable, Long requestId) {
        return requestTable.trim() + "\u0001" + requestId;
    }
}
