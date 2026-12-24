/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.surgeryworkstation.service;

import com.zxplat.application.inpatient.nursestation.orderaudit.dto.NurseStationOrderAuditWriteItemDto;
import com.zxplat.application.inpatient.nursestation.orderaudit.request.RejectNurseStationOrdersRequest;
import com.zxplat.application.inpatient.nursestation.orderaudit.request.VerifyNurseStationOrdersRequest;
import com.zxplat.application.inpatient.nursestation.orderaudit.response.VerifyNurseStationOrdersResponse;
import com.zxplat.application.inpatient.nursestation.orderaudit.service.NurseStationOrderAuditAppService;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.request.CancelNurseStationOrderExecutionsRequest;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.response.CancelNurseStationOrderExecutionsResponse;
import com.zxplat.application.inpatient.nursestation.ordercancelexecute.service.NurseStationOrderCancelExecuteAppService;
import com.zxplat.application.inpatient.nursestation.orderexecute.request.ExecuteNurseStationOrdersRequest;
import com.zxplat.application.inpatient.nursestation.orderexecute.response.ExecuteNurseStationOrdersResponse;
import com.zxplat.application.inpatient.nursestation.orderexecute.service.NurseStationOrderExecuteAppService;
import com.zxplat.application.inpatient.surgeryworkstation.constants.InpatientSurgeryWorkstationConstants;
import com.zxplat.application.inpatient.surgeryworkstation.request.PageSurgeryWorkstationPatientQueueRequest;
import com.zxplat.application.inpatient.surgeryworkstation.request.VerifyPendingSurgeryWorkstationOrdersRequest;
import com.zxplat.application.inpatient.surgeryworkstation.response.PageSurgeryWorkstationPatientQueueResponse;
import com.zxplat.application.shared.nursestation.InpatientNurseStationSurgeryApplyScopeSupport;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationOrgScopeSupport;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationPatientQueueAssembler;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationPatientQueueSupport;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationPatientQueueSupport.SurgeryPresenceFilter;
import com.zxplat.application.shared.surgeryanesthworkstation.dto.SurgeryAnesthWorkstationPatientQueueItemDto;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.clinical.procedure.entity.Procedure;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.share.constants.ReadModelOrderTypeConstants;
import com.zxplat.domain.share.constants.SurgeryAnesthApplyConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.utils.IdInQueryChunkSupport;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.paging.PagedResultBuilder;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 住院手术工作站（巡回护士）：手麻科室筛选队列 + 手术本体校对/执行/取消执行委派。
 *
 * <p>职能：巡回护士校对并执行<strong>手术本体</strong>；校对后麻醉站与普通护士站只读可见。
 * 术前嘱托仍由普通护士站执行。左侧手麻科室勾选类比护士站病区。
 * 取消执行对称「一键校对并执行」：先 CANCEL 对冲再校对退回草稿（解锁医生撤删，**BR-IP-SUR-REVOKE-001**）。
 * HTTP：{@code POST /api/app/inpatientSurgeryWorkstation/{methodName}}。</p>
 */
@Service
@RequiredArgsConstructor
public class InpatientSurgeryWorkstationAppService {

    /** 当前医务人员。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;

    /** 手麻科室管辖与选项。 */
    private final SurgeryAnesthWorkstationOrgScopeSupport surgeryAnesthWorkstationOrgScopeSupport;

    /** 手麻队列读侧。 */
    private final SurgeryAnesthWorkstationPatientQueueSupport surgeryAnesthWorkstationPatientQueueSupport;

    /** 患者卡片组装。 */
    private final SurgeryAnesthWorkstationPatientQueueAssembler surgeryAnesthWorkstationPatientQueueAssembler;

    /** 校对写核（置 surgeryWorkstationVerify）；取消执行后退回草稿。 */
    private final NurseStationOrderAuditAppService nurseStationOrderAuditAppService;

    /** 执行写核（置 surgeryWorkstationExecute）。 */
    private final NurseStationOrderExecuteAppService nurseStationOrderExecuteAppService;

    /** 取消执行写核（IF-IP-CXL-01；手麻科室旁路）。 */
    private final NurseStationOrderCancelExecuteAppService nurseStationOrderCancelExecuteAppService;

    /** 执行记录只读（由 procedureId 反查手术本体 requestId）。 */
    private final ProcedureQueryService procedureQueryService;

    /** 诊疗申请只读（自动校对扫 ACTIVE 手术本体；退回前状态过滤）。 */
    private final ServiceRequestQueryService serviceRequestQueryService;

    /** 手术本体谓词。 */
    private final InpatientNurseStationSurgeryApplyScopeSupport surgeryApplyScopeSupport;

