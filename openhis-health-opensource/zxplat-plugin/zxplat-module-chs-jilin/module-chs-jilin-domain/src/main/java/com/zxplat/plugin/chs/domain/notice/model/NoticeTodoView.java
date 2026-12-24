/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.notice.model;

import lombok.Data;

import java.time.LocalDate;

/**
 * 催办待办领域视图。
 */
@Data
public class NoticeTodoView {
    /** 待办主键。 */
    private Long id;
    /** 待办类型（STOP / PAY_CLASS）。 */
    private String todoType;
    /** 国家目录编码。 */
    private String hilistCode;
    /** 物价/项目代码；可空。 */
    private String projectCode;
    /** 产品/目录展示名；可空。 */
    private String productName;
    /** 催办说明（STOP 提前停用提示等）；可空。 */
    private String todoHint;
    /** 院内项目编码（busNo，多条「、」拼接）；可空。 */
    private String hisBusNo;
    /** 院内项目名称（多条「、」拼接）；可空。 */
    private String hisProductName;
    /** 生效/催办参考日。 */
    private LocalDate effectiveDate;
    /** 关联通知文件头；可空。 */
    private Long docId;
    /** 状态（OPEN / CLOSED）。 */
    private String status;
}
