/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.settlementcorrection.request;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;

/** 按调用日志主键批量发起 2601 冲正。 */
@Getter
@Setter
@Accessors(chain = true)
public class CorrectByInvokeLogIdsRequest {

    /** 原交易 {@code yb_invoke_log.id} 列表（单次最多 20） */
    private List<Long> invokeLogIds;
}
