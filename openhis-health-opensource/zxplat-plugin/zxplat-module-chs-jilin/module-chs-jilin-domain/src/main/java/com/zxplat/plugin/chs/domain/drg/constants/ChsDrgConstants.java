/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.drg.constants;

/**
 * DRG/DIP 分组与结算清单质控查询常量（3604–3607 / 4104）。
 */
public final class ChsDrgConstants {

    /** 分页缺省页码（规范 page_num 必填，调用方可省略由本模块回填）。 */
    public static final int DEFAULT_PAGE_NUM = 1;

    /** 分页缺省页大小（单页不宜过大，便于联调与前端后续分页）。 */
    public static final int DEFAULT_PAGE_SIZE = 100;

    /** 结算年月正则：yyyyMM。 */
    public static final String SETL_YM_PATTERN = "\\d{6}";

    private ChsDrgConstants() {
    }
}
