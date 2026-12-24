/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.outpatientlog.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * IF-DOR-40：加载门诊医生站日志请求。
 *
 * <p>雪花主键以字符串入参，避免前端 Number 精度丢失；服务端经 {@code GatewayIdParseUtil} 转 Long。</p>
 */
@Data
@Schema(description = "医生站-加载门诊日志请求")
public class GetOutpatientLogRequest {

    /**
     * 门诊就诊主键（字符串雪花 ID）。
     */
    @Schema(description = "就诊主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private String encounterId;

    /**
     * 患者主键（字符串雪花 ID）；须与就诊归属一致。
     */
    @Schema(description = "患者主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private String patientId;
}
