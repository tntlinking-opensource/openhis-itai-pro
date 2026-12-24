/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 全站目录批导与同步导出行数上限。
 *
 * <p>触顶后截断（导出另标 {@code truncated=true}），防止整表进内存撑爆堆；
 * 不是业务「最多只能有这么多数据」的规则。</p>
 */
public final class ExportLimitConstants {

    private ExportLimitConstants() {
    }

    /**
     * 单次同步导出最大业务行数（药品/耗材/诊疗目录与各类报表统一为 50000）。
     */
    public static final int EXPORT_MAX_ROWS = 50000;

    /**
     * 目录单文件导入有效行上限（药品/耗材/诊疗统一为 10000）。
     */
    public static final int IMPORT_MAX_ROWS = 10000;

    /**
     * 导入模板数据验证下拉覆盖的 Excel 最大行号（1-based）。
     *
     * <p>数据区自第 5 行起，故为 {@code 4 + IMPORT_MAX_ROWS}。</p>
     */
    public static final int IMPORT_VALIDATION_END_ROW = 4 + IMPORT_MAX_ROWS;
}
