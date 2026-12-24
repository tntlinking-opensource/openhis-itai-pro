/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.ordercancelexecute.service;

import com.zxplat.application.inpatient.surgeryworkstation.constants.InpatientSurgeryWorkstationConstants;
import com.zxplat.application.shared.medicaltech.MedicalTechBilateralHomologySupport;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationOrgScopeSupport;
import com.zxplat.application.shared.validator.CurrentManagedWardLocationIdsResolver;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.application.shared.validator.InpatientPendingSettlementClinicalGate;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.assembler.NurseStationOrderCancelExecuteWriteAssembler;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.dto.CancelExecutionSummaryRebuildContext;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.mapper.NurseStationOrderCancelExecuteMapper;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.request.CancelNurseStationOrderExecutionsRequest;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.response.CancelNurseStationOrderExecutionsResponse;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.InpatientNurseStationTcmOrchestrator;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureDetailQueryModel;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureRecordQueryModel;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.EventStatus;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemDomainService;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.domain.workflow.devicerequest.queries.model.DeviceRequestListModel;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 住院护士站取消执行应用服务（AS-IP-NUR-012，IF-IP-CXL-01）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li><b>IF-IP-CXL-01</b>：已执行 Tab 批量取消——绑定项回退 → CANCEL 对冲 → Dispense/Charge 分轨 →
 *       汇总过滤重建（重建后同事务自动发送，对齐 IF-IP-SUM-04）</li>
 *   <li>{@link EncounterContextReader} + 病区 Resolver：就诊可见性 Gate（BR-IP-CXL-001）</li>
 *   <li>{@link NurseStationOrderCancelExecuteWriteAssembler}：结算 Gate、绑定/Dispense/Charge/汇总重建写编排</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar} →
 * {@code POST /api/app/nurseStationOrderCancelExecute/cancelNurseStationOrderExecutions}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NurseStationOrderCancelExecuteAppService {

    /** 写路径操作人门控（B.6.1）。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;
    /** 手麻科室管辖（麻醉撤回逆流取消执行旁路）。 */
    private final SurgeryAnesthWorkstationOrgScopeSupport surgeryAnesthWorkstationOrgScopeSupport;
    /** 护士站管辖病区收窄（BR-IP-CXL-001）。 */
    private final CurrentManagedWardLocationIdsResolver managedWardLocationIdsResolver;
    /** 住院就诊上下文可见性。 */
    private final EncounterContextReader EncounterContextReader;
    /** Procedure 读侧：Pre 加载与对冲检测。 */
    private final ProcedureQueryService procedureQueryService;
    /** 药品发放读侧：Pre 索引与汇总重建。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    /** Charge 读侧：Pre 结算 Gate 与回退定位。 */
    private final ChargeItemQueryService chargeItemQueryService;
    /** 库存回补写侧（绑定耗材已发路径）。 */
    private final InventoryItemDomainService inventoryItemDomainService;
    /** 字段映射：Request/QueryModel → Command、Response 装配。 */
    private final NurseStationOrderCancelExecuteMapper nurseStationOrderCancelExecuteMapper;
    /** 写路径专项编排：Gate 后 Cmd 分轨与汇总重建。 */
    private final NurseStationOrderCancelExecuteWriteAssembler nurseStationOrderCancelExecuteWriteAssembler;

    /** 中药整方扩行（同 planTime 取消执行）。 */
    private final InpatientNurseStationTcmOrchestrator inpatientNurseStationTcmOrchestrator;
    /** 就诊待结算禁止取消执行写路径。 */
    private final InpatientPendingSettlementClinicalGate inpatientPendingSettlementClinicalGate;

    /** 药品申请读侧（方级扩行索引）。 */
    private final MedicationRequestQueryService medicationRequestQueryService;

    /** 医技协同门禁（取消同态已废；空操作保留调用点）。 */
    private final MedicalTechBilateralHomologySupport medicalTechBilateralHomologySupport;

    /**
     * IF-IP-CXL-01：批量取消已执行医嘱计划点。
     *
     * @param request 就诊、procedureId 与取消原因
     * @return 成功对冲 id 与可选重建 summaryNo
     * @throws BusinessException EX-IP-CXL-201～205
     */
    public CancelNurseStationOrderExecutionsResponse cancelNurseStationOrderExecutions(
        CancelNurseStationOrderExecutionsRequest request) {
        try {
            // Gate：入参非空、procedureId 去重、批上限、取消原因（EX-IP-CXL-201）
            if (request == null) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_CXL_201,
                    "请选择已执行且未取消的计划点");
            }
            List<Long> distinctProcedureIds =
                nurseStationOrderCancelExecuteWriteAssembler.normalizeDistinctProcedureIds(request.getProcedureIds());
            this.assertCancelExecuteGate(request, distinctProcedureIds);
            List<Long> requestedEncounterIds = this.distinctEncounterIds(request.getEncounterIds());
            // Gate：就诊须在护士管辖病区可见范围内（BR-IP-CXL-001）
            List<InpatientEncounterContextQueryModel> visibleEncounterRows =
                this.listVisibleEncounterRows(
                    requestedEncounterIds, request.getSurgeryAnesthWorkstationScope());
            Set<Long> visibleEncounterIds = this.retainVisibleEncounterIds(requestedEncounterIds, visibleEncounterRows);
            // Gate：待结算就诊禁止取消执行（EX-IP-CXL-206）
            inpatientPendingSettlementClinicalGate.assertEncountersAllowOrderClinicalMutation(
                visibleEncounterRows,
                InpatientNurseStationConstants.EX_IP_CXL_206,
                InpatientNurseStationConstants.MSG_ENCOUNTER_PENDING_SETTLEMENT_ORDER_FORBIDDEN);
            if (visibleEncounterIds.isEmpty()) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_CXL_201,
                    "请选择已执行且未取消的计划点");
            }
            // Pre：按 prescription_no + occurrence 扩全方已执行 procedureId（扩行前 Gate 已校验条数）
            List<Long> expandedProcedureIds =
                this.expandCancelProcedureIdsByTcmPrescription(distinctProcedureIds, visibleEncounterIds);
            Long operatorId = currentPractitionerResolver.requireOperatorId(
                InpatientNurseStationConstants.EX_IP_CXL_201,
                "未登录或登录已失效，无法取消执行");
            Long applicantId = currentPractitionerResolver.requirePractitionerId(
                InpatientNurseStationConstants.EX_IP_CXL_201,
                "未解析到当前医务人员，无法取消执行");
            String statusReasonText = request.getStatusReasonText().trim();
            // Pre：批量加载 COMPLETED 行并校验可取消（EX-IP-CXL-202）
            Map<Long, ProcedureRecordQueryModel> completedRowByProcedureId = new HashMap<>();
            Map<String, Set<Long>> basedOnIdsByTable = new HashMap<>();
            for (Long procedureId : expandedProcedureIds) {
                ProcedureRecordQueryModel row = this.mustResolveCancellableCompletedProcedure(
                    procedureId, visibleEncounterIds);
                completedRowByProcedureId.put(procedureId, row);
                if (row.getRequestTable() != null && row.getRequestId() != null) {
                    Set<Long> bucket = basedOnIdsByTable.get(row.getRequestTable());
                    if (bucket == null) {
                        bucket = new HashSet<>();
                        basedOnIdsByTable.put(row.getRequestTable(), bucket);
                    }
                    bucket.add(row.getRequestId());
                }
            }
            // Pre：医技取消同态已废止——空操作保留调用点（协同 DD 软落地）
            this.medicalTechBilateralHomologySupport.assertNurseCancelHomology(completedRowByProcedureId.values());
            // Pre：主医嘱发放行与 Charge 索引
            List<MedicationDispense> dispensesByProcedure =
                medicationDispenseQueryService.listMedicationDispensesByProcedureIds(expandedProcedureIds);
            Map<Long, List<MedicationDispense>> dispensesByProcedureId = new HashMap<>();
            for (MedicationDispense dispense : dispensesByProcedure) {
                if (dispense == null || dispense.getProcedureId() == null) {
                    continue;
                }
                List<MedicationDispense> bucket = dispensesByProcedureId.get(dispense.getProcedureId());
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    dispensesByProcedureId.put(dispense.getProcedureId(), bucket);
                }
                bucket.add(dispense);
            }
            // Pre：按 procedureId 加载有效费用行（结算 Gate；反结再生后排除源 SETTLED，BR-IP-RVS-011）
            List<ChargeItem> mainCharges =
                chargeItemQueryService.listChargeItemsByProcedureIds(expandedProcedureIds, true);
            // Pre：based_on 反查执行自动带（nurse-pricing + 历史 order-execute）；皮试/手动补费另滤
            List<ServiceRequest> bindingServiceRequests = new ArrayList<>();
            List<DeviceRequestListModel> bindingDeviceRequests = new ArrayList<>();
            for (Map.Entry<String, Set<Long>> basedOnEntry : basedOnIdsByTable.entrySet()) {
                String basedOnTable = basedOnEntry.getKey();
                Set<Long> basedOnIds = basedOnEntry.getValue();
                bindingServiceRequests.addAll(
                    nurseStationOrderCancelExecuteWriteAssembler.loadBindingServiceRequests(
                        basedOnTable, basedOnIds));
                bindingDeviceRequests.addAll(
                    nurseStationOrderCancelExecuteWriteAssembler.loadBindingDeviceRequests(
                        basedOnTable, basedOnIds));
            }
            // Pre：绑定 Charge / 派生 Procedure 预加载并入结算 Gate
            Map<Long, Set<Long>> bindingProcedureIdsByServiceRequestId =
                this.indexBindingProcedureIdsByServiceRequestId(bindingServiceRequests);
            List<ChargeItem> allChargesForGate = new ArrayList<>(mainCharges);
            List<Long> bindingProcedureIds = new ArrayList<>();
            for (Set<Long> procedureIdSet : bindingProcedureIdsByServiceRequestId.values()) {
                if (procedureIdSet != null) {
                    bindingProcedureIds.addAll(procedureIdSet);
                }
            }
            if (!bindingProcedureIds.isEmpty()) {
                allChargesForGate.addAll(
                    chargeItemQueryService.listChargeItemsByProcedureIds(bindingProcedureIds, true));
            }
            // Pre：绑定耗材按 service_id 索引费用，供本槽 procedure 关联过滤
            List<Long> bindingDeviceRequestIds = new ArrayList<>();
            for (DeviceRequestListModel deviceReq : bindingDeviceRequests) {
                if (deviceReq != null && deviceReq.getId() != null) {
                    bindingDeviceRequestIds.add(deviceReq.getId());
                }
            }
            Map<Long, List<ChargeItem>> deviceChargesByServiceId = new HashMap<>();
            if (!bindingDeviceRequestIds.isEmpty()) {
                ChargeItemQueryCommand deviceChargeCmd = new ChargeItemQueryCommand();
                deviceChargeCmd.setServiceIds(bindingDeviceRequestIds);
                deviceChargeCmd.setExcludeSupersededSettledLines(true);
                List<ChargeItem> deviceCharges =
                    chargeItemQueryService.listChargeItemsByServiceIds(deviceChargeCmd);
                if (deviceCharges != null) {
                    allChargesForGate.addAll(deviceCharges);
                    for (ChargeItem charge : deviceCharges) {
                        if (charge == null || charge.getServiceId() == null) {
                            continue;
                        }
                        List<ChargeItem> bucket = deviceChargesByServiceId.get(charge.getServiceId());
                        if (bucket == null) {
                            bucket = new ArrayList<>();
                            deviceChargesByServiceId.put(charge.getServiceId(), bucket);
                        }
                        bucket.add(charge);
                    }
                }
            }
            // Pre：药房配药中 Gate（EX-IP-CXL-204，GAP-STALE-004）
            nurseStationOrderCancelExecuteWriteAssembler.assertPharmacyPreparingDispenseGate(dispensesByProcedure);
            // Pre：结算 Gate（EX-IP-CXL-203）
            nurseStationOrderCancelExecuteWriteAssembler.assertSettlementGate(allChargesForGate);
            Map<Long, List<ChargeItem>> bindingChargesByServiceRequestId =
                this.indexBindingChargesByServiceRequestId(allChargesForGate, bindingProcedureIdsByServiceRequestId);
            CancelExecutionSummaryRebuildContext rebuildContext = new CancelExecutionSummaryRebuildContext();
            Map<Long, BigDecimal> inventoryIncreaseAcc = new HashMap<>();
            List<Long> cancelledProcedureIds = new ArrayList<>();
            // Cmd：逐主槽先回退本槽绑定项，再 CANCEL 主医嘱（BR-IP-CXL-006；防误冲其它槽/手动补费）
            for (Long completedProcedureId : expandedProcedureIds) {
                ProcedureRecordQueryModel completedRow = completedRowByProcedureId.get(completedProcedureId);
                if (completedRow == null) {
                    continue;
                }
                // Pre：本槽绑定诊疗（occurrence 秒级对齐）/ 绑定耗材（procedure_id 或 occurrence）
                List<ServiceRequest> slotBindingServices =
                    nurseStationOrderCancelExecuteWriteAssembler.filterBindingServiceRequestsForSlot(
                        bindingServiceRequests, completedRow, bindingChargesByServiceRequestId);
                List<DeviceRequestListModel> slotBindingDevices =
                    nurseStationOrderCancelExecuteWriteAssembler.filterBindingDeviceRequestsForSlot(
                        bindingDeviceRequests,
                        completedProcedureId,
                        completedRow.getOccurrenceTime(),
                        deviceChargesByServiceId);
                // Cmd：绑定诊疗先冲销留痕（nurse-pricing）或历史 void（order-execute）
                for (ServiceRequest derived : slotBindingServices) {
                    List<ChargeItem> derivedCharges = bindingChargesByServiceRequestId.get(derived.getId());
                    if (derivedCharges == null) {
                        derivedCharges = new ArrayList<>();
                    }
                    nurseStationOrderCancelExecuteWriteAssembler.rollbackBindingServiceRequest(
                        derived, statusReasonText, operatorId, derivedCharges);
                }
                // Cmd：绑定耗材发放回退 + 费用冲销（与 IF-IP-PRC-06 同构）
                for (DeviceRequestListModel deviceReq : slotBindingDevices) {
                    nurseStationOrderCancelExecuteWriteAssembler.rollbackBindingDeviceRequest(
                        deviceReq, operatorId, inventoryIncreaseAcc);
                }
                // 写库点 C：追加 CANCEL 对冲（occurrence_time 继承 COMPLETED 行，BR-IP-CXL-003）
                Long newCancelProcedureId = nurseStationOrderCancelExecuteWriteAssembler.appendProcedureCancelOffset(
                    completedRow, statusReasonText, operatorId, completedProcedureId);
                List<MedicationDispense> dispenses = dispensesByProcedureId.get(completedProcedureId);
                if (dispenses != null && !dispenses.isEmpty()) {
                    // Cmd：逐发放行回退 Dispense；Charge 在循环外统一 void（BR-IP-CXL-008）
                    for (MedicationDispense dispense : dispenses) {
                        nurseStationOrderCancelExecuteWriteAssembler.rollbackMainDispenseAndCharge(
                            dispense,
                            newCancelProcedureId,
                            operatorId,
                            rebuildContext);
                    }
                }
                // Cmd：主医嘱执行族 Charge 逻辑删（含 anesthesia-execute，BR-IP-CXL-008/009）
                nurseStationOrderCancelExecuteWriteAssembler.rollbackServiceChargeOnly(
                    operatorId, completedProcedureId);
                cancelledProcedureIds.add(completedProcedureId);
            }
            // Cmd：绑定耗材已发路径累计回补库存
            if (!inventoryIncreaseAcc.isEmpty()) {
                inventoryItemDomainService.increaseQuantities(
                    nurseStationOrderCancelExecuteMapper.toIncreaseQuantityCommand(
                        operatorId, inventoryIncreaseAcc));
            }
            // Cmd：汇总过滤重建
            List<String> rebuiltSummaryNos = nurseStationOrderCancelExecuteWriteAssembler.withdrawAndRebuildSummaryIfNeeded(
                rebuildContext, operatorId, applicantId);
            log.info(
                "NurseStationOrderCancelExecute operatorId={} encounterIds={} procedureIds={} rebuiltSummaryNos={}",
                operatorId,
                requestedEncounterIds,
                expandedProcedureIds,
                rebuiltSummaryNos);
            return nurseStationOrderCancelExecuteMapper.toCancelNurseStationOrderExecutionsResponse(
                cancelledProcedureIds, rebuiltSummaryNos);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("cancelNurseStationOrderExecutions failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_205,
                "取消执行失败，请稍后重试");
        }
    }

    /**
     * Gate：取消执行入参组合校验（EX-IP-CXL-201）。
     *
     * @param request               HTTP 请求
     * @param distinctProcedureIds  去重后的 procedureId
     */
    private void assertCancelExecuteGate(
        CancelNurseStationOrderExecutionsRequest request,
        List<Long> distinctProcedureIds) {
        if (request == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_201,
                "请选择已执行且未取消的计划点");
        }
        if (request.getEncounterIds() == null || request.getEncounterIds().isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_201,
                "请先选择患者");
        }
        if (request.getProcedureIds() == null || request.getProcedureIds().isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_201,
                "请选择已执行且未取消的计划点");
        }
        if (distinctProcedureIds.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_201,
                "请选择已执行且未取消的计划点");
        }
        int nonNullCount = 0;
        for (Long procedureId : request.getProcedureIds()) {
            if (procedureId != null) {
                nonNullCount++;
            }
        }
        if (distinctProcedureIds.size() != nonNullCount) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_201,
                "同批取消执行不能包含重复计划点，请刷新后重试");
        }
        // 单批上限：与前端分批提交对齐；超限须明示条数，禁止误报「未选中」
        if (distinctProcedureIds.size() > InpatientNurseStationConstants.ORDER_CANCEL_EXECUTE_BATCH_MAX) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_201,
                "单批取消执行不得超过 "
                    + InpatientNurseStationConstants.ORDER_CANCEL_EXECUTE_BATCH_MAX
                    + " 个计划点，请分批或由前端自动拆批后重试");
        }
        if (StringUtils.isEmpty(request.getStatusReasonText())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_201,
                "取消原因不能为空");
        }
    }

    /**
     * 加载前端勾选就诊在护士站可见范围内的读模型行。
     *
     * @param requestedEncounterIds 前端勾选就诊
     * @return 可见就诊读模型
     */
    private List<InpatientEncounterContextQueryModel> listVisibleEncounterRows(
        List<Long> requestedEncounterIds,
        Boolean surgeryAnesthWorkstationScope) {
        // 麻醉工作站撤回逆流：手麻科室可见，不依赖护士病区岗
        if (Boolean.TRUE.equals(surgeryAnesthWorkstationScope)) {
            Long practitionerId = currentPractitionerResolver.requirePractitionerId(
                InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_101,
                "未绑定医务人员，无法取消麻醉执行");
            List<Long> orgIds = surgeryAnesthWorkstationOrgScopeSupport.requireSurgeryAnesthOrganizationIds(
                practitionerId, InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_102);
            InpatientEncounterPageQuery orgQuery = new InpatientEncounterPageQuery();
            orgQuery.setOrganizationIds(orgIds);
            orgQuery.setEncounterIdsIn(requestedEncounterIds);
            List<InpatientEncounterContextQueryModel> orgVisible =
                EncounterContextReader.listInpatientEncounterContexts(orgQuery);
            if (orgVisible == null) {
                return Collections.emptyList();
            }
            return orgVisible;
        }
        List<Long> managedWardIds = managedWardLocationIdsResolver.listManagedWardLocationIdsOrEmpty();
        InpatientEncounterPageQuery visibilityQuery =
            nurseStationOrderCancelExecuteMapper.toInpatientEncounterPageQuery(requestedEncounterIds, managedWardIds);
        List<InpatientEncounterContextQueryModel> visibleRows =
            EncounterContextReader.listInpatientEncounterContexts(visibilityQuery);
        if (visibleRows == null) {
            return Collections.emptyList();
        }
        return visibleRows;
    }

    /**
     * 从可见读模型中收窄为请求就诊 id 集合。
     *
     * @param requestedEncounterIds 前端勾选就诊
     * @param visibleRows           可见就诊读模型
     * @return 可见 encounterId 集合
     */
    private Set<Long> retainVisibleEncounterIds(
        List<Long> requestedEncounterIds,
        List<InpatientEncounterContextQueryModel> visibleRows) {
        Set<Long> visibleIdSet = new HashSet<>();
        if (visibleRows != null) {
            for (InpatientEncounterContextQueryModel row : visibleRows) {
                if (row != null && row.getEncounterId() != null) {
                    visibleIdSet.add(row.getEncounterId());
                }
            }
        }
        Set<Long> result = new LinkedHashSet<>();
        for (Long encounterId : requestedEncounterIds) {
            if (encounterId != null && visibleIdSet.contains(encounterId)) {
                result.add(encounterId);
            }
        }
        return result;
    }

    /**
     * 校验并加载可取消的 COMPLETED 执行记录。
     *
     * @param procedureId          待取消 procedureId
     * @param visibleEncounterIds  可见就诊集合
     * @return COMPLETED 行
     */
    private ProcedureRecordQueryModel mustResolveCancellableCompletedProcedure(
        Long procedureId,
        Set<Long> visibleEncounterIds) {
        ProcedureDetailQueryModel detail = procedureQueryService.loadProcedureById(procedureId);
        if (detail == null || detail.getProcedure() == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_202,
                "该计划点不可取消，请刷新后重试");
        }
        ProcedureRecordQueryModel row = detail.getProcedure();
        if (!EventStatus.COMPLETED.getCode().equals(row.getStatusEnum())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_202,
                "该计划点不可取消，请刷新后重试");
        }
        if (row.getEncounterId() == null || !visibleEncounterIds.contains(row.getEncounterId())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_202,
                "该计划点不可取消，请刷新后重试");
        }
        if (!this.isNurseStationCancelProcedureRequestTable(row.getRequestTable())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_202,
                "该计划点不可取消，请刷新后重试");
        }
        if (nurseStationOrderCancelExecuteWriteAssembler.isProcedureAlreadyOffset(
            row.getRequestId(), row.getRequestTable(), procedureId)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_202,
                "该计划点不可取消，请刷新后重试");
        }
        // Gate：医技 TECH 侧执行须在医技站取消；护士站禁止对冲医技行（BR-IP-CXL-018 / 站内不串）
        List<ProcedureRecordQueryModel> nurseSideOnly =
            medicalTechBilateralHomologySupport.filterNurseSideProcedureRecords(List.of(row));
        // Gate：过滤后为空 = 本行为 TECH org，拒绝护士站取消
        if (nurseSideOnly == null || nurseSideOnly.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CXL_202,
                "医技执行记录请在医技工作站取消");
        }
        return row;
    }

    /**
     * 判断 requestTable 是否属于护士站药/诊取消执行链路。
     *
     * @param requestTable 请求表名
     * @return 允许时 true
     */
    private boolean isNurseStationCancelProcedureRequestTable(String requestTable) {
        if (TableNameConstants.MED_MEDICATION_REQUEST.equals(requestTable)) {
            return true;
        }
        if (TableNameConstants.WKF_SERVICE_REQUEST.equals(requestTable)) {
            return true;
        }
        return false;
    }

    /**
     * encounterIds 去重并保持顺序。
     *
     * @param encounterIds 原始列表
     * @return 去重列表
     */
    private List<Long> distinctEncounterIds(List<Long> encounterIds) {
        LinkedHashSet<Long> distinct = new LinkedHashSet<>();
        if (encounterIds != null) {
            for (Long encounterId : encounterIds) {
                if (encounterId != null) {
                    distinct.add(encounterId);
                }
            }
        }
        return new ArrayList<>(distinct);
    }

    /**
     * 绑定诊疗 SR → 其派生 Procedure 主键集合。
     *
     * @param bindingServiceRequests 绑定诊疗列表
     * @return serviceRequestId → 派生 procedureId 集合
     */
    private Map<Long, Set<Long>> indexBindingProcedureIdsByServiceRequestId(
        List<ServiceRequest> bindingServiceRequests) {
        Map<Long, Set<Long>> index = new HashMap<>();
        if (bindingServiceRequests == null) {
            return index;
        }
        for (ServiceRequest derived : bindingServiceRequests) {
            if (derived == null || derived.getId() == null) {
                continue;
            }
            List<ProcedureRecordQueryModel> derivedProcedures = procedureQueryService.getProcedureRecords(
                derived.getId(), TableNameConstants.WKF_SERVICE_REQUEST);
            Set<Long> procedureIdSet = new HashSet<>();
            for (ProcedureRecordQueryModel derivedProcedure : derivedProcedures) {
                if (derivedProcedure != null && derivedProcedure.getId() != null) {
                    procedureIdSet.add(derivedProcedure.getId());
                }
            }
            index.put(derived.getId(), procedureIdSet);
        }
        return index;
    }

    /**
     * 绑定诊疗 SR → 其派生 Procedure 关联 Charge 索引。
     *
     * @param allCharges                            全部 Charge（含绑定）
     * @param bindingProcedureIdsByServiceRequestId 派生 procedureId 索引
     * @return serviceRequestId → Charge 列表
     */
    private Map<Long, List<ChargeItem>> indexBindingChargesByServiceRequestId(
        List<ChargeItem> allCharges,
        Map<Long, Set<Long>> bindingProcedureIdsByServiceRequestId) {
        Map<Long, List<ChargeItem>> index = new HashMap<>();
        if (bindingProcedureIdsByServiceRequestId == null || allCharges == null) {
            return index;
        }
        Map<Long, Long> serviceRequestIdByProcedureId = new HashMap<>();
        for (Map.Entry<Long, Set<Long>> entry : bindingProcedureIdsByServiceRequestId.entrySet()) {
            Long serviceRequestId = entry.getKey();
            Set<Long> procedureIdSet = entry.getValue();
            if (procedureIdSet == null) {
                continue;
            }
            for (Long procedureId : procedureIdSet) {
                if (procedureId != null) {
                    serviceRequestIdByProcedureId.put(procedureId, serviceRequestId);
                }
            }
        }
        for (ChargeItem charge : allCharges) {
            if (charge == null || charge.getProcedureId() == null) {
                continue;
            }
            Long serviceRequestId = serviceRequestIdByProcedureId.get(charge.getProcedureId());
            if (serviceRequestId == null) {
                continue;
            }
            List<ChargeItem> bucket = index.get(serviceRequestId);
            if (bucket == null) {
                bucket = new ArrayList<>();
                index.put(serviceRequestId, bucket);
            }
            bucket.add(charge);
        }
        return index;
    }

    /**
     * 中药方勾选 procedureId 时按 prescription_no + occurrence 扩成全方同计划点可取消 procedureId。
     *
     * @param seedProcedureIds     前端勾选 procedureId（已去重）
     * @param visibleEncounterIds  可见就诊
     * @return 扩行后的 procedureId（去重保序）
     */
    private List<Long> expandCancelProcedureIdsByTcmPrescription(
        List<Long> seedProcedureIds,
        Set<Long> visibleEncounterIds) {
        List<Long> expanded = new ArrayList<>();
        if (seedProcedureIds == null || seedProcedureIds.isEmpty()) {
            return expanded;
        }
        Set<Long> encounterIdsForMedLoad = new LinkedHashSet<>();
        Map<Long, ProcedureRecordQueryModel> seedRowByProcedureId = new LinkedHashMap<>();
        for (Long seedProcedureId : seedProcedureIds) {
            if (seedProcedureId == null) {
                continue;
            }
            ProcedureDetailQueryModel detail = procedureQueryService.loadProcedureById(seedProcedureId);
            if (detail == null || detail.getProcedure() == null) {
                continue;
            }
            ProcedureRecordQueryModel row = detail.getProcedure();
            seedRowByProcedureId.put(seedProcedureId, row);
            if (row.getEncounterId() != null && visibleEncounterIds.contains(row.getEncounterId())) {
                encounterIdsForMedLoad.add(row.getEncounterId());
            }
        }
        Map<Long, List<MedicationRequestListQueryModel>> medByEncounter =
            this.loadMedByEncounterForCancelWrite(encounterIdsForMedLoad);
        Set<String> dedupe = new LinkedHashSet<>();
        for (Long seedProcedureId : seedProcedureIds) {
            if (seedProcedureId == null) {
                continue;
            }
            ProcedureRecordQueryModel seedRow = seedRowByProcedureId.get(seedProcedureId);
            if (seedRow == null) {
                continue;
            }
            if (!TableNameConstants.MED_MEDICATION_REQUEST.equals(seedRow.getRequestTable())) {
                // 诊疗计划点不参与方级扩行
                this.appendCancelProcedureDedupe(expanded, dedupe, seedProcedureId);
                continue;
            }
            Long encounterId = seedRow.getEncounterId();
            Long seedRequestId = seedRow.getRequestId();
            LocalDateTime occurrenceTime = seedRow.getOccurrenceTime();
            List<MedicationRequestListQueryModel> encounterMeds = null;
            if (encounterId != null) {
                encounterMeds = medByEncounter.get(encounterId);
            }
            MedicationRequestListQueryModel seedMed = this.findMedDetail(seedRequestId, encounterMeds);
            if (seedMed == null || !Boolean.TRUE.equals(seedMed.getTcmFlag())) {
                // 非中药或明细缺失时仅取消勾选行
                this.appendCancelProcedureDedupe(expanded, dedupe, seedProcedureId);
                continue;
            }
            List<Long> requestIds = inpatientNurseStationTcmOrchestrator.expandMedRequestIdsByPrescriptionNo(
                encounterId, seedRequestId, encounterMeds);
            boolean expandedAny = false;
            for (Long requestId : requestIds) {
                Long resolvedProcedureId = this.resolveNetCompletedProcedureIdForCancel(
                    requestId,
                    TableNameConstants.MED_MEDICATION_REQUEST,
                    occurrenceTime);
                if (resolvedProcedureId == null) {
                    continue;
                }
                this.appendCancelProcedureDedupe(expanded, dedupe, resolvedProcedureId);
                expandedAny = true;
            }
            if (!expandedAny) {
                // 方内无同 occurrence 可取消行时回退种子 procedureId
                this.appendCancelProcedureDedupe(expanded, dedupe, seedProcedureId);
            }
        }
        return expanded;
    }

    /**
     * 加载取消写路径涉及的就诊药品明细（整方扩行用）。
     *
     * @param encounterIds 就诊主键集合
     * @return 就诊 → 药品明细
     */
    private Map<Long, List<MedicationRequestListQueryModel>> loadMedByEncounterForCancelWrite(Set<Long> encounterIds) {
        Map<Long, List<MedicationRequestListQueryModel>> map = new HashMap<>();
        if (encounterIds == null) {
            return map;
        }
        String doctorSource = GenerateSource.DOCTOR_PRESCRIPTION.getCode();
        for (Long encounterId : encounterIds) {
            if (encounterId == null) {
                continue;
            }
            map.put(encounterId,
                medicationRequestQueryService.listMedicationRequestsByEncounterForDoctorStation(
                    encounterId, doctorSource));
        }
        return map;
    }

    /**
     * 从就诊药品明细中定位单条申请。
     *
     * @param requestId     药品申请主键
     * @param encounterMeds 本就诊药品明细
     * @return 明细行；未命中 null
     */
    private MedicationRequestListQueryModel findMedDetail(
        Long requestId,
        List<MedicationRequestListQueryModel> encounterMeds) {
        if (requestId == null || encounterMeds == null) {
            return null;
        }
        for (MedicationRequestListQueryModel row : encounterMeds) {
            if (row != null && requestId.equals(row.getId())) {
                return row;
            }
        }
        return null;
    }

    /**
     * 解析同 request + occurrence 下可取消的净剩 COMPLETED procedureId。
     *
     * @param requestId      药品/诊疗申请主键
     * @param requestTable   请求表名
     * @param occurrenceTime 计划点 occurrence
     * @return 可取消 procedureId；无则 null
     */
    private Long resolveNetCompletedProcedureIdForCancel(
        Long requestId,
        String requestTable,
        LocalDateTime occurrenceTime) {
        if (requestId == null || StringUtils.isEmpty(requestTable) || occurrenceTime == null) {
            return null;
        }
        List<ProcedureRecordQueryModel> rows = procedureQueryService.getProcedureRecords(requestId, requestTable);
        // Pre：扩行候选仅护士侧 COMPLETED，禁把医技 TECH 行当护士取消目标
        List<ProcedureRecordQueryModel> nurseSideRows =
            medicalTechBilateralHomologySupport.filterNurseSideProcedureRecords(rows);
        Long candidate = null;
        for (ProcedureRecordQueryModel row : nurseSideRows) {
            if (row == null || row.getId() == null) {
                continue;
            }
            if (!EventStatus.COMPLETED.getCode().equals(row.getStatusEnum())) {
                continue;
            }
            if (!occurrenceTime.equals(row.getOccurrenceTime())) {
                continue;
            }
            if (nurseStationOrderCancelExecuteWriteAssembler.isProcedureAlreadyOffset(
                requestId, requestTable, row.getId())) {
                continue;
            }
            if (candidate == null || row.getId() > candidate) {
                candidate = row.getId();
            }
        }
        return candidate;
    }

    /**
     * 按 procedureId 去重追加扩行结果。
     *
     * @param expanded     目标列表
     * @param dedupe       去重键集合
     * @param procedureId  procedure 主键
     */
    private void appendCancelProcedureDedupe(List<Long> expanded, Set<String> dedupe, Long procedureId) {
        if (procedureId == null) {
            return;
        }
        String key = String.valueOf(procedureId);
        if (dedupe.contains(key)) {
            return;
        }
        dedupe.add(key);
        expanded.add(procedureId);
    }
}
