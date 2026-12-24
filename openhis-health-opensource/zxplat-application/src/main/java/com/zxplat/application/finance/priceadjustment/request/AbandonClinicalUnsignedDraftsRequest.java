/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.priceadjustment.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 确认废弃本单调价项目上诊疗待签发草稿请求（IF-PRC-08 配套）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "废弃诊疗待签发草稿请求", requiredProperties = {"busNo"})
public class AbandonClinicalUnsignedDraftsRequest {

    /** 调价单号（仅废弃本单诊疗项目上的 DRAFT）。 */
    @NotBlank(message = "调价单号不能为空")
    @Schema(description = "调价单号", requiredMode = Schema.RequiredMode.REQUIRED)
    private String busNo;
}
