/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.core.application.util;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 收费日结单表单式 Excel（POI 真 xlsx）：四列「标签+金额」网格 + 费用性质明细表。
 *
 * <p>对齐页面日结单版式；金额写数字单元格（可框选求和）。供门诊/住院日结合计导出共用。</p>
 */
public final class ChargeDailySettlementFormExcelExporter {

    /** 四组标签/金额共 8 列。 */
    private static final int GRID_COLS = 8;

    /** 标签列宽（字符）。 */
    private static final int LABEL_COL_WIDTH = 18 * 256;

    /** 金额列宽（字符）。 */
    private static final int AMOUNT_COL_WIDTH = 14 * 256;

    /** 金额展示小数位。 */
    private static final int AMOUNT_SCALE = 2;

    private ChargeDailySettlementFormExcelExporter() {
    }

    /**
     * 标签+金额对（财务分类 / 收入汇总网格项）。
     *
     * @param label  展示标签（可带冒号）
     * @param amount 金额；null 表示空格
     */
    public record LabelAmount(String label, BigDecimal amount) {
    }

    /**
     * 费用性质 / 险种明细行。
     *
     * @param name        名称（险种子行可前置缩进）
     * @param personCount 人数
     * @param cashAmount  医保现金
     * @param fundAmount  医保统筹
     * @param accountAmount 个人账户
     * @param totalAmount 总额
     * @param natureHeader true=费用性质合计行（加粗）
     */
    public record NatureRow(
        String name,
        Integer personCount,
        BigDecimal cashAmount,
        BigDecimal fundAmount,
        BigDecimal accountAmount,
        BigDecimal totalAmount,
        boolean natureHeader) {
    }

    /**
     * 日结单导出模型。
     *
     * @param sheetName               工作表名
     * @param documentTitle           单据标题
     * @param cashierName             款员展示
     * @param settlementPeriodText    日结时间窗
     * @param finTypeItems            财务分类项（按出现顺序切四列）
     * @param channelItems            收入汇总项
     * @param natureRows              费用性质明细
     * @param workInjuryCategoryItems 工伤分类项；可空
     * @param workInjuryNatureRows    工伤明细行；可空
     */
    public record FormModel(
        String sheetName,
        String documentTitle,
        String cashierName,
        String settlementPeriodText,
        List<LabelAmount> finTypeItems,
        List<LabelAmount> channelItems,
        List<NatureRow> natureRows,
        List<LabelAmount> workInjuryCategoryItems,
        List<NatureRow> workInjuryNatureRows) {
    }

    /**
     * 写出日结单表单式 xlsx。
     *
     * @param model 导出模型；不可空
     * @return xlsx 字节
     */
    public static byte[] exportToXlsxBytes(FormModel model) {
        if (model == null) {
            throw new IllegalArgumentException("model 不能为空");
        }
        String sheetName = model.sheetName();
        if (sheetName == null || sheetName.isBlank()) {
            sheetName = "收费日结单";
        }
        if (sheetName.length() > 31) {
            sheetName = sheetName.substring(0, 31);
        }
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName);
            for (int i = 0; i < 4; i++) {
                sheet.setColumnWidth(i * 2, LABEL_COL_WIDTH);
                sheet.setColumnWidth(i * 2 + 1, AMOUNT_COL_WIDTH);
            }
            Styles styles = Styles.create(workbook);
            int rowIndex = 0;

            // 标题通栏
            Row titleRow = sheet.createRow(rowIndex);
            titleRow.setHeightInPoints(28);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(nullToEmpty(model.documentTitle()));
            titleCell.setCellStyle(styles.title);
            mergeRow(sheet, rowIndex, 0, GRID_COLS - 1);
            rowIndex++;

