/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.drg.invoker;

import com.zxplat.plugin.chs.bridge.drg.support.DrgInvokeSupport;
import com.zxplat.plugin.chs.domain.drg.access.Med4104QueryInvoker;
import com.zxplat.plugin.chs.domain.drg.command.QuerySettleListQc4104Command;
import com.zxplat.plugin.chs.domain.drg.result.DrgPlatformQueryResult;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.gateway.client.InsuranceGatewayClient;
import com.zxplat.plugin.chs.gateway.client.ResultBody;
import com.zxplat.plugin.chs.gateway.scheme.drg.assembler.DrgPlatformInputAssembler;
import com.zxplat.plugin.chs.gateway.scheme.drg.parser.DrgPlatformOutputParser;
import com.zxplat.plugin.chs.gateway.support.ChsPlatformResponseSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 【4104】医疗保障基金结算清单质控结果查询 Invoker（吉林）。
 */
@Component
@RequiredArgsConstructor
public class Med4104Invoker implements Med4104QueryInvoker {

    private final InsuranceGatewayClient gatewayClient;
    private final DrgInvokeSupport drgInvokeSupport;

    /**
     * 出站 4104 并解析质控行。
     *
     * @param command 结算年月与可选筛选
     * @return 质控结果
     */
    @Override
    public DrgPlatformQueryResult invoke(QuerySettleListQc4104Command command) {
        drgInvokeSupport.validate4104(command);
        String busNo = drgInvokeSupport.resolveBusNo(command.getContractBusNo(), command.getContractId());
        ResultBody body = gatewayClient.invoke(
            busNo,
            ChsInfNo.SETTLE_LIST_QC_QUERY,
            DrgPlatformInputAssembler.assemble4104(command),
            drgInvokeSupport.buildInvokeContext(command));
        ChsPlatformResponseSupport.requireSuccess(body, ChsInfNo.SETTLE_LIST_QC_QUERY);
        return DrgPlatformOutputParser.parse4104(body);
    }
}
