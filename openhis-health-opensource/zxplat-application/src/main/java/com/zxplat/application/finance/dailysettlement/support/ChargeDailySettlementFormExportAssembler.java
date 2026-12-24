/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.dailysettlement.support;

import com.zxplat.application.inpatient.financial.dailysettlement.dto.InpatientDailySettlementChannelRowDto;
import com.zxplat.application.inpatient.financial.dailysettlement.dto.InpatientDailySettlementSummaryDto;
import com.zxplat.application.outpatient.financial.dailysettlement.dto.DailySettlementChannelRowDto;
import com.zxplat.application.outpatient.financial.dailysettlement.dto.DailySettlementSummaryDto;
import com.zxplat.application.shared.financial.dto.DailySettlementExpenseNatureSummaryDto;
import com.zxplat.application.shared.financial.dto.DailySettlementInsuranceTypeSummaryDto;
import com.zxplat.application.shared.financial.dto.DailySettlementSummaryRowDto;
import com.zxplat.application.shared.financial.dto.DailySettlementWorkInjurySummaryDto;
import com.zxplat.framework.core.application.util.ChargeDailySettlementFormExcelExporter;
import com.zxplat.framework.core.application.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 门诊/住院日结合计 → {@link ChargeDailySettlementFormExcelExporter.FormModel}。
 *
 * <p>字段顺序与页面/打印日结单同构：财务分类四列网格、收入汇总四列网格、费用性质明细。</p>
 */
public final class ChargeDailySettlementFormExportAssembler {

    private static final String UNKNOWN_CONTRACT_NAME = "未标注费用性质";
    private static final String UNKNOWN_INSUTYPE_NAME = "未分险种";
    private static final String TYPE_NAME_INDENT = "　";
    private static final String SUMMARY_ROW_KEY_MEDICATION_TOTAL = "medicationTotalAmount";
    private static final String SUMMARY_ROW_KEY_RETAIL_DIFF = "chsRetailUploadDiffAmount";

    private ChargeDailySettlementFormExportAssembler() {
    }

    /**
     * 装配门诊日结合计导出模型。
     *
     * @param sheetName              工作表名
     * @param documentTitle          单据标题
     * @param cashierName            款员展示
     * @param settlementPeriodText   时间窗；空则回落 summary.dateRange
     * @param rows                   财务分类行
     * @param summary                收入汇总
     * @param discountFeatureEnabled 已配置有效折扣时带出折扣合计/应收
     * @return 导出模型
     */
    public static ChargeDailySettlementFormExcelExporter.FormModel toOutpatientFormModel(
        String sheetName,
        String documentTitle,
        String cashierName,
        String settlementPeriodText,
        List<DailySettlementChannelRowDto> rows,
        DailySettlementSummaryDto summary,
        boolean discountFeatureEnabled) {
        String period = resolvePeriod(settlementPeriodText, summary == null ? null : summary.getDateRange());
        List<ChargeDailySettlementFormExcelExporter.LabelAmount> channelItems =
            buildOutpatientChannelItems(summary, discountFeatureEnabled);
        List<ChargeDailySettlementFormExcelExporter.NatureRow> natureRows =
            buildNatureRows(summary == null ? null : summary.getExpenseNatureSummaries());
        DailySettlementWorkInjurySummaryDto workInjury =
            summary == null ? null : summary.getWorkInjurySummary();
        return new ChargeDailySettlementFormExcelExporter.FormModel(
            sheetName,
            documentTitle,
            cashierName,
            period,
            buildFinTypeItems(rows),
            channelItems,
            natureRows,
            buildWorkInjuryCategoryItems(workInjury),
            buildWorkInjuryNatureRows(workInjury));
    }

