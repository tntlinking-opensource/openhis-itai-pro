/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.model;

import lombok.Data;

/**
 * 应用差异预览查询（R-06）。
 */
@Data
public class PreviewApplyQuery {

    /** 租户。 */
    private Long tenantId;

    /** 文件头主键。 */
    private Long docId;

    /** 样例页码（从 1 开始）。 */
    private int page = 1;

    /** 样例页大小（1～200）。 */
    private int size = 20;

    /** 关键字：模糊匹配名称、目录编码、项目代码。 */
    private String keyword;

    /**
     * 有界页大小。
     *
     * @return 1～200
     */
    public int boundedPageSize() {
        if (size < 1) {
            return 20;
        }
        if (size > 200) {
            return 200;
        }
        return size;
    }

    /**
     * 0-based 页索引。
     *
     * @return 页索引
     */
    public int springPageIndex() {
        if (page < 1) {
            return 0;
        }
        return page - 1;
    }
}
