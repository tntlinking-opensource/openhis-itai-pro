/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.drg.access;

import com.zxplat.plugin.chs.domain.drg.command.QuerySettleListQc4104Command;
import com.zxplat.plugin.chs.domain.drg.result.DrgPlatformQueryResult;

/**
 * 【4104】医疗保障基金结算清单质控结果查询出站端口。
 *
 * <p><b>实现位置：</b>{@code com.zxplat.plugin.chs.bridge.drg.invoker.Med4104Invoker}</p>
 */
public interface Med4104QueryInvoker {

    /**
     * 调用平台 4104 查询结算清单质控结果。
     *
     * @param command 结算年月与可选筛选
     * @return 质控结果行（含 {@code detailinfo}）
     */
    DrgPlatformQueryResult invoke(QuerySettleListQc4104Command command);
}
