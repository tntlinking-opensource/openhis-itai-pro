/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.orderexecute.support;

import com.zxplat.application.inpatient.nursestation.orderexecute.mapper.NurseStationOrderExecuteMapper;
import com.zxplat.application.shared.nursestation.ProcedureExecutionPerformerOrchestrator;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureDetailQueryModel;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureRecordQueryModel;
import com.zxplat.domain.clinical.procedure.service.ProcedureDomainService;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.EventStatus;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * IF-IP-EXE-05 取消不执行写编排：对净 STOPPED 追加 CANCEL 对冲并释放 occurrence 槽。
 *
 * <p>不写 Dispense/Charge（不执行本就未落发药/账单）。写编排同构取消执行：
 * {@code create→start→挂 PRIMARY→cancel(refund_id=STOPPED)}。
 * 读侧与取消执行分轨：净态仅 pending（回待执行），不对 cancelled 双 Tab（BR-IP-EXE-043）。</p>
 */
@Component
@RequiredArgsConstructor
public class NurseStationCancelSkippedWriteAssembler {

    /** Procedure 写侧。 */
    private final ProcedureDomainService procedureDomainService;
    /** Procedure 读侧。 */
    private final ProcedureQueryService procedureQueryService;
    /** 主执行人挂接。 */
    private final ProcedureExecutionPerformerOrchestrator procedureExecutionPerformerOrchestrator;
    /** 映射：STOPPED 行 → create/start/cancel 命令。 */
    private final NurseStationOrderExecuteMapper nurseStationOrderExecuteMapper;
    /** 中药整方扩行。 */
    private final InpatientNurseStationTcmOrchestrator inpatientNurseStationTcmOrchestrator;
    /** 药品申请读侧（方级扩行）。 */
    private final MedicationRequestQueryService medicationRequestQueryService;

    /**
     * procedureId 去重保序；剔除空。
     *
     * @param procedureIds 原始列表
     * @return 去重后列表
     */
    public List<Long> normalizeDistinctProcedureIds(List<Long> procedureIds) {
        LinkedHashSet<Long> distinct = new LinkedHashSet<>();
        if (procedureIds != null) {
            for (Long procedureId : procedureIds) {
                if (procedureId != null) {
                    distinct.add(procedureId);
                }
            }
        }
        return new ArrayList<>(distinct);
    }

