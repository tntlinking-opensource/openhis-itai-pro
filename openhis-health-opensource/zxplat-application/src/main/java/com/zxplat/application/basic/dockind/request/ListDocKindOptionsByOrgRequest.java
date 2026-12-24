/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * IF-DOC-KIND-01：按组织解析启用 options 请求。
 */
@Data
@Schema(description = "按组织解析单据种类 options 请求")
public class ListDocKindOptionsByOrgRequest {

    /**
     * 组织主键（{@code adm_organization.id}）；必填。
     */
    @Schema(description = "组织主键")
    private Long orgId;
}
