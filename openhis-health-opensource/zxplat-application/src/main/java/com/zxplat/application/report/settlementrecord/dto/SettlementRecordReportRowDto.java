/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.SettlementRecordReportConstants;
import com.zxplat.framework.core.application.annotation.Excel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 门住结算记录台账行（IF-RPT-SSL-02/03）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "结算记录台账行")
public class SettlementRecordReportRowDto {

    /**
     * 行类型：{@link SettlementRecordReportConstants#ROW_KIND_SETTLEMENT} /
     * {@link SettlementRecordReportConstants#ROW_KIND_SUBTOTAL} /
     * {@link SettlementRecordReportConstants#ROW_KIND_TOTAL}。
     */
    @Schema(description = "行类型 SETTLEMENT/SUBTOTAL/TOTAL")
    private String rowKind;

    /** 结算主键；小计/合计行空。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "结算主键")
    private Long paymentId;

    /** 就诊主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊主键")
    private Long encounterId;

    /** 患者主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "患者主键")
    private Long patientId;

    /** 页内展示序号（仅结算行递增；小计/合计行空）。 */
    @Excel(name = "序号", sort = 0)
    @Schema(description = "序号")
    private Integer seqNo;

    /** 门诊号或住院号；小计行可空。 */
    @Excel(name = "门诊号/住院号", sort = 1)
    @Schema(description = "门诊号或住院号")
    private String encounterBusNo;

    /** 姓名；小计行写「小计」。 */
    @Excel(name = "姓名", sort = 2)
    @Schema(description = "姓名；小计行为「小计」")
    private String patientName;

    /** 性别文案；小计空。 */
    @Excel(name = "性别", sort = 3)
    @Schema(description = "性别")
    private String genderText;

    /** 年龄文案；小计空。 */
    @Excel(name = "年龄", sort = 4)
    @Schema(description = "年龄")
    private String ageText;

    /** 身份证号；小计空。 */
    @Excel(name = "身份证号", sort = 5)
    @Schema(description = "身份证号")
    private String idCardNo;

    /** 电话；小计空。 */
    @Excel(name = "电话", sort = 6)
    @Schema(description = "电话")
    private String phone;

    /** 就诊科室主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "科室主键")
    private Long organizationId;

    /** 就诊科室名。 */
    @Excel(name = "科室", sort = 7)
    @Schema(description = "科室名")
    private String organizationName;

    /** 医生主键；可空。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "医生主键")
    private Long doctorId;

    /** 医生名；可空。 */
    @Excel(name = "医生", sort = 8)
    @Schema(description = "医生名")
    private String doctorName;

    /** 费用性质展示：结算合同分类文案（自费/省医保/市医保等）。 */
    @Excel(name = "费用性质", sort = 9)
    @Schema(description = "费用性质（自费/省医保/市医保等）")
    private String feeNatureDisplay;

    /** 人员类别展示：职工 / 居民（账户 {@code insutype}）；自费可空。 */
    @Excel(name = "人员类别", sort = 10)
    @Schema(description = "人员类别 职工/居民")
    private String personnelTypeDisplay;

    /** 门诊主诊 / 住院病案首页出院主诊；可空。 */
    @Excel(name = "诊断", sort = 11)
    @Schema(description = "诊断/病种")
    private String diagnosisText;