    /**
     * 判断 STOPPED/COMPLETED 行是否已被 CANCEL 对冲。
     *
     * @param requestId    请求主键
     * @param requestTable 请求表
     * @param procedureId  被对冲行主键
     * @return 已对冲时 true
     */
    public boolean isProcedureAlreadyOffset(Long requestId, String requestTable, Long procedureId) {
        List<ProcedureRecordQueryModel> siblings =
            procedureQueryService.getProcedureRecords(requestId, requestTable);
        for (ProcedureRecordQueryModel sibling : siblings) {
            if (sibling == null) {
                continue;
            }
            if (!EventStatus.isCancelExecutionStatusCode(sibling.getStatusEnum())) {
                continue;
            }
            if (procedureId.equals(sibling.getRefundId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 校验并加载可取消不执行的净 STOPPED 行。
     *
     * @param procedureId         待取消不执行的 procedureId
     * @param visibleEncounterIds 护士可见就诊集合
     * @return STOPPED 行
     */
    public ProcedureRecordQueryModel mustResolveCancellableSkippedProcedure(
        Long procedureId,
        Set<Long> visibleEncounterIds) {
        ProcedureDetailQueryModel detail = procedureQueryService.loadProcedureById(procedureId);
        // Gate：记录不存在 → 不可取消不执行
        if (detail == null || detail.getProcedure() == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_501,
                "该计划点不可取消不执行，请刷新后重试");
        }
        ProcedureRecordQueryModel row = detail.getProcedure();
        // Gate：仅净 STOPPED 可取消不执行（COMPLETED 走 IF-IP-CXL-01）
        if (!EventStatus.STOPPED.getCode().equals(row.getStatusEnum())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_501,
                "该计划点不可取消不执行，请刷新后重试");
        }
        // Gate：跨病区/非本批就诊不可操作
        if (row.getEncounterId() == null || !visibleEncounterIds.contains(row.getEncounterId())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_501,
                "该计划点不可取消不执行，请刷新后重试");
        }
        // Gate：仅药/诊请求表
        if (!this.isNurseStationExecuteProcedureRequestTable(row.getRequestTable())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_501,
                "该计划点不可取消不执行，请刷新后重试");
        }
        // Gate：已对冲过的 STOPPED 禁止再次取消不执行
        if (this.isProcedureAlreadyOffset(row.getRequestId(), row.getRequestTable(), procedureId)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_501,
                "该计划点不可取消不执行，请刷新后重试");
        }
        return row;
    }

    /**
     * 中药方勾选 procedureId 时按 prescription_no + occurrence 扩成全方同计划点净 STOPPED。
     *
     * @param seedProcedureIds    前端勾选 procedureId（已去重）
     * @param visibleEncounterIds 可见就诊
     * @return 扩行后的 procedureId（去重保序）
     */
    public List<Long> expandSkippedProcedureIdsByTcmPrescription(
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
            this.loadMedByEncounterForCancelSkipWrite(encounterIdsForMedLoad);
        Set<String> dedupe = new LinkedHashSet<>();
        for (Long seedProcedureId : seedProcedureIds) {
            if (seedProcedureId == null) {
                continue;
            }
            ProcedureRecordQueryModel seedRow = seedRowByProcedureId.get(seedProcedureId);
            if (seedRow == null) {
                continue;
            }
            // 诊疗计划点不参与方级扩行
            if (!TableNameConstants.MED_MEDICATION_REQUEST.equals(seedRow.getRequestTable())) {
                this.appendProcedureDedupe(expanded, dedupe, seedProcedureId);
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
            // 非中药或明细缺失时仅取消勾选行
            if (seedMed == null || !Boolean.TRUE.equals(seedMed.getTcmFlag())) {
                this.appendProcedureDedupe(expanded, dedupe, seedProcedureId);
                continue;
            }
            List<Long> requestIds = inpatientNurseStationTcmOrchestrator.expandMedRequestIdsByPrescriptionNo(
                encounterId, seedRequestId, encounterMeds);
            boolean expandedAny = false;
            for (Long requestId : requestIds) {
                Long resolvedProcedureId = this.resolveNetSkippedProcedureIdForCancelSkip(
                    requestId,
                    TableNameConstants.MED_MEDICATION_REQUEST,
                    occurrenceTime);
                if (resolvedProcedureId == null) {
                    continue;
                }
                this.appendProcedureDedupe(expanded, dedupe, resolvedProcedureId);
                expandedAny = true;
            }
            // 方内无同 occurrence 净 STOPPED 时回退种子 procedureId
            if (!expandedAny) {
                this.appendProcedureDedupe(expanded, dedupe, seedProcedureId);
            }
        }
        return expanded;
    }

    /**
     * 追加 CANCEL 对冲 Procedure（create → start → 挂主执行人 → cancel），refund 指向 STOPPED。
     *
     * @param skippedRow               被对冲 STOPPED 行
     * @param statusReasonText         取消原因
     * @param operatorId               操作人（兼 CANCEL 行主执行人）
     * @param offsetSkippedProcedureId 被对冲 STOPPED 行主键
     * @return 新 CANCEL procedureId
     */
    public Long appendProcedureCancelOffsetAgainstSkipped(
        ProcedureRecordQueryModel skippedRow,
        String statusReasonText,
        Long operatorId,
        Long offsetSkippedProcedureId) {
        LocalDateTime now = LocalDateTime.now();
        // Cmd：新建 CANCEL 对冲锚点（PREPARATION）；跳过 occurrence 占用 Gate（STOPPED 仍占槽）
        Long newProcedureId = procedureDomainService.createProcedureRecord(
            nurseStationOrderExecuteMapper.toCreateCancelOffsetProcedureRecordCommand(
                skippedRow, operatorId, now));
        // Cmd：进入执行中，方可挂执行人
        procedureDomainService.startProcedureExecution(
            nurseStationOrderExecuteMapper.toStartProcedureExecutionCommand(newProcedureId, operatorId));
        // Cmd：取消操作人须在 CANCEL 前挂入（DM-CLN-004 §6.1.3）
        procedureExecutionPerformerOrchestrator.registerPrimaryPerformer(
            newProcedureId, operatorId, operatorId, now);
        // Cmd：收口 CANCEL，refund_id 指向被对冲 STOPPED → 释放 occurrence 槽
        procedureDomainService.cancelProcedureRecord(
            nurseStationOrderExecuteMapper.toCancelProcedureRecordCommand(
                newProcedureId, statusReasonText, offsetSkippedProcedureId, operatorId));
        return newProcedureId;
    }

    /**
     * 判断 requestTable 是否属于护士站药/诊执行链路。
     *
     * @param requestTable 请求表名
     * @return 允许时 true
     */
    private boolean isNurseStationExecuteProcedureRequestTable(String requestTable) {
        if (TableNameConstants.MED_MEDICATION_REQUEST.equals(requestTable)) {
            return true;
        }
        if (TableNameConstants.WKF_SERVICE_REQUEST.equals(requestTable)) {
            return true;
        }
        return false;
    }

    /**
     * 加载取消不执行写路径涉及的就诊药品明细（整方扩行用）。
     *
     * @param encounterIds 就诊主键集合
     * @return 就诊 → 药品明细
     */
    private Map<Long, List<MedicationRequestListQueryModel>> loadMedByEncounterForCancelSkipWrite(
        Set<Long> encounterIds) {
        Map<Long, List<MedicationRequestListQueryModel>> map = new HashMap<>();
        if (encounterIds == null) {
            return map;
        }
        String doctorSource = GenerateSource.DOCTOR_PRESCRIPTION.getCode();
        for (Long encounterId : encounterIds) {
            if (encounterId == null) {
                continue;
            }
            map.put(
                encounterId,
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
     * 解析同 request + occurrence 下可取消不执行的净 STOPPED procedureId。
     *
     * @param requestId      药品/诊疗申请主键
     * @param requestTable   请求表名
     * @param occurrenceTime 计划点 occurrence
     * @return 可取消不执行 procedureId；无则 null
     */
    private Long resolveNetSkippedProcedureIdForCancelSkip(
        Long requestId,
        String requestTable,
        LocalDateTime occurrenceTime) {
        if (requestId == null || StringUtils.isEmpty(requestTable) || occurrenceTime == null) {
            return null;
        }
        List<ProcedureRecordQueryModel> rows = procedureQueryService.getProcedureRecords(requestId, requestTable);
        Long candidate = null;
        for (ProcedureRecordQueryModel row : rows) {
            if (row == null || row.getId() == null) {
                continue;
            }
            if (!EventStatus.STOPPED.getCode().equals(row.getStatusEnum())) {
                continue;
            }
            if (row.getOccurrenceTime() == null) {
                continue;
            }
            if (!occurrenceTime.withNano(0).equals(row.getOccurrenceTime().withNano(0))) {
                continue;
            }
            // 已对冲的 STOPPED 不算净态
            if (this.isProcedureAlreadyOffset(requestId, requestTable, row.getId())) {
                continue;
            }
            // 同 occurrence 多条时取 id 最大
            if (candidate == null || row.getId() > candidate) {
                candidate = row.getId();
            }
        }
        return candidate;
    }

    /**
     * 向扩行结果追加 procedureId（去重）。
     *
     * @param expanded     结果列表
     * @param dedupe       已加入集合
     * @param procedureId  待追加主键
     */
    private void appendProcedureDedupe(List<Long> expanded, Set<String> dedupe, Long procedureId) {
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
