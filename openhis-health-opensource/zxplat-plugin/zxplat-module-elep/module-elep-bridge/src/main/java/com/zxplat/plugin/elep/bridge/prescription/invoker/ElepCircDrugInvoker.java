/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.bridge.prescription.invoker;

import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.elep.domain.gateway.ElepOpCode;
import com.zxplat.plugin.elep.domain.prescription.access.ElepCircDrugInvokeAccess;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformInvokeResult;
import com.zxplat.plugin.elep.gateway.client.ElepGatewayClient;
import com.zxplat.plugin.elep.gateway.scheme.share.model.ElepGatewayResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 地方电子处方药品目录查询（{@code /fixmedins/circDrugQuery}）。 */
@Component
@RequiredArgsConstructor
public class ElepCircDrugInvoker implements ElepCircDrugInvokeAccess {

    private final ElepGatewayClient gatewayClient;

    @Override
    public ElepPlatformInvokeResult invoke(String contractBusNo, JSONObject body) {
        return toPlatformInvokeResult(gatewayClient.invoke(contractBusNo, ElepOpCode.CIRC_DRUG, body, null));
    }

    private static ElepPlatformInvokeResult toPlatformInvokeResult(ElepGatewayResponse response) {
        return new ElepPlatformInvokeResult()
                .setSuccess(response.isSuccess())
                .setCode(response.getCode())
                .setMessage(response.getMessage())
                .setBodyJson(response.getBodyJson());
    }
}
