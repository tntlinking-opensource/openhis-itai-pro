/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.inpatientadmission.mapper;

import com.zxplat.application.outpatient.doctorstation.inpatientadmission.dto.AdmissionDiagnosisSubmitDto;
import com.zxplat.application.outpatient.doctorstation.inpatientadmission.request.RequestInpatientAdmissionRequest;
import com.zxplat.application.outpatient.doctorstation.inpatientadmission.response.CheckInpatientAdmissionExistsResponse;
import com.zxplat.application.outpatient.doctorstation.inpatientadmission.response.RequestInpatientAdmissionResponse;
import com.zxplat.application.outpatient.doctorstation.inpatientadmission.response.WithdrawInpatientAdmissionResponse;
import com.zxplat.domain.administration.encounter.command.AdmissionConditionItem;
import com.zxplat.domain.administration.encounter.command.RequestInpatientAdmissionCommand;
import com.zxplat.domain.administration.encounter.queries.model.OpenInpatientLineQuery;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * {@link DoctorStationInpatientAdmissionMapper} 的 Spring 装配实现：字段级搬运，不含业务分支。
 */
@Component
public class DoctorStationInpatientAdmissionMapperImpl implements DoctorStationInpatientAdmissionMapper {

    /**
     * IF-IP-REQ-01（Cmd 入参）：请求体 → 发起住院申请领域命令。
     *
     * @param request            应用层请求；调用方保证非空且已通过 Gate/Pre
     * @param resolvedPatientId  由源门诊就诊解析的患者主键
     * @return 单条 item 的批量命令
     */
    @Override
    public RequestInpatientAdmissionCommand toRequestInpatientAdmissionCommand(
        RequestInpatientAdmissionRequest request,
        Long resolvedPatientId
    ) {
        if (request == null) {
            return null;
        }
        RequestInpatientAdmissionCommand command = new RequestInpatientAdmissionCommand();
        command.setOperatorId(request.getOperatorId());
        RequestInpatientAdmissionCommand.RequestInpatientAdmissionItemCommand item =
            new RequestInpatientAdmissionCommand.RequestInpatientAdmissionItemCommand();
        item.setAmbEncounterId(request.getAmbEncounterId());
        item.setPatientId(resolvedPatientId);
        item.setTargetDepartmentId(request.getTargetDepartmentId());
        item.setWardId(request.getWardId());
        item.setRequestDoctorId(request.getRequestDoctorId());
        // 意向主治：可空；有值供登记回显 ATTENDING_DOCTOR
        item.setAttendingDoctorId(request.getAttendingDoctorId());
        item.setAdmitSourceCode(request.getAdmitSourceCode());
        item.setInWayCode(request.getInWayCode());
        // 治疗类别：trim 后透传；空白不落（默认西医由国基院点前端 override，禁止后端全院强默认）
        item.setTrtTypeCode(trimToNull(request.getTrtTypeCode()));
        item.setPriorityCode(request.getPriorityCode());
        // 办理意向：trim 后透传至住院线 charge_intent，供款台回显（空白视为未指定）
        String chargeIntent = request.getChargeIntent();
        if (chargeIntent != null) {
            String trimmedIntent = chargeIntent.trim();
            if (!trimmedIntent.isEmpty()) {
                item.setChargeIntent(trimmedIntent);
            }
        }
        item.setAdmissionDiagnoses(this.toAdmissionConditionItems(request.getAdmissionDiagnoses()));
        command.setItem(item);
        return command;
    }

    /**
     * IF-IP-REQ-01（Asm）：写侧结果 → 提交响应。
     *
     * @param encounterId 新建住院就诊主键
     * @param busNo       住院业务号
     * @param success     是否成功
     * @return 响应体
     */
    @Override
    public RequestInpatientAdmissionResponse toRequestInpatientAdmissionResponse(
        Long encounterId,
        String busNo,
        boolean success
    ) {
        RequestInpatientAdmissionResponse response = new RequestInpatientAdmissionResponse();
        response.setInpatientEncounterId(encounterId);
        response.setInpatientEncounterBusNo(busNo);
        response.setSuccess(success);
        return response;
    }

    /**
     * IF-IP-REQ-02（Asm）：只读查询模型 → 是否存在住院线响应。
     *
     * @param query 未取消住院线查询结果；调用方保证非 null
     * @return 响应体
     */
    @Override
    public CheckInpatientAdmissionExistsResponse toCheckInpatientAdmissionExistsResponse(OpenInpatientLineQuery query) {
        if (query == null) {
            return null;
        }
        CheckInpatientAdmissionExistsResponse response = new CheckInpatientAdmissionExistsResponse();
        response.setExists(query.isExists());
        response.setInpatientEncounterId(query.getEncounterId());
        response.setStatusEnum(query.getStatusEnum());
        return response;
    }

    /**
     * IF-IP-REQ-03（Asm）：撤回（软删）结果 → 响应体。
     *
     * @param inpatientEncounterId 被撤回的住院就诊主键
     * @param statusEnum           撤回前状态码（通常为 PLANNED）
     * @param success              是否成功
     * @return 响应体
     */
    @Override
    public WithdrawInpatientAdmissionResponse toWithdrawInpatientAdmissionResponse(
        Long inpatientEncounterId,
        String statusEnum,
        boolean success
    ) {
        WithdrawInpatientAdmissionResponse response = new WithdrawInpatientAdmissionResponse();
        response.setInpatientEncounterId(inpatientEncounterId);
        response.setStatusEnum(statusEnum);
        response.setSuccess(success);
        return response;
    }

    /**
     * 入院诊断提交行 → 领域命令项列表。
     *
     * @param rows 应用层诊断行；调用方保证非 null 且元素非 null（Gate 已校验）
     * @return 领域诊断项列表，无行时返回空表
     */
    private List<AdmissionConditionItem> toAdmissionConditionItems(List<AdmissionDiagnosisSubmitDto> rows) {
        List<AdmissionConditionItem> items = new ArrayList<>();
        if (rows == null) {
            return items;
        }
        for (AdmissionDiagnosisSubmitDto row : rows) {
            AdmissionConditionItem item = new AdmissionConditionItem();
            // 住院申请一律新建住院线诊断关联，不复用门诊就诊诊断行主键（防跨就诊 upsert）
            item.setEncounterDiagnosisId(null);
            item.setConditionDefinitionId(row.getConditionDefinitionId());
            item.setPrimaryFlag(row.getPrimaryFlag());
            item.setDescription(row.getDescription());
            item.setTcmFlag(row.getTcmFlag());
            item.setTcmSyndromeGroup(row.getTcmSyndromeGroup());
            items.add(item);
        }
        return items;
    }
}
