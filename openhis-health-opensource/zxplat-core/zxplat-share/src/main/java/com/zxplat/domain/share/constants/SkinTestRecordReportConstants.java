/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 皮试记录报表读常量（AS-RPT-017）。
 */
public interface SkinTestRecordReportConstants {

    /** 就诊范围：全部（不按 AMB/IMP 收窄）。 */
    String ENCOUNTER_SCOPE_ALL = "ALL";

    /** 就诊范围：门诊。 */
    String ENCOUNTER_SCOPE_AMB = "AMB";

    /** 就诊范围：住院。 */
    String ENCOUNTER_SCOPE_IMP = "IMP";

    /** 临床结果筛：全部（不按阴阳性收窄）。 */
    String CLINICAL_STATUS_ALL = "ALL";

    /** 明细分页默认页大小。 */
    int DEFAULT_PAGE_SIZE = 20;

    /** 明细分页上限。 */
    int MAX_PAGE_SIZE = 500;

    /** 导出行数上限。 */
    int EXPORT_MAX_ROWS = ExportLimitConstants.EXPORT_MAX_ROWS;

    /** 导出批次页大小。 */
    int EXPORT_PAGE_SIZE = 500;

    /** 导出 xlsx MIME。 */
    String EXPORT_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** 导出 sheet 名。 */
    String EXPORT_SHEET_NAME = "皮试记录报表";

    /** 导出文件名前缀。 */
    String EXPORT_FILE_PREFIX = "皮试记录报表_";

    /** 初始化失败（IF-RPT-STR-01）。 */
    String EX_RPT_STR_101 = "EX-RPT-STR-101";

    /** 日期或筛选项非法（IF-RPT-STR-02/03）。 */
    String EX_RPT_STR_102 = "EX-RPT-STR-102";

    /** 查询失败（IF-RPT-STR-02）。 */
    String EX_RPT_STR_103 = "EX-RPT-STR-103";

    /** 导出失败（IF-RPT-STR-03）。 */
    String EX_RPT_STR_104 = "EX-RPT-STR-104";
}
