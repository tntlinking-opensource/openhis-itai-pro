/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.outpatientlog.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 门诊医生站日志详情 DTO（产品字段全集；院点显隐由前端裁剪）。
 *
 * <p>对应 AS-OP-DOR-012 / IF-DOR-40～41 出参 {@code detail}。</p>
 */
@Data
@Schema(description = "门诊日志详情")
public class OutpatientLogDetailDto {

    /**
     * 就诊主键（字符串雪花 ID）。
     */
    @Schema(description = "就诊主键")
    private String encounterId;

    /**
     * 患者主键（字符串雪花 ID）。
     */
    @Schema(description = "患者主键")
    private String patientId;

    /**
     * 就诊日期展示（业务日，通常为 yyyy-MM-dd）。
     */
    @Schema(description = "就诊日期")
    private String visitDate;

    /**
     * 患者姓名。
     */
    @Schema(description = "姓名")
    private String patientName;

    /**
     * 性别码。
     */
    @Schema(description = "性别码")
    private String genderEnum;

    /**
     * 性别展示文案。
     */
    @Schema(description = "性别文案")
    private String genderEnumText;

    /**
     * 年龄展示（由生日派生，只读）。
     */
    @Schema(description = "年龄展示")
    private String ageText;

    /**
     * 出生日期（yyyy-MM-dd，可编辑回写）。
     */
    @Schema(description = "出生日期")
    private String birthDate;

    /**
     * 身份证号。
     */
    @Schema(description = "身份证号")
    private String idCard;

    /**
     * 职业码。
     */
    @Schema(description = "职业码")
    private String prfsEnum;

    /**
     * 职业展示文案。
     */
    @Schema(description = "职业文案")
    private String prfsEnumText;

    /**
     * 人群分类展示（险种文案，只读）。
     */
    @Schema(description = "人群分类")
    private String populationCategoryText;

    /**
     * 险种码（只读；禁止保存改写）。
     */
    @Schema(description = "险种码")
    private String insutype;

    /**
     * 现住址（主档 {@code Patient.address}；主档空且为医保就诊时，加载侧可回落读卡/预结算参保地中文名）。
     */
    @Schema(description = "现住址")
    private String address;

    /**
     * 联系电话。
     */
    @Schema(description = "联系电话")
    private String phone;

    /**
     * 发病日期文本。
     */
    @Schema(description = "发病日期文本")
    private String onsetText;

    /**
     * 初复诊码：{@code 1}=初诊、{@code 0}=复诊。
     */
    @Schema(description = "初复诊码")
    private String firstEnum;

    /**
     * 初复诊展示文案（初诊/复诊）。
     */
    @Schema(description = "初复诊文案")
    private String firstEnumText;

    /**
     * 初步诊断：本诊已开立诊断名称，按序换行（主诊优先）；无诊断可空。
     */
    @Schema(description = "初步诊断（全部诊断换行）")
    private String preliminaryDiagnosis;

    /**
     * 主诊定义主键（字符串；无主诊可空）。
     */
    @Schema(description = "主诊定义主键")
    private String conditionDefinitionId;

    /**
     * 治疗方法。
     */
    @Schema(description = "治疗方法")
    private String treatmentMethod;

    /**
     * 健康指导。
     */
    @Schema(description = "健康指导")
    private String healthGuidance;

    /**
     * 活动接诊医生（ADMITTER）姓名；只读。
     */
    @Schema(description = "医师姓名")
    private String doctorName;

    /**
     * 挂号/就诊科室名（辅助展示）。
     */
    @Schema(description = "科室名")
    private String organizationName;
}
