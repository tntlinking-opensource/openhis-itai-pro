/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.surgeryworkstation.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 手术工作站：按就诊批量自动校对待校手术本体。
 *
 * <p>供执行页加载前调用；仅 ACTIVE 手术本体，不含术前嘱托。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "按就诊自动校对待校手术本体", requiredProperties = {"encounterIds"})
public class VerifyPendingSurgeryWorkstationOrdersRequest {

    /** 就诊主键列表。 */
    @NotEmpty(message = "就诊不能为空")
    @Schema(description = "就诊主键列表", required = true)
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> encounterIds;
}
