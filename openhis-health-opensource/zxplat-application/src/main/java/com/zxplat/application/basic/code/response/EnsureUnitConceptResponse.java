/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.code.response;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 确保单位术语结果。
 */
@Data
@Accessors(chain = true)
public class EnsureUnitConceptResponse {

    /** 概念业务码（写入药品目录单位字段） */
    private String code;

    /** 显示名 */
    private String display;

    /** 是否本次新建 */
    private boolean created;
}
