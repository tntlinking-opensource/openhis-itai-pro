/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.gateway.http;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.domain.share.constants.ChsPlatformCodes;
import com.zxplat.plugin.chs.gateway.client.InvokeContext;
import com.zxplat.plugin.chs.gateway.client.ResultBody;
import com.zxplat.plugin.chs.gateway.client.ChsFileUploadResult;
import com.zxplat.plugin.chs.gateway.config.ContractConfig;
import com.zxplat.plugin.chs.gateway.config.ContractConfigLoader;
import com.zxplat.plugin.chs.gateway.crypto.ChsSmCryptoService;
import com.zxplat.plugin.chs.gateway.support.InsuplcAdmdvsRule;
import com.zxplat.plugin.chs.gateway.session.ChsSignSession;
import com.zxplat.plugin.chs.gateway.session.ChsSignCredentialResolver;
import com.zxplat.plugin.chs.gateway.session.InsuranceSignSessionService;
import com.zxplat.plugin.chs.gateway.support.ChsResponseParser;
import com.zxplat.plugin.chs.gateway.observability.ChsInvokeLogContextHolder;
import com.zxplat.plugin.chs.gateway.support.ChsGatewayOutputSupport;
import com.zxplat.plugin.chs.gateway.support.MsgIdUtil;
import com.zxplat.plugin.chs.gateway.support.ServicePathConstants;
import com.zxplat.plugin.chs.gateway.support.TransBody;
import static com.zxplat.framework.core.application.util.StringUtils.ensureLeadingSlash;
import static com.zxplat.framework.core.application.util.StringUtils.positiveOrDefault;
import static com.zxplat.framework.core.application.util.StringUtils.stripTrailingSlash;
import com.zxplat.plugin.chs.domain.share.support.ChsTextSupport;
import cn.hutool.core.date.DateUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 医保 HTTP 调用：组 TransBody、取 Token、POST、解析 ResultBody。
 *
 * <p>Access Token 本地缓存会对照 JWT {@code exp}；命中 {@code invalid_token} 时清缓存并整笔重试一次。</p>
 */
@Slf4j
@Component
public class ChsHttpAccessor {

    private final ChsSmCryptoService cryptoService;
    private final InsuranceSignSessionService signSessionService;
    private final ChsSignCredentialResolver signCredentialResolver;
    private static final int TOKEN_CACHE_FALLBACK_SECONDS = 3_500;
    /** 相对 OAuth expires_in / JWT exp 提前失效的秒数，避开边界秒误用。 */
    private static final int TOKEN_CACHE_SKEW_SECONDS = 60;
    /** 建连超时：与读写交易共用，仅缩短卡死探测，不改变写交易读超时。 */
    private static final int DEFAULT_CONNECT_TIMEOUT_MS = 10_000;
    /** 挂号待遇预览相关查询（1101/2001/5205/5206/5301/5302A）读超时。 */
    private static final int BENEFIT_PREVIEW_READ_TIMEOUT_MS = 20_000;
    /** 待遇预览链路交易号：读超时固定 20s；写交易仍走契约 httpTimeoutMs（默认 40s）。 */
    private static final Set<String> BENEFIT_PREVIEW_QUERY_INF_NOS = Set.of(
        ChsInfNo.PERSON_INFO,
        ChsInfNo.PERSON_TREATMENT_CHECK,
        ChsInfNo.OPSP_DRUG_QUERY,
        ChsInfNo.PERSON_CUM_QUERY,
        ChsInfNo.PERSON_OPSP_FILING_QUERY,
        ChsInfNo.PERSON_OPSP_APPROVAL_QUERY);

    private final Map<String, CachedToken> tokenCache = new ConcurrentHashMap<>();

    public ChsHttpAccessor(ChsSmCryptoService cryptoService,
                           @Lazy InsuranceSignSessionService signSessionService,
                           ChsSignCredentialResolver signCredentialResolver) {
        this.cryptoService = cryptoService;
        this.signSessionService = signSessionService;
        this.signCredentialResolver = signCredentialResolver;
    }