    /**
     * 装配住院日结合计导出模型。
     *
     * @param sheetName              工作表名
     * @param documentTitle          单据标题
     * @param cashierName            款员展示
     * @param settlementPeriodText   时间窗；空则回落 summary.dateRange
     * @param rows                   财务分类行（与门诊 ChannelRow 同构）
     * @param summary                收入汇总（含预交金拆列）
     * @param discountFeatureEnabled 已配置有效折扣时带出折扣合计/应收
     * @return 导出模型
     */
    public static ChargeDailySettlementFormExcelExporter.FormModel toInpatientFormModel(
        String sheetName,
        String documentTitle,
        String cashierName,
        String settlementPeriodText,
        List<InpatientDailySettlementChannelRowDto> rows,
        InpatientDailySettlementSummaryDto summary,
        boolean discountFeatureEnabled) {
        String period = resolvePeriod(settlementPeriodText, summary == null ? null : summary.getDateRange());
        return new ChargeDailySettlementFormExcelExporter.FormModel(
            sheetName,
            documentTitle,
            cashierName,
            period,
            buildInpatientFinTypeItems(rows),
            buildInpatientChannelItems(summary, discountFeatureEnabled),
            buildNatureRows(summary == null ? null : summary.getExpenseNatureSummaries()),
            List.of(),
            List.of());
    }

    /** 导出模型内有效数据行数（网格项 + 明细行），供响应 rowCount。 */
    public static int countExportRows(ChargeDailySettlementFormExcelExporter.FormModel model) {
        if (model == null) {
            return 0;
        }
        int count = 0;
        if (model.finTypeItems() != null) {
            count = count + model.finTypeItems().size();
        }
        if (model.channelItems() != null) {
            count = count + model.channelItems().size();
        }
        if (model.natureRows() != null) {
            count = count + model.natureRows().size();
        }
        if (model.workInjuryCategoryItems() != null) {
            count = count + model.workInjuryCategoryItems().size();
        }
        if (model.workInjuryNatureRows() != null) {
            count = count + model.workInjuryNatureRows().size();
        }
        return count;
    }

    private static String resolvePeriod(String settlementPeriodText, String summaryDateRange) {
        if (!StringUtils.isEmpty(settlementPeriodText)) {
            return settlementPeriodText.trim();
        }
        if (!StringUtils.isEmpty(summaryDateRange)) {
            return summaryDateRange.trim();
        }
        return "";
    }

    private static List<ChargeDailySettlementFormExcelExporter.LabelAmount> buildFinTypeItems(
        List<DailySettlementChannelRowDto> rows) {
        List<ChargeDailySettlementFormExcelExporter.LabelAmount> items = new ArrayList<>();
        if (rows == null) {
            return items;
        }
        for (DailySettlementChannelRowDto row : rows) {
            if (row == null) {
                continue;
            }
            items.add(toFinTypeLabelAmount(row.getCategory(), row.getAmount()));
        }
        return items;
    }

    private static List<ChargeDailySettlementFormExcelExporter.LabelAmount> buildInpatientFinTypeItems(
        List<InpatientDailySettlementChannelRowDto> rows) {
        List<ChargeDailySettlementFormExcelExporter.LabelAmount> items = new ArrayList<>();
        if (rows == null) {
            return items;
        }
        for (InpatientDailySettlementChannelRowDto row : rows) {
            if (row == null) {
                continue;
            }
            items.add(toFinTypeLabelAmount(row.getCategory(), row.getAmount()));
        }
        return items;
    }

    private static ChargeDailySettlementFormExcelExporter.LabelAmount toFinTypeLabelAmount(
        String category,
        String amount) {
        String label = category;
        if (StringUtils.isEmpty(label)) {
            label = "—";
        }
        return new ChargeDailySettlementFormExcelExporter.LabelAmount(
            label.trim() + "：",
            parseAmount(amount));
    }

