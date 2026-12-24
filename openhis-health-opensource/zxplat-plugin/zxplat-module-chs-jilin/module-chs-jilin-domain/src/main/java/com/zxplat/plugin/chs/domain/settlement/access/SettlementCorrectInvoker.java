/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.settlement.access;

import com.zxplat.plugin.chs.domain.settlement.command.SettlementCorrectionCommand;

/**
 * 【2601】冲正出站端口。
 *
 * <p><b>实现位置：</b>{@code com.zxplat.plugin.chs.bridge.settlement.invoker.Op2601Invoker}</p>
 * <p><b>调用方：</b>{@code InsuranceSettlementCorrectionAppService}</p>
 * <p><b>架构边界：</b>application 只依赖本接口，禁止直接引用 bridge/gateway Invoker。</p>
 */
public interface SettlementCorrectInvoker {

    /**
     * 对单条冲正命令发起平台 2601，并落本地冲正审计 / 结算同态。
     *
     * @param command 含 omsgid、oinfno、psnNo、contractBusNo
     */
    void invoke(SettlementCorrectionCommand command);
}
