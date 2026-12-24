/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.inoutdetail.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.constants.ChargeItemAmountScaleConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.framework.core.application.annotation.Excel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 住院患者入出明细报表行（IF-RPT-IOE-02/03）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院患者入出明细报表行")
public class InpatientInOutDetailRowDto {

    /** 就诊主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊主键")
    private Long encounterId;

    /** 住院号。 */
    @Excel(name = "住院号", sort = 1)
    @Schema(description = "住院号")
    private String busNo;

    /** 患者主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "患者主键")
    private Long patientId;

    /** 患者姓名。 */
    @Excel(name = "患者姓名", sort = 2)
    @Schema(description = "患者姓名")
    private String patientName;

    /** 性别展示。 */
    @Excel(name = "性别", sort = 3)
    @Schema(description = "性别展示")
    private String genderText;

    /** 年龄展示。 */
    @Excel(name = "年龄", sort = 4)
    @Schema(description = "年龄展示")
    private String ageText;

    /**
     * 身份证号（主档 {@code adm_patient.id_card}；列表/导出明文，不经住院人口学快照）。
     */
    @Excel(name = "身份证号", sort = 5)
    @Schema(description = "身份证号")
    private String idCard;

    /**
     * 手机号（主档 {@code adm_patient.phone}）。
     */
    @Excel(name = "手机号", sort = 6)
    @Schema(description = "手机号")
    private String phone;

    /**
     * 住址（主档地址全文 {@code adm_patient.address}；无地址对象则空）。
     */
    @Excel(name = "住址", sort = 7)
    @Schema(description = "住址")
    private String address;

    /** 入院科室名称。 */
    @Excel(name = "入院科室", sort = 8)
    @Schema(description = "入院科室名称")
    private String admissionOrganizationName;

    /**
     * 入院病区名称（筛选用；列表/导出不再单独成列，与 {@link #wardName} 合并展示为「病区」）。
     */
    @Schema(description = "入院病区名称")
    private String admissionWardName;

    /**
     * 病区展示：当前/末次病区；空则回落入院病区（列表/导出仅此一列「病区」）。
     */
    @Excel(name = "病区", sort = 9)
    @Schema(description = "病区展示（当前/末次，空则入院病区）")
    private String wardName;

    /** 当前/末次病房名称（结构化字段；列表/导出走 {@link #houseBedText}）。 */
    @Schema(description = "当前或末次病房")
    private String houseName;

    /** 当前/末次床位名称（结构化字段；列表/导出走 {@link #houseBedText}）。 */
    @Schema(description = "当前或末次床位")
    private String bedName;

    /**
     * 病房床位合并展示（如 {@code 518-60}）；列表/导出一列，省横向空间。
     */
    @Excel(name = "病房床位", sort = 10)
    @Schema(description = "病房床位合并展示")
    private String houseBedText;

    /**
     * 入院诊断展示（入院范围主诊目录名；描述回落；无则空）。
     */
    @Excel(name = "入院诊断", sort = 11)
    @Schema(description = "入院诊断展示")
    private String admissionDiagnosisText;

    /**
     * 出院诊断展示（出院范围主诊目录名；描述回落；无则空）。
     */
    @Excel(name = "出院诊断", sort = 12)
    @Schema(description = "出院诊断展示")
    private String dischargeDiagnosisText;

    /**
     * 是否死亡：患者主档 {@code deceased_date} 非空（死亡出院回写主档同真源）。
     */
    @Schema(description = "是否死亡")
    private boolean deceased;

    /**
     * 是否死亡展示（是/否）；列表与导出列。
     */
    @Excel(name = "是否死亡", sort = 13)
    @Schema(description = "是否死亡展示")
    private String deceasedText;

    /** 入院日。 */
    @Excel(name = "入院时间", sort = 14)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "入院时间")
    private LocalDateTime startTime;

    /** 出院日；未出院可空。 */
    @Excel(name = "出院时间", sort = 15)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "出院时间")
    private LocalDateTime endTime;

    /**
     * 住院天数：即进不计出（入院日计、出院日不计；同日 1 天）；在院未出院把今天当出院日亦不计当日。
     */
    @Excel(name = "住院天数", sort = 16)
    @Schema(description = "住院天数（即进不计出；在院亦不计当日）")
    private Integer inpatientDays;

    /** 转往科室文案；无转科可空。 */
    @Excel(name = "转往", sort = 17)
    @Schema(description = "转往科室文案")
    private String transferTargetText;

    /** 费用性质合同业务号（入院身份优先账户 → fin_contract.bus_no）。 */
    @Schema(description = "费用性质合同业务号")
    private String feeNatureContractNo;

    /** 费用性质展示（入院身份：用什么入院就是什么）。 */
    @Excel(name = "费用性质", sort = 18)
    @Schema(description = "费用性质展示")
    private String feeNatureDisplay;

    /**
     * 住院费用：待结算+已结算父行 {@code total_price} 占用合计；无占用或合计 0 → null（禁止写 0）；展示 2 位。
     */
    @Excel(name = "住院费用", sort = 19, scale = ChargeItemAmountScaleConstants.CHARGE_MONETARY_DISPLAY_SCALE)
    @Schema(description = "住院费用占用合计；空表示无费用占用")
    private BigDecimal inpatientFeeAmount;

    /** 是否存在转科（最早入院 WARD 之后仍有其它 WARD；驱动动态列，不导出）。 */
    @Schema(description = "是否已转科")
    private boolean transferred;
}
