/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.notice.request;

import lombok.Data;

/**
 * 应用差异预览请求（IF-CHS-CAT-005-R-06）。
 */
@Data
public class PreviewNoticeApplyRequest {

    /** 文件头主键；必填。 */
    private Long docId;

    /** 样例列表页码（从 1 开始，默认 1）。 */
    private Integer page;

    /** 样例每页条数（默认 20，上限 200）。 */
    private Integer size;

    /** 关键字：模糊匹配名称、目录编码、项目代码。 */
    private String keyword;
}
