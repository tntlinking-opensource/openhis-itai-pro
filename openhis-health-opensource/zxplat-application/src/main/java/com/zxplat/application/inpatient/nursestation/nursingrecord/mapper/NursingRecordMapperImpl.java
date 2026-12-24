/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.mapper;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingAssessmentPayloadDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingDrainagePayloadDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingGlucosePayloadDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingRecordItemPayload;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingRecordPaperHeaderDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingRecordViewModeOptionDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.request.SaveNurseStationNursingRecordRequest;
import com.zxplat.application.inpatient.nursestation.nursingrecord.request.SaveNursingRecordItemRequest;
import com.zxplat.application.inpatient.nursestation.nursingrecord.response.LoadNurseStationNursingRecordInitResponse;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.diagnosis.vitalsign.command.SaveVitalSignCommand;
import com.zxplat.domain.diagnosis.vitalsign.enums.NursingDocKindEnum;
import com.zxplat.domain.diagnosis.vitalsign.queries.VitalSignEncounterQuery;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.VitalSignConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * {@link NursingRecordMapper} 默认实现（IF-IP-NRC-01～06；护理写路径序列化 item_json）。
 */
@Component
public class NursingRecordMapperImpl implements NursingRecordMapper {

    /** JSON 序列化（省略 null，保持落库精简）。 */
    private final ObjectMapper nursingPayloadMapper = new ObjectMapper()
        .setSerializationInclusion(JsonInclude.Include.NON_NULL);

    /**
     * 构建 IF-IP-NRC-01 初始化响应。
     *
     * @param vitalSignItemOptions 术语选项
     * @return 初始化响应
     */
    @Override
    public LoadNurseStationNursingRecordInitResponse buildInitResponse(List<OptionDto> vitalSignItemOptions) {
        LoadNurseStationNursingRecordInitResponse response = new LoadNurseStationNursingRecordInitResponse();
        List<NursingRecordViewModeOptionDto> viewModeOptions = new ArrayList<>();
        // Asm：静态视图模式选项，时间轴为默认选中
        viewModeOptions.add(buildViewModeOption(
            InpatientNurseStationConstants.NURSING_RECORD_VIEW_MODE_TIMELINE,
            InpatientNurseStationConstants.NURSING_RECORD_VIEW_MODE_TIMELINE_DISPLAY,
            true));
        viewModeOptions.add(buildViewModeOption(
            InpatientNurseStationConstants.NURSING_RECORD_VIEW_MODE_PAPER,
            InpatientNurseStationConstants.NURSING_RECORD_VIEW_MODE_PAPER_DISPLAY,
            false));
        response.setViewModeOptions(viewModeOptions);
        // 业务分支：术语下拉为空时回落空列表，避免前端 NPE
        if (vitalSignItemOptions != null) {
            response.setVitalSignItemOptions(vitalSignItemOptions);
        } else {
            response.setVitalSignItemOptions(new ArrayList<>());
        }
        response.setDefaultWeekRangeDescription(
            InpatientNurseStationConstants.NURSING_RECORD_DEFAULT_WEEK_RANGE_DESCRIPTION);
        return response;
    }

    /**
     * 构建主表/明细就诊查询条件。
     *
     * @param encounterId  就诊 id
     * @param typeEnum     单据类型
     * @param recordedFrom 时点下界
     * @param recordedTo   时点上界
     * @param docKind      护理子单据种类（可空则不过滤）
     * @return 就诊查询
     */
    @Override
    public VitalSignEncounterQuery toEncounterQuery(
        Long encounterId,
        String typeEnum,
        LocalDateTime recordedFrom,
        LocalDateTime recordedTo,
        String docKind) {
        VitalSignEncounterQuery query = new VitalSignEncounterQuery();
        query.setEncounterId(encounterId);
        query.setTypeEnum(typeEnum);
        query.setRecordedAtFrom(recordedFrom);
        query.setRecordedAtTo(recordedTo);
        query.setDocKind(trimToNull(docKind));
        return query;
    }

