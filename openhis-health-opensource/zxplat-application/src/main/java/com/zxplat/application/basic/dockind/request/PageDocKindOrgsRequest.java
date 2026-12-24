/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.request;

import com.zxplat.framework.core.application.paging.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 管理端：单据种类组织启用分页请求。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "单据种类组织启用分页请求")
public class PageDocKindOrgsRequest extends AbstractHealthPageRequest {

    /**
     * 组织主键；空表示不按组织过滤。
     */
    @Schema(description = "组织主键；可空")
    private Long orgId;

    /**
     * 综合关键字；空表示不过滤。
     */
    @Schema(description = "关键字（docKindCode/label/uiKey）")
    private String keyword;
}
