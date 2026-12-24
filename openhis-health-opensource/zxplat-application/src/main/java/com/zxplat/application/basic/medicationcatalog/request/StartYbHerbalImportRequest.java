/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.medicationcatalog.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 启动医保饮片目录导入（从本地镜像 list_type=102 灌入药品目录）。
 */
@Data
@Schema(description = "启动医保饮片目录导入")
public class StartYbHerbalImportRequest {

    /**
     * 可选；默认 102（中药饮片）。
     */
    @Schema(description = "医保 list_type，默认 102")
    private String listType;
}