    private static List<ChargeDailySettlementFormExcelExporter.LabelAmount> buildOutpatientChannelItems(
        DailySettlementSummaryDto summary,
        boolean discountFeatureEnabled) {
        List<ChargeDailySettlementFormExcelExporter.LabelAmount> items = new ArrayList<>();
        if (summary == null) {
            return items;
        }
        items.add(pair("总收入：", summary.getTotalIncome()));
        items.add(pair("微信：", summary.getWechatAmount()));
        items.add(pair("支付宝：", summary.getAlipayAmount()));
        items.add(pair("银行卡：", summary.getOnlineBankAmount()));
        String cashDue = summary.getCashDueAmount();
        if (StringUtils.isEmpty(cashDue)) {
            cashDue = summary.getCashAmount();
        }
        items.add(pair("应交现金：", cashDue));
        String medicationTotal = summary.getMedicationTotalAmount();
        if (StringUtils.isEmpty(medicationTotal)) {
            medicationTotal = findSummaryRowValue(summary.getSummaryRows(), SUMMARY_ROW_KEY_MEDICATION_TOTAL);
        }
        items.add(pair("药品合计金额：", medicationTotal));
        if (discountFeatureEnabled) {
            items.add(pair("折扣合计：", summary.getDiscountAmount()));
            items.add(pair("应收：", summary.getReceivableAmount()));
        }
        items.add(pair("医保统筹：", summary.getInsuranceCompensationAmount()));
        items.add(pair("个人账户：", summary.getInsuranceAccountAmount()));
        String retailDiff = summary.getChsRetailUploadDiffAmount();
        if (StringUtils.isEmpty(retailDiff)) {
            retailDiff = findSummaryRowValue(summary.getSummaryRows(), SUMMARY_ROW_KEY_RETAIL_DIFF);
        }
        if (!isZeroMoney(retailDiff)) {
            items.add(pair("医保上传差额：", retailDiff));
        }
        List<DailySettlementExpenseNatureSummaryDto> natures = summary.getExpenseNatureSummaries();
        items.add(pair("市医保合计：", findNatureTotalAmount(natures, "市医保")));
        items.add(pair("省医保合计：", findNatureTotalAmount(natures, "省医保")));
        items.add(pair("自费合计：", findNatureTotalAmount(natures, "自费")));
        return items;
    }

    private static List<ChargeDailySettlementFormExcelExporter.LabelAmount> buildInpatientChannelItems(
        InpatientDailySettlementSummaryDto summary,
        boolean discountFeatureEnabled) {
        List<ChargeDailySettlementFormExcelExporter.LabelAmount> items = new ArrayList<>();
        if (summary == null) {
            return items;
        }
        items.add(pair("总收入：", summary.getTotalIncome()));
        items.add(pair("微信：", summary.getWechatAmount()));
        items.add(pair("支付宝：", summary.getAlipayAmount()));
        items.add(pair("银行卡：", summary.getOnlineBankAmount()));
        String cashDue = summary.getCashDueAmount();
        if (StringUtils.isEmpty(cashDue)) {
            cashDue = summary.getCashAmount();
        }
        items.add(pair("应交现金：", cashDue));
        String medicationTotal = summary.getMedicationTotalAmount();
        if (StringUtils.isEmpty(medicationTotal)) {
            medicationTotal = findSummaryRowValue(summary.getSummaryRows(), SUMMARY_ROW_KEY_MEDICATION_TOTAL);
        }
        items.add(pair("药品合计金额：", medicationTotal));
        if (discountFeatureEnabled) {
            items.add(pair("折扣合计：", summary.getDiscountAmount()));
            items.add(pair("应收：", summary.getReceivableAmount()));
        }
        items.add(pair("医保统筹：", summary.getInsuranceCompensationAmount()));
        items.add(pair("个人账户：", summary.getInsuranceAccountAmount()));
        String retailDiff = summary.getChsRetailUploadDiffAmount();
        if (StringUtils.isEmpty(retailDiff)) {
            retailDiff = findSummaryRowValue(summary.getSummaryRows(), SUMMARY_ROW_KEY_RETAIL_DIFF);
        }
        if (!isZeroMoney(retailDiff)) {
            items.add(pair("医保上传差额：", retailDiff));
        }
        List<DailySettlementExpenseNatureSummaryDto> natures = summary.getExpenseNatureSummaries();
        items.add(pair("市医保合计：", findNatureTotalAmount(natures, "市医保")));
        items.add(pair("省医保合计：", findNatureTotalAmount(natures, "省医保")));
        items.add(pair("自费合计：", findNatureTotalAmount(natures, "自费")));
        // 展示名对齐院端台账 / 页面下半区（期间预交费、出院人员预交金、退款金额、补交金额）
        if (summary.getDepositAmount() != null) {
            items.add(pair("期间预交费：", summary.getDepositAmount()));
        }
        if (summary.getDischargedPatientDepositAmount() != null) {
            items.add(pair("出院人员预交金：", summary.getDischargedPatientDepositAmount()));
        }
        if (summary.getDepositRefundAmount() != null) {
            items.add(pair("退款金额：", summary.getDepositRefundAmount()));
        }
        if (summary.getSettleSupplementAmount() != null) {
            items.add(pair("补交金额：", summary.getSettleSupplementAmount()));
        }
        return items;
    }

