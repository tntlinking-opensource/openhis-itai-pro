/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * IF-DOC-KIND-05：启停组织配置请求。
 */
@Data
@Schema(description = "启停单据种类组织配置请求")
public class SetDocKindOrgEnabledRequest {

    /**
     * 配置行主键（必填）。
     */
    @Schema(description = "配置行主键")
    private Long id;

    /**
     * 目标启用状态（必填）；false 不进入护理 init options。
     */
    @Schema(description = "是否启用")
    private Boolean enabled;
}