    /**
     * 组报文并 POST 调用医保平台，返回解析后的 {@link ResultBody}。
     *
     * <p>若平台返回 Access Token 失效，清本地缓存后换新 msgid 整笔重试一次（鉴权失败未进业务，可安全重放）。</p>
     *
     * @param contractBusNo 契约 bus_no
     * @param infNo         交易号
     * @param input         交易 input
     * @param context       操作员上下文
     * @return 平台 ResultBody
     */
    public ResultBody send(String contractBusNo, String infNo, Object input, InvokeContext context) {
        ContractConfig config = ContractConfigLoader.getByBusNo(contractBusNo);
        if (config == null) {
            throw new IllegalArgumentException("未找到契约配置: bus_no=" + contractBusNo);
        }
        InvokeContext effectiveContext = normalizeContext(context);
        String signNo;
        InvokeContext tokenContext = effectiveContext;
        if (ChsInfNo.SIGN_IN.equals(infNo)) {
            signNo = "";
        } else {
            signSessionService.ensureSigned(contractBusNo, effectiveContext);
            ChsSignSession session = signSessionService.getActiveSession(contractBusNo, effectiveContext);
            signNo = session.signNo();
            tokenContext = signSessionService.enrichContextForToken(contractBusNo, effectiveContext, config);
        }
        String insuplcAdmdvs = InsuplcAdmdvsRule.resolve(infNo, input, effectiveContext, config);
        String opterId = signCredentialResolver.resolveOperatorId(effectiveContext);
        String opterName = signCredentialResolver.resolveOperatorName(effectiveContext);

        String inputJson;
        if (input == null) {
            inputJson = "{}";
        } else {
            inputJson = JSON.toJSONString(input);
        }
        Object inputPayload;
        if (config.isEncrypt()) {
            inputPayload = cryptoService.encryptInput(inputJson, config);
        } else if (input instanceof String) {
            inputPayload = JSON.parse(inputJson);
        } else {
            inputPayload = input;
        }
        String cainfo = "";
        String signtype = "";
        if (config.isEncrypt()) {
            cainfo = cryptoService.signSm2(inputJson, config);
            signtype = "SM2";
        }

        TransBody trans = TransBody.builder()
            .infno(infNo)
            .msgid(MsgIdUtil.getMsgId(config.getFixmedinsCode()))
            .mdtrtareaAdmvs(config.getAdmVs())
            .insuplcAdmdvs(insuplcAdmdvs)
            .recerSysCode("his")
            .devNo("")
            .devSafeInfo("")
            .cainfo(cainfo)
            .signtype(signtype)
            .infver("V1.0")
            .opterType("1")
            .encType("SM4")
            .opter(opterId)
            .opterName(opterName)
            .infTime(DateUtil.now())
            .fixmedinsCode(config.getFixmedinsCode())
            .fixmedinsName(config.getFixmedinsName())
            .signNo(signNo)
            .input(inputPayload)
            .build();
        ChsInvokeLogContextHolder.merge(ctx -> ctx.setMsgid(trans.getMsgid()).setInfno(infNo));

        String url = resolveUrl(config.getCallServiceUrl(), config.getBaseUrl(), ServicePathConstants.CALL_SERVICE_PATH);
        boolean previewQuery = infNo != null && BENEFIT_PREVIEW_QUERY_INF_NOS.contains(infNo);
        int readTimeoutMs;
        if (previewQuery) {
            readTimeoutMs = BENEFIT_PREVIEW_READ_TIMEOUT_MS;
        } else {
            readTimeoutMs = positiveOrDefault(config.getHttpTimeoutMs(), 40_000);
        }

        // Pre：首次出站
        ResultBody resultBody = postCallServiceOnce(
            contractBusNo, infNo, url, trans, config, tokenContext, previewQuery, readTimeoutMs);
        // Gate：Token 失效则清缓存换 msgid 再打一枪，避免操作员手动重试
        if (ChsResponseParser.isInvalidTokenError(resultBody)) {
            log.warn("医保 Access Token 失效，清缓存后重试一次 infNo={} bus_no={}", infNo, contractBusNo);
            invalidateCachedToken(config, tokenContext);
            trans.setMsgid(MsgIdUtil.getMsgId(config.getFixmedinsCode()));
            ChsInvokeLogContextHolder.merge(ctx -> ctx.setMsgid(trans.getMsgid()).setInfno(infNo));
            resultBody = postCallServiceOnce(
                contractBusNo, infNo, url, trans, config, tokenContext, previewQuery, readTimeoutMs);
        }
        if (resultBody != null && resultBody.getInfcode() != null
            && !ChsPlatformCodes.INFCODE_SUCCESS.equals(resultBody.getInfcode())) {
            log.warn("医保平台返回失败 infNo={} bus_no={} infcode={} err_msg={}",
                infNo, contractBusNo, resultBody.getInfcode(), resultBody.getErrMsg());
        }
        cryptoService.decryptOutputIfNeeded(resultBody, config);
        return resultBody;
    }

