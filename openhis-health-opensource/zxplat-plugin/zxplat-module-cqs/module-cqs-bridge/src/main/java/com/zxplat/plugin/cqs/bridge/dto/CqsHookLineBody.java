/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * CQS Hook 响应行（合规/入组共用解析）。
 */
@Getter
@Setter
public class CqsHookLineBody {

    /** 严重级别（CQS 字段名 severity）。 */
    private String severity;

    /** 规则码。 */
    private String ruleCode;

    /** 文案。 */
    private String message;

    /** 外部就诊号。 */
    private String externalEncounterId;
}
