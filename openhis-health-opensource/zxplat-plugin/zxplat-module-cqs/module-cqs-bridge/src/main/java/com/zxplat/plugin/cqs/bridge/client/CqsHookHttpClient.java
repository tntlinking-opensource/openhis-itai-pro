/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.client;

import com.zxplat.domain.share.constants.CqsHookConstants;
import com.zxplat.framework.core.application.dto.Result;
import com.zxplat.plugin.cqs.bridge.config.CqsHookProperties;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookInvokeDataBody;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookInvokeRequestBody;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * CQS Host Hook HTTP 客户端（同步、短超时）。
 */
@Component
@RequiredArgsConstructor
public class CqsHookHttpClient {

    private final CqsHookProperties properties;

    /**
     * 调用 IF-HOOK-01。
     *
     * @param body 契约请求体
     * @return framework Result 外壳
     */
    public Result<CqsHookInvokeDataBody> invokeHookPrecheck(CqsHookInvokeRequestBody body) {
        RestClient client = buildClient();
        String path = "/api/app/hookL4/" + CqsHookConstants.METHOD_INVOKE_HOOK_PRECHECK;
        RestClient.RequestBodySpec spec = client.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON);
        // 业务：有服务账号才带头，避免空 Bearer 污染鉴权日志
        if (StringUtils.hasText(properties.getBearerToken())) {
            spec = spec.header("Authorization", "Bearer " + properties.getBearerToken().trim());
        }
        return spec.body(body)
                .retrieve()
                .body(new ParameterizedTypeReference<Result<CqsHookInvokeDataBody>>() {});
    }

    /**
     * 按配置超时构造 RestClient。
     *
     * @return 客户端
     */
    private RestClient buildClient() {
        int timeoutMs = properties.getTimeoutMs();
        // 业务：超时过小会导致误降级；过低保护下限 200ms
        if (timeoutMs < 200) {
            timeoutMs = 200;
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setReadTimeout(timeoutMs);
        factory.setConnectTimeout(timeoutMs);
        return RestClient.builder()
                .baseUrl(trimTrailingSlash(properties.getBaseUrl()))
                .requestFactory(factory)
                .build();
    }

    /**
     * 去掉 BaseURL 末尾斜杠，避免双斜杠路径。
     *
     * @param baseUrl 配置地址
     * @return 规范化地址
     */
    private static String trimTrailingSlash(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return "";
        }
        String trimmed = baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
