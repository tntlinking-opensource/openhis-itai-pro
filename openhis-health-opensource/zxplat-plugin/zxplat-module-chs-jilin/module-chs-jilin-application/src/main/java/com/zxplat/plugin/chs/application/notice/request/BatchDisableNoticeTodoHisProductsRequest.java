/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.notice.request;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 待办批量停用院内基础目录（按 busNo）。
 */
@Data
public class BatchDisableNoticeTodoHisProductsRequest {
    /** 院内项目编码列表（必填）。 */
    private List<String> busNos = new ArrayList<>();
    /** 操作者；可空。 */
    private Long operatorId;
}