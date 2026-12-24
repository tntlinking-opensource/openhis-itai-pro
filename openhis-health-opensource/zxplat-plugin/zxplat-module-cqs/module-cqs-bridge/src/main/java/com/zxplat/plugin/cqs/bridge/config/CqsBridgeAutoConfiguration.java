/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;

/**
 * CQS Bridge 自动装配：扫描出站客户端与 Port 适配器。
 *
 * <p>默认启用扫描；是否真正调 CQS 由 {@code zxplat.cqs.hook.enabled} 控制。</p>
 */
@AutoConfiguration
@ConditionalOnProperty(name = "zxplat.modules.cqs.enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(CqsHookProperties.class)
@ComponentScan(basePackages = "com.zxplat.plugin.cqs.bridge")
public class CqsBridgeAutoConfiguration {
}
