/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.returnmedicine.support;

import com.zxplat.application.inpatient.nursestation.ordercancelexecute.assembler.NurseStationOrderCancelExecuteWriteAssembler;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemDomainService;
import com.zxplat.domain.clinical.procedure.entity.Procedure;
import com.zxplat.domain.clinical.procedure.service.ProcedureDomainService;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationdispense.command.DeclinePendingRefundMedicationDispenseCommand;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseDomainService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.EventStatus;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import com.zxplat.domain.workflow.devicerequest.queries.model.DeviceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 住院退药驳回写编排：退药单改已驳回，并撤回本次取消执行对冲与负向账。
 *
 * <p>不新建发药单、不新建账单、不改原已发药和原正向账。绑定诊疗、绑定耗材若与主执行同一计划点，一并撤回取消对冲。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientReturnRejectWriteSupport {

    private final MedicationDispenseDomainService medicationDispenseDomainService;
    private final ProcedureDomainService procedureDomainService;
    private final ProcedureQueryService procedureQueryService;
    private final ChargeItemDomainService chargeItemDomainService;
    private final NurseStationOrderCancelExecuteWriteAssembler nurseStationOrderCancelExecuteWriteAssembler;

    /**
     * 驳回一条仍待退的取消执行退药。
     *
     * @param dispense           待退发放行
     * @param rejectReasonText   驳回原因
     * @param operatorId         操作人
     * @param practitionerId     药师
     * @throws BusinessException 不是待退、未挂取消执行、或费用已结算时
     */
    public void rejectOnePendingReturn(
        MedicationDispense dispense,
        String rejectReasonText,
        Long operatorId,
        Long practitionerId) {
        // 只处理取消执行写出的待退药，避免误驳其它发放
        if (dispense == null || dispense.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.EX_IPR_301_ITEMS_EMPTY, "请选择要驳回的药品");
        }
        // 发药单不是退药单，驳回会改错发放状态
        if (!MedicationDispenseType.REFUND.equals(dispense.getDispenseEnum())) {
            throw new BusinessException(ErrorCodeConstants.EX_IPR_201_STATUS_NOT_ALLOWED, "仅退药单允许驳回");
        }
        // 已退药是终态，不能再驳回
        if (!DispenseStatus.PENDING_REFUND.equals(dispense.getStatusEnum())) {
            throw new BusinessException(ErrorCodeConstants.EX_IPR_201_STATUS_NOT_ALLOWED, "仅待退药允许驳回，请刷新后重试");
        }
        // 没有取消执行锚点时，不能按驳回撤回对冲
        if (dispense.getProcedureId() == null) {
            throw new BusinessException(ErrorCodeConstants.EX_IPR_204_REJECT_NOT_ALLOWED, "退药单未挂取消执行，不能按驳回撤回");
        }
        Procedure cancelRow = this.requireCancelProcedure(dispense.getProcedureId());
        Long originalProcedureId = procedureDomainService.revokeCancelOffsetAfterReturnReject(
            cancelRow.getId(), operatorId);
        chargeItemDomainService.voidPendingOffsetChargesAfterReturnReject(originalProcedureId, operatorId);
        this.revokeSameSlotBindingCancels(originalProcedureId, operatorId);
        DeclinePendingRefundMedicationDispenseCommand command = new DeclinePendingRefundMedicationDispenseCommand();
        command.setOperatorId(operatorId);
        DeclinePendingRefundMedicationDispenseCommand.Item item = new DeclinePendingRefundMedicationDispenseCommand.Item();
        item.setId(dispense.getId());
        item.setDeclineReasonText(rejectReasonText);
        item.setPractitionerId(practitionerId);
        List<DeclinePendingRefundMedicationDispenseCommand.Item> items = new ArrayList<>();
        items.add(item);
        command.setItems(items);
        medicationDispenseDomainService.declinePendingRefundMedicationDispense(command);
    }

    /**
     * 加载仍有效的取消执行记录。
     *
     * @param procedureId 退药单挂接的执行记录主键
     * @return 未删除的 CANCEL 行
     * @throws BusinessException 记录不存在或已不是有效取消执行时
     */
    private Procedure requireCancelProcedure(Long procedureId) {
        List<Procedure> rows = procedureQueryService.listByIds(Collections.singleton(procedureId));
        // 取消记录已删或不是取消执行时，不能按驳回撤回
        if (rows == null || rows.isEmpty() || rows.get(0) == null) {
            throw new BusinessException(ErrorCodeConstants.EX_IPR_204_REJECT_NOT_ALLOWED, "取消执行记录不存在，不能驳回");
        }
        Procedure cancelRow = rows.get(0);
        // 挂的不是 CANCEL，说明不是本次取消执行对冲
        if (!EventStatus.CANCEL.getCode().equals(cancelRow.getStatusEnum())) {
            throw new BusinessException(ErrorCodeConstants.EX_IPR_204_REJECT_NOT_ALLOWED, "退药单未挂取消执行，不能驳回");
        }
        return cancelRow;
    }

    /**
     * 撤回与主执行同一计划点的绑定取消对冲及其负向账。
     *
     * @param originalProcedureId 被对冲的主执行主键
     * @param operatorId          操作人
     */
    private void revokeSameSlotBindingCancels(Long originalProcedureId, Long operatorId) {
        List<Procedure> originals = procedureQueryService.listByIds(Collections.singleton(originalProcedureId));
        // 原执行已不可见时，没有绑定请求可继续撤
        if (originals == null || originals.isEmpty() || originals.get(0) == null) {
            return;
        }
        Procedure original = originals.get(0);
        // 没有来源请求就找不到同计划点的绑定取消
        if (original.getRequestId() == null || original.getRequestTable() == null) {
            return;
        }
        List<Long> basedOnIds = new ArrayList<>();
        basedOnIds.add(original.getRequestId());
        List<ServiceRequest> services = nurseStationOrderCancelExecuteWriteAssembler.loadBindingServiceRequests(
            original.getRequestTable(), basedOnIds);
        List<DeviceRequestListModel> devices = nurseStationOrderCancelExecuteWriteAssembler.loadBindingDeviceRequests(
            original.getRequestTable(), basedOnIds);
        for (ServiceRequest service : services) {
            // 空绑定不参与同计划点撤回
            if (service == null || service.getId() == null) {
                continue;
            }
            this.revokeBindingCancelsAtOccurrence(
                service.getId(),
                TableNameConstants.WKF_SERVICE_REQUEST,
                original.getOccurrenceTime(),
                operatorId);
        }
        for (DeviceRequestListModel device : devices) {
            // 空绑定耗材不参与同计划点撤回
            if (device == null || device.getId() == null) {
                continue;
            }
            this.revokeBindingCancelsAtOccurrence(
                device.getId(),
                TableNameConstants.WKF_DEVICE_REQUEST,
                original.getOccurrenceTime(),
                operatorId);
        }
    }

    /**
     * 软删同一计划点上的绑定取消记录，并删掉对应负向账。
     *
     * @param requestId    绑定请求主键
     * @param requestTable 绑定请求表
     * @param occurrence   主执行计划点
     * @param operatorId   操作人
     */
    private void revokeBindingCancelsAtOccurrence(
        Long requestId,
        String requestTable,
        LocalDateTime occurrence,
        Long operatorId) {
        List<Procedure> rows = procedureQueryService.listByRequestIdAndRequestTable(requestId, requestTable);
        // 该绑定没有执行记录，无需撤回
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (Procedure row : rows) {
            // 已软删或不是取消对冲的行保持不动
            if (row == null || row.getId() == null || Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            if (!EventStatus.CANCEL.getCode().equals(row.getStatusEnum()) || row.getRefundId() == null) {
                continue;
            }
            // 只撤与主执行同一秒的绑定取消，避免误撤其它计划点
            if (!this.sameOccurrenceSecond(row.getOccurrenceTime(), occurrence)) {
                continue;
            }
            Long bindingOriginalId = procedureDomainService.revokeCancelOffsetAfterReturnReject(row.getId(), operatorId);
            chargeItemDomainService.voidPendingOffsetChargesAfterReturnReject(bindingOriginalId, operatorId);
        }
    }

    /**
     * 计划点是否同一秒。取消对冲继承原计划点，纳秒差不单独成槽。
     *
     * @param left  待比较时刻
     * @param right 主执行计划点
     * @return 同一秒时为 true
     */
    private boolean sameOccurrenceSecond(LocalDateTime left, LocalDateTime right) {
        if (left == null || right == null) {
            return false;
        }
        return left.truncatedTo(ChronoUnit.SECONDS).equals(right.truncatedTo(ChronoUnit.SECONDS));
    }
}
