/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.catalog;

import lombok.Getter;
import lombok.Setter;

/**
 * 医保药品类目录镜像行（1301/1302 等；饮片批量导入主要用 list_type=102）。
 */
@Getter
@Setter
public class InsuranceMedicationCatalogRow {

    /** 医保目录编码（hilist_code）。 */
    private String hilistCode;

    /** 医保目录名称（hilist_name）。 */
    private String hilistName;

    /** 拼音助记（可空）。 */
    private String pinyin;

    /** 规格（可空）。 */
    private String spec;

    /** 批准文号（可空）。 */
    private String aprvno;

    /** 生产企业名称（可空）。 */
    private String prodentpName;

    /** 收费项目等级（可空）。 */
    private String chrgitmLv;

    /** 最小包装单位（可空）。 */
    private String minPacunt;

    /** 最小制剂单位（可空）。 */
    private String minPrepunt;
}
