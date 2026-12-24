/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.outpatientlog.response;

import com.zxplat.application.outpatient.doctorstation.outpatientlog.dto.OutpatientLogDetailDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * IF-DOR-41：保存门诊日志响应（写后刷新详情）。
 */
@Data
@Schema(description = "医生站-保存门诊日志响应")
public class SaveOutpatientLogResponse {

    /**
     * 保存并刷新后的门诊日志详情。
     */
    @Schema(description = "日志详情")
    private OutpatientLogDetailDto detail;
}