    /**
     * 单次 callService POST 并解析 ResultBody（不含 invalid_token 重试）。
     *
     * @param contractBusNo 契约 bus_no
     * @param infNo         交易号
     * @param url           出站地址
     * @param trans         报文
     * @param config        契约
     * @param tokenContext  Token 上下文
     * @param previewQuery  是否待遇预览类读超时
     * @param readTimeoutMs 读超时毫秒
     * @return 解析后的 ResultBody
     */
    private ResultBody postCallServiceOnce(
        String contractBusNo,
        String infNo,
        String url,
        TransBody trans,
        ContractConfig config,
        InvokeContext tokenContext,
        boolean previewQuery,
        int readTimeoutMs) {
        String body = JSON.toJSONString(trans);
        log.info("医保请求 infNo={} bus_no={} url={}", infNo, contractBusNo, url);
        String response;
        try {
            HttpRequest httpRequest = HttpRequest.post(url)
                .addHeaders(getHeaders(config, tokenContext))
                .body(body);
            if (previewQuery) {
                // 预览：显式 connect/read，读超时硬限 20s，避免池被长挂 HTTP 拖死
                httpRequest.setConnectionTimeout(DEFAULT_CONNECT_TIMEOUT_MS)
                    .setReadTimeout(readTimeoutMs);
            } else {
                // 写交易：保持原 .timeout(契约值) 行为不动
                httpRequest.timeout(readTimeoutMs);
            }
            response = httpRequest.execute().body();
        } catch (RuntimeException ex) {
            throw mapHttpFailure(infNo, contractBusNo, readTimeoutMs, ex);
        }
        log.debug("医保响应 infNo={} response={}", infNo, response);
        return ChsResponseParser.parseResultBody(response);
    }

    /**
     * 将连接/读超时映射为可对前端展示的业务异常；其它运行时异常原样抛出。
     */
    private static RuntimeException mapHttpFailure(
        String infNo, String contractBusNo, int readTimeoutMs, RuntimeException ex) {
        if (ex instanceof BusinessException) {
            return ex;
        }
        if (!isHttpTimeout(ex)) {
            return ex;
        }
        log.warn("医保平台超时 infNo={} bus_no={} readTimeoutMs={} cause={}",
            infNo, contractBusNo, readTimeoutMs, ex.toString());
        return new BusinessException(
            ChsErrorCodes.PLATFORM_TIMEOUT,
            "医保平台响应超时（" + infNo + "），请稍后重试");
    }

