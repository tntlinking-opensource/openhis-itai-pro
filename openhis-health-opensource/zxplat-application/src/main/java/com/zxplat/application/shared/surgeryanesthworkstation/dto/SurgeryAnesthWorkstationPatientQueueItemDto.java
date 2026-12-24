/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.surgeryanesthworkstation.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.shared.inpatient.InpatientAccountBalanceDisplayDtoApplier;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 手麻工作站左侧患者卡片行（手术站 / 麻醉站共用字段）。
 *
 * <p>患者范围由手麻科室管辖；卡片展示口径对齐护士站队列主信息
 * （费用性质/险种/诊断/余额/病房/医护），不含待校待执任务计数。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "手麻工作站患者队列行")
public class SurgeryAnesthWorkstationPatientQueueItemDto
    implements InpatientAccountBalanceDisplayDtoApplier.AccountBalanceDisplayTarget {

    /** 就诊主键。 */
    @Schema(description = "就诊主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long encounterId;

    /** 就诊默认挂账账户主键（医保优先；划价/执行回传）。 */
    @Schema(description = "就诊默认挂账账户主键（医保优先）")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long accountId;

    /** 住院号。 */
    @Schema(description = "住院号")
    private String encounterBusNo;

    /** 就诊状态 code。 */
    @Schema(description = "就诊状态 code")
    private String statusEnum;

    /** 就诊状态展示。 */
    @Schema(description = "就诊状态展示")
    private String statusEnumText;

    /** 患者主键。 */
    @Schema(description = "患者主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long patientId;

    /** 患者姓名。 */
    @Schema(description = "患者姓名")
    private String patientName;

    /** 性别 code。 */
    @Schema(description = "性别 code")
    private String genderEnum;

    /** 性别展示。 */
    @Schema(description = "性别展示")
    private String genderEnumText;

    /** 年龄文本。 */
    @Schema(description = "年龄文本")
    private String ageText;

    /**
     * 身份证号（完整号；读模型未投影，由队列按患者主键批量回填，与医生站/护士站同口径）。
     */
    @Schema(description = "身份证号")
    private String idCard;

    /**
     * 联系电话（读模型未投影，由队列按患者主键批量回填）。
     */
    @Schema(description = "联系电话")
    private String phone;

    /** 入院科室主键（手麻科室轴）。 */
    @Schema(description = "入院科室主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long organizationId;

    /** 入院科室名称。 */
    @Schema(description = "入院科室名称")
    private String organizationName;

    /** 病区主键。 */
    @Schema(description = "病区主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long wardId;

    /** 病区名称。 */
    @Schema(description = "病区名称")
    private String wardName;

    /** 病房名称（床位上级 HOUSE）。 */
    @Schema(description = "病房名称")
    private String houseName;

    /** 床位主键。 */
    @Schema(description = "床位主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long bedId;

    /** 床号展示。 */
    @Schema(description = "床号展示")
    private String bedName;

    /** 入院时间。 */
    @Schema(description = "入院时间")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    private LocalDateTime startTime;

    /** 费用性质/合同展示名（医保优先合同）。 */
    @Schema(description = "费用性质展示名")
    private String contractDisplay;

    /** 险种类别（医保账户 insutype，如 310/390）。 */
    @Schema(description = "险种类别 code")
    private String insutype;

    /** 诊断摘要（住院读模型 diagnosisJson 拼装，与护士站同口径）。 */
    @Schema(description = "诊断摘要")
    private String diagnosisSummary;

    /** 主治医生姓名。 */
    @Schema(description = "主治医生姓名")
    private String attendingDoctorName;

    /** 责任护士姓名。 */
    @Schema(description = "责任护士姓名")
    private String primaryNurseName;

    /**
     * 账户余额展示模式（与护士站队列同源；常态双数 / 反结待再结等）。
     */
    @Schema(description = "账户余额展示模式")
    private String accountBalanceDisplayMode;

    /** 预交金净值（个人现金户口径）。 */
    @Schema(description = "预交金净值")
    private BigDecimal prepayNetBalance;

    /** 待结算费用合计（未结 Charge 行额合计）。 */
    @Schema(description = "待结算费用合计")
    private BigDecimal pendingSettlementTotal;

    /**
     * 展示余额（个人现金户余额 − 待结算；与护士站 IF-IP-NUR-02 同口径）。
     */
    @Schema(description = "展示余额")
    private BigDecimal availableBalance;

    /** 与 availableBalance 同值，兼容护士站信息条字段名。 */
    @Schema(description = "账户余额（兼容字段）")
    private BigDecimal accountBalance;

    /** 余额主展示文案。 */
    @Schema(description = "余额主展示文案")
    private String accountBalanceSummaryText;

    /** 余额副展示文案。 */
    @Schema(description = "余额副展示文案")
    private String accountBalanceSubText;

    /** 低余额预警。 */
    @Schema(description = "低余额预警")
    private Boolean lowBalanceWarning;

    /** 累计已支付金额。 */
    @Schema(description = "累计已支付金额")
    private BigDecimal paidAmount;
}
