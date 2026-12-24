/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.skintestrecord.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.framework.core.application.annotation.Excel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 皮试记录报表行（IF-RPT-STR-02/03；BR-RPT-STR-008）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "皮试记录报表行")
public class SkinTestRecordReportRowDto {

    /** 皮试记录主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "皮试记录主键")
    private Long allergyRecordId;

    /** 就诊主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊主键")
    private Long encounterId;

    /** 患者主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "患者主键")
    private Long patientId;

    /** 就诊类别 code（AMB/IMP）。 */
    @Schema(description = "就诊类别 code")
    private String encounterClassCode;

    /** 门诊/住院展示。 */
    @Excel(name = "门诊住院", sort = 1)
    @Schema(description = "门诊住院展示")
    private String encounterClassText;

    /** 科室主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "科室主键")
    private Long organizationId;

    /** 科室名称。 */
    @Excel(name = "科室", sort = 2)
    @Schema(description = "科室名称")
    private String organizationName;

    /** 门诊号或住院号。 */
    @Excel(name = "门诊住院号", sort = 3)
    @Schema(description = "门诊住院号")
    private String encounterBusNo;

    /** 患者姓名。 */
    @Excel(name = "姓名", sort = 4)
    @Schema(description = "患者姓名")
    private String patientName;

    /** 性别展示。 */
    @Excel(name = "性别", sort = 5)
    @Schema(description = "性别展示")
    private String genderText;

    /** 年龄展示。 */
    @Excel(name = "年龄", sort = 6)
    @Schema(description = "年龄展示")
    private String ageText;

    /** 床位展示（住院）；门诊空。 */
    @Excel(name = "床位", sort = 7)
    @Schema(description = "床位展示")
    private String bedDisplay;

    /** 费用性质展示。 */
    @Excel(name = "费用性质", sort = 8)
    @Schema(description = "费用性质展示")
    private String feeNatureDisplay;

    /** 住院天数（住院）；门诊空。 */
    @Excel(name = "住院天数", sort = 9)
    @Schema(description = "住院天数")
    private Integer inpatientDays;

    /** 入科/入院或门诊就诊开始时间。 */
    @Excel(name = "入科入院时间", sort = 10)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "入科入院时间")
    private LocalDateTime admissionOrVisitStartTime;

    /** 主诊展示。 */
    @Excel(name = "诊断", sort = 11)
    @Schema(description = "主诊展示")
    private String diagnosisText;

    /** 药品定义主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "药品定义主键")
    private Long medicationId;

    /** 药品名称。 */
    @Excel(name = "药品", sort = 12)
    @Schema(description = "药品名称")
    private String medicationName;

    /** 开立医生主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "开立医生主键")
    private Long openDoctorId;

    /** 开立医生姓名。 */
    @Excel(name = "开立医生", sort = 13)
    @Schema(description = "开立医生姓名")
    private String openDoctorName;

    /** 皮试检查是否已执行。 */
    @Schema(description = "是否已执行")
    private Boolean executedFlag;

    /** 执行状态展示。 */
    @Excel(name = "执行状态", sort = 14)
    @Schema(description = "执行状态展示")
    private String executedStatusText;

    /** 批号。 */
    @Excel(name = "批号", sort = 15)
    @Schema(description = "批号")
    private String lotNumber;

    /** 临床状态 code。 */
    @Schema(description = "临床状态 code")
    private String clinicalStatusCode;

    /** 临床结果展示。 */
    @Excel(name = "临床结果", sort = 16)
    @Schema(description = "临床结果展示")
    private String clinicalStatusText;

    /** 执行护士主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "执行护士主键")
    private Long practitionerId;

    /** 执行护士姓名。 */
    @Excel(name = "执行护士", sort = 17)
    @Schema(description = "执行护士姓名")
    private String practitionerName;

    /** 核对护士主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "核对护士主键")
    private Long checkPractitionerId;

    /** 核对护士姓名。 */
    @Excel(name = "核对护士", sort = 18)
    @Schema(description = "核对护士姓名")
    private String checkPractitionerName;

    /** 开始时间（recorded_date）。 */
    @Excel(name = "开始时间", sort = 19)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "开始时间")
    private LocalDateTime recordedDate;

    /** 结束时间（last_reaction_occurrence）。 */
    @Excel(name = "结束时间", sort = 20)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "结束时间")
    private LocalDateTime lastReactionOccurrence;

    /** 反应描述（备注）。 */
    @Excel(name = "反应描述", sort = 21)
    @Schema(description = "反应描述")
    private String description;

    /** 皮试检查服务申请主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "皮试检查 SR 主键")
    private Long requestId;

    /** 皮试药 MedicationRequest 主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "皮试药申请主键")
    private Long medicationRequestId;
}
