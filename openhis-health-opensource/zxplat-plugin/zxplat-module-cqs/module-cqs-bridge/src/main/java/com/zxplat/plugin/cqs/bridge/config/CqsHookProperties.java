/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.config;

import com.zxplat.domain.share.constants.CqsHookConstants;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * CQS L4 Hook 出站配置（{@code zxplat.cqs.hook.*}）。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "zxplat.cqs.hook")
public class CqsHookProperties {

    /** 总开关；false 时 Port 实现直接返回 null。 */
    private boolean enabled = false;

    /** CQS Host BaseURL，例 http://127.0.0.1:8080。 */
    private String baseUrl = "";

    /** 服务账号 Bearer Token（勿写入前端）。 */
    private String bearerToken = "";

    /** 映射到 CQS Site 主键。 */
    private Long siteId;

    /** 客户端超时毫秒（建议 800～1000）。 */
    private int timeoutMs = CqsHookConstants.DEFAULT_TIMEOUT_MS;

    /** SOW 强拦：gateAdvice=HasBlock 时抛业务异常阻断完诊。 */
    private boolean hardBlockOnHasBlock = false;

    /**
     * 是否在 Hook 成功后通知本机 CQS WPF 弹层；失败不挡完诊。
     */
    private boolean wpfNotifyEnabled = true;

    /** 本机 WPF notify URL（默认环回伴侣通道）。 */
    private String wpfNotifyUrl = "http://127.0.0.1:18088/hook-notify";

    /** 通知 WPF 的短超时（毫秒）。 */
    private int wpfNotifyTimeoutMs = 500;

    /**
     * 合规确认等待超时（毫秒）：令牌 TTL 与医生站 DeferredResult 上限。
     *
     * <p>与 {@link #wpfNotifyTimeoutMs} 分离：notify 火后投递用短超时，等人点选用本值。</p>
     */
    private int wpfDecisionTimeoutMs = CqsHookConstants.DEFAULT_DECISION_TIMEOUT_MS;

    /**
     * WPF 回写 confirm/decline 的 OpenHIS BaseURL（环回）。
     *
     * <p>写入 hook-notify 载荷，供本机 WPF 调用；默认医生站联调端口 8081。</p>
     */
    private String decisionConfirmBaseUrl = "http://127.0.0.1:8081";
}
