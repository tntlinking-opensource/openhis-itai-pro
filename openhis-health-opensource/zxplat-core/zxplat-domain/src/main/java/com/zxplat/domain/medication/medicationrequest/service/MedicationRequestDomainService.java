/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.medication.medicationrequest.service;

import com.zxplat.domain.share.constants.AggregateTypeConstants;
import com.zxplat.domain.share.constants.BusinessSequenceConstants;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.MedicationCommonConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.medication.medicationrequest.command.*;
import com.zxplat.domain.medication.medicationrequest.entity.MedicationRequest;
import com.zxplat.domain.medication.medicationrequest.prescriptionsplit.OutpatientPrescriptionSplitPlanner;
import com.zxplat.domain.medication.medicationrequest.repository.MedicationRequestRepository;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.DoctorStationAdviceConstants;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.enums.TherapyType;
import com.zxplat.domain.share.events.medication.medicationrequest.*;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.domain.event.IDomainEventPublisher;
import com.zxplat.framework.core.infrastructure.sequence.BusinessSequenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 药品申请（{@code med_medication_request}）聚合写侧领域服务。
 *
 * <p>职责：西药/中成药/中药医嘱草稿维护、签发/签退、执行回写与护士划价来源建单。</p>
 * <p>不变量：状态迁移门禁、处方拆分与数量语义；持久化先于 {@code MedicationRequest} 领域事件（B.14）。</p>
 * <p>仅注入本聚合 {@link MedicationRequestRepository}；库存/发放/收费编排由应用层完成。</p>
 * <p>跨聚合读：经 {@link EncounterQueryService} 校验就诊诊断绑定（B.6.4）。</p>
 */
@Service
@RequiredArgsConstructor
public class MedicationRequestDomainService {

    private final MedicationRequestRepository medicationRequestRepository;
    private final IDomainEventPublisher domainEventPublisher;
    /** 药品申请 busNo：业务流水按日递增，前缀 {@link AggregateTypeConstants#MEDICATION_REQUEST}。 */
    private final BusinessSequenceService businessSequenceService;
    /** 加载候选：经 Encounter QS 断言绑定 ids 属本就诊且同族/主诊首位（B.6.4）。 */
    private final EncounterQueryService encounterQueryService;

    /**
     * 创建西药/中成药医嘱草稿。
     *
     * @param command 草稿创建命令
     * @return 新建申请标识
     */
    public Long createMedicationOrderDraft(CreateMedicationOrderDraftCommand command) {
        MedicationRequest request = new MedicationRequest();
        // Pre：业务号在聚合创建时生成，避免外部传入污染唯一性口径。
        request.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.MEDICATION_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        request.setEncounterId(command.getEncounterId());
        request.setPatientId(command.getPatientId());
        request.setMedicationId(command.getMedicationId());
        // Pre：医生站开立路径写入生成来源，支撑列表按来源过滤（BR-ORD-010）；未传时回落医生开立。
        String generateSourceCode = command.getGenerateSourceEnum();
        if (generateSourceCode == null) {
            generateSourceCode = GenerateSource.DOCTOR_PRESCRIPTION.getCode();
        }
        request.setGenerateSourceEnum(generateSourceCode);
        if (command.getOrgId() != null) {
            request.setOrgId(command.getOrgId());
        }
        // Pre：开嘱人以后端当前操作人为兜底，避免调用方漏传 recorderId 导致列表无开嘱人。
        if (command.getRecorderId() != null) {
            request.setRecorderId(command.getRecorderId());
        } else {
            request.setRecorderId(command.getOperatorId());
        }
        // Pre：申请方医师（requesterId/requester_id）与 recorder 同源开立口径，供医嘱列表「开立人」统一展示。
        if (command.getRecorderId() != null) {
            request.setRequesterId(command.getRecorderId());
        } else {
            request.setRequesterId(command.getOperatorId());
        }
        request.setTherapyEnum(command.getTherapyEnum());
        request.setQuantity(command.getQuantity());
        request.setUnitCode(command.getUnitCode());
        request.setMethodCode(command.getMethodCode());
        request.setRateCode(command.getRateCode());
        // Pre：输液滴速（术语 speed_code）；非输液药可空，与列表 speedCode/speedName 回显对齐。
        request.setSpeedCode(command.getSpeedCode());
        request.setFirstDose(command.getFirstDose());
        request.setFirstDoseUnitCode(command.getFirstDoseUnitCode());
        // Pre：分次用量序列（计量+拆零）；空=读侧走单值 dose/quantity；有值=读侧按槽取段（BR-MRQ-035）
        request.setDoseSchedule(command.getDoseSchedule());
        request.setQuantitySchedule(command.getQuantitySchedule());
        // Pre：dose/quantity 照常落库（字段必填语义不变）；有 schedule 时展示与算量按序列取段
        if (command.getDose() != null) {
            request.setDose(command.getDose());
        }
        if (command.getDoseUnitCode() != null) {
            request.setDoseUnitCode(command.getDoseUnitCode());
        }
        if (command.getSortNumber() != null) {
            request.setSortNumber(command.getSortNumber());
        }
        // Pre：医生站暂存扩展（单次用量/天数/皮试/诊断绑定/成组号），与列表 IF-DOR-10 回显字段对齐。
        if (command.getGroupId() != null) {
            request.setGroupId(command.getGroupId());
            // Pre：成组药嘱 package_id 与 group_id 同源，供绑定耗材 package_id 对齐（AS BR-ORD-031）。
            request.setPackageId(command.getGroupId());
        }
        if (command.getDispensePerDuration() != null) {
            request.setDispensePerDuration(command.getDispensePerDuration());
        }
        if (command.getSkinTestFlag() != null) {
            request.setSkinTestFlag(command.getSkinTestFlag());
        }
        if (command.getEncounterDiagnosisIds() != null) {
            // 前置校验：非空绑定时须属本就诊、同族、主诊首位（DD §4.2）
            encounterQueryService.assertBindableEncounterDiagnosisIds(
                command.getEncounterId(), command.getEncounterDiagnosisIds());
            request.setEncounterDiagnosisIds(command.getEncounterDiagnosisIds());
        }
        // Pre：费用性质覆盖，与诊疗服务申请 contract_id 口径一致。
        if (command.getContractId() != null) {
            request.setContractId(command.getContractId());
        }
        // Pre：医嘱备注（护士站随医嘱展示；可空）。
        if (command.getRemark() != null) {
            request.setRemark(command.getRemark());
        }
        // Pre：手麻等场景可在草稿阶段写入申请单号，与同单 SR 共用 AR 供详情回显；未传保持空。
        if (command.getPrescriptionNo() != null && !command.getPrescriptionNo().isBlank()) {
            request.setPrescriptionNo(command.getPrescriptionNo().trim());
        }
        // Pre：住院长嘱改量 based_on 链（药嘱→药嘱）；无 basedOn 时保持空，手停重开不续算。
        if (command.getBasedOnTable() != null && command.getBasedOnId() != null) {
            request.setBasedOnTable(command.getBasedOnTable());
            request.setBasedOnId(command.getBasedOnId());
        }
        request.validateDosageSemantics();
        // Pre：开立时间仅首次暂存写入 req_opened_time；签发时刻由 sign 写 req_authored_time，二者不得混用。
        request.setReqOpenedTime(LocalDateTime.now());
        request.initDraft();
        MedicationRequest saved = medicationRequestRepository.save(request);
        domainEventPublisher.publish(new MedicationOrderDraftCreatedEvent(saved.getId(), saved.getEncounterId(), saved.getPatientId(), command.getOperatorId()));
        return saved.getId();
    }