    private static List<ChargeDailySettlementFormExcelExporter.NatureRow> buildNatureRows(
        List<DailySettlementExpenseNatureSummaryDto> natures) {
        List<ChargeDailySettlementFormExcelExporter.NatureRow> rows = new ArrayList<>();
        if (natures == null) {
            return rows;
        }
        for (DailySettlementExpenseNatureSummaryDto nature : natures) {
            if (nature == null) {
                continue;
            }
            String name = nature.getContractName();
            if (StringUtils.isEmpty(name)) {
                name = UNKNOWN_CONTRACT_NAME;
            }
            boolean insurance = Boolean.TRUE.equals(nature.getInsurance());
            if (insurance) {
                rows.add(new ChargeDailySettlementFormExcelExporter.NatureRow(
                    name.trim(),
                    nature.getPersonCount(),
                    parseAmount(nature.getCashAmount()),
                    parseAmount(nature.getFundAmount()),
                    parseAmount(nature.getAccountAmount()),
                    parseAmount(nature.getTotalAmount()),
                    true));
                rows.addAll(buildInsutypeRows(nature.getInsuranceTypeSummaries()));
                continue;
            }
            rows.add(new ChargeDailySettlementFormExcelExporter.NatureRow(
                name.trim(),
                nature.getPersonCount(),
                null,
                null,
                null,
                parseAmount(nature.getTotalAmount()),
                true));
        }
        return rows;
    }

    private static List<ChargeDailySettlementFormExcelExporter.NatureRow> buildInsutypeRows(
        List<DailySettlementInsuranceTypeSummaryDto> types) {
        List<ChargeDailySettlementFormExcelExporter.NatureRow> rows = new ArrayList<>();
        if (types == null) {
            return rows;
        }
        for (DailySettlementInsuranceTypeSummaryDto type : types) {
            if (type == null) {
                continue;
            }
            String title = type.getInsutypeName();
            if (StringUtils.isEmpty(title)) {
                title = UNKNOWN_INSUTYPE_NAME;
            }
            if (UNKNOWN_INSUTYPE_NAME.equals(title.trim()) && isAllZeroInsutype(type)) {
                continue;
            }
            rows.add(new ChargeDailySettlementFormExcelExporter.NatureRow(
                TYPE_NAME_INDENT + title.trim(),
                type.getPersonCount(),
                parseAmount(type.getCashAmount()),
                parseAmount(type.getFundAmount()),
                parseAmount(type.getAccountAmount()),
                parseAmount(type.getTotalAmount()),
                false));
        }
        return rows;
    }

