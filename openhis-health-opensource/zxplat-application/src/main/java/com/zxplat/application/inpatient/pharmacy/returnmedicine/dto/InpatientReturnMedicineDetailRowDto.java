/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.returnmedicine.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 住院退药明细行 DTO（IF-IPR-03）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院退药明细行")
public class InpatientReturnMedicineDetailRowDto implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 待退或已退发放行主键 {@code med_medication_dispense.id}。
     * <p>汇总展示时为组内代表行（首条）；确认退药须展开 {@link #dispenseIds}。</p>
     */
    @Schema(description = "待退/已退发放行 id（汇总时为代表行）")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long dispenseId;

    /**
     * 汇总组内全部发放行主键；未汇总时为单元素列表（与 {@link #dispenseId} 一致）。
     * <p>确认退药 / 打印勾选须按本列表展开，禁止只提交代表 {@code dispenseId}。</p>
     */
    @Schema(description = "汇总组内全部发放行 id")
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> dispenseIds;

    /** 原药嘱 id（med_req_id）；汇总时取组内首条。 */
    @Schema(description = "原药嘱 id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long requestId;

    /** 药品定义 id。 */
    @Schema(description = "药品定义 id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long itemId;

    /** 药品业务编号（{@code MedicationDefinition.bus_no}）。 */
    @Schema(description = "药品编号")
    private String itemBusNo;

    /** 药品名称。 */
    @Schema(description = "药品名称")
    private String itemName;

    /** 批号。 */
    @Schema(description = "批号")
    private String lotNumber;

    /**
     * 账单单价（ChargeItem.unit_price，经原正向发放锚点回落）；汇总键之一。
     * <p>无账单锚点时为空，同空价行可与同药品+批号合并。</p>
     */
    @Schema(description = "账单单价（汇总键；可空）")
    private BigDecimal unitPrice;

    /**
     * 应退金额（通常为 {@code unitPrice × quantity}；汇总时求和）。
     */
    @Schema(description = "应退总价（单价×数量；汇总时求和）")
    private BigDecimal totalPrice;

    /** 应退数量（绝对值）；汇总时为组内求和。 */
    @Schema(description = "应退数量（绝对值；汇总时求和）")
    private BigDecimal quantity;

    /** 单位 code。 */
    @Schema(description = "单位 code")
    private String unitCode;

    /** 单位展示。 */
    @Schema(description = "单位展示")
    private String unitCodeText;

    /** 开立医生；汇总时取组内首个非空。 */
    @Schema(description = "开立医生")
    private String doctorName;

    /**
     * 申请退药人（取消执行写出待退单时的操作人姓名）；汇总时取组内首个非空，多人去重拼接。
     */
    @Schema(description = "申请退药人")
    private String applicantName;

    /**
     * 申请退药时间（退药单 {@code created_at}）；同日分块与同日汇总键；汇总时取组内最早时刻。
     */
    @Schema(description = "申请退药时间（退药单生成）")
    private LocalDateTime applyTime;

    /** 发放状态 code；汇总时组内不一致则取首条。 */
    @Schema(description = "发放状态 code")
    private String refundEnum;

    /** 发放状态展示。已驳回退药单为「已驳回」。 */
    @Schema(description = "发放状态展示")
    private String refundEnumText;

    /** 驳回原因。仅已驳回行有值。 */
    @Schema(description = "驳回原因")
    private String rejectReasonText;

    /** 业务表名，固定 med_medication_request。 */
    @Schema(description = "业务表名")
    private String serviceTable;

    /** 追溯码（逗号分隔）；汇总时去重拼接。 */
    @Schema(description = "追溯码（逗号分隔）")
    private String traceNo;

    /**
     * 退药发放业务单号。
     * <p>码上放心 116 上传键；与 TraceNumber {@code MEDICATION_RETURN_IN} 的 bus_no 一致；汇总取首个非空。</p>
     */
    @Schema(description = "退药发放业务单号（码上放心上传键）")
    private String busNo;

    /**
     * 是否可勾选确认；仅组内全部为 {@code PENDING_REFUND} 时为 true。
     */
    @Schema(description = "是否可勾选确认")
    private Boolean selectable;
}
