/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.servicerequest.service;

import com.zxplat.domain.administration.encounter.queries.model.EncounterDetailQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.share.constants.AggregateTypeConstants;
import com.zxplat.domain.share.constants.InpatientAutoRollConstants;
import com.zxplat.domain.share.constants.ChargeItemDmConstants;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.enums.TherapyType;
import com.zxplat.domain.share.constants.BusinessSequenceConstants;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.DoctorStationAdviceConstants;
import com.zxplat.domain.share.constants.EntrustTypeConstants;
import com.zxplat.domain.share.constants.ServiceRequestCategoryConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.events.workflow.servicerequest.AutoRollServiceRequestCreatedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.DischargeRequestCreatedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.MedicalTechPricingServiceRequestCreatedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.NursePricingServiceRequestCreatedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.NursePricingServiceRequestRemovedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.NursingOrderUpsertedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.OutpatientRegistrationServiceRequestCreatedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceOrderRefundRequestedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestCancelledEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestDraftCreatedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestDraftEditedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestDraftRemovedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestExecutedCreatedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestExecutedRemovedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestRejectedToDraftEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestSignedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestStopCancelledEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestStoppedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestVerifiedEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.ServiceRequestWithdrawnEvent;
import com.zxplat.domain.share.events.workflow.servicerequest.TransferDepartmentRequestCreatedEvent;
import com.zxplat.domain.workflow.servicerequest.command.CancelServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.CloneServiceRequestForPreservedChargeRegenerationCommand;
import com.zxplat.domain.workflow.servicerequest.command.CreateDischargeRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.CreateExecutedServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.EnsureAutoRollBedLongTermServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.CreateFromMedicalTechPricingCommand;
import com.zxplat.domain.workflow.servicerequest.command.CreateFromNursePricingCommand;
import com.zxplat.domain.workflow.servicerequest.command.CreateFromOutpatientRegistrationCommand;
import com.zxplat.domain.workflow.servicerequest.command.CreateServiceOrderRefundCommand;
import com.zxplat.domain.workflow.servicerequest.command.CreateServiceRequestDraftCommand;
import com.zxplat.domain.workflow.servicerequest.command.CreateTransferDepartmentRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.IncreasePrintCountCommand;
import com.zxplat.domain.workflow.servicerequest.command.ModifyServiceRequestDraftCommand;
import com.zxplat.domain.workflow.servicerequest.command.RejectServiceRequestToDraftCommand;
import com.zxplat.domain.workflow.servicerequest.command.RemoveExecutedServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.RemoveFromNursePricingCommand;
import com.zxplat.domain.workflow.servicerequest.command.RemoveServiceRequestDraftCommand;
import com.zxplat.domain.workflow.servicerequest.command.ResumeStoppedServiceRequestForOutpatientRefundRevokeCommand;
import com.zxplat.domain.workflow.servicerequest.command.SignServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.CancelStopServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.CancelVerifyStopServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.ChangeServiceRequestBusinessTimeCommand;
import com.zxplat.domain.workflow.servicerequest.command.CorrectSettledEntrustAdviceCommand;
import com.zxplat.domain.workflow.servicerequest.command.StopServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.SoftDeleteDischargeServiceRequestForReverseSettleCommand;
import com.zxplat.domain.workflow.servicerequest.command.SoftDeleteStoppedServiceRequestAfterDecoctionRefundCommand;
import com.zxplat.domain.workflow.servicerequest.command.VoidOpenRefundServiceOrderCommand;
import com.zxplat.domain.workflow.servicerequest.command.UpsertNursingOrderCommand;
import com.zxplat.domain.workflow.servicerequest.command.VerifyServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.VerifyStopServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.command.WithdrawSignedServiceRequestCommand;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequestDetail;
import com.zxplat.domain.workflow.servicerequest.repository.ServiceRequestDetailRepository;
import com.zxplat.domain.workflow.servicerequest.repository.ServiceRequestRepository;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.domain.event.IDomainEventPublisher;
import com.zxplat.framework.core.infrastructure.sequence.BusinessSequenceService;
import com.zxplat.framework.core.application.util.StringUtils;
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
import java.util.Optional;

/**
 * 服务申请（{@code wkf_service_request}）聚合写侧领域服务（非药品医嘱）。
 *
 * <p>职责：草稿维护、签发/校对/停嘱/取消、住院转科与出院申请、护理医嘱、执行回写及挂号/护士划价来源建单。</p>
 * <p>不变量：状态迁移门禁、子表明细与头记录一致；持久化先于服务申请领域事件（B.14）。</p>
 * <p>写侧仓储为本聚合 {@link ServiceRequestRepository} / {@link ServiceRequestDetailRepository}；
 * 另注入 Encounter / Organization QS：诊断绑定门禁与执行科室禁医院根回落。</p>
 */
@Service
@RequiredArgsConstructor
public class ServiceRequestDomainService {

    private final ServiceRequestRepository serviceRequestRepository;
    private final ServiceRequestDetailRepository serviceRequestDetailRepository;
    private final IDomainEventPublisher domainEventPublisher;
    /** 服务申请 busNo：业务流水按日递增，前缀 {@link AggregateTypeConstants#SERVICE_REQUEST}。 */
    private final BusinessSequenceService businessSequenceService;
    /** 加载候选：经 Encounter QS 断言绑定 ids（B.6.4）。 */
    private final EncounterQueryService encounterQueryService;
    /** 执行科室：医院根/非科室回落开立科（禁止院名落库）。 */
    private final OrganizationQueryService organizationQueryService;

