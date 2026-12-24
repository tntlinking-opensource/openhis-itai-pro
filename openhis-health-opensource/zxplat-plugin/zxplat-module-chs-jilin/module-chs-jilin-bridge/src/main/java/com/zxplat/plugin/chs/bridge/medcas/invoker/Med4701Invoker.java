/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.medcas.invoker;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.alibaba.fastjson2.JSON;
import com.zxplat.plugin.chs.gateway.client.InsuranceGatewayClient;
import com.zxplat.plugin.chs.gateway.client.InvokeContext;
import com.zxplat.plugin.chs.gateway.client.ResultBody;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.ExtensionIn.MedcasEmrUploadExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.ExtensionOut.MedcasUploadExtensionOut;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 【4701】电子病历上传 Invoker：将电子病历 JSON 提交至医保平台。
 *
 * <p>入参 {@code inputJson} 由 MRMS 合并 EMR 抽取节点与医保上下文后序列化；本类只解析并透传。</p>
 */
@Component
@RequiredArgsConstructor
public class Med4701Invoker {

    private final InsuranceGatewayClient gatewayClient;

    /**
     * 上传电子病历至医保平台。
     *
     * @param command contractBusNo、4701 报文 JSON 及 operatorId
     * @return 平台 infcode、errMsg 及 output 透传结果
     */
    public MedcasUploadExtensionOut invoke(MedcasEmrUploadExtensionIn command) {
        Object input = JSON.parse(command.getInputJson());
        String operatorId = null;
        // 操作员存在时写入出站审计上下文
        if (command.getOperatorId() != null) {
            operatorId = String.valueOf(command.getOperatorId());
        }
        InvokeContext context = InvokeContext.builder()
            .operatorId(operatorId)
            .build();
        ResultBody body = gatewayClient.invoke(
            command.getContractBusNo(), ChsInfNo.EMR_UPLOAD, input, context);
        MedcasUploadExtensionOut result = new MedcasUploadExtensionOut();
        // 平台无响应体时按失败返回，避免空指针
        if (body == null) {
            result.setSuccess(false);
            result.setErrMsg("医保平台无返回");
            return result;
        }
        result.setInfcode(body.getInfcode());
        result.setErrMsg(body.getErrMsg());
        result.setWarnMsg(body.getWarnMsg());
        result.setOutput(body.getOutput());
        result.setSuccess("0".equals(trimToNull(body.getInfcode())));
        return result;
    }
}
