/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.outpatientlog.mapper;

import com.zxplat.application.outpatient.doctorstation.outpatientlog.dto.OutpatientLogDetailDto;
import com.zxplat.application.outpatient.doctorstation.outpatientlog.response.SaveOutpatientLogResponse;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientLogQueryModel;
import com.zxplat.domain.administration.patient.queries.model.PatientCoreQueryModel;
import com.zxplat.domain.share.constants.EncounterConstants;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * {@link DoctorStationOutpatientLogMapper} 手写实现：字段级搬运与展示派生，不含业务写分支。
 */
@Component
public class DoctorStationOutpatientLogMapperImpl implements DoctorStationOutpatientLogMapper {

    /** 业务日/生日展示格式。 */
    private static final DateTimeFormatter DATE_DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /**
     * IF-DOR-40/41（Asm）：日志读模型 + 患者核心 + 展示 enrich → 详情 DTO。
     *
     * @param logModel                 就诊日志读模型；调用方保证非空
     * @param patient                  患者核心档案；可空
     * @param populationCategoryText   人群分类展示文案；可空
     * @param insutype                 险种码；可空
     * @param doctorName               接诊医生姓名；可空
     * @param organizationName         科室名；可空
     * @param ageText                  年龄展示；可空
     * @param genderEnumText           性别文案；可空
     * @param prfsEnumText             职业文案；可空
     * @param preliminaryDiagnosis     初步诊断主诊名；可空
     * @return 详情 DTO；{@code logModel} 为空时返回 null
     */
    @Override
    public OutpatientLogDetailDto toDetailDto(
        OutpatientLogQueryModel logModel,
        PatientCoreQueryModel patient,
        String populationCategoryText,
        String insutype,
        String doctorName,
        String organizationName,
        String ageText,
        String genderEnumText,
        String prfsEnumText,
        String preliminaryDiagnosis
    ) {
        // 无读模型无法装配详情
        if (logModel == null) {
            return null;
        }
        OutpatientLogDetailDto dto = new OutpatientLogDetailDto();
        // 就诊侧主键与扩展字段直映
        if (logModel.getEncounterId() != null) {
            dto.setEncounterId(String.valueOf(logModel.getEncounterId()));
        }
        if (logModel.getPatientId() != null) {
            dto.setPatientId(String.valueOf(logModel.getPatientId()));
        }
        dto.setVisitDate(this.formatVisitDate(logModel.getStartTime()));
        dto.setOnsetText(logModel.getOnsetText());
        dto.setTreatmentMethod(logModel.getTreatmentMethod());
        dto.setHealthGuidance(logModel.getHealthGuidance());
        dto.setFirstEnum(logModel.getFirstEnum());
        dto.setFirstEnumText(this.resolveFirstEnumText(logModel.getFirstEnum()));
        // 主诊定义 ID 字符串化；名称由调用方已解析
        if (logModel.getPrimaryConditionDefinitionId() != null) {
            dto.setConditionDefinitionId(String.valueOf(logModel.getPrimaryConditionDefinitionId()));
        }
        dto.setPreliminaryDiagnosis(preliminaryDiagnosis);
        // 患者人口学：有档案则填；无则保持空
        if (patient != null) {
            dto.setPatientName(patient.getName());
            dto.setGenderEnum(patient.getGenderEnum());
            dto.setIdCard(patient.getIdCard());
            dto.setPrfsEnum(patient.getPrfsEnum());
            dto.setAddress(patient.getAddress());
            dto.setPhone(patient.getPhone());
            // 生日格式化为前端可编日期串
            if (patient.getBirthDate() != null) {
                dto.setBirthDate(patient.getBirthDate().format(DATE_DISPLAY));
            }
        }
        dto.setGenderEnumText(genderEnumText);
        dto.setPrfsEnumText(prfsEnumText);
        dto.setAgeText(ageText);
        dto.setPopulationCategoryText(populationCategoryText);
        dto.setInsutype(insutype);
        dto.setDoctorName(doctorName);
        dto.setOrganizationName(organizationName);
        return dto;
    }

    /**
     * IF-DOR-41（Asm）：详情 DTO → 保存响应。
     *
     * @param detail 写后刷新的详情
     * @return 保存响应
     */
    @Override
    public SaveOutpatientLogResponse toSaveResponse(OutpatientLogDetailDto detail) {
        SaveOutpatientLogResponse response = new SaveOutpatientLogResponse();
        response.setDetail(detail);
        return response;
    }

    /**
     * 就诊开始时刻 → 业务日展示串。
     *
     * @param startTime 就诊开始时间；空则返回 null
     * @return yyyy-MM-dd 或 null
     */
    private String formatVisitDate(LocalDateTime startTime) {
        // 无开始时间则不展示就诊日
        if (startTime == null) {
            return null;
        }
        LocalDate businessDay = startTime.toLocalDate();
        return businessDay.format(DATE_DISPLAY);
    }

    /**
     * 初复诊码 → 展示文案（术语 fstdiag）。
     *
     * @param firstEnum {@code 1}/{@code 0}；其它或空返回 null
     * @return 初诊/复诊 或 null
     */
    private String resolveFirstEnumText(String firstEnum) {
        // 初诊
        if (EncounterConstants.FIRST_ENUM_FIRST_VISIT.equals(firstEnum)) {
            return "初诊";
        }
        // 复诊
        if (EncounterConstants.FIRST_ENUM_FOLLOW_UP.equals(firstEnum)) {
            return "复诊";
        }
        return null;
    }
}
