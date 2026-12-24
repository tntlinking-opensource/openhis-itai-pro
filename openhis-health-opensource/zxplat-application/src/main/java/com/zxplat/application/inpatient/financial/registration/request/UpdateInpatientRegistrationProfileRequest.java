/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.registration.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 住院登记后补录患者/就诊信息请求（IF-IP-REG-10）。
 *
 * <p>款员非一次性填齐：已登记后在「查看」弹窗继续完善；保存后同步病案首页人口学。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院登记后补录信息请求")
public class UpdateInpatientRegistrationProfileRequest {

    /** 住院就诊主键。 */
    @Schema(description = "住院就诊主键", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long encounterId;

    /** 患者主键；可空时从就诊解析。 */
    @Schema(description = "患者主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long patientId;

    /** 患者姓名。 */
    @Schema(description = "患者姓名")
    private String patientName;

    /** 性别 code。 */
    @Schema(description = "性别 code")
    private String genderEnum;

    /** 出生日期。 */
    @Schema(description = "出生日期")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    private LocalDateTime birthDate;

    /** 身份证号。 */
    @Schema(description = "身份证号")
    private String idCard;

    /** 联系电话。 */
    @Schema(description = "联系电话")
    private String phone;

    /** 国籍编码。 */
    @Schema(description = "国籍编码")
    private String countryCode;

    /** 民族编码。 */
    @Schema(description = "民族编码")
    private String nationalityCode;

    /** 籍贯（省市区 code 斜杠）。 */
    @Schema(description = "籍贯")
    private String nativePlace;

    /** 婚姻状况编码。 */
    @Schema(description = "婚姻状况编码")
    private String maritalStatusEnum;

    /** 职业编码。 */
    @Schema(description = "职业编码")
    private String prfsEnum;

    /** 现住址详址。 */
    @Schema(description = "现住址详细地址")
    private String address;

    /** 现住址省。 */
    @Schema(description = "现住址省")
    private String addressProvince;

    /** 现住址市。 */
    @Schema(description = "现住址市")
    private String addressCity;

    /** 现住址区县。 */
    @Schema(description = "现住址区县")
    private String addressDistrict;

    /** 现住址街道。 */
    @Schema(description = "现住址街道")
    private String addressStreet;

    /** 工作单位。 */
    @Schema(description = "工作单位")
    private String workCompany;

    /** 联系人姓名。 */
    @Schema(description = "联系人姓名")
    private String linkName;

    /** 联系人关系编码。 */
    @Schema(description = "联系人关系编码")
    private Integer linkRelationCode;

    /** 联系人电话。 */
    @Schema(description = "联系人电话")
    private String linkTelcom;

    /** 联系人地址（紧急联系人住址；→ 病案 {@code coner_addr}）。 */
    @Schema(description = "联系人地址")
    private String linkAddr;

    /** 出生地省市区 codes（斜杠；写入患者 address_extend）。 */
    @Schema(description = "出生地省市区 codes")
    private String birplcCodes;

    /** 出生地中文地名。 */
    @Schema(description = "出生地中文地名")
    private String birplcName;

    /** 户口地址省市区 codes。 */
    @Schema(description = "户口地址省市区 codes")
    private String resdAddrCodes;

    /** 户口详细地址。 */
    @Schema(description = "户口详细地址")
    private String resdAddrDetail;

    /** 户口邮编。 */
    @Schema(description = "户口邮编")
    private String resdAddrPoscode;

    /**
     * 现住址邮编；写入患者 {@code address_extend.currAddrPoscode}，对齐病案首页 {@code curr_addr_poscode}。
     *
     * <p>登记弹窗仅采一个邮编：前端提交时与户口邮编同值双写。</p>
     */
    @Schema(description = "现住址邮编")
    private String currAddrPoscode;

    /** 入院途径 code。 */
    @Schema(description = "入院途径 code")
    private String inWayCode;

    /**
     * 治疗类别字典码（医保 {@code trt_type}）；null=不改。
     */
    @Schema(description = "治疗类别 code")
    private String trtTypeCode;

    /** 病情优先级 code。 */
    @Schema(description = "病情优先级 code")
    private String priorityEnum;

    /** 主治医生医务人员 ID。 */
    @Schema(description = "主治医生医务人员 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long attendingDoctorId;

    /** 操作人。 */
    @Schema(description = "操作人 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long operatorId;
}
