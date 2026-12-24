/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.assembler;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingAssessmentPayloadDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingDrainagePayloadDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingGlucosePayloadDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingRecordItemPayload;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingRecordRowDto;
import com.zxplat.domain.diagnosis.vitalsign.enums.NursingDocKindEnum;
import com.zxplat.domain.diagnosis.vitalsign.queries.model.VitalSignDetailRowQueryModel;
import com.zxplat.domain.diagnosis.vitalsign.queries.model.VitalSignHeaderQueryModel;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.VitalSignConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 护理记录主表 + payload 明细装配为对外 UI 行（IF-IP-NRC-02/06）。
 *
 * <p>读侧将库内 {@code item_json} 反序列化为结构化 DTO
 * （记录扁平列 / 评估 {@link NursingAssessmentPayloadDto} / 血糖 {@link NursingGlucosePayloadDto}
 * / 引流管 {@link NursingDrainagePayloadDto}），
 * <strong>禁止</strong> API 透出 JSON 字符串。</p>
 */
@Slf4j
@Component
public class NursingRecordRowAssembler {

    /** JSON 反序列化（评估与记录字段不同，忽略未知属性）。 */
    private final ObjectMapper objectMapper = new ObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /**
     * 主表与明细装配为 UI 行列表。
     *
     * @param headers          主表读模型
     * @param details          明细读模型
     * @param sortAsc          是否升序（纸质 true，时间轴 false）
     * @param recorderNameById 记录人 id → 展示名
     * @return UI 行列表
     */
    public List<NursingRecordRowDto> pivot(
        List<VitalSignHeaderQueryModel> headers,
        List<VitalSignDetailRowQueryModel> details,
        boolean sortAsc,
        Map<Long, String> recorderNameById) {
        List<NursingRecordRowDto> rows = new ArrayList<>();
        // 业务分支：无主表则空列表
        if (headers == null || headers.isEmpty()) {
            return rows;
        }
        Map<Long, List<VitalSignDetailRowQueryModel>> detailsByHeaderId = groupDetailsByHeaderId(details);
        // 逐主表行解析 payload → UI 列
        for (VitalSignHeaderQueryModel header : headers) {
            // 业务分支：缺主表 id 的脏行跳过
            if (header == null || header.getId() == null) {
                continue;
            }
            List<VitalSignDetailRowQueryModel> headerDetails = detailsByHeaderId.get(header.getId());
            rows.add(toRowDto(header, headerDetails, recorderNameById));
        }
        Comparator<NursingRecordRowDto> comparator = Comparator
            .comparing(NursingRecordRowDto::getRecordDate, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(NursingRecordRowDto::getRecordTime, Comparator.nullsLast(Comparator.naturalOrder()));
        // 业务分支：时间轴默认 recorded_at 降序（BR-IP-NRC-010）
        if (!sortAsc) {
            comparator = comparator.reversed();
        }
        rows.sort(comparator);
        return rows;
    }

    /**
     * 单条主表 + 明细 → UI 行（记录扁平 / 评估结构化）。
     *
     * @param header           主表读模型
     * @param details          该主表下明细
     * @param recorderNameById 记录人展示名映射
     * @return UI 行；header 为 null 时返回 null
     */
    public NursingRecordRowDto toRowDto(
        VitalSignHeaderQueryModel header,
        List<VitalSignDetailRowQueryModel> details,
        Map<Long, String> recorderNameById) {
        // 业务分支：无主表无法装配
        if (header == null) {
            return null;
        }
        NursingRecordRowDto row = new NursingRecordRowDto();
        row.setVitalSignId(header.getId());
        row.setDocKind(header.getDocKind());
        LocalDateTime recordedAt = header.getRecordedAt();
        // 业务分支：有 recorded_at 时拆成纸质日期/时间列
        if (recordedAt != null) {
            row.setRecordDate(recordedAt.toLocalDate());
            row.setRecordTime(recordedAt.format(GeneralSharedConstants.TIME_HH_MM_FORMATTER));
        }
        // 默认病情观察取主表 remark；记录 payload 有 conditionMeasure 时覆盖
        row.setConditionMeasure(header.getRemark());
        // 业务分支：有记录人则回填展示名
        if (header.getRecorderId() != null && recorderNameById != null) {
            row.setNurseSignature(recorderNameById.get(header.getRecorderId()));
        }
        String rawPayloadText = resolveRawPayloadText(details);
        // 业务分支：评估单解析为结构化载荷，禁止透出 JSON 串
        if (NursingDocKindEnum.ASSESSMENT.getCode().equals(header.getDocKind())) {
            row.setAssessmentPayload(resolveAssessmentPayload(rawPayloadText));
            return row;
        }
        // 业务分支：血糖日行解析为时段载荷，禁止透出 JSON 串
        if (NursingDocKindEnum.GLUCOSE.getCode().equals(header.getDocKind())) {
            row.setGlucosePayload(resolveGlucosePayload(rawPayloadText));
            return row;
        }
        // 业务分支：引流管日行解析为观测载荷，禁止透出 JSON 串
        if (NursingDocKindEnum.DRAINAGE.getCode().equals(header.getDocKind())) {
            row.setDrainagePayload(resolveDrainagePayload(rawPayloadText));
            return row;
        }
        NursingRecordItemPayload payload = resolveRecordPayload(rawPayloadText);
        // 业务分支：无记录 payload 时仅回填主表头字段
        if (payload == null) {
            return row;
        }
        applyPayload(row, payload);
        return row;
    }

    /**
     * 取护理 payload 明细行的原始 {@code item_json} 文本（仅内部解析用，不对外透出）。
     *
     * @param details 明细行
     * @return 载荷文本；无则 null
     */
    private String resolveRawPayloadText(List<VitalSignDetailRowQueryModel> details) {
        // 业务分支：无明细则无 payload
        if (details == null || details.isEmpty()) {
            return null;
        }
        for (VitalSignDetailRowQueryModel detail : details) {
            // 业务分支：跳过空行
            if (detail == null) {
                continue;
            }
            // 业务分支：仅识别护理 payload 自然键行
            if (!VitalSignConstants.NURSING_RECORD_PAYLOAD_TERM_CODE.equals(detail.getTermCode())
                || !VitalSignConstants.NURSING_RECORD_PAYLOAD_ITEM_CODE.equals(detail.getItemCode())) {
                continue;
            }
            return trimToNull(detail.getItemJson());
        }
        return null;
    }

    /**
     * 评估库内载荷文本 → 结构化出参 DTO。
     *
     * @param rawPayloadText 库内 item_json 文本
     * @return 评估载荷；空或解析失败返回空对象
     */
    private NursingAssessmentPayloadDto resolveAssessmentPayload(String rawPayloadText) {
        // 业务分支：无文本时返回空评估对象，便于前端清空表单
        if (trimToNull(rawPayloadText) == null) {
            return new NursingAssessmentPayloadDto();
        }
        try {
            return objectMapper.readValue(rawPayloadText, NursingAssessmentPayloadDto.class);
        } catch (Exception ex) {
            log.warn("nursing assessment item_json parse failed", ex);
            return new NursingAssessmentPayloadDto();
        }
    }

    /**
     * 血糖库内载荷文本 → 一日时段出参 DTO。
     *
     * @param rawPayloadText 库内 item_json 文本
     * @return 血糖载荷；空或解析失败返回空对象
     */
    private NursingGlucosePayloadDto resolveGlucosePayload(String rawPayloadText) {
        // 业务分支：无文本时返回空对象，便于前端空白行
        if (trimToNull(rawPayloadText) == null) {
            return new NursingGlucosePayloadDto();
        }
        try {
            return objectMapper.readValue(rawPayloadText, NursingGlucosePayloadDto.class);
        } catch (Exception ex) {
            log.warn("nursing glucose item_json parse failed", ex);
            return new NursingGlucosePayloadDto();
        }
    }

    /**
     * 引流管库内载荷文本 → 一日观测出参 DTO。
     *
     * @param rawPayloadText 库内 item_json 文本
     * @return 引流管载荷；空或解析失败返回空对象
     */
    private NursingDrainagePayloadDto resolveDrainagePayload(String rawPayloadText) {
        // 业务分支：无文本时返回空对象，便于前端空白行
        if (trimToNull(rawPayloadText) == null) {
            return new NursingDrainagePayloadDto();
        }
        try {
            return objectMapper.readValue(rawPayloadText, NursingDrainagePayloadDto.class);
        } catch (Exception ex) {
            log.warn("nursing drainage item_json parse failed", ex);
            return new NursingDrainagePayloadDto();
        }
    }

    /**
     * 护理记录库内载荷文本 → 扁平 payload。
     *
     * @param rawPayloadText 库内 item_json 文本
     * @return 载荷；无文本返回 null；解析失败返回空载荷
     */
    private NursingRecordItemPayload resolveRecordPayload(String rawPayloadText) {
        // 业务分支：无文本视为无明细载荷
        if (trimToNull(rawPayloadText) == null) {
            return null;
        }
        try {
            return objectMapper.readValue(rawPayloadText, NursingRecordItemPayload.class);
        } catch (Exception ex) {
            log.warn("nursing record item_json parse failed", ex);
            return new NursingRecordItemPayload();
        }
    }

    /**
     * 将记录 payload 字段写回对外行 DTO。
     *
     * @param row     目标行
     * @param payload 已解析载荷
     */
    private void applyPayload(NursingRecordRowDto row, NursingRecordItemPayload payload) {
        row.setTemperature(payload.getTemperature());
        row.setPulse(payload.getPulse());
        row.setRespiratory(payload.getRespiratory());
        row.setHeartRate(payload.getHeartRate());
        row.setOxygenSaturation(payload.getOxygenSaturation());
        row.setConsciousness(payload.getConsciousness());
        row.setPupilLeft(payload.getPupilLeft());
        row.setPupilRight(payload.getPupilRight());
        row.setOxygenMode(payload.getOxygenMode());
        row.setOxygenRate(payload.getOxygenRate());
        row.setOxygenFlow(payload.getOxygenFlow());
        row.setIntakeName(payload.getIntakeName());
        row.setIntakeAmount(payload.getIntakeAmount());
        row.setIntakeRoute(payload.getIntakeRoute());
        row.setOutputName(payload.getOutputName());
        row.setOutputAmount(payload.getOutputAmount());
        row.setOutputColorCharacter(payload.getOutputColorCharacter());
        row.setSkinStatus(payload.getSkinStatus());
        row.setTubeCare(payload.getTubeCare());
        row.setBloodPressure(payload.getBloodPressure());
        // 业务分支：JSON 内病情观察优先于主表 remark
        if (trimToNull(payload.getConditionMeasure()) != null) {
            row.setConditionMeasure(payload.getConditionMeasure());
        }
    }

    /**
     * 按主表 id 分组明细行。
     *
     * @param details 明细列表
     * @return 主表 id → 明细列表
     */
    private Map<Long, List<VitalSignDetailRowQueryModel>> groupDetailsByHeaderId(
        List<VitalSignDetailRowQueryModel> details) {
        Map<Long, List<VitalSignDetailRowQueryModel>> grouped = new HashMap<>();
        // 业务分支：无明细则空分组
        if (details == null) {
            return grouped;
        }
        for (VitalSignDetailRowQueryModel detail : details) {
            // 业务分支：缺主表 id 的孤儿明细跳过
            if (detail == null || detail.getVitalSignId() == null) {
                continue;
            }
            List<VitalSignDetailRowQueryModel> bucket = grouped.get(detail.getVitalSignId());
            // 业务分支：首次出现该主表 id 时建桶
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(detail.getVitalSignId(), bucket);
            }
            bucket.add(detail);
        }
        return grouped;
    }
}