    /**
     * 列出当前人员已配手麻科室（左侧筛选，类护士站病区）。
     *
     * @return 科室 Option；未配置时为空列表（不抛）
     */
    public List<OptionDto> listSurgeryAnesthOrganizations() {
        // Gate：须绑定医务人员，否则无法解析手麻岗位
        Long practitionerId = this.currentPractitionerResolver.requirePractitionerId(
            InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_101,
            "未绑定医务人员，无法打开手术工作站");
        // Asm：按配置顺序输出 Option（含拼音/五笔）
        return this.surgeryAnesthWorkstationOrgScopeSupport.listSurgeryAnesthOrganizationOptions(
            practitionerId);
    }

    /**
     * 分页患者队列：勾选手麻科室下在科；默认仅有手术本体（含待巡回校对）。
     *
     * <p>未配手麻科室返回空页（不抛），由前端提示去人员维护配置。
     * {@code stayScope} 可切换查离院（对齐护士站在科、类预交金分段）。</p>
     *
     * @param request 分页、勾选科室、是否看全部、在院范围
     * @return 患者卡片分页
     */
    public PageSurgeryWorkstationPatientQueueResponse pagePatientQueue(
        PageSurgeryWorkstationPatientQueueRequest request) {
        // Gate：须绑定医务人员
        Long practitionerId = this.currentPractitionerResolver.requirePractitionerId(
            InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_101,
            "未绑定医务人员，无法打开手术工作站");
        boolean includeAll = request != null && Boolean.TRUE.equals(request.getIncludeAllPatients());
        List<Long> requestedOrgIds = null;
        String stayScope = null;
        // Pre：清洗勾选手麻科室 + 透传在院范围
        if (request != null) {
            requestedOrgIds = this.surgeryAnesthWorkstationPatientQueueSupport
                .normalizeRequestedOrganizationIds(request.getOrganizationIds());
            stayScope = request.getStayScope();
        }
        SurgeryPresenceFilter filter = SurgeryPresenceFilter.SIGNED_SURGERY;
        // Pre：全部患者=不按手术门槛收窄
        if (includeAll) {
            filter = SurgeryPresenceFilter.NONE;
        }
        // Pre：手麻科室轴分页（在科默认；stayScope 可查离院；空管辖→空页）
        Page<InpatientEncounterContextQueryModel> page =
            this.surgeryAnesthWorkstationPatientQueueSupport.pagePatientQueue(
                practitionerId, requestedOrgIds, filter, stayScope, request);
        // Asm：卡片行
        List<SurgeryAnesthWorkstationPatientQueueItemDto> rows =
            this.surgeryAnesthWorkstationPatientQueueAssembler.toPatientQueueItems(page.getContent());
        return PagedResultBuilder.build(new PageSurgeryWorkstationPatientQueueResponse(), rows, page);
    }

    /**
     * 巡回校对手术本体（委派护士校对写核，开启手术站旁路）。
     *
     * <p>普通护士站医嘱执行列表在签发（ACTIVE）后即可只读看见；校对后仍只读，执行须在本站完成。</p>
     *
     * @param request 校对项（须为手术本体）
     * @return 处理条数
     */
    @Transactional(rollbackFor = Exception.class)
    public VerifyNurseStationOrdersResponse verifySurgeryOrders(VerifyNurseStationOrdersRequest request) {
        // Gate：请求非空
        if (request == null) {
            throw new BusinessException(
                InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_103,
                "校对请求不能为空");
        }
        // Cmd：置巡回手术站旁路后委派同一校对写核
        request.setSurgeryWorkstationVerify(Boolean.TRUE);
        return this.nurseStationOrderAuditAppService.verifyNurseStationOrders(request);
    }