    /**
     * 修改药品医嘱草稿。
     *
     * <p>通过对比命令入参与现有实体字段，动态计算本次实际变更的字段集合后写入事件载荷，
     * 禁止以静态字符串替代（§D3.6.2 事件变更摘要禁止硬编码）。</p>
     *
     * @param command 草稿修改命令；多数字段 null 表示不变更；
     *                {@code syncFirstDose=true} 时首日量允许以 null 清空；
     *                {@code syncDoseQuantitySchedule=true} 时分次序列允许以 null 清空
     */
    public void changeMedicationOrderDraft(ChangeMedicationOrderDraftCommand command) {
        MedicationRequest request = this.mustGet(command.getId());
        request.ensureDraftEditable();
        // Pre：对比入参与现有值，动态收集实际发生变更的字段名称。
        List<String> changedFields = new ArrayList<>();
        if (command.getTherapyEnum() != null && !command.getTherapyEnum().equals(request.getTherapyEnum())) {
            request.setTherapyEnum(command.getTherapyEnum());
            changedFields.add(FieldNameConstants.THERAPY_ENUM);
        }
        if (command.getQuantity() != null && !command.getQuantity().equals(request.getQuantity())) {
            request.setQuantity(command.getQuantity());
            changedFields.add(FieldNameConstants.QUANTITY);
        }
        if (command.getUnitCode() != null && !command.getUnitCode().equals(request.getUnitCode())) {
            request.setUnitCode(command.getUnitCode());
            changedFields.add(FieldNameConstants.UNIT_CODE);
        }
        if (command.getMethodCode() != null && !command.getMethodCode().equals(request.getMethodCode())) {
            request.setMethodCode(command.getMethodCode());
            changedFields.add(FieldNameConstants.METHOD_CODE);
        }
        if (command.getRateCode() != null && !command.getRateCode().equals(request.getRateCode())) {
            request.setRateCode(command.getRateCode());
            changedFields.add(FieldNameConstants.RATE_CODE);
        }
        // Pre：滴速非空才覆盖（含空串清空），与备注变更口径一致，便于非输液改用法时清掉旧滴速。
        if (command.getSpeedCode() != null && !Objects.equals(command.getSpeedCode(), request.getSpeedCode())) {
            request.setSpeedCode(command.getSpeedCode());
            changedFields.add(FieldNameConstants.SPEED_CODE);
        }
        // Pre：首日量须可清空；仅 syncFirstDose 时覆盖（含 null），避免局部更新误清
        if (Boolean.TRUE.equals(command.getSyncFirstDose())) {
            // 数量变化（含清成 null）才记变更字段
            if (!Objects.equals(command.getFirstDose(), request.getFirstDose())) {
                request.setFirstDose(command.getFirstDose());
                changedFields.add(FieldNameConstants.FIRST_DOSE);
            }
            // 单位与数量成对同步（清空时一并 null）
            if (!Objects.equals(command.getFirstDoseUnitCode(), request.getFirstDoseUnitCode())) {
                request.setFirstDoseUnitCode(command.getFirstDoseUnitCode());
                changedFields.add(FieldNameConstants.FIRST_DOSE_UNIT_CODE);
            }
        }
        // Pre：分次序列须可清空；仅 syncDoseQuantitySchedule 时覆盖（含 null），避免局部更新误清
        if (Boolean.TRUE.equals(command.getSyncDoseQuantitySchedule())) {
            if (!Objects.equals(command.getDoseSchedule(), request.getDoseSchedule())) {
                request.setDoseSchedule(command.getDoseSchedule());
                changedFields.add(FieldNameConstants.DOSE_SCHEDULE);
            }
            if (!Objects.equals(command.getQuantitySchedule(), request.getQuantitySchedule())) {
                request.setQuantitySchedule(command.getQuantitySchedule());
                changedFields.add(FieldNameConstants.QUANTITY_SCHEDULE);
            }
        }
        if (command.getSortNumber() != null && !Objects.equals(command.getSortNumber(), request.getSortNumber())) {
            request.setSortNumber(command.getSortNumber());
            changedFields.add(FieldNameConstants.SORT_NUMBER);
        }
        if (command.getGroupId() != null && !Objects.equals(command.getGroupId(), request.getGroupId())) {
            request.setGroupId(command.getGroupId());
            // 成组号变更时同步 package_id，保持绑定耗材组套对齐口径。
            request.setPackageId(command.getGroupId());
            changedFields.add(FieldNameConstants.GROUP_ID);
        }
        if (command.getDose() != null) {
            if (request.getDose() == null || command.getDose().compareTo(request.getDose()) != 0) {
                request.setDose(command.getDose());
                changedFields.add(FieldNameConstants.DOSE);
            }
        }
        if (command.getDoseUnitCode() != null && !command.getDoseUnitCode().equals(request.getDoseUnitCode())) {
            request.setDoseUnitCode(command.getDoseUnitCode());
            changedFields.add(FieldNameConstants.DOSE_UNIT_CODE);
        }
        if (command.getDispensePerDuration() != null && !command.getDispensePerDuration().equals(request.getDispensePerDuration())) {
            request.setDispensePerDuration(command.getDispensePerDuration());
            changedFields.add(FieldNameConstants.DISPENSE_PER_DURATION);
        }
        if (command.getSkinTestFlag() != null && !command.getSkinTestFlag().equals(request.getSkinTestFlag())) {
            request.setSkinTestFlag(command.getSkinTestFlag());
            changedFields.add(FieldNameConstants.SKIN_TEST_FLAG);
        }
        if (command.getEncounterDiagnosisIds() != null
            && !Objects.equals(command.getEncounterDiagnosisIds(), request.getEncounterDiagnosisIds())) {
            // 前置校验：改绑诊断时同样执行同族/主诊/归属门禁
            encounterQueryService.assertBindableEncounterDiagnosisIds(
                request.getEncounterId(), command.getEncounterDiagnosisIds());
            request.setEncounterDiagnosisIds(command.getEncounterDiagnosisIds());
            changedFields.add(FieldNameConstants.ENCOUNTER_DIAGNOSIS_IDS);
        }
        if (command.getContractId() != null
            && !Objects.equals(command.getContractId(), request.getContractId())) {
            request.setContractId(command.getContractId());
            changedFields.add(FieldNameConstants.CONTRACT_ID);
        }
        // Pre：备注非空才覆盖（含空串清空），与中药草稿 remark 变更口径一致。
        if (command.getRemark() != null && !Objects.equals(command.getRemark(), request.getRemark())) {
            request.setRemark(command.getRemark());
            changedFields.add(FieldNameConstants.REMARK);
        }
        request.validateDosageSemantics();
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new MedicationOrderDraftEditedEvent(
            request.getId(), String.join(",", changedFields), command.getOperatorId()));
    }

    /**
     * 移除药品医嘱草稿。
     *
     * @param command 草稿移除命令
     */
    public void removeMedicationOrderDraft(RemoveMedicationOrderDraftCommand command) {
        MedicationRequest request = this.mustGet(command.getId());
        request.ensureDraftEditable();
        request.markDeleted(command.getOperatorId());
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new MedicationOrderDraftRemovedEvent(request.getId(), request.getEncounterId(), command.getOperatorId()));
    }

    /**
     * 门诊退费申请撤销：软删未完结负向退药申请（须含 {@code refund_medicine_id}）。
     *
     * <p>药房已完成物理退药（发放 {@code REFUNDED}）的门禁由应用层先行拦截；本方法在通过门禁后
     * 允许软删仍开放的负向单（含 {@code CANCELLED}/{@code COMPLETED} 等应用层判定可撤的状态）。</p>
     *
     * @param command 负向申请主键集合与操作人
     */
    public void voidOpenRefundMedicationOrder(VoidOpenRefundMedicationOrderCommand command) {
        // 前置校验：命令与主键集合不可空。
        if (command == null || command.getRefundRequestIds() == null || command.getRefundRequestIds().isEmpty()) {
            return;
        }
        List<MedicationRequest> toSave = new ArrayList<>();
        // 加载/组装：按主键装载负向退药申请并断言退药链字段。
        for (Long refundRequestId : command.getRefundRequestIds()) {
            MedicationRequest request = this.mustGet(refundRequestId);
            // Gate：必须是负向退药单。
            request.ensureOpenRefundMedicationOrderForVoid();
            // 业务：已软删行跳过，避免重复写审计。
            if (Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            // Cmd：软删负向退药申请。
            request.markDeleted(command.getOperatorId());
            toSave.add(request);
        }
        // 持久化：先落库；无独立撤销事件（读侧依赖软删过滤）。
        if (!toSave.isEmpty()) {
            medicationRequestRepository.saveAll(toSave);
        }
    }

    /**
     * 门诊退费申请撤销：软删申请时重开产生的草稿（{@code based_on} 指向原正向单且仍为 DRAFT）。
     *
     * @param command 原正向药品申请主键集合与操作人
     */
    public void voidReopenedDraftsAfterOutpatientRefundRevoke(VoidReopenedMedReqDraftCommand command) {
        // 前置校验：命令空批直接返回。
        if (command == null || command.getOriginRequestIds() == null || command.getOriginRequestIds().isEmpty()) {
            return;
        }
        LinkedHashSet<Long> originIds = new LinkedHashSet<>();
        for (Long originId : command.getOriginRequestIds()) {
            if (originId != null) {
                originIds.add(originId);
            }
        }
        if (originIds.isEmpty()) {
            return;
        }
        List<MedicationRequest> children = medicationRequestRepository.findByBasedOnTableAndBasedOnIdIn(
            TableNameConstants.MED_MEDICATION_REQUEST, originIds);
        List<MedicationRequest> toSave = new ArrayList<>();
        // 加载/组装：仅软删仍开放的重开草稿。
        for (MedicationRequest child : children) {
            if (Boolean.TRUE.equals(child.getIsDeleted())) {
                continue;
            }
            // Gate：仅草稿；已签发重开单不在本撤销路径自动删除。
            if (!RequestStatus.DRAFT.getCode().equals(child.getStatusEnum())) {
                continue;
            }
            // Cmd：软删重开草稿。
            child.markDeleted(command.getOperatorId());
            toSave.add(child);
        }
        // 持久化：先落库；读侧依赖软删过滤。
        if (!toSave.isEmpty()) {
            medicationRequestRepository.saveAll(toSave);
        }
    }

    /**
     * 作废半退保留链误克隆药嘱（申请侧脏数据清理；须 {@code based_on} 指向正向药嘱，不限 DRAFT）。
     *
     * @param cloneRequestIds 克隆药嘱主键集合
     * @param operatorId      操作人
     */
    public void voidPreservedChargeRegenerationCloneRequests(Collection<Long> cloneRequestIds, Long operatorId) {
        // Gate：空批或无操作人则跳过。
        if (cloneRequestIds == null || cloneRequestIds.isEmpty() || operatorId == null) {
            return;
        }
        List<MedicationRequest> toSave = new ArrayList<>();
        for (Long cloneId : cloneRequestIds) {
            if (cloneId == null) {
                continue;
            }
            MedicationRequest request = medicationRequestRepository.findById(cloneId).orElse(null);
            if (request == null || Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            // Gate：仅半退保留克隆（based_on 指向正向药嘱表）。
            if (request.getBasedOnId() == null) {
                continue;
            }
            if (!TableNameConstants.MED_MEDICATION_REQUEST.equals(request.getBasedOnTable())) {
                continue;
            }
            request.markDeleted(operatorId);
            toSave.add(request);
        }
        if (!toSave.isEmpty()) {
            medicationRequestRepository.saveAll(toSave);
        }
    }

    /**
     * 签发医嘱并生成处方号。
     *
     * @param command 签发命令
     * @return 处方号
     */
    public String signMedicationOrder(SignMedicationOrderCommand command) {
        MedicationRequest request = this.mustGet(command.getId());
        request.ensureSignable();
        // Pre：签发时间写 req_authored_time（不覆盖 req_opened_time），与诊疗/耗材签发口径一致。
        request.setReqAuthoredTime(LocalDateTime.now());
        request.draftToActive(command.getPrescriptionNo());
        medicationRequestRepository.save(request);
        // Pub：载荷携带 save 后 status_enum，供 OrderInfo 投影 ACTIVE 供护士站待校对列表查询。
        domainEventPublisher.publish(new MedicationOrderSignedEvent(
            request.getId(),
            request.getPrescriptionNo(),
            request.getStatusEnum(),
            command.getOperatorId()));
        return request.getPrescriptionNo();
    }

    /**
     * 签退医嘱并回退草稿。
     *
     * @param command 签退命令
     */
    public void signOffMedicationOrder(SignOffMedicationOrderCommand command) {
        MedicationRequest request = this.mustGet(command.getId());
        request.ensureSignOffAllowed();
        request.activeToDraft();
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new MedicationOrderSignOffEvent(request.getId(), command.getOperatorId()));
    }

    /**
     * 停止长期医嘱：写 {@code stop_time} 与停嘱人 {@code stopper_id}（操作人）。
     *
     * @param command 停嘱命令（id、stopTime、operatorId）
     */
    public void stopLongTermMedicationOrder(StopLongTermMedicationOrderCommand command) {
        // 加载：按主键取药品申请聚合根。
        MedicationRequest request = this.mustGet(command.getId());
        // 前置校验：仅长期可停嘱。
        request.ensureLongTermForStop();
        // 停嘱时间未传则取当前时刻。
        LocalDateTime stopTime = command.getStopTime();
        if (stopTime == null) {
            stopTime = LocalDateTime.now();
        }
        // 状态迁移：STOPPED + stop_time + stopper_id（开立人不变）。
        request.toStopped(stopTime, command.getOperatorId());
        // 持久化：先落库再发事件。
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new LongTermMedicationOrderStoppedEvent(
            request.getId(), request.getStopTime(), command.getOperatorId(), request.getStatusEnum()));
    }

    /**
     * 取消长期医嘱停嘱：恢复为已校对或已发送，并清空停嘱时间与停嘱人（IF-IP-DOR-25 / BR-MRQ-006a）。
     *
     * @param command 取消停嘱命令，须含 id 与 operatorId
     * @throws BusinessException 命令为空、非长期或非 STOPPED 时
     */
    public void cancelStopLongTermMedicationOrder(CancelStopLongTermMedicationOrderCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                "取消停嘱时 id 不能为空");
        }
        // 加载：按主键取药品申请聚合根。
        MedicationRequest request = this.mustGet(command.getId());
        // 前置校验：须为长期且当前 STOPPED。
        request.ensureLongTermStoppedForCancelStop();
        // 状态迁移：performer_check_id 非空→VERIFIED，否则→ACTIVE，并清空 stop_time/stopper_id。
        request.fromStopped();
        // 持久化：先落库再发事件，避免投影读到旧态。
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new LongTermMedicationOrderStopCancelledEvent(
            request.getId(), command.getOperatorId(), request.getStatusEnum()));
    }

    /**
     * 改药品申请开立或停嘱时间；禁止改签发；不改开立人/停嘱人（IF-IP-DOR-26 / BR-MRQ-006b）。
     *
     * @param command 改时命令（id、timeKind、newTime）
     * @throws BusinessException 种类非法、非已停嘱改停嘱、新时间为空时
     */
    public void changeMedicationRequestBusinessTime(ChangeMedicationRequestBusinessTimeCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                "改业务时间时 id 不能为空");
        }
        // 加载：按主键取药品申请聚合根。
        MedicationRequest request = this.mustGet(command.getId());
        // 状态迁移：仅写开立或停嘱列（实体内校验种类与门禁）。
        request.changeBusinessTime(command.getTimeKind(), command.getNewTime());
        // 持久化：列更新无独立领域事件时仍先落库供读侧刷新。
        medicationRequestRepository.save(request);
    }

    /**
     * 停嘱校对：仅写 {@code stop_performer_check_id}/{@code stop_check_time}，状态仍为 STOPPED。
     *
     * @param command 停嘱校对命令
     */
    public void verifyStopMedicationOrder(VerifyStopMedicationOrderCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                "停嘱校对时 id 不能为空");
        }
        if (command.getStopPerformerCheckId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                "停嘱校对时 stopPerformerCheckId 不能为空");
        }
        // 加载：按主键取药品申请聚合根。
        MedicationRequest request = this.mustGet(command.getId());
        LocalDateTime stopCheckTime = command.getStopCheckTime();
        // 校对时刻未传则取当前系统时间。
        if (stopCheckTime == null) {
            stopCheckTime = LocalDateTime.now();
        }
        // 状态迁移：仅写停嘱校对痕迹，不改 STOPPED。
        request.markStopChecked(command.getStopPerformerCheckId(), stopCheckTime);
        // 持久化：痕迹落库供待校列表与取消停嘱门禁读取。
        medicationRequestRepository.save(request);
    }

    /**
     * 取消停嘱校对：清空停嘱校对痕迹，状态仍为 STOPPED（逆流程解锁医生取消停嘱）。
     *
     * @param command 取消停嘱校对命令
     */
    public void cancelVerifyStopMedicationOrder(CancelVerifyStopMedicationOrderCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                "取消停嘱校对时 id 不能为空");
        }
        // 加载：按主键取药品申请聚合根。
        MedicationRequest request = this.mustGet(command.getId());
        // 状态迁移：清空停嘱校对人/时间，不改 STOPPED。
        request.clearStopChecked();
        // 持久化：清空后医生取消停嘱门禁可通过。
        medicationRequestRepository.save(request);
    }

    /**
     * 校对医嘱并推进到已校对状态。
     *
     * @param command 校对命令
     */
    public void verifyMedicationOrder(VerifyMedicationOrderCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                "校对药品医嘱时 id 不能为空");
        }
        if (command.getPerformerCheckId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                "校对药品医嘱时 performerCheckId 不能为空");
        }
        MedicationRequest request = this.mustGet(command.getId());
        request.ensureVerifiable();
        LocalDateTime checkTime = command.getCheckTime();
        if (checkTime == null) {
            // 校对事件时刻未传则取当前系统时间。
            checkTime = LocalDateTime.now();
        }
        request.activeToCompleted(command.getPerformerCheckId(), checkTime);
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new MedicationOrderVerifiedEvent(
            request.getId(), request.getPerformerCheckId(), request.getCheckTime(), command.getOperatorId(),
            request.getStatusEnum()));
    }

    /**
     * 门诊收费完成：已发送医嘱推进为已完成（COMPLETED），不进住院核对 VERIFIED 语义。
     *
     * @param medicationRequestId 药品申请主键
     * @param operatorId          收费操作人；可空则不写入事件载荷
     */
    public void completeMedicationRequestAfterOutpatientCharge(Long medicationRequestId, Long operatorId) {
        MedicationRequest request = this.mustGet(medicationRequestId);
        if (RequestStatus.COMPLETED.getCode().equals(request.getStatusEnum())) {
            return;
        }
        request.ensureCompletableAfterOutpatientCharge();
        request.activeToCompletedAfterOutpatientCharge();
        medicationRequestRepository.save(request);
        LocalDateTime completedTime = LocalDateTime.now();
        MedicationOrderCompletedAfterOutpatientChargeEvent event =
            new MedicationOrderCompletedAfterOutpatientChargeEvent(request.getId(), operatorId, completedTime);
        domainEventPublisher.publish(event);
    }

    /**
     * 退回医嘱到草稿态。
     *
     * @param command 退回命令
     */
    public void rejectMedicationOrder(RejectMedicationOrderCommand command) {
        MedicationRequest request = this.mustGet(command.getId());
        request.ensureRejectable();
        if (command.getPerformerCheckId() != null) {
            request.setPerformerCheckId(command.getPerformerCheckId());
        }
        if (command.getCheckTime() != null) {
            request.setCheckTime(command.getCheckTime());
        } else {
            request.setCheckTime(LocalDateTime.now());
        }
        request.activeToDraft();
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new MedicationOrderRejectedEvent(
            request.getId(), command.getReason(), command.getOperatorId(), request.getStatusEnum()));
    }

    /**
     * 批量调整医嘱分组。
     *
     * @param command 分组调整命令
     */
    public void adjustMedicationOrderGroup(AdjustMedicationOrderGroupCommand command) {
        List<MedicationRequest> requests = medicationRequestRepository.findByIdIn(command.getIds());
        if (requests.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_NOT_FOUND, "待调整医嘱不存在");
        }
        for (MedicationRequest request : requests) {
            // 成组：group_id 与 package_id 同步；拆组（groupId 空）时一并清空 package_id，避免绑定耗材误对齐旧组套。
            request.setGroupId(command.getGroupId());
            request.setPackageId(command.getGroupId());
        }
        medicationRequestRepository.saveAll(requests);
        domainEventPublisher.publish(new MedicationOrderGroupAdjustedEvent(requests.get(0).getId(), command.getIds(), command.getGroupId(), command.getOperatorId()));
    }

    /**
     * 取消医嘱。
     *
     * @param command 取消命令
     */
    public void cancelMedicationOrder(CancelMedicationOrderCommand command) {
        MedicationRequest request = this.mustGet(command.getId());
        request.ensureCancellable();
        request.toCancelled();
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new MedicationOrderCancelledEvent(request.getId(), command.getCancelReason(), command.getOperatorId()));
    }

    /**
     * 废弃未签发药品草稿：仅 {@code DRAFT} 且从未签发；已签发则静默跳过（防调价并发误伤）。
     *
     * @param command 取消命令
     * @return 实际废弃时 true；已非未签发草稿时 false
     */
    public boolean cancelUnsignedMedicationOrderDraft(CancelMedicationOrderCommand command) {
        MedicationRequest request = this.mustGet(command.getId());
        // Gate：已签发或非草稿 → 跳过，绝不调用可取消 ACTIVE 的通用 cancel
        if (!RequestStatus.DRAFT.getCode().equals(request.getStatusEnum())
            || request.getReqAuthoredTime() != null) {
            return false;
        }
        // 状态迁移：未签发 DRAFT → CANCELLED（不软删）
        request.ensureUnsignedDraftCancellable();
        request.toCancelled();
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new MedicationOrderCancelledEvent(
            request.getId(), command.getCancelReason(), command.getOperatorId()));
        return true;
    }

    /**
     * 创建负向退药请求单。
     * <p>
     * <b>BR-MRQ-013 幂等</b>：同一原正向单已有未完结负向单时返回已有主键，不抛「已申请退药」。
     * 门诊同一药嘱可对应多条收费行（{@code BR-CHG-001} FIFO 分段），本批多行共锚同一原单时须复用负向单而非误拦。
     * </p>
     *
     * @param command 退药请求创建命令
     * @return 新建或已存在的未完结负向单标识
     */
    public Long createRefundMedicationOrder(CreateRefundMedicationOrderCommand command) {
        MedicationRequest origin = this.mustGet(command.getOriginRequestId());
        // Pre：原单本身已是负向退药单时拒绝（不可对退药单再退，对齐历史 / EX-DRA-301）。
        if (origin.getRefundMedicineId() != null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_RULE_CONFLICT, "已申请退药，请勿重复申请");
        }
        // Pre：已有未完结负向单则幂等返回（BR-MRQ-013）；避免本批多收费行共锚同一药嘱时第二条误抛。
        Long existingOpenId = this.findOpenRefundMedicationOrderId(origin.getId());
        if (existingOpenId != null) {
            return existingOpenId;
        }
        MedicationRequest refund = new MedicationRequest();
        refund.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.MEDICATION_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        refund.setRefundMedicineId(origin.getId());
        this.copyRefundMedicationOrderFieldsFromOrigin(refund, origin);
        refund.markAsRefundFromPrescription(origin.getPrescriptionNo());
        // Pre：数量半退用拟退量取反；空则按源全量取反（整行退）。
        BigDecimal negativeQty = this.resolveRefundMedicationNegativeQuantity(origin, command.getRefundQuantity());
        refund.setQuantity(negativeQty);
        refund.initAsRefundNegativeOrder();
        MedicationRequest saved = medicationRequestRepository.save(refund);
        domainEventPublisher.publish(new MedicationOrderRefundRequestedEvent(saved.getId(), origin.getId(), command.getOperatorId()));
        return saved.getId();
    }

    /**
     * 解析负向退药 quantity：数量半退按拟退正数取反；未传则按源 quantity 全量取反。
     *
     * @param origin         原正向药嘱
     * @param refundQuantity 拟退正数；空=全量
     * @return 写入负向单的负数数量；源量为空且未传拟退量时返回 null
     */
    private BigDecimal resolveRefundMedicationNegativeQuantity(MedicationRequest origin, BigDecimal refundQuantity) {
        BigDecimal sourceQty = origin.getQuantity();
        // 数量半退：显式拟退量须为正且不超过源量。
        if (refundQuantity != null) {
            if (refundQuantity.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "拟退数量必须大于 0");
            }
            if (sourceQty != null && refundQuantity.compareTo(sourceQty) > 0) {
                throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_RULE_CONFLICT, "拟退数量不得超过源药嘱数量");
            }
            return refundQuantity.negate();
        }
        // 整行退：源量取反；源量为空则保持空。
        if (sourceQty == null) {
            return null;
        }
        return sourceQty.negate();
    }

    /**
     * 负向退药药嘱拷贝原正向药嘱临床/展示字段（新 busNo、refundMedicineId、处方号 T 前缀由调用方处理）。
     *
     * @param refund 待落库负向药嘱
     * @param origin 原正向药嘱
     */
    private void copyRefundMedicationOrderFieldsFromOrigin(MedicationRequest refund, MedicationRequest origin) {
        refund.setEncounterId(origin.getEncounterId());
        refund.setPatientId(origin.getPatientId());
        refund.setMedicationId(origin.getMedicationId());
        refund.setTherapyEnum(origin.getTherapyEnum());
        refund.setQuantity(origin.getQuantity());
        refund.setUnitCode(origin.getUnitCode());
        refund.setMethodCode(origin.getMethodCode());
        refund.setRateCode(origin.getRateCode());
        refund.setRequesterId(origin.getRequesterId());
        refund.setGroupId(origin.getGroupId());
        refund.setPackageId(origin.getPackageId());
        refund.setIntentEnum(origin.getIntentEnum());
        refund.setCategoryEnum(origin.getCategoryEnum());
        refund.setPriorityEnum(origin.getPriorityEnum());
        refund.setPerformFlag(origin.getPerformFlag());
        refund.setLocationId(origin.getLocationId());
        refund.setOrgId(origin.getOrgId());
        refund.setPerformLocation(origin.getPerformLocation());
        refund.setPerformOrg(origin.getPerformOrg());
        refund.setPerformerEnum(origin.getPerformerEnum());
        refund.setPerformerId(origin.getPerformerId());
        refund.setRecorderId(origin.getRecorderId());
        refund.setReportFlag(origin.getReportFlag());
        refund.setSupportInfo(origin.getSupportInfo());
        refund.setReasonJson(origin.getReasonJson());
        refund.setEffectiveDoseStart(origin.getEffectiveDoseStart());
        refund.setExecuteNum(origin.getExecuteNum());
        refund.setDose(origin.getDose());
        refund.setDoseUnitCode(origin.getDoseUnitCode());
        refund.setMaxDose(origin.getMaxDose());
        refund.setFirstDose(origin.getFirstDose());
        refund.setFirstDoseUnitCode(origin.getFirstDoseUnitCode());
        refund.setDoseSchedule(origin.getDoseSchedule());
        refund.setQuantitySchedule(origin.getQuantitySchedule());
        refund.setFirstDuration(origin.getFirstDuration());
        refund.setDispenseInterval(origin.getDispenseInterval());
        refund.setDispensePerQuantity(origin.getDispensePerQuantity());
        refund.setDispensePerDuration(origin.getDispensePerDuration());
        refund.setLotNumber(origin.getLotNumber());
        refund.setTraceNo(origin.getTraceNo());
        refund.setSkinTestFlag(origin.getSkinTestFlag());
        refund.setInfusionFlag(origin.getInfusionFlag());
        refund.setSpeedCode(origin.getSpeedCode());
        refund.setContractId(origin.getContractId());
        refund.setEncounterDiagnosisIds(origin.getEncounterDiagnosisIds());
        refund.setPerformerCheckId(origin.getPerformerCheckId());
        refund.setCheckTime(origin.getCheckTime());
        refund.setRxTypeCode(origin.getRxTypeCode());
        refund.setYbClassEnum(origin.getYbClassEnum());
        refund.setDosageInstruction(origin.getDosageInstruction());
        refund.setBasedOnTable(origin.getBasedOnTable());
        refund.setBasedOnId(origin.getBasedOnId());
        refund.setTcmFlag(origin.getTcmFlag());
        refund.setContentJson(origin.getContentJson());
        refund.setChineseHerbsDoseQuantity(origin.getChineseHerbsDoseQuantity());
        refund.setSufferingFlag(origin.getSufferingFlag());
        refund.setSortNumber(origin.getSortNumber());
        refund.setGenerateSourceEnum(origin.getGenerateSourceEnum());
        refund.setRemark(origin.getRemark());
    }

    /**
     * 查找原药品申请上未完结的负向退药单主键（BR-MRQ-013 幂等读）。
     * <p>
     * 「未完结」= 未软删且状态非 {@link RequestStatus#COMPLETED}（负向单入口为 {@code CANCELLED}，
     * 药房退药闭环后才 {@code COMPLETED}）。本方法<b>不</b>按患者/就诊扫全表，仅按
     * {@code refund_medicine_id = originRequestId} 定位，故他支付单、他药嘱的既有退药申请不会误拦本原单。
     * </p>
     *
     * @param originRequestId 原正向药品申请主键
     * @return 已有未完结负向单主键；无则 {@code null}
     */
    private Long findOpenRefundMedicationOrderId(Long originRequestId) {
        List<MedicationRequest> existing = this.medicationRequestRepository.findByRefundMedicineIdIn(
            Collections.singletonList(originRequestId));
        for (MedicationRequest row : existing) {
            if (Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            // 已药房闭环的负向单不算「开放中」，允许业务上再开（若收费侧仍可见 SETTLED）。
            if (!RequestStatus.COMPLETED.getCode().equals(row.getStatusEnum())) {
                return row.getId();
            }
        }
        return null;
    }

    /**
     * 门诊药房退药闭环：将负向药品申请推进为已完成。
     *
     * @param requestId  负向药品申请主键
     * @param operatorId 操作人
     */
    public void completeMedicationRequestAfterRefund(Long requestId, Long operatorId) {
        MedicationRequest request = this.mustGet(requestId);
        request.ensureCompletableAfterPharmacyRefund();
        request.toCompletedAfterPharmacyRefund();
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(
            new MedicationOrderCompletedAfterOutpatientChargeEvent(request.getId(), operatorId, LocalDateTime.now()));
    }

    /**
     * 基于原单重开医嘱。
     *
     * @param command 重开命令
     * @return 新建重开单标识
     */
    public Long reopenMedicationOrder(ReopenMedicationOrderCommand command) {
        MedicationRequest origin = this.mustGet(command.getOriginRequestId());
        MedicationRequest reopened = new MedicationRequest();
        reopened.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.MEDICATION_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        reopened.setEncounterId(origin.getEncounterId());
        reopened.setPatientId(origin.getPatientId());
        reopened.setMedicationId(origin.getMedicationId());
        reopened.setTherapyEnum(origin.getTherapyEnum());
        reopened.setQuantity(origin.getQuantity());
        reopened.setUnitCode(origin.getUnitCode());
        reopened.setMethodCode(origin.getMethodCode());
        reopened.setRateCode(origin.getRateCode());
        // 追溯锚点：撤销退费时可按 based_on 软删本重开草稿，避免残留脏草稿。
        reopened.setBasedOnTable(TableNameConstants.MED_MEDICATION_REQUEST);
        reopened.setBasedOnId(origin.getId());
        // 重开新草稿：开立取当前；签发列待正式签发再写；处方号不预写，避免与原方并存混淆。
        reopened.setReqOpenedTime(LocalDateTime.now());
        reopened.initDraft();
        MedicationRequest saved = medicationRequestRepository.save(reopened);
        domainEventPublisher.publish(new MedicationOrderReopenedEvent(saved.getId(), origin.getId(), command.getOperatorId()));
        return saved.getId();
    }

    /**
     * 创建中药医嘱草稿（BR-MRQ-011：与西药 create 分轨，落库饮片行级字段与方头扩展）。
     *
     * @param command 中药草稿创建命令；{@code medicationId}、{@code quantity} 必填
     * @return 新建草稿标识
     * @throws BusinessException 入参非法、非中药语义或剂量不变式失败时
     */
    public Long createHerbalMedicationOrderDraft(CreateHerbalMedicationOrderDraftCommand command) {
        if (command == null || command.getOperatorId() == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "创建中药草稿时操作人不能为空");
        }
        if (command.getMedicationId() == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "创建中药草稿时饮片定义标识不能为空");
        }
        if (command.getQuantity() == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "创建中药草稿时请求数量不能为空");
        }
        MedicationRequest request = new MedicationRequest();
        // Pre：业务号在聚合创建时生成，避免外部传入污染唯一性口径。
        request.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.MEDICATION_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        request.setEncounterId(command.getEncounterId());
        request.setPatientId(command.getPatientId());
        this.applyHerbalDraftFieldsFromCreateCommand(request, command);
        request.validateDosageSemantics();
        // Pre：中药草稿首次保存只写开立时刻；签发时刻由 sign 写 req_authored_time。
        request.setReqOpenedTime(LocalDateTime.now());
        request.initDraft();
        // 持久化：先落库再发事件（B.14）。
        MedicationRequest saved = medicationRequestRepository.save(request);
        domainEventPublisher.publish(new HerbalMedicationOrderDraftCreatedEvent(saved.getId(), command.getOperatorId()));
        return saved.getId();
    }

    /**
     * 取消代煎费后 / 代煎费退款终态后：将方内饮片行 {@code sufferingFlag} 置为否（允许已签发态）。
     *
     * @param command 方内行主键与操作人
     * @throws BusinessException 行不存在或非中药路径时
     */
    public void clearSufferingFlagAfterDecoctionVoided(ClearHerbalSufferingFlagCommand command) {
        if (command == null || command.getMedicationRequestIds() == null || command.getMedicationRequestIds().isEmpty()) {
            return;
        }
        if (command.getOperatorId() == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "取消代煎时操作人不能为空");
        }
        LinkedHashSet<Long> distinctIds = new LinkedHashSet<>();
        for (Long id : command.getMedicationRequestIds()) {
            if (id != null) {
                distinctIds.add(id);
            }
        }
        if (distinctIds.isEmpty()) {
            return;
        }
        List<MedicationRequest> entities = medicationRequestRepository.findByIdIn(new ArrayList<>(distinctIds));
        if (entities.size() != distinctIds.size()) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_NOT_FOUND, "取消代煎时药品申请不存在");
        }
        for (MedicationRequest request : entities) {
            this.assertHerbalMedicationRequestPath(request);
            request.setSufferingFlag(Boolean.FALSE);
        }
        medicationRequestRepository.saveAll(entities);
    }

    /**
     * 补充代煎费前：将方内饮片行 {@code sufferingFlag} 置为是（允许已签发态）。
     *
     * @param command 方内行主键与操作人
     * @throws BusinessException 行不存在或非中药路径时
     */
    public void markSufferingFlagForDecoctionSupplement(MarkHerbalSufferingFlagCommand command) {
        if (command == null || command.getMedicationRequestIds() == null || command.getMedicationRequestIds().isEmpty()) {
            return;
        }
        if (command.getOperatorId() == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "补充代煎时操作人不能为空");
        }
        LinkedHashSet<Long> distinctIds = new LinkedHashSet<>();
        for (Long id : command.getMedicationRequestIds()) {
            if (id != null) {
                distinctIds.add(id);
            }
        }
        if (distinctIds.isEmpty()) {
            return;
        }
        List<MedicationRequest> entities = medicationRequestRepository.findByIdIn(new ArrayList<>(distinctIds));
        if (entities.size() != distinctIds.size()) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_NOT_FOUND, "补充代煎时药品申请不存在");
        }
        for (MedicationRequest request : entities) {
            this.assertHerbalMedicationRequestPath(request);
            request.setSufferingFlag(Boolean.TRUE);
        }
        medicationRequestRepository.saveAll(entities);
    }

    /**
     * 修改中药医嘱草稿（BR-MRQ-011：仅草稿且 tcm_flag=true 行可编辑）。
     *
     * @param command 中药草稿修改命令；null 字段表示不变更；须 {@code tcm_flag=true} 草稿行
     * @throws BusinessException 非草稿、非中药路径或剂量不变式失败时
     */
    public void changeHerbalMedicationOrderDraft(ChangeHerbalMedicationOrderDraftCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "修改中药草稿时药品申请标识不能为空");
        }
        if (command.getOperatorId() == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "修改中药草稿时操作人不能为空");
        }
        MedicationRequest request = this.mustGet(command.getId());
        request.ensureDraftEditable();
        this.assertHerbalMedicationRequestPath(request);
        // Cmd：按命令非空字段覆盖草稿；null 表示该字段不变更。
        this.applyHerbalDraftFieldChanges(request, command);
        request.validateDosageSemantics();
        // 持久化：先落库再发事件（B.14）。
        medicationRequestRepository.save(request);
        domainEventPublisher.publish(new HerbalMedicationOrderDraftEditedEvent(request.getId(), command.getOperatorId()));
    }

    /**
     * 门诊药品处方分方：划分处方单元并回写 {@code prescription_no}、{@code rx_type_code}（不改医嘱状态）。
     *
     * @param command 分方命令（行快照与金额上限由应用层装配）
     * @return 分方结果
     * @throws BusinessException 待分方行不存在或违反强制分方规则时
     */
    public SplitPrescriptionResult splitPrescription(SplitPrescriptionCommand command) {
        if (command == null || command.getLines() == null || command.getLines().isEmpty()) {
            return new SplitPrescriptionResult(0, 0, Map.of(), Map.of());
        }
        List<PrescriptionSplitLineContext> lineContexts = command.getLines();
        // Pre：纯内存装箱，按 med_type/特殊药品/库房/金额/品种上限划分处方单元
        List<OutpatientPrescriptionSplitPlanner.PrescriptionUnitPlan> unitPlans =
            OutpatientPrescriptionSplitPlanner.plan(lineContexts, command.getAmountLimitYuan());
        if (unitPlans.isEmpty()) {
            return new SplitPrescriptionResult(0, 0, Map.of(), Map.of());
        }
        LinkedHashSet<Long> allRequestIds = new LinkedHashSet<>();
        for (PrescriptionSplitLineContext line : lineContexts) {
            if (line != null && line.getRequestId() != null) {
                allRequestIds.add(line.getRequestId());
            }
        }
        List<MedicationRequest> entities = medicationRequestRepository.findByIdIn(new ArrayList<>(allRequestIds));
        if (entities.size() != allRequestIds.size()) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_NOT_FOUND, "待分方医嘱不存在");
        }
        Map<Long, MedicationRequest> entityById = new HashMap<>();
        for (MedicationRequest entity : entities) {
            entityById.put(entity.getId(), entity);
        }
        Map<Long, String> prescriptionNoByRequestId = new HashMap<>();
        Map<Long, String> rxTypeCodeByRequestId = new HashMap<>();
        // Pre：按处方单元数批量取当日处方号（前缀 CP，与 bus_no 的 MR 分序列；B.10.9）
        List<String> prescriptionNos = businessSequenceService.getSeqByDay(
            AggregateTypeConstants.COMPOSITE_PRESCRIPTION, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH, unitPlans.size());
        for (int unitIndex = 0; unitIndex < unitPlans.size(); unitIndex++) {
            OutpatientPrescriptionSplitPlanner.PrescriptionUnitPlan unit = unitPlans.get(unitIndex);
            String prescriptionNo = prescriptionNos.get(unitIndex);
            String rxTypeCode = unit.getRxTypeCode();
            for (Long requestId : unit.getRequestIds()) {
                MedicationRequest entity = entityById.get(requestId);
                if (entity == null) {
                    throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_NOT_FOUND, "待分方医嘱不存在");
                }
                entity.setPrescriptionNo(prescriptionNo);
                entity.setRxTypeCode(rxTypeCode);
                prescriptionNoByRequestId.put(requestId, prescriptionNo);
                rxTypeCodeByRequestId.put(requestId, rxTypeCode);
            }
        }
        // Pub：先落库再返回（B.14）；本方法不发布领域事件
        medicationRequestRepository.saveAll(entities);
        return new SplitPrescriptionResult(
            allRequestIds.size(),
            unitPlans.size(),
            prescriptionNoByRequestId,
            rxTypeCodeByRequestId);
    }

    /**
     * 半退保留链：按源药品申请事实在本聚合内正向克隆新医嘱（DM-MED-003 §6.1.16）。
     *
     * <p>业务等同医生重开：新行落 {@link RequestStatus#ACTIVE}、来源
     * {@link GenerateSource#HALF_REFUND_REOPEN}，新开 {@code prescription_no}（CP 日序），
     * 清空批号/追溯等旧发放痕迹；{@code based_on_*} 仅作血缘；
     * <strong>不</strong>继承源 {@code group_id}/{@code package_id}（避免与仍展示的已退费源行在医生站并组）；
     * 不发草稿事件（B.14）。</p>
     *
     * @param command 克隆入参，须含源主键与操作人
     * @return 新药品申请主键
     * @throws BusinessException 入参非法、源不可克隆或剂量不变式失败时
     */
    public Long cloneMedicationRequestForPreservedChargeRegeneration(CloneMedicationRequestForPreservedChargeRegenerationCommand command) {
        // Gate：源主键与操作人缺一不可，否则无法落血缘与签发人。
        if (command == null || command.getSourceMedicationRequestId() == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "半退保留链克隆入参不能为空");
        }
        if (command.getOperatorId() == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "半退保留链克隆操作人不能为空");
        }
        // Pre：加载源行并校验可克隆（软删/类型等）。
        MedicationRequest source = this.mustGet(command.getSourceMedicationRequestId());
        this.assertMedicationRequestCloneableForPreservedChargeRegeneration(source);
        // Asm：业务事实复刻；签发态 ACTIVE + half-refund-reopen；旧发放痕迹清空。
        MedicationRequest cloned = this.buildMedicationRequestCloneFromSourceForPreservedChargeRegeneration(source, command.getOperatorId());
        // Pre：数量半退时覆盖为保留量（BR-CHG-015 / 门诊半退唯一口径）。
        this.applyPreservedQuantityToClonedMedicationRequest(cloned, source, command.getPreservedQuantity());
        // Pre：复刻后仍须满足剂量与数量不变式，避免源数据异常污染新行。
        cloned.validateDosageSemantics();
        // 持久化：系统自动重开等同已签发可收费，不发草稿事件（B.14），避免医生站「待签发」脏单。
        MedicationRequest saved = medicationRequestRepository.save(cloned);
        return saved.getId();
    }

    /**
     * 数量半退：将克隆药嘱 quantity 改为保留量，并按同比例缩放 {@code execute_num}（计划次数）。
     *
     * <p>空保留量则保持整行复刻（含已复刻的计划次数）。已完成次数由发放/执行事实计，不在本字段。</p>
     *
     * @param cloned             未落库克隆行
     * @param source             源药嘱
     * @param preservedQuantity  保留量；空=不改
     */
    private void applyPreservedQuantityToClonedMedicationRequest(
        MedicationRequest cloned,
        MedicationRequest source,
        BigDecimal preservedQuantity
    ) {
        // Gate：空保留量=项目半退整行复刻，不改 quantity。
        if (preservedQuantity == null) {
            return;
        }
        BigDecimal sourceQty = source.getQuantity();
        // Gate：保留量须 >0。
        if (preservedQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "数量半退保留量必须大于 0");
        }
        // Gate：源量无效则无法按比例落保留量。
        if (sourceQty == null || sourceQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_RULE_CONFLICT, "源药嘱数量无效，无法按保留量克隆");
        }
        // Gate：保留量 ≥ 源量不是数量半退；整行保留勿传 preservedQuantity。
        if (preservedQuantity.compareTo(sourceQty) >= 0) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT,
                "数量半退保留量须小于源药嘱数量；整行保留请勿传 preservedQuantity");
        }
        // Asm：覆盖数量；金额由后续账单落库按保留量重算。
        cloned.setQuantity(preservedQuantity);
        // Asm：计划次数随保留量比例缩放；源未设计划次数则不动。
        Integer sourceExec = source.getExecuteNum();
        if (sourceExec == null || sourceExec <= 0) {
            return;
        }
        BigDecimal scaled = BigDecimal.valueOf(sourceExec)
            .multiply(preservedQuantity)
            .divide(sourceQty, 0, RoundingMode.DOWN);
        int newExec = scaled.intValue();
        // Gate：有保留量时计划次数至少 1，避免护士站「计划 0 次」无法执行。
        if (newExec < 1) {
            newExec = 1;
        }
        cloned.setExecuteNum(newExec);
    }

    /**
     * 私有方法：mustGet。
     */
    private MedicationRequest mustGet(Long id) {
        return medicationRequestRepository.findById(id).orElseThrow(
            () -> new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_NOT_FOUND, "药品申请不存在"));
    }

    /**
     * 校验药品申请属于中药专用写路径（tcm_flag=true）。
     *
     * @param request 药品申请聚合根
     * @throws BusinessException 非中药路径时拒绝
     */
    private void assertHerbalMedicationRequestPath(MedicationRequest request) {
        if (!Boolean.TRUE.equals(request.getTcmFlag())) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_INVALID_ARGUMENT, "非中药医嘱不得走中药专用修改路径");
        }
    }

    /**
     * 创建路径：将中药草稿命令字段写入聚合根（不含 busNo/状态/initDraft）。
     *
     * @param request 待写入实体
     * @param command   创建命令
     */
    private void applyHerbalDraftFieldsFromCreateCommand(MedicationRequest request, CreateHerbalMedicationOrderDraftCommand command) {
        request.setMedicationId(command.getMedicationId());
        Boolean tcmFlag = command.getTcmFlag();
        if (tcmFlag == null) {
            tcmFlag = Boolean.TRUE;
        }
        request.setTcmFlag(tcmFlag);
        request.setChineseHerbsDoseQuantity(command.getChineseHerbsDoseQuantity());
        request.setSufferingFlag(command.getSufferingFlag());
        request.setContentJson(command.getContentJson());
        request.setDosageInstruction(command.getDosageInstruction());
        request.setRemark(command.getRemark());
        // 长临：命令有值用命令（住院方头）；未传回落临时（门诊中药兼容）
        String therapyEnum = command.getTherapyEnum();
        if (therapyEnum != null) {
            therapyEnum = therapyEnum.trim();
        }
        if (therapyEnum == null || therapyEnum.isEmpty()) {
            therapyEnum = TherapyType.TEMPORARY.getCode();
        }
        request.setTherapyEnum(therapyEnum);
        request.setQuantity(command.getQuantity());
        if (command.getUnitCode() != null) {
            request.setUnitCode(command.getUnitCode());
        } else if (command.getDoseUnitCode() != null) {
            // 饮片开立数量单位与单剂用量单位一致（如 g），供 FIFO 与 quantity 配套
            request.setUnitCode(command.getDoseUnitCode());
        } else {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                DoctorStationAdviceConstants.MSG_MEDICATION_UNIT_CODE_REQUIRED);
        }
        if (command.getMethodCode() != null) {
            request.setMethodCode(command.getMethodCode());
        } else {
            request.setMethodCode(MedicationCommonConstants.HERBAL_METHOD_CODE);
        }
        if (command.getRateCode() != null) {
            request.setRateCode(command.getRateCode());
        } else {
            request.setRateCode(MedicationCommonConstants.HERBAL_RATE_CODE);
        }
        if (command.getDose() != null) {
            request.setDose(command.getDose());
        }
        if (command.getDoseUnitCode() != null) {
            request.setDoseUnitCode(command.getDoseUnitCode());
        }
        if (command.getDispensePerDuration() != null) {
            request.setDispensePerDuration(command.getDispensePerDuration());
        }
        if (command.getEncounterDiagnosisIds() != null) {
            // 前置校验：非空绑定时须属本就诊、同族、主诊首位（DD §4.2）
            encounterQueryService.assertBindableEncounterDiagnosisIds(
                command.getEncounterId(), command.getEncounterDiagnosisIds());
            request.setEncounterDiagnosisIds(command.getEncounterDiagnosisIds());
        }
        if (command.getContractId() != null) {
            request.setContractId(command.getContractId());
        }
        if (command.getOrgId() != null) {
            request.setOrgId(command.getOrgId());
        }
        if (command.getPerformLocation() != null) {
            request.setPerformLocation(command.getPerformLocation());
        }
        if (command.getSortNumber() != null) {
            request.setSortNumber(command.getSortNumber());
        }
        if (command.getRxTypeCode() != null) {
            request.setRxTypeCode(command.getRxTypeCode());
        }
        if (command.getPrescriptionNo() != null) {
            request.setPrescriptionNo(command.getPrescriptionNo());
        }
        String generateSourceCode = command.getGenerateSourceEnum();
        if (generateSourceCode == null) {
            generateSourceCode = GenerateSource.DOCTOR_PRESCRIPTION.getCode();
        }
        request.setGenerateSourceEnum(generateSourceCode);
        if (command.getRecorderId() != null) {
            request.setRecorderId(command.getRecorderId());
            request.setRequesterId(command.getRecorderId());
        } else {
            request.setRecorderId(command.getOperatorId());
            request.setRequesterId(command.getOperatorId());
        }
    }

    /**
     * 修改路径：按命令非空字段覆盖中药草稿；返回变更字段名列表供事件载荷扩展。
     *
     * @param request 聚合根
     * @param command 修改命令
     * @return 实际变更的字段名列表（当前事件未携带，预留审计扩展）
     */
    private List<String> applyHerbalDraftFieldChanges(MedicationRequest request, ChangeHerbalMedicationOrderDraftCommand command) {
        List<String> changedFields = new ArrayList<>();
        if (command.getMedicationId() != null && !Objects.equals(command.getMedicationId(), request.getMedicationId())) {
            request.setMedicationId(command.getMedicationId());
            changedFields.add(FieldNameConstants.MEDICATION_ID);
        }
        if (command.getChineseHerbsDoseQuantity() != null
            && (request.getChineseHerbsDoseQuantity() == null
            || command.getChineseHerbsDoseQuantity().compareTo(request.getChineseHerbsDoseQuantity()) != 0)) {
            request.setChineseHerbsDoseQuantity(command.getChineseHerbsDoseQuantity());
            changedFields.add("chineseHerbsDoseQuantity");
        }
        if (command.getSufferingFlag() != null && !Objects.equals(command.getSufferingFlag(), request.getSufferingFlag())) {
            request.setSufferingFlag(command.getSufferingFlag());
            changedFields.add("sufferingFlag");
        }
        if (command.getQuantity() != null
            && (request.getQuantity() == null || command.getQuantity().compareTo(request.getQuantity()) != 0)) {
            request.setQuantity(command.getQuantity());
            changedFields.add(FieldNameConstants.QUANTITY);
        }
        if (command.getUnitCode() != null && !Objects.equals(command.getUnitCode(), request.getUnitCode())) {
            request.setUnitCode(command.getUnitCode());
            changedFields.add(FieldNameConstants.UNIT_CODE);
        }
        if (command.getDose() != null
            && (request.getDose() == null || command.getDose().compareTo(request.getDose()) != 0)) {
            request.setDose(command.getDose());
            changedFields.add(FieldNameConstants.DOSE);
        }
        if (command.getDoseUnitCode() != null && !Objects.equals(command.getDoseUnitCode(), request.getDoseUnitCode())) {
            request.setDoseUnitCode(command.getDoseUnitCode());
            changedFields.add(FieldNameConstants.DOSE_UNIT_CODE);
        }
        if (command.getMethodCode() != null && !Objects.equals(command.getMethodCode(), request.getMethodCode())) {
            request.setMethodCode(command.getMethodCode());
            changedFields.add(FieldNameConstants.METHOD_CODE);
        }
        if (command.getRateCode() != null && !Objects.equals(command.getRateCode(), request.getRateCode())) {
            request.setRateCode(command.getRateCode());
            changedFields.add(FieldNameConstants.RATE_CODE);
        }
        if (command.getDispensePerDuration() != null
            && !Objects.equals(command.getDispensePerDuration(), request.getDispensePerDuration())) {
            request.setDispensePerDuration(command.getDispensePerDuration());
            changedFields.add(FieldNameConstants.DISPENSE_PER_DURATION);
        }
        if (command.getContentJson() != null && !Objects.equals(command.getContentJson(), request.getContentJson())) {
            request.setContentJson(command.getContentJson());
            changedFields.add("contentJson");
        }
        if (command.getDosageInstruction() != null
            && !Objects.equals(command.getDosageInstruction(), request.getDosageInstruction())) {
            request.setDosageInstruction(command.getDosageInstruction());
            changedFields.add(FieldNameConstants.DOSAGE_INSTRUCTION);
        }
        if (command.getRemark() != null && !Objects.equals(command.getRemark(), request.getRemark())) {
            request.setRemark(command.getRemark());
            changedFields.add("remark");
        }
        if (command.getEncounterDiagnosisIds() != null
            && !Objects.equals(command.getEncounterDiagnosisIds(), request.getEncounterDiagnosisIds())) {
            // 前置校验：改绑诊断时同样执行同族/主诊/归属门禁
            encounterQueryService.assertBindableEncounterDiagnosisIds(
                request.getEncounterId(), command.getEncounterDiagnosisIds());
            request.setEncounterDiagnosisIds(command.getEncounterDiagnosisIds());
            changedFields.add(FieldNameConstants.ENCOUNTER_DIAGNOSIS_IDS);
        }
        if (command.getContractId() != null && !Objects.equals(command.getContractId(), request.getContractId())) {
            request.setContractId(command.getContractId());
            changedFields.add(FieldNameConstants.CONTRACT_ID);
        }
        if (command.getOrgId() != null && !Objects.equals(command.getOrgId(), request.getOrgId())) {
            request.setOrgId(command.getOrgId());
            changedFields.add(FieldNameConstants.ORG_ID);
        }
        if (command.getPerformLocation() != null
            && !Objects.equals(command.getPerformLocation(), request.getPerformLocation())) {
            request.setPerformLocation(command.getPerformLocation());
            changedFields.add("performLocation");
        }
        if (command.getSortNumber() != null && !Objects.equals(command.getSortNumber(), request.getSortNumber())) {
            request.setSortNumber(command.getSortNumber());
            changedFields.add(FieldNameConstants.SORT_NUMBER);
        }
        if (command.getRxTypeCode() != null && !Objects.equals(command.getRxTypeCode(), request.getRxTypeCode())) {
            request.setRxTypeCode(command.getRxTypeCode());
            changedFields.add("rxTypeCode");
        }
        if (command.getPrescriptionNo() != null
            && !Objects.equals(command.getPrescriptionNo(), request.getPrescriptionNo())) {
            request.setPrescriptionNo(command.getPrescriptionNo());
            changedFields.add("prescriptionNo");
        }
        return changedFields;
    }

    /**
     * 校验源药品申请是否允许作为半退保留链正向克隆源。
     *
     * @param source 源药品申请聚合根
     * @throws BusinessException 软删或业务上不稳定状态（取消/暂挂）时拒绝
     */
    private void assertMedicationRequestCloneableForPreservedChargeRegeneration(MedicationRequest source) {
        if (Boolean.TRUE.equals(source.getIsDeleted())) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_RULE_CONFLICT, "已删除药品申请不允许半退保留链克隆");
        }
        String statusEnum = source.getStatusEnum();
        if (statusEnum == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_RULE_CONFLICT, "源药品申请状态为空，不允许半退保留链克隆");
        }
        if (RequestStatus.CANCELLED.getCode().equals(statusEnum)) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_RULE_CONFLICT, "已取消药品申请不允许半退保留链克隆");
        }
        if (RequestStatus.HOLD.getCode().equals(statusEnum)) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_REQUEST_RULE_CONFLICT, "暂挂药品申请不允许半退保留链克隆");
        }
    }

    /**
     * 由源药品申请组装半退自动重开新聚合根：用药事实复刻，签发态等同医生重开，来源分码可辨认。
     *
     * <p>处方号按日序列新开（与门诊签发 {@code COMPOSITE_PRESCRIPTION} 同口径），禁止空号或沿用源方号。
     * 成组号/组套号不继承源单：源行仍在就诊列表（已退费），若同 {@code group_id} 会被医生站西药列表并组成一组。</p>
     *
     * @param source    源药品申请（历史终态不改写）
     * @param operatorId 当前操作人；仅当源开立人空时兜底写入 recorder/requester
     * @return 未持久化的新实体（已含 {@code bus_no} 与新 {@code prescription_no}）
     */
    private MedicationRequest buildMedicationRequestCloneFromSourceForPreservedChargeRegeneration(MedicationRequest source, Long operatorId) {
        MedicationRequest out = new MedicationRequest();
        // Pre：业务号与创建路径一致，按日序列生成，禁止调用方外灌污染唯一性。
        out.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.MEDICATION_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        out.setPatientId(source.getPatientId());
        out.setEncounterId(source.getEncounterId());
        out.setMedicationId(source.getMedicationId());
        out.setOrgId(source.getOrgId());
        out.setLocationId(source.getLocationId());
        out.setPerformLocation(source.getPerformLocation());
        out.setPerformOrg(source.getPerformOrg());
        out.setPerformerEnum(source.getPerformerEnum());
        out.setPerformerId(source.getPerformerId());
        out.setDeviceDefId(source.getDeviceDefId());
        // Asm：半退重开是新逻辑医嘱，禁止继承源成组/组套号，否则与仍展示的已退费源行在医生站并组。
        out.setGroupId(null);
        out.setPackageId(null);
        out.setIntentEnum(source.getIntentEnum());
        out.setCategoryEnum(source.getCategoryEnum());
        out.setPriorityEnum(source.getPriorityEnum());
        out.setPerformFlag(source.getPerformFlag());
        // Asm：系统半退自动重开分码，禁止继承源单 doctor-prescription 等历史来源冒充手开。
        out.setGenerateSourceEnum(GenerateSource.HALF_REFUND_REOPEN.getCode());
        out.setTherapyEnum(source.getTherapyEnum());
        out.setQuantity(source.getQuantity());
        // Asm：复刻计划执行次数；已完成次数由发放/执行事实统计，禁止误清导致护士站「计划 0 次」。
        out.setExecuteNum(source.getExecuteNum());
        out.setUnitCode(source.getUnitCode());
        out.setMethodCode(source.getMethodCode());
        out.setRateCode(source.getRateCode());
        out.setDose(source.getDose());
        out.setDoseUnitCode(source.getDoseUnitCode());
        out.setMaxDose(source.getMaxDose());
        out.setFirstDose(source.getFirstDose());
        out.setFirstDoseUnitCode(source.getFirstDoseUnitCode());
        out.setDoseSchedule(source.getDoseSchedule());
        out.setQuantitySchedule(source.getQuantitySchedule());
        out.setFirstDuration(source.getFirstDuration());
        out.setDispenseInterval(source.getDispenseInterval());
        out.setDispensePerQuantity(source.getDispensePerQuantity());
        out.setDispensePerDuration(source.getDispensePerDuration());
        // 旧发放痕迹清空：新开单不得沿用源批号/追溯冒充已发药。
        out.setLotNumber(null);
        out.setTraceNo(null);
        out.setSkinTestFlag(source.getSkinTestFlag());
        out.setInfusionFlag(source.getInfusionFlag());
        out.setSpeedCode(source.getSpeedCode());
        out.setContractId(source.getContractId());
        out.setEncounterDiagnosisIds(source.getEncounterDiagnosisIds());
        out.setEffectiveDoseStart(source.getEffectiveDoseStart());
        out.setEffectiveDoseEnd(source.getEffectiveDoseEnd());
        out.setRxTypeCode(source.getRxTypeCode());
        out.setYbClassEnum(source.getYbClassEnum());
        out.setDosageInstruction(source.getDosageInstruction());
        out.setTcmFlag(source.getTcmFlag());
        out.setContentJson(source.getContentJson());
        out.setChineseHerbsDoseQuantity(source.getChineseHerbsDoseQuantity());
        out.setSufferingFlag(source.getSufferingFlag());
        out.setSortNumber(source.getSortNumber());
        out.setRemark(source.getRemark());
        out.setReportFlag(source.getReportFlag());
        out.setSupportInfo(source.getSupportInfo());
        out.setReasonJson(source.getReasonJson());
        // Asm：半退重开须新开处方号（CP 日序），禁止空号导致发药单「处方号 —」，亦禁止沿用源方号。
        out.setPrescriptionNo(businessSequenceService.getSeqByDay(
            AggregateTypeConstants.COMPOSITE_PRESCRIPTION, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        out.setRefundMedicineId(null);
        out.setPerformerCheckId(null);
        out.setCheckTime(null);
        out.setStatusReason(null);
        out.setBasedOnTable(TableNameConstants.MED_MEDICATION_REQUEST);
        out.setBasedOnId(source.getId());
        // Asm：开立人/申请方医师复刻源单，费用明细「开单医生」与线下医生重开一致；源空时才用操作人兜底。
        Long orderingDoctorId = source.getRequesterId();
        if (orderingDoctorId == null) {
            orderingDoctorId = source.getRecorderId();
        }
        if (orderingDoctorId == null) {
            orderingDoctorId = operatorId;
        }
        out.setRecorderId(orderingDoctorId);
        out.setRequesterId(orderingDoctorId);
        LocalDateTime reopenAt = LocalDateTime.now();
        // 半退自动重开：开立/签发时刻取当前，语义等同医生重开后已签发。
        out.setReqOpenedTime(reopenAt);
        out.setReqAuthoredTime(reopenAt);
        out.setStopTime(null);
        // 复制/退药重开新行不得继承源行停嘱人与停嘱校对痕迹。
        out.setStopperId(null);
        out.setStopPerformerCheckId(null);
        out.setStopCheckTime(null);
        out.setIsDeleted(Boolean.FALSE);
        // 可收费签发态 ACTIVE：禁止拷贝源 COMPLETED，否则正式结算 EX-OPC-411。
        out.setStatusEnum(RequestStatus.ACTIVE.getCode());
        out.setStatusChangedTime(reopenAt);
        return out;
    }

}
