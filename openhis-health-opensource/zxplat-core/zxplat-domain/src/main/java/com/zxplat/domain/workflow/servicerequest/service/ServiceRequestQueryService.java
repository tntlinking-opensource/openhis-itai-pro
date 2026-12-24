/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.servicerequest.service;

import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.ServiceRequestCategoryConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.utils.EncounterDiagnosisIdsPredicates;
import com.zxplat.domain.share.utils.IdInQueryChunkSupport;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequestDetail;
import com.zxplat.domain.workflow.servicerequest.queries.model.InpatientAutoRollNursingLevelQueryModel;
import com.zxplat.domain.workflow.servicerequest.queries.model.NursingLevelOrderLineQueryModel;
import com.zxplat.domain.workflow.servicerequest.queries.model.OffsetVerificationModel;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestHistoryModel;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestQueryModel;
import com.zxplat.domain.workflow.servicerequest.repository.ServiceRequestDetailRepository;
import com.zxplat.domain.workflow.servicerequest.repository.ServiceRequestRepository;
import com.zxplat.framework.core.application.exception.BusinessException;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 服务申请读侧查询服务。
 *
 * <p>职责：按就诊、患者、诊疗项目等维度查询检查/治疗等服务申请，并提供冲销余额、重复转科出院门控等只读编排；不写库。</p>
 * <p>聚合边界：仅本聚合 {@link ServiceRequestRepository} / {@link ServiceRequestDetailRepository}。</p>
 */
@Service
@RequiredArgsConstructor
public class ServiceRequestQueryService {

    private final ServiceRequestRepository serviceRequestRepository;
    private final ServiceRequestDetailRepository serviceRequestDetailRepository;

    /**
     * 按主键尝试加载服务申请；不存在返回 null（与强制加载区分，供展示型接口）。
     *
     * @param id 服务申请主键
     * @return 读模型或 null
     */
    public ServiceRequestQueryModel loadServiceRequestById(Long id) {
        ServiceRequest request = serviceRequestRepository.findById(id).orElse(null);
        if (request == null) {
            return null;
        }
        return this.toQueryModel(request);
    }

    /**
     * 按床位自动计费配置规则主键解析关联的长期床位滚费医嘱（AS-IP-NUR-013 BR-IP-ARG-019）。
     *
     * @param ruleId 配置表主键 {@code cus_charge_item_auto_gen.id}
     * @return 诊疗申请主键；无命中时 empty
     */
    public Optional<Long> findAutoRollBedServiceRequestIdByRuleId(Long ruleId) {
        if (ruleId == null) {
            return Optional.empty();
        }
        Optional<ServiceRequest> row = serviceRequestRepository.findFirstByBasedOnTableAndBasedOnIdAndGenerateSourceEnumAndIsDeletedFalse(
            TableNameConstants.CUS_CHARGE_ITEM_AUTO_GEN,
            ruleId,
            GenerateSource.AUTO_ROLL_FEES.getCode());
        if (row.isEmpty() || row.get().getId() == null) {
            return Optional.empty();
        }
        return Optional.of(row.get().getId());
    }

    /**
     * 解析服务申请关联的诊疗项目 id（展示预热，不存在时返回 null）。
     *
     * @param serviceRequestId 服务申请主键
     * @return 诊疗项目 activity_id 或 null
     */
    public Long resolveActivityIdByServiceRequestId(Long serviceRequestId) {
        if (serviceRequestId == null) {
            return null;
        }
        ServiceRequestListModel row = this.mapListModelsByIds(List.of(serviceRequestId)).get(serviceRequestId);
        if (row == null) {
            return null;
        }
        return row.getActivityId();
    }

