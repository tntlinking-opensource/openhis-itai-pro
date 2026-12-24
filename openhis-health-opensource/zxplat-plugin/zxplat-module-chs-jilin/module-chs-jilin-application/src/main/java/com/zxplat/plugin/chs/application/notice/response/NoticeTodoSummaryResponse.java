/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.notice.response;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 催办待办 OPEN 汇总（R-04 summary）。
 */
@Data
public class NoticeTodoSummaryResponse {
    /** OPEN 状态且类型为 STOP 的待办数。 */
    private long stopOpenCount;
    /** OPEN 状态且类型为 PAY_CLASS 的待办数。 */
    private long payClassOpenCount;
    /** 当前租户 OPEN 待办全部不重复生效日（降序）。 */
    private List<String> effectiveDates = new ArrayList<>();
    /** 与当前筛选条件下待办匹配的院内项目数（去重）。 */
    private long matchedHisProductCount;
}
