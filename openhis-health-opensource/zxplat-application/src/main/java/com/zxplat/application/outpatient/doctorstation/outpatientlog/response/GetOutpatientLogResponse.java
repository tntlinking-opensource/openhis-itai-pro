/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.outpatientlog.response;

import com.zxplat.application.outpatient.doctorstation.outpatientlog.dto.OutpatientLogDetailDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * IF-DOR-40：加载门诊日志响应。
 */
@Data
@Schema(description = "医生站-加载门诊日志响应")
public class GetOutpatientLogResponse {

    /**
     * 门诊日志详情（产品字段全集）。
     */
    @Schema(description = "日志详情")
    private OutpatientLogDetailDto detail;
}
