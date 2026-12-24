/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.medicationcatalog.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "查询医保饮片目录导入进度")
public class GetYbHerbalImportProgressRequest {

    @Schema(description = "异步任务号")
    private String jobId;
}
