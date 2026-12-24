/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.catalog.command;

import lombok.Data;
import lombok.experimental.Accessors;

/** 目录多条件搜索请求。 */
@Data
@Accessors(chain = true)
public class ElepCatalogSearchRequest {

    private Long contractId;
    private String contractBusNo;
    /** 药名/拼音；可与文号/编码组合。 */
    private String keyword;
    /** 药品：批准文号模糊（有值时优先走 1301 明细）。 */
    private String aprvno;
    /** 药品：规格模糊（有值时优先走 1301 明细）。 */
    private String spec;
    /** 药品：生产厂家模糊（AND；独立条件，不再借用 keyword 兜底）。 */
    private String prodentpName;
    /** 药品/诊断：医保目录编码精确匹配。 */
    private String hilistCode;
    private int page;
    private int pageSize;
}
