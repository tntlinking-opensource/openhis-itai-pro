/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.model;

import lombok.Data;

/**
 * 按院内 busNo 停用基础目录单项结果。
 */
@Data
public class HisProductDisableResult {
    /** 院内项目编码（busNo）。 */
    private String busNo;
    private String productTable;
    private Long productId;
    private String productName;
    /** DISABLED / NOT_FOUND / ALREADY_INACTIVE / SKIPPED。 */
    private String outcome;
    private String message;
}