/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.extension.cqs;

import lombok.Getter;
import lombok.Setter;

/**
 * 完诊前 Hook 两栏行摘要（给医生站弹层，非 CQS 原始契约全量）。
 */
@Getter
@Setter
public class OutpatientCompleteHookLineView {

    /** 严重级别（如 Block/Suspect）。 */
    private String level;

    /** 规则码。 */
    private String ruleCode;

    /** 提示文案。 */
    private String message;

    /** 外部就诊号（回显）。 */
    private String externalEncounterId;
}
