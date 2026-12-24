/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.outpatientlog.dto;

import com.zxplat.framework.core.application.annotation.Excel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 门诊日志报表明细行（AS-RPT-016 产品全集；院点列由前端裁剪）。
 */
@Data
@Schema(description = "门诊日志报表明细行")
public class OutpatientLogReportRowDto {

    /** 就诊主键（雪花 ID 字符串）。 */
    @Schema(description = "就诊主键")
    private String encounterId;

    /** 就诊日期（yyyy-MM-dd；业务日）。 */
    @Excel(name = "就诊日期", sort = 1)
    @Schema(description = "就诊日期")
    private String visitDate;

    /** 患者姓名。 */
    @Excel(name = "姓名", sort = 2)
    @Schema(description = "姓名")
    private String patientName;

    /** 性别展示文案。 */
    @Excel(name = "性别", sort = 3)
    @Schema(description = "性别")
    private String genderEnumText;

    /** 年龄展示文案。 */
    @Excel(name = "年龄", sort = 4)
    @Schema(description = "年龄")
    private String ageText;

    /** 证件号（身份证）。 */
    @Excel(name = "身份证号", sort = 5)
    @Schema(description = "身份证号")
    private String idCard;

    /** 职业展示文案。 */
    @Excel(name = "职业", sort = 6)
    @Schema(description = "职业")
    private String prfsEnumText;

    /** 人群分类（险种展示文案）。 */
    @Excel(name = "人群分类", sort = 7)
    @Schema(description = "人群分类")
    private String populationCategoryText;

    /**
     * 现住址（主档地址；主档空时回落读卡/预结算参保地中文名，与医生站日志同口径）。
     */
    @Excel(name = "现住址", sort = 8)
    @Schema(description = "现住址")
    private String address;

    /** 联系电话。 */
    @Excel(name = "电话", sort = 9)
    @Schema(description = "电话")
    private String phone;

    /** 发病日期文本（可为 yyyy-MM-dd 或自由文本）。 */
    @Excel(name = "发病日期", sort = 10)
    @Schema(description = "发病日期")
    private String onsetText;

    /** 初诊/复诊展示；库空时展示「初诊」（报表只读不写库）。 */
    @Excel(name = "初复诊", sort = 11)
    @Schema(description = "初复诊")
    private String firstEnumText;

    /** 初步诊断（主诊名）。 */
    @Excel(name = "初步诊断", sort = 12)
    @Schema(description = "初步诊断")
    private String preliminaryDiagnosis;

    /** 治疗方法。 */
    @Excel(name = "治疗方法", sort = 13)
    @Schema(description = "治疗方法")
    private String treatmentMethod;

    /** 健康指导。 */
    @Excel(name = "健康指导", sort = 14)
    @Schema(description = "健康指导")
    private String healthGuidance;

    /** 接诊医师姓名。 */
    @Excel(name = "医师", sort = 15)
    @Schema(description = "医师")
    private String doctorName;

    /** 科室名称。 */
    @Excel(name = "科室", sort = 16)
    @Schema(description = "科室")
    private String organizationName;
}
