/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 住院费用明细报表常量（AS-RPT-009 IF-RPT-IFD-01～04）。
 */
public interface InpatientFeeDetailReportConstants {

    /** 呈现模式：费用类型净汇总 Tab。 */
    String PRESENTATION_MODE_SUMMARY = "SUMMARY";

    /** 呈现模式：就诊块明细 Tab。 */
    String PRESENTATION_MODE_DETAIL = "DETAIL";

    /** 汇总 Tab 展示文案。 */
    String PRESENTATION_MODE_SUMMARY_LABEL = "汇总";

    /** 明细 Tab 展示文案。 */
    String PRESENTATION_MODE_DETAIL_LABEL = "明细";

    /** 默认激活 Tab（汇总）。 */
    String DEFAULT_ACTIVE_TAB = PRESENTATION_MODE_SUMMARY;

    /**
     * 明细行合并模式：不合并（按收费行原样展示）。
     *
     * <p>须显式传本值才逐行；空/null 默认走 {@link #LINE_MERGE_MODE_BY_DEFINITION}（BR-RPT-IFD-007）。</p>
     */
    String LINE_MERGE_MODE_LINE = "LINE";

    /**
     * 明细行合并模式：同就诊块内按<strong>产品品规</strong>合并金额（API 码名历史遗留为 BY_DEFINITION）。
     *
     * <p>分桶键优先 {@code ChargeItem.product_table + product_id + quantityUnit}
     * （与展示项目编码同源）；无产品时回落 {@code definitionId + quantityUnit}。
     * 仅合并当前页/当前扫描批的块内行，不做全窗物化后再并。不同产品（如静脉输液主项与第2瓶加收）仍分行。</p>
     */
    String LINE_MERGE_MODE_BY_DEFINITION = "BY_DEFINITION";

    /**
     * 明细行合并默认模式：按患者就诊块内同产品品规净合计（住院费用行极多，禁止默认逐条铺开）。
     */
    String DEFAULT_LINE_MERGE_MODE = LINE_MERGE_MODE_BY_DEFINITION;

    /** 默认分页大小（就诊块数/页）。 */
    int DEFAULT_PAGE_SIZE = 10;

    /** 结算状态筛：全部（已结 + 待结算）。 */
    String SETTLEMENT_STATUS_ALL = "ALL";

    /** 结算状态筛：已结算。 */
    String SETTLEMENT_STATUS_SETTLED = "SETTLED";

    /** 结算状态筛：待结算。 */
    String SETTLEMENT_STATUS_PENDING = "PENDING_SETTLEMENT";

    /** 结算状态筛文案：全部。 */
    String SETTLEMENT_STATUS_ALL_LABEL = "全部";

    /** 结算状态筛文案：已结算。 */
    String SETTLEMENT_STATUS_SETTLED_LABEL = "已结算";

    /** 结算状态筛文案：待结算。 */
    String SETTLEMENT_STATUS_PENDING_LABEL = "待结算";

    /** 导出行数上限。 */
    int EXPORT_MAX_ROWS = ExportLimitConstants.EXPORT_MAX_ROWS;

    /** 导出 xlsx MIME 类型。 */
    String EXPORT_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** 明细导出工作表名。 */
    String EXPORT_SHEET_NAME_DETAIL = "住院费用明细";

    /** 汇总导出工作表名。 */
    String EXPORT_SHEET_NAME_SUMMARY = "住院费用汇总";

    /** 收费员下拉预加载条数上限。 */
    int CASHIER_OPTION_PAGE_SIZE = 500;

    /** 全量扫描就诊块时的分页尺寸。 */
    int ENCOUNTER_BLOCK_SCAN_PAGE_SIZE = 1000;

    /** 未登录或主数据加载失败（IF-RPT-IFD-01）。 */
    String EX_RPT_IFD_101 = "EX-RPT-IFD-101";

    /** 日期区间或分页/Tab 参数非法（IF-RPT-IFD-02～04）。 */
    String EX_RPT_IFD_102 = "EX-RPT-IFD-102";

    /** 查询失败或数据不完整（IF-RPT-IFD-02/03）。 */
    String EX_RPT_IFD_103 = "EX-RPT-IFD-103";

    /** 导出失败（IF-RPT-IFD-04）。 */
    String EX_RPT_IFD_104 = "EX-RPT-IFD-104";
}