    /** 门诊就诊开始；住院可空。 */
    @Excel(name = "就诊时间", sort = 12)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "门诊就诊开始")
    private LocalDateTime visitStartTime;

    /** 入院时间；门诊空。 */
    @Excel(name = "入院时间", sort = 13)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "入院时间；门诊空")
    private LocalDateTime admissionTime;

    /** 出院时间；门诊空。 */
    @Excel(name = "出院时间", sort = 14)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "出院时间；门诊空")
    private LocalDateTime dischargeTime;

    /** 结算时间={@code bill_date}；小计可取组内最晚。 */
    @Excel(name = "结算时间", sort = 15)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "结算时间 bill_date")
    private LocalDateTime settlementTime;

    /** 结算单号；小计空。 */
    @Excel(name = "结算单号", sort = 16)
    @Schema(description = "结算单号")
    private String paymentBusNo;

    /** 支付状态 SUCCESS/REFUNDED；小计空。 */
    @Schema(description = "支付状态 SUCCESS/REFUNDED")
    private String paymentStatusCode;

    /** 费用与医保分项（API 契约；导出列见同名字段）。 */
    @Schema(description = "费用分项块")
    private SettlementRecordReportAmountBlockDto amounts;

    /** 导出列：西药费（含外购归并）；与 {@link #amounts} 同值。 */
    @Excel(name = "西药费", sort = 30)
    private BigDecimal westernMedicineAmount;

    /** 导出列：中成药费。 */
    @Excel(name = "中成药费", sort = 31)
    private BigDecimal chinesePatentMedicineAmount;

    /** 导出列：中草药费。 */
    @Excel(name = "中草药费", sort = 32)
    private BigDecimal chineseHerbalMedicineAmount;

    /** 导出列：检查费。 */
    @Excel(name = "检查费", sort = 33)
    private BigDecimal examinationAmount;

    /** 导出列：化验费。 */
    @Excel(name = "化验费", sort = 34)
    private BigDecimal laboratoryAmount;

    /** 导出列：治疗费。 */
    @Excel(name = "治疗费", sort = 35)
    private BigDecimal treatmentAmount;

    /** 导出列：诊查费（含 1011→1012）。 */
    @Excel(name = "诊查费", sort = 36)
    private BigDecimal diagnosisFeeAmount;

    /** 导出列：护理费。 */
    @Excel(name = "护理费", sort = 37)
    private BigDecimal nursingAmount;

    /** 导出列：床位费。 */
    @Excel(name = "床位费", sort = 38)
    private BigDecimal bedAmount;

    /** 导出列：材料费。 */
    @Excel(name = "材料费", sort = 39)
    private BigDecimal materialAmount;

    /** 导出列：输氧费。 */
    @Excel(name = "输氧费", sort = 40)
    private BigDecimal oxygenAmount;

    /** 导出列：处置费。 */
    @Excel(name = "处置费", sort = 41)
    private BigDecimal procedureAmount;

    /** 导出列：麻醉费。 */
    @Excel(name = "麻醉费", sort = 42)
    private BigDecimal anesthesiaAmount;

    /** 导出列：手术费。 */
    @Excel(name = "手术费", sort = 43)
    private BigDecimal surgeryAmount;

    /** 导出列：输血费。 */
    @Excel(name = "输血费", sort = 44)
    private BigDecimal bloodTransfusionAmount;

    /** 导出列：费用合计（fin_type 毛合计−优惠）。 */
    @Excel(name = "费用合计", sort = 48)
    private BigDecimal totalCostAmount;

    /** 导出列：统筹支付。 */
    @Excel(name = "统筹支付", sort = 49)
    private BigDecimal insuranceFundAmount;

    /** 导出列：账户支付。 */
    @Excel(name = "账户支付", sort = 50)
    private BigDecimal insuranceAccountAmount;

    /** 导出列：现金支付（不含预交冲抵）。 */
    @Excel(name = "现金支付", sort = 51)
    private BigDecimal cashPayAmount;

    /** 导出列：大病支付。 */
    @Excel(name = "大病支付", sort = 52)
    private BigDecimal criticalIllnessAmount;

    /**
     * 导出列：预交金；本结算 {@code DEPOSIT_OFFSET} 代数和（与现金分列；退费带符号）。
     */
    @Excel(name = "预交金", sort = 57)
    private BigDecimal depositAmount;

    /** 导出列：打折优惠（支付头 cashier_discount；退费取负）。 */
    @Excel(name = "打折优惠", sort = 58)
    private BigDecimal discountAmount;
}
