/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 批量停用院内目录项汇总。
 */
@Data
public class DisableHisProductsResult {
    private int disabledCount;
    private int notFoundCount;
    private int alreadyInactiveCount;
    private List<HisProductDisableResult> items = new ArrayList<>();
}