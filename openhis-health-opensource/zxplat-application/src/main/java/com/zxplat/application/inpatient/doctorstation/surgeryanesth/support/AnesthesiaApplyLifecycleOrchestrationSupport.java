/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.surgeryanesth.support;

import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.CreateMedicationSummaryDispenseItemDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.NurseStationDispenseSummaryOrderRowDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.NurseStationDispenseSummaryPatientGroupDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.dto.NurseStationDispenseSummaryTimePointDto;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.CreateMedicationSummaryRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.request.PagePendingDispenseSummaryLinesRequest;
import com.zxplat.application.inpatient.nursestation.dispensesummary.response.PagePendingDispenseSummaryLinesResponse;
import com.zxplat.application.inpatient.nursestation.dispensesummary.service.NurseStationDispenseSummaryAppService;
import com.zxplat.application.inpatient.nursestation.orderaudit.dto.NurseStationOrderAuditWriteItemDto;
import com.zxplat.application.inpatient.nursestation.orderaudit.request.RejectNurseStationOrdersRequest;
import com.zxplat.application.inpatient.nursestation.orderaudit.request.VerifyNurseStationOrdersRequest;
import com.zxplat.application.inpatient.nursestation.orderaudit.service.NurseStationOrderAuditAppService;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.request.CancelNurseStationOrderExecutionsRequest;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.service.NurseStationOrderCancelExecuteAppService;
import com.zxplat.application.inpatient.nursestation.orderexecute.dto.NurseStationOrderExecuteWriteSlotDto;
import com.zxplat.application.inpatient.nursestation.orderexecute.request.ExecuteNurseStationOrdersRequest;
import com.zxplat.application.inpatient.nursestation.orderexecute.service.NurseStationOrderExecuteAppService;
import com.zxplat.application.shared.financial.EncounterChargeAccountOpener;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureRecordQueryModel;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.ReadModelOrderTypeConstants;
import com.zxplat.domain.share.constants.ServiceRequestCategoryConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.enums.TherapyType;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 麻醉申请签发后自动校执计费发药汇总，以及撤回前取消执行/退药/冲账/退回草稿。
 *
 * <p>麻醉工作站「麻醉药品」以发退药记录为读模型：签发须闭环到汇总单，撤回须对称逆流。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnesthesiaApplyLifecycleOrchestrationSupport {

    /** 撤回逆流取消原因（写入 CANCEL Procedure）。 */
    private static final String WITHDRAW_CANCEL_REASON = "麻醉申请撤回自动取消执行";

    /** 校对退回原因（VERIFIED/ACTIVE → DRAFT）。 */
    private static final String WITHDRAW_REJECT_REASON = "麻醉申请撤回自动退回草稿";

    private final MedicationRequestQueryService medicationRequestQueryService;

    private final ServiceRequestQueryService serviceRequestQueryService;

    private final ProcedureQueryService procedureQueryService;

    private final EncounterChargeAccountOpener encounterChargeAccountOpener;

    private final NurseStationOrderAuditAppService nurseStationOrderAuditAppService;

    private final NurseStationOrderExecuteAppService nurseStationOrderExecuteAppService;

    private final NurseStationOrderCancelExecuteAppService nurseStationOrderCancelExecuteAppService;

    private final NurseStationDispenseSummaryAppService nurseStationDispenseSummaryAppService;

    /**
     * 签发后：校对 → 执行（账单/发药）→ 汇总领药（创建即自动发送）。
     *
     * <p>部分签发（同 AR 仍有已核对/已执行行）时：仅对本轮 ACTIVE→校对的行做执行，
     * 禁止把历史已执行计划点再次塞进执行槽（否则 EX-IP-EXE-301）。</p>
     *
     * @param encounterId    就诊
     * @param prescriptionNo 麻醉 AR
     */
    public void afterAnesthesiaSigned(Long encounterId, String prescriptionNo) {
        // Gate：就诊/单号缺失则无法编排
        if (encounterId == null || StringUtils.isEmpty(prescriptionNo)) {
            return;
        }
        String ar = prescriptionNo.trim();
        List<MedicationRequestListQueryModel> medRows =
            medicationRequestQueryService.listMedicationRequestListModelsByPrescriptionNos(List.of(ar));
        List<ServiceRequestListModel> anesthRows =
            this.listAnesthesiaServiceRequests(encounterId, ar);

        List<NurseStationOrderAuditWriteItemDto> verifyItems = new ArrayList<>();
        // 本轮待校对 id：执行阶段只跟这些，避免重打已执行行
        Set<Long> justVerifiedMedIds = new HashSet<>();
        Set<Long> justVerifiedSrIds = new HashSet<>();
        // Pre：收集 ACTIVE 药品待校对
        for (MedicationRequestListQueryModel med : medRows) {
            if (med == null || med.getId() == null) {
                continue;
            }
            if (!RequestStatus.ACTIVE.getCode().equals(StringUtils.trimToEmpty(med.getStatusEnum()))) {
                continue;
            }
            NurseStationOrderAuditWriteItemDto item = new NurseStationOrderAuditWriteItemDto();
            item.setOrderType(ReadModelOrderTypeConstants.MED_REQUEST);
            item.setRequestId(med.getId());
            verifyItems.add(item);
            justVerifiedMedIds.add(med.getId());
        }
        // Pre：收集 ACTIVE 麻醉 SR 待校对
        for (ServiceRequestListModel sr : anesthRows) {
            if (sr == null || sr.getId() == null) {
                continue;
            }
            if (!RequestStatus.ACTIVE.getCode().equals(StringUtils.trimToEmpty(sr.getStatusEnum()))) {
                continue;
            }
            NurseStationOrderAuditWriteItemDto item = new NurseStationOrderAuditWriteItemDto();
            item.setOrderType(ReadModelOrderTypeConstants.SERVICE_REQUEST);
            item.setRequestId(sr.getId());
            verifyItems.add(item);
            justVerifiedSrIds.add(sr.getId());
        }
        // 无可校对项：可能仅重复签发或空药单
        if (verifyItems.isEmpty()) {
            return;
        }

        // Cmd：手麻科室旁路校对（麻醉师无护士病区岗）
        VerifyNurseStationOrdersRequest verifyRequest = new VerifyNurseStationOrdersRequest();
        verifyRequest.setItems(verifyItems);
        verifyRequest.setSurgeryWorkstationVerify(Boolean.TRUE);
        nurseStationOrderAuditAppService.verifyNurseStationOrders(verifyRequest);

        // Pre：重载后仅组装「本轮刚校对」且已 VERIFIED 的执行槽位
        medRows = medicationRequestQueryService.listMedicationRequestListModelsByPrescriptionNos(List.of(ar));
        anesthRows = this.listAnesthesiaServiceRequests(encounterId, ar);
        Long accountId = encounterChargeAccountOpener.resolveChargeAccountId(encounterId, null, true);
        List<NurseStationOrderExecuteWriteSlotDto> executeSlots = new ArrayList<>();
        for (MedicationRequestListQueryModel med : medRows) {
            if (med == null || med.getId() == null) {
                continue;
            }
            // 跳过历史已核对药品（部分签发场景）
            if (!justVerifiedMedIds.contains(med.getId())) {
                continue;
            }
            if (!RequestStatus.VERIFIED.getCode().equals(StringUtils.trimToEmpty(med.getStatusEnum()))) {
                continue;
            }
            LocalDateTime planTime = this.resolveMedicationPlanTime(med);
            // Gate：无开立时刻则无法对齐临时嘱执行锚点
            if (planTime == null) {
                throw new BusinessException(
                    ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                    "麻醉药品缺少开立时间，无法自动执行");
            }
            NurseStationOrderExecuteWriteSlotDto slot = new NurseStationOrderExecuteWriteSlotDto();
            slot.setOrderId(med.getId());
            slot.setOrderType(ReadModelOrderTypeConstants.MED_REQUEST);
            slot.setPlanTime(planTime);
            slot.setActualTime(planTime);
            slot.setAccountId(accountId);
            executeSlots.add(slot);
        }
        for (ServiceRequestListModel sr : anesthRows) {
            if (sr == null || sr.getId() == null) {
                continue;
            }
            // 跳过历史已核对麻醉项目（部分签发场景）
            if (!justVerifiedSrIds.contains(sr.getId())) {
                continue;
            }
            if (!RequestStatus.VERIFIED.getCode().equals(StringUtils.trimToEmpty(sr.getStatusEnum()))) {
                continue;
            }
            LocalDateTime planTime = sr.getReqOpenedTime();
            if (planTime == null) {
                planTime = sr.getReqAuthoredTime();
            }
            // Gate：麻醉诊疗无开立时刻则跳过执行（药品仍继续）
            if (planTime == null) {
                continue;
            }
            NurseStationOrderExecuteWriteSlotDto slot = new NurseStationOrderExecuteWriteSlotDto();
            slot.setOrderId(sr.getId());
            slot.setOrderType(ReadModelOrderTypeConstants.SERVICE_REQUEST);
            slot.setPlanTime(planTime);
            slot.setActualTime(planTime);
            slot.setAccountId(accountId);
            slot.setSurgeryAnesthExecuteFlag(Boolean.TRUE);
            executeSlots.add(slot);
        }
        // Cmd：手麻旁路执行 → Procedure + Dispense + Charge
        if (!executeSlots.isEmpty()) {
            ExecuteNurseStationOrdersRequest executeRequest = new ExecuteNurseStationOrdersRequest();
            executeRequest.setItems(executeSlots);
            executeRequest.setSurgeryWorkstationExecute(Boolean.TRUE);
            nurseStationOrderExecuteAppService.executeNurseStationOrders(executeRequest);
        }

        // Cmd：待汇总发放行 → 建汇总并自动发送（create 内已 submit）
        this.createAndSubmitAnesthesiaSummary(encounterId);
    }

    /**
     * 撤回前逆流：取消净剩执行（退药+冲账）→ 校对退回草稿（整单）。
     *
     * @param encounterId    就诊
     * @param prescriptionNo 麻醉 AR
     */
    public void beforeAnesthesiaWithdraw(Long encounterId, String prescriptionNo) {
        this.beforeAnesthesiaWithdraw(encounterId, prescriptionNo, null, null);
    }

    /**
     * 撤回前逆流：取消净剩执行（退药+冲账）→ 校对退回草稿。
     *
     * <p>退回草稿后原 ACTIVE 签退路径无需再跑；调用方对残留 ACTIVE 仍可走原签退。
     * {@code serviceRequestIds}/{@code medicationRequestIds} 皆空=整单；任一非空=仅处理勾选行。</p>
     *
     * @param encounterId         就诊
     * @param prescriptionNo      麻醉 AR
     * @param serviceRequestIds   勾选麻醉项目 SR；空集合/null 且药品也空=整单
     * @param medicationRequestIds 勾选麻醉药品 MR；空集合/null 且项目也空=整单
     */
    public void beforeAnesthesiaWithdraw(
        Long encounterId,
        String prescriptionNo,
        Collection<Long> serviceRequestIds,
        Collection<Long> medicationRequestIds) {
        // Gate：就诊/单号缺失则跳过
        if (encounterId == null || StringUtils.isEmpty(prescriptionNo)) {
            return;
        }
        String ar = prescriptionNo.trim();
        Set<Long> srFilter = this.toIdFilter(serviceRequestIds);
        Set<Long> medFilter = this.toIdFilter(medicationRequestIds);
        // 两边过滤皆空 → 整单；否则按勾选（未传的一侧视为不撤该类）
        boolean partial = !srFilter.isEmpty() || !medFilter.isEmpty();

        List<MedicationRequestListQueryModel> medRows =
            medicationRequestQueryService.listMedicationRequestListModelsByPrescriptionNos(List.of(ar));
        List<ServiceRequestListModel> anesthRows =
            this.listAnesthesiaServiceRequests(encounterId, ar);

        // Pre：收集目标行净剩 COMPLETED 执行记录
        Set<Long> procedureIds = new LinkedHashSet<>();
        for (MedicationRequestListQueryModel med : medRows) {
            if (med == null || med.getId() == null) {
                continue;
            }
            if (partial && !medFilter.contains(med.getId())) {
                continue;
            }
            this.collectNetCompletedProcedureIds(
                encounterId, med.getId(), TableNameConstants.MED_MEDICATION_REQUEST, procedureIds);
        }
        for (ServiceRequestListModel sr : anesthRows) {
            if (sr == null || sr.getId() == null) {
                continue;
            }
            if (partial && !srFilter.contains(sr.getId())) {
                continue;
            }
            this.collectNetCompletedProcedureIds(
                encounterId, sr.getId(), TableNameConstants.WKF_SERVICE_REQUEST, procedureIds);
        }
        // Cmd：有净执行则取消 → 退药 + 账单取消 + 执行对冲
        if (!procedureIds.isEmpty()) {
            CancelNurseStationOrderExecutionsRequest cancelRequest =
                new CancelNurseStationOrderExecutionsRequest();
            cancelRequest.setEncounterIds(List.of(encounterId));
            cancelRequest.setProcedureIds(new ArrayList<>(procedureIds));
            cancelRequest.setStatusReasonText(WITHDRAW_CANCEL_REASON);
            cancelRequest.setSurgeryAnesthWorkstationScope(Boolean.TRUE);
            nurseStationOrderCancelExecuteAppService.cancelNurseStationOrderExecutions(cancelRequest);
        }

        // Pre：VERIFIED/ACTIVE 退回草稿（含仅签发未执行）；部分撤回仅勾选行
        List<NurseStationOrderAuditWriteItemDto> rejectItems = new ArrayList<>();
        medRows = medicationRequestQueryService.listMedicationRequestListModelsByPrescriptionNos(List.of(ar));
        anesthRows = this.listAnesthesiaServiceRequests(encounterId, ar);
        for (MedicationRequestListQueryModel med : medRows) {
            if (med == null || med.getId() == null) {
                continue;
            }
            if (partial && !medFilter.contains(med.getId())) {
                continue;
            }
            String status = StringUtils.trimToEmpty(med.getStatusEnum());
            if (!RequestStatus.ACTIVE.getCode().equals(status)
                && !RequestStatus.VERIFIED.getCode().equals(status)) {
                continue;
            }
            NurseStationOrderAuditWriteItemDto item = new NurseStationOrderAuditWriteItemDto();
            item.setOrderType(ReadModelOrderTypeConstants.MED_REQUEST);
            item.setRequestId(med.getId());
            rejectItems.add(item);
        }
        for (ServiceRequestListModel sr : anesthRows) {
            if (sr == null || sr.getId() == null) {
                continue;
            }
            if (partial && !srFilter.contains(sr.getId())) {
                continue;
            }
            String status = StringUtils.trimToEmpty(sr.getStatusEnum());
            if (!RequestStatus.ACTIVE.getCode().equals(status)
                && !RequestStatus.VERIFIED.getCode().equals(status)) {
                continue;
            }
            NurseStationOrderAuditWriteItemDto item = new NurseStationOrderAuditWriteItemDto();
            item.setOrderType(ReadModelOrderTypeConstants.SERVICE_REQUEST);
            item.setRequestId(sr.getId());
            rejectItems.add(item);
        }
        // Cmd：手麻旁路退回草稿
        if (!rejectItems.isEmpty()) {
            RejectNurseStationOrdersRequest rejectRequest = new RejectNurseStationOrdersRequest();
            rejectRequest.setItems(rejectItems);
            rejectRequest.setReason(WITHDRAW_REJECT_REASON);
            rejectRequest.setSurgeryAnesthWorkstationScope(Boolean.TRUE);
            nurseStationOrderAuditAppService.rejectNurseStationOrders(rejectRequest);
        }
    }

    /**
     * 勾选 id 去重（忽略 null）；空入参得空集。
     *
     * @param ids 原始 id
     * @return 过滤后集合（不可变空集或可变 HashSet）
     */
    private Set<Long> toIdFilter(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptySet();
        }
        Set<Long> out = new HashSet<>();
        for (Long id : ids) {
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }

    /**
     * 解析临时/长期麻醉药执行锚点：优先开立时刻（与护士站临时嘱 planTime 一致）。
     *
     * @param med 药嘱读模型
     * @return planTime；缺开立时刻返回 null
     */
    private LocalDateTime resolveMedicationPlanTime(MedicationRequestListQueryModel med) {
        if (med.getReqOpenedTime() != null) {
            return med.getReqOpenedTime();
        }
        // 长期麻醉药少见：无开立时刻时不擅自推首日频次点
        if (TherapyType.LONG_TERM.getCode().equals(StringUtils.trimToEmpty(med.getTherapyEnum()))) {
            return null;
        }
        return null;
    }

    /**
     * 按就诊+AR 拉麻醉类目 SR。
     *
     * @param encounterId    就诊
     * @param prescriptionNo AR
     * @return 麻醉 SR 列表
     */
    private List<ServiceRequestListModel> listAnesthesiaServiceRequests(Long encounterId, String prescriptionNo) {
        List<ServiceRequestListModel> all =
            serviceRequestQueryService.listByEncounterAndPrescriptionNo(
                encounterId, prescriptionNo, GenerateSource.DOCTOR_PRESCRIPTION.getCode());
        List<ServiceRequestListModel> anesth = new ArrayList<>();
        if (all == null) {
            return anesth;
        }
        for (ServiceRequestListModel row : all) {
            if (row == null) {
                continue;
            }
            if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_ANESTHESIA.equals(row.getCategoryEnum())) {
                anesth.add(row);
            }
        }
        return anesth;
    }

    /**
     * 收集净剩 COMPLETED procedureId。
     *
     * @param encounterId  就诊
     * @param requestId    来源请求
     * @param requestTable 来源表
     * @param out          输出集合
     */
    private void collectNetCompletedProcedureIds(
        Long encounterId, Long requestId, String requestTable, Set<Long> out) {
        List<ProcedureRecordQueryModel> rows =
            procedureQueryService.listNetRemainingCompletedProcedureRecords(
                encounterId, requestId, requestTable);
        if (rows == null) {
            return;
        }
        for (ProcedureRecordQueryModel row : rows) {
            if (row != null && row.getId() != null) {
                out.add(row.getId());
            }
        }
    }

    /**
     * 对本就诊麻醉范围待汇总发放行建汇总（创建路径内已自动发送）。
     *
     * @param encounterId 就诊
     */
    private void createAndSubmitAnesthesiaSummary(Long encounterId) {
        PagePendingDispenseSummaryLinesRequest pendingRequest = new PagePendingDispenseSummaryLinesRequest();
        pendingRequest.setEncounterIds(List.of(encounterId));
        pendingRequest.setMedicineCategoryTab("west");
        pendingRequest.setTherapyFilter("all");
        pendingRequest.setQueryDeadline(LocalDateTime.now().withHour(23).withMinute(59).withSecond(59).withNano(0));
        pendingRequest.setPageNo(1);
        pendingRequest.setPageSize(500);
        pendingRequest.setAnesthesiaApplyOnly(Boolean.TRUE);
        pendingRequest.setSurgeryAnesthWorkstationScope(Boolean.TRUE);
        PagePendingDispenseSummaryLinesResponse pending =
            nurseStationDispenseSummaryAppService.pagePendingDispenseSummaryLines(pendingRequest);
        List<CreateMedicationSummaryDispenseItemDto> items =
            this.collectPendingDispenseItems(pending, encounterId);
        // 无待汇总：可能仅麻醉诊疗无药，或执行未出发放行
        if (items.isEmpty()) {
            return;
        }
        CreateMedicationSummaryRequest createRequest = new CreateMedicationSummaryRequest();
        createRequest.setDispenseItems(items);
        createRequest.setSurgeryAnesthWorkstationScope(Boolean.TRUE);
        nurseStationDispenseSummaryAppService.createMedicationSummary(createRequest);
    }

    /**
     * 从待汇总响应抽出发放勾选项。
     *
     * @param pending     待汇总响应
     * @param encounterId 就诊
     * @return 勾选项
     */
    private List<CreateMedicationSummaryDispenseItemDto> collectPendingDispenseItems(
        PagePendingDispenseSummaryLinesResponse pending, Long encounterId) {
        List<CreateMedicationSummaryDispenseItemDto> items = new ArrayList<>();
        if (pending == null || pending.getPatientGroups() == null) {
            return items;
        }
        for (NurseStationDispenseSummaryPatientGroupDto group : pending.getPatientGroups()) {
            if (group == null || group.getOrderRows() == null) {
                continue;
            }
            for (NurseStationDispenseSummaryOrderRowDto orderRow : group.getOrderRows()) {
                if (orderRow == null || orderRow.getTimePoints() == null) {
                    continue;
                }
                for (NurseStationDispenseSummaryTimePointDto point : orderRow.getTimePoints()) {
                    if (point == null || point.getDispenseId() == null) {
                        continue;
                    }
                    CreateMedicationSummaryDispenseItemDto item = new CreateMedicationSummaryDispenseItemDto();
                    item.setDispenseId(point.getDispenseId());
                    item.setEncounterId(encounterId);
                    items.add(item);
                }
            }
        }
        return items;
    }
}
