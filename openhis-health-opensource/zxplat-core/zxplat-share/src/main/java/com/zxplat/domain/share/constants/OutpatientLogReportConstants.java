/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 门诊日志报表常量（AS-RPT-016）。
 *
 * <p>时间格式复用 {@link GeneralSharedConstants#DATE_DISPLAY_PATTERN}；初复诊码复用
 * {@link EncounterConstants#FIRST_ENUM_FIRST_VISIT}/{@link EncounterConstants#FIRST_ENUM_FOLLOW_UP}。</p>
 */
public interface OutpatientLogReportConstants {

    /** 明细默认页大小。 */
    int DEFAULT_PAGE_SIZE = 20;

    /** 明细分页单页上限。 */
    int MAX_PAGE_SIZE = 500;

    /** 导出内部分页页大小。 */
    int EXPORT_PAGE_SIZE = 500;

    /** 导出行数上限。 */
    int EXPORT_MAX_ROWS = ExportLimitConstants.EXPORT_MAX_ROWS;

    /** 导出 xlsx MIME。 */
    String EXPORT_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** 导出 sheet 名。 */
    String EXPORT_SHEET = "门诊日志";

    /** 导出文件名前缀。 */
    String EXPORT_FILE_PREFIX = "门诊日志_";

    /** 初复诊展示：初诊。 */
    String FIRST_ENUM_TEXT_FIRST_VISIT = "初诊";

    /** 初复诊展示：复诊。 */
    String FIRST_ENUM_TEXT_FOLLOW_UP = "复诊";

    /** 险种短标：职工基本医疗保险（insutype=310）。 */
    String INSUTYPE_TEXT_EMPLOYEE = "职工医保";

    /** 险种短标：城乡居民基本医疗保险（insutype=390）。 */
    String INSUTYPE_TEXT_RESIDENT = "居民医保";

    /** 险种短标：离休人员医疗保障（insutype=340）。 */
    String INSUTYPE_TEXT_RETIRED = "离休";

    /** 险种码：职工基本医疗保险。 */
    String INSUTYPE_CODE_EMPLOYEE = "310";

    /** 险种码：城乡居民基本医疗保险。 */
    String INSUTYPE_CODE_RESIDENT = "390";

    /** 险种码：离休人员医疗保障。 */
    String INSUTYPE_CODE_RETIRED = "340";

    /** 页面初始化失败（IF-RPT-OPL-01）。 */
    String EX_RPT_OPL_101 = "EX-RPT-OPL-101";

    /** 日期非法（IF-RPT-OPL-02/03）。 */
    String EX_RPT_OPL_102 = "EX-RPT-OPL-102";

    /** 查询失败（IF-RPT-OPL-02）。 */
    String EX_RPT_OPL_103 = "EX-RPT-OPL-103";

    /** 导出失败（IF-RPT-OPL-03）。 */
    String EX_RPT_OPL_104 = "EX-RPT-OPL-104";
}
