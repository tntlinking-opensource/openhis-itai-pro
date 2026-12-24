/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.notice.dto;

import lombok.Data;

/**
 * 应用差异预览样例 DTO。
 */
@Data
public class ApplyPreviewSampleDto {

    /** 动作。 */
    private String action;

    /** 国家目录编码。 */
    private String hilistCode;

    /** 项目码。 */
    private String projectCode;

    /** 目录/项目名称。 */
    private String hilistName;

    /** 影响摘要。 */
    private String effectSummary;
}
