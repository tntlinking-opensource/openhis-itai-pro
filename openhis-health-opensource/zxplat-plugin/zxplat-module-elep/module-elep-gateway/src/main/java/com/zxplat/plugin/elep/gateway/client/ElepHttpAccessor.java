/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.gateway.client;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.elep.domain.config.ElepContractConfig;
import com.zxplat.plugin.elep.domain.config.ElepContractConfigLoader;
import com.zxplat.plugin.elep.gateway.session.HseEncAndDecUtil;
import com.zxplat.plugin.elep.gateway.session.SignUtil;
import com.zxplat.plugin.elep.domain.gateway.ElepOpCode;
import com.zxplat.plugin.elep.domain.gateway.ElepPlatformResponse;
import com.zxplat.framework.core.application.exception.BusinessException;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 电子处方中台 HTTP 调用：HSE 加密 POST、SM4 解密响应。
 * <p>{@code transport=rest}：直连 {@code ele_base_url + /fixmedins/*}（如吉林）；
 * {@code transport=fsi}：HSE 作 FSI {@code input}、infno=Ld*（如内蒙古 uif-hsaf）。省市差异只改契约。</p>
 */
@Slf4j
@Component
public class ElepHttpAccessor {

    private static final DateTimeFormatter MSGID_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final AtomicInteger MSGID_SEQ = new AtomicInteger(0);
    private static final AtomicBoolean FSI_SELF_TEST_DONE = new AtomicBoolean(false);
    /** null=未跑；true=过签；false=签名失败 */
    private static volatile Boolean FSI_SELF_TEST_PASSED;

    public ElepPlatformResponse post(String contractBusNo, ElepOpCode opCode, Object input) {
        return post(contractBusNo, opCode, input, null);
    }

    /**
     * @param insuplcAdmdvs 参保地医保区划；空则 FSI 回退契约就医地 {@code adm_vs}
     */
    public ElepPlatformResponse post(
            String contractBusNo, ElepOpCode opCode, Object input, String insuplcAdmdvs) {
        ElepContractConfig config = requireConfig(contractBusNo);
        JSONObject body = toJsonObject(input);
        boolean fsi = config.isFsiTransport();
        if (fsi) {
            runFsiSelfTestOnce(config);
            if (Boolean.FALSE.equals(FSI_SELF_TEST_PASSED)) {
                throw new BusinessException(
                        "ELEP_FSI_SIGN_SELFTEST_FAILED",
                        "电子处方 FSI 签名自检失败（密钥/国密运行时），请核对 pre_app_id/pre_app_secret/pre_prv_key 后重启");
            }
        }
        if (fsi && opCode == ElepOpCode.A0001) {
            dumpA0001PlainForDiag(body);
        }
        if (fsi && opCode == ElepOpCode.A0004) {
            dumpA0004PlainForDiag(body);
        }
        JSONObject encrypted;
        try {
            encrypted = fsi
                    ? HseEncAndDecUtil.encryptMsgFsi(
                            config.getPreAppId(),
                            config.getPreAppSecret(),
                            config.getPrePrvKey(),
                            body)
                    : HseEncAndDecUtil.encryptMsg(
                            config.getPreAppId(),
                            config.getPreAppSecret(),
                            config.getPrePrvKey(),
                            opCode.getCode(),
                            body);
        } catch (Exception e) {
            throw new BusinessException("ELEP_ENCRYPT_FAILED", "电子处方请求加密失败: " + e.getMessage());
        }
        log.info(
                "ELEP HSE wire opCode={} appIdLen={} secretLen={} prvLen={} encLen={} signLen={} bodyPlainLen={} bodyFp={} appIdFp={} secretFp={} selfTest={} insuplc={}",
                opCode.getCode(),
                len(config.getPreAppId()),
                len(config.getPreAppSecret()),
                len(config.getPrePrvKey()),
                len(encrypted.getString("encData")),
                len(encrypted.getString("signData")),
                body.toJSONString().length(),
                fingerprint(body.toJSONString()),
                fingerprint(config.getPreAppId()),
                fingerprint(config.getPreAppSecret()),
                FSI_SELF_TEST_PASSED,
                StringUtils.defaultIfBlank(insuplcAdmdvs, config.getAdmVs()));

        if (fsi) {
            return postViaFsi(config, opCode, encrypted, insuplcAdmdvs);
        }
        return postViaRest(config, opCode, encrypted);
    }

    private ElepPlatformResponse postViaRest(ElepContractConfig config, ElepOpCode opCode, JSONObject encrypted) {
        String url = buildUrl(config.getEleBaseUrl(), opCode.getDefaultPath());
        String requestJson = buildWireJson(encrypted);
        log.debug("ELEP REST POST {} opCode={}", url, opCode.getCode());
        HttpResponse response = HttpRequest.post(url)
                .header("Content-Type", "application/json; charset=utf-8")
                .timeout(config.getHttpTimeoutMs())
                .body(requestJson)
                .execute();
        if (response.getStatus() != 200) {
            throw new BusinessException("ELEP_HTTP_FAILED", "电子处方网络请求失败，HTTP " + response.getStatus());
        }
        return decryptPlatformBody(config, response.body());
    }

    /**
     * 对齐旧 HIS {@code LdEpcTest}：FSI 头 + input=HSE RequestDTO JSON 字符串。
     *
     * @param insuplcAdmdvs 参保地；空则回退就医地 {@code adm_vs}
     */
    private ElepPlatformResponse postViaFsi(
            ElepContractConfig config, ElepOpCode opCode, JSONObject encrypted, String insuplcAdmdvs) {
        String infno = config.resolveFsiInfno(opCode);
        if (StringUtils.isBlank(infno)) {
            throw new BusinessException(
                    "ELEP_FSI_INFNO_MISSING",
                    "内蒙古 FSI 未配置 "
                            + opCode.getCode()
                            + " 的交易号(infno)。主链 A0001–A0004 已有默认 Ld；"
                            + "查询类请在 elep-contract.properties 配置 fsi_infno_a0005 / fsi_infno_a0006"
                            + "（或 fsi_infno_circ_drug），数值向局端索取。");
        }
        String url = config.getEleBaseUrl().trim();
        String resolvedInsuplc = StringUtils.defaultIfBlank(insuplcAdmdvs, config.getAdmVs());
        JSONObject fsi = new JSONObject();
        fsi.put("infno", infno);
        fsi.put("msgid", nextMsgId(config.getFixmedinsCode()));
        fsi.put("mdtrtarea_admvs", config.getAdmVs());
        fsi.put("insuplc_admdvs", resolvedInsuplc);
        fsi.put("recer_sys_code",
                StringUtils.defaultIfBlank(config.getFsiRecerSysCode(), "EPC_LOCAL"));
        fsi.put("dev_no", "");
        fsi.put("dev_safe_info", "");
        fsi.put("cainfo", "");
        fsi.put("signtype", "");
        fsi.put("infver", StringUtils.defaultIfBlank(config.getFsiInfver(), "2.0.1"));
        fsi.put("opter_type", "1");
        fsi.put("opter", "01");
        fsi.put("opter_name", "系统");
        fsi.put("inf_time", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        fsi.put("fixmedins_code", config.getFixmedinsCode());
        fsi.put("fixmedins_name", config.getFixmedinsName());
        fsi.put("sign_no", "");
        // 对齐 LdEpcTest：input 为 HSE JSON 字符串，避免嵌套对象二次序列化改写签文字段
        String hseJson = encrypted.toJSONString();
        fsi.put("input", hseJson);

        String requestJson = fsi.toJSONString();
        log.info(
                "ELEP FSI POST {} infno={} opCode={} msgid={} mdtrtarea={} insuplc={} hseLen={} reqLen={} encFp={}",
                url,
                infno,
                opCode.getCode(),
                fsi.getString("msgid"),
                config.getAdmVs(),
                resolvedInsuplc,
                hseJson.length(),
                requestJson.length(),
                fingerprint(encrypted.getString("encData")));
        HttpResponse response = HttpRequest.post(url)
                .header("Content-Type", "application/json; charset=utf-8")
                .timeout(config.getHttpTimeoutMs())
                .body(requestJson.getBytes(StandardCharsets.UTF_8))
                .execute();
        if (response.getStatus() != 200) {
            throw new BusinessException("ELEP_HTTP_FAILED", "电子处方网络请求失败，HTTP " + response.getStatus());
        }
        JSONObject resObj = JSON.parseObject(response.body());
        if (resObj == null) {
            throw new BusinessException("ELEP_PARSE_FAILED", "电子处方 FSI 响应解析失败");
        }
        if (!"0".equals(String.valueOf(resObj.get("infcode")))) {
            String err = resObj.getString("err_msg");
            if (err != null && err.contains("签名") && Boolean.TRUE.equals(FSI_SELF_TEST_PASSED)) {
                log.error(
                        "ELEP FSI 业务签名失败（自检已通过）infno={} msgid={} hseLen={} encFp={} err={}",
                        infno,
                        fsi.getString("msgid"),
                        hseJson.length(),
                        fingerprint(encrypted.getString("encData")),
                        err);
            }
            throw new BusinessException(
                    "ELEP_FSI_FAILED",
                    StringUtils.defaultIfBlank(err, "电子处方 FSI 调用失败 infcode=" + resObj.get("infcode")));
        }
        Object output = resObj.get("output");
        if (output == null) {
            throw new BusinessException("ELEP_PARSE_FAILED", "电子处方 FSI 响应无 output");
        }
        String hseBody = output instanceof String ? (String) output : JSON.toJSONString(output);
        return decryptPlatformBody(config, hseBody);
    }

    private ElepPlatformResponse decryptPlatformBody(ElepContractConfig config, String body) {
        ElepPlatformResponse platformResponse = JSON.parseObject(body, ElepPlatformResponse.class);
        if (platformResponse == null) {
            throw new BusinessException("ELEP_PARSE_FAILED", "电子处方响应解析失败");
        }
        if (platformResponse.getCode() == 0 && StringUtils.isNotBlank(platformResponse.getEncData())) {
            try {
                String decrypted = HseEncAndDecUtil.sm4Decrypt(
                        config.getPreAppId(), config.getPreAppSecret(), platformResponse.getEncData());
                platformResponse.setDecryptedBody(decrypted);
            } catch (Exception e) {
                throw new BusinessException("ELEP_DECRYPT_FAILED", "电子处方响应解密失败: " + e.getMessage());
            }
        }
        return platformResponse;
    }

    private static ElepContractConfig requireConfig(String contractBusNo) {
        ElepContractConfig config = ElepContractConfigLoader.getByBusNo(contractBusNo);
        if (config == null || !config.isEnabled()) {
            throw new BusinessException("ELEP_CONFIG_MISSING", "未找到或未启用的 elep-contract 配置: " + contractBusNo);
        }
        if (StringUtils.isBlank(config.getEleBaseUrl())) {
            throw new BusinessException("ELEP_BASE_URL_MISSING", "ele_base_url 未配置: " + contractBusNo);
        }
        if (StringUtils.isAnyBlank(config.getPreAppId(), config.getPreAppSecret(), config.getPrePrvKey())) {
            throw new BusinessException("ELEP_HSE_KEY_MISSING", "pre_app_id/pre_app_secret/pre_prv_key 未配置: " + contractBusNo);
        }
        return config;
    }

    /**
     * 规范：定点编号(12)+yyyyMMddHHmmss(14)+顺序号(4)=30。多一位会被联德判「发送方报文ID不合法」。
     */
    private static String nextMsgId(String fixmedinsCode) {
        String org = StringUtils.defaultString(fixmedinsCode).trim();
        if (org.length() > 12) {
            org = org.substring(0, 12);
        } else if (org.length() < 12) {
            org = String.format("%-12s", org).replace(' ', '0');
        }
        int seq = MSGID_SEQ.incrementAndGet();
        if (seq > 9999) {
            MSGID_SEQ.set(1);
            seq = 1;
        }
        // 与 CHS MsgIdUtil / HIS RandomUtil.randomNumbers(4) 对齐：末 4 位随机亦可；此处用递增保证同秒唯一
        return org + LocalDateTime.now().format(MSGID_TIME) + String.format("%04d", seq);
    }

    private static String buildUrl(String baseUrl, String path) {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        String suffix = path.startsWith("/") ? path : "/" + path;
        return base + suffix;
    }

    private static JSONObject toJsonObject(Object input) {
        if (input instanceof JSONObject jsonObject) {
            return jsonObject;
        }
        return JSON.parseObject(JSON.toJSONString(input));
    }

    private static int len(String value) {
        return value == null ? 0 : value.length();
    }

    /** 仅日志指纹，避免密钥落盘。 */
    private static String fingerprint(String value) {
        if (StringUtils.isBlank(value)) {
            return "empty";
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 4; i++) {
                sb.append(String.format("%02x", dig[i]));
            }
            return sb + "/" + value.length();
        } catch (Exception e) {
            return "err/" + value.length();
        }
    }

    /**
     * 将 A0001 明文落到临时目录，便于与独立探针对照（含业务字段，勿外传）。
     */
    private static void dumpA0001PlainForDiag(JSONObject body) {
        try {
            Path dir = Path.of(System.getProperty("java.io.tmpdir"), "elep_sign_probe");
            Files.createDirectories(dir);
            Path file = dir.resolve("app_a0001_plain.json");
            String plain = body == null ? "{}" : body.toJSONString();
            Files.writeString(file, plain, StandardCharsets.UTF_8);
            JSONObject normalized = HseEncAndDecUtil.normalizeFsiBody(body);
            Path normFile = dir.resolve("app_a0001_normalized.json");
            Files.writeString(normFile, normalized.toJSONString(), StandardCharsets.UTF_8);
            log.info(
                    "ELEP A0001 plain dumped path={} plainLen={} plainFp={} normLen={} normFp={}",
                    file,
                    plain.length(),
                    fingerprint(plain),
                    normalized.toJSONString().length(),
                    fingerprint(normalized.toJSONString()));
        } catch (Exception e) {
            log.warn("ELEP A0001 plain dump failed: {}", e.getMessage());
        }
    }

    /**
     * A0004 撤销明文诊断：确认 undoDrCertType / undoDrCertno / undoTime 未被 normalize 丢掉。
     */
    private static void dumpA0004PlainForDiag(JSONObject body) {
        try {
            JSONObject normalized = HseEncAndDecUtil.normalizeFsiBody(body);
            log.info(
                    "ELEP A0004 revoke plain keys certType={} certnoLen={} undoTime={} undoDrName={} hiRxno={} normFp={}",
                    normalized == null ? null : normalized.getString("undoDrCertType"),
                    normalized == null || normalized.getString("undoDrCertno") == null
                            ? 0
                            : normalized.getString("undoDrCertno").length(),
                    normalized == null ? null : normalized.getString("undoTime"),
                    normalized == null ? null : normalized.getString("undoDrName"),
                    normalized == null ? null : normalized.getString("hiRxno"),
                    fingerprint(normalized == null ? "{}" : normalized.toJSONString()));
            Path dir = Path.of(System.getProperty("java.io.tmpdir"), "elep_sign_probe");
            Files.createDirectories(dir);
            Path file = dir.resolve("app_a0004_normalized.json");
            Files.writeString(
                    file,
                    normalized == null ? "{}" : normalized.toJSONString(),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("ELEP A0004 plain dump failed: {}", e.getMessage());
        }
    }

    /**
     * 首次 FSI 调用前用固定小报文探测「签名结果不一致」是否由密钥/运行时加密引起。
     * 业务校验失败（非签名）视为自检通过。
     */
    private void runFsiSelfTestOnce(ElepContractConfig config) {
        if (!FSI_SELF_TEST_DONE.compareAndSet(false, true)) {
            return;
        }
        try {
            JSONObject probe = new JSONObject();
            probe.put("bizTypeCode", "01");
            probe.put("hospRxno", "SELFTEST" + System.currentTimeMillis());
            JSONObject hse = HseEncAndDecUtil.encryptMsgFsi(
                    config.getPreAppId(), config.getPreAppSecret(), config.getPrePrvKey(), probe);
            JSONObject fsi = new JSONObject();
            fsi.put("infno", ElepOpCode.A0001.getFsiInfno());
            fsi.put("msgid", nextMsgId(config.getFixmedinsCode()));
            fsi.put("mdtrtarea_admvs", config.getAdmVs());
            fsi.put("insuplc_admdvs", config.getAdmVs());
            fsi.put("recer_sys_code",
                    StringUtils.defaultIfBlank(config.getFsiRecerSysCode(), "EPC_LOCAL"));
            fsi.put("dev_no", "");
            fsi.put("dev_safe_info", "");
            fsi.put("cainfo", "");
            fsi.put("signtype", "");
            fsi.put("infver", StringUtils.defaultIfBlank(config.getFsiInfver(), "2.0.1"));
            fsi.put("opter_type", "1");
            fsi.put("opter", "01");
            fsi.put("opter_name", "系统");
            fsi.put("inf_time", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            fsi.put("fixmedins_code", config.getFixmedinsCode());
            fsi.put("fixmedins_name", config.getFixmedinsName());
            fsi.put("sign_no", "");
            fsi.put("input", hse.toJSONString());
            HttpResponse response = HttpRequest.post(config.getEleBaseUrl().trim())
                    .header("Content-Type", "application/json; charset=utf-8")
                    .timeout(Math.min(config.getHttpTimeoutMs(), 15000))
                    .body(fsi.toJSONString().getBytes(StandardCharsets.UTF_8))
                    .execute();
            JSONObject resObj = JSON.parseObject(response.body());
            String err = resObj == null ? null : resObj.getString("err_msg");
            if (err != null && err.contains("签名")) {
                FSI_SELF_TEST_PASSED = Boolean.FALSE;
                log.error(
                        "ELEP FSI 自检签名失败 appIdFp={} secretFp={} prvLen={} err={}",
                        fingerprint(config.getPreAppId()),
                        fingerprint(config.getPreAppSecret()),
                        len(config.getPrePrvKey()),
                        err);
            } else {
                FSI_SELF_TEST_PASSED = Boolean.TRUE;
                log.info(
                        "ELEP FSI 自检签名通过（业务报文若再报签名不一致，请对照 plain dump / bodyFp） err={}",
                        StringUtils.abbreviate(err, 120));
            }
        } catch (Exception e) {
            // 网络类异常：不置通过，允许本次业务继续试；下次进程启动会重跑自检
            log.warn("ELEP FSI 自检异常（未判定通过）: {}", e.getMessage());
        }
    }

    /** 对齐 ybapp {@code sendDatas} 的 wire JSON 拼接顺序。 */
    private static String buildWireJson(JSONObject encrypted) {
        String encData = encrypted.getString("encData");
        String signData = encrypted.getString("signData");
        JSONObject copy = JSON.parseObject(encrypted.toJSONString());
        copy.remove("encData");
        copy.remove("signData");
        String sorted = SignUtil.getValue(copy);
        if (sorted.endsWith("}")) {
            sorted = sorted.substring(0, sorted.length() - 1);
        }
        return sorted + ",\"encData\":\"" + encData + "\",\"signData\":\"" + signData + "\"}";
    }
}
