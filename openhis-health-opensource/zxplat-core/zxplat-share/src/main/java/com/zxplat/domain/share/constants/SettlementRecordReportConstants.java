/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 门住结算记录台账报表读常量（AS-RPT-018）。
 */
public interface SettlementRecordReportConstants {

    /** 报表范围：门诊结算记录。 */
    String REPORT_SCOPE_AMB = "AMB";

    /** 报表范围：出院/住院结算台账。 */
    String REPORT_SCOPE_IMP = "IMP";

    /** 费用性质筛选：自费（与 {@code ContractCategory#SELF_CHARGE} 同码）。 */
    String CONTRACT_CATEGORY_SELF = "SELF_CHARGE";

    /** 费用性质筛选：省医保。 */
    String CONTRACT_CATEGORY_PROVINCIAL = "PROVINCIAL_INSURANCE";

    /** 费用性质筛选：市医保。 */
    String CONTRACT_CATEGORY_MUNICIPAL = "MUNICIPAL_INSURANCE";

    /** 行类型：真结算行。 */
    String ROW_KIND_SETTLEMENT = "SETTLEMENT";

    /** 行类型：就诊小计伪行。 */
    String ROW_KIND_SUBTOTAL = "SUBTOTAL";

    /** 行类型：表尾合计伪行（导出）。 */
    String ROW_KIND_TOTAL = "TOTAL";

    /** 就诊组分页默认页大小。 */
    int DEFAULT_PAGE_SIZE = 20;

    /** 就诊组分页上限。 */
    int MAX_PAGE_SIZE = 500;

    /** 导出行数上限（按结算行计，不含小计/合计伪行）。 */
    int EXPORT_MAX_ROWS = ExportLimitConstants.EXPORT_MAX_ROWS;

    /** 导出批次就诊组页大小。 */
    int EXPORT_PAGE_SIZE = 200;

    /**
     * 全窗页脚金额装配分片大小（payment 主键批）。
     *
     * <p>避免一次 IN 过长与 static/明细一次装载过大。</p>
     */
    int WINDOW_FOOTER_AMOUNT_CHUNK_SIZE = 500;

    /** 导出 xlsx MIME。 */
    String EXPORT_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** 门诊导出名。 */
    String EXPORT_SHEET_NAME_AMB = "门诊结算记录统计";

    /** 住院导出名。 */
    String EXPORT_SHEET_NAME_IMP = "出院病人费用统计明细";

    /** 门诊导出文件名前缀。 */
    String EXPORT_FILE_PREFIX_AMB = "门诊结算记录统计_";

    /** 住院导出文件名前缀。 */
    String EXPORT_FILE_PREFIX_IMP = "出院病人费用统计明细_";

    /** 初始化失败（IF-RPT-SSL-01）。 */
    String EX_RPT_SSL_101 = "EX-RPT-SSL-101";

    /** 日期或筛选项非法（IF-RPT-SSL-02/03）。 */
    String EX_RPT_SSL_102 = "EX-RPT-SSL-102";

    /** 查询失败（IF-RPT-SSL-02）。 */
    String EX_RPT_SSL_103 = "EX-RPT-SSL-103";

    /** fin_type 快照缺失（IF-RPT-SSL-02/03）。 */
    String EX_RPT_SSL_104 = "EX-RPT-SSL-104";

    /** 导出失败（IF-RPT-SSL-03）。 */
    String EX_RPT_SSL_105 = "EX-RPT-SSL-105";
}