            // 款员 + 时间
            Row metaRow = sheet.createRow(rowIndex);
            metaRow.setHeightInPoints(18);
            Cell cashierCell = metaRow.createCell(0);
            cashierCell.setCellValue("款员：" + nullToDash(model.cashierName()));
            cashierCell.setCellStyle(styles.meta);
            mergeRow(sheet, rowIndex, 0, 3);
            Cell periodCell = metaRow.createCell(4);
            periodCell.setCellValue("时间：" + nullToDash(model.settlementPeriodText()));
            periodCell.setCellStyle(styles.meta);
            mergeRow(sheet, rowIndex, 4, 7);
            rowIndex++;

            rowIndex = writeSection(sheet, styles, rowIndex, "财务分类", model.finTypeItems());
            rowIndex = writeSection(sheet, styles, rowIndex, "收入汇总", model.channelItems());
            rowIndex = writeNatureTable(sheet, styles, rowIndex, "费用性质明细", model.natureRows());

            List<LabelAmount> wiCats = model.workInjuryCategoryItems();
            List<NatureRow> wiNatures = model.workInjuryNatureRows();
            boolean hasWorkInjury =
                (wiCats != null && !wiCats.isEmpty()) || (wiNatures != null && !wiNatures.isEmpty());
            if (hasWorkInjury) {
                rowIndex = writeSection(sheet, styles, rowIndex, "工伤统计（不计入总合计）", wiCats);
                rowIndex = writeNatureTable(sheet, styles, rowIndex, null, wiNatures);
            }

