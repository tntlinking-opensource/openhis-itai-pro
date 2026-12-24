/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.client;

import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookSummary;
import com.zxplat.plugin.cqs.bridge.config.CqsHookProperties;
import com.zxplat.plugin.cqs.bridge.decision.CqsHookPendingCompleteSession;
import com.zxplat.plugin.cqs.bridge.dto.CqsWpfHookNotifyBody;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 本机通知 CQS WPF（短超时火后投递；失败由调用方决定是否放行完诊）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CqsWpfNotifyClient {

    private final CqsHookProperties properties;

    /**
     * 决策模式 notify：携带令牌；成功返回 true，WPF 不可达返回 false（不抛）。
     *
     * @param summary Hook 摘要
     * @param session 待确认会话（含明文 token）
     * @return true 表示 WPF 已收包
     */
    public boolean notifyDecision(
            OutpatientCompleteHookSummary summary, CqsHookPendingCompleteSession session) {
        if (!properties.isWpfNotifyEnabled()) {
            return false;
        }
        if (summary == null || session == null || summary.getReportId() == null) {
            return false;
        }
        String url = properties.getWpfNotifyUrl();
        if (!StringUtils.hasText(url)) {
            return false;
        }

        CqsWpfHookNotifyBody body = new CqsWpfHookNotifyBody();
        body.setSiteId(properties.getSiteId());
        body.setReportId(summary.getReportId());
        body.setGateAdvice(summary.getGateAdvice());
        body.setIdempotencyKey(summary.getIdempotencyKey());
        body.setDecisionRequestId(session.getDecisionRequestId());
        body.setDecisionToken(session.getTokenPlain());
        body.setDecisionExpiresAt(session.getExpiresAtEpochMs());
        body.setConfirmBaseUrl(trimTrailingSlash(properties.getDecisionConfirmBaseUrl()));

        try {
            RestClient client = buildClient();
            client.post()
                    .uri(url.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info(
                    "已通知 CQS WPF 合规确认弹层 reportId={} decisionRequestId={} gateAdvice={}",
                    summary.getReportId(),
                    session.getDecisionRequestId(),
                    summary.getGateAdvice());
            return true;
        } catch (RestClientException ex) {
            log.warn(
                    "通知 CQS WPF 失败（调用方将放行完诊）reportId={} url={} msg={}",
                    summary.getReportId(),
                    url,
                    ex.getMessage());
            return false;
        } catch (RuntimeException ex) {
            log.warn(
                    "通知 CQS WPF 未预期异常（调用方将放行完诊）reportId={} msg={}",
                    summary.getReportId(),
                    ex.getMessage());
            return false;
        }
    }

    /**
     * 兼容旧火后提示（无决策令牌）；失败吞掉。
     *
     * <p>本切片 SuggestUpload 不再调用；保留供测试/兼容。</p>
     *
     * @param summary Hook 摘要
     */
    public void notifyIfNeeded(OutpatientCompleteHookSummary summary) {
        if (!properties.isWpfNotifyEnabled()) {
            return;
        }
        if (summary == null) {
            return;
        }
        if (Boolean.TRUE.equals(summary.getDegraded())) {
            return;
        }
        if (summary.getReportId() == null) {
            return;
        }
        String url = properties.getWpfNotifyUrl();
        if (!StringUtils.hasText(url)) {
            return;
        }

        CqsWpfHookNotifyBody body = new CqsWpfHookNotifyBody();
        body.setSiteId(properties.getSiteId());
        body.setReportId(summary.getReportId());
        body.setGateAdvice(summary.getGateAdvice());
        body.setIdempotencyKey(summary.getIdempotencyKey());

        try {
            RestClient client = buildClient();
            client.post()
                    .uri(url.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info(
                    "已通知 CQS WPF Hook 弹层 reportId={} gateAdvice={}",
                    summary.getReportId(),
                    summary.getGateAdvice());
        } catch (RestClientException ex) {
            log.warn(
                    "通知 CQS WPF 失败（不挡完诊）reportId={} url={} msg={}",
                    summary.getReportId(),
                    url,
                    ex.getMessage());
        } catch (RuntimeException ex) {
            log.warn(
                    "通知 CQS WPF 未预期异常（不挡完诊）reportId={} msg={}",
                    summary.getReportId(),
                    ex.getMessage());
        }
    }

    private RestClient buildClient() {
        int timeoutMs = properties.getWpfNotifyTimeoutMs();
        if (timeoutMs < 100) {
            timeoutMs = 100;
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        return RestClient.builder().requestFactory(factory).build();
    }

    private static String trimTrailingSlash(String url) {
        if (!StringUtils.hasText(url)) {
            return "http://127.0.0.1:8081";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}