    /**
     * 就诊快照 → 纸质单抬头 DTO。
     *
     * @param encounterSnapshot 就诊读模型
     * @return 抬头 DTO；snapshot 为 null 时返回 null
     */
    @Override
    public NursingRecordPaperHeaderDto toPaperHeaderDto(InpatientEncounterContextQueryModel encounterSnapshot) {
        // 业务分支：无就诊快照时不组装纸质单抬头
        if (encounterSnapshot == null) {
            return null;
        }
        NursingRecordPaperHeaderDto header = new NursingRecordPaperHeaderDto();
        header.setAdmitAt(encounterSnapshot.getStartTime());
        // 默认 endTime；AppService 会再用出院医嘱计划时间覆盖（防历史脏清床时刻）
        header.setDischargeAt(encounterSnapshot.getEndTime());
        header.setAge(encounterSnapshot.getAgeText());
        header.setBedNo(encounterSnapshot.getBedName());
        header.setGender(encounterSnapshot.getGenderEnum());
        header.setInpatientNo(encounterSnapshot.getEncounterBusNo());
        // 患者病历号：身份证命中主档的 busNo（评估单「病历号」）
        header.setPatientBusNo(encounterSnapshot.getPatientBusNo());
        header.setName(encounterSnapshot.getPatientName());
        header.setWardName(encounterSnapshot.getWardName());
        return header;
    }

    /**
     * 单条保存请求 → SaveVitalSignCommand（序列化 itemJson）。
     *
     * @param request     保存请求
     * @param recordedAt  已校验记录时点
     * @param vitalSignId 主表 id（可空）
     * @param busNo       业务单号
     * @param locationId  活动床 location id（可空）
     * @param recorderId  记录人 Practitioner id
     * @param operatorId  操作人 id
     * @param typeEnum    单据类型
     * @return 保存命令
     */
    @Override
    public SaveVitalSignCommand toSaveCommand(
        SaveNurseStationNursingRecordRequest request,
        LocalDateTime recordedAt,
        Long vitalSignId,
        String busNo,
        Long locationId,
        Long recorderId,
        Long operatorId,
        String typeEnum) {
        SaveVitalSignCommand command = new SaveVitalSignCommand();
        command.setId(vitalSignId);
        command.setEncounterId(request.getEncounterId());
        command.setPatientId(request.getPatientId());
        command.setRecordedAt(recordedAt);
        command.setTypeEnum(typeEnum);
        command.setBusNo(busNo);
        command.setLocationId(locationId);
        command.setRecorderId(recorderId);
        command.setOperatorId(operatorId);
        String docKindCode = NursingDocKindEnum.fromCodeOrDefaultRecord(request.getDocKind()).getCode();
        // Cmd：护理子单据种类（空白默认 RECORD）
        command.setDocKind(docKindCode);
        String remark = trimToNull(request.getConditionMeasure());
        // 业务分支：评估单将「主要护理措施」镜像到主表 remark，便于列表摘要
        if (NursingDocKindEnum.ASSESSMENT.getCode().equals(docKindCode)
            && request.getAssessmentPayload() != null) {
            String nursingMeasures = trimToNull(request.getAssessmentPayload().getNursingMeasures());
            // 业务分支：有措施文案时覆盖 remark
            if (nursingMeasures != null) {
                remark = nursingMeasures;
            }
        }
        command.setRemark(remark);
        // Asm：按 docKind 序列化评估/记录载荷 → 库内 item_json（不对外透出）
        command.setItemJson(serializeAssessmentOrRecordPayload(request, docKindCode));
        command.setItems(List.of());
        return command;
    }

