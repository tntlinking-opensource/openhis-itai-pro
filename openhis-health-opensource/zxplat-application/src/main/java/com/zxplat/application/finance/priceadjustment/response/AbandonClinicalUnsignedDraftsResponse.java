/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.priceadjustment.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 确认废弃本单调价项目上诊疗待签发草稿响应。
 */
@Data
@Accessors(chain = true)
@Schema(description = "废弃诊疗待签发草稿响应")
public class AbandonClinicalUnsignedDraftsResponse {

    /** 调价单号。 */
    @Schema(description = "调价单号")
    private String busNo;

    /** 实际废弃条数。 */
    @Schema(description = "废弃条数")
    private Integer abandonedCount;
}
