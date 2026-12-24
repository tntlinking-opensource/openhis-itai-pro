/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.settlementcorrection.response;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/** 单条冲正结果。 */
@Getter
@Setter
@Accessors(chain = true)
public class CorrectTxnItemResult {

    private Long invokeLogId;

    private String omsgid;

    private String oinfno;

    private Boolean success;

    private String message;
}