    private static List<ChargeDailySettlementFormExcelExporter.LabelAmount> buildWorkInjuryCategoryItems(
        DailySettlementWorkInjurySummaryDto workInjury) {
        List<ChargeDailySettlementFormExcelExporter.LabelAmount> items = new ArrayList<>();
        if (workInjury == null) {
            return items;
        }
        items.add(pair("西药中成药：", workInjury.getWesternPatentMedicineAmount()));
        items.add(pair("诊疗：", workInjury.getTreatmentAmount()));
        items.add(pair("耗材：", workInjury.getConsumableAmount()));
        items.add(pair("中草药：", workInjury.getHerbalMedicineAmount()));
        items.add(pair("诊察费：", workInjury.getConsultationFeeAmount()));
        Integer personCount = workInjury.getPersonCount();
        if (personCount == null) {
            personCount = 0;
        }
        // 人次非金额：写在标签侧，金额格留空
        items.add(new ChargeDailySettlementFormExcelExporter.LabelAmount(
            "人次：" + personCount + " 人次",
            null));
        return items;
    }

    private static List<ChargeDailySettlementFormExcelExporter.NatureRow> buildWorkInjuryNatureRows(
        DailySettlementWorkInjurySummaryDto workInjury) {
        List<ChargeDailySettlementFormExcelExporter.NatureRow> rows = new ArrayList<>();
        if (workInjury == null) {
            return rows;
        }
        String name = workInjury.getContractName();
        if (StringUtils.isEmpty(name)) {
            name = "工伤保险";
        }
        rows.add(new ChargeDailySettlementFormExcelExporter.NatureRow(
            name.trim(),
            workInjury.getPersonCount(),
            parseAmount(workInjury.getCashAmount()),
            parseAmount(workInjury.getFundAmount()),
            parseAmount(workInjury.getAccountAmount()),
            parseAmount(workInjury.getTotalAmount()),
            true));
        return rows;
    }

    private static ChargeDailySettlementFormExcelExporter.LabelAmount pair(String label, String amountText) {
        return new ChargeDailySettlementFormExcelExporter.LabelAmount(label, parseAmount(amountText));
    }

    private static String findNatureTotalAmount(
        List<DailySettlementExpenseNatureSummaryDto> natures,
        String keyword) {
        if (natures == null) {
            return "0.00";
        }
        for (DailySettlementExpenseNatureSummaryDto nature : natures) {
            if (nature == null) {
                continue;
            }
            String contractName = nature.getContractName();
            if (contractName != null && contractName.contains(keyword)) {
                if (StringUtils.isEmpty(nature.getTotalAmount())) {
                    return "0.00";
                }
                return nature.getTotalAmount();
            }
        }
        return "0.00";
    }

    private static String findSummaryRowValue(List<DailySettlementSummaryRowDto> rows, String key) {
        if (rows == null || StringUtils.isEmpty(key)) {
            return null;
        }
        for (DailySettlementSummaryRowDto row : rows) {
            if (row == null) {
                continue;
            }
            if (key.equals(StringUtils.trimToEmpty(row.getKey()))) {
                return row.getValue();
            }
        }
        return null;
    }

    private static boolean isAllZeroInsutype(DailySettlementInsuranceTypeSummaryDto type) {
        return isZeroMoney(type.getCashAmount())
            && isZeroMoney(type.getFundAmount())
            && isZeroMoney(type.getAccountAmount())
            && isZeroMoney(type.getTotalAmount());
    }

    private static boolean isZeroMoney(String amountText) {
        if (StringUtils.isEmpty(amountText)) {
            return true;
        }
        BigDecimal amount = parseAmount(amountText);
        if (amount == null) {
            return true;
        }
        return amount.compareTo(BigDecimal.ZERO) == 0;
    }

    /**
     * 展示金额字符串 → BigDecimal；空/「—」→ null。
     *
     * @param amountText 展示金额
     * @return 可写数字格的金额；无法解析时为 null
     */
    private static BigDecimal parseAmount(String amountText) {
        if (StringUtils.isEmpty(amountText)) {
            return null;
        }
        String cleaned = amountText.trim().replace("元", "").replace(",", "").trim();
        if (cleaned.isEmpty() || "—".equals(cleaned) || "-".equals(cleaned)) {
            return null;
        }
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