            workbook.write(output);
            return output.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Charge daily settlement Excel export failed", ex);
        }
    }

    /**
     * 写分区标题 + 四列网格。
     *
     * @return 下一可用行号
     */
    private static int writeSection(
        Sheet sheet,
        Styles styles,
        int rowIndex,
        String sectionTitle,
        List<LabelAmount> items) {
        if (items == null || items.isEmpty()) {
            return rowIndex;
        }
        rowIndex++;
        Row sectionRow = sheet.createRow(rowIndex);
        sectionRow.setHeightInPoints(20);
        Cell sectionCell = sectionRow.createCell(0);
        sectionCell.setCellValue(sectionTitle);
        sectionCell.setCellStyle(styles.section);
        mergeRow(sheet, rowIndex, 0, GRID_COLS - 1);
        rowIndex++;

        List<List<LabelAmount>> chunks = chunk(items, 4);
        for (List<LabelAmount> chunk : chunks) {
            Row gridRow = sheet.createRow(rowIndex);
            gridRow.setHeightInPoints(18);
            for (int i = 0; i < 4; i++) {
                LabelAmount pair;
                if (i < chunk.size()) {
                    pair = chunk.get(i);
                } else {
                    pair = new LabelAmount("", null);
                }
                int labelCol = i * 2;
                int amountCol = labelCol + 1;
                Cell labelCell = gridRow.createCell(labelCol);
                labelCell.setCellValue(nullToEmpty(pair.label()));
                labelCell.setCellStyle(styles.label);
                Cell amountCell = gridRow.createCell(amountCol);
                amountCell.setCellStyle(styles.amountNumeric);
                if (pair.amount() != null) {
                    amountCell.setCellValue(
                        pair.amount().setScale(AMOUNT_SCALE, java.math.RoundingMode.HALF_UP).doubleValue());
                }
            }
            rowIndex++;
        }
        return rowIndex;
    }

    /**
     * 写费用性质明细表。
     *
     * @param sectionTitle 分区标题；null 表示不写标题（工伤块续写）
     * @return 下一可用行号
     */
    private static int writeNatureTable(
        Sheet sheet,
        Styles styles,
        int rowIndex,
        String sectionTitle,
        List<NatureRow> natureRows) {
        if (natureRows == null || natureRows.isEmpty()) {
            return rowIndex;
        }
        if (sectionTitle != null && !sectionTitle.isBlank()) {
            rowIndex++;
            Row sectionRow = sheet.createRow(rowIndex);
            sectionRow.setHeightInPoints(20);
            Cell sectionCell = sectionRow.createCell(0);
            sectionCell.setCellValue(sectionTitle);
            sectionCell.setCellStyle(styles.section);
            mergeRow(sheet, rowIndex, 0, GRID_COLS - 1);
            rowIndex++;
        }

        Row headerRow = sheet.createRow(rowIndex);
        headerRow.setHeightInPoints(20);
        String[] headers = {
            "费用性质/险种", "人数", "医保现金(元)", "医保统筹(元)", "个人账户(元)", "总额(元)"
        };
        for (int i = 0; i < headers.length; i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(styles.tableHeader);
        }
        rowIndex++;

        for (NatureRow natureRow : natureRows) {
            if (natureRow == null) {
                continue;
            }
            Row dataRow = sheet.createRow(rowIndex);
            dataRow.setHeightInPoints(18);
            Cell nameCell = dataRow.createCell(0);
            nameCell.setCellValue(nullToEmpty(natureRow.name()));
            if (natureRow.natureHeader()) {
                nameCell.setCellStyle(styles.natureName);
            } else {
                nameCell.setCellStyle(styles.tableCell);
            }

            Cell countCell = dataRow.createCell(1);
            countCell.setCellStyle(styles.tableCellCenter);
            if (natureRow.personCount() != null) {
                countCell.setCellValue(natureRow.personCount().doubleValue());
            }

            writeMoneyCell(dataRow.createCell(2), natureRow.cashAmount(), styles);
            writeMoneyCell(dataRow.createCell(3), natureRow.fundAmount(), styles);
            writeMoneyCell(dataRow.createCell(4), natureRow.accountAmount(), styles);
            writeMoneyCell(dataRow.createCell(5), natureRow.totalAmount(), styles);
            rowIndex++;
        }
        return rowIndex;
    }

    /** 明细表金额格：空则空白，有值写数字+边框。 */
    private static void writeMoneyCell(Cell cell, BigDecimal amount, Styles styles) {
        cell.setCellStyle(styles.tableCellRight);
        if (amount == null) {
            cell.setBlank();
            return;
        }
        cell.setCellValue(amount.setScale(AMOUNT_SCALE, java.math.RoundingMode.HALF_UP).doubleValue());
    }

    /** 合并行内列区间。 */
    private static void mergeRow(Sheet sheet, int rowIndex, int fromCol, int toCol) {
        if (toCol > fromCol) {
            sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, fromCol, toCol));
        }
    }

    /** 按容量切块。 */
    private static <T> List<List<T>> chunk(List<T> items, int size) {
        List<List<T>> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); i += size) {
            int end = Math.min(i + size, items.size());
            rows.add(items.subList(i, end));
        }
        return rows;
    }

    private static String nullToEmpty(String value) {
        if (value == null) {
            return "";
        }
        return value;
    }

    private static String nullToDash(String value) {
        if (value == null || value.isBlank()) {
            return "—";
        }
        return value.trim();
    }

    /** 工作簿样式集。 */
    private static final class Styles {
        private final CellStyle title;
        private final CellStyle meta;
        private final CellStyle section;
        private final CellStyle label;
        private final CellStyle amountNumeric;
        private final CellStyle tableHeader;
        private final CellStyle tableCell;
        private final CellStyle tableCellCenter;
        private final CellStyle tableCellRight;
        private final CellStyle natureName;

        private Styles(
            CellStyle title,
            CellStyle meta,
            CellStyle section,
            CellStyle label,
            CellStyle amountNumeric,
            CellStyle tableHeader,
            CellStyle tableCell,
            CellStyle tableCellCenter,
            CellStyle tableCellRight,
            CellStyle natureName) {
            this.title = title;
            this.meta = meta;
            this.section = section;
            this.label = label;
            this.amountNumeric = amountNumeric;
            this.tableHeader = tableHeader;
            this.tableCell = tableCell;
            this.tableCellCenter = tableCellCenter;
            this.tableCellRight = tableCellRight;
            this.natureName = natureName;
        }

        private static Styles create(XSSFWorkbook workbook) {
            Font titleFont = workbook.createFont();
            titleFont.setFontName("微软雅黑");
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);

            Font boldFont = workbook.createFont();
            boldFont.setFontName("微软雅黑");
            boldFont.setBold(true);
            boldFont.setFontHeightInPoints((short) 11);

            Font normalFont = workbook.createFont();
            normalFont.setFontName("微软雅黑");
            normalFont.setFontHeightInPoints((short) 11);

            CellStyle title = workbook.createCellStyle();
            title.setAlignment(HorizontalAlignment.CENTER);
            title.setVerticalAlignment(VerticalAlignment.CENTER);
            title.setFont(titleFont);

            CellStyle meta = workbook.createCellStyle();
            meta.setAlignment(HorizontalAlignment.LEFT);
            meta.setVerticalAlignment(VerticalAlignment.CENTER);
            meta.setFont(normalFont);
            meta.setWrapText(true);

            // 分区标题：白底加粗，无色块
            CellStyle section = workbook.createCellStyle();
            section.setAlignment(HorizontalAlignment.LEFT);
            section.setVerticalAlignment(VerticalAlignment.CENTER);
            section.setFont(boldFont);

            // 网格标签：白底普通字 + 细边框
            CellStyle label = workbook.createCellStyle();
            label.setAlignment(HorizontalAlignment.LEFT);
            label.setVerticalAlignment(VerticalAlignment.CENTER);
            label.setFont(normalFont);
            applyBorder(label);

            CellStyle amountNumeric = workbook.createCellStyle();
            amountNumeric.setAlignment(HorizontalAlignment.RIGHT);
            amountNumeric.setVerticalAlignment(VerticalAlignment.CENTER);
            amountNumeric.setFont(boldFont);
            applyBorder(amountNumeric);
            amountNumeric.setDataFormat(workbook.createDataFormat().getFormat("0.00"));

            // 明细表头：白底加粗居中，无蓝色底
            CellStyle tableHeader = workbook.createCellStyle();
            tableHeader.setAlignment(HorizontalAlignment.CENTER);
            tableHeader.setVerticalAlignment(VerticalAlignment.CENTER);
            tableHeader.setFont(boldFont);
            applyBorder(tableHeader);

            CellStyle tableCell = workbook.createCellStyle();
            tableCell.setAlignment(HorizontalAlignment.LEFT);
            tableCell.setVerticalAlignment(VerticalAlignment.CENTER);
            tableCell.setFont(normalFont);
            applyBorder(tableCell);

            CellStyle tableCellCenter = workbook.createCellStyle();
            tableCellCenter.cloneStyleFrom(tableCell);
            tableCellCenter.setAlignment(HorizontalAlignment.CENTER);

            CellStyle tableCellRight = workbook.createCellStyle();
            tableCellRight.cloneStyleFrom(tableCell);
            tableCellRight.setAlignment(HorizontalAlignment.RIGHT);
            tableCellRight.setDataFormat(workbook.createDataFormat().getFormat("0.00"));

            CellStyle natureName = workbook.createCellStyle();
            natureName.cloneStyleFrom(tableCell);
            natureName.setFont(boldFont);

            return new Styles(
                title,
                meta,
                section,
                label,
                amountNumeric,
                tableHeader,
                tableCell,
                tableCellCenter,
                tableCellRight,
                natureName);
        }

        private static void applyBorder(CellStyle style) {
            style.setBorderTop(BorderStyle.THIN);
            style.setBorderBottom(BorderStyle.THIN);
            style.setBorderLeft(BorderStyle.THIN);
            style.setBorderRight(BorderStyle.THIN);
            style.setTopBorderColor(IndexedColors.GREY_50_PERCENT.getIndex());
            style.setBottomBorderColor(IndexedColors.GREY_50_PERCENT.getIndex());
            style.setLeftBorderColor(IndexedColors.GREY_50_PERCENT.getIndex());
            style.setRightBorderColor(IndexedColors.GREY_50_PERCENT.getIndex());
        }
    }
}
