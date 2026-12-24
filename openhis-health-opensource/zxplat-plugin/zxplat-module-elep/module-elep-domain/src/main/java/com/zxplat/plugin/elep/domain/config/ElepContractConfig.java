/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.config;

import com.zxplat.plugin.elep.domain.gateway.ElepOpCode;
import lombok.Data;

import java.util.Collections;
import java.util.Map;

/** 电子处方终端配置（密钥、平台 URL、PDF 路径等）。 */
@Data
public class ElepContractConfig {

    private String busNo;
    private String contractName;
    private String fixmedinsCode;
    private String fixmedinsName;
    private String admVs;
    /**
     * REST：中台根（拼 /fixmedins/*）；FSI：完整 medical/service URL。
     */
    private String eleBaseUrl;
    /**
     * 出站运输：{@code rest}（默认，直连处方中心）或 {@code fsi}（HSE 包进地方医保 FSI）。
     * 见 {@link #resolveTransport()}。
     */
    private String transport = "rest";
    /** FSI 报文 recer_sys_code，电子处方常用 {@code EPC_LOCAL}。 */
    private String fsiRecerSysCode = "EPC_LOCAL";
    /** FSI 报文 infver，联德示例多为 {@code 2.0.1}。 */
    private String fsiInfver = "2.0.1";
    /**
     * OpCode → 地方 FSI infno 覆盖（仅 {@link ElepTransportMode#FSI}）。
     * <p>默认枚举含常见主链 Ld；查询类等由局端告知后配 {@code fsi_infno_a0005} 等。</p>
     */
    private Map<String, String> fsiInfnoByOp = Collections.emptyMap();
    private boolean enabled = true;

    private String preAppId;
    private String preAppSecret;
    private String prePrvKey;
    private String prePubKey;

    private String clientId;
    private String clientSecret;
    private String username;
    private String password;
    private String scope;
    private String grantType;

    private String templatePath;
    private String outputPath;
    private String hospitalSealPath;
    /**
     * 开方医师手写签名兜底图（classpath: / 文件路径）；人员主档无签名时使用。
     */
    private String doctorSignPath;
    /**
     * 审核药师手写签名兜底图（classpath: / 文件路径）；人员主档无签名时使用。
     */
    private String pharmacistSignPath;

    private int httpTimeoutMs = 40_000;
    private boolean catalogCacheEnabled = true;
    private int catalogCacheTtlMinutes = 30;
    private int catalogSearchCacheMaxEntries = 5000;

    /** 省市运输模式；未知值按 REST。 */
    public ElepTransportMode resolveTransport() {
        return ElepTransportMode.fromConfig(transport);
    }

    public boolean isFsiTransport() {
        return resolveTransport() == ElepTransportMode.FSI;
    }

    /**
     * 解析 FSI {@code infno}：契约覆盖优先，否则用 {@link ElepOpCode#getFsiInfno()}。
     *
     * @return 空白表示该 Op 在当前运输下不可用
     */
    public String resolveFsiInfno(ElepOpCode opCode) {
        if (opCode == null) {
            return null;
        }
        if (fsiInfnoByOp != null) {
            String override = fsiInfnoByOp.get(opCode.getCode());
            if (override != null && !override.isBlank()) {
                return override.trim();
            }
        }
        String def = opCode.getFsiInfno();
        return def == null || def.isBlank() ? null : def.trim();
    }
}
