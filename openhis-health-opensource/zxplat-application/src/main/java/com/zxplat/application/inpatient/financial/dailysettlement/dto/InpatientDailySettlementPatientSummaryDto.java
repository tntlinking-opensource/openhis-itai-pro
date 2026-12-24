/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.dailysettlement.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 住院日结「患者分项」块（IF-IP-DCL-02 只读展示/打印；<strong>不</strong>参与交账写路径）。
 *
 * <p>金额口径与合计区 {@link InpatientDailySettlementSummaryDto} 同源；
 * 各患者块加总须勾回同次预览的合计 summary（**BR-IP-DCL-030**）。
 * 不含医保上传差额（患者分项不展示该勾稽项）。
 * IF-IP-DCL-07 导出行身份/手术输血等字段亦挂本块，避免导出二次 IO。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院日结患者分项汇总块")
public class InpatientDailySettlementPatientSummaryDto {

    /** 分块序号（从 1 起；按结算时间倒序）。 */
    @Schema(description = "分块序号（从 1 起）")
    private Integer seqNo;

    /** 就诊主键；无就诊上下文时可能为空。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊主键")
    private Long encounterId;

    /** 患者主键；无读模型时可能为空。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "患者主键")
    private Long patientId;

    /** 患者姓名。 */
    @Schema(description = "患者姓名")
    private String patientName;

    /** 住院号（就诊 busNo）。 */
    @Schema(description = "住院号")
    private String encounterBusNo;

    /** 病区名。 */
    @Schema(description = "病区名")
    private String wardName;

    /** 床位名。 */
    @Schema(description = "床位名")
    private String bedName;

    /** 科室名（就诊当前科室；导出「科室」列）。 */
    @Schema(description = "科室名")
    private String organizationName;

    /** 人员（险种展示名；无险种时「全自费」；导出「人员」列）。 */
    @Schema(description = "人员（险种/全自费）")
    private String personnelLabel;

    /** 入院时间展示串（yyyy-MM-dd HH:mm:ss）。 */
    @Schema(description = "入院时间")
    private String admissionTimeText;

    /** 结算时间展示串（窗内住院结算最晚 billDate）。 */
    @Schema(description = "结算时间")
    private String settlementTimeText;

    /** 病种名（就诊主诊断目录名）。 */
    @Schema(description = "病种（主诊断）")
    private String diseaseName;

    /** 输血费折后金额展示串。 */
    @Schema(description = "输血费")
    private String bloodTransfusionAmount;

    /** 麻醉费折后金额展示串。 */
    @Schema(description = "麻醉费")
    private String anesthesiaAmount;

    /** 手术费折后金额展示串。 */
    @Schema(description = "手术费")
    private String surgeryAmount;

    /** 实收自费部分展示串（非医保费用性质总额）。 */
    @Schema(description = "实收自费部分")
    private String selfPayActualAmount;

    /** 是否手术（是/否）。 */
    @Schema(description = "是否手术")
    private String surgeryFlagText;

    /** 来源（本期可空）。 */
    @Schema(description = "来源")
    private String sourceLabel;

    /** 备注（有折扣时「有优惠」）。 */
    @Schema(description = "备注")
    private String remark;

    /**
     * 本就诊正向预交金原交合计（不限日结窗；不含退款；供 IF-IP-DCL-07 台账「期间预交费」列）。
     * <p>日结合计区 {@code summary.depositAmount} 仍为窗内口径，二者语义不同。</p>
     */
    @Schema(description = "本就诊原交预交金合计（不限日结窗）")
    private String stayDepositCollectedAmount;

    /**
     * 该患者在本窗内流水的下半区汇总（与合计同源算法；不含医保上传差额）。
     */
    @Schema(description = "患者下半区汇总（不含医保上传差额）")
    private InpatientDailySettlementSummaryDto summary;
}
