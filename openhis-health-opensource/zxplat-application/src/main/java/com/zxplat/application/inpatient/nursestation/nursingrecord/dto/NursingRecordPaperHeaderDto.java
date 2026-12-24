/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.dto;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 护理记录纸质单抬头 DTO（IF-IP-NRC-02，取自 Encounter 读模型）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "护理记录纸质单抬头")
public class NursingRecordPaperHeaderDto {

    /** 入院时间。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "入院时间")
    private LocalDateTime admitAt;

    /** 年龄。 */
    @Schema(description = "年龄")
    private String age;

    /** 床号。 */
    @Schema(description = "床号")
    private String bedNo;

    /** 出院时间（业务真源：出院医嘱计划时间 / Encounter.endTime；非清床时刻）。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "出院时间（计划出院时间）")
    private LocalDateTime dischargeAt;

    /** 性别。 */
    @Schema(description = "性别")
    private String gender;

    /** 住院号（就诊 busNo）。 */
    @Schema(description = "住院号")
    private String inpatientNo;

    /**
     * 患者病历号（主档 {@code busNo}；身份证命中患者时带回；评估单「病历号」取此值）。
     */
    @Schema(description = "患者病历号")
    private String patientBusNo;

    /**
     * 病案号（病案主档 {@code medcasno}，如 CR*；可空）。
     */
    @Schema(description = "病案号")
    private String medcasno;

    /** 患者姓名。 */
    @Schema(description = "患者姓名")
    private String name;

    /** 病区名称。 */
    @Schema(description = "病区名称")
    private String wardName;
}
