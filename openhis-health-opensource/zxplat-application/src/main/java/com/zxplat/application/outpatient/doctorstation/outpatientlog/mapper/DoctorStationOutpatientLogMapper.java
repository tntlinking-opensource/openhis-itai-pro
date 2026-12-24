/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.outpatientlog.mapper;

import com.zxplat.application.outpatient.doctorstation.outpatientlog.dto.OutpatientLogDetailDto;
import com.zxplat.application.outpatient.doctorstation.outpatientlog.response.SaveOutpatientLogResponse;
import com.zxplat.domain.administration.encounter.queries.model.OutpatientLogQueryModel;
import com.zxplat.domain.administration.patient.queries.model.PatientCoreQueryModel;

/**
 * 门诊医生站日志：读模型/患者档案 → 详情 DTO 与保存响应装配。
 *
 * <p>禁止承载业务流程判断；Gate/Cmd 在 {@code DoctorStationOutpatientLogAppService}。</p>
 */
public interface DoctorStationOutpatientLogMapper {

    /**
     * IF-DOR-40/41（Asm）：日志读模型 + 患者核心 + 展示 enrich → 详情 DTO。
     *
     * @param logModel                 就诊日志读模型；调用方保证非空
     * @param patient                  患者核心档案；可空（仅有就诊侧字段时）
     * @param populationCategoryText   人群分类展示文案（险种 label）；可空
     * @param insutype                 险种码；可空
     * @param doctorName               接诊医生姓名；可空
     * @param organizationName         科室名；可空
     * @param ageText                  年龄展示；可空
     * @param genderEnumText           性别文案；可空
     * @param prfsEnumText             职业文案；可空
     * @param preliminaryDiagnosis     初步诊断主诊名；可空
     * @return 详情 DTO；{@code logModel} 为空时返回 null
     */
    OutpatientLogDetailDto toDetailDto(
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
    );

    /**
     * IF-DOR-41（Asm）：详情 DTO → 保存响应。
     *
     * @param detail 写后刷新的详情
     * @return 保存响应
     */
    SaveOutpatientLogResponse toSaveResponse(OutpatientLogDetailDto detail);
}
