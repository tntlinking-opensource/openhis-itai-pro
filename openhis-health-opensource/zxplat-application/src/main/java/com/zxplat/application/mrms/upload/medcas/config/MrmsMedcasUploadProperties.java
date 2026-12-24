/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 病案医保上报开关（4401 / 4402 / 4701 / 一键编排）。
 *
 * <p>前缀 {@code zxplat.mrms.upload}。由院点 {@code application.yml} 配置：
 * 4401 关则一键跳过/单侧拒绝；4402 关则医嘱上传/预览拒绝；4701 关则电子病历上传/预览拒绝。
 * 前端入口由各院点分支自管。</p>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "zxplat.mrms.upload")
public class MrmsMedcasUploadProperties {

    /**
     * 是否启用 4401 病案首页上传。
     *
     * <p>默认 {@code true}；矩阵「4401 暂不对接」的院点配 {@code false}：
     * 一键上报跳过 4401；单侧 upload/preview 拒绝。</p>
     */
    private boolean homepage4401Enabled = true;

    /**
     * 是否启用 4402 住院医嘱上传。
     *
     * <p>默认 {@code true}；不需要的院点配 {@code false}：一键跳过、单侧拒绝。</p>
     */
    private boolean order4402Enabled = true;

    /**
     * 是否启用 4701 电子病历上传。
     *
     * <p>默认 {@code true}；不需要的院点配 {@code false}（并确保 EMR 元数据已配置 chsKeys）。
     * 关闭时一键上报不含本步，单侧上传/预览/重试拒绝。</p>
     */
    private boolean emr4701Enabled = true;
}