    /** 识别 Socket 读/连超时及 Hutool 包装后的 timed out 文案。 */
    private static boolean isHttpTimeout(Throwable ex) {
        Throwable cur = ex;
        while (cur != null) {
            if (cur instanceof SocketTimeoutException) {
                return true;
            }
            String msg = cur.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("timed out") || lower.contains("timeout")) {
                    return true;
                }
            }
            cur = cur.getCause();
        }
        return false;
    }

    /**
     * 【9102】文件下载：POST 至 fileUploadUrl，响应为 ZIP 二进制流 */
    public byte[] downloadFile(String contractBusNo, String infNo, Object input, InvokeContext context) {
        ContractConfig config = ContractConfigLoader.getByBusNo(contractBusNo);
        if (config == null) {
            throw new IllegalArgumentException("未找到契约配置: bus_no=" + contractBusNo);
        }
        InvokeContext effectiveContext = normalizeContext(context);
        signSessionService.ensureSigned(contractBusNo, effectiveContext);
        String signNo = signSessionService.getSignNo(contractBusNo, effectiveContext);
        InvokeContext tokenContext = signSessionService.enrichContextForToken(contractBusNo, effectiveContext, config);
        String insuplcAdmdvs = InsuplcAdmdvsRule.resolve(infNo, input, effectiveContext, config);
        String opterId = signCredentialResolver.resolveOperatorId(effectiveContext);
        String opterName = signCredentialResolver.resolveOperatorName(effectiveContext);

        String inputJson;
        if (input == null) {
            inputJson = "{}";
        } else {
            inputJson = JSON.toJSONString(input);
        }
        Object inputPayload;
        if (config.isEncrypt()) {
            inputPayload = cryptoService.encryptInput(inputJson, config);
        } else if (input instanceof String) {
            inputPayload = JSON.parse(inputJson);
        } else {
            inputPayload = input;
        }
        String cainfo = "";
        String signtype = "";
        if (config.isEncrypt()) {
            cainfo = cryptoService.signSm2(inputJson, config);
            signtype = "SM2";
        }

        TransBody trans = TransBody.builder()
            .infno(infNo)
            .msgid(MsgIdUtil.getMsgId(config.getFixmedinsCode()))
            .mdtrtareaAdmvs(config.getAdmVs())
            .insuplcAdmdvs(insuplcAdmdvs)
            .recerSysCode("his")
            .devNo("")
            .devSafeInfo("")
            .cainfo(cainfo)
            .signtype(signtype)
            .infver("V1.0")
            .opterType("1")
            .encType("SM4")
            .opter(opterId)
            .opterName(opterName)
            .infTime(DateUtil.now())
            .fixmedinsCode(config.getFixmedinsCode())
            .fixmedinsName(config.getFixmedinsName())
            .signNo(signNo)
            .input(inputPayload)
            .build();

        String url = resolveUrl(config.getFileUploadUrl(), config.getBaseUrl(), ServicePathConstants.FILE_UPLOAD_PATH);
        int timeout = positiveOrDefault(config.getHttpTimeoutMs(), 120_000);

        // Pre：首次下载；JSON 错误体若为 invalid_token 则清缓存重试一次
        byte[] bytes = postFileTransferOnce(contractBusNo, infNo, url, trans, config, tokenContext, timeout);
        if (bytes != null && looksLikeJson(bytes)) {
            ResultBody resultBody = ChsResponseParser.parseResultBody(new String(bytes, StandardCharsets.UTF_8));
            if (ChsResponseParser.isInvalidTokenError(resultBody)) {
                log.warn("医保文件下载 Access Token 失效，清缓存后重试一次 infNo={} bus_no={}", infNo, contractBusNo);
                invalidateCachedToken(config, tokenContext);
                trans.setMsgid(MsgIdUtil.getMsgId(config.getFixmedinsCode()));
                bytes = postFileTransferOnce(contractBusNo, infNo, url, trans, config, tokenContext, timeout);
            }
        }
        if (bytes == null || bytes.length == 0) {
            throw new IllegalStateException("9102 文件下载无响应体");
        }
        if (looksLikeJson(bytes)) {
            ResultBody resultBody = ChsResponseParser.parseResultBody(new String(bytes, StandardCharsets.UTF_8));
            cryptoService.decryptOutputIfNeeded(resultBody, config);
            String errMsg = ChsTextSupport.platformErrMsg(resultBody, "9102 下载失败");
            throw new IllegalStateException("9102 下载失败: " + errMsg);
        }
        return bytes;
    }

    /**
     * 单次文件传输 POST，返回响应字节（ZIP 或 JSON 错误体）。
     *
     * @param contractBusNo 契约 bus_no
     * @param infNo         交易号
     * @param url           出站地址
     * @param trans         报文
     * @param config        契约
     * @param tokenContext  Token 上下文
     * @param timeoutMs     超时毫秒
     * @return 响应体字节
     */
    private byte[] postFileTransferOnce(
        String contractBusNo,
        String infNo,
        String url,
        TransBody trans,
        ContractConfig config,
        InvokeContext tokenContext,
        int timeoutMs) {
        String body = JSON.toJSONString(trans);
        log.info("医保文件下载 infNo={} bus_no={} url={}", infNo, contractBusNo, url);
        HttpResponse response = HttpRequest.post(url)
            .addHeaders(getHeaders(config, tokenContext))
            .body(body)
            .timeout(timeoutMs)
            .execute();
        return response.bodyBytes();
    }

    /**
     * 【9101】文件上传：POST 至 fileUploadUrl，请求体为 TransBody，响应为 JSON */
    public ChsFileUploadResult uploadFile(
        String contractBusNo, byte[] zipBytes, String filename, InvokeContext context) {
        if (zipBytes == null || zipBytes.length == 0) {
            throw new IllegalArgumentException("9101 上传文件不能为空");
        }
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("9101 上传文件名不能为空");
        }
        ContractConfig config = ContractConfigLoader.getByBusNo(contractBusNo);
        if (config == null) {
            throw new IllegalArgumentException("未找到契约配置: bus_no=" + contractBusNo);
        }
        InvokeContext effectiveContext = normalizeContext(context);
        signSessionService.ensureSigned(contractBusNo, effectiveContext);
        String signNo = signSessionService.getSignNo(contractBusNo, effectiveContext);
        InvokeContext tokenContext = signSessionService.enrichContextForToken(contractBusNo, effectiveContext, config);
        String opterId = signCredentialResolver.resolveOperatorId(effectiveContext);
        String opterName = signCredentialResolver.resolveOperatorName(effectiveContext);

        JSONObject fsUploadIn = new JSONObject();
        fsUploadIn.put("in", Base64.getEncoder().encodeToString(zipBytes));
        fsUploadIn.put("filename", filename.trim());
        fsUploadIn.put("fixmedins_code", config.getFixmedinsCode());
        JSONObject inputRoot = new JSONObject();
        inputRoot.put("fsUploadIn", fsUploadIn);
        String inputJson = inputRoot.toJSONString();

        String insuplcAdmdvs = InsuplcAdmdvsRule.resolve(ChsInfNo.FILE_UPLOAD, inputRoot, effectiveContext, config);
        Object inputPayload;
        if (config.isEncrypt()) {
            inputPayload = cryptoService.encryptInput(inputJson, config);
        } else {
            inputPayload = inputRoot;
        }
        String cainfo = "";
        String signtype = "";
        if (config.isEncrypt()) {
            cainfo = cryptoService.signSm2(inputJson, config);
            signtype = "SM2";
        }

        TransBody trans = TransBody.builder()
            .infno(ChsInfNo.FILE_UPLOAD)
            .msgid(MsgIdUtil.getMsgId(config.getFixmedinsCode()))
            .mdtrtareaAdmvs(config.getAdmVs())
            .insuplcAdmdvs(insuplcAdmdvs)
            .recerSysCode("his")
            .devNo("")
            .devSafeInfo("")
            .cainfo(cainfo)
            .signtype(signtype)
            .infver("V1.0")
            .opterType("1")
            .encType("SM4")
            .opter(opterId)
            .opterName(opterName)
            .infTime(DateUtil.now())
            .fixmedinsCode(config.getFixmedinsCode())
            .fixmedinsName(config.getFixmedinsName())
            .signNo(signNo)
            .input(inputPayload)
            .build();

        String url = resolveUrl(config.getFileUploadUrl(), config.getBaseUrl(), ServicePathConstants.FILE_UPLOAD_PATH);
        int timeout = positiveOrDefault(config.getHttpTimeoutMs(), 120_000);

        // Pre：首次上传；Token 失效清缓存换 msgid 再传一次
        ResultBody resultBody = postUploadOnce(contractBusNo, url, trans, config, tokenContext, timeout, filename);
        if (ChsResponseParser.isInvalidTokenError(resultBody)) {
            log.warn("医保文件上传 Access Token 失效，清缓存后重试一次 bus_no={}", contractBusNo);
            invalidateCachedToken(config, tokenContext);
            trans.setMsgid(MsgIdUtil.getMsgId(config.getFixmedinsCode()));
            resultBody = postUploadOnce(contractBusNo, url, trans, config, tokenContext, timeout, filename);
        }
        cryptoService.decryptOutputIfNeeded(resultBody, config);
        if (resultBody == null || resultBody.getInfcode() == null
            || !ChsPlatformCodes.INFCODE_SUCCESS.equals(resultBody.getInfcode())) {
            String errMsg = ChsTextSupport.platformErrMsg(resultBody, "9101 上传失败");
            throw new IllegalStateException(errMsg);
        }
        JSONObject output = ChsGatewayOutputSupport.parseOutputObject(resultBody);
        ChsFileUploadResult result = new ChsFileUploadResult();
        result.setFileQuryNo(output.getString("file_qury_no"));
        result.setFilename(output.getString("filename"));
        result.setFixmedinsCode(output.getString("fixmedins_code"));
        result.setDldEndtime(output.getString("dld_endtime"));
        if (result.getFileQuryNo() == null || result.getFileQuryNo().isBlank()) {
            throw new IllegalStateException("9101 未返回 file_qury_no");
        }
        return result;
    }

    /**
     * 单次 9101 上传 POST 并解析 ResultBody。
     *
     * @param contractBusNo 契约 bus_no
     * @param url           出站地址
     * @param trans         报文
     * @param config        契约
     * @param tokenContext  Token 上下文
     * @param timeoutMs     超时毫秒
     * @param filename      文件名（仅日志）
     * @return 解析后的 ResultBody
     */
    private ResultBody postUploadOnce(
        String contractBusNo,
        String url,
        TransBody trans,
        ContractConfig config,
        InvokeContext tokenContext,
        int timeoutMs,
        String filename) {
        String body = JSON.toJSONString(trans);
        log.info("医保文件上传 infNo={} bus_no={} url={} filename={}",
            ChsInfNo.FILE_UPLOAD, contractBusNo, url, filename);
        String response = HttpRequest.post(url)
            .addHeaders(getHeaders(config, tokenContext))
            .body(body)
            .timeout(timeoutMs)
            .execute()
            .body();
        return ChsResponseParser.parseResultBody(response);
    }

    /**
     * 判断响应体是否以 JSON 对象/数组开头（9102 失败时常回 JSON 而非 ZIP）。
     *
     * @param bytes 响应字节
     * @return true 表示疑似 JSON
     */
    private static boolean looksLikeJson(byte[] bytes) {
        if (bytes.length == 0) {
            return false;
        }
        char first = (char) bytes[0];
        return first == '{' || first == '[';
    }

    /**
     * 组装带 Bearer Token 的出站 Header。
     *
     * @param config  契约
     * @param context Token 上下文
     * @return Header Map
     */
    private Map<String, String> getHeaders(ContractConfig config, InvokeContext context) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Bearer " + getToken(config, context));
        headers.put(HttpHeaders.CONTENT_TYPE, "application/json");
        return headers;
    }

    /**
     * OAuth 用户名：始终取自契约配置，与 9001 签到操作员无关。
     *
     * @param config  契约
     * @param context 调用上下文（未使用，保留签名对称）
     * @return 用户名
     */
    private String resolveOauthUsername(ContractConfig config, InvokeContext context) {
        return config.getUsername();
    }

    /**
     * OAuth 密码：始终取自契约配置。
     *
     * @param config  契约
     * @param context 调用上下文（未使用，保留签名对称）
     * @return 密码
     */
    private String resolveOauthPassword(ContractConfig config, InvokeContext context) {
        return config.getPassword();
    }

    /**
     * 获取可用 Access Token：命中未过期缓存则复用，否则 OAuth 刷新；缓存截止对照 JWT exp。
     *
     * @param config  契约
     * @param context Token 上下文
     * @return Bearer Token
     */
    private String getToken(ContractConfig config, InvokeContext context) {
        String username = resolveOauthUsername(config, context);
        String password = resolveOauthPassword(config, context);
        String key = tokenCacheKey(config, username);
        CachedToken cached = tokenCache.get(key);
        if (cached != null && !cached.isExpired()) {
            return cached.token();
        }
        String url = resolveUrl(config.getTokenUrl(), config.getBaseUrl(), ServicePathConstants.TOKEN_PATH);
        Map<String, Object> form = new HashMap<>();
        form.put("username", username);
        form.put("password", password);
        form.put("scope", config.getScope());
        form.put("grant_type", config.getGrantType());
        String auth = Base64.getEncoder().encodeToString(
            (config.getClientId() + ":" + config.getClientSecret()).getBytes(StandardCharsets.UTF_8));
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Basic " + auth);
        headers.put(HttpHeaders.CONTENT_TYPE, "application/x-www-form-urlencoded");

        String response = HttpRequest.post(url)
            .addHeaders(headers)
            .form(form)
            .timeout(10_000)
            .execute()
            .body();

        String token = ChsResponseParser.requireAccessToken(response);
        int expiresIn = ChsResponseParser.resolveExpiresInSeconds(response, TOKEN_CACHE_FALLBACK_SECONDS);
        long expireAtMs = ChsResponseParser.resolveTokenCacheExpireAtMs(
            token, expiresIn, TOKEN_CACHE_SKEW_SECONDS);
        tokenCache.put(key, new CachedToken(token, expireAtMs));
        return token;
    }

    /**
     * 丢弃指定契约当前 OAuth 用户的本地 Token 缓存。
     *
     * @param config  契约
     * @param context Token 上下文
     */
    private void invalidateCachedToken(ContractConfig config, InvokeContext context) {
        String username = resolveOauthUsername(config, context);
        tokenCache.remove(tokenCacheKey(config, username));
    }

    /**
     * 组装 Token 缓存键（含 configEpoch，契约热加载后自动隔离旧 Token）。
     *
     * @param config   契约
     * @param username OAuth 用户名
     * @return 缓存键
     */
    private static String tokenCacheKey(ContractConfig config, String username) {
        return "CHS_TOKEN:" + ContractConfigLoader.getConfigEpoch() + ":"
            + config.getAdmVs() + ":" + config.getBusNo() + ":" + username;
    }

    /**
     * 进程内 Token 缓存条目。
     *
     * @param token      Access Token
     * @param expireAtMs 本地失效 epoch 毫秒
     */
    private record CachedToken(String token, long expireAtMs) {
        /**
         * 是否已到本地失效时刻。
         *
         * @return true 表示不可再复用
         */
        boolean isExpired() {
            return System.currentTimeMillis() >= expireAtMs;
        }
    }

    private static String resolveUrl(String explicitUrl, String baseUrl, String path) {
        if (explicitUrl != null && !explicitUrl.isBlank()) {
            return stripTrailingSlash(explicitUrl.trim());
        }
        return buildUrl(baseUrl, path);
    }

    private static String buildUrl(String baseUrl, String path) {
        if (baseUrl == null) {
            baseUrl = "";
        }
        if (path == null) {
            path = "";
        }
        baseUrl = stripTrailingSlash(baseUrl);
        path = ensureLeadingSlash(path);
        return baseUrl + path;
    }

    private InvokeContext normalizeContext(InvokeContext context) {
        InvokeContext.InvokeContextBuilder builder;
        if (context != null) {
            builder = context.toBuilder();
        } else {
            builder = InvokeContext.builder();
        }
        if (context == null || context.getOperatorId() == null || context.getOperatorId().isBlank()) {
            builder.operatorId(signCredentialResolver.resolveOperatorId(context));
        }
        if (context == null || context.getOperatorName() == null || context.getOperatorName().isBlank()) {
            builder.operatorName(signCredentialResolver.resolveOperatorName(context));
        }
        return builder.build();
    }
}
