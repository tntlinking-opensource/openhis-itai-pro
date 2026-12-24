/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.pharmacy.dispense.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 核发（发药）提交行。
 */
@Data
@Accessors(chain = true)
@Schema(description = "核发提交行")
public class DispenseMedicationLineSubmitDto {

    /** 药品发放单主键 {@code med_medication_dispense.id}。 */
    @NotNull(message = "发放单主键不能为空")
    @Schema(description = "发放单主键", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long dispenseId;

    /**
     * 核发前最终追溯码（逗号串；可空），三态语义决定是否改写发放行 {@code trace_no}。
     *
     * <ul>
     *   <li><b>null / 未传</b>：本次不对该行追溯码表态，沿用已落库码（半退重开等内部调用走此支）。</li>
     *   <li><b>空串</b>：界面已清除扫码，须<b>清空</b>已配药阶段落库的旧码，
     *       否则重试发药仍按旧码做剩余盖住校验并重复报错。</li>
     *   <li><b>非空</b>：改用界面最新扫入的码，先回写 {@code trace_no} 再扣主档，
     *       避免界面码与落库扣减码不一致（已配药重试改扫）。</li>
     * </ul>
     */
    @Schema(description = "核发前最终追溯码（逗号串；null=不改，空串=清空，非空=覆盖）")
    private String traceNo;
}
