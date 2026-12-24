/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.outpatientlog.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * IF-DOR-41：保存门诊医生站日志请求。
 *
 * <p>院点可见必填由前端经 {@code requiredFieldKeys} 声明；禁止携带险种/人群分类改写入参（BR-DOR-LOG-004）。</p>
 */
@Data
@Schema(description = "医生站-保存门诊日志请求")
public class SaveOutpatientLogRequest {

    /**
     * 门诊就诊主键（字符串雪花 ID）。
     */
    @Schema(description = "就诊主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private String encounterId;

    /**
     * 患者主键（字符串雪花 ID）；须与就诊归属一致。
     */
    @Schema(description = "患者主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private String patientId;

    /**
     * 当前院点可见且必填的字段键集合（与请求字段名对齐，如 {@code patientName}/{@code firstEnum}）。
     */
    @Schema(description = "可见必填字段键列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> requiredFieldKeys;

    /**
     * 患者姓名；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "姓名")
    private String patientName;

    /**
     * 性别码（AdministrativeGender code）；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "性别码")
    private String genderEnum;

    /**
     * 出生日期（yyyy-MM-dd）；年龄由读侧派生；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "出生日期")
    private String birthDate;

    /**
     * 身份证号；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "身份证号")
    private String idCard;

    /**
     * 职业码（prfs / OccupationType）；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "职业码")
    private String prfsEnum;

    /**
     * 现住址全文；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "现住址")
    private String address;

    /**
     * 联系电话；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "联系电话")
    private String phone;

    /**
     * 发病日期文本（日期串或手写）；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "发病日期文本")
    private String onsetText;

    /**
     * 初复诊码：{@code 1}=初诊、{@code 0}=复诊；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "初复诊码")
    private String firstEnum;

    /**
     * 初步诊断名称。加载侧为全部诊断换行文案；含换行时保存侧忽略、不回写主诊描述。
     */
    @Schema(description = "初步诊断")
    private String preliminaryDiagnosis;

    /**
     * 主诊定义主键（字符串雪花 ID）；有则按定义挂诊断，可空。
     */
    @Schema(description = "主诊定义主键")
    private String conditionDefinitionId;

    /**
     * 治疗方法纯文本；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "治疗方法")
    private String treatmentMethod;

    /**
     * 健康指导纯文本；出现在 requiredFieldKeys 时必填。
     */
    @Schema(description = "健康指导")
    private String healthGuidance;
}
