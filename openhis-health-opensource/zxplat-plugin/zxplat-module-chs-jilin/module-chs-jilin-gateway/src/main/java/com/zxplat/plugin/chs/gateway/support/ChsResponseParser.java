/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.gateway.support;

import static com.zxplat.framework.core.application.util.StringUtils.defaultIfBlank;
import static com.zxplat.framework.core.application.util.StringUtils.firstNonBlank;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.chs.gateway.client.ResultBody;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

/**
 * 医保 HTTP 响应解析：兼容 FSI {@link ResultBody} 与 OAuth / 网关错误体。
 *
 * <p>同时提供 Access Token 失效判定与本地缓存截止时间计算，避免 JWT 已过期仍继续复用。</p>
 */
public final class ChsResponseParser {

    private ChsResponseParser() {
    }

    /**
     * 将平台原始响应解析为 {@link ResultBody}；OAuth 错误体映射为 infcode=-1。
     *
     * @param response HTTP 响应正文
     * @return 解析结果；空响应返回 null
     */
    public static ResultBody parseResultBody(String response) {
        if (response == null || response.isBlank()) {
            return null;
        }
        JSONObject root = JSON.parseObject(response);
        if (root == null || root.isEmpty()) {
            return null;
        }
        // OAuth/网关错误体无 infcode，统一落到 ResultBody 便于上层判定 invalid_token
        if (root.containsKey("error") && !root.containsKey("infcode")) {
            ResultBody oauthError = new ResultBody();
            oauthError.setInfcode("-1");
            oauthError.setErrMsg(formatOAuthError(root));
            return oauthError;
        }
        ResultBody body = root.to(ResultBody.class);
        Object output = root.get("output");
        if (output != null && !(output instanceof String)) {
            body.setOutput(JSON.toJSONString(output));
        }
        if (body.getErrMsg() == null || body.getErrMsg().isBlank()) {
            String msg = firstNonBlank(root.getString("msg"), root.getString("message"));
            if (msg != null) {
                body.setErrMsg(msg);
            }
        }
        return body;
    }

    /**
     * 从 OAuth Token 响应中取出 access_token。
     *
     * @param response OAuth 响应正文
     * @return 非空 access_token
     */
    public static String requireAccessToken(String response) {
        if (response == null || response.isBlank()) {
            throw new IllegalStateException("医保 OAuth 无响应");
        }
        JSONObject root = JSON.parseObject(response);
        if (root == null) {
            throw new IllegalStateException("医保 OAuth 响应无法解析");
        }
        String token = root.getString("access_token");
        if (token != null && !token.isBlank()) {
            return token.trim();
        }
        throw new IllegalStateException("医保 OAuth 获取 Token 失败: " + formatOAuthError(root));
    }

    /**
     * 读取 OAuth {@code expires_in}（秒）；缺失或非法时回落默认值。
     *
     * @param response       OAuth 响应正文
     * @param defaultSeconds 缺省秒数
     * @return 正整数秒
     */
    public static int resolveExpiresInSeconds(String response, int defaultSeconds) {
        if (response == null || response.isBlank()) {
            return defaultSeconds;
        }
        JSONObject root = JSON.parseObject(response);
        if (root == null) {
            return defaultSeconds;
        }
        Integer expiresIn = root.getInteger("expires_in");
        if (expiresIn == null || expiresIn <= 0) {
            return defaultSeconds;
        }
        return expiresIn;
    }

    /**
     * 平台是否因 Access Token 无效/过期拒绝本次交易。
     *
     * @param body 已解析的平台响应
     * @return true 表示应清本地 Token 缓存并重取
     */
    public static boolean isInvalidTokenError(ResultBody body) {
        if (body == null) {
            return false;
        }
        return isInvalidTokenMessage(body.getErrMsg());
    }

    /**
     * 文案是否命中 invalid_token（含平台把 JWT 塞进 error_description 的形态）。
     *
     * @param message 错误文案
     * @return true 表示 Token 失效类错误
     */
    public static boolean isInvalidTokenMessage(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        return lower.contains("invalid_token");
    }

