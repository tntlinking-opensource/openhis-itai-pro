/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.settlementcorrection.response;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

/** 批量冲正汇总。 */
@Getter
@Setter
@Accessors(chain = true)
public class CorrectTxnBatchResult {

    private int total;

    private int successCount;

    private int failCount;

    private List<CorrectTxnItemResult> items = new ArrayList<>();
}
