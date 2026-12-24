/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.settle.request;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.inpatient.financial.settle.dto.InpatientSettleClientRefundItemDto;
import com.zxplat.application.inpatient.financial.settle.dto.InpatientSettlePaymentDetailDto;
import com.zxplat.domain.infrastructure.integration.payment.dto.ClientScanResultDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 确认住院结算请求（IF-IP-STL-06）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "确认住院结算请求", requiredProperties = {
    "encounterId", "patientId", "paymentDraftId", "chargeItemIds", "paymentDetails"
})
public class ConfirmInpatientSettleRequest {

    /** 住院就诊 ID。 */
    @NotNull(message = "就诊标识不能为空")
    /** 住院就诊 ID。 */
    @Schema(description = "住院就诊 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long encounterId;

    /** 患者 ID。 */
    @NotNull(message = "患者标识不能为空")
    /** 患者 ID。 */
    @Schema(description = "患者 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long patientId;

    /** 预结算返回的支付草稿 ID。 */
    @NotNull(message = "支付草稿标识不能为空")
    /** 支付草稿 ID。 */
    @Schema(description = "支付草稿 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long paymentDraftId;

    /** 须与草稿绑定的收费明细 ID 列表；零元出院全结时可为空数组。 */
    @NotNull(message = "收费明细列表不能为 null")
    /** 收费明细 ID 列表。 */
    @Schema(description = "收费明细 ID 列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Long> chargeItemIds;

    /** 渠道实付明细；预交金充足无需渠道收款时可为空数组。 */
    @NotNull(message = "支付明细不能为 null")
    /** 支付渠道明细。 */
    @Schema(description = "支付渠道明细", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<InpatientSettlePaymentDetailDto> paymentDetails;

    /** 结算时间；缺省为服务端当前时刻。 */
    @Schema(description = "结算时间")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    private LocalDateTime billDate;

    /** 医保预结算快照 ID；缺省时按 paymentDraftId 查 ACTIVE。 */
    @Schema(description = "医保预结算快照 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long ybPreSettleId;

    /** 银联被扫 Win 回传（渠道现付扫码收款时必填）。 */
    @Schema(description = "银联被扫 Win 回传")
    private ClientScanResultDto clientScanResult;

    /**
     * 医保出院原路退预交金：按原收款单挂接的 Win 退货回传列表。
     */
    @Schema(description = "医保出院预交金原路退 Win 回传列表")
    private List<InpatientSettleClientRefundItemDto> clientRefundResults;

    /**
     * 款员所选折扣率 (0,1]；须与预结算一致；折率类时传；未选折扣时勿传（BR-IP-STL-020～021）。
     */
    @Schema(description = "款员所选折扣率")
    private BigDecimal cashierDiscountRate;

    /**
     * 折扣套餐编号；须与预结算一致；有折扣时必填；未选折扣时勿传。
     */
    @Schema(description = "折扣套餐编号")
    private String discountPackageBusNo;

    /**
     * 款员优惠额（元）；须与预结算一致；金额类时传；未选折扣时勿传。
     */
    @Schema(description = "款员优惠金额")
    private BigDecimal cashierDiscountAmount;

    /**
     * 预结算成功后刷新的就诊凭证类型（吉林 FMI 卡密短时效；可选）。
     * <p>有值时覆盖预结算快照内旧串，供 2304 使用。</p>
     */
    @Schema(description = "就诊凭证类型（确认前刷新卡密时传）")
    private String mdtrtCertType;

    /**
     * 预结算成功后刷新的就诊凭证号/卡密（可选）。
     */
    @Schema(description = "就诊凭证号/卡密（确认前刷新卡密时传）")
    private String mdtrtCertNo;
}