    /**
     * 按就诊自动校对全部待校手术本体（执行页加载前调用；无待校则空成功）。
     *
     * <p>直查 ACTIVE 手术本体，避开护士站列表可见性/筛选分轨；术前嘱托不纳入。</p>
     *
     * @param request 就诊主键列表
     * @return 校对条数
     */
    @Transactional(rollbackFor = Exception.class)
    public VerifyNurseStationOrdersResponse verifyPendingSurgeryOrders(
        VerifyPendingSurgeryWorkstationOrdersRequest request) {
        // Gate：请求与就诊列表
        if (request == null || request.getEncounterIds() == null || request.getEncounterIds().isEmpty()) {
            throw new BusinessException(
                InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_103,
                "校对请求不能为空");
        }
        // Pre：清洗就诊主键
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        for (Long encounterId : request.getEncounterIds()) {
            if (encounterId != null) {
                encounterIds.add(encounterId);
            }
        }
        if (encounterIds.isEmpty()) {
            throw new BusinessException(
                InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_103,
                "校对请求不能为空");
        }
        // Pre：扫 ACTIVE 手术本体（分块 IN）
        List<String> activeOnly = List.of(RequestStatus.ACTIVE.getCode());
        List<ServiceRequest> rows = IdInQueryChunkSupport.loadByIdInChunks(
            encounterIds,
            chunkIds -> this.serviceRequestQueryService.listByEncounterIdsAndStatusEnumIn(
                chunkIds, activeOnly));
        List<NurseStationOrderAuditWriteItemDto> items = new ArrayList<>();
        Set<Long> seenRequestIds = new LinkedHashSet<>();
        if (rows != null) {
            for (ServiceRequest row : rows) {
                if (row == null || row.getId() == null) {
                    continue;
                }
                // Gate：仅手术本体；术前嘱托 / 其它诊嘱跳过
                if (!this.surgeryApplyScopeSupport.matchesSurgeryApply(row)) {
                    continue;
                }
                if (!seenRequestIds.add(row.getId())) {
                    continue;
                }
                NurseStationOrderAuditWriteItemDto item = new NurseStationOrderAuditWriteItemDto();
                item.setOrderType(ReadModelOrderTypeConstants.SERVICE_REQUEST);
                item.setRequestId(row.getId());
                items.add(item);
            }
        }
        // 无待校：空成功，执行列表可直接拉已校行
        if (items.isEmpty()) {
            VerifyNurseStationOrdersResponse empty = new VerifyNurseStationOrdersResponse();
            empty.setSuccess(Boolean.TRUE);
            empty.setProcessedCount(0);
            return empty;
        }
        // Cmd：单批最多 50，超则拆批委派
        int processed = 0;
        int batchMax = 50;
        for (int offset = 0; offset < items.size(); offset += batchMax) {
            int end = Math.min(offset + batchMax, items.size());
            List<NurseStationOrderAuditWriteItemDto> batch = items.subList(offset, end);
            VerifyNurseStationOrdersRequest verifyRequest = new VerifyNurseStationOrdersRequest();
            verifyRequest.setItems(new ArrayList<>(batch));
            VerifyNurseStationOrdersResponse batchRes = this.verifySurgeryOrders(verifyRequest);
            if (batchRes != null && batchRes.getProcessedCount() != null) {
                processed += batchRes.getProcessedCount();
            } else {
                processed += batch.size();
            }
        }
        VerifyNurseStationOrdersResponse response = new VerifyNurseStationOrdersResponse();
        response.setSuccess(Boolean.TRUE);
        response.setProcessedCount(processed);
        return response;
    }

    /**
     * 巡回执行手术本体（委派护士执行写核，开启手术站旁路）。
     *
     * @param request 执行槽位
     * @return 处理结果
     */
    @Transactional(rollbackFor = Exception.class)
    public ExecuteNurseStationOrdersResponse executeSurgeryOrders(ExecuteNurseStationOrdersRequest request) {
        // Gate：请求非空
        if (request == null) {
            throw new BusinessException(
                InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_103,
                "执行请求不能为空");
        }
        // Cmd：置巡回手术站旁路后委派同一执行写核
        request.setSurgeryWorkstationExecute(Boolean.TRUE);
        return this.nurseStationOrderExecuteAppService.executeNurseStationOrders(request);
    }