    /**
     * 批量行 → 单条保存请求（复用 IF-03 写路径）。
     *
     * @param encounterId 就诊 id
     * @param patientId   患者 id
     * @param item        批量行
     * @return 单条保存请求
     */
    @Override
    public SaveNurseStationNursingRecordRequest toSaveRequest(
        Long encounterId,
        Long patientId,
        SaveNursingRecordItemRequest item) {
        SaveNurseStationNursingRecordRequest request = new SaveNurseStationNursingRecordRequest();
        request.setEncounterId(encounterId);
        request.setPatientId(patientId);
        // 业务分支：批量行可空时仅回填就诊上下文，供上层跳过或校验
        if (item == null) {
            return request;
        }
        request.setVitalSignId(item.getVitalSignId());
        request.setRecordDate(item.getRecordDate());
        request.setRecordTime(item.getRecordTime());
        request.setConsciousness(item.getConsciousness());
        request.setTemperature(item.getTemperature());
        request.setHeartRate(item.getHeartRate());
        request.setPulse(item.getPulse());
        request.setRespiratory(item.getRespiratory());
        request.setBloodPressure(item.getBloodPressure());
        request.setPupilLeft(item.getPupilLeft());
        request.setPupilRight(item.getPupilRight());
        request.setOxygenSaturation(item.getOxygenSaturation());
        request.setOxygenRate(item.getOxygenRate());
        request.setOxygenMode(item.getOxygenMode());
        request.setOxygenFlow(item.getOxygenFlow());
        request.setIntakeName(item.getIntakeName());
        request.setIntakeAmount(item.getIntakeAmount());
        request.setIntakeRoute(item.getIntakeRoute());
        request.setOutputName(item.getOutputName());
        request.setOutputAmount(item.getOutputAmount());
        request.setOutputColorCharacter(item.getOutputColorCharacter());
        request.setSkinStatus(item.getSkinStatus());
        request.setTubeCare(item.getTubeCare());
        request.setConditionMeasure(item.getConditionMeasure());
        request.setRecorderId(item.getRecorderId());
        request.setDocKind(item.getDocKind());
        request.setAssessmentPayload(item.getAssessmentPayload());
        request.setGlucosePayload(item.getGlucosePayload());
        request.setDrainagePayload(item.getDrainagePayload());
        return request;
    }

    /**
     * 合并记录日期与时间 → recordedAt。
     *
     * @param recordDate 记录日期
     * @param recordTime 记录时间
     * @return 记录时点；缺任一必填则返回 null
     */
    @Override
    public LocalDateTime toRecordedAt(LocalDate recordDate, String recordTime) {
        // 业务分支：日期或时间为空时无法合成 recorded_at
        if (recordDate == null) {
            return null;
        }
        String normalizedTime = trimToNull(recordTime);
        if (normalizedTime == null) {
            return null;
        }
        LocalTime parsedTime = parseRecordTime(normalizedTime);
        // 业务分支：时间串无法解析则拒绝合成
        if (parsedTime == null) {
            return null;
        }
        return LocalDateTime.of(recordDate, parsedTime);
    }

    /**
     * 组装视图模式选项。
     *
     * @param code             模式 code
     * @param displayText      展示文案
     * @param defaultSelected  是否默认选中
     * @return 选项 DTO
     */
    private NursingRecordViewModeOptionDto buildViewModeOption(
        String code,
        String displayText,
        boolean defaultSelected) {
        NursingRecordViewModeOptionDto option = new NursingRecordViewModeOptionDto();
        option.setCode(code);
        option.setDisplayText(displayText);
        option.setDefaultSelected(defaultSelected);
        return option;
    }

    /**
     * 按子单据种类序列化评估/血糖/记录载荷 → 明细库内 {@code item_json} 文本（不对外透出）。
     *
     * @param request     保存请求
     * @param docKindCode 已归一的 doc_kind（RECORD/ASSESSMENT/GLUCOSE/DRAINAGE）
     * @return 载荷文本
     */
    private String serializeAssessmentOrRecordPayload(
        SaveNurseStationNursingRecordRequest request,
        String docKindCode) {
        // 业务分支：评估单必须带结构化载荷，禁止误写记录扁平 JSON
        if (NursingDocKindEnum.ASSESSMENT.getCode().equals(docKindCode)) {
            // 业务分支：缺评估载荷则拒绝落库，避免空对象绕过内容校验
            if (request == null || request.getAssessmentPayload() == null) {
                throw new BusinessException(
                    ErrorCodeConstants.VITAL_SIGN_INVALID_ARGUMENT,
                    "请填写护理评估内容");
            }
            return serializeAssessmentPayload(request.getAssessmentPayload());
        }
        // 业务分支：血糖日行必须带时段载荷
        if (NursingDocKindEnum.GLUCOSE.getCode().equals(docKindCode)) {
            // 业务分支：缺血糖载荷则拒绝落库
            if (request == null || request.getGlucosePayload() == null) {
                throw new BusinessException(
                    ErrorCodeConstants.VITAL_SIGN_INVALID_ARGUMENT,
                    "请填写血糖监测内容");
            }
            return serializeGlucosePayload(request.getGlucosePayload());
        }
        // 业务分支：引流管日行必须带观测载荷
        if (NursingDocKindEnum.DRAINAGE.getCode().equals(docKindCode)) {
            // 业务分支：缺引流管载荷则拒绝落库
            if (request == null || request.getDrainagePayload() == null) {
                throw new BusinessException(
                    ErrorCodeConstants.VITAL_SIGN_INVALID_ARGUMENT,
                    "请填写引流管护理内容");
            }
            return serializeDrainagePayload(request.getDrainagePayload());
        }
        // 业务分支：记录单忽略误传的 assessment/glucose/drainagePayload，只序列化扁平护理字段
        return serializeRecordPayload(request);
    }

