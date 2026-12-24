/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * IF-DOC-KIND-04：保存组织启用响应。
 */
@Data
@Schema(description = "保存单据种类组织启用响应")
public class UpsertDocKindOrgResponse {

    /**
     * 持久化后的启用行主键。
     */
    @Schema(description = "启用行主键")
    private Long id;
}
