/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Hook 请求诊断行。
 */
@Getter
@Setter
public class CqsHookDiagnosisBody {

    /** 诊断码（可空，有则更准）。 */
    private String code;

    /** 诊断名。 */
    private String name;

    /** 序号。 */
    private Integer sequence;
}