    /**
     * 创建服务申请草稿：分配 busNo，可选持久化明细行，发布草稿创建事件。
     *
     * @param command 批次内一条头记录 + 明细项
     * @return 新申请主键
     * @throws BusinessException 批次条数不为 1 或不变式失败时
     */
    public Long createServiceRequestDraft(CreateServiceRequestDraftCommand command) {
        List<CreateServiceRequestDraftCommand.CreateServiceRequestDraftItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "创建服务申请草稿一次仅允许提交一条记录");
        }

        CreateServiceRequestDraftCommand.CreateServiceRequestDraftItemCommand item = items.get(0);
        ServiceRequest request = new ServiceRequest();
        request.setEncounterId(item.getEncounterId());
        request.setPatientId(item.getPatientId());
        request.setActivityId(item.getActivityId());
        request.setQuantity(item.getQuantity());
        request.setUnitCode(item.getUnitCode());
        request.setExecutionCount(item.getExecutionCount());
        request.setCategoryEnum(item.getCategoryEnum());
        request.setTherapyEnum(item.getTherapyEnum());
        // Asm：优先级（检验/检查加急 EM）；空串规范化为 null
        request.setPriorityEnum(this.normalizePriorityEnum(item.getPriorityEnum()));
        request.setRateCode(this.resolveRateCodeForTherapy(item.getTherapyEnum(), item.getRateCode()));
        // 开嘱人以后端当前操作人为兜底，避免调用方漏传 requesterId 导致列表无开嘱人。
        if (item.getRequesterId() != null) {
            request.setRequesterId(item.getRequesterId());
        } else {
            request.setRequesterId(command.getOperatorId());
        }
        request.setRemark(item.getNote());
        // 组装：嘱托正文落库 entrust_content（与 remark/套餐 JSON 分立；BR-IP-ORD-028）
        if (item.getEntrustContent() != null) {
            request.setEntrustContent(item.getEntrustContent());
        }
        // 组装：嘱托细分类型（仅类目 52；非嘱托强制清空）
        this.applyEntrustTypeOnCreate(request, item.getEntrustTypeEnum());
        // Pre：诊疗草稿须落库生成来源；医生站未传时回落医生开立。
        String generateSourceCode = item.getGenerateSourceEnum();
        if (generateSourceCode == null) {
            generateSourceCode = GenerateSource.DOCTOR_PRESCRIPTION.getCode();
        }
        request.setGenerateSourceEnum(generateSourceCode);
        if (item.getSortNumber() != null) {
            request.setSortNumber(item.getSortNumber());
        }
        // 医生站：可选绑定就诊诊断有序 ids 串，与药品/耗材医嘱口径一致（列 encounter_diagnosis_ids）。
        if (item.getEncounterDiagnosisIds() != null) {
            // 前置校验：属本就诊、同族、主诊首位
            encounterQueryService.assertBindableEncounterDiagnosisIds(
                item.getEncounterId(), item.getEncounterDiagnosisIds());
            request.setEncounterDiagnosisIds(item.getEncounterDiagnosisIds());
        }
        // Pre：执行科禁医院根；空/院名回落就诊开立科室（所有写路径统一口径）
        Long resolvedPerformOrgId = this.resolveWritablePerformOrgId(item.getOrgId(), item.getEncounterId());
        if (resolvedPerformOrgId != null) {
            request.setOrgId(resolvedPerformOrgId);
        }
        if (item.getLocationId() != null) {
            request.setLocationId(item.getLocationId());
        }
        if (item.getContractId() != null) {
            request.setContractId(item.getContractId());
        }
        if (StringUtils.isNotEmpty(item.getPrescriptionNo())) {
            request.setPrescriptionNo(item.getPrescriptionNo().trim());
        }
        // Pre：皮试 companion 等派生场景须落库 based_on，供护士皮试 Tab 反查皮试药。
        if (StringUtils.isNotEmpty(item.getBasedOnTable()) && item.getBasedOnId() != null) {
            request.setBasedOnTable(item.getBasedOnTable().trim());
            request.setBasedOnId(item.getBasedOnId());
        }
        // 手术/麻醉申请横表：创建草稿时一并落库（无 JSON）
        this.applySurgeryPlanFieldsOnCreate(request, item);
        request.initDraft();
        request.setIsDeleted(Boolean.FALSE);
        // Pre：开立时间仅首次建草稿写入；签发写 req_authored_time，二者不得混用。
        request.setReqOpenedTime(LocalDateTime.now());
        request.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        // 前置：护理级别须长期且同就诊唯一有效（BR-SRQ-020；医生站 BR-IP-ORD-026）
        this.assertNursingLevelOrderRules(request, null, true);
        request.assertDraftCreatable();

        ServiceRequest saved = serviceRequestRepository.save(request);

        List<ServiceRequestDetail> details = this.buildDetails(saved.getId(), item.getDetailItems());
        // 持久化：明细子表非空时先落库再发事件
        if (!details.isEmpty()) {
            serviceRequestDetailRepository.saveAll(details);
        }

        domainEventPublisher.publish(new ServiceRequestDraftCreatedEvent(
            saved.getId(), saved.getEncounterId(), saved.getPatientId()));
        return saved.getId();
    }

    /**
     * 表单级回写手术申请的嵌套麻醉单号（DRAFT/ACTIVE/VERIFIED 等均可；仅改 {@code nested_anesthesia_prescription_no}）。
     *
     * <p>麻醉与手术关联不写 basedOn，靠本字段；手术已签发后仍须能挂麻醉，故不走 {@link #modifyServiceRequestDraft}。</p>
     *
     * @param serviceRequestId               手术类 ServiceRequest 主键
     * @param nestedAnesthesiaPrescriptionNo 麻醉 AA 单号；空或 null 表示清空关联
     * @param operatorId                     操作人；非空时写 {@code updated_by/updated_at}
     * @throws BusinessException 申请不存在、非手术类目、或已取消
     */
    public void stampNestedAnesthesiaPrescriptionNo(
        Long serviceRequestId,
        String nestedAnesthesiaPrescriptionNo,
        Long operatorId) {
        // 前置校验：主键必填，否则无法定位手术行
        if (serviceRequestId == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "回写嵌套麻醉单号时 serviceRequestId 不能为空");
        }
        // 加载/组装：取手术申请聚合
        ServiceRequest request = this.requireServiceRequest(serviceRequestId);
        // 前置校验：术式（24）或手术嘱托（52+SURGERY）可承载嵌套麻醉号
        if (!this.isSurgeryNestableCategory(request)) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "仅手术申请或手术嘱托可写入嵌套麻醉单号");
        }
        // 前置校验：已取消不可再改关联，避免死单被护士站/病案误读
        if (RequestStatus.CANCELLED.getCode().equals(request.getStatusEnum())) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "已取消的手术申请不可写入嵌套麻醉单号");
        }
        // 加载/组装：空串与 null 均清空关联；非空 trim 后落库（先开手术后开麻醉的正常路径）
        String stamped;
        if (StringUtils.isEmpty(nestedAnesthesiaPrescriptionNo)) {
            stamped = null;
        } else {
            stamped = nestedAnesthesiaPrescriptionNo.trim();
        }
        request.setNestedAnesthesiaPrescriptionNo(stamped);
        // 加载/组装：有操作人时回写审计列
        if (operatorId != null) {
            request.setUpdatedBy(operatorId);
            request.setUpdatedAt(LocalDateTime.now());
        }
        // 持久化：仅本字段变更；不发草稿编辑事件（非 modifyDraft 路径）
        serviceRequestRepository.save(request);
    }

    /**
     * 修改草稿头字段并可全量替换明细（先软删旧明细）；有字段变更时发布编辑事件。
     *
     * @param command 批次内一条，须含申请主键
     * @throws BusinessException 非草稿可编辑或参数非法时
     */
    public void modifyServiceRequestDraft(ModifyServiceRequestDraftCommand command) {
        List<ModifyServiceRequestDraftCommand.ModifyServiceRequestDraftItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "修改服务申请草稿一次仅允许提交一条记录");
        }

        ModifyServiceRequestDraftCommand.ModifyServiceRequestDraftItemCommand item = items.get(0);
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "修改服务申请草稿时 id 不能为空");
        }

        ServiceRequest request = this.requireServiceRequest(item.getId());
        request.assertDraftEditable();

        List<String> changedFields = new ArrayList<>();

        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getQuantity() != null) {
            if (request.getQuantity() == null || !item.getQuantity().equals(request.getQuantity())) {
                changedFields.add(FieldNameConstants.QUANTITY);
            }
            request.setQuantity(item.getQuantity());
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getUnitCode() != null) {
            if (!item.getUnitCode().equals(request.getUnitCode())) {
                changedFields.add(FieldNameConstants.UNIT_CODE);
            }
            request.setUnitCode(item.getUnitCode());
        }
        // 临嘱可更新计划执行次数；长嘱传空不覆盖。
        if (item.getExecutionCount() != null) {
            if (!item.getExecutionCount().equals(request.getExecutionCount())) {
                changedFields.add(FieldNameConstants.EXECUTION_COUNT);
            }
            request.setExecutionCount(item.getExecutionCount());
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getCategoryEnum() != null) {
            if (!item.getCategoryEnum().equals(request.getCategoryEnum())) {
                changedFields.add(FieldNameConstants.CATEGORY_ENUM);
            }
            request.setCategoryEnum(item.getCategoryEnum());
        }
        // 优先级：非 null 覆盖；空串清空为非急（与 rateCode 空串清空口径一致）
        if (item.getPriorityEnum() != null) {
            String normalizedPriority = this.normalizePriorityEnum(item.getPriorityEnum());
            if (!Objects.equals(normalizedPriority, request.getPriorityEnum())) {
                changedFields.add(FieldNameConstants.PRIORITY_ENUM);
            }
            request.setPriorityEnum(normalizedPriority);
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getTherapyEnum() != null) {
            if (!item.getTherapyEnum().equals(request.getTherapyEnum())) {
                changedFields.add(FieldNameConstants.THERAPY_ENUM);
            }
            request.setTherapyEnum(item.getTherapyEnum());
        }
        if (item.getRateCode() != null) {
            String therapyForRate;
            if (item.getTherapyEnum() != null) {
                therapyForRate = item.getTherapyEnum();
            } else {
                therapyForRate = request.getTherapyEnum();
            }
            String normalizedRate = this.resolveRateCodeForTherapy(therapyForRate, item.getRateCode());
            if (!Objects.equals(normalizedRate, request.getRateCode())) {
                changedFields.add(FieldNameConstants.RATE_CODE);
            }
            request.setRateCode(normalizedRate);
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getRequesterId() != null) {
            if (!item.getRequesterId().equals(request.getRequesterId())) {
                changedFields.add(FieldNameConstants.REQUESTER_ID);
            }
            request.setRequesterId(item.getRequesterId());
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getReasonText() != null) {
            if (!item.getReasonText().equals(request.getReasonText())) {
                changedFields.add(FieldNameConstants.REASON_TEXT);
            }
            request.setReasonText(item.getReasonText());
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getPerformerId() != null) {
            if (!item.getPerformerId().equals(request.getPerformerId())) {
                changedFields.add(FieldNameConstants.PERFORMER_ID);
            }
            request.setPerformerId(item.getPerformerId());
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getLocationId() != null) {
            if (!item.getLocationId().equals(request.getLocationId())) {
                changedFields.add(FieldNameConstants.LOCATION_ID);
            }
            request.setLocationId(item.getLocationId());
        }
        // 执行科：显式传入按禁医院根回落；未传时对库内院名自愈为开立科
        Long orgCandidateForResolve = item.getOrgId();
        if (orgCandidateForResolve == null) {
            orgCandidateForResolve = request.getOrgId();
        }
        Long resolvedPerformOrgId = this.resolveWritablePerformOrgId(
            orgCandidateForResolve, request.getEncounterId());
        if (!Objects.equals(resolvedPerformOrgId, request.getOrgId())) {
            changedFields.add(FieldNameConstants.ORG_ID);
            request.setOrgId(resolvedPerformOrgId);
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getRemark() != null) {
            if (!item.getRemark().equals(request.getRemark())) {
                changedFields.add(FieldNameConstants.REMARK);
            }
            request.setRemark(item.getRemark());
        }
        // 排序号变更时记入变更摘要，供草稿编辑事件投影
        if (item.getSortNumber() != null && !Objects.equals(item.getSortNumber(), request.getSortNumber())) {
            changedFields.add(FieldNameConstants.SORT_NUMBER);
            request.setSortNumber(item.getSortNumber());
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getEntrustContent() != null) {
            if (!item.getEntrustContent().equals(request.getEntrustContent())) {
                changedFields.add(FieldNameConstants.ENTRUST_CONTENT);
            }
            request.setEntrustContent(item.getEntrustContent());
        }
        // 嘱托细分类型：非 null 覆盖（空串清空）；非嘱托行强制清空
        if (item.getEntrustTypeEnum() != null) {
            String normalizedType = this.normalizeEntrustTypeForCategory(
                request.getCategoryEnum(), item.getEntrustTypeEnum());
            if (!Objects.equals(normalizedType, request.getEntrustTypeEnum())) {
                changedFields.add(FieldNameConstants.ENTRUST_TYPE_ENUM);
            }
            request.setEntrustTypeEnum(normalizedType);
            // 嘱托行切出手术类型：清麻醉横表，避免筛选身份与麻醉字段漂移
            if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST.equals(request.getCategoryEnum())
                && !EntrustTypeConstants.SURGERY.equals(normalizedType)) {
                request.setAnesthesiaMethodCode(null);
                request.setAnesthetistId(null);
            }
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getOccurrenceStartTime() != null) {
            if (!item.getOccurrenceStartTime().equals(request.getOccurrenceStartTime())) {
                changedFields.add(FieldNameConstants.OCCURRENCE_START_TIME);
            }
            request.setOccurrenceStartTime(item.getOccurrenceStartTime());
        }
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getOccurrenceEndTime() != null) {
            if (!item.getOccurrenceEndTime().equals(request.getOccurrenceEndTime())) {
                changedFields.add(FieldNameConstants.OCCURRENCE_END_TIME);
            }
            request.setOccurrenceEndTime(item.getOccurrenceEndTime());
        }
        // 手术/麻醉申请横表：命令非空字段覆盖写
        this.applySurgeryPlanFieldsOnModify(request, item);
        // 就诊诊断有序 ids 串 绑定与药品医嘱一致，仅当命令显式传入且值变化时落库并记入变更摘要。
        if (item.getEncounterDiagnosisIds() != null
            && !Objects.equals(item.getEncounterDiagnosisIds(), request.getEncounterDiagnosisIds())) {
            // 前置校验：改绑时同口径门禁
            encounterQueryService.assertBindableEncounterDiagnosisIds(
                request.getEncounterId(), item.getEncounterDiagnosisIds());
            request.setEncounterDiagnosisIds(item.getEncounterDiagnosisIds());
            changedFields.add(FieldNameConstants.ENCOUNTER_DIAGNOSIS_IDS);
        }
        // 费用性质：命令显式传入且与存量不同时覆盖 contract_id
        if (item.getContractId() != null && !Objects.equals(item.getContractId(), request.getContractId())) {
            request.setContractId(item.getContractId());
            changedFields.add(FieldNameConstants.CONTRACT_ID);
        }

        // 前置：护理级别须长期（修改自身时不重复校验并发）
        this.assertNursingLevelOrderRules(request, request.getId(), false);
        request.assertDraftCreatable();

        serviceRequestRepository.save(request);

        // 全量明细对齐：命令携带子表时替换既有明细行
        if (item.getDetailItems() != null) {
            List<ServiceRequestDetail> existed = serviceRequestDetailRepository.findByServiceReqId(request.getId());
            for (ServiceRequestDetail detail : existed) {
                detail.setIsDeleted(Boolean.TRUE);
            }
            // 先软删既有明细，再按命令整批重插
            if (!existed.isEmpty()) {
                serviceRequestDetailRepository.saveAll(existed);
            }
            List<ServiceRequestDetail> details = this.buildDetails(request.getId(), item.getDetailItems());
            // 持久化：子表/集合非空时须先落库再发事件
            if (!details.isEmpty()) {
                serviceRequestDetailRepository.saveAll(details);
            }
        }

        domainEventPublisher.publish(new ServiceRequestDraftEditedEvent(
            request.getId(), String.join(",", changedFields)));
    }

    /**
     * 软删草稿主档及全部明细并发布删除事件。
     *
     * @param command 批次内一条，须含申请主键
     * @throws BusinessException 不可删除或不存在时
     */
    public void removeServiceRequestDraft(RemoveServiceRequestDraftCommand command) {
        List<RemoveServiceRequestDraftCommand.RemoveServiceRequestDraftItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "删除服务申请草稿一次仅允许提交一条记录");
        }
        RemoveServiceRequestDraftCommand.RemoveServiceRequestDraftItemCommand item = items.get(0);
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "删除服务申请草稿时 id 不能为空");
        }

        ServiceRequest request = this.requireServiceRequest(item.getId());
        request.assertDraftRemovable();

        // BR-SRQ-004：主档与明细同事务清理。此处采用软删主档与明细。
        request.setIsDeleted(Boolean.TRUE);
        List<ServiceRequestDetail> details = serviceRequestDetailRepository.findByServiceReqId(request.getId());
        for (ServiceRequestDetail detail : details) {
            detail.setIsDeleted(Boolean.TRUE);
        }

        serviceRequestRepository.save(request);
        // 持久化：明细子表非空时先落库再发事件
        if (!details.isEmpty()) {
            serviceRequestDetailRepository.saveAll(details);
        }

        domainEventPublisher.publish(new ServiceRequestDraftRemovedEvent(request.getId(), request.getEncounterId()));
    }

    /**
     * 签发：草稿转生效，写入签发信息与时间，发布签发事件。
     *
     * @param command 批次内一条，须含 id、signerId 等
     * @throws BusinessException 不可签发或参数缺失时
     */
    public void signServiceRequest(SignServiceRequestCommand command) {
        List<SignServiceRequestCommand.SignServiceRequestItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "签发服务申请一次仅允许提交一条记录");
        }

        SignServiceRequestCommand.SignServiceRequestItemCommand item = items.get(0);
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "签发服务申请时 id 不能为空");
        }
        // 必填入参缺失时拒绝继续，避免写脏数据
        if (item.getSignerId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "签发服务申请时 signerId 不能为空");
        }

        ServiceRequest request = this.requireServiceRequest(item.getId());
        // 前置：签发护理级别时同就诊不得存在其它有效护理级别医嘱
        this.assertNursingLevelOrderRules(request, request.getId(), true);
        request.assertSignable();

        // 签发时间写 req_authored_time（不覆盖 req_opened_time）；未传则取当前时刻。
        if (item.getSignTime() == null) {
            request.setReqAuthoredTime(LocalDateTime.now());
        } else {
            request.setReqAuthoredTime(item.getSignTime());
        }
        request.draftToActive();
        serviceRequestRepository.save(request);

        // Pub：载荷携带 save 后 status_enum，供 OrderInfo 投影 ACTIVE 供护士站待校对列表查询。
        // BR-SRQ-013：草稿保存不得触发跨系统发送；签发事件作为后置编排锚点。
        domainEventPublisher.publish(new ServiceRequestSignedEvent(
            request.getId(), request.getCategoryEnum(), request.getStatusEnum()));
    }

    /**
     * 签退：生效申请退回草稿，发布撤回事件。
     *
     * <p>已是草稿时幂等返回（同批勾选皮试药+companion 时，药联动签退后显式目标再触达不再报错）。</p>
     *
     * @param command 批次内一条，须含 id
     * @throws BusinessException 不可撤回时（非草稿且非已发送）
     */
    public void withdrawSignedServiceRequest(WithdrawSignedServiceRequestCommand command) {
        List<WithdrawSignedServiceRequestCommand.WithdrawSignedServiceRequestItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "签退服务申请一次仅允许提交一条记录");
        }
        WithdrawSignedServiceRequestCommand.WithdrawSignedServiceRequestItemCommand item = items.get(0);
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "签退服务申请时 id 不能为空");
        }

        ServiceRequest request = this.requireServiceRequest(item.getId());
        // 幂等：已退回草稿视为签退完成，避免皮试联动+同批显式勾选二次签退
        if (RequestStatus.DRAFT.getCode().equals(request.getStatusEnum())) {
            return;
        }
        request.assertWithdrawable();

        request.activeToDraft();
        serviceRequestRepository.save(request);
        domainEventPublisher.publish(new ServiceRequestWithdrawnEvent(request.getId()));
    }

    /**
     * 校对核销：生效转已校对（VERIFIED），记录核对人与时间，发布校对事件。
     *
     * @param command 批次内一条，须含 id 与 performerCheckId
     * @throws BusinessException 不可校对时
     */
    public void verifyServiceRequest(VerifyServiceRequestCommand command) {
        List<VerifyServiceRequestCommand.VerifyServiceRequestItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "校对服务申请一次仅允许提交一条记录");
        }
        VerifyServiceRequestCommand.VerifyServiceRequestItemCommand item = items.get(0);
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "校对服务申请时 id 不能为空");
        }
        // 必填入参缺失时拒绝继续，避免写脏数据
        if (item.getPerformerCheckId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "校对服务申请时 performerCheckId 不能为空");
        }

        ServiceRequest request = this.requireServiceRequest(item.getId());
        request.assertVerifiable();

        request.setPerformerCheckId(item.getPerformerCheckId());
        // 核销时间未传则默认为当前系统时间。
        if (item.getCheckTime() == null) {
            request.setCheckTime(LocalDateTime.now());
        } else {
            request.setCheckTime(item.getCheckTime());
        }
        request.activeToVerified();
        serviceRequestRepository.save(request);
        domainEventPublisher.publish(new ServiceRequestVerifiedEvent(
            request.getId(), request.getPerformerCheckId(), request.getStatusEnum()));
    }

    /**
     * 门诊收费完成：已发送 → 已完成（COMPLETED），核对人记为收银操作人；与住院校对 VERIFIED 分离。
     *
     * @param serviceRequestId 服务申请主键
     * @param operatorId       收费操作人，写入 performerCheckId
     */
    public void completeServiceRequestAfterOutpatientCharge(Long serviceRequestId, Long operatorId) {
        ServiceRequest request = this.requireServiceRequest(serviceRequestId);
        if (RequestStatus.COMPLETED.getCode().equals(request.getStatusEnum())) {
            return;
        }
        request.ensureCompletableAfterOutpatientCharge();
        request.setPerformerCheckId(operatorId);
        request.setCheckTime(LocalDateTime.now());
        request.activeToCompleted();
        serviceRequestRepository.save(request);
        domainEventPublisher.publish(new ServiceRequestVerifiedEvent(
            request.getId(), request.getPerformerCheckId(), request.getStatusEnum()));
    }

    /**
     * 退回草稿：由生效或完成态回到草稿，发布退回事件。
     *
     * @param command 批次内一条，须含 id
     * @throws BusinessException 不可退回时
     */
    public void rejectServiceRequestToDraft(RejectServiceRequestToDraftCommand command) {
        List<RejectServiceRequestToDraftCommand.RejectServiceRequestToDraftItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "退回草稿一次仅允许提交一条记录");
        }
        RejectServiceRequestToDraftCommand.RejectServiceRequestToDraftItemCommand item = items.get(0);
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "退回草稿时 id 不能为空");
        }

        ServiceRequest request = this.requireServiceRequest(item.getId());
        request.assertRejectable();
        if (command.getPerformerCheckId() != null) {
            request.setPerformerCheckId(command.getPerformerCheckId());
        }
        if (command.getCheckTime() != null) {
            request.setCheckTime(command.getCheckTime());
        } else {
            request.setCheckTime(LocalDateTime.now());
        }
        request.activeOrCompletedToDraft();
        serviceRequestRepository.save(request);
        domainEventPublisher.publish(new ServiceRequestRejectedToDraftEvent(request.getId(), request.getStatusEnum()));
    }

    /**
     * 停嘱校对：仅写 {@code stop_performer_check_id}/{@code stop_check_time}，状态仍为 STOPPED。
     *
     * @param command 停嘱校对命令
     * @throws BusinessException 不可停嘱校对时
     */
    public void verifyStopServiceRequest(VerifyStopServiceRequestCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "停嘱校对时 id 不能为空");
        }
        if (command.getStopPerformerCheckId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "停嘱校对时 stopPerformerCheckId 不能为空");
        }
        // 加载：按主键取诊疗申请聚合根。
        ServiceRequest request = this.requireServiceRequest(command.getId());
        LocalDateTime stopCheckTime = command.getStopCheckTime();
        // 校对时刻未传则取当前系统时间。
        if (stopCheckTime == null) {
            stopCheckTime = LocalDateTime.now();
        }
        // 状态迁移：仅写停嘱校对痕迹，不改 STOPPED。
        request.markStopChecked(command.getStopPerformerCheckId(), stopCheckTime);
        // 持久化：痕迹落库供待校列表与取消停嘱门禁读取。
        serviceRequestRepository.save(request);
    }

    /**
     * 取消停嘱校对：清空停嘱校对痕迹，状态仍为 STOPPED（逆流程解锁医生取消停嘱）。
     *
     * @param command 取消停嘱校对命令
     * @throws BusinessException 不可取消停嘱校对时
     */
    public void cancelVerifyStopServiceRequest(CancelVerifyStopServiceRequestCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "取消停嘱校对时 id 不能为空");
        }
        // 加载：按主键取诊疗申请聚合根。
        ServiceRequest request = this.requireServiceRequest(command.getId());
        // 状态迁移：清空停嘱校对人/时间，不改 STOPPED。
        request.clearStopChecked();
        // 持久化：清空后医生取消停嘱门禁可通过。
        serviceRequestRepository.save(request);
    }

    /**
     * 停嘱：写入停嘱时间并置为已停止，发布停止事件。
     *
     * @param command 批次内一条，须含 id；stopTime 可空则取当前时间
     * @throws BusinessException 不可停嘱时
     */
    public void stopServiceRequest(StopServiceRequestCommand command) {
        List<StopServiceRequestCommand.StopServiceRequestItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "停嘱一次仅允许提交一条记录");
        }
        StopServiceRequestCommand.StopServiceRequestItemCommand item = items.get(0);
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "停嘱时 id 不能为空");
        }

        ServiceRequest request = this.requireServiceRequest(item.getId());
        request.assertStoppable();

        // 停嘱时间写 stop_time（不占用计划结束 occurrence_end_time）；未传则取当前时刻。
        LocalDateTime stopTime;
        if (item.getStopTime() == null) {
            stopTime = LocalDateTime.now();
        } else {
            stopTime = item.getStopTime();
        }
        // 状态迁移：STOPPED + stop_time + stopper_id（批次命令操作人）。
        request.toStopped(stopTime, command.getOperatorId());
        serviceRequestRepository.save(request);
        domainEventPublisher.publish(new ServiceRequestStoppedEvent(request.getId(), stopTime, request.getStatusEnum()));
    }

    /**
     * 取消停嘱：恢复长期诊疗申请为已校对或已发送，并清空停嘱时间与停嘱人（IF-IP-DOR-25 / BR-SRQ-016a）。
     *
     * @param command 取消停嘱命令，须含 id
     * @throws BusinessException 命令为空、非长期或非 STOPPED 时
     */
    public void cancelStopServiceRequest(CancelStopServiceRequestCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "取消停嘱时 id 不能为空");
        }
        // 加载：按主键取诊疗申请聚合根。
        ServiceRequest request = this.requireServiceRequest(command.getId());
        // 前置校验：须为长期且当前 STOPPED。
        request.assertCancelStopAllowed();
        // 状态迁移：performer_check_id 非空→VERIFIED，否则→ACTIVE，并清空 stop_time/stopper_id。
        request.fromStopped();
        // 持久化：先落库再发事件，避免投影读到旧态。
        serviceRequestRepository.save(request);
        domainEventPublisher.publish(new ServiceRequestStopCancelledEvent(request.getId(), request.getStatusEnum()));
    }

    /**
     * 改服务申请开立或停嘱时间；禁止改签发；不改开立人/停嘱人（IF-IP-DOR-26 / BR-SRQ-016b）。
     *
     * @param command 改时命令（id、timeKind、newTime）
     * @throws BusinessException 种类非法、非已停嘱改停嘱、新时间为空时
     */
    public void changeServiceRequestBusinessTime(ChangeServiceRequestBusinessTimeCommand command) {
        if (command == null || command.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "改业务时间时 id 不能为空");
        }
        // 加载：按主键取诊疗申请聚合根。
        ServiceRequest request = this.requireServiceRequest(command.getId());
        // 状态迁移：仅写开立或停嘱列。
        request.changeBusinessTime(command.getTimeKind(), command.getNewTime());
        // 持久化：列更新后供读侧刷新。
        serviceRequestRepository.save(request);
    }

    /**
     * 结算后嘱托改错：废旧开新（IF-IP-DOR-29 / BR-SRQ-016e）。
     *
     * <p>新建嘱托终态行（校对/可选停嘱校对时间轴对齐新开立/停嘱）；旧嘱写
     * {@code correction_of_id}=新嘱 id（不软删）。执行记录由应用层软删旧单并挂新执行。</p>
     *
     * @param command 改错命令（旧 id、operatorId、正文、开立时间、可选停嘱时间）
     * @return 新嘱主键
     * @throws BusinessException 非嘱托、非开立人、已改过错或入参非法时
     */
    public Long correctSettledEntrustAdvice(CorrectSettledEntrustAdviceCommand command) {
        // 前置校验：命令与旧嘱主键必填
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "嘱托改错时 id 不能为空");
        }
        String content = StringUtils.trimToNull(command.getEntrustContent());
        // Gate：正文真源非空
        if (content == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "嘱托内容不能为空");
        }
        // Gate：开立时间必填（打印/校对主轴）
        if (command.getNewOpenedTime() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "改错开立时间不能为空");
        }
        // 加载：旧嘱并断言可作改错源
        ServiceRequest source = this.requireServiceRequest(command.getId());
        source.assertSettledEntrustCorrectionSource(command.getOperatorId());
        // Gate：本条若已被别人的 correction_of_id 指向=改错产物，禁止 A→B→C
        if (serviceRequestRepository.existsByCorrectionOfIdAndIsDeletedFalse(source.getId())) {
            throw new BusinessException(
                DoctorStationAdviceConstants.EX_IP_ORD_312,
                DoctorStationAdviceConstants.MSG_SETTLED_ENTRUST_CORRECTION_IS_SUCCESSOR);
        }
        LocalDateTime newOpened = command.getNewOpenedTime();
        LocalDateTime newStop = command.getNewStopTime();
        // Gate：传停嘱时间时须长期且源嘱已停嘱（临时无停嘱轴）
        if (newStop != null) {
            if (!TherapyType.LONG_TERM.getCode().equals(source.getTherapyEnum())) {
                throw new BusinessException(
                    DoctorStationAdviceConstants.EX_IP_ORD_312,
                    DoctorStationAdviceConstants.MSG_SETTLED_ENTRUST_CORRECTION_STOP_NOT_ALLOWED);
            }
            boolean sourceStopped = RequestStatus.STOPPED.getCode().equals(source.getStatusEnum())
                || source.getStopTime() != null;
            if (!sourceStopped) {
                throw new BusinessException(
                    DoctorStationAdviceConstants.EX_IP_ORD_312,
                    DoctorStationAdviceConstants.MSG_SETTLED_ENTRUST_CORRECTION_STOP_NOT_ALLOWED);
            }
        }
        // 组装：克隆可对齐字段；正文/时间/频次用改错入参；类型仍拷旧嘱；术前嘱托 based_on 原样拷贝
        ServiceRequest successor = this.buildSettledEntrustCorrectionSuccessor(
            source,
            content,
            newOpened,
            newStop,
            command.getOperatorId(),
            command.getRateCode());
        ServiceRequest savedSuccessor = serviceRequestRepository.save(successor);
        // 明细：未软删子行拷到新嘱，保持申请单结构
        this.copyUndeletedServiceRequestDetails(source.getId(), savedSuccessor.getId());
        // 旧嘱：写 correction_of_id=新嘱（不软删；读侧 IS NULL 过滤）
        source.markCorrectedBySuccessor(savedSuccessor.getId());
        serviceRequestRepository.save(source);
        return savedSuccessor.getId();
    }

    /**
     * 组装结算后嘱托改错新嘱：已校对终态，可选已停嘱+停嘱校对；人沿用旧嘱。
     *
     * @param source     旧嘱
     * @param content    改错正文
     * @param newOpened  新开立/校对时间
     * @param newStop    新停嘱时间；null 表示新嘱不停嘱
     * @param operatorId 操作人（审计；开立人仍用源 requester）
     * @param rateCode   改错频次；空则沿用旧嘱
     * @return 未持久化新实体
     */
    private ServiceRequest buildSettledEntrustCorrectionSuccessor(
        ServiceRequest source,
        String content,
        LocalDateTime newOpened,
        LocalDateTime newStop,
        Long operatorId,
        String rateCode
    ) {
        ServiceRequest successor = new ServiceRequest();
        successor.setIsDeleted(Boolean.FALSE);
        successor.setEncounterId(source.getEncounterId());
        successor.setPatientId(source.getPatientId());
        successor.setActivityId(source.getActivityId());
        successor.setQuantity(source.getQuantity());
        successor.setUnitCode(source.getUnitCode());
        successor.setExecutionCount(source.getExecutionCount());
        successor.setCategoryEnum(source.getCategoryEnum());
        successor.setTherapyEnum(source.getTherapyEnum());
        successor.setPriorityEnum(source.getPriorityEnum());
        // 频次可改；空入参沿用旧嘱；嘱托类型始终拷旧（禁止改错改类型）
        String resolvedRate = StringUtils.trimToNull(rateCode);
        if (resolvedRate == null) {
            resolvedRate = source.getRateCode();
        }
        successor.setRateCode(resolvedRate);
        successor.setIntentEnum(source.getIntentEnum());
        successor.setGenerateSourceEnum(source.getGenerateSourceEnum());
        successor.setSortNumber(source.getSortNumber());
        successor.setRemark(source.getRemark());
        successor.setEntrustContent(content);
        successor.setEntrustTypeEnum(source.getEntrustTypeEnum());
        successor.setOrgId(source.getOrgId());
        successor.setLocationId(source.getLocationId());
        successor.setContractId(source.getContractId());
        successor.setEncounterDiagnosisIds(source.getEncounterDiagnosisIds());
        successor.setPerformFlag(source.getPerformFlag());
        // 开立人/签发人痕迹：开立人沿用旧嘱；签发时刻对齐新开立（结算后改错不改开立人）
        successor.setRequesterId(source.getRequesterId());
        successor.setReqOpenedTime(newOpened);
        successor.setReqAuthoredTime(newOpened);
        // 术前嘱托等：based_on 原样拷贝（改错链不占 based_on）
        successor.setBasedOnTable(source.getBasedOnTable());
        successor.setBasedOnId(source.getBasedOnId());
        successor.setParentId(source.getParentId());
        successor.setPrescriptionNo(source.getPrescriptionNo());
        successor.setMainProcedureFlag(source.getMainProcedureFlag());
        successor.setProcedureLevelCode(source.getProcedureLevelCode());
        successor.setIncisionTypeCode(source.getIncisionTypeCode());
        successor.setAnesthesiaMethodCode(source.getAnesthesiaMethodCode());
        successor.setProcedureTime(source.getProcedureTime());
        successor.setSurgeonId(source.getSurgeonId());
        successor.setFirstAssistantId(source.getFirstAssistantId());
        successor.setSecondAssistantId(source.getSecondAssistantId());
        successor.setNurseId(source.getNurseId());
        successor.setAnesthetistId(source.getAnesthetistId());
        successor.setNestedAnesthesiaPrescriptionNo(source.getNestedAnesthesiaPrescriptionNo());
        successor.setProcedureDefinitionId(source.getProcedureDefinitionId());
        successor.setBusNo(businessSequenceService.getSeqByDay(
            AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        // 开嘱校对：人沿用旧校对人（无则操作人兜底）；时=新开立
        successor.initVerified();
        Long checkId = source.getPerformerCheckId();
        if (checkId == null) {
            checkId = operatorId;
        }
        successor.setPerformerCheckId(checkId);
        successor.setCheckTime(newOpened);
        // 停嘱：有新停嘱时刻则落 STOPPED + 停嘱人/停嘱校对（人沿用旧，时=新停嘱）
        if (newStop != null) {
            Long stopperId = source.getStopperId();
            if (stopperId == null) {
                stopperId = source.getRequesterId();
            }
            successor.toStopped(newStop, stopperId);
            Long stopCheckId = source.getStopPerformerCheckId();
            if (stopCheckId == null) {
                stopCheckId = checkId;
            }
            successor.markStopChecked(stopCheckId, newStop);
        }
        successor.assertDraftCreatable();
        return successor;
    }

    /**
     * 将源嘱未软删明细拷到新嘱。
     *
     * @param sourceRequestId 旧嘱主键
     * @param newRequestId    新嘱主键
     */
    private void copyUndeletedServiceRequestDetails(Long sourceRequestId, Long newRequestId) {
        List<ServiceRequestDetail> sourceDetails =
            serviceRequestDetailRepository.findByServiceReqId(sourceRequestId);
        List<ServiceRequestDetail> newDetails = new ArrayList<>();
        for (ServiceRequestDetail row : sourceDetails) {
            // 已软删明细不拷，避免脏子行进新嘱
            if (Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            ServiceRequestDetail copy = new ServiceRequestDetail();
            copy.setServiceReqId(newRequestId);
            copy.setTargetTable(row.getTargetTable());
            copy.setTargetId(row.getTargetId());
            copy.setRemark(row.getRemark());
            copy.setIsDeleted(Boolean.FALSE);
            copy.assertPersistable();
            newDetails.add(copy);
        }
        if (!newDetails.isEmpty()) {
            serviceRequestDetailRepository.saveAll(newDetails);
        }
    }

    /**
     * 门诊退费申请撤销：软删未完结负向退诊疗申请（须含 {@code refund_service_id}），主档与明细同事务软删。
     *
     * @param command 负向申请主键集合与操作人
     */
    public void voidOpenRefundServiceOrder(VoidOpenRefundServiceOrderCommand command) {
        // 前置校验：命令与主键集合不可空时方进入写路径。
        if (command == null || command.getRefundRequestIds() == null || command.getRefundRequestIds().isEmpty()) {
            return;
        }
        List<ServiceRequest> toSaveRequests = new ArrayList<>();
        List<ServiceRequestDetail> toSaveDetails = new ArrayList<>();
        // 加载/组装：按主键装载负向退诊疗申请并断言退诊疗链字段。
        for (Long refundRequestId : command.getRefundRequestIds()) {
            ServiceRequest request = this.requireServiceRequest(refundRequestId);
            // Gate：必须是负向退诊疗单。
            request.ensureOpenRefundServiceOrderForVoid();
            // 业务：已软删主档跳过，避免重复写审计。
            if (Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            // Cmd：软删负向主档。
            request.markDeleted(command.getOperatorId());
            toSaveRequests.add(request);
            List<ServiceRequestDetail> details = serviceRequestDetailRepository.findByServiceReqId(request.getId());
            for (ServiceRequestDetail detail : details) {
                // 业务：明细随主档软删，防止孤儿明细参与读侧。
                if (Boolean.TRUE.equals(detail.getIsDeleted())) {
                    continue;
                }
                detail.setIsDeleted(Boolean.TRUE);
                toSaveDetails.add(detail);
            }
        }
        // 持久化：先主档后明细；无独立撤销事件（读侧依赖软删过滤）。
        if (!toSaveRequests.isEmpty()) {
            serviceRequestRepository.saveAll(toSaveRequests);
        }
        if (!toSaveDetails.isEmpty()) {
            serviceRequestDetailRepository.saveAll(toSaveDetails);
        }
    }

    /**
     * 门诊代煎费退款完成后：软删因申请退费而停嘱的代煎 companion 服务申请。
     *
     * <p>与 {@link #removeServiceRequestDraft} 分工：停嘱态不可回草稿再删；本方法仅允许 {@code STOPPED}
     * 主档软删，避免医生站「有效代煎 companion」残留挡住再补充。</p>
     *
     * @param command 停嘱 companion 主键集合与操作人
     */
    public void softDeleteStoppedServiceRequestAfterDecoctionRefunded(
        SoftDeleteStoppedServiceRequestAfterDecoctionRefundCommand command
    ) {
        // 前置校验：无主键时幂等返回，退费批可能不含代煎
        if (command == null || command.getServiceRequestIds() == null || command.getServiceRequestIds().isEmpty()) {
            return;
        }
        if (command.getOperatorId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "代煎退款后软删停嘱 companion 时操作人不能为空");
        }
        List<ServiceRequest> toSaveRequests = new ArrayList<>();
        List<ServiceRequestDetail> toSaveDetails = new ArrayList<>();
        // 加载/组装：按主键装载并断言 STOPPED
        for (Long serviceRequestId : command.getServiceRequestIds()) {
            if (serviceRequestId == null) {
                continue;
            }
            ServiceRequest request = this.requireServiceRequest(serviceRequestId);
            // Gate：必须是停嘱态代煎 companion（申请退费未完成路径）
            request.ensureStoppedForOutpatientDecoctionRefundSoftDelete();
            // 业务：已软删主档跳过，避免重复写审计
            if (Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            // Cmd：软删主档
            request.markDeleted(command.getOperatorId());
            toSaveRequests.add(request);
            List<ServiceRequestDetail> details = serviceRequestDetailRepository.findByServiceReqId(request.getId());
            for (ServiceRequestDetail detail : details) {
                // 业务：明细随主档软删，防止孤儿明细参与读侧
                if (Boolean.TRUE.equals(detail.getIsDeleted())) {
                    continue;
                }
                detail.setIsDeleted(Boolean.TRUE);
                toSaveDetails.add(detail);
            }
        }
        // 持久化：先主档后明细；读侧依赖软删过滤，无独立事件
        if (!toSaveRequests.isEmpty()) {
            serviceRequestRepository.saveAll(toSaveRequests);
        }
        if (!toSaveDetails.isEmpty()) {
            serviceRequestDetailRepository.saveAll(toSaveDetails);
        }
    }

    /**
     * 门诊退费申请撤销：恢复因申请而停嘱的诊疗服务申请（门诊临时单可用，不走长期取消停嘱门禁）。
     *
     * @param command 拟恢复的诊疗申请主键集合与操作人
     * @throws BusinessException 任一行非已停嘱时
     */
    public void resumeStoppedServiceRequestForOutpatientRefundRevoke(
        ResumeStoppedServiceRequestForOutpatientRefundRevokeCommand command
    ) {
        // 前置校验：命令与主键集合不可空。
        if (command == null || command.getServiceRequestIds() == null || command.getServiceRequestIds().isEmpty()) {
            return;
        }
        List<ServiceRequest> toSave = new ArrayList<>();
        // 加载/组装：按主键装载并断言 STOPPED 后恢复 ACTIVE/VERIFIED。
        for (Long serviceRequestId : command.getServiceRequestIds()) {
            ServiceRequest request = this.requireServiceRequest(serviceRequestId);
            // Gate：仅已停嘱可恢复；不校验长期/停嘱校对（与住院取消停嘱门禁解耦）。
            request.ensureStoppedForOutpatientRefundRevoke();
            // Cmd：清空停嘱轴并按开嘱校对痕迹恢复状态。
            request.fromStopped();
            toSave.add(request);
        }
        // 持久化：先落库再发取消停嘱事件，供医技队列投影对齐。
        if (toSave.isEmpty()) {
            return;
        }
        serviceRequestRepository.saveAll(toSave);
        for (ServiceRequest request : toSave) {
            domainEventPublisher.publish(new ServiceRequestStopCancelledEvent(request.getId(), request.getStatusEnum()));
        }
    }

    /**
     * 取消申请：写入取消原因并置为已取消，发布取消事件。
     *
     * @param command 批次内一条，须含 id 与取消原因
     * @throws BusinessException 不可取消时
     */
    public void cancelServiceRequest(CancelServiceRequestCommand command) {
        List<CancelServiceRequestCommand.CancelServiceRequestItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "取消一次仅允许提交一条记录");
        }
        CancelServiceRequestCommand.CancelServiceRequestItemCommand item = items.get(0);
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "取消时 id 不能为空");
        }

        ServiceRequest request = this.requireServiceRequest(item.getId());
        request.assertCancelable();
        request.setReasonText(item.getCancelReason());
        request.toCancelled();
        serviceRequestRepository.save(request);
        domainEventPublisher.publish(new ServiceRequestCancelledEvent(request.getId(), request.getReasonText()));
    }

    /**
     * 住院反结：逻辑删除医生开立出院医嘱（主档+明细），列表不再展示。
     *
     * <p>对齐 **AS-IP-FIN-004 BR-IP-RVS-007**：不清到 {@code CANCELLED}（避免医生站残留「已取消」行）；
     * 读侧按 {@code is_deleted} 过滤，无独立领域事件。医生须重新开立出院嘱。</p>
     *
     * @param command 出院嘱主键、操作人、可选审计原因
     * @throws BusinessException 非出院类/非医生开立/状态不允许/不存在时
     */
    public void softDeleteDischargeServiceRequestForReverseSettle(
        SoftDeleteDischargeServiceRequestForReverseSettleCommand command) {
        // Gate：命令与主键、操作人必填
        if (command == null || command.getServiceRequestId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "反结软删出院医嘱时 id 不能为空");
        }
        if (command.getOperatorId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "反结软删出院医嘱时操作人不能为空");
        }
        // Pre：装载并断言可软删口径
        ServiceRequest request = this.requireServiceRequest(command.getServiceRequestId());
        request.assertReverseSettleDischargeSoftDeletable();
        // Pre：审计原因写入 reason_text（软删后列表不可见，库内可追溯）
        if (!StringUtils.isEmpty(command.getAuditReason())) {
            request.setReasonText(command.getAuditReason().trim());
        }
        // Cmd：主档软删
        request.markDeleted(command.getOperatorId());
        List<ServiceRequestDetail> toSaveDetails = new ArrayList<>();
        List<ServiceRequestDetail> details =
            serviceRequestDetailRepository.findByServiceReqId(request.getId());
        for (ServiceRequestDetail detail : details) {
            // 已软删明细跳过，避免重复写
            if (Boolean.TRUE.equals(detail.getIsDeleted())) {
                continue;
            }
            detail.setIsDeleted(Boolean.TRUE);
            toSaveDetails.add(detail);
        }
        // 持久化：先主档后明细；读侧依赖软删过滤
        serviceRequestRepository.save(request);
        if (!toSaveDetails.isEmpty()) {
            serviceRequestDetailRepository.saveAll(toSaveDetails);
        }
    }

    /**
     * 申请退诊疗（创建负向服务申请单，对齐历史 与药/耗负向单口径）。
     *
     * @param command 退诊疗创建命令
     * @return 新建负向单标识
     */
    public Long createServiceOrderRefund(CreateServiceOrderRefundCommand command) {
        List<CreateServiceOrderRefundCommand.CreateServiceOrderRefundItemCommand> items = command.resolveItems();
        // Pre：写命令一次仅处理一条，防止批量误写。
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "申请退诊疗一次仅允许提交一条记录");
        }
        CreateServiceOrderRefundCommand.CreateServiceOrderRefundItemCommand item = items.get(0);
        if (item.getSourceRequestId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "申请退诊疗时 sourceRequestId 不能为空");
        }
        if (item.getRefundQuantity() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "申请退诊疗时 refundQuantity 不能为空");
        }
        if (item.getRefundQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "申请退诊疗时 refundQuantity 必须大于 0");
        }
        ServiceRequest source = this.requireServiceRequest(item.getSourceRequestId());
        this.assertServiceRequestRefundableForNegativeOrder(source);
        // Pre：原单本身已是负向退诊疗单时拒绝（不可对退单再退，EX-DRA-303）。
        if (source.getRefundServiceId() != null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "已申请退费，请勿重复申请");
        }
        // Pre：已有未完结负向单则幂等返回；本批多收费行共锚同一诊疗申请时不误拦。
        Long existingOpenId = this.findOpenRefundServiceOrderId(source.getId());
        if (existingOpenId != null) {
            return existingOpenId;
        }
        ServiceRequest refund = this.buildRefundServiceRequestFromSource(source, item.getRefundQuantity(), item.getReason());
        refund.setBusNo(businessSequenceService.getSeqByDay(
            AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        ServiceRequest saved = serviceRequestRepository.save(refund);
        List<ServiceRequestDetail> sourceDetails = serviceRequestDetailRepository.findByServiceReqId(source.getId());
        List<ServiceRequestDetail> newDetails = new ArrayList<>();
        for (ServiceRequestDetail row : sourceDetails) {
            if (Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            ServiceRequestDetail copy = new ServiceRequestDetail();
            copy.setServiceReqId(saved.getId());
            copy.setTargetTable(row.getTargetTable());
            copy.setTargetId(row.getTargetId());
            copy.setRemark(row.getRemark());
            copy.setIsDeleted(Boolean.FALSE);
            copy.assertPersistable();
            newDetails.add(copy);
        }
        if (!newDetails.isEmpty()) {
            serviceRequestDetailRepository.saveAll(newDetails);
        }
        domainEventPublisher.publish(new ServiceOrderRefundRequestedEvent(saved.getId(), source.getId()));
        return saved.getId();
    }

    /**
     * 开立住院转科申请草稿：校验同就诊无未完成转科/出院申请，分配 busNo 并发布创建事件。
     *
     * @param command 批次内一条，须含 encounterId、原因等
     * @return 新申请主键
     * @throws BusinessException 重复申请或参数非法时
     */
    public Long createTransferDepartmentRequest(CreateTransferDepartmentRequestCommand command) {
        List<CreateTransferDepartmentRequestCommand.CreateTransferDepartmentRequestItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "开立转科申请一次仅允许提交一条记录");
        }
        CreateTransferDepartmentRequestCommand.CreateTransferDepartmentRequestItemCommand item = items.get(0);
        // 必填入参缺失时拒绝继续，避免写脏数据
        if (item.getEncounterId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "开立转科申请时 encounterId 不能为空");
        }
        // 业务条件分支：见相邻判断的业务后果
        if (this.checkDuplicateTransferOrDischargeRequest(item.getEncounterId())) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "同一就诊存在未完成的转科/出院申请，禁止重复开立");
        }

        ServiceRequest request = new ServiceRequest();
        request.setEncounterId(item.getEncounterId());
        request.setCategoryEnum("32");
        request.setTherapyEnum(TherapyType.TEMPORARY.getCode());
        request.setGenerateSourceEnum(GenerateSource.DOCTOR_PRESCRIPTION.getCode());
        request.setReasonText(item.getReasonText());
        request.initDraft();
        request.setIsDeleted(Boolean.FALSE);
        // Pre：转科草稿开立时刻；签发后再写 req_authored_time。
        request.setReqOpenedTime(LocalDateTime.now());
        request.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        request.setQuantity(BigDecimal.ONE);
        request.setUnitCode(ChargeItemDmConstants.DEFAULT_QUANTITY_UNIT);
        request.setActivityId(0L);
        if (item.getPatientId() != null) {
            request.setPatientId(item.getPatientId());
        } else {
            request.setPatientId(0L);
        }
        request.setRequesterId(command.getOperatorId());

        ServiceRequest saved = serviceRequestRepository.save(request);
        domainEventPublisher.publish(new TransferDepartmentRequestCreatedEvent(saved.getId(), saved.getEncounterId()));
        return saved.getId();
    }

    /**
     * 开立出院申请草稿：同就诊转科/出院互斥校验，写入计划出院时间，发布创建事件。
     *
     * @param command 批次内一条，须含 encounterId、出院时间与原因
     * @return 新申请主键
     * @throws BusinessException 重复申请或参数非法时
     */
    public Long createDischargeRequest(CreateDischargeRequestCommand command) {
        List<CreateDischargeRequestCommand.CreateDischargeRequestItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "开立出院申请一次仅允许提交一条记录");
        }
        CreateDischargeRequestCommand.CreateDischargeRequestItemCommand item = items.get(0);
        // 必填入参缺失时拒绝继续，避免写脏数据
        if (item.getEncounterId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "开立出院申请时 encounterId 不能为空");
        }
        // 业务条件分支：见相邻判断的业务后果
        if (this.checkDuplicateTransferOrDischargeRequest(item.getEncounterId())) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "同一就诊存在未完成的转科/出院申请，禁止重复开立");
        }

        ServiceRequest request = new ServiceRequest();
        request.setEncounterId(item.getEncounterId());
        request.setCategoryEnum("34");
        request.setTherapyEnum(TherapyType.TEMPORARY.getCode());
        request.setGenerateSourceEnum(GenerateSource.DOCTOR_PRESCRIPTION.getCode());
        request.setReasonText(item.getReasonText());
        // Pre：计划出院为空则回落当前时刻，保证开立列与计划出院同源。
        LocalDateTime dischargeTime = item.getDischargeTime();
        if (dischargeTime == null) {
            dischargeTime = LocalDateTime.now();
        }
        request.setOccurrenceStartTime(dischargeTime);
        request.initDraft();
        request.setIsDeleted(Boolean.FALSE);
        // Pre：出院医嘱开立时间=计划出院时间（列表开立列/打印开嘱时间同源）；签发另写 req_authored_time，不覆盖本列。
        request.setReqOpenedTime(dischargeTime);
        request.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        request.setQuantity(BigDecimal.ONE);
        request.setUnitCode(ChargeItemDmConstants.DEFAULT_QUANTITY_UNIT);
        request.setActivityId(0L);
        if (item.getPatientId() != null) {
            request.setPatientId(item.getPatientId());
        } else {
            request.setPatientId(0L);
        }
        request.setRequesterId(command.getOperatorId());

        ServiceRequest saved = serviceRequestRepository.save(request);
        domainEventPublisher.publish(new DischargeRequestCreatedEvent(saved.getId(), saved.getEncounterId()));
        return saved.getId();
    }

    /**
     * 护理医嘱 upsert：同就诊同类别下非终态旧单停嘱后新建一条草稿并发布事件。
     *
     * @param command 批次内一条，须含 encounterId、categoryEnum 与内容 JSON
     * @return 新申请主键
     * @throws BusinessException 参数非法时
     */
    public Long upsertNursingOrder(UpsertNursingOrderCommand command) {
        List<UpsertNursingOrderCommand.UpsertNursingOrderItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "维护护理医嘱一次仅允许提交一条记录");
        }
        UpsertNursingOrderCommand.UpsertNursingOrderItemCommand item = items.get(0);
        // 必填入参缺失时拒绝继续，避免写脏数据
        if (item.getEncounterId() == null || item.getCategoryEnum() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "维护护理医嘱时 encounterId/categoryEnum 不能为空");
        }

        List<ServiceRequest> existed = serviceRequestRepository.findByEncounterIdAndCategoryEnumIn(
            item.getEncounterId(), List.of(String.valueOf(item.getCategoryEnum())));
        for (ServiceRequest request : existed) {
            // 换级：旧护理级别停嘱，写入 stop_time/stopper_id 后迁 STOPPED。
            if (request.getStatusEnum() != null && !RequestStatus.STOPPED.getCode().equals(request.getStatusEnum())) {
                request.toStopped(LocalDateTime.now(), command.getOperatorId());
            }
        }
        // 持久化：子表/集合非空时须先落库再发事件
        if (!existed.isEmpty()) {
            serviceRequestRepository.saveAll(existed);
        }

        ServiceRequest request = new ServiceRequest();
        request.setEncounterId(item.getEncounterId());
        request.setCategoryEnum(String.valueOf(item.getCategoryEnum()));
        request.setTherapyEnum("2");
        request.setContentJson(item.getContent());
        request.initDraft();
        request.setIsDeleted(Boolean.FALSE);
        // Pre：护理换级新建草稿的开立时刻。
        request.setReqOpenedTime(LocalDateTime.now());
        request.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        request.setQuantity(BigDecimal.ONE);
        request.setUnitCode("EA");
        request.setActivityId(0L);
        request.setPatientId(0L);
        request.setRequesterId(command.getOperatorId());

        ServiceRequest saved = serviceRequestRepository.save(request);
        domainEventPublisher.publish(new NursingOrderUpsertedEvent(saved.getId(), saved.getCategoryEnum()));
        return saved.getId();
    }

    /**
     * 由执行上下文派生「已完成」服务申请：基于 basedOn 计步生成 busNo，类别固定为执行衍生场景，发布执行创建事件。
     *
     * @param command 批次内一条，须含 basedOnTable/basedOnId 及就诊等活动上下文
     * @return 新申请主键
     * @throws BusinessException 参数非法或不可创建时
     */
    public Long createExecutedServiceRequest(CreateExecutedServiceRequestCommand command) {
        List<CreateExecutedServiceRequestCommand.CreateExecutedServiceRequestItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "创建执行完成申请一次仅允许提交一条记录");
        }
        CreateExecutedServiceRequestCommand.CreateExecutedServiceRequestItemCommand item = items.get(0);
        // 必填入参缺失时拒绝继续，避免写脏数据
        if (StringUtils.isEmpty(item.getBasedOnTable()) || item.getBasedOnId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "创建执行完成申请时 basedOnTable/basedOnId 不能为空");
        }
        ServiceRequest request = new ServiceRequest();
        request.setBasedOnTable(item.getBasedOnTable());
        request.setBasedOnId(item.getBasedOnId());
        request.setGenerateSourceEnum(item.getGenerateSourceEnum());
        request.setActivityId(item.getActivityId());
        request.setEncounterId(item.getEncounterId());
        // 患者标识未传时用 0 兜底（适用于非就诊场景的服务申请）。
        if (item.getPatientId() == null) {
            request.setPatientId(0L);
        } else {
            request.setPatientId(item.getPatientId());
        }
        // 申请人未指定时默认为当前操作人。
        if (item.getRequesterId() == null) {
            request.setRequesterId(command.getOperatorId());
        } else {
            request.setRequesterId(item.getRequesterId());
        }
        request.setBusNo(businessSequenceService.getSeqByDay(
            AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        request.initCompleted();
        request.setIsDeleted(Boolean.FALSE);
        // 执行派生直建完成态：开立与签发同落当前时刻。
        LocalDateTime executedAt = LocalDateTime.now();
        request.setReqOpenedTime(executedAt);
        request.setReqAuthoredTime(executedAt);
        // 数量/单位：绑定诊疗写路径回传护士手改量；未传时回落 1 / EA（兼容旧调用方）
        BigDecimal executedQuantity = item.getQuantity();
        if (executedQuantity == null || executedQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            executedQuantity = BigDecimal.ONE;
        }
        request.setQuantity(executedQuantity);
        String executedUnitCode = item.getUnitCode();
        if (StringUtils.isEmpty(executedUnitCode)) {
            executedUnitCode = "EA";
        }
        request.setUnitCode(executedUnitCode);
        request.setCategoryEnum("21");
        request.setTherapyEnum("2");
        request.assertExecutionDerivedCreatable();

        ServiceRequest saved = serviceRequestRepository.save(request);
        domainEventPublisher.publish(new ServiceRequestExecutedCreatedEvent(
            saved.getId(), saved.getBasedOnTable(), saved.getBasedOnId()));
        return saved.getId();
    }

    /**
     * 逻辑删除执行派生服务申请主档及明细（与 createExecutedServiceRequest 对称，AS-IP-NUR-012 BR-IP-CXL-013）。
     *
     * @param command 批次内多条，每条须含申请主键
     * @throws BusinessException 不可删除或不存在时
     */
    public void removeExecutedServiceRequest(RemoveExecutedServiceRequestCommand command) {
        List<RemoveExecutedServiceRequestCommand.Item> items = command.resolveItems();
        if (items.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "删除执行派生服务申请入参不能为空");
        }
        LinkedHashSet<Long> distinctIds = new LinkedHashSet<>();
        for (RemoveExecutedServiceRequestCommand.Item item : items) {
            if (item.getId() == null) {
                throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "删除执行派生服务申请时 id 不能为空");
            }
            distinctIds.add(item.getId());
        }
        List<Long> idList = new ArrayList<>(distinctIds);
        List<ServiceRequest> requests = serviceRequestRepository.findAllById(idList);
        Map<Long, ServiceRequest> requestMap = new HashMap<>();
        for (ServiceRequest request : requests) {
            requestMap.put(request.getId(), request);
        }
        List<ServiceRequest> toSaveRequests = new ArrayList<>();
        List<ServiceRequestDetail> toSaveDetails = new ArrayList<>();
        for (Long id : idList) {
            ServiceRequest request = requestMap.get(id);
            if (request == null) {
                throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_NOT_FOUND, "服务申请不存在");
            }
            request.assertExecutionDerivedRemovable();
            // 主档与明细同事务软删，与 removeServiceRequestDraft 口径一致。
            request.setIsDeleted(Boolean.TRUE);
            toSaveRequests.add(request);
            List<ServiceRequestDetail> details = serviceRequestDetailRepository.findByServiceReqId(request.getId());
            for (ServiceRequestDetail detail : details) {
                detail.setIsDeleted(Boolean.TRUE);
                toSaveDetails.add(detail);
            }
        }
        serviceRequestRepository.saveAll(toSaveRequests);
        if (!toSaveDetails.isEmpty()) {
            serviceRequestDetailRepository.saveAll(toSaveDetails);
        }
        for (ServiceRequest request : toSaveRequests) {
            domainEventPublisher.publish(new ServiceRequestExecutedRemovedEvent(
                request.getId(), request.getBasedOnTable(), request.getBasedOnId()));
        }
    }

    /**
     * 护士划价来源建单：批量置为生效态并分配 busNo，发布护士划价建单事件。
     *
     * <p>支持直接划价（无 {@code based_on_*}）与医嘱补费（须成对携带 {@code basedOnTable}/{@code basedOnId}）。</p>
     *
     * @param command 批次内多条，含就诊、患者、数量单位及可选父锚点
     * @return 新申请主键列表（顺序与入参一致）
     * @throws BusinessException 不变式失败或父锚点字段不成对时
     */
    public List<Long> createFromNursePricing(CreateFromNursePricingCommand command) {
        List<CreateFromNursePricingCommand.CreateFromNursePricingItemCommand> items = command.resolveItems();
        // 批量划价须至少一行，由应用层整批事务收口。
        if (items.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "护士划价建单至少须提交一条记录");
        }
        List<ServiceRequest> toSave = new ArrayList<>();
        for (CreateFromNursePricingCommand.CreateFromNursePricingItemCommand item : items) {
            boolean hasBasedOnTable = StringUtils.isNotEmpty(item.getBasedOnTable());
            boolean hasBasedOnId = item.getBasedOnId() != null;
            // 父锚点表名与主键须成对出现，避免半填导致追溯歧义。
            if (hasBasedOnTable != hasBasedOnId) {
                throw new BusinessException(
                    ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                    "护士划价建单时 basedOnTable 与 basedOnId 须同时为空或同时有值");
            }
            ServiceRequest request = new ServiceRequest();
            request.setEncounterId(item.getEncounterId());
            request.setPatientId(item.getPatientId());
            request.setActivityId(item.getActivityId());
            request.setQuantity(item.getQuantity());
            request.setUnitCode(item.getUnitCode());
            request.setRequesterId(item.getRequesterId());
            request.setGenerateSourceEnum(GenerateSource.NURSE_PRICING.getCode());
            if (hasBasedOnTable) {
                request.setBasedOnTable(item.getBasedOnTable());
                request.setBasedOnId(item.getBasedOnId());
            }
            request.setIsDeleted(Boolean.FALSE);
            request.setBusNo(businessSequenceService.getSeqByDay(
                AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
            request.setCategoryEnum("21");
            request.setTherapyEnum(TherapyType.TEMPORARY.getCode());
            // 护士划价直建已校对：开立与签发同落当前时刻。
            LocalDateTime pricedAt = LocalDateTime.now();
            request.setReqOpenedTime(pricedAt);
            request.setReqAuthoredTime(pricedAt);
            // 护士划价不经校对 Tab，创建即 VERIFIED，避免计入待校对统计（BR-IP-NUR-004）。
            request.initVerified();
            request.setPerformerCheckId(command.getOperatorId());
            request.setCheckTime(pricedAt);
            request.assertDraftCreatable();
            toSave.add(request);
        }
        List<ServiceRequest> saved = serviceRequestRepository.saveAll(toSave);
        List<Long> ids = new ArrayList<>();
        for (ServiceRequest row : saved) {
            ids.add(row.getId());
            domainEventPublisher.publish(new NursePricingServiceRequestCreatedEvent(
                row.getId(),
                row.getEncounterId(),
                row.getPatientId(),
                row.getActivityId(),
                row.getQuantity(),
                row.getUnitCode(),
                row.getBasedOnTable(),
                row.getBasedOnId(),
                row.getStatusEnum()));
        }
        return ids;
    }

    /**
     * 医技划价批量创建已校对诊疗服务申请（AS-MT-CHG-001；DM-WKF-004）。
     *
     * <p>与 {@link #createFromNursePricing} 同构：创建即 {@code VERIFIED}、临时疗程、不写 sign_code；
     * {@code generate_source_enum} 固定 {@code medical-tech-pricing}。</p>
     *
     * @param command 操作人 + 划价行
     * @return 新服务申请主键列表（顺序与 items 一致）
     * @throws BusinessException 不变式失败时
     */
    public List<Long> createFromMedicalTechPricing(CreateFromMedicalTechPricingCommand command) {
        List<CreateFromMedicalTechPricingCommand.CreateFromMedicalTechPricingItemCommand> items =
            command.resolveItems();
        // 批量划价须至少一行，由应用层整批事务收口
        if (items.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "医技划价建单至少须提交一条记录");
        }
        List<ServiceRequest> toSave = new ArrayList<>();
        for (CreateFromMedicalTechPricingCommand.CreateFromMedicalTechPricingItemCommand item : items) {
            ServiceRequest request = new ServiceRequest();
            request.setEncounterId(item.getEncounterId());
            request.setPatientId(item.getPatientId());
            request.setActivityId(item.getActivityId());
            request.setQuantity(item.getQuantity());
            request.setUnitCode(item.getUnitCode());
            request.setRequesterId(item.getRequesterId());
            // 医技划价独立来源码（与护士划价分列展示）
            request.setGenerateSourceEnum(GenerateSource.MEDICAL_TECH_PRICING.getCode());
            request.setIsDeleted(Boolean.FALSE);
            request.setBusNo(businessSequenceService.getSeqByDay(
                AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
            request.setCategoryEnum("21");
            request.setTherapyEnum(TherapyType.TEMPORARY.getCode());
            // 医技划价直建已校对：开立与签发同落当前时刻
            LocalDateTime pricedAt = LocalDateTime.now();
            request.setReqOpenedTime(pricedAt);
            request.setReqAuthoredTime(pricedAt);
            // 创建即 VERIFIED，避免计入待校对统计
            request.initVerified();
            request.setPerformerCheckId(command.getOperatorId());
            request.setCheckTime(pricedAt);
            request.assertDraftCreatable();
            toSave.add(request);
        }
        // 持久化先于事件，防幽灵投影
        List<ServiceRequest> saved = serviceRequestRepository.saveAll(toSave);
        List<Long> ids = new ArrayList<>();
        for (ServiceRequest row : saved) {
            ids.add(row.getId());
            domainEventPublisher.publish(new MedicalTechPricingServiceRequestCreatedEvent(
                row.getId(),
                row.getEncounterId(),
                row.getPatientId(),
                row.getActivityId(),
                row.getQuantity(),
                row.getUnitCode(),
                row.getStatusEnum()));
        }
        return ids;
    }

    /**
     * 自动计费配置 ensure 长期 VERIFIED 诊疗申请（AS-IP-NUR-013 BR-IP-ARG-019/022；DM-WKF-004 §6.1.24）。
     *
     * <p>按 {@code based_on=cus_charge_item_auto_gen.id} 幂等：无则新建，有则同步选品/数量/单位/类目。
     * 滚费任务对该 SR 走 IF-IP-EXE-02 执行，不再按日落临时 SR。
     * {@code category_enum} 取自命令（选品 ActivityDefinition 类目），不再写死床位 51。</p>
     *
     * @param command 配置锚点、类目与数量等
     * @return 长期诊疗申请主键
     * @throws BusinessException 不变式失败时
     */
    public Long ensureAutoRollBedLongTermServiceRequest(EnsureAutoRollBedLongTermServiceRequestCommand command) {
        if (command == null || command.getRuleId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "自动计费 ensure 时 ruleId 不能为空");
        }
        // Pre：同配置规则已存在未删 auto-roll 长期医嘱则复用，并把选品/数量/单位/类目同步到当前配置（IF-IP-ARG-04）
        Optional<ServiceRequest> existing = serviceRequestRepository.findFirstByBasedOnTableAndBasedOnIdAndGenerateSourceEnumAndIsDeletedFalse(
            TableNameConstants.CUS_CHARGE_ITEM_AUTO_GEN,
            command.getRuleId(),
            GenerateSource.AUTO_ROLL_FEES.getCode());
        if (existing.isPresent()) {
            return this.syncExistingAutoRollBedLongTermServiceRequest(existing.get(), command);
        }
        if (command.getEncounterId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "自动计费 ensure 时 encounterId 不能为空");
        }
        if (command.getPatientId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "自动计费 ensure 时 patientId 不能为空");
        }
        if (command.getActivityId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "自动计费 ensure 时 activityId 不能为空");
        }
        if (command.getRequesterId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "自动计费 ensure 时 requesterId 不能为空");
        }
        // Gate：类目须由应用层按选品回传，禁止域内写死床位 51（BR-IP-ARG-003）
        String categoryEnum = StringUtils.trimToNull(command.getCategoryEnum());
        if (categoryEnum == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "自动计费 ensure 时 categoryEnum 不能为空");
        }
        BigDecimal quantity = command.getQuantity();
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            quantity = BigDecimal.ONE;
        }
        String unitCode = command.getUnitCode();
        if (StringUtils.isEmpty(unitCode)) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "自动计费 ensure 时 unitCode 不能为空（须为诊疗活动 packageUnitCode 持久化码）");
        }
        LocalDateTime now = LocalDateTime.now();
        ServiceRequest request = new ServiceRequest();
        request.setEncounterId(command.getEncounterId());
        request.setPatientId(command.getPatientId());
        request.setActivityId(command.getActivityId());
        request.setQuantity(quantity);
        request.setUnitCode(unitCode);
        request.setRequesterId(command.getRequesterId());
        request.setGenerateSourceEnum(GenerateSource.AUTO_ROLL_FEES.getCode());
        request.setCategoryEnum(categoryEnum);
        request.setTherapyEnum(TherapyType.LONG_TERM.getCode());
        request.setRateCode(InpatientAutoRollConstants.AUTO_ROLL_LONG_TERM_DAILY_RATE_CODE);
        request.setBasedOnTable(TableNameConstants.CUS_CHARGE_ITEM_AUTO_GEN);
        request.setBasedOnId(command.getRuleId());
        request.setIsDeleted(Boolean.FALSE);
        request.setBusNo(businessSequenceService.getSeqByDay(
            AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        // 滚费配置直建已校对：开立与签发同落 ensure 时刻。
        request.setReqOpenedTime(now);
        request.setReqAuthoredTime(now);
        // 配置保存即 VERIFIED，不经护士校对 Tab；禁止护士站手动执行（BR-IP-ARG-019）
        request.initVerified();
        request.setPerformerCheckId(command.getOperatorId());
        request.setCheckTime(now);
        request.assertDraftCreatable();
        ServiceRequest saved = serviceRequestRepository.save(request);
        // Event：供费用读侧区分 auto-roll-fees 配置医嘱
        domainEventPublisher.publish(new AutoRollServiceRequestCreatedEvent(
            saved.getId(),
            saved.getEncounterId(),
            saved.getPatientId(),
            saved.getActivityId(),
            saved.getQuantity(),
            saved.getUnitCode(),
            saved.getCategoryEnum(),
            saved.getStatusEnum()));
        return saved.getId();
    }

    /**
     * 同步已有自动计费长期 SR 的选品锚点（改配置后清单名/单位与价目一致；已落账 Charge 不回溯）。
     *
     * @param request 已存在的 auto-roll-fees 长期医嘱
     * @param command ensure 命令（含当前配置选品/数量/单位/类目）
     * @return 原 SR 主键
     */
    private Long syncExistingAutoRollBedLongTermServiceRequest(
        ServiceRequest request,
        EnsureAutoRollBedLongTermServiceRequestCommand command) {
        boolean changed = false;
        // 选品变更：activity_id 决定后续滚费 product_id 与费用清单项目名
        if (command.getActivityId() != null
            && !Objects.equals(command.getActivityId(), request.getActivityId())) {
            request.setActivityId(command.getActivityId());
            changed = true;
        }
        // 数量变更：与配置 quantityValue 对齐
        if (command.getQuantity() != null
            && command.getQuantity().compareTo(BigDecimal.ZERO) > 0
            && (request.getQuantity() == null
                || request.getQuantity().compareTo(command.getQuantity()) != 0)) {
            request.setQuantity(command.getQuantity());
            changed = true;
        }
        // 单位变更：随选品 packageUnitCode 回写
        String unitCode = StringUtils.trimToNull(command.getUnitCode());
        if (unitCode != null && !Objects.equals(unitCode, request.getUnitCode())) {
            request.setUnitCode(unitCode);
            changed = true;
        }
        // 类目变更：随选品 category_code 回写（禁止写死床位 51）
        String categoryEnum = StringUtils.trimToNull(command.getCategoryEnum());
        if (categoryEnum != null && !Objects.equals(categoryEnum, request.getCategoryEnum())) {
            request.setCategoryEnum(categoryEnum);
            changed = true;
        }
        // 无字段变化则直接复用，避免空写
        if (!changed) {
            return request.getId();
        }
        ServiceRequest saved = serviceRequestRepository.save(request);
        return saved.getId();
    }

    /**
     * 逻辑删除护士划价诊疗服务申请（与 {@link #createFromNursePricing} 对称）。
     *
     * <p><strong>注意</strong>：自 2026-07-17 起，IF-IP-PRC-06 取消划价改为费用冲销留痕，
     * {@code NurseStationInpatientBillingAppService#cancelNurseStationPricing} <strong>不再调用</strong>本方法；
     * Request 保持完成态。本方法仅保留作历史整行还原能力，勿在新编排中默认使用。</p>
     *
     * @param command 批次内多条，每条须为 nurse-pricing + VERIFIED 且未软删
     * @throws BusinessException 来源/状态不允许或不存在时
     */
    public void removeFromNursePricing(RemoveFromNursePricingCommand command) {
        List<RemoveFromNursePricingCommand.Item> items = command.resolveItems();
        // 前置校验：批量撤销须至少一行，由应用层整批事务收口。
        if (items.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "撤销护士划价诊疗申请入参不能为空");
        }
        LinkedHashSet<Long> distinctIds = new LinkedHashSet<>();
        for (RemoveFromNursePricingCommand.Item item : items) {
            if (item.getId() == null) {
                throw new BusinessException(
                    ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                    "撤销护士划价诊疗申请时 id 不能为空");
            }
            distinctIds.add(item.getId());
        }
        List<Long> idList = new ArrayList<>(distinctIds);
        List<ServiceRequest> requests = serviceRequestRepository.findAllById(idList);
        Map<Long, ServiceRequest> requestMap = new HashMap<>();
        for (ServiceRequest request : requests) {
            requestMap.put(request.getId(), request);
        }
        List<ServiceRequest> toSaveRequests = new ArrayList<>();
        List<ServiceRequestDetail> toSaveDetails = new ArrayList<>();
        for (Long id : idList) {
            ServiceRequest request = requestMap.get(id);
            if (request == null) {
                throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_NOT_FOUND, "服务申请不存在");
            }
            // 前置校验：仅 nurse-pricing + VERIFIED 允许撤销，防止误删医生医嘱。
            request.assertNursePricingRemovable();
            request.setIsDeleted(Boolean.TRUE);
            toSaveRequests.add(request);
            List<ServiceRequestDetail> details = serviceRequestDetailRepository.findByServiceReqId(request.getId());
            for (ServiceRequestDetail detail : details) {
                detail.setIsDeleted(Boolean.TRUE);
                toSaveDetails.add(detail);
            }
        }
        // 持久化：主档与明细同事务软删。
        serviceRequestRepository.saveAll(toSaveRequests);
        if (!toSaveDetails.isEmpty()) {
            serviceRequestDetailRepository.saveAll(toSaveDetails);
        }
        // 发布事件：save 完成后逐条通知读侧剔除已划价行。
        for (ServiceRequest request : toSaveRequests) {
            domainEventPublisher.publish(new NursePricingServiceRequestRemovedEvent(
                request.getId(),
                request.getEncounterId(),
                request.getBasedOnTable(),
                request.getBasedOnId()));
        }
    }

    /**
     * 门诊挂号来源建单：生效态、生成来源为挂号，单位/类别有默认值兜底，发布挂号建单事件。
     *
     * @param command 批次内一条，含就诊、患者、活动与申请人等
     * @return 新申请主键
     * @throws BusinessException 不变式失败时
     */
    public Long createFromOutpatientRegistration(CreateFromOutpatientRegistrationCommand command) {
        List<CreateFromOutpatientRegistrationCommand.CreateFromOutpatientRegistrationItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "挂号登记建单一次仅允许提交一条记录");
        }
        CreateFromOutpatientRegistrationCommand.CreateFromOutpatientRegistrationItemCommand item = items.get(0);
        ServiceRequest request = new ServiceRequest();
        request.setEncounterId(item.getEncounterId());
        request.setPatientId(item.getPatientId());
        request.setActivityId(item.getActivityId());
        request.setRequesterId(item.getRequesterId());
        request.setGenerateSourceEnum(GenerateSource.REGISTRATION_REGISTER.getCode());
        request.initActive();
        request.setIsDeleted(Boolean.FALSE);
        request.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        request.setQuantity(BigDecimal.ONE);
        // 单位码未传时默认 EA（each，件）。
        if (item.getUnitCode() == null) {
            request.setUnitCode("EA");
        } else {
            request.setUnitCode(item.getUnitCode());
        }
        // 类别枚举未传时默认 21（护理项目兜底值）。
        if (item.getCategoryEnum() == null) {
            request.setCategoryEnum("21");
        } else {
            request.setCategoryEnum(String.valueOf(item.getCategoryEnum()));
        }
        request.setTherapyEnum("2");
        // 挂号直建已发送：开立与签发同落当前时刻。
        LocalDateTime registeredAt = LocalDateTime.now();
        request.setReqOpenedTime(registeredAt);
        request.setReqAuthoredTime(registeredAt);
        request.assertDraftCreatable();

        ServiceRequest saved = serviceRequestRepository.save(request);
        domainEventPublisher.publish(new OutpatientRegistrationServiceRequestCreatedEvent(saved.getId(), saved.getEncounterId()));
        return saved.getId();
    }

    /**
     * 累加申请打印次数（从 null 视为 0）。
     *
     * @param command 批次内一条，须含 id 与 increaseBy
     * @throws BusinessException 记录不存在或不允许累加时
     */
    public void increasePrintCount(IncreasePrintCountCommand command) {
        List<IncreasePrintCountCommand.IncreasePrintCountItemCommand> items = command.resolveItems();
        // 前置校验：写命令一次仅处理一条，防止批量误写
        if (items.size() != 1) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "增加打印次数一次仅允许提交一条记录");
        }
        IncreasePrintCountCommand.IncreasePrintCountItemCommand item = items.get(0);
        // 命令显式传入该字段时才覆盖写，null 表示本条不变更
        if (item.getId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "增加打印次数时 id 不能为空");
        }

        ServiceRequest request = this.requireServiceRequest(item.getId());
        request.assertPrintCountIncreasable(item.getIncreaseBy());
        // 打印次数为 null 时从 0 开始累加。
        Integer origin;
        if (request.getPrintCount() == null) {
            origin = 0;
        } else {
            origin = request.getPrintCount();
        }
        request.setPrintCount(origin + item.getIncreaseBy());
        serviceRequestRepository.save(request);
    }

    /**
     * 半退保留链：按源服务申请事实在本聚合内正向克隆新申请（DM-WKF-004 §6.1.17）。
     *
     * <p>业务等同医生重开：新行落 {@link RequestStatus#ACTIVE}、来源
     * {@link GenerateSource#HALF_REFUND_REOPEN}；明细批量挂新头；
     * <strong>不</strong>继承源 {@code group_id}；{@code based_on_*} 仅血缘；不发草稿事件（B.14）。</p>
     *
     * @param command 克隆入参，须含源主键与操作人
     * @return 新服务申请主键
     * @throws BusinessException 入参非法、源不可克隆或不变式失败时
     */
    public Long cloneServiceRequestForPreservedChargeRegeneration(CloneServiceRequestForPreservedChargeRegenerationCommand command) {
        // Gate：源主键与操作人缺一不可。
        if (command == null || command.getSourceServiceRequestId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "半退保留链克隆入参不能为空");
        }
        if (command.getOperatorId() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "半退保留链克隆操作人不能为空");
        }
        // Pre：加载源行并校验可克隆。
        ServiceRequest source = this.requireServiceRequest(command.getSourceServiceRequestId());
        this.assertServiceRequestCloneableForPreservedChargeRegeneration(source);
        // Asm：业务事实复刻；ACTIVE + half-refund-reopen；计划执行次数随源复刻（非已完成次数）。
        ServiceRequest cloned = this.buildServiceRequestCloneFromSourceForPreservedChargeRegeneration(source, command.getOperatorId());
        // Pre：数量半退时覆盖保留量，并按比例缩放计划执行次数。
        this.applyPreservedQuantityToClonedServiceRequest(cloned, source, command.getPreservedQuantity());
        cloned.assertDraftCreatable();
        // 持久化：先落新头，再挂未软删明细。
        ServiceRequest saved = serviceRequestRepository.save(cloned);
        List<ServiceRequestDetail> sourceDetails = serviceRequestDetailRepository.findByServiceReqId(source.getId());
        List<ServiceRequestDetail> newDetails = new ArrayList<>();
        for (ServiceRequestDetail row : sourceDetails) {
            // Skip：软删明细不随重开复制。
            if (Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            ServiceRequestDetail copy = new ServiceRequestDetail();
            copy.setServiceReqId(saved.getId());
            copy.setTargetTable(row.getTargetTable());
            copy.setTargetId(row.getTargetId());
            copy.setRemark(row.getRemark());
            copy.setIsDeleted(Boolean.FALSE);
            copy.assertPersistable();
            newDetails.add(copy);
        }
        // Asm：有明细才批量落库，避免空 saveAll。
        if (!newDetails.isEmpty()) {
            serviceRequestDetailRepository.saveAll(newDetails);
        }
        // B.14：系统自动重开等同已签发可收费，不发草稿事件。
        return saved.getId();
    }

    /**
     * 作废半退保留链误克隆诊疗申请（申请侧脏数据清理；须 {@code based_on} 指向正向服务申请）。
     *
     * @param cloneRequestIds 克隆服务申请主键集合
     * @param operatorId      操作人
     */
    public void voidPreservedChargeRegenerationCloneRequests(Collection<Long> cloneRequestIds, Long operatorId) {
        // Gate：空批或无操作人则跳过。
        if (cloneRequestIds == null || cloneRequestIds.isEmpty() || operatorId == null) {
            return;
        }
        List<ServiceRequest> toSave = new ArrayList<>();
        for (Long cloneId : cloneRequestIds) {
            if (cloneId == null) {
                continue;
            }
            ServiceRequest request = serviceRequestRepository.findById(cloneId).orElse(null);
            if (request == null || Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            // Gate：仅半退保留克隆。
            if (request.getBasedOnId() == null) {
                continue;
            }
            if (!TableNameConstants.WKF_SERVICE_REQUEST.equals(request.getBasedOnTable())) {
                continue;
            }
            request.markDeleted(operatorId);
            toSave.add(request);
        }
        if (!toSave.isEmpty()) {
            serviceRequestRepository.saveAll(toSave);
        }
    }

    /**
     * 数量半退：将克隆服务申请 quantity 改为保留量，并按同比例缩放 {@code execution_count}（计划次数）。
     *
     * <p>空保留量则保持整行复刻（含已复刻的计划次数）。已完成次数由 Procedure 计，不在本字段。</p>
     *
     * @param cloned             未落库克隆行
     * @param source             源申请
     * @param preservedQuantity  保留量；空=不改
     */
    private void applyPreservedQuantityToClonedServiceRequest(
        ServiceRequest cloned,
        ServiceRequest source,
        BigDecimal preservedQuantity
    ) {
        // Gate：空保留量=项目半退整行复刻。
        if (preservedQuantity == null) {
            return;
        }
        BigDecimal sourceQty = source.getQuantity();
        // Gate：保留量须 >0。
        if (preservedQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "数量半退保留量必须大于 0");
        }
        // Gate：源量无效则无法按保留量克隆。
        if (sourceQty == null || sourceQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "源服务申请数量无效，无法按保留量克隆");
        }
        // Gate：保留量 ≥ 源量不是数量半退。
        if (preservedQuantity.compareTo(sourceQty) >= 0) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "数量半退保留量须小于源申请数量；整行保留请勿传 preservedQuantity");
        }
        // Asm：覆盖数量。
        cloned.setQuantity(preservedQuantity);
        // Asm：计划次数随保留量比例缩放（如 3 次留 1 量 → 1 次）；源未设计划次数则不动。
        Integer sourceExec = source.getExecutionCount();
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
        cloned.setExecutionCount(newExec);
    }

    /**
     * 校验源服务申请是否允许作为半退保留链正向克隆源。
     *
     * @param source 源服务申请
     * @throws BusinessException 软删或取消/暂挂时拒绝
     */
    private void assertServiceRequestCloneableForPreservedChargeRegeneration(ServiceRequest source) {
        if (Boolean.TRUE.equals(source.getIsDeleted())) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "已删除服务申请不允许半退保留链克隆");
        }
        String statusEnum = source.getStatusEnum();
        if (statusEnum == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "源服务申请状态为空，不允许半退保留链克隆");
        }
        if (RequestStatus.CANCELLED.getCode().equals(statusEnum)) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "已取消服务申请不允许半退保留链克隆");
        }
        if (RequestStatus.HOLD.getCode().equals(statusEnum)) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "暂挂服务申请不允许半退保留链克隆");
        }
    }

    /**
     * 由源服务申请组装半退自动重开新头表：业务事实复刻，签发态等同医生重开，来源分码可辨认。
     *
     * <p>{@code prescription_no} 置空；{@code group_id} 不继承源单（防与已退费源行串组）。
     * 代煎等 {@code based_on→药嘱} 的 companion 继续绑药嘱；其余诊疗 {@code based_on} 指向源 SR 仅作血缘。</p>
     *
     * @param source     源头表（历史终态不改写）
     * @param operatorId 操作人，写入 requester
     * @return 未持久化的新实体
     */
    private ServiceRequest buildServiceRequestCloneFromSourceForPreservedChargeRegeneration(ServiceRequest source, Long operatorId) {
        ServiceRequest out = new ServiceRequest();
        out.setBusNo(businessSequenceService.getSeqByDay(AggregateTypeConstants.SERVICE_REQUEST, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH));
        out.setEncounterId(source.getEncounterId());
        out.setPatientId(source.getPatientId());
        out.setActivityId(source.getActivityId());
        out.setQuantity(source.getQuantity());
        out.setUnitCode(source.getUnitCode());
        // Asm：复刻计划执行次数（护士站上限）；已完成次数由 Procedure 统计，禁止误清本字段导致「计划 0 次」。
        out.setExecutionCount(source.getExecutionCount());
        out.setCategoryEnum(source.getCategoryEnum());
        out.setTherapyEnum(source.getTherapyEnum());
        out.setIntentEnum(source.getIntentEnum());
        // Asm：半退重开是新逻辑申请，禁止继承源成组号，避免与已退费源行串组。
        out.setGroupId(null);
        out.setPriorityEnum(source.getPriorityEnum());
        out.setPerformFlag(source.getPerformFlag());
        out.setPerformerTypeCode(source.getPerformerTypeCode());
        out.setPerformerId(source.getPerformerId());
        out.setLocationId(source.getLocationId());
        out.setOrgId(source.getOrgId());
        out.setReasonText(source.getReasonText());
        out.setContractId(source.getContractId());
        out.setOccurrenceStartTime(source.getOccurrenceStartTime());
        out.setOccurrenceEndTime(source.getOccurrenceEndTime());
        out.setRelevantHistoryId(source.getRelevantHistoryId());
        out.setContentJson(source.getContentJson());
        out.setYbClassEnum(source.getYbClassEnum());
        out.setEncounterDiagnosisIds(source.getEncounterDiagnosisIds());
        out.setRateCode(source.getRateCode());
        // Asm：系统半退自动重开分码，禁止继承源单来源冒充手开。
        out.setGenerateSourceEnum(GenerateSource.HALF_REFUND_REOPEN.getCode());
        out.setSortNumber(source.getSortNumber());
        out.setRemark(source.getRemark());
        out.setEntrustContent(source.getEntrustContent());
        out.setEntrustTypeEnum(source.getEntrustTypeEnum());
        out.setPrescriptionNo(null);
        out.setRefundServiceId(null);
        out.setPerformerCheckId(null);
        out.setCheckTime(null);
        out.setRequisitionId(null);
        out.setParentId(null);
        out.setPrintCount(null);
        // 代煎 companion：半退重开继续绑原药嘱 based_on；其余诊疗走 SR→源 SR 血缘
        if (TableNameConstants.MED_MEDICATION_REQUEST.equals(
                StringUtils.trimToEmpty(source.getBasedOnTable()))
            && source.getBasedOnId() != null) {
            out.setBasedOnTable(TableNameConstants.MED_MEDICATION_REQUEST);
            out.setBasedOnId(source.getBasedOnId());
        } else {
            out.setBasedOnTable(TableNameConstants.WKF_SERVICE_REQUEST);
            out.setBasedOnId(source.getId());
        }
        // Asm：开单医生复刻源单 requester；源空时用操作人兜底（费用明细开单医生回填）。
        Long orderingDoctorId = source.getRequesterId();
        if (orderingDoctorId == null) {
            orderingDoctorId = operatorId;
        }
        out.setRequesterId(orderingDoctorId);
        LocalDateTime reopenAt = LocalDateTime.now();
        // 半退自动重开：开立/签发时刻取当前，语义等同医生重开后已签发。
        out.setReqOpenedTime(reopenAt);
        out.setReqAuthoredTime(reopenAt);
        out.setStopTime(null);
        // 复制/重开新行不得继承源行停嘱人与停嘱校对痕迹。
        out.setStopperId(null);
        out.setStopPerformerCheckId(null);
        out.setStopCheckTime(null);
        out.setIsDeleted(Boolean.FALSE);
        // 可收费签发态 ACTIVE：禁止拷贝源 COMPLETED，否则正式结算 EX-OPC-411。
        out.setStatusEnum(RequestStatus.ACTIVE.getCode());
        return out;
    }

    /**
     * 按主键加载服务申请，不存在则抛出业务异常。
     *
     * @param id 服务申请主键
     * @return 服务申请实体
     * @throws BusinessException 服务申请不存在时
     */
    private ServiceRequest requireServiceRequest(Long id) {
        return serviceRequestRepository.findById(id).orElseThrow(
            () -> new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_NOT_FOUND, "服务申请不存在"));
    }

    /**
     * 私有方法：buildDetails。
     *
     * <p>根据明细项命令列表构建服务申请明细实体列表。</p>
     *
     * @param serviceRequestId 服务申请主键
     * @param detailItems      明细项命令列表
     * @return 明细实体列表
     */
    private List<ServiceRequestDetail> buildDetails(Long serviceRequestId, List<?> detailItems) {
        List<ServiceRequestDetail> details = new ArrayList<>();
        // 空列表直接返回，批量操作无目标行时幂等。
        if (detailItems == null || detailItems.isEmpty()) {
            return details;
        }
        // Loop：遍历命令列表构建明细实体。
        for (int i = 0; i < detailItems.size(); i++) {
            Object item = detailItems.get(i);
            ServiceRequestDetail detail = new ServiceRequestDetail();
            detail.setServiceReqId(serviceRequestId);
            if (item instanceof CreateServiceRequestDraftCommand.DetailItemCommand createItem) {
                this.applyDetailItemCommand(detail, createItem.getTargetTable(), createItem.getTargetId(), createItem.getRemark());
            } else if (item instanceof ModifyServiceRequestDraftCommand.DetailItemCommand modifyItem) {
                this.applyDetailItemCommand(detail, modifyItem.getTargetTable(), modifyItem.getTargetId(), modifyItem.getRemark());
            }
            detail.assertPersistable();
            details.add(detail);
        }
        return details;
    }

    /**
     * 将明细行命令字段写入实体。
     *
     * @param detail      明细实体
     * @param targetTable 目标表名
     * @param targetId    目标主键
     * @param remark      备注
     */
    private void applyDetailItemCommand(
        ServiceRequestDetail detail, String targetTable, Long targetId, String remark) {
        detail.setTargetTable(targetTable);
        detail.setTargetId(targetId);
        detail.setRemark(remark);
    }

    /**
     * 长期须非空频次 code；临时医嘱清空 {@code rate_code}。
     */
    private String resolveRateCodeForTherapy(String therapyEnum, String rateCode) {
        if (TherapyType.LONG_TERM.getCode().equals(therapyEnum)) {
            if (StringUtils.isEmpty(rateCode)) {
                throw new BusinessException(
                    ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                    "长期诊疗医嘱须指定频次");
            }
            return rateCode.trim();
        }
        return null;
    }

    /**
     * 写执行科室：候选医院根/非科室时回落就诊开立科室；禁止院名落 {@code org_id}。
     *
     * @param candidateOrgId 命令候选执行科；可空
     * @param encounterId    就诊主键；可空（空则仅校验候选本身）
     * @return 可落库科室主键；无法解析时 {@code null}
     */
    private Long resolveWritablePerformOrgId(Long candidateOrgId, Long encounterId) {
        Long encounterOrgId = null;
        if (encounterId != null) {
            EncounterDetailQueryModel encounter = encounterQueryService.mustGetEncounter(encounterId);
            if (encounter != null) {
                encounterOrgId = encounter.getOrganizationId();
            }
        }
        return organizationQueryService.resolveUsablePerformOrgId(candidateOrgId, encounterOrgId);
    }

    /**
     * 护理级别（category 26）开立/修改/签发不变量（BR-SRQ-020；AS-IP-DOR-003 BR-IP-ORD-026）。
     *
     * @param request            待持久化服务申请
     * @param excludeRequestId   并发校验排除的主键（修改/签发自身）
     * @param checkConcurrency   是否校验同就诊唯一有效护理级别
     */
    private void assertNursingLevelOrderRules(ServiceRequest request, Long excludeRequestId, boolean checkConcurrency) {
        if (request == null) {
            return;
        }
        if (!ServiceRequestCategoryConstants.SERVICE_CATEGORY_NURSING.equals(request.getCategoryEnum())) {
            return;
        }
        // 护理级别仅允许长期，禁止临时开立
        if (!TherapyType.LONG_TERM.getCode().equals(request.getTherapyEnum())) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "护理级别医嘱仅允许开立长期医嘱");
        }
        if (!checkConcurrency) {
            return;
        }
        if (request.getEncounterId() == null) {
            return;
        }
        List<ServiceRequest> rows = serviceRequestRepository.findByEncounterIdAndCategoryEnumIn(
            request.getEncounterId(), List.of(ServiceRequestCategoryConstants.SERVICE_CATEGORY_NURSING));
        for (ServiceRequest row : rows) {
            if (row == null) {
                continue;
            }
            if (excludeRequestId != null && excludeRequestId.equals(row.getId())) {
                continue;
            }
            if (Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            if (!GenerateSource.DOCTOR_PRESCRIPTION.getCode().equals(row.getGenerateSourceEnum())) {
                continue;
            }
            if (RequestStatus.STOPPED.getCode().equals(row.getStatusEnum())) {
                continue;
            }
            if (RequestStatus.CANCELLED.getCode().equals(row.getStatusEnum())) {
                continue;
            }
            // 换级须先停旧再开新，禁止并发两条有效护理级别
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "已存在有效护理级别医嘱，请先停嘱后再开立新的护理级别");
        }
    }

    /**
     * 同就诊是否存在未完成的转科/出院申请（仅本聚合仓储判定）。
     */
    private boolean checkDuplicateTransferOrDischargeRequest(Long encounterId) {
        if (encounterId == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "校验转科/出院重复时 encounterId 不能为空");
        }
        List<String> categories = new ArrayList<>();
        categories.add("32");
        categories.add("34");
        List<ServiceRequest> requests = serviceRequestRepository.findByEncounterIdAndCategoryEnumIn(encounterId, categories);
        for (ServiceRequest request : requests) {
            if (request.getStatusEnum() == null) {
                continue;
            }
            if (request.getStatusEnum().equals(RequestStatus.DRAFT.getCode())
                || request.getStatusEnum().equals(RequestStatus.ACTIVE.getCode())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 断言原服务申请允许生成负向退诊疗单（须已完成态）。
     *
     * @param source 原服务申请
     */
    private void assertServiceRequestRefundableForNegativeOrder(ServiceRequest source) {
        if (Boolean.TRUE.equals(source.getIsDeleted())) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "已删除服务申请不允许申请退诊疗");
        }
        if (!RequestStatus.COMPLETED.getCode().equals(source.getStatusEnum())) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "仅已完成诊疗申请允许生成负向退诊疗单");
        }
    }

    /**
     * 查找原服务申请上未完结的负向退诊疗单主键（幂等读）。
     * <p>
     * 仅按 {@code refund_service_id = originRequestId} 定位，不按患者/就诊扫全表；
     * 他支付单、他诊疗申请的既有退费申请不会误拦本原单。
     * </p>
     *
     * @param originRequestId 原正向服务申请主键
     * @return 已有未完结负向单主键；无则 {@code null}
     */
    private Long findOpenRefundServiceOrderId(Long originRequestId) {
        List<ServiceRequest> existing = this.serviceRequestRepository.findByRefundServiceIdIn(
            Collections.singletonList(originRequestId));
        for (ServiceRequest row : existing) {
            if (Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            if (!RequestStatus.COMPLETED.getCode().equals(row.getStatusEnum())) {
                return row.getId();
            }
        }
        return null;
    }

    /**
     * 由源已完成诊疗申请组装负向退诊疗头表行。
     *
     * <p>代煎 companion：继续拷 {@code based_on}（绑原药嘱），{@code prescription_no} 源为空则仍空（不写方号）；
     * 申请单等源上有号时仍走 {@code T} 前缀。</p>
     *
     * @param source         源头表
     * @param refundQuantity 拟退数量（正数，落库取反）
     * @param reason         退诊疗原因
     * @return 未持久化的新实体
     */
    private ServiceRequest buildRefundServiceRequestFromSource(
        ServiceRequest source,
        BigDecimal refundQuantity,
        String reason
    ) {
        ServiceRequest refund = new ServiceRequest();
        refund.setEncounterId(source.getEncounterId());
        refund.setPatientId(source.getPatientId());
        refund.setActivityId(source.getActivityId());
        refund.setQuantity(refundQuantity.negate());
        refund.setUnitCode(source.getUnitCode());
        refund.setExecutionCount(source.getExecutionCount());
        refund.setCategoryEnum(source.getCategoryEnum());
        refund.setTherapyEnum(source.getTherapyEnum());
        refund.setIntentEnum(source.getIntentEnum());
        refund.setGroupId(source.getGroupId());
        refund.setPriorityEnum(source.getPriorityEnum());
        refund.setPerformFlag(source.getPerformFlag());
        refund.setPerformerTypeCode(source.getPerformerTypeCode());
        refund.setPerformerId(source.getPerformerId());
        refund.setLocationId(source.getLocationId());
        refund.setOrgId(source.getOrgId());
        refund.setContractId(source.getContractId());
        refund.setOccurrenceStartTime(source.getOccurrenceStartTime());
        refund.setOccurrenceEndTime(source.getOccurrenceEndTime());
        refund.setRelevantHistoryId(source.getRelevantHistoryId());
        refund.setContentJson(source.getContentJson());
        refund.setYbClassEnum(source.getYbClassEnum());
        refund.setEncounterDiagnosisIds(source.getEncounterDiagnosisIds());
        refund.setRateCode(source.getRateCode());
        refund.setGenerateSourceEnum(source.getGenerateSourceEnum());
        refund.setSortNumber(source.getSortNumber());
        refund.setRemark(source.getRemark());
        refund.setEntrustContent(source.getEntrustContent());
        refund.setEntrustTypeEnum(source.getEntrustTypeEnum());
        refund.setRequesterId(source.getRequesterId());
        // 代煎等 companion：负向单继承 based_on，继续绑药嘱；不另写处方号
        refund.setBasedOnTable(source.getBasedOnTable());
        refund.setBasedOnId(source.getBasedOnId());
        // 退费负单直建：开立与签发同落当前时刻（无草稿阶段）。
        LocalDateTime refundAuthored = LocalDateTime.now();
        refund.setReqOpenedTime(refundAuthored);
        refund.setReqAuthoredTime(refundAuthored);
        refund.setStopTime(null);
        // 负向单无停嘱语义，停嘱人与停嘱校对痕迹须空。
        refund.setStopperId(null);
        refund.setStopPerformerCheckId(null);
        refund.setStopCheckTime(null);
        refund.setRefundServiceId(source.getId());
        refund.setReasonText(reason);
        refund.setIsDeleted(Boolean.FALSE);
        // 申请单等：有源号才加 T 前缀；代煎源号为空则保持空
        refund.markAsRefundFromPrescription(source.getPrescriptionNo());
        refund.initAsRefundNegativeOrder();
        return refund;
    }

    /**
     * 规范化优先级 code：空白 → null；非空 trim（检验/检查加急为 {@code EM}）。
     *
     * @param priorityEnum 命令入参；可空
     * @return 落库值；空输入为 null
     */
    private String normalizePriorityEnum(String priorityEnum) {
        if (priorityEnum == null) {
            return null;
        }
        String trimmed = priorityEnum.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed;
    }

    /**
     * 创建草稿时写入手术/麻醉申请横表字段（可空；无 JSON）。
     *
     * <p>术式临床真源写入 {@code procedure_definition_id}；不再经 activity_id 反查 PD。</p>
     *
     * @param request 新建实体
     * @param item    创建行命令
     */
    /**
     * 创建草稿时写入嘱托细分类型：仅类目 52 允许非空；非法码拒绝。
     *
     * @param request           待落库草稿
     * @param entrustTypeEnum   命令传入类型；可空
     */
    private void applyEntrustTypeOnCreate(ServiceRequest request, String entrustTypeEnum) {
        request.setEntrustTypeEnum(
            this.normalizeEntrustTypeForCategory(request.getCategoryEnum(), entrustTypeEnum));
    }

    /**
     * 规范化嘱托细分类型：非嘱托强制 null；空串→null；仅允许 SURGERY / SELF_BROUGHT_MED。
     *
     * @param categoryEnum    诊疗类目
     * @param entrustTypeEnum 原始类型码
     * @return 可落库的类型；普通嘱托为 null
     */
    private String normalizeEntrustTypeForCategory(String categoryEnum, String entrustTypeEnum) {
        String trimmed = StringUtils.trimToNull(entrustTypeEnum);
        // 非嘱托行禁止承载细分类型
        if (!ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST.equals(
            StringUtils.trimToNull(categoryEnum))) {
            if (trimmed != null) {
                throw new BusinessException(
                    ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                    DoctorStationAdviceConstants.MSG_ENTRUST_TYPE_ONLY_ON_ENTRUST);
            }
            return null;
        }
        if (trimmed == null) {
            return null;
        }
        // 仅白名单：手术嘱托 / 自带药
        if (EntrustTypeConstants.SURGERY.equals(trimmed)
            || EntrustTypeConstants.SELF_BROUGHT_MED.equals(trimmed)) {
            return trimmed;
        }
        throw new BusinessException(
            ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
            DoctorStationAdviceConstants.MSG_ENTRUST_TYPE_INVALID);
    }

    /**
     * 是否可写嵌套麻醉单号：术式 24，或手术嘱托（52 + SURGERY）。
     *
     * @param request 服务申请
     * @return true=可关联麻醉
     */
    private boolean isSurgeryNestableCategory(ServiceRequest request) {
        if (request == null) {
            return false;
        }
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_PROCEDURE.equals(request.getCategoryEnum())) {
            return true;
        }
        if (!ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST.equals(request.getCategoryEnum())) {
            return false;
        }
        return EntrustTypeConstants.SURGERY.equals(StringUtils.trimToNull(request.getEntrustTypeEnum()));
    }

    private void applySurgeryPlanFieldsOnCreate(
        ServiceRequest request,
        CreateServiceRequestDraftCommand.CreateServiceRequestDraftItemCommand item
    ) {
        request.setMainProcedureFlag(item.getMainProcedureFlag());
        request.setProcedureLevelCode(item.getProcedureLevelCode());
        request.setIncisionTypeCode(item.getIncisionTypeCode());
        request.setAnesthesiaMethodCode(item.getAnesthesiaMethodCode());
        request.setProcedureTime(item.getProcedureTime());
        request.setSurgeonId(item.getSurgeonId());
        request.setFirstAssistantId(item.getFirstAssistantId());
        request.setSecondAssistantId(item.getSecondAssistantId());
        request.setNurseId(item.getNurseId());
        request.setAnesthetistId(item.getAnesthetistId());
        if (StringUtils.isNotEmpty(item.getNestedAnesthesiaPrescriptionNo())) {
            request.setNestedAnesthesiaPrescriptionNo(item.getNestedAnesthesiaPrescriptionNo().trim());
        }
        // 术式行落国临主键；加收/麻醉命令侧传 null
        request.setProcedureDefinitionId(item.getProcedureDefinitionId());
    }

    /**
     * 改草稿时按「非空覆盖」写入医师申请横表字段（非护士执行职责字段）。
     *
     * @param request 已加载草稿
     * @param item    修改行命令
     */
    private void applySurgeryPlanFieldsOnModify(
        ServiceRequest request,
        ModifyServiceRequestDraftCommand.ModifyServiceRequestDraftItemCommand item
    ) {
        if (item.getMainProcedureFlag() != null) {
            request.setMainProcedureFlag(item.getMainProcedureFlag());
        }
        if (item.getProcedureLevelCode() != null) {
            request.setProcedureLevelCode(item.getProcedureLevelCode());
        }
        if (item.getIncisionTypeCode() != null) {
            request.setIncisionTypeCode(item.getIncisionTypeCode());
        }
        if (item.getAnesthesiaMethodCode() != null) {
            request.setAnesthesiaMethodCode(item.getAnesthesiaMethodCode());
        }
        if (item.getProcedureTime() != null) {
            request.setProcedureTime(item.getProcedureTime());
        }
        if (item.getSurgeonId() != null) {
            request.setSurgeonId(item.getSurgeonId());
        }
        if (item.getFirstAssistantId() != null) {
            request.setFirstAssistantId(item.getFirstAssistantId());
        }
        if (item.getSecondAssistantId() != null) {
            request.setSecondAssistantId(item.getSecondAssistantId());
        }
        if (item.getNurseId() != null) {
            request.setNurseId(item.getNurseId());
        }
        if (item.getAnesthetistId() != null) {
            request.setAnesthetistId(item.getAnesthetistId());
        }
        if (item.getNestedAnesthesiaPrescriptionNo() != null) {
            request.setNestedAnesthesiaPrescriptionNo(item.getNestedAnesthesiaPrescriptionNo());
        }
        // 非空覆盖术式主键（病案/展示真源）
        if (item.getProcedureDefinitionId() != null) {
            request.setProcedureDefinitionId(item.getProcedureDefinitionId());
        }
    }
}
