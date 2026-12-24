/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.settle.response;

import com.zxplat.application.shared.chargediscount.dto.ChargeDiscountCashierPackageOptionDto;
import com.zxplat.framework.core.application.dto.OptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 住院结算页初始化响应（IF-IP-STL-01）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院结算页初始化响应")
public class LoadInpatientSettlePageInitResponse {

    /** 结算队列页签选项（业务字段）。 */
    @Schema(description = "结算队列页签选项")
    private List<OptionDto> settleQueueTabOptions;

    /** 费用呈现模式选项。 */
    @Schema(description = "费用呈现模式选项")
    private List<OptionDto> presentationModeOptions;

    /** 支付渠道选项。 */
    @Schema(description = "支付渠道选项")
    private List<OptionDto> paymentChannelOptions;

    /** 默认队列页签 code。 */
    @Schema(description = "默认队列页签 code")
    private String defaultSettleQueueTab;

    /** 默认费用呈现模式 code。 */
    @Schema(description = "默认费用呈现模式 code")
    private String defaultPresentationMode;

    /**
     * 是否已配置有效折扣内容（BR-IP-STL-020）：≥1 条未删 ACTIVE 折扣配置。
     * 配置本身即开关。false 时结算 UI 无折扣控件。
     */
    @Schema(description = "是否已配置有效折扣内容")
    private Boolean discountFeatureEnabled;

    /**
     * 收银台可选 ACTIVE 折扣套餐（折率+金额）；未开折扣功能时为空列表。
     */
    @Schema(description = "收银台折扣套餐选项")
    private List<ChargeDiscountCashierPackageOptionDto> discountPackages;
}
