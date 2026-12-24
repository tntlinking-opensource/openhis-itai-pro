/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.charge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 门诊收费队列行 DTO。
 */
@Data
@Accessors(chain = true)
@Schema(description = "门诊收费队列行")
public class ChargeQueueRowDto {

    /** 就诊 ID。 */
    @Schema(description = "就诊 ID")
    private Long encounterId;

    /** 就诊业务号。 */
    @Schema(description = "就诊业务号")
    private String encounterBusNo;

    /** 患者主键。 */
    @Schema(description = "患者 ID")
    private Long patientId;

    /** 患者姓名。 */
    @Schema(description = "患者姓名")
    private String patientName;

    /**
     * 患者身份证号（BR-OPC-035：前端读卡后与 1101 certno 比对）。
     *
     * <p>来自就诊上下文主档；可能为空（临时建档）。</p>
     */
    @Schema(description = "患者身份证号")
    private String idCard;

    /** 性别编码。 */
    @Schema(description = "性别编码")
    private String genderCode;

    /** 性别展示（AdministrativeGender.display）。 */
    @Schema(description = "性别展示（AdministrativeGender.display）")
    private String genderEnumText;

    /** 年龄展示文本。 */
    @Schema(description = "年龄文本")
    private String ageText;

    /** 接诊科室名称。 */
    @Schema(description = "科室名称")
    private String organizationName;

    /** 接诊医生姓名。 */
    @Schema(description = "接诊医生")
    private String doctorName;

    /** 就诊开始时间。 */
    @Schema(description = "就诊开始时间")
    private LocalDateTime startTime;

    /** 队列页签标签编码（待收/已结等）。 */
    @Schema(description = "队列标签编码")
    private String queueLabelCode;

    /**
     * 本就诊收银口径费用总额（父行原价合计：待收费+已结算；不含挂号锚点/子项）。
     * <p>卡片「待收」= {@code totalAmount − paidAmount}。</p>
     */
    @Schema(description = "费用总额（收银口径父行原价合计）")
    private BigDecimal totalAmount;

    /**
     * 本就诊已结算金额（收银口径 SETTLED 父行原价合计）。
     */
    @Schema(description = "已支付金额（收银口径已结算父行原价合计）")
    private BigDecimal paidAmount;

    /** 本就诊下符合门诊收银口径的收费明细摘要（待收费/已结算；不含草稿；不含挂号锚点）。 */
    @Schema(description = "本就诊下符合门诊收银口径的收费明细摘要（待收费/已结算；不含草稿；不含挂号锚点）")
    private List<ChargeQueueChargeItemBriefDto> cashierChargeItems;

    /** 收费状态汇总码（由本就诊收银明细 ChargeItem.status 推导）。 */
    @Schema(description = "收费状态汇总码（由本就诊收银明细 ChargeItem.status 推导：含待收费→PLANNED；全非 PLANNED 且全非 SETTLED→MIXED）")
    private String cashierChargeRollupStatusCode;

    /** 收费状态汇总文案。 */
    @Schema(description = "收费状态汇总文案")
    private String cashierChargeRollupStatusText;

    /** 最近一次成功支付流水主键（补打收费小票）。 */
    @Schema(description = "最近一次成功支付流水ID")
    private Long paymentId;

    /**
     * 费用性质展示名（优先医保账户合同名，与挂号列表、医生站卡片同口径）。
     * <p>自费就诊为自费合同名；无账户时为空。</p>
     */
    @Schema(description = "费用性质展示名（优先医保账户合同）")
    private String contractDisplay;

    /**
     * 医保险种码（310 职工 / 390 居民 / 340 离休）。
     * <p>来自就诊医保账户，账户空时回落读卡缓存或预结算；自费不返回。</p>
     */
    @Schema(description = "医保险种码（310 职工 / 390 居民 / 340 离休）")
    private String insutype;
}
