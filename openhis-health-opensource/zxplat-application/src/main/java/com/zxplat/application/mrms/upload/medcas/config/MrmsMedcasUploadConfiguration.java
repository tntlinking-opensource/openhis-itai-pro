/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 启用 {@link MrmsMedcasUploadProperties}。
 */
@Configuration
@EnableConfigurationProperties(MrmsMedcasUploadProperties.class)
public class MrmsMedcasUploadConfiguration {
}