    /**
     * 评估结构化 DTO → 库内载荷文本。
     *
     * @param payload 评估载荷
     * @return 载荷文本
     */
    private String serializeAssessmentPayload(NursingAssessmentPayloadDto payload) {
        try {
            return nursingPayloadMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCodeConstants.VITAL_SIGN_INVALID_ARGUMENT, "护理评估内容序列化失败");
        }
    }

    /**
     * 血糖一日时段 DTO → 库内载荷文本。
     *
     * @param payload 血糖载荷
     * @return 载荷文本
     */
    private String serializeGlucosePayload(NursingGlucosePayloadDto payload) {
        try {
            return nursingPayloadMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCodeConstants.VITAL_SIGN_INVALID_ARGUMENT, "血糖监测内容序列化失败");
        }
    }

    /**
     * 引流管一日载荷 DTO → 库内载荷文本。
     *
     * @param payload 引流管载荷
     * @return 载荷文本
     */
    private String serializeDrainagePayload(NursingDrainagePayloadDto payload) {
        try {
            return nursingPayloadMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCodeConstants.VITAL_SIGN_INVALID_ARGUMENT, "引流管护理内容序列化失败");
        }
    }

    /**
     * UI 保存请求 → 护理记录库内载荷文本。
     *
     * @param request 保存请求
     * @return 载荷文本
     */
    private String serializeRecordPayload(SaveNurseStationNursingRecordRequest request) {
        NursingRecordItemPayload payload = new NursingRecordItemPayload();
        // 业务分支：request 空则写空对象
        if (request == null) {
            return VitalSignConstants.NURSING_RECORD_PAYLOAD_ITEM_VALUE;
        }
        payload.setTemperature(trimToNull(request.getTemperature()));
        payload.setPulse(trimToNull(request.getPulse()));
        payload.setRespiratory(trimToNull(request.getRespiratory()));
        payload.setHeartRate(trimToNull(request.getHeartRate()));
        payload.setOxygenSaturation(trimToNull(request.getOxygenSaturation()));
        payload.setConsciousness(trimToNull(request.getConsciousness()));
        payload.setPupilLeft(trimToNull(request.getPupilLeft()));
        payload.setPupilRight(trimToNull(request.getPupilRight()));
        payload.setOxygenMode(trimToNull(request.getOxygenMode()));
        payload.setOxygenRate(trimToNull(request.getOxygenRate()));
        payload.setOxygenFlow(trimToNull(request.getOxygenFlow()));
        payload.setIntakeName(trimToNull(request.getIntakeName()));
        payload.setIntakeAmount(trimToNull(request.getIntakeAmount()));
        payload.setIntakeRoute(trimToNull(request.getIntakeRoute()));
        payload.setOutputName(trimToNull(request.getOutputName()));
        payload.setOutputAmount(trimToNull(request.getOutputAmount()));
        payload.setOutputColorCharacter(trimToNull(request.getOutputColorCharacter()));
        payload.setSkinStatus(trimToNull(request.getSkinStatus()));
        payload.setTubeCare(trimToNull(request.getTubeCare()));
        payload.setBloodPressure(trimToNull(request.getBloodPressure()));
        payload.setConditionMeasure(trimToNull(request.getConditionMeasure()));
        try {
            return nursingPayloadMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new BusinessException(ErrorCodeConstants.VITAL_SIGN_INVALID_ARGUMENT, "护理记录内容序列化失败");
        }
    }

    /**
     * 解析记录时间字符串（HH:mm 或 HH:mm:ss）。
     *
     * @param recordTime 时间串
     * @return LocalTime；无法解析时返回 null
     */
    private LocalTime parseRecordTime(String recordTime) {
        try {
            return LocalTime.parse(recordTime, GeneralSharedConstants.TIME_HH_MM_SS_FORMATTER);
        } catch (DateTimeParseException ignored) {
            // 业务分支：前端常见 HH:mm 格式回落解析
        }
        try {
            return LocalTime.parse(recordTime, GeneralSharedConstants.TIME_HH_MM_FORMATTER);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