    /**
     * 巡回取消执行手术本体：CANCEL 对冲 + 校对退回草稿（对称一键校对并执行）。
     *
     * <p>正向：手术站执行页常自动校对后执行；逆向须同时解除执行事实与 VERIFIED 态，
     * 否则医生撤/删仍被 **BR-IP-SUR-REVOKE-001** 拦截，且列表会残留橙色「取消执行」可再执行。</p>
     * <p>编排对齐麻醉撤回逆流：先 {@code cancelNurseStationOrderExecutions}，再
     * {@code rejectNurseStationOrders}（ACTIVE/VERIFIED → DRAFT）。</p>
     *
     * @param request 就诊、净剩 COMPLETED procedureId、取消原因（空则用工作站默认文案）
     * @return 取消执行响应（成功对冲 id；退回草稿在同事务内完成）
     */
    @Transactional(rollbackFor = Exception.class)
    public CancelNurseStationOrderExecutionsResponse cancelExecuteSurgeryOrders(
        CancelNurseStationOrderExecutionsRequest request) {
        // Gate：请求与 procedureId 必填
        if (request == null
            || request.getProcedureIds() == null
            || request.getProcedureIds().isEmpty()) {
            throw new BusinessException(
                InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_103,
                "取消执行请求不能为空");
        }
        // Pre：取消原因缺省写工作站口径，避免前端空串撞护士站必填 Gate
        String statusReasonText = trimToNull(request.getStatusReasonText());
        if (statusReasonText == null) {
            statusReasonText = SurgeryAnesthApplyConstants.SURGERY_WS_CANCEL_EXECUTE_REASON;
        }
        // Pre：手麻科室可见旁路（不依赖护士病区岗）
        request.setStatusReasonText(statusReasonText);
        request.setSurgeryAnesthWorkstationScope(Boolean.TRUE);
        // Cmd①：取消执行对冲（退药/冲账/Procedure CANCEL）
        CancelNurseStationOrderExecutionsResponse cancelResponse =
            this.nurseStationOrderCancelExecuteAppService.cancelNurseStationOrderExecutions(request);
        // Pre：由入参 procedureId 收集手术本体 requestId（仅 wkf_service_request）
        LinkedHashSet<Long> requestIds = this.collectSurgeryRequestIdsFromProcedureIds(request.getProcedureIds());
        // 无手术本体锚点：仅取消对冲，不退回（防御非手术 procedure 误入）
        if (requestIds.isEmpty()) {
            return cancelResponse;
        }
        // Pre：装载 SR，筛 ACTIVE/VERIFIED 的手术本体作退回项（与 IF-IP-AUD-03 白名单一致）
        Map<Long, ServiceRequestListModel> byId = this.serviceRequestQueryService.mapListModelsByIds(requestIds);
        List<NurseStationOrderAuditWriteItemDto> rejectItems = new ArrayList<>();
        for (Long requestId : requestIds) {
            ServiceRequestListModel row = byId.get(requestId);
            // 已软删或不存在：跳过
            if (row == null) {
                continue;
            }
            // 非手术本体（如误绑术前嘱托）不退回，避免越权改护士站医嘱
            if (!this.surgeryApplyScopeSupport.matchesSurgeryApply(row)) {
                continue;
            }
            String status = trimToNull(row.getStatusEnum());
            // 仅 AUD 可退回态；已草稿/取消视为逆流已收口（COMPLETED 不在 AUD 白名单）
            if (!RequestStatus.ACTIVE.getCode().equals(status)
                && !RequestStatus.VERIFIED.getCode().equals(status)) {
                continue;
            }
            NurseStationOrderAuditWriteItemDto item = new NurseStationOrderAuditWriteItemDto();
            item.setOrderType(ReadModelOrderTypeConstants.SERVICE_REQUEST);
            item.setRequestId(requestId);
            rejectItems.add(item);
        }
        // Cmd②：有待退回则校对退回草稿（解锁医生撤删）
        if (!rejectItems.isEmpty()) {
            RejectNurseStationOrdersRequest rejectRequest = new RejectNurseStationOrdersRequest();
            rejectRequest.setItems(rejectItems);
            rejectRequest.setReason(SurgeryAnesthApplyConstants.SURGERY_WS_CANCEL_EXECUTE_REJECT_REASON);
            rejectRequest.setSurgeryAnesthWorkstationScope(Boolean.TRUE);
            this.nurseStationOrderAuditAppService.rejectNurseStationOrders(rejectRequest);
        }
        // Asm：沿用取消执行出参；提示补「已退回草稿」语义（若取消侧无文案）
        if (cancelResponse != null && isEmpty(cancelResponse.getMessage())) {
            cancelResponse.setMessage("已取消执行并退回草稿");
        }
        return cancelResponse;
    }

    /**
     * 由取消勾选的 procedureId 收集诊疗申请主键（仅 {@code wkf_service_request}）。
     *
     * @param procedureIds 净剩 COMPLETED 执行记录主键
     * @return 去重保序的手术/诊疗 requestId
     */
    private LinkedHashSet<Long> collectSurgeryRequestIdsFromProcedureIds(List<Long> procedureIds) {
        LinkedHashSet<Long> requestIds = new LinkedHashSet<>();
        if (procedureIds == null || procedureIds.isEmpty()) {
            return requestIds;
        }
        LinkedHashSet<Long> distinctProcedureIds = new LinkedHashSet<>();
        for (Long procedureId : procedureIds) {
            if (procedureId != null) {
                distinctProcedureIds.add(procedureId);
            }
        }
        // 无有效 id：空集
        if (distinctProcedureIds.isEmpty()) {
            return requestIds;
        }
        List<Procedure> procedures = this.procedureQueryService.listByIds(distinctProcedureIds);
        if (procedures == null || procedures.isEmpty()) {
            return requestIds;
        }
        for (Procedure procedure : procedures) {
            if (procedure == null || procedure.getRequestId() == null) {
                continue;
            }
            // 仅诊疗申请表；药嘱执行不在本站取消路径
            if (!TableNameConstants.WKF_SERVICE_REQUEST.equals(trimToNull(procedure.getRequestTable()))) {
                continue;
            }
            requestIds.add(procedure.getRequestId());
        }
        return requestIds;
    }
}
