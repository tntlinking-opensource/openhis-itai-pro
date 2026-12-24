/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.code.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 确保计量/剂量单位术语存在（医保目录带入自动补单位）。
 */
@Data
@Accessors(chain = true)
public class EnsureUnitConceptRequest {

    /** 单位显示名（如「瓶」「片」） */
    @NotBlank
    private String display;

    /**
     * 体系：{@code unit_code}（包装/库存/拆零）或 {@code dose_unit}（剂量单位）。
     * 缺省 {@code unit_code}。
     */
    private String system;
}