    /**
     * 计算本地 Token 缓存失效时刻：取 OAuth {@code expires_in} 与 JWT {@code exp} 的较早者，并预留 skew。
     *
     * <p>现场曾出现 expires_in 偏乐观、JWT 已过期仍命中缓存导致 1101/2303 {@code invalid_token}。</p>
     *
     * @param accessToken      平台下发的 Bearer JWT
     * @param expiresInSeconds OAuth 声明的存活秒数
     * @param skewSeconds      提前失效秒数（时钟与边界保护）
     * @return epoch 毫秒；已过期时返回当前时刻以迫使立即刷新
     */
    public static long resolveTokenCacheExpireAtMs(String accessToken, int expiresInSeconds, int skewSeconds) {
        long nowMs = System.currentTimeMillis();
        int safeSkewSeconds = skewSeconds;
        if (safeSkewSeconds < 0) {
            safeSkewSeconds = 0;
        }
        long fromExpiresInMs = nowMs + Math.max(60L, (long) expiresInSeconds - safeSkewSeconds) * 1000L;
        Long jwtExpEpochMs = parseJwtExpEpochMs(accessToken);
        if (jwtExpEpochMs == null) {
            return fromExpiresInMs;
        }
        long fromJwtMs = jwtExpEpochMs - (long) safeSkewSeconds * 1000L;
        // JWT 已到/过期：本地立刻失效，下次调用强制重新 OAuth
        if (fromJwtMs <= nowMs) {
            return nowMs;
        }
        if (fromJwtMs < fromExpiresInMs) {
            return fromJwtMs;
        }
        return fromExpiresInMs;
    }

    /**
     * 解析 JWT payload 中的 {@code exp}（秒）为 epoch 毫秒；非 JWT 或不含 exp 返回 null。
     *
     * @param accessToken Bearer Token
     * @return exp 毫秒；无法解析时 null
     */
    public static Long parseJwtExpEpochMs(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            return null;
        }
        String[] parts = accessToken.split("\\.");
        if (parts.length < 2) {
            return null;
        }
        try {
            byte[] payloadBytes = Base64.getUrlDecoder().decode(padBase64Url(parts[1]));
            JSONObject payload = JSON.parseObject(new String(payloadBytes, StandardCharsets.UTF_8));
            if (payload == null) {
                return null;
            }
            Long expSeconds = payload.getLong("exp");
            if (expSeconds == null || expSeconds <= 0L) {
                return null;
            }
            return expSeconds * 1000L;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * Base64URL 补齐 padding，避免 JWT payload 解码失败。
     *
     * @param value 无 padding 的 Base64URL 段
     * @return 已补齐的字符串
     */
    private static String padBase64Url(String value) {
        int mod = value.length() % 4;
        if (mod == 0) {
            return value;
        }
        if (mod == 2) {
            return value + "==";
        }
        if (mod == 3) {
            return value + "=";
        }
        // mod==1 非法，原样返回交给 decoder 抛错并由上层吞掉
        return value;
    }

    /**
     * 组装 OAuth 错误可读文案。
     *
     * @param root OAuth JSON
     * @return 错误摘要
     */
    private static String formatOAuthError(JSONObject root) {
        String error = root.getString("error");
        String description = root.getString("error_description");
        String msg = root.getString("msg");
        String errMsg = root.getString("err_msg");
        if (error != null && description != null && !description.isBlank() && !"null".equalsIgnoreCase(description)) {
            return error + ": " + description;
        }
        if (error != null && (description == null || description.isBlank() || "null".equalsIgnoreCase(description))) {
            // 无 description 时给运维可读提示，避免只抛 invalid_token
            if ("invalid_token".equals(error)) {
                return "invalid_token（Access Token 无效或已过期，请重试签到）";
            }
            return error;
        }
        return defaultIfBlank(firstNonBlank(msg, errMsg, error, root.toJSONString()), "unknown");
    }
}
