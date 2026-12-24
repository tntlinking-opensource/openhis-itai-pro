/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.document.dockind.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 启停组织配置行命令（DM-CUS-016）。
 */
@Getter
@Setter
public class SetDocKindOrgEnabledCommand {

    /**
     * 配置行主键（必填）。
     */
    private Long id;

    /**
     * 目标启用状态（必填）；false 不进入护理 init options。
     */
    private Boolean enabled;

    /**
     * 操作人医务人员主键（可空）。
     */
    private Long operatorId;
}