    /**
     * 按主键批量加载服务申请列表行（护士站已划价列表等产品名/数量回源）。
     *
     * @param serviceRequestIds 服务申请主键集合
     * @return 主键 → 列表行
     */
    public Map<Long, ServiceRequestListModel> mapListModelsByIds(Collection<Long> serviceRequestIds) {
        if (serviceRequestIds == null || serviceRequestIds.isEmpty()) {
            return Collections.emptyMap();
        }
        LinkedHashSet<Long> distinctIds = new LinkedHashSet<>();
        for (Long id : serviceRequestIds) {
            if (id != null) {
                distinctIds.add(id);
            }
        }
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<ServiceRequest> rows = serviceRequestRepository.findAllById(distinctIds);
        Map<Long, ServiceRequestListModel> map = new HashMap<>();
        for (ServiceRequest request : rows) {
            if (request == null || request.getId() == null || Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            map.put(request.getId(), this.toListModel(request));
        }
        return map;
    }

    /**
     * 护士工作量：按就诊集合批量解析 {@code category_enum}（DM-WKF-004 §6.2.26；AS-RPT-002）。
     *
     * <p>住院月窗全就诊 SR 体量大；护士工作量主路径改用
     * {@link #mapCategoryEnumByServiceRequestIds}（按净执行事实 requestId）。</p>
     *
     * @param encounterIds 就诊主键集合
     * @return serviceRequestId → categoryEnum；无命中时返回空 Map
     */
    public Map<Long, String> mapCategoryEnumByEncounterIds(Collection<Long> encounterIds) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            return Collections.emptyMap();
        }
        LinkedHashSet<Long> distinctEncounterIds = new LinkedHashSet<>();
        for (Long encounterId : encounterIds) {
            if (encounterId != null) {
                distinctEncounterIds.add(encounterId);
            }
        }
        if (distinctEncounterIds.isEmpty()) {
            return Collections.emptyMap();
        }
        // Pre：按就诊集合批量加载 SR，构建 serviceRequestId → category_enum 索引
        List<ServiceRequest> rows =
            serviceRequestRepository.findByEncounterIdInAndIsDeletedFalse(distinctEncounterIds);
        Map<Long, String> categoryByServiceRequestId = new HashMap<>();
        for (ServiceRequest request : rows) {
            if (request == null || request.getId() == null) {
                continue;
            }
            categoryByServiceRequestId.put(request.getId(), request.getCategoryEnum());
        }
        return categoryByServiceRequestId;
    }

    /**
     * 护士工作量：按服务申请主键批量解析 {@code category_enum}（AS-RPT-002；禁月窗全就诊扫 SR）。
     *
     * @param serviceRequestIds 净执行事实上的 requestId 集合
     * @return serviceRequestId → categoryEnum；无命中时返回空 Map
     */
    public Map<Long, String> mapCategoryEnumByServiceRequestIds(Collection<Long> serviceRequestIds) {
        List<Long> idList = IdInQueryChunkSupport.distinctNonNullIds(serviceRequestIds);
        if (idList.isEmpty()) {
            return Collections.emptyMap();
        }
        // Pre：按事实 requestId 分批 findAllById，禁止按住院月窗全部就诊拉 SR
        List<ServiceRequest> rows = IdInQueryChunkSupport.loadByIdInChunks(
            idList,
            chunkIds -> this.serviceRequestRepository.findAllById(chunkIds));
        Map<Long, String> categoryByServiceRequestId = new HashMap<>();
        for (ServiceRequest request : rows) {
            if (request == null || request.getId() == null) {
                continue;
            }
            if (Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            categoryByServiceRequestId.put(request.getId(), request.getCategoryEnum());
        }
        return categoryByServiceRequestId;
    }

    /**
     * 按主键强制加载服务申请。
     *
     * @param id 服务申请主键
     * @return 读模型
     * @throws BusinessException 申请不存在
     */
    public ServiceRequestQueryModel mustGetServiceRequest(Long id) {
        ServiceRequest request = serviceRequestRepository.findById(id).orElseThrow(
            () -> new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_NOT_FOUND, "服务申请不存在"));
        return this.toQueryModel(request);
    }

    /**
     * 按就诊集合批量加载未删除服务申请（列表/报表 enrich 用，禁止循环单条查）。
     *
     * @param encounterIds 就诊主键集合
     * @return 实体列表；空入参返回空列表
     */
    public List<ServiceRequest> listByEncounterIds(Collection<Long> encounterIds) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            return Collections.emptyList();
        }
        LinkedHashSet<Long> distinctEncounterIds = new LinkedHashSet<>();
        for (Long encounterId : encounterIds) {
            if (encounterId != null) {
                distinctEncounterIds.add(encounterId);
            }
        }
        if (distinctEncounterIds.isEmpty()) {
            return Collections.emptyList();
        }
        return serviceRequestRepository.findByEncounterIdInAndIsDeletedFalse(distinctEncounterIds);
    }

    /**
     * 按就诊集合批量解析出院医嘱计划时间（{@code occurrence_start_time}）。
     *
     * <p>仅出院类目；仅 {@code ACTIVE}/{@code VERIFIED}/{@code COMPLETED} 生效嘱参与；
     * {@code DRAFT}/{@code CANCELLED} 等不参与（反结取消/退回草稿后业务出院时间须清空，医生须重新开立）。
     * 同就诊多条取最后一条有计划时间的；无计划时间的就诊不入 Map（由调用方回落 Encounter.endTime）。</p>
     *
     * @param encounterIds 就诊主键集合
     * @return encounterId → 计划出院时间
     */
    public Map<Long, LocalDateTime> mapDischargePlannedTimeByEncounterIds(Collection<Long> encounterIds) {
        List<ServiceRequest> rows = this.listByEncounterIds(encounterIds);
        if (rows.isEmpty()) {
            return Collections.emptyMap();
        }
        // 按主键升序，同就诊多条有效嘱时后者（更大 id）覆盖，避免 IN 查询无序导致抖动
        rows = new ArrayList<>(rows);
        rows.sort((left, right) -> {
            Long leftId = null;
            Long rightId = null;
            if (left != null) {
                leftId = left.getId();
            }
            if (right != null) {
                rightId = right.getId();
            }
            if (leftId == null && rightId == null) {
                return 0;
            }
            if (leftId == null) {
                return -1;
            }
            if (rightId == null) {
                return 1;
            }
            return Long.compare(leftId, rightId);
        });
        Map<Long, LocalDateTime> plannedByEncounter = new HashMap<>();
        for (ServiceRequest row : rows) {
            if (row == null || row.getEncounterId() == null) {
                continue;
            }
            // 非出院类跳过
            if (!ServiceRequestCategoryConstants.SERVICE_CATEGORY_DISCHARGE.equals(row.getCategoryEnum())) {
                continue;
            }
            // 仅生效态出院嘱参与业务出院时间；草稿/已取消不约束划价与住院日
            if (!this.isEffectiveDischargeRequestStatusForBusinessTime(row.getStatusEnum())) {
                continue;
            }
            // 多条有效嘱后者覆盖
            if (row.getOccurrenceStartTime() != null) {
                plannedByEncounter.put(row.getEncounterId(), row.getOccurrenceStartTime());
            }
        }
        return plannedByEncounter;
    }

    /**
     * 业务出院时间是否认该出院嘱状态（签发后生效；草稿/取消不计）。
     *
     * @param statusEnum 请求状态 code
     * @return 为 true 时计划出院时间可参与业务出院时间
     */
    private boolean isEffectiveDischargeRequestStatusForBusinessTime(String statusEnum) {
        if (statusEnum == null) {
            return false;
        }
        return RequestStatus.ACTIVE.getCode().equals(statusEnum)
            || RequestStatus.VERIFIED.getCode().equals(statusEnum)
            || RequestStatus.COMPLETED.getCode().equals(statusEnum);
    }

    /**
     * 就诊下是否存在未软删且生效态的出院类服务申请（ACTIVE/VERIFIED/COMPLETED）。
     *
     * <p>供取消办理出院分流：有有效嘱则回待出院；无则回已入科，避免空 {@code ON_HOLD} 假态。</p>
     *
     * @param encounterId 就诊主键
     * @return 存在有效出院嘱时为 true
     */
    public boolean hasEffectiveDischargeAdvice(Long encounterId) {
        if (encounterId == null) {
            return false;
        }
        List<ServiceRequest> rows = this.listByEncounterIds(List.of(encounterId));
        for (ServiceRequest row : rows) {
            if (row == null) {
                continue;
            }
            // 非出院类跳过
            if (!ServiceRequestCategoryConstants.SERVICE_CATEGORY_DISCHARGE.equals(row.getCategoryEnum())) {
                continue;
            }
            // 签发后生效态才算有效出院嘱
            if (this.isEffectiveDischargeRequestStatusForBusinessTime(row.getStatusEnum())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 就诊下是否存在未软删且已校对（含完成后）的出院类服务申请。
     *
     * <p>仅 {@code VERIFIED}/{@code COMPLETED}：开立签发 {@code ACTIVE} 未校对不算。
     * 供病案首页保存期决定是否强制出院时间/离院方式（**BR-MRMS-HP-INP-001**）。</p>
     *
     * @param encounterId 就诊主键
     * @return 存在已校对出院嘱时为 true
     */
    public boolean hasVerifiedDischargeAdvice(Long encounterId) {
        if (encounterId == null) {
            return false;
        }
        List<ServiceRequest> rows = this.listByEncounterIds(List.of(encounterId));
        for (ServiceRequest row : rows) {
            if (row == null) {
                continue;
            }
            // 非出院类跳过
            if (!ServiceRequestCategoryConstants.SERVICE_CATEGORY_DISCHARGE.equals(row.getCategoryEnum())) {
                continue;
            }
            String statusEnum = row.getStatusEnum();
            // 开立未校对（ACTIVE）不触发首页出院过程字段必填
            if (RequestStatus.VERIFIED.getCode().equals(statusEnum)
                    || RequestStatus.COMPLETED.getCode().equals(statusEnum)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按就诊列出全部服务申请摘要。
     *
     * @param encounterId 就诊标识
     * @return 列表
     * @throws BusinessException 就诊标识为空
     */
    public List<ServiceRequestListModel> listServiceRequestsByEncounter(Long encounterId) {
        if (encounterId == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "按就诊查询服务申请时 encounterId 不能为空");
        }
        List<ServiceRequest> requests = serviceRequestRepository.findByEncounterId(encounterId);
        List<ServiceRequestListModel> models = new ArrayList<>();
        for (ServiceRequest request : requests) {
            models.add(this.toListModel(request));
        }
        return models;
    }

    /**
     * 计时诊疗累计用量（吸氧/心电等）：按就诊 + 活动定义汇总 {@code quantity}（小时数）。
     *
     * <p>{@code occurrenceDate} 非空时仅统计该自然日（优先 {@code occurrence_start_time}，否则 {@code authored_time}）。</p>
     *
     * @param encounterId 就诊标识
     * @param activityId  诊疗活动定义主键
     * @param occurrenceDate 发生自然日过滤，可空表示在院全量累计
     * @return 已累计小时数（quantity 之和向下取整）
     */
    public long sumQuantityHoursByEncounterAndActivity(
        Long encounterId,
        Long activityId,
        LocalDate occurrenceDate) {
        if (encounterId == null || activityId == null) {
            return 0L;
        }
        List<ServiceRequest> requests = serviceRequestRepository.findByEncounterId(encounterId);
        BigDecimal total = BigDecimal.ZERO;
        for (ServiceRequest request : requests) {
            if (request == null || Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            if (!activityId.equals(request.getActivityId())) {
                continue;
            }
            if (occurrenceDate != null && !this.matchesTimedServiceOccurrenceDate(request, occurrenceDate)) {
                continue;
            }
            if (request.getQuantity() != null) {
                total = total.add(request.getQuantity());
            }
        }
        return total.longValue();
    }

    /**
     * 医生站历史医嘱：在患者范围内收集存在医生开立诊疗申请的就诊主键（排除当前就诊）。
     *
     * @param patientId          患者主键
     * @param excludeEncounterId 当前就诊（排除锚点）
     * @return 历史就诊主键（去重、无序）
     */
    public List<Long> listDistinctEncounterIdsByPatientForDoctorStation(Long patientId, Long excludeEncounterId) {
        // 前置：门控主键缺失时无法收窄历史范围，直接返回空集。
        if (patientId == null || excludeEncounterId == null) {
            return Collections.emptyList();
        }
        String doctorSource = GenerateSource.DOCTOR_PRESCRIPTION.getCode();
        Specification<ServiceRequest> specification = (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            predicates.add(cb.equal(root.get(FieldNameConstants.PATIENT_ID), patientId));
            predicates.add(cb.notEqual(root.get(FieldNameConstants.ENCOUNTER_ID), excludeEncounterId));
            predicates.add(cb.equal(root.get(FieldNameConstants.GENERATE_SOURCE_ENUM), doctorSource));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        List<ServiceRequest> rows = serviceRequestRepository.findAll(specification);
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        // Loop：从医生开立诊疗行提取就诊 id，LinkedHashSet 保序去重。
        for (ServiceRequest row : rows) {
            if (row != null && row.getEncounterId() != null) {
                encounterIds.add(row.getEncounterId());
            }
        }
        return new ArrayList<>(encounterIds);
    }

    /**
     * 查询患者历史服务申请并排除当前就诊，用于既往史侧栏。
     *
     * @param patientId 患者标识
     * @param excludeEncounterId 当前就诊标识（排除）
     * @return 历史列表
     * @throws BusinessException 入参不完整
     */
    public List<ServiceRequestHistoryModel> listServiceRequestHistoryByPatient(Long patientId, Long excludeEncounterId) {
        if (patientId == null || excludeEncounterId == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "查询患者历史服务申请时 patientId/excludeEncounterId 不能为空");
        }
        List<ServiceRequest> requests = serviceRequestRepository.findByPatientIdAndEncounterIdNot(patientId, excludeEncounterId);
        List<ServiceRequestHistoryModel> models = new ArrayList<>();
        for (ServiceRequest request : requests) {
            ServiceRequestHistoryModel model = new ServiceRequestHistoryModel();
            model.setId(request.getId());
            model.setPatientId(request.getPatientId());
            model.setEncounterId(request.getEncounterId());
            models.add(model);
        }
        return models;
    }

    /**
     * 门控：仅草稿态（持久化值等于 {@link RequestStatus#DRAFT} 的 {@link RequestStatus#getCode()}）。
     *
     * @param id 服务申请主键
     * @return 可删除时为 true
     * @throws BusinessException 记录不存在
     */
    public Boolean validateServiceRequestDeletable(Long id) {
        ServiceRequest request = serviceRequestRepository.findById(id).orElseThrow(
            () -> new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_NOT_FOUND, "服务申请不存在"));
        return request.getStatusEnum() != null && request.getStatusEnum().equals(RequestStatus.DRAFT.getCode());
    }

    /**
     * 门控：仅已发送态（持久化值等于 {@link RequestStatus#ACTIVE} 的 {@link RequestStatus#getCode()}）允许撤回类操作。
     *
     * @param id 服务申请主键
     * @return 可撤回时为 true
     * @throws BusinessException 记录不存在
     */
    public Boolean validateServiceRequestWithdrawable(Long id) {
        ServiceRequest request = serviceRequestRepository.findById(id).orElseThrow(
            () -> new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_NOT_FOUND, "服务申请不存在"));
        return request.getStatusEnum() != null && request.getStatusEnum().equals(RequestStatus.ACTIVE.getCode());
    }

    /**
     * 冲销校验：汇总 refund 指向本单且数量为负的各行绝对值，与源单数量及本单拟冲数量求剩余可冲额度。
     *
     * @param sourceId 原服务申请主键
     * @param preOffset 本单拟冲数量，null 视为 0
     * @return 剩余数量等结果
     */
    public OffsetVerificationModel assertOffsetVerification(Long sourceId, BigDecimal preOffset) {
        if (sourceId == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "冲销校验 sourceId 不能为空");
        }
        if (preOffset == null) {
            preOffset = BigDecimal.ZERO;
        }
        ServiceRequest source = serviceRequestRepository.findById(sourceId).orElseThrow(
            () -> new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_NOT_FOUND, "原服务申请不存在"));
        if (source.getQuantity() == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "原服务申请 quantity 不能为空");
        }

        List<ServiceRequest> negativeRows = serviceRequestRepository.findByRefundServiceIdAndQuantityLessThan(
            sourceId, BigDecimal.ZERO);
        BigDecimal offset = BigDecimal.ZERO;
        for (ServiceRequest row : negativeRows) {
            if (row.getQuantity() == null) {
                continue;
            }
            offset = offset.add(row.getQuantity().abs());
        }

        BigDecimal remaining = source.getQuantity().subtract(offset).subtract(preOffset);
        OffsetVerificationModel model = new OffsetVerificationModel();
        model.setSourceId(sourceId);
        model.setRemaining(remaining);
        return model;
    }

    /**
     * 按就诊与治疗时长类型过滤服务申请。
     *
     * @param encounterId 就诊标识
     * @param therapyEnum 治疗时长类型编码
     * @return 列表
     * @throws BusinessException 入参不完整
     */
    public List<ServiceRequestListModel> listServiceRequestsByTherapyType(Long encounterId, String therapyEnum) {
        if (encounterId == null || therapyEnum == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "按治疗时长类型查询时 encounterId/therapyEnum 不能为空");
        }
        List<ServiceRequest> requests = serviceRequestRepository.findByEncounterIdAndTherapyEnum(encounterId, therapyEnum);
        List<ServiceRequestListModel> models = new ArrayList<>();
        for (ServiceRequest request : requests) {
            models.add(this.toListModel(request));
        }
        return models;
    }

    /**
     * 按就诊与生成来源枚举过滤服务申请。
     *
     * @param encounterId 就诊标识
     * @param sourceEnum 生成来源编码
     * @return 列表
     * @throws BusinessException 入参不完整
     */
    public List<ServiceRequestListModel> listServiceRequestsByGenerateSource(Long encounterId, String sourceEnum) {
        if (encounterId == null || sourceEnum == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "按生成来源查询时 encounterId/sourceEnum 不能为空");
        }
        List<ServiceRequest> requests = serviceRequestRepository.findByEncounterIdAndGenerateSourceEnum(encounterId, sourceEnum);
        List<ServiceRequestListModel> models = new ArrayList<>();
        for (ServiceRequest request : requests) {
            // 软删与改错旧嘱不进明细装配，避免打印/列表漏出被替换行
            if (request == null || Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            if (request.getCorrectionOfId() != null) {
                continue;
            }
            models.add(this.toListModel(request));
        }
        return models;
    }

    /**
     * 按就诊集合批量加载指定生成来源的服务申请并按就诊分组（护士站执行列表 §2.1 #9）。
     *
     * @param encounterIds 就诊主键集合
     * @param sourceEnum   生成来源码
     * @return encounterId → 诊疗明细列表
     */
    public Map<Long, List<ServiceRequestListModel>> mapServiceRequestsByEncounterIdsAndGenerateSource(
        Collection<Long> encounterIds,
        String sourceEnum) {
        Map<Long, List<ServiceRequestListModel>> result = new HashMap<>();
        if (encounterIds == null || encounterIds.isEmpty() || StringUtils.isEmpty(sourceEnum)) {
            return result;
        }
        List<Long> idList = IdInQueryChunkSupport.distinctNonNullIds(encounterIds);
        for (Long encounterId : idList) {
            result.put(encounterId, new ArrayList<>());
        }
        if (idList.isEmpty()) {
            return result;
        }
        List<ServiceRequest> requests = IdInQueryChunkSupport.loadByIdInChunks(
            idList,
            chunkIds -> serviceRequestRepository.findByEncounterIdInAndGenerateSourceEnum(chunkIds, sourceEnum));
        for (ServiceRequest request : requests) {
            if (request == null || request.getEncounterId() == null) {
                continue;
            }
            // 软删与改错旧嘱不进护士站按就诊分组明细
            if (Boolean.TRUE.equals(request.getIsDeleted()) || request.getCorrectionOfId() != null) {
                continue;
            }
            List<ServiceRequestListModel> bucket = result.get(request.getEncounterId());
            if (bucket == null) {
                bucket = new ArrayList<>();
                result.put(request.getEncounterId(), bucket);
            }
            bucket.add(this.toListModel(request));
        }
        return result;
    }

    /**
     * 按就诊、申请单号与生成来源查询服务申请列表行（申请单编辑/列表读侧）。
     *
     * @param encounterId        就诊主键
     * @param prescriptionNo     申请单号（完整匹配）
     * @param generateSourceEnum 生成来源 code
     * @return 列表行；无匹配时返回空列表
     */
    public List<ServiceRequestListModel> listByEncounterAndPrescriptionNo(
        Long encounterId, String prescriptionNo, String generateSourceEnum) {
        if (encounterId == null || StringUtils.isEmpty(prescriptionNo) || StringUtils.isEmpty(generateSourceEnum)) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "按申请单号查询时 encounterId/prescriptionNo/generateSourceEnum 不能为空");
        }
        List<ServiceRequest> requests = serviceRequestRepository.findByEncounterIdAndPrescriptionNoAndGenerateSourceEnum(
            encounterId, prescriptionNo.trim(), generateSourceEnum.trim());
        return this.mapListModels(requests);
    }

    /**
     * 按诊疗项目定义主键查询已开立的服务申请。
     *
     * @param activityId 诊疗定义主键
     * @return 列表
     * @throws BusinessException activityId 为空
     */
    public List<ServiceRequestListModel> getServiceRequestByActivityId(Long activityId) {
        if (activityId == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "按诊疗定义查询时 activityId 不能为空");
        }
        List<ServiceRequest> requests = serviceRequestRepository.findByActivityId(activityId);
        List<ServiceRequestListModel> models = new ArrayList<>();
        for (ServiceRequest request : requests) {
            models.add(this.toListModel(request));
        }
        return models;
    }

    /**
     * 按诊疗定义列出未软删的待签发（{@code DRAFT}）服务申请（调价在途配套）。
     *
     * <p>供应用层组装「谁给谁开了什么」提示，以及确认废弃本单调价项目上的诊疗草稿。</p>
     *
     * @param activityId 诊疗定义主键
     * @return 未软删 DRAFT 列表；空入参返回空列表
     */
    public List<ServiceRequestListModel> listUnsignedDraftsByActivityId(Long activityId) {
        // 业务分支：空主键无法定位诊疗定义，返回空避免误拦
        if (activityId == null) {
            return new ArrayList<>();
        }
        List<ServiceRequest> requests = serviceRequestRepository.findByActivityId(activityId);
        List<ServiceRequestListModel> models = new ArrayList<>();
        if (requests == null || requests.isEmpty()) {
            return models;
        }
        for (ServiceRequest request : requests) {
            // 业务分支：软删行不占「待签发」门禁（调价废弃后仍可能 status=DRAFT）
            if (request == null || Boolean.TRUE.equals(request.getIsDeleted())) {
                continue;
            }
            // 业务分支：仅未签发 DRAFT 参与调价互斥；已签发不拦诊疗改价
            if (!RequestStatus.DRAFT.getCode().equals(request.getStatusEnum())) {
                continue;
            }
            models.add(this.toListModel(request));
        }
        return models;
    }

    /**
     * 判断指定诊疗定义是否已被有效服务申请引用（目录编辑门控）。
     *
     * @param activityId 诊疗定义主键
     * @return 存在引用时为 true
     */
    public boolean existsByActivityId(Long activityId) {
        if (activityId == null) {
            return false;
        }
        return serviceRequestRepository.existsByActivityIdAndIsDeletedFalse(activityId);
    }

    /**
     * 判断任一诊疗定义是否已被有效服务申请引用（套餐父项批量门控）。
     *
     * <p>用于诊疗目录编辑：子项本身无 {@code ServiceRequest.activity_id}，
     * 须按父套餐 id 集合批量探测是否已开立（AS-BAS-CAT-001 BR-CAT-014）。</p>
     *
     * @param activityIds 诊疗定义主键集合；空或全 null 视为无引用
     * @return 任一未软删申请命中时为 true
     */
    public boolean existsByActivityIdIn(Collection<Long> activityIds) {
        if (activityIds == null || activityIds.isEmpty()) {
            return false;
        }
        List<Long> ids = new ArrayList<>();
        for (Long activityId : activityIds) {
            // 跳过空主键，避免仓储 IN 含 null
            if (activityId == null) {
                continue;
            }
            ids.add(activityId);
        }
        if (ids.isEmpty()) {
            return false;
        }
        return serviceRequestRepository.existsByActivityIdInAndIsDeletedFalse(ids);
    }

    /**
     * 就诊维度下是否已存在未完结的转科或出院类申请（类别 32/34 且状态为草稿或进行中）。
     *
     * @param encounterId 就诊标识
     * @return 存在则为 true
     * @throws BusinessException 就诊标识为空
     */
    public Boolean checkDuplicateTransferOrDischargeRequest(Long encounterId) {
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
            // 草稿/已发送视为仍占用流程，禁止重复发起同类申请
            if (request.getStatusEnum().equals(RequestStatus.DRAFT.getCode())
                || request.getStatusEnum().equals(RequestStatus.ACTIVE.getCode())) {
                return Boolean.TRUE;
            }
        }
        return Boolean.FALSE;
    }

    /**
     * 就诊是否已有已校对的异类转科/出院诊疗（校对联动硬门禁，GAP-ATD-006 阶段 C）。
     *
     * @param encounterId        就诊主键
     * @param categoryEnum       当前校对类别（{@code 32} 转科 / {@code 34} 出院）
     * @param excludingRequestId 排除的申请主键（当前正在校对）
     * @return 存在异类已校对申请时为 true
     * @throws BusinessException 就诊主键为空
     */
    public boolean hasVerifiedOppositeTransferOrDischargeRequest(
        Long encounterId,
        String categoryEnum,
        Long excludingRequestId) {
        if (encounterId == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "校验转科/出院异类已校对时 encounterId 不能为空");
        }
        String oppositeCategory;
        if ("32".equals(categoryEnum)) {
            oppositeCategory = "34";
        } else if ("34".equals(categoryEnum)) {
            oppositeCategory = "32";
        } else {
            return false;
        }
        List<String> categories = new ArrayList<>();
        categories.add(oppositeCategory);
        List<ServiceRequest> requests =
            serviceRequestRepository.findByEncounterIdAndCategoryEnumIn(encounterId, categories);
        for (ServiceRequest request : requests) {
            if (request == null || request.getId() == null) {
                continue;
            }
            if (excludingRequestId != null && excludingRequestId.equals(request.getId())) {
                continue;
            }
            if (RequestStatus.VERIFIED.getCode().equals(request.getStatusEnum())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 就诊是否仍有已校对的转科/出院诊疗（逆向编排 Pre 门禁，GAP-ATD-008）。
     *
     * @param encounterId        就诊主键
     * @param excludingRequestId 排除的申请主键（当前正在撤销）
     * @return 存在其它已校对转科/出院申请时为 true
     */
    public boolean hasVerifiedTransferOrDischargeRequest(Long encounterId, Long excludingRequestId) {
        if (encounterId == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "校验转科/出院已校对时 encounterId 不能为空");
        }
        List<String> categories = new ArrayList<>();
        categories.add("32");
        categories.add("34");
        List<ServiceRequest> requests =
            serviceRequestRepository.findByEncounterIdAndCategoryEnumIn(encounterId, categories);
        for (ServiceRequest request : requests) {
            if (request == null || request.getId() == null) {
                continue;
            }
            if (excludingRequestId != null && excludingRequestId.equals(request.getId())) {
                continue;
            }
            if (RequestStatus.VERIFIED.getCode().equals(request.getStatusEnum())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按就诊主键集合与请求状态批量查询诊疗申请（只读；供应用层批量计数等编排）。
     *
     * @param encounterIds 就诊主键集合
     * @param statusEnum   请求状态 {@link RequestStatus#getCode()}
     * @return 诊疗申请列表；入参为空时返回空列表
     * @throws BusinessException statusEnum 为空
     */
    public List<ServiceRequest> listByEncounterIdsAndStatusEnum(
        Collection<Long> encounterIds,
        String statusEnum) {
        Collection<Long> idSet = this.distinctNonNullEncounterIds(encounterIds);
        if (idSet.isEmpty()) {
            return Collections.emptyList();
        }
        if (StringUtils.isEmpty(statusEnum)) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "按就诊批量查询时 statusEnum 不能为空");
        }
        return serviceRequestRepository.findByEncounterIdInAndStatusEnum(idSet, statusEnum.trim());
    }

    /**
     * 按就诊主键集合与多状态批量查询诊疗申请（校/执计数合并往返）。
     *
     * @param encounterIds 就诊主键集合
     * @param statusEnums  请求状态 code 集合
     * @return 诊疗申请列表；入参为空时返回空列表
     */
    public List<ServiceRequest> listByEncounterIdsAndStatusEnumIn(
        Collection<Long> encounterIds,
        Collection<String> statusEnums) {
        Collection<Long> idSet = this.distinctNonNullEncounterIds(encounterIds);
        if (idSet.isEmpty()) {
            return Collections.emptyList();
        }
        if (statusEnums == null || statusEnums.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "按就诊批量查询时 statusEnums 不能为空");
        }
        LinkedHashSet<String> statusSet = new LinkedHashSet<>();
        for (String status : statusEnums) {
            if (!StringUtils.isEmpty(status)) {
                statusSet.add(status.trim());
            }
        }
        if (statusSet.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "按就诊批量查询时 statusEnums 不能为空");
        }
        return serviceRequestRepository.findByEncounterIdInAndStatusEnumIn(idSet, statusSet);
    }

    /**
     * 住院医生站诊疗医嘱列表（替代 OrderInfo RM Q-ORD-007 诊疗子集）。
     *
     * <p>与检验/检查等申请单同轨：<strong>展示</strong>术式（24）与挂靠术式的术前嘱托（52 + basedOn）；
     * <strong>仅排除麻醉（25）</strong>（麻醉仍只在专用页）。同一 SR 真源，手麻页与医嘱 Tab 双向可见、改时同源。</p>
     */
    public List<ServiceRequestListModel> listInpatientDoctorStationOrders(Long encounterId, String therapyEnum) {
        if (encounterId == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "住院医生站诊疗医嘱列表查询时 encounterId 不能为空");
        }
        // Pre：仅排除麻醉；术式与术前嘱托进医嘱 Tab（与申请单同轨，禁止再排 24/术前嘱托）
        List<String> excludeCategories = List.of(
            ServiceRequestCategoryConstants.SERVICE_CATEGORY_ANESTHESIA);
        return this.mapListModels(this.findInpatientDoctorPrescriptionOrders(
            encounterId, List.of(encounterId), null, therapyEnum, excludeCategories, false));
    }

    /**
     * 住院护士站校对诊疗医嘱列表（替代 OrderInfo RM Q-IP-AUD-001 诊疗子集）。
     */
    public List<ServiceRequestListModel> listInpatientNurseStationAuditOrders(
        List<Long> encounterIds, List<String> statusEnumIn, String therapyEnum) {
        this.validateEncounterIdsAndStatusIn(encounterIds, statusEnumIn, "住院护士站诊疗校对列表");
        return this.mapListModels(
            this.findInpatientDoctorPrescriptionOrders(
                null, encounterIds, statusEnumIn, therapyEnum, null, false));
    }

    /**
     * 住院护士站执行诊疗医嘱列表（替代 OrderInfo RM Q-IP-EXE-001 诊疗子集）。
     *
     * <p>状态含 {@link RequestStatus#VERIFIED}、{@link RequestStatus#STOPPED}（停嘱后仍在执行列表展示）。</p>
     */
    public List<ServiceRequestListModel> listInpatientNurseStationExecuteOrders(
        List<Long> encounterIds, String therapyEnum) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "住院护士站诊疗执行列表查询时 encounterIds 不能为空");
        }
        List<String> executeStatuses = List.of(
            RequestStatus.VERIFIED.getCode(),
            RequestStatus.STOPPED.getCode());
        return this.mapListModels(
            this.findInpatientDoctorPrescriptionOrders(
                null, encounterIds, executeStatuses, therapyEnum, null, false));
    }

    /**
     * 住院护士站补费父诊疗医嘱列表（替代 OrderInfo RM Q-IP-PRC-002 诊疗子集）。
     */
    public List<ServiceRequestListModel> listInpatientNurseStationSupplementOrders(
        List<Long> encounterIds, String therapyEnum) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "住院护士站补费父诊疗列表查询时 encounterIds 不能为空");
        }
        List<String> parentStatuses = List.of(RequestStatus.VERIFIED.getCode(), RequestStatus.STOPPED.getCode());
        return this.mapListModels(
            this.findInpatientDoctorPrescriptionOrders(
                null, encounterIds, parentStatuses, therapyEnum, null, false));
    }

    /**
     * 住院护士站已划价诊疗医嘱列表（替代 OrderInfo RM Q-IP-PRC-001 诊疗子集）。
     */
    public List<ServiceRequestListModel> listInpatientNurseStationPricedOrders(
        List<Long> encounterIds,
        LocalDateTime pricedTimeFrom,
        LocalDateTime pricedTimeTo,
        Long parentBasedOnId) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "住院护士站已划价诊疗列表查询时 encounterIds 不能为空");
        }
        return this.mapListModels(this.findInpatientNursePricingOrders(encounterIds, pricedTimeFrom, pricedTimeTo, parentBasedOnId));
    }

    /**
     * 按主键解析医嘱业务单号（adapter 读路径）。
     */
    public String resolveBusNoByServiceRequestId(Long serviceRequestId) {
        if (serviceRequestId == null) {
            return null;
        }
        ServiceRequest request = serviceRequestRepository.findById(serviceRequestId).orElse(null);
        if (request == null || Boolean.TRUE.equals(request.getIsDeleted())) {
            return null;
        }
        return request.getBusNo();
    }

    /**
     * 按原服务申请主键批量查询关联退诊疗/负向申请（DM-WKF-004 §6.2；AS-OP-FIN-003 IF-REF-04 扩展）。
     *
     * @param refundServiceIds 原服务申请主键集合（{@code refund_service_id} 指向方）
     * @return 命中关联字段的申请行；入参为空时返回空列表
     */
    public List<ServiceRequest> listByRefundServiceIdIn(Collection<Long> refundServiceIds) {
        if (refundServiceIds == null || refundServiceIds.isEmpty()) {
            return Collections.emptyList();
        }
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (Long id : refundServiceIds) {
            if (id != null) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            return Collections.emptyList();
        }
        return this.serviceRequestRepository.findByRefundServiceIdIn(ids);
    }

    /**
     * 按主键解析医嘱所属就诊（adapter 读路径）。
     */
    public Long resolveEncounterIdByServiceRequestId(Long serviceRequestId) {
        if (serviceRequestId == null) {
            return null;
        }
        ServiceRequest request = serviceRequestRepository.findById(serviceRequestId).orElse(null);
        if (request == null || Boolean.TRUE.equals(request.getIsDeleted())) {
            return null;
        }
        return request.getEncounterId();
    }

    /**
     * 解析 billDate 当日最后有效校对护理级别（AS-IP-NUR-013 BR-IP-ARG-009；DM-WKF-004 §6.2.25）。
     *
     * <p>口径：医生开立 + category {@code 26}；仅 {@code VERIFIED}（已校对未停嘱）参与滚费，与自动计费配置
     * {@code ACTIVE} 同构——{@code STOPPED} 一经停嘱即退出滚费池；须另开新护理级别或办出院。
     * 校对日晚于 billDate 的行在 billDate 尚未生效；同日换级取 {@code check_time} 最大的 {@code VERIFIED}。</p>
     *
     * @param encounterId 就诊主键
     * @param billDate    滚费业务日（前一日自然日）
     * @return 有效护理级别；无匹配时 empty
     * @throws BusinessException {@code encounterId} 或 {@code billDate} 为空
     */
    public Optional<InpatientAutoRollNursingLevelQueryModel> findLastEffectiveNursingLevelForAutoRoll(
        Long encounterId,
        LocalDate billDate) {
        if (encounterId == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "解析滚费护理级别时 encounterId 不能为空");
        }
        if (billDate == null) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                "解析滚费护理级别时 billDate 不能为空");
        }
        // Pre：仅 VERIFIED——STOPPED 与配置 INACTIVE 同义，永不参与滚费
        Specification<ServiceRequest> specification = (root, criteriaQuery, cb) -> cb.and(
            cb.isFalse(root.get(FieldNameConstants.IS_DELETED)),
            cb.equal(root.get(FieldNameConstants.ENCOUNTER_ID), encounterId),
            cb.equal(root.get(FieldNameConstants.CATEGORY_ENUM), ServiceRequestCategoryConstants.SERVICE_CATEGORY_NURSING),
            cb.equal(root.get(FieldNameConstants.GENERATE_SOURCE_ENUM), GenerateSource.DOCTOR_PRESCRIPTION.getCode()),
            cb.equal(root.get(FieldNameConstants.STATUS_ENUM), RequestStatus.VERIFIED.getCode()));
        List<ServiceRequest> rows = serviceRequestRepository.findAll(specification);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        // Loop：billDate 已生效的 VERIFIED 中取 check_time 最大者（换级 stop-old-start-new）
        ServiceRequest best = null;
        for (ServiceRequest row : rows) {
            if (row == null || row.getCheckTime() == null) {
                continue;
            }
            LocalDate verifiedDate = row.getCheckTime().toLocalDate();
            // 校对日晚于 billDate：该级别在 billDate 尚未校对生效
            if (verifiedDate.isAfter(billDate)) {
                continue;
            }
            if (best == null) {
                best = row;
                continue;
            }
            if (row.getCheckTime().isAfter(best.getCheckTime())) {
                best = row;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        return Optional.of(this.toNursingLevelQueryModel(best));
    }

    /**
     * 自动计费 Tab 护理只读列表（AS-IP-NUR-013 IF-IP-ARG-02）。
     *
     * <p>与滚费 {@link #findLastEffectiveNursingLevelForAutoRoll} 不同：Tab 须列出全住院期
     * {@code VERIFIED}/{@code STOPPED} 护理行，供展开取消历史已滚费用。
     * <strong>业务日不在此过滤护理行</strong>——按日筛费用在 IF-IP-ARG-09（{@code dateFrom}/{@code dateTo}）。</p>
     *
     * @param encounterId 就诊主键
     * @param billDate    兼容入参；读列表忽略（按日过滤在展开已滚费用）
     * @return 护理级别读模型列表（check_time 倒序）；无匹配时 empty
     */
    public List<InpatientAutoRollNursingLevelQueryModel> listNursingLevelsForAutoRollTab(
        Long encounterId,
        LocalDate billDate) {
        // 无就诊上下文无法定位护理医嘱，直接空列表
        if (encounterId == null) {
            return Collections.emptyList();
        }
        // billDate 仅兼容签名，本方法不按日裁剪护理行（费用按日见 IF-09）
        // 已校对 + 已停嘱（与病案护理天数行同源过滤，供历史展开取消）
        List<ServiceRequest> rows = serviceRequestRepository.findByEncounterIdAndCategoryEnumIn(
            encounterId, List.of(ServiceRequestCategoryConstants.SERVICE_CATEGORY_NURSING));
        List<InpatientAutoRollNursingLevelQueryModel> result = new ArrayList<>();
        for (ServiceRequest row : rows) {
            // 软删或空行不参与只读列表
            if (row == null || Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            // 仅医生开立护理级别；排除滚费 ensure 等系统来源
            if (!GenerateSource.DOCTOR_PRESCRIPTION.getCode().equals(row.getGenerateSourceEnum())) {
                continue;
            }
            String status = row.getStatusEnum();
            boolean verified = RequestStatus.VERIFIED.getCode().equals(status);
            boolean stopped = RequestStatus.STOPPED.getCode().equals(status);
            // 草稿/已取消不展示；已停嘱保留以便取消历史已滚费用
            if (!verified && !stopped) {
                continue;
            }
            // 无校对时间无法定生效起点，剔除
            if (row.getCheckTime() == null) {
                continue;
            }
            result.add(this.toNursingLevelQueryModel(row));
        }
        // Asm：校对时间倒序，最近级别排前（兼容 nursingLevelReadonly 取首行）
        result.sort((left, right) -> {
            LocalDateTime leftCheck = left.getCheckTime();
            LocalDateTime rightCheck = right.getCheckTime();
            // 两侧均无校对时间：视为相等
            if (leftCheck == null && rightCheck == null) {
                return 0;
            }
            // 左侧缺校对时间排后
            if (leftCheck == null) {
                return 1;
            }
            // 右侧缺校对时间排后
            if (rightCheck == null) {
                return -1;
            }
            return rightCheck.compareTo(leftCheck);
        });
        return result;
    }

    /**
     * 校验护理级别医嘱是否属于指定就诊（IF-IP-ARG-09 护理展开）。
     *
     * <p>口径：医生开立、category 护理、未软删、已校对或已停嘱；用于展开已滚护理费前的归属门控。</p>
     *
     * @param encounterId      就诊主键
     * @param serviceRequestId 护理医嘱主键
     * @return 合法时返回读模型；否则 empty
     */
    public Optional<InpatientAutoRollNursingLevelQueryModel> findNursingLevelForAutoRollPostedCharges(
        Long encounterId,
        Long serviceRequestId) {
        // 就诊或医嘱主键缺失：无法校验归属
        if (encounterId == null || serviceRequestId == null) {
            return Optional.empty();
        }
        ServiceRequest row = serviceRequestRepository.findById(serviceRequestId).orElse(null);
        // 不存在或已软删：拒绝展开
        if (row == null || Boolean.TRUE.equals(row.getIsDeleted())) {
            return Optional.empty();
        }
        // 跨就诊：禁止用他科护理 SR 查本就诊费用
        if (!encounterId.equals(row.getEncounterId())) {
            return Optional.empty();
        }
        // 非护理类目：禁止套用床位/诊疗 SR
        if (!ServiceRequestCategoryConstants.SERVICE_CATEGORY_NURSING.equals(row.getCategoryEnum())) {
            return Optional.empty();
        }
        // 非医生开立：排除系统 ensure 滚费 SR
        if (!GenerateSource.DOCTOR_PRESCRIPTION.getCode().equals(row.getGenerateSourceEnum())) {
            return Optional.empty();
        }
        String status = row.getStatusEnum();
        boolean verified = RequestStatus.VERIFIED.getCode().equals(status);
        boolean stopped = RequestStatus.STOPPED.getCode().equals(status);
        // 仅已校对/已停嘱可展开历史；草稿不可
        if (!verified && !stopped) {
            return Optional.empty();
        }
        return Optional.of(this.toNursingLevelQueryModel(row));
    }

    /**
     * 同就诊是否存在并发有效护理级别医嘱（医生开立；排除指定主键）。
     *
     * <p>有效态：{@code DRAFT}/{@code ACTIVE}/{@code VERIFIED}；已停嘱/已取消不计入（BR-SRQ-020；AS-IP-DOR-003 BR-IP-ORD-026）。</p>
     *
     * @param encounterId            就诊主键
     * @param excludeServiceRequestId 排除的护理级别医嘱主键（修改/签发自身时传入）；新建时传 null
     * @return 存在其它有效护理级别医嘱时为 true
     */
    public boolean existsConcurrentNursingLevelOrder(Long encounterId, Long excludeServiceRequestId) {
        if (encounterId == null) {
            return false;
        }
        List<ServiceRequest> rows = serviceRequestRepository.findByEncounterIdAndCategoryEnumIn(
            encounterId, List.of(ServiceRequestCategoryConstants.SERVICE_CATEGORY_NURSING));
        for (ServiceRequest row : rows) {
            if (row == null) {
                continue;
            }
            if (excludeServiceRequestId != null && excludeServiceRequestId.equals(row.getId())) {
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
            return true;
        }
        return false;
    }

    /**
     * 病案首页护理天数：列出就诊下医生开立的护理级别医嘱行（已校对或已停嘱，含时间窗）。
     *
     * <p>仅本聚合 {@link ServiceRequestRepository}；级别名称由调用方经 ActivityDefinition 解析。</p>
     *
     * @param encounterId 就诊主键
     * @return 护理级别医嘱行；无数据时 empty
     */
    public List<NursingLevelOrderLineQueryModel> listNursingLevelOrderLinesForCaseRecord(Long encounterId) {
        if (encounterId == null) {
            return Collections.emptyList();
        }
        List<ServiceRequest> rows = serviceRequestRepository.findByEncounterIdAndCategoryEnumIn(
            encounterId, List.of(ServiceRequestCategoryConstants.SERVICE_CATEGORY_NURSING));
        List<NursingLevelOrderLineQueryModel> result = new ArrayList<>();
        for (ServiceRequest row : rows) {
            if (row == null || Boolean.TRUE.equals(row.getIsDeleted())) {
                continue;
            }
            // 仅医生开立护理级别
            if (!GenerateSource.DOCTOR_PRESCRIPTION.getCode().equals(row.getGenerateSourceEnum())) {
                continue;
            }
            String status = row.getStatusEnum();
            // 未校对草稿不计入天数；已校对或已停嘱参与累计
            boolean verified = RequestStatus.VERIFIED.getCode().equals(status);
            boolean stopped = RequestStatus.STOPPED.getCode().equals(status);
            if (!verified && !stopped) {
                continue;
            }
            // 无校对时间无法定生效日起点
            if (row.getCheckTime() == null) {
                continue;
            }
            NursingLevelOrderLineQueryModel line = new NursingLevelOrderLineQueryModel();
            line.setServiceRequestId(row.getId());
            line.setActivityId(row.getActivityId());
            line.setStatusEnum(status);
            line.setCheckTime(row.getCheckTime());
            line.setStopTime(row.getStopTime());
            result.add(line);
        }
        return result;
    }

    /**
     * 批量解析患者队列展示用当前护理级别（AS-IP-NUR-001 IF-IP-NUR-02 / AS-IP-DOR-001 IF-IP-DOR-01）。
     *
     * <p>口径：仅展示仍为 {@code VERIFIED} 的校对护理级别（与滚费 {@link #findLastEffectiveNursingLevelForAutoRoll} 同构；
     * {@code STOPPED} 不展示为当前级别）；{@code referenceDate} 当日最后校对生效者；未校对 {@code DRAFT}/{@code ACTIVE} 不参与。</p>
     *
     * @param encounterIds  就诊主键集合
     * @param referenceDate 展示参考自然日；null 时按调用方约定（App 层通常传当日）
     * @return encounterId → 护理级别读模型；无匹配就诊不出现在 Map 中
     */
    public Map<Long, InpatientAutoRollNursingLevelQueryModel> mapNursingLevelForPatientQueueByEncounterIds(
        Collection<Long> encounterIds,
        LocalDate referenceDate) {
        Map<Long, InpatientAutoRollNursingLevelQueryModel> result = new HashMap<>();
        if (encounterIds == null || encounterIds.isEmpty()) {
            return result;
        }
        List<Long> encounterIdList = new ArrayList<>();
        for (Long encounterId : encounterIds) {
            if (encounterId != null) {
                encounterIdList.add(encounterId);
            }
        }
        if (encounterIdList.isEmpty()) {
            return result;
        }
        LocalDate billDate = referenceDate;
        if (billDate == null) {
            billDate = LocalDate.now();
        }
        // Pre：队列当前级别仅 VERIFIED；STOPPED 已退出护理滚费池，不展示为当前级别
        Specification<ServiceRequest> specification = (root, criteriaQuery, cb) -> cb.and(
            cb.isFalse(root.get(FieldNameConstants.IS_DELETED)),
            root.get(FieldNameConstants.ENCOUNTER_ID).in(encounterIdList),
            cb.equal(root.get(FieldNameConstants.CATEGORY_ENUM), ServiceRequestCategoryConstants.SERVICE_CATEGORY_NURSING),
            cb.equal(root.get(FieldNameConstants.GENERATE_SOURCE_ENUM), GenerateSource.DOCTOR_PRESCRIPTION.getCode()),
            cb.equal(root.get(FieldNameConstants.STATUS_ENUM), RequestStatus.VERIFIED.getCode()));
        List<ServiceRequest> rows = serviceRequestRepository.findAll(specification);
        if (rows.isEmpty()) {
            return result;
        }
        Map<Long, List<ServiceRequest>> rowsByEncounterId = new HashMap<>();
        for (ServiceRequest row : rows) {
            if (row == null || row.getEncounterId() == null) {
                continue;
            }
            List<ServiceRequest> bucket = rowsByEncounterId.get(row.getEncounterId());
            if (bucket == null) {
                bucket = new ArrayList<>();
                rowsByEncounterId.put(row.getEncounterId(), bucket);
            }
            bucket.add(row);
        }
        for (Map.Entry<Long, List<ServiceRequest>> entry : rowsByEncounterId.entrySet()) {
            InpatientAutoRollNursingLevelQueryModel model =
                this.resolveNursingLevelForPatientQueue(entry.getValue(), billDate);
            if (model != null) {
                result.put(entry.getKey(), model);
            }
        }
        return result;
    }

    /**
     * 按主键加载诊疗申请列表行（供按表路由）。
     */
    public ServiceRequestListModel getListModelById(Long id) {
        if (id == null) {
            return null;
        }
        ServiceRequest request = serviceRequestRepository.findById(id).orElse(null);
        if (request == null || Boolean.TRUE.equals(request.getIsDeleted())) {
            return null;
        }
        return this.toListModel(request);
    }

    /**
     * 按主键加载未删诊疗申请（Optional 包装，供跨模块反查）。
     *
     * @param id 服务申请主键
     * @return 列表模型；不存在或已删则 empty
     */
    public Optional<ServiceRequestListModel> findActiveListModelById(Long id) {
        ServiceRequestListModel model = this.getListModelById(id);
        if (model == null) {
            return Optional.empty();
        }
        return Optional.of(model);
    }

    /**
     * 按 prescription_no 精确匹配未删服务申请，取 id 最大的一条（MedSync APPLYNO 反查主路径）。
     *
     * @param prescriptionNo 申请单号
     * @return 最新一条；无命中 empty
     */
    public Optional<ServiceRequestListModel> findFirstActiveByPrescriptionNo(String prescriptionNo) {
        if (StringUtils.isEmpty(prescriptionNo)) {
            return Optional.empty();
        }
        List<ServiceRequest> rows =
            serviceRequestRepository.findByPrescriptionNoAndIsDeletedFalse(prescriptionNo.trim());
        if (rows == null || rows.isEmpty()) {
            return Optional.empty();
        }
        ServiceRequest latest = null;
        for (ServiceRequest row : rows) {
            if (row == null || row.getId() == null) {
                continue;
            }
            if (latest == null || row.getId() > latest.getId()) {
                latest = row;
            }
        }
        if (latest == null) {
            return Optional.empty();
        }
        return Optional.of(this.toListModel(latest));
    }

    /**
     * 按主键强制加载诊疗申请列表行。
     */
    public ServiceRequestListModel mustGetListModelById(Long id) {
        return this.toListModel(serviceRequestRepository.findById(id).orElseThrow(
            () -> new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_NOT_FOUND, "服务申请不存在")));
    }

    /**
     * 住院医生开立来源诊疗申请查询。
     *
     * @param singleEncounterId           单就诊；非空时优先于 encounterIds
     * @param encounterIds                就诊集合（护士站多就诊）
     * @param statusEnumIn                状态 IN；可空表示不限
     * @param therapyEnum                 长临筛选；可空表示不限
     * @param excludeCategoryEnums        排除的 category_enum；可空表示不排除
     * @param excludeSurgeryLinkedEntrust 是否排除挂靠术式的术前嘱托（仅医生站医嘱 Tab 为 true；
     *                                    <strong>禁止</strong>一刀切排除全部 category=52）
     * @return 未逻辑删除的实体列表，按创建时间降序
     */
    private List<ServiceRequest> findInpatientDoctorPrescriptionOrders(
        Long singleEncounterId,
        List<Long> encounterIds,
        List<String> statusEnumIn,
        String therapyEnum,
        List<String> excludeCategoryEnums,
        boolean excludeSurgeryLinkedEntrust) {
        Specification<ServiceRequest> specification = (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            // 结算后嘱托改错：已被替换的旧嘱 correction_of_id 有值，默认不进列表/打印
            predicates.add(cb.isNull(root.get(FieldNameConstants.CORRECTION_OF_ID)));
            predicates.add(cb.equal(
                root.get(FieldNameConstants.GENERATE_SOURCE_ENUM),
                GenerateSource.DOCTOR_PRESCRIPTION.getCode()));
            if (singleEncounterId != null) {
                predicates.add(cb.equal(root.get(FieldNameConstants.ENCOUNTER_ID), singleEncounterId));
            } else if (encounterIds != null && !encounterIds.isEmpty()) {
                predicates.add(root.get(FieldNameConstants.ENCOUNTER_ID).in(encounterIds));
            }
            if (statusEnumIn != null && !statusEnumIn.isEmpty()) {
                predicates.add(root.get(FieldNameConstants.STATUS_ENUM).in(statusEnumIn));
            }
            if (StringUtils.isNotEmpty(therapyEnum)) {
                predicates.add(cb.equal(root.get(FieldNameConstants.THERAPY_ENUM), therapyEnum));
            }
            // 医嘱 Tab：排除手术/麻醉类目，避免与专用申请页重复展示
            if (excludeCategoryEnums != null && !excludeCategoryEnums.isEmpty()) {
                predicates.add(cb.not(root.get(FieldNameConstants.CATEGORY_ENUM).in(excludeCategoryEnums)));
            }
            // 仅排除挂靠术式的术前嘱托；普通嘱托（无 basedOn 术式）仍进医嘱列表
            if (excludeSurgeryLinkedEntrust) {
                predicates.add(
                    this.buildNotSurgeryLinkedEntrustPredicate(
                        root, criteriaQuery, cb, singleEncounterId, encounterIds));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Sort sort = Sort.by(Sort.Order.desc(FieldNameConstants.CREATED_AT));
        return serviceRequestRepository.findAll(specification, sort);
    }

    /**
     * 构造「非术前嘱托」谓词：排除 category=52 且 basedOn 指向本就诊术式 SR（24）的行。
     *
     * <p>普通嘱托（52 且 {@code based_on_id} 为空）必须保留。SQL 三值逻辑下
     * {@code NOT (… AND based_on_id IN …)} 在 based_on 为 null 时结果为 UNKNOWN，会误剔除；
     * 故显式要求 {@code based_on_id IS NOT NULL} 后再判挂靠术式。</p>
     *
     * <p>子查询<strong>含已软删术式</strong>：删手术若未级联清挂靠嘱托，父行
     * {@code is_deleted=true} 时若排除未删术式，孤儿术前嘱托会漏进医嘱 Tab；
     * 按 basedOn 挂术式身份持续排除，直至嘱托自身软删。</p>
     *
     * @param root              主查询 root
     * @param criteriaQuery     查询对象（建子查询）
     * @param cb                CriteriaBuilder
     * @param singleEncounterId 单就诊
     * @param encounterIds      多就诊
     * @return NOT (术前嘱托挂术式) 谓词
     */
    private Predicate buildNotSurgeryLinkedEntrustPredicate(
        Root<ServiceRequest> root,
        CriteriaQuery<?> criteriaQuery,
        CriteriaBuilder cb,
        Long singleEncounterId,
        List<Long> encounterIds) {
        Subquery<Long> surgerySrIds = criteriaQuery.subquery(Long.class);
        Root<ServiceRequest> surgeryRoot = surgerySrIds.from(ServiceRequest.class);
        surgerySrIds.select(surgeryRoot.get(FieldNameConstants.ID));
        List<Predicate> surgeryPreds = new ArrayList<>();
        // 含软删术式：孤儿术前嘱托仍按挂靠身份排除，禁止漏进医嘱 Tab
        surgeryPreds.add(cb.equal(
            surgeryRoot.get(FieldNameConstants.CATEGORY_ENUM),
            ServiceRequestCategoryConstants.SERVICE_CATEGORY_PROCEDURE));
        // 子查询收窄同就诊，避免跨就诊误排
        if (singleEncounterId != null) {
            surgeryPreds.add(cb.equal(surgeryRoot.get(FieldNameConstants.ENCOUNTER_ID), singleEncounterId));
        } else if (encounterIds != null && !encounterIds.isEmpty()) {
            surgeryPreds.add(surgeryRoot.get(FieldNameConstants.ENCOUNTER_ID).in(encounterIds));
        }
        surgerySrIds.where(cb.and(surgeryPreds.toArray(new Predicate[0])));
        // 须同时具备 basedOn 表名与非空 id，才可能是挂靠术式的术前嘱托（空 basedOn 的普通嘱托放行）
        Predicate isSurgeryLinkedEntrust = cb.and(
            cb.equal(
                root.get(FieldNameConstants.CATEGORY_ENUM),
                ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST),
            cb.equal(
                root.get(FieldNameConstants.BASED_ON_TABLE),
                TableNameConstants.WKF_SERVICE_REQUEST),
            cb.isNotNull(root.get(FieldNameConstants.BASED_ON_ID)),
            root.get(FieldNameConstants.BASED_ON_ID).in(surgerySrIds));
        return cb.not(isSurgeryLinkedEntrust);
    }

    /**
     * 住院护士补费/计价医嘱查询：来源为护士计价，按就诊集合与时间窗过滤。
     *
     * @param encounterIds      就诊主键集合
     * @param pricedTimeFrom    计价时间下界；可 null
     * @param pricedTimeTo      计价时间上界；可 null
     * @param parentBasedOnId   父锚点 based_on_id；可 null 表示不限
     * @return 未逻辑删除的实体列表，按创建时间降序
     */
    private List<ServiceRequest> findInpatientNursePricingOrders(
        List<Long> encounterIds,
        LocalDateTime pricedTimeFrom,
        LocalDateTime pricedTimeTo,
        Long parentBasedOnId) {
        Specification<ServiceRequest> specification = (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            predicates.add(root.get(FieldNameConstants.ENCOUNTER_ID).in(encounterIds));
            predicates.add(cb.equal(
                root.get(FieldNameConstants.GENERATE_SOURCE_ENUM),
                GenerateSource.NURSE_PRICING.getCode()));
            if (pricedTimeFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get(FieldNameConstants.CREATED_AT), pricedTimeFrom));
            }
            if (pricedTimeTo != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get(FieldNameConstants.CREATED_AT), pricedTimeTo));
            }
            if (parentBasedOnId != null) {
                predicates.add(cb.equal(root.get(FieldNameConstants.BASED_ON_ID), parentBasedOnId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Sort sort = Sort.by(Sort.Order.desc(FieldNameConstants.CREATED_AT));
        return serviceRequestRepository.findAll(specification, sort);
    }

    /**
     * 批量将诊疗申请实体映射为列表读模型。
     *
     * @param requests 实体集合
     * @return 列表模型；空入参时返回空列表
     */
    private List<ServiceRequestListModel> mapListModels(List<ServiceRequest> requests) {
        List<ServiceRequestListModel> models = new ArrayList<>();
        for (ServiceRequest request : requests) {
            models.add(this.toListModel(request));
        }
        return models;
    }

    /**
     * 批量住院查询入参门禁：就诊集合与状态集合均不可空。
     *
     * @param encounterIds  就诊主键集合
     * @param statusEnumIn  请求状态 code 集合
     * @param sceneLabel    场景标签（拼入异常文案）
     * @throws BusinessException encounterIds 或 statusEnumIn 为空
     */
    private void validateEncounterIdsAndStatusIn(
        List<Long> encounterIds, List<String> statusEnumIn, String sceneLabel) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                sceneLabel + "查询时 encounterIds 不能为空");
        }
        if (statusEnumIn == null || statusEnumIn.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT,
                sceneLabel + "查询时 statusEnumIn 不能为空");
        }
    }

    /**
     * 就诊主键去重（批量查询入参归一化）。
     *
     * @param encounterIds 原始就诊主键集合
     * @return 非空去重集合
     */
    private Collection<Long> distinctNonNullEncounterIds(Collection<Long> encounterIds) {
        LinkedHashSet<Long> idSet = new LinkedHashSet<>();
        if (encounterIds == null) {
            return idSet;
        }
        for (Long encounterId : encounterIds) {
            if (encounterId != null) {
                idSet.add(encounterId);
            }
        }
        return idSet;
    }

    /**
     * 统计基于某业务主表行派生的服务申请条数（basedOnTable 空时按空串计）。
     *
     * @param basedOnTable 来源表名，可为 null
     * @param basedOnId 来源主键
     * @return 条数
     * @throws BusinessException basedOnId 为空
     */
    public Long countServiceRequestByBasedOnId(String basedOnTable, Long basedOnId) {
        if (basedOnId == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "统计派生步次时 basedOnId 不能为空");
        }
        if (basedOnTable == null) {
            basedOnTable = "";
        }
        return serviceRequestRepository.countByBasedOnTableAndBasedOnId(basedOnTable, basedOnId);
    }

    /**
     * 按来源锚点查询派生服务申请列表（取消执行绑定诊疗 based_on 反查，DM-WKF-004 §6.2.23）。
     *
     * @param basedOnTable 来源表名
     * @param basedOnId    来源主键
     * @return 服务申请列表
     * @throws BusinessException basedOnId 为空
     */
    public List<ServiceRequest> listServiceRequestsByBasedOnAnchor(String basedOnTable, Long basedOnId) {
        if (basedOnId == null) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "按来源锚点查询时 basedOnId 不能为空");
        }
        if (basedOnTable == null) {
            basedOnTable = "";
        }
        return serviceRequestRepository.findByBasedOnTableAndBasedOnId(basedOnTable, basedOnId);
    }

    /**
     * 按来源表名与多条来源主键批量查询派生服务申请（取消执行批量 based_on 反查）。
     *
     * @param basedOnTable 来源表名
     * @param basedOnIds   来源主键集合
     * @return 服务申请列表
     * @throws BusinessException basedOnIds 为空
     */
    public List<ServiceRequest> listServiceRequestsByBasedOnAnchors(String basedOnTable, Collection<Long> basedOnIds) {
        if (basedOnIds == null || basedOnIds.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.SERVICE_REQUEST_INVALID_ARGUMENT, "批量按来源锚点查询时 basedOnIds 不能为空");
        }
        if (basedOnTable == null) {
            basedOnTable = "";
        }
        LinkedHashSet<Long> distinctIds = new LinkedHashSet<>();
        for (Long basedOnId : basedOnIds) {
            if (basedOnId != null) {
                distinctIds.add(basedOnId);
            }
        }
        if (distinctIds.isEmpty()) {
            return List.of();
        }
        return serviceRequestRepository.findByBasedOnTableAndBasedOnIdIn(basedOnTable, distinctIds);
    }

    /**
     * 按服务申请主键批量加载未逻辑删除的明细实体（供 querysupport 展示 enrich）。
     *
     * @param serviceRequestIds 服务申请主键集合
     * @return 明细实体列表；无命中时空列表
     */
    public List<ServiceRequestDetail> findActiveDetailsByServiceRequestIds(Collection<Long> serviceRequestIds) {
        Collection<Long> idSet = this.distinctNonNullServiceRequestIds(serviceRequestIds);
        if (idSet.isEmpty()) {
            return Collections.emptyList();
        }
        return this.serviceRequestDetailRepository.findByServiceReqIdIn(new ArrayList<>(idSet));
    }

    /**
     * 就诊主键去重（批量明细查询入参归一化）。
     *
     * @param serviceRequestIds 原始服务申请主键集合
     * @return 非空去重集合
     */
    private Collection<Long> distinctNonNullServiceRequestIds(Collection<Long> serviceRequestIds) {
        LinkedHashSet<Long> idSet = new LinkedHashSet<>();
        if (serviceRequestIds == null) {
            return idSet;
        }
        for (Long serviceRequestId : serviceRequestIds) {
            if (serviceRequestId != null) {
                idSet.add(serviceRequestId);
            }
        }
        return idSet;
    }

    /**
     * 详情读模型映射（状态与类别等头字段）。
     *
     * @param request 实体
     * @return 查询模型
     */
    private ServiceRequestQueryModel toQueryModel(ServiceRequest request) {
        ServiceRequestQueryModel model = new ServiceRequestQueryModel();
        model.setId(request.getId());
        model.setStatusEnum(request.getStatusEnum());
        model.setCategoryEnum(request.getCategoryEnum());
        model.setPrescriptionNo(request.getPrescriptionNo());
        model.setMainProcedureFlag(request.getMainProcedureFlag());
        model.setProcedureLevelCode(request.getProcedureLevelCode());
        model.setIncisionTypeCode(request.getIncisionTypeCode());
        model.setAnesthesiaMethodCode(request.getAnesthesiaMethodCode());
        model.setProcedureTime(request.getProcedureTime());
        model.setRemark(request.getRemark());
        model.setSurgeonId(request.getSurgeonId());
        model.setFirstAssistantId(request.getFirstAssistantId());
        model.setSecondAssistantId(request.getSecondAssistantId());
        model.setNurseId(request.getNurseId());
        model.setAnesthetistId(request.getAnesthetistId());
        model.setNestedAnesthesiaPrescriptionNo(request.getNestedAnesthesiaPrescriptionNo());
        model.setProcedureDefinitionId(request.getProcedureDefinitionId());
        return model;
    }

    /**
     * 列表行映射。
     *
     * @param request 实体
     * @return 列表模型
     */
    private ServiceRequestListModel toListModel(ServiceRequest request) {
        ServiceRequestListModel model = new ServiceRequestListModel();
        model.setId(request.getId());
        // LIS/PACS applyNo 与列表展示需要业务号，与实体 bus_no 对齐
        model.setBusNo(request.getBusNo());
        model.setEncounterId(request.getEncounterId());
        model.setTherapyEnum(request.getTherapyEnum());
        model.setPatientId(request.getPatientId());
        model.setStatusEnum(request.getStatusEnum());
        model.setRefundServiceId(request.getRefundServiceId());
        model.setActivityId(request.getActivityId());
        model.setCategoryEnum(request.getCategoryEnum());
        model.setPriorityEnum(request.getPriorityEnum());
        model.setGenerateSourceEnum(request.getGenerateSourceEnum());
        model.setReasonText(request.getReasonText());
        model.setOccurrenceStartTime(request.getOccurrenceStartTime());
        model.setRequesterId(request.getRequesterId());
        model.setPerformerCheckId(request.getPerformerCheckId());
        model.setReqOpenedTime(request.getReqOpenedTime());
        model.setReqAuthoredTime(request.getReqAuthoredTime());
        model.setSortNumber(request.getSortNumber());
        model.setQuantity(request.getQuantity());
        model.setUnitCode(request.getUnitCode());
        model.setExecutionCount(request.getExecutionCount());
        model.setContentJson(request.getContentJson());
        model.setRemark(request.getRemark());
        model.setEntrustContent(request.getEntrustContent());
        model.setEntrustTypeEnum(request.getEntrustTypeEnum());
        model.setLocationId(request.getLocationId());
        model.setOrgId(request.getOrgId());
        model.setContractId(request.getContractId());
        model.setRateCode(request.getRateCode());
        model.setBasedOnTable(request.getBasedOnTable());
        model.setBasedOnId(request.getBasedOnId());
        model.setCorrectionOfId(request.getCorrectionOfId());
        model.setParentId(request.getParentId());
        model.setOccurrenceEndTime(request.getOccurrenceEndTime());
        model.setStopTime(request.getStopTime());
        model.setStopperId(request.getStopperId());
        model.setStopPerformerCheckId(request.getStopPerformerCheckId());
        model.setStopCheckTime(request.getStopCheckTime());
        model.setEncounterDiagnosisIds(request.getEncounterDiagnosisIds());
        model.setPrescriptionNo(request.getPrescriptionNo());
        model.setMainProcedureFlag(request.getMainProcedureFlag());
        model.setProcedureLevelCode(request.getProcedureLevelCode());
        model.setIncisionTypeCode(request.getIncisionTypeCode());
        model.setAnesthesiaMethodCode(request.getAnesthesiaMethodCode());
        model.setProcedureTime(request.getProcedureTime());
        model.setSurgeonId(request.getSurgeonId());
        model.setFirstAssistantId(request.getFirstAssistantId());
        model.setSecondAssistantId(request.getSecondAssistantId());
        model.setNurseId(request.getNurseId());
        model.setAnesthetistId(request.getAnesthetistId());
        model.setNestedAnesthesiaPrescriptionNo(request.getNestedAnesthesiaPrescriptionNo());
        model.setProcedureDefinitionId(request.getProcedureDefinitionId());
        return model;
    }

    /**
     * 定时诊疗是否落在指定发生日：优先 occurrence_start_time，回落开立/签发时刻、created_at。
     *
     * @param request    诊疗申请实体
     * @param filterDate 筛选日期
     * @return 锚点日期与 filterDate 相同为 true
     */
    private boolean matchesTimedServiceOccurrenceDate(ServiceRequest request, LocalDate filterDate) {
        LocalDateTime anchor = request.getOccurrenceStartTime();
        if (anchor == null) {
            anchor = request.getReqOpenedTime();
        }
        if (anchor == null) {
            anchor = request.getReqAuthoredTime();
        }
        if (anchor == null) {
            anchor = request.getCreatedAt();
        }
        return anchor != null && filterDate.equals(anchor.toLocalDate());
    }

    /**
     * 单就诊护理级别候选中解析患者队列展示口径（仅 {@code VERIFIED}）。
     *
     * @param rows          同就诊护理级别医嘱候选（调用方已收窄为 {@code VERIFIED}）
     * @param referenceDate 展示参考自然日
     * @return 读模型；无有效校对护理级别时 null
     */
    private InpatientAutoRollNursingLevelQueryModel resolveNursingLevelForPatientQueue(
        List<ServiceRequest> rows,
        LocalDate referenceDate) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        ServiceRequest verifiedBest = null;
        for (ServiceRequest row : rows) {
            if (row == null || row.getCheckTime() == null) {
                continue;
            }
            // 防御：非 VERIFIED 不展示为当前级别（STOPPED 已退出滚费池）
            if (!RequestStatus.VERIFIED.getCode().equals(row.getStatusEnum())) {
                continue;
            }
            LocalDate verifiedDate = row.getCheckTime().toLocalDate();
            // 校对日晚于参考日则参考日尚未生效
            if (verifiedDate.isAfter(referenceDate)) {
                continue;
            }
            if (verifiedBest == null) {
                verifiedBest = row;
                continue;
            }
            if (row.getCheckTime().isAfter(verifiedBest.getCheckTime())) {
                verifiedBest = row;
            }
        }
        if (verifiedBest == null) {
            return null;
        }
        return this.toNursingLevelQueryModel(verifiedBest);
    }

    /**
     * 服务申请实体 → 护理级别读模型（患者队列/滚费共用字段集）。
     *
     * @param request 护理级别服务申请
     * @return 读模型
     */
    private InpatientAutoRollNursingLevelQueryModel toNursingLevelQueryModel(ServiceRequest request) {
        InpatientAutoRollNursingLevelQueryModel model = new InpatientAutoRollNursingLevelQueryModel();
        model.setServiceRequestId(request.getId());
        model.setActivityId(request.getActivityId());
        model.setQuantity(request.getQuantity());
        model.setUnitCode(request.getUnitCode());
        model.setRequesterId(request.getRequesterId());
        model.setCheckTime(request.getCheckTime());
        model.setStatusEnum(request.getStatusEnum());
        return model;
    }

    /**
     * 统计未软删诊疗请求中 {@code encounter_diagnosis_ids} 引用指定就诊诊断行的条数。
     *
     * @param encounterDiagnosisId 就诊诊断行主键
     * @return 引用条数
     */
    public int countReferencingEncounterDiagnosisId(Long encounterDiagnosisId) {
        if (encounterDiagnosisId == null) {
            return 0;
        }
        Specification<ServiceRequest> specification = (root, query, cb) -> cb.and(
            cb.isFalse(root.get(FieldNameConstants.IS_DELETED)),
            EncounterDiagnosisIdsPredicates.containsEncounterDiagnosisId(
                cb, root.get(FieldNameConstants.ENCOUNTER_DIAGNOSIS_IDS), encounterDiagnosisId)
        );
        long count = serviceRequestRepository.count(specification);
        if (count > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) count;
    }
}
