/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Hook 请求患者块。
 */
@Getter
@Setter
public class CqsHookPatientBody {

    /** 性别 Male/Female/Unknown。 */
    private String sex;

    /** 外部患者标识。 */
    private String externalPatientId;
}
