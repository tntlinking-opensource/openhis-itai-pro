/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.refund.support;

import com.zxplat.application.outpatient.nursestation.treatment.request.BatchCancelDispositionRequest;
import com.zxplat.application.outpatient.nursestation.treatment.request.BatchPerformDispositionRequest;
import com.zxplat.application.outpatient.nursestation.treatment.service.OutpatientNurseStationTreatmentAppService;
import com.zxplat.application.outpatient.pharmacy.dispense.dto.DispenseMedicationLineSubmitDto;
import com.zxplat.application.outpatient.pharmacy.dispense.request.DispenseOutpatientMedicationsRequest;
import com.zxplat.application.outpatient.pharmacy.dispense.service.OutpatientPharmacyDispenseAppService;
import com.zxplat.application.outpatient.pharmacy.returnmedicine.request.ConfirmMedicineReturnRequest;
import com.zxplat.application.outpatient.pharmacy.returnmedicine.request.ReturnMedicineItemRequest;
import com.zxplat.application.outpatient.pharmacy.returnmedicine.service.OutpatientPharmacyReturnMedicineAppService;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationdispense.command.CancelMedicationDispenseCommand;
import com.zxplat.domain.medication.medicationdispense.command.CreatePendingRefundDispenseCommand;
import com.zxplat.domain.medication.medicationdispense.command.PrepareMedicationDispenseCommand;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseDomainService;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.medication.medicationrequest.command.CreateRefundMedicationOrderCommand;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestDomainService;
import com.zxplat.domain.share.constants.DoctorStationRefundApplicationConstants;
import com.zxplat.domain.share.constants.MedicationCommonConstants;
import com.zxplat.domain.share.constants.OutpatientNurseStationConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.workflow.devicedispense.command.CancelUndispensedDeviceDispenseCommand;
import com.zxplat.domain.workflow.devicedispense.command.CreatePendingRefundDeviceDispenseCommand;
import com.zxplat.domain.workflow.devicedispense.command.RefundDispensedDeviceDispenseCommand;
import com.zxplat.domain.workflow.devicedispense.entity.DeviceDispense;
import com.zxplat.domain.workflow.devicedispense.service.DeviceDispenseDomainService;
import com.zxplat.domain.workflow.devicedispense.service.DeviceDispenseQueryService;
import com.zxplat.domain.workflow.devicerequest.command.CreateDeviceOrderRefundCommand;
import com.zxplat.domain.workflow.devicerequest.service.DeviceRequestDomainService;
import com.zxplat.domain.workflow.inventoryitem.command.IncreaseQuantityCommand;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemDomainService;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemQueryService;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 门诊半退<strong>整行保留</strong>项临床侧「先撤销再重做」编排：只抄现成退药/取消执行/发药/护士执行入口。
 *
 * <p>人工 vs 系统自动（硬口径）：</p>
 * <ul>
 *   <li><strong>拟退</strong>药/耗（整项或数量半退）：申请侧建待退；执行前须药房退药 / 护士退耗或取消执行（IF-REF-04）；
 *       数量半退重开后再发/再执行亦须人工窗口——本类<strong>不</strong>为 REFUNDING 源登记自动重做。</li>
 *   <li><strong>整行保留</strong>（本单不退的药/耗）：资金全退+重开时由本类<strong>系统自动</strong>撤销并再发/再执行，无需药房/护士二次点击。</li>
 * </ul>
 * <p>整行保留按<strong>发没发</strong>分支：</p>
 * <ul>
 *   <li>药品未发（含已配药未核发 PREPARED）：只作废发放，不建退药单、不记自动再发；</li>
 *   <li>药品已发：建退药单+待退并确认（含库存回补），记自动再发；</li>
 *   <li>耗材未发：建负向耗单+作废发放并 COMPLETED 收口，不记自动再执行；</li>
 *   <li>耗材已配药（PREPARED，自动扣库关）：作废发放、无库存回补，记自动再执行；</li>
 *   <li>耗材已发（COMPLETED）：建待退并确认 + 应用层库存回补，记自动再执行；</li>
 *   <li>拟退耗材「取消执行」须护士事前完成，本类<strong>不</strong>自动取消耗材执行。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutpatientHalfRefundPreservedClinicalSyncSupport {

    /** 收费读侧。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /** 药品发放读/写。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    private final MedicationDispenseDomainService medicationDispenseDomainService;

    /** 药品申请写：建退药负向单。 */
    private final MedicationRequestDomainService medicationRequestDomainService;

    /** 药房退药确认。 */
    private final OutpatientPharmacyReturnMedicineAppService outpatientPharmacyReturnMedicineAppService;

    /** 药房发药确认。 */
    private final OutpatientPharmacyDispenseAppService outpatientPharmacyDispenseAppService;

    /** 耗材发放读/写。 */
    private final DeviceDispenseQueryService deviceDispenseQueryService;
    private final DeviceDispenseDomainService deviceDispenseDomainService;

    /** 耗材请求写：建退耗负向单。 */
    private final DeviceRequestDomainService deviceRequestDomainService;

    /** 库存写：整行保留已发耗材退耗后回补（对称护士取消执行）。 */
    private final InventoryItemDomainService inventoryItemDomainService;

    /** 库存读：按品+库+批定位库存行。 */
    private final InventoryItemQueryService inventoryItemQueryService;

    /** 护士站处置取消/执行。 */
    private final OutpatientNurseStationTreatmentAppService outpatientNurseStationTreatmentAppService;

    /** 执行记录读侧：按诊疗请求找净完成 procedure。 */
    private final ProcedureQueryService procedureQueryService;

    /**
     * 整行保留项临床重做计划：仅登记「本单不退」源在再收费后须系统自动再发/再执行的行。
     */
    @Getter
    public static final class PreservedClinicalRedoPlan {
        /** 整行保留源：撤销前药品已发，再收费后系统自动发药。 */
        private final Set<Long> sourceIdsNeedMedRedispensed = new LinkedHashSet<>();
        /** 整行保留源：撤销前耗材已发/执行，再收费后系统自动执行发材。 */
        private final Set<Long> sourceIdsNeedDeviceReexecute = new LinkedHashSet<>();
        /** 整行保留源：撤销前诊疗已执行，再收费后系统自动再执行。 */
        private final Set<Long> sourceIdsNeedServiceReexecute = new LinkedHashSet<>();

        /**
         * @return 是否无需任何重做
         */
        public boolean isEmpty() {
            return this.sourceIdsNeedMedRedispensed.isEmpty()
                && this.sourceIdsNeedDeviceReexecute.isEmpty()
                && this.sourceIdsNeedServiceReexecute.isEmpty();
        }
    }

    /**
     * 捕获整行保留源临床态并按全退口径撤销；数量半退（REFUNDING）源跳过。
     *
     * @param encounterId 就诊主键
     * @param sources     保留源规格（可含数量半退源，本方法对其无临床写）
     * @param operatorId  操作人
     * @return 再收费后重做计划（仅整行保留已发/已执行）
     */
    public PreservedClinicalRedoPlan captureAndUndoPreservedClinical(
        Long encounterId,
        List<OutpatientHalfRefundPreservedLineRegenerator.PreservedSourceSpec> sources,
        Long operatorId
    ) {
        PreservedClinicalRedoPlan plan = new PreservedClinicalRedoPlan();
        // Gate：无保留源则跳过。
        if (encounterId == null || sources == null || sources.isEmpty() || operatorId == null) {
            return plan;
        }
        List<Long> sourceIds = new ArrayList<>();
        for (OutpatientHalfRefundPreservedLineRegenerator.PreservedSourceSpec spec : sources) {
            if (spec != null && spec.getSourceChargeItemId() != null) {
                sourceIds.add(spec.getSourceChargeItemId());
            }
        }
        if (sourceIds.isEmpty()) {
            return plan;
        }
        ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
        loadCmd.setIds(sourceIds);
        List<ChargeItem> sourceRows = this.chargeItemQueryService.loadChargeItemsByIds(loadCmd);
        List<Long> cancelProcedureIds = new ArrayList<>();
        for (ChargeItem src : sourceRows) {
            if (src == null || !encounterId.equals(src.getEncounterId())) {
                continue;
            }
            // Gate：数量半退源已 REFUNDING——申请侧已按发没发处理；禁止再退药/退耗，亦不登记自动再发/再执行（须人工窗口）。
            if (ChargeItemStatus.REFUNDING.getCode().equals(src.getStatusEnum())) {
                continue;
            }
            // Cmd：项目半退保留源（SETTLED）按发没发分支撤销（与申请侧同构）；耗材执行须事前取消，此处不自动取消。
            this.undoMedicationOnPreservedSource(src, operatorId, plan);
            this.undoDeviceOnPreservedSource(src, operatorId, plan);
            // Cmd：仅诊疗保留源可取消已完成 procedure；耗材 deviceDispenseIds 恒空（先取消执行不在本路径）。
            this.collectCompletedProcedureForCancel(encounterId, src, plan, cancelProcedureIds);
        }
        // Cmd：护士站取消已执行诊疗（抄 IF-NUR-05）；不传耗材发放——耗材执行须事前取消。
        if (!cancelProcedureIds.isEmpty()) {
            BatchCancelDispositionRequest cancelRequest = new BatchCancelDispositionRequest();
            cancelRequest.setEncounterId(encounterId);
            cancelRequest.setOperatorId(operatorId);
            cancelRequest.setStatusReasonText("门诊半退自动撤销保留项诊疗执行");
            cancelRequest.setProcedureIds(cancelProcedureIds);
            cancelRequest.setDeviceDispenseIds(Collections.emptyList());
            this.outpatientNurseStationTreatmentAppService.batchCancelDisposition(cancelRequest);
        }
        return plan;
    }

    /**
     * 再收费成功后：仅对整行保留计划系统自动发药 / 执行耗材与诊疗（抄发药窗 + IF-NUR-04）。
     *
     * <p>数量半退重开行不在计划内，须药房/护士人工再发或再执行。</p>
     *
     * @param encounterId        就诊主键
     * @param newChargeItemIds   半退重开后已结算收费行
     * @param plan               撤销前捕获的重做计划
     * @param operatorId         操作人
     */
    public void redoPreservedClinicalAfterResettle(
        Long encounterId,
        List<Long> newChargeItemIds,
        PreservedClinicalRedoPlan plan,
        Long operatorId
    ) {
        // Gate：无计划或无新行则跳过。
        if (plan == null || plan.isEmpty() || newChargeItemIds == null || newChargeItemIds.isEmpty()
            || encounterId == null || operatorId == null) {
            return;
        }
        ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
        loadCmd.setIds(newChargeItemIds);
        List<ChargeItem> newRows = this.chargeItemQueryService.loadChargeItemsByIds(loadCmd);
        List<DispenseMedicationLineSubmitDto> medLines = new ArrayList<>();
        List<Long> deviceDispenseIds = new ArrayList<>();
        List<Long> serviceRequestIds = new ArrayList<>();
        for (ChargeItem row : newRows) {
            if (row == null || row.getRefundId() == null) {
                continue;
            }
            Long sourceId = row.getRefundId();
            // 药品：源曾已发 → 新发放行自动核发。
            if (plan.getSourceIdsNeedMedRedispensed().contains(sourceId)
                && TableNameConstants.MED_MEDICATION_DISPENSE.equals(row.getDispenseTable())
                && row.getDispenseId() != null) {
                DispenseMedicationLineSubmitDto line = new DispenseMedicationLineSubmitDto();
                line.setDispenseId(row.getDispenseId());
                medLines.add(line);
            }
            // 耗材：源曾已发/执行 → 新发材行自动执行。
            if (plan.getSourceIdsNeedDeviceReexecute().contains(sourceId)
                && TableNameConstants.WKF_DEVICE_DISPENSE.equals(row.getDispenseTable())
                && row.getDispenseId() != null) {
                deviceDispenseIds.add(row.getDispenseId());
            }
            // 诊疗：源曾已执行 → 新请求自动再执行。
            if (plan.getSourceIdsNeedServiceReexecute().contains(sourceId)
                && TableNameConstants.WKF_SERVICE_REQUEST.equals(row.getServiceTable())
                && row.getServiceId() != null) {
                serviceRequestIds.add(row.getServiceId());
            }
        }
        if (!medLines.isEmpty()) {
            // Pre：半退重开发放落 PREPARATION；核发 API 只认已配/待发——须先领域配药再抄发药窗。
            this.preparePreservedMedicationDispensesBeforeAutoDispense(medLines, operatorId);
            DispenseOutpatientMedicationsRequest dispenseRequest = new DispenseOutpatientMedicationsRequest();
            dispenseRequest.setEncounterId(encounterId);
            dispenseRequest.setLines(medLines);
            // Cmd：抄药房核发入口（库存扣减与追溯 OUT 同路径）。
            this.outpatientPharmacyDispenseAppService.dispenseOutpatientMedications(dispenseRequest);
            log.info(
                "half-refund auto redispensed medicines encounterId={} lineCount={}",
                encounterId,
                medLines.size());
        }
        if (!deviceDispenseIds.isEmpty() || !serviceRequestIds.isEmpty()) {
            BatchPerformDispositionRequest performRequest = new BatchPerformDispositionRequest();
            performRequest.setEncounterId(encounterId);
            performRequest.setOperatorId(operatorId);
            performRequest.setDeviceDispenseIds(deviceDispenseIds);
            performRequest.setServiceRequestIds(serviceRequestIds);
            // Cmd：抄护士站批量执行入口。
            this.outpatientNurseStationTreatmentAppService.batchPerformDisposition(performRequest);
            log.info(
                "half-refund auto reexecuted disposition encounterId={} devices={} services={}",
                encounterId,
                deviceDispenseIds.size(),
                serviceRequestIds.size());
        }
    }

    /**
     * 整行保留自动再发前：把仍为 {@code PREPARATION} 的重开发放推进到待发（领域配药），避免「当前状态不允许发药」。
     *
     * <p>不走药房保存配药 AppService（调配/发药人互斥门禁）；批号/库位沿用 FIFO 重开草稿。</p>
     *
     * @param medLines   待自动核发的发放行
     * @param operatorId 退费操作人（作配药人写入）
     */
    private void preparePreservedMedicationDispensesBeforeAutoDispense(
        List<DispenseMedicationLineSubmitDto> medLines,
        Long operatorId
    ) {
        // Gate：无行则跳过。
        if (medLines == null || medLines.isEmpty() || operatorId == null) {
            return;
        }
        LinkedHashSet<Long> dispenseIds = new LinkedHashSet<>();
        for (DispenseMedicationLineSubmitDto line : medLines) {
            if (line != null && line.getDispenseId() != null) {
                dispenseIds.add(line.getDispenseId());
            }
        }
        // Gate：无线上发放主键则跳过。
        if (dispenseIds.isEmpty()) {
            return;
        }
        List<MedicationDispense> dispenses =
            this.medicationDispenseQueryService.listMedicationDispensesByIds(new ArrayList<>(dispenseIds));
        List<PrepareMedicationDispenseCommand.Item> prepareItems = new ArrayList<>();
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null || dispense.getId() == null) {
                continue;
            }
            // 已配/待发可直接核发；仅待配药须先推进。
            if (!DispenseStatus.PREPARATION.equals(dispense.getStatusEnum())) {
                continue;
            }
            PrepareMedicationDispenseCommand.Item item = new PrepareMedicationDispenseCommand.Item();
            item.setId(dispense.getId());
            item.setPreparerId(operatorId);
            item.setLocationId(dispense.getLocationId());
            item.setLocationStoreId(dispense.getLocationStoreId());
            item.setLotNumber(dispense.getLotNumber());
            item.setTraceNo(dispense.getTraceNo());
            BigDecimal qty = dispense.getQuantity();
            if (qty == null) {
                qty = dispense.getDispenseQuantity();
            }
            item.setQuantity(qty);
            prepareItems.add(item);
        }
        // Gate：无需配药推进。
        if (prepareItems.isEmpty()) {
            return;
        }
        PrepareMedicationDispenseCommand prepareCmd = new PrepareMedicationDispenseCommand();
        prepareCmd.setOperatorId(operatorId);
        prepareCmd.setItems(prepareItems);
        // Cmd：PREPARATION → IN_PROGRESS，与门诊「保存配药」同态，供后续核发门禁放行。
        this.medicationDispenseDomainService.prepareMedicationDispense(prepareCmd);
        log.info(
            "half-refund auto prepared medicines before redispense operatorId={} itemCount={}",
            operatorId,
            prepareItems.size());
    }

    /**
     * 撤销<strong>整行保留</strong>源药品发放：未发作废；已发建待退并确认退药（系统自动，无需药房窗口）。
     *
     * @param src        源收费行
     * @param operatorId 操作人
     * @param plan       重做计划
     */
    private void undoMedicationOnPreservedSource(
        ChargeItem src,
        Long operatorId,
        PreservedClinicalRedoPlan plan
    ) {
        Long medReqId = this.resolveMedicationRequestId(src);
        if (medReqId == null) {
            return;
        }
        List<MedicationDispense> dispenses =
            this.medicationDispenseQueryService.listMedicationDispensesByMedReqIds(
                Collections.singletonList(medReqId));
        List<CancelMedicationDispenseCommand.Item> cancelItems = new ArrayList<>();
        List<ReturnMedicineItemRequest> returnItems = new ArrayList<>();
        for (MedicationDispense dispense : dispenses) {
            if (dispense == null || dispense.getId() == null || Boolean.TRUE.equals(dispense.getIsDeleted())) {
                continue;
            }
            DispenseStatus status = dispense.getStatusEnum();
            // 未发/可作废（含已配药未核发 PREPARED）：作废发放；未发不记自动再发。
            if (status == null) {
                continue;
            }
            if (DispenseStatus.DRAFT.equals(status)
                || DispenseStatus.PREPARATION.equals(status)
                || DispenseStatus.PREPARED.equals(status)
                || DispenseStatus.IN_PROGRESS.equals(status)) {
                try {
                    dispense.ensureCancellable();
                    CancelMedicationDispenseCommand.Item item = new CancelMedicationDispenseCommand.Item();
                    item.setId(dispense.getId());
                    item.setNotPerformedReasonEnum(
                        DoctorStationRefundApplicationConstants.MEDICATION_DISPENSE_NOT_PERFORMED_REASON_OUTPATIENT_REFUND_APP);
                    cancelItems.add(item);
                } catch (RuntimeException ex) {
                    // Gate：不可作废则跳过本条，避免阻断半退主路径；记日志便于现场排查残留发放。
                    log.warn(
                        "half-refund preserved med cancel skipped dispenseId={} status={} reason={}",
                        dispense.getId(),
                        status,
                        ex.getMessage());
                }
                continue;
            }
            // 已发：记重做计划，建待退并对冲确认。
            if (DispenseStatus.COMPLETED.equals(status) || DispenseStatus.PART_COMPLETED.equals(status)) {
                plan.getSourceIdsNeedMedRedispensed().add(src.getId());
                CreateRefundMedicationOrderCommand refundOrderCmd = new CreateRefundMedicationOrderCommand();
                refundOrderCmd.setOriginRequestId(medReqId);
                refundOrderCmd.setOperatorId(operatorId);
                refundOrderCmd.setRefundQuantity(dispense.getQuantity());
                Long refundRequestId = this.medicationRequestDomainService.createRefundMedicationOrder(refundOrderCmd);
                CreatePendingRefundDispenseCommand pendingCmd = new CreatePendingRefundDispenseCommand();
                pendingCmd.setOperatorId(operatorId);
                pendingCmd.setOriginDispenseId(dispense.getId());
                pendingCmd.setRefundRequestId(refundRequestId);
                pendingCmd.setRefundQuantity(dispense.getQuantity());
                Long pendingRefundDispenseId =
                    this.medicationDispenseDomainService.createPendingRefundDispense(pendingCmd);
                ReturnMedicineItemRequest returnItem = new ReturnMedicineItemRequest();
                returnItem.setDispenseId(pendingRefundDispenseId);
                returnItem.setRequestId(refundRequestId);
                returnItem.setTableName(TableNameConstants.MED_MEDICATION_REQUEST);
                returnItems.add(returnItem);
            }
            // 其它态（DECLINED/已退对冲挂在负向单上等）：不建退药、不记再发。
        }
        // Cmd：未发只作废——与申请侧一致，不建退药单、不记自动再发。
        if (!cancelItems.isEmpty()) {
            CancelMedicationDispenseCommand cancelCmd = new CancelMedicationDispenseCommand();
            cancelCmd.setOperatorId(operatorId);
            cancelCmd.setItems(cancelItems);
            this.medicationDispenseDomainService.cancelMedicationDispense(cancelCmd);
        }
        // Cmd：已发才确认退药并记再发计划。
        if (!returnItems.isEmpty()) {
            ConfirmMedicineReturnRequest confirmRequest = new ConfirmMedicineReturnRequest();
            confirmRequest.setItems(returnItems);
            confirmRequest.setConfirmType(MedicationCommonConstants.OUTPATIENT_PHARMACY_RETURN_CONFIRM_TYPE_CONFIRM);
            confirmRequest.setReason("门诊半退自动退药（保留项全退撤销）");
            this.outpatientPharmacyReturnMedicineAppService.confirmMedicineReturn(confirmRequest);
        }
    }

    /**
     * 撤销<strong>整行保留</strong>源耗材发放：未发作废；已发建待退并确认，且<strong>回补库存</strong>（对称护士取消执行）。
     *
     * <p>领域退耗只推进发放态；物理库存须应用层回补，否则后续自动再执行会二次扣库。
     * {@code PREPARED}（自动扣库关时护士「已执行」）无库存变动：作废后仍记再执行，禁止漏作废致源行残留。</p>
     *
     * @param src        源收费行
     * @param operatorId 操作人
     * @param plan       重做计划
     */
    private void undoDeviceOnPreservedSource(
        ChargeItem src,
        Long operatorId,
        PreservedClinicalRedoPlan plan
    ) {
        Long deviceReqId = this.resolveDeviceRequestId(src);
        if (deviceReqId == null) {
            return;
        }
        List<DeviceDispense> dispenses =
            this.deviceDispenseQueryService.listDeviceDispensesByDeviceReqIds(
                Collections.singletonList(deviceReqId));
        List<CancelUndispensedDeviceDispenseCommand.CancelUndispensedDeviceDispenseItemCommand> cancelItems =
            new ArrayList<>();
        Map<Long, BigDecimal> inventoryIncreaseByItemId = new HashMap<>();
        // Asm：true=已走退耗/已配药再执行路径；false 且有作废项=纯未发，补负向耗单放行 IF-REF-04 形态。
        boolean hadClinicallyTouched = false;
        for (DeviceDispense dispense : dispenses) {
            if (dispense == null || dispense.getId() == null) {
                continue;
            }
            String status = dispense.getStatusEnum();
            if (status == null) {
                continue;
            }
            // 未发：只收集作废项（对齐申请侧）。
            if (DispenseStatus.DRAFT.getCode().equals(status)
                || DispenseStatus.PREPARATION.getCode().equals(status)
                || DispenseStatus.IN_PROGRESS.getCode().equals(status)) {
                CancelUndispensedDeviceDispenseCommand.CancelUndispensedDeviceDispenseItemCommand item =
                    new CancelUndispensedDeviceDispenseCommand.CancelUndispensedDeviceDispenseItemCommand();
                item.setId(dispense.getId());
                item.setNotPerformedReasonEnum(
                    DoctorStationRefundApplicationConstants.DEVICE_DISPENSE_NOT_PERFORMED_REASON_OUTPATIENT_REFUND_APP);
                cancelItems.add(item);
                continue;
            }
            // PREPARED：自动扣库关的护士已执行态——未扣库故不回补；作废后须自动再执行。
            if (DispenseStatus.PREPARED.getCode().equals(status)) {
                hadClinicallyTouched = true;
                plan.getSourceIdsNeedDeviceReexecute().add(src.getId());
                CancelUndispensedDeviceDispenseCommand.CancelUndispensedDeviceDispenseItemCommand item =
                    new CancelUndispensedDeviceDispenseCommand.CancelUndispensedDeviceDispenseItemCommand();
                item.setId(dispense.getId());
                item.setNotPerformedReasonEnum(
                    DoctorStationRefundApplicationConstants.DEVICE_DISPENSE_NOT_PERFORMED_REASON_OUTPATIENT_REFUND_APP);
                cancelItems.add(item);
                continue;
            }
            // 已发：建待退并确认（与医生站申请退耗同构），记自动再执行；状态变更前采集回补量。
            if (DispenseStatus.COMPLETED.getCode().equals(status)
                || DispenseStatus.PART_COMPLETED.getCode().equals(status)) {
                hadClinicallyTouched = true;
                plan.getSourceIdsNeedDeviceReexecute().add(src.getId());
                // Pre：回补量须在退耗推进前采集（批号/库位/数量），对齐护士取消执行。
                this.accumulateDeviceInventoryIncreaseForCompletedDispense(dispense, inventoryIncreaseByItemId);
                CreateDeviceOrderRefundCommand refundCmd = new CreateDeviceOrderRefundCommand();
                refundCmd.setOperatorId(operatorId);
                CreateDeviceOrderRefundCommand.CreateDeviceOrderRefundItemCommand refundItem =
                    new CreateDeviceOrderRefundCommand.CreateDeviceOrderRefundItemCommand();
                refundItem.setSourceRequestId(deviceReqId);
                refundItem.setRefundQuantity(dispense.getQuantity());
                refundItem.setReason(
                    DoctorStationRefundApplicationConstants.DEVICE_ORDER_REFUND_REASON_OUTPATIENT_REFUND_APP);
                refundCmd.setItem(refundItem);
                Long refundDeviceReqId = this.deviceRequestDomainService.createDeviceOrderRefund(refundCmd);
                CreatePendingRefundDeviceDispenseCommand pendingCmd = new CreatePendingRefundDeviceDispenseCommand();
                pendingCmd.setOperatorId(operatorId);
                CreatePendingRefundDeviceDispenseCommand.CreatePendingRefundDeviceDispenseItemCommand pendingItem =
                    new CreatePendingRefundDeviceDispenseCommand.CreatePendingRefundDeviceDispenseItemCommand();
                pendingItem.setSourceDispenseId(dispense.getId());
                pendingItem.setRefundQuantity(dispense.getQuantity());
                pendingItem.setRefundDeviceRequestId(refundDeviceReqId);
                pendingCmd.setItem(pendingItem);
                Long pendingId = this.deviceDispenseDomainService.createPendingRefundDeviceDispense(pendingCmd);
                RefundDispensedDeviceDispenseCommand.RefundDispensedDeviceDispenseItemCommand confirmItem =
                    new RefundDispensedDeviceDispenseCommand.RefundDispensedDeviceDispenseItemCommand();
                confirmItem.setId(pendingId);
                confirmItem.setRefundQuantity(dispense.getQuantity());
                confirmItem.setPractitionerId(operatorId);
                confirmItem.setReasonText("门诊半退自动退耗（保留项全退撤销）");
                RefundDispensedDeviceDispenseCommand refundDispenseCmd = new RefundDispensedDeviceDispenseCommand();
                refundDispenseCmd.setOperatorId(operatorId);
                refundDispenseCmd.setItems(Collections.singletonList(confirmItem));
                this.deviceDispenseDomainService.refundDispensedDeviceDispense(refundDispenseCmd);
                this.deviceRequestDomainService.completeDeviceRequestAfterRefund(refundDeviceReqId);
            }
        }
        // Cmd：未发/已配药作废——领域一次仅一条，须逐条调用。
        for (CancelUndispensedDeviceDispenseCommand.CancelUndispensedDeviceDispenseItemCommand cancelItem : cancelItems) {
            CancelUndispensedDeviceDispenseCommand cancelCmd = new CancelUndispensedDeviceDispenseCommand();
            cancelCmd.setOperatorId(operatorId);
            cancelCmd.setItems(Collections.singletonList(cancelItem));
            this.deviceDispenseDomainService.cancelUndispensedDeviceDispense(cancelCmd);
        }
        // Cmd：已发退耗后回补物理库存，供后续自动再执行扣库闭环（净库存不变）；PREPARED 路径无回补量。
        this.flushDeviceInventoryIncrease(operatorId, inventoryIncreaseByItemId);
        // Cmd：纯未发（无已发/已配药再执行）对齐申请侧——建负向耗单并直接 COMPLETED；不记再执行。
        if (!hadClinicallyTouched && !cancelItems.isEmpty()) {
            CreateDeviceOrderRefundCommand refundCmd = new CreateDeviceOrderRefundCommand();
            refundCmd.setOperatorId(operatorId);
            CreateDeviceOrderRefundCommand.CreateDeviceOrderRefundItemCommand refundItem =
                new CreateDeviceOrderRefundCommand.CreateDeviceOrderRefundItemCommand();
            refundItem.setSourceRequestId(deviceReqId);
            refundItem.setRefundQuantity(src.getQuantityValue());
            refundItem.setReason(
                DoctorStationRefundApplicationConstants.DEVICE_ORDER_REFUND_REASON_OUTPATIENT_REFUND_APP);
            refundCmd.setItem(refundItem);
            Long refundDeviceReqId = this.deviceRequestDomainService.createDeviceOrderRefund(refundCmd);
            this.deviceRequestDomainService.completeDeviceRequestAfterRefund(refundDeviceReqId);
        }
    }

    /**
     * 已发耗材退耗前回补量采集：品+库+真实批号定位库存行（占位批号跳过）。
     *
     * @param dispense                     源已发发放行
     * @param inventoryIncreaseByItemId    库存主键 → 回补量累加
     */
    private void accumulateDeviceInventoryIncreaseForCompletedDispense(
        DeviceDispense dispense,
        Map<Long, BigDecimal> inventoryIncreaseByItemId
    ) {
        // Gate：缺库位/品规/批号则无法定位库存行（与护士站编排同口径）。
        if (dispense == null || inventoryIncreaseByItemId == null) {
            return;
        }
        Long locationId = dispense.getLocationId();
        Long deviceDefId = dispense.getDeviceDefId();
        String lot = dispense.getLotNumber();
        if (locationId == null || deviceDefId == null || StringUtils.isEmpty(lot)) {
            return;
        }
        String lotTrim = lot.trim();
        // Gate：护士站占位批号未真实扣库，不回补。
        if (OutpatientNurseStationConstants.OUTPATIENT_NURSE_STATION_DEVICE_LOT_PLACEHOLDER.equals(lotTrim)) {
            return;
        }
        BigDecimal incQty = dispense.getDispenseQuantity();
        if (incQty == null) {
            incQty = dispense.getQuantity();
        }
        // Gate：回补量须为正。
        if (incQty == null || incQty.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        Long inventoryItemId = this.inventoryItemQueryService.requireInventoryItemIdForDeviceDispenseBatch(
            TableNameConstants.ADM_DEVICE_DEFINITION, deviceDefId, locationId, lotTrim);
        BigDecimal existed = inventoryIncreaseByItemId.get(inventoryItemId);
        if (existed == null) {
            inventoryIncreaseByItemId.put(inventoryItemId, incQty);
            return;
        }
        inventoryIncreaseByItemId.put(inventoryItemId, existed.add(incQty));
    }

    /**
     * 落库耗材库存回补（整行保留自动退耗后）。
     *
     * @param operatorId                操作人
     * @param inventoryIncreaseByItemId 库存主键 → 回补量
     */
    private void flushDeviceInventoryIncrease(Long operatorId, Map<Long, BigDecimal> inventoryIncreaseByItemId) {
        // Gate：无回补量则跳过。
        if (operatorId == null || inventoryIncreaseByItemId == null || inventoryIncreaseByItemId.isEmpty()) {
            return;
        }
        IncreaseQuantityCommand inc = new IncreaseQuantityCommand();
        inc.setOperatorId(operatorId);
        List<IncreaseQuantityCommand.IncreaseQuantityItemCommand> items = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : inventoryIncreaseByItemId.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            IncreaseQuantityCommand.IncreaseQuantityItemCommand item =
                new IncreaseQuantityCommand.IncreaseQuantityItemCommand();
            item.setId(entry.getKey());
            item.setIncreaseQty(entry.getValue());
            items.add(item);
        }
        // Gate：过滤后无有效项。
        if (items.isEmpty()) {
            return;
        }
        inc.setItems(items);
        // Cmd：物理库存回补，对齐护士站 batchCancelDisposition。
        this.inventoryItemDomainService.increaseQuantities(inc);
        log.info(
            "half-refund auto restored device inventory operatorId={} itemCount={}",
            operatorId,
            items.size());
    }

    /**
     * 收集保留源诊疗已完成执行记录，供护士站取消。
     *
     * @param encounterId         就诊
     * @param src                 源收费行
     * @param plan                重做计划
     * @param cancelProcedureIds  汇总 procedureId
     */
    private void collectCompletedProcedureForCancel(
        Long encounterId,
        ChargeItem src,
        PreservedClinicalRedoPlan plan,
        List<Long> cancelProcedureIds
    ) {
        if (!TableNameConstants.WKF_SERVICE_REQUEST.equals(src.getServiceTable()) || src.getServiceId() == null) {
            return;
        }
        Optional<Long> procedureId =
            this.procedureQueryService.findNetCompletedProcedureIdByServiceRequest(encounterId, src.getServiceId());
        if (procedureId.isEmpty()) {
            return;
        }
        plan.getSourceIdsNeedServiceReexecute().add(src.getId());
        cancelProcedureIds.add(procedureId.get());
    }

    /**
     * 解析药品申请主键（兼容发放锚点）。
     *
     * @param row 收费行
     * @return 药嘱主键
     */
    private Long resolveMedicationRequestId(ChargeItem row) {
        if (TableNameConstants.MED_MEDICATION_REQUEST.equals(row.getServiceTable())) {
            return row.getServiceId();
        }
        Long dispenseId = null;
        if (TableNameConstants.MED_MEDICATION_DISPENSE.equals(row.getServiceTable())) {
            dispenseId = row.getServiceId();
        } else if (TableNameConstants.MED_MEDICATION_DISPENSE.equals(row.getDispenseTable())) {
            dispenseId = row.getDispenseId();
        }
        if (dispenseId == null) {
            return null;
        }
        Map<Long, Long> mapped =
            this.medicationDispenseQueryService.mapMedicationDispenseIdsToMedReqIds(
                Collections.singletonList(dispenseId));
        return mapped.get(dispenseId);
    }

    /**
     * 解析耗材申请主键（兼容发放锚点）。
     *
     * @param row 收费行
     * @return 耗材请求主键
     */
    private Long resolveDeviceRequestId(ChargeItem row) {
        if (TableNameConstants.WKF_DEVICE_REQUEST.equals(row.getServiceTable())) {
            return row.getServiceId();
        }
        Long dispenseId = null;
        if (TableNameConstants.WKF_DEVICE_DISPENSE.equals(row.getServiceTable())) {
            dispenseId = row.getServiceId();
        } else if (TableNameConstants.WKF_DEVICE_DISPENSE.equals(row.getDispenseTable())) {
            dispenseId = row.getDispenseId();
        }
        if (dispenseId == null) {
            return null;
        }
        Map<Long, Long> mapped =
            this.deviceDispenseQueryService.mapDeviceDispenseIdsToDeviceReqIds(
                Collections.singletonList(dispenseId));
        return mapped.get(dispenseId);
    }
}
