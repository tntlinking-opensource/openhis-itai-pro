/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.port;

import com.zxplat.domain.share.constants.CqsHookConstants;
import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookPort;
import com.zxplat.domain.share.extension.cqs.OutpatientCompleteHookSummary;
import com.zxplat.framework.core.application.dto.Result;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.plugin.cqs.bridge.assembler.CqsHookRequestAssembler;
import com.zxplat.plugin.cqs.bridge.client.CqsHookHttpClient;
import com.zxplat.plugin.cqs.bridge.client.CqsWpfNotifyClient;
import com.zxplat.plugin.cqs.bridge.config.CqsHookProperties;
import com.zxplat.plugin.cqs.bridge.decision.CqsHookPendingCompleteRegistry;
import com.zxplat.plugin.cqs.bridge.decision.CqsHookPendingCompleteSession;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookInvokeDataBody;
import com.zxplat.plugin.cqs.bridge.dto.CqsHookInvokeRequestBody;
import com.zxplat.plugin.cqs.bridge.mapper.CqsHookSummaryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;

/**
 * 门诊完诊前 L4 Hook Port 真实现：组装 → HTTP → 建议态降级 → 有问题则签发待确认并 notify WPF。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CqsOutpatientCompleteHookPortAdapter implements OutpatientCompleteHookPort {

    private final CqsHookProperties properties;
    private final CqsHookRequestAssembler assembler;
    private final CqsHookHttpClient httpClient;
    private final CqsHookSummaryMapper summaryMapper;
    private final CqsWpfNotifyClient wpfNotifyClient;
    private final CqsHookPendingCompleteRegistry pendingRegistry;

    /**
     * 完诊写库前同步预检。
     *
     * <p>HasSuspect/HasBlock 且 WPF 收包成功时：摘要带 {@code pendingDecision=true}，
     * 由 AppService <strong>跳过写库</strong>；WPF 不可达则清除会话并放行写库。</p>
     *
     * @param encounterId 就诊主键
     * @param operatorId  操作者
     * @return 摘要；未启用或配置不全时 null / degraded
     */
    @Override
    public OutpatientCompleteHookSummary beforeComplete(Long encounterId, Long operatorId) {
        // 业务：总开关关闭则等同未挂载，完诊响应不带 hookPrecheck
        if (!properties.isEnabled()) {
            return null;
        }
        // 业务：缺 BaseURL 或 siteId 无法调用，降级说明而非假装成功
        if (!StringUtils.hasText(properties.getBaseUrl()) || properties.getSiteId() == null) {
            log.warn("CQS Hook 未配置 baseUrl/siteId，完诊降级放行 encounterId={}", encounterId);
            return summaryMapper.toDegraded("HOOK_CONFIG_MISSING", "CQS Hook 未配置 baseUrl 或 siteId");
        }
        if (encounterId == null) {
            return summaryMapper.toDegraded("HOOK_BAD_REQUEST", "encounterId 为空，跳过预检");
        }

        long started = System.currentTimeMillis();
        try {
            CqsHookInvokeRequestBody requestBody = assembler.assemble(encounterId);
            Result<CqsHookInvokeDataBody> result = httpClient.invokeHookPrecheck(requestBody);
            long elapsed = System.currentTimeMillis() - started;
            // 业务：HTTP 通但业务失败 → 建议态放行并记码
            if (result == null || !result.isSuccess()) {
                String code = "HOOK_ENGINE_FAILED";
                String message = "CQS Hook 调用失败";
                if (result != null) {
                    if (StringUtils.hasText(result.getErrorCode())) {
                        code = result.getErrorCode();
                    }
                    if (StringUtils.hasText(result.getMessage())) {
                        message = result.getMessage();
                    }
                }
                log.warn(
                        "CQS Hook 业务失败降级放行 encounterId={} operatorId={} errorCode={} elapsedMs={}",
                        encounterId,
                        operatorId,
                        code,
                        elapsed);
                return summaryMapper.toDegraded(code, message);
            }
            OutpatientCompleteHookSummary summary = summaryMapper.toSummary(result.getData());
            // 业务：SOW 强拦时 HasBlock 中止完诊；默认进入 WPF 确认通道
            if (properties.isHardBlockOnHasBlock()
                    && summary != null
                    && CqsHookConstants.GATE_HAS_BLOCK.equalsIgnoreCase(summary.getGateAdvice())) {
                throw new BusinessException(
                        CqsHookConstants.ERROR_HOOK_HAS_BLOCK, "存在阻断级合规建议，请处理后再完诊");
            }
            log.info(
                    "CQS Hook 成功 encounterId={} gateAdvice={} reportId={} elapsedMs={}",
                    encounterId,
                    summary.getGateAdvice(),
                    summary.getReportId(),
                    elapsed);

            if (this.needsUserDecision(summary)) {
                this.enterPendingDecisionOrFailOpen(encounterId, operatorId, summary);
            }
            // 业务：SuggestUpload 等无问题路径不弹 WPF，避免「知道了」干扰
            return summary;
        } catch (BusinessException be) {
            // 业务：仅强拦码向上抛；其它业务异常按建议态降级
            if (CqsHookConstants.ERROR_HOOK_HAS_BLOCK.equals(be.getErrorCode())) {
                throw be;
            }
            log.warn(
                    "CQS Hook BusinessException 降级 encounterId={} code={}",
                    encounterId,
                    be.getErrorCode());
            return summaryMapper.toDegraded(be.getErrorCode(), be.getMessage());
        } catch (RestClientException ex) {
            long elapsed = System.currentTimeMillis() - started;
            log.warn(
                    "CQS Hook 网络/超时降级放行 encounterId={} elapsedMs={} msg={}",
                    encounterId,
                    elapsed,
                    ex.getMessage());
            return summaryMapper.toDegraded("HOOK_TIMEOUT_OR_NETWORK", ex.getMessage());
        } catch (RuntimeException ex) {
            long elapsed = System.currentTimeMillis() - started;
            log.warn(
                    "CQS Hook 未预期异常降级放行 encounterId={} elapsedMs={} msg={}",
                    encounterId,
                    elapsed,
                    ex.getMessage());
            return summaryMapper.toDegraded("HOOK_ENGINE_FAILED", ex.getMessage());
        }
    }

    /**
     * 是否需要 WPF 人工确认（有问题才弹）。
     *
     * @param summary Hook 摘要
     * @return true 表示 HasSuspect / HasBlock 且未降级
     */
    private boolean needsUserDecision(OutpatientCompleteHookSummary summary) {
        if (summary == null || Boolean.TRUE.equals(summary.getDegraded())) {
            return false;
        }
        if (!StringUtils.hasText(summary.getGateAdvice())) {
            return false;
        }
        String gate = summary.getGateAdvice().trim();
        if (CqsHookConstants.GATE_HAS_SUSPECT.equalsIgnoreCase(gate)) {
            return true;
        }
        if (CqsHookConstants.GATE_HAS_BLOCK.equalsIgnoreCase(gate)) {
            return true;
        }
        return false;
    }

    /**
     * 签发待确认并 notify；WPF 不可达则丢弃会话（调用方将照常写库）。
     *
     * @param encounterId 就诊主键
     * @param operatorId  操作人
     * @param summary     摘要（成功时就地写入 pending 字段）
     */
    private void enterPendingDecisionOrFailOpen(
            Long encounterId, Long operatorId, OutpatientCompleteHookSummary summary) {
        CqsHookPendingCompleteSession session =
                pendingRegistry.createWaiting(encounterId, operatorId, summary);
        if (session == null) {
            log.warn("无法签发合规确认会话，放行完诊 encounterId={}", encounterId);
            return;
        }
        boolean delivered = wpfNotifyClient.notifyDecision(summary, session);
        if (!delivered) {
            pendingRegistry.discard(session.getDecisionRequestId());
            log.warn(
                    "WPF 未收包，丢弃合规确认会话并放行完诊 decisionRequestId={} encounterId={}",
                    session.getDecisionRequestId(),
                    encounterId);
            return;
        }
        // Asm：标记 pending，AppService 见此标志跳过写库
        summary.setPendingDecision(Boolean.TRUE);
        summary.setDecisionRequestId(session.getDecisionRequestId());
        summary.setDecisionAwaitToken(session.getAwaitTokenPlain());
        summary.setDecisionExpiresAt(session.getExpiresAtEpochMs());
        // 业务：WPF 明文仅存 hook-notify；await 明文仅经完诊首包回前端一次
        session.setTokenPlain(null);
        session.setAwaitTokenPlain(null);
    }
}
