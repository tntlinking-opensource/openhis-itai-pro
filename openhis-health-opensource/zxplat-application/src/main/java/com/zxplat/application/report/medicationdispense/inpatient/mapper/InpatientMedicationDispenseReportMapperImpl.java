/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.medicationdispense.inpatient.mapper;

import com.zxplat.application.report.medicationdispense.inpatient.dto.InpatientMedicationDispenseDetailRowDto;
import com.zxplat.application.report.medicationdispense.inpatient.dto.InpatientMedicationDispenseExportRowDto;
import com.zxplat.application.report.medicationdispense.inpatient.dto.InpatientMedicationDispenseSummaryRowDto;
import com.zxplat.application.report.medicationdispense.inpatient.response.ExportInpatientMedicationDispenseReportResponse;
import com.zxplat.application.report.medicationdispense.inpatient.response.LoadInpatientMedicationDispenseReportPageInitResponse;
import com.zxplat.application.report.medicationdispense.inpatient.response.PageInpatientMedicationDispenseReportDetailResponse;
import com.zxplat.application.report.medicationdispense.inpatient.response.SummarizeInpatientMedicationDispenseReportResponse;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.share.constants.MedicationDispenseReportConstants;
import com.zxplat.domain.share.constants.InpatientMedicationDispenseReportConstants;
import com.zxplat.domain.share.constants.PharmacyDispenseRecordConstants;
import com.zxplat.domain.share.constants.PharmacyDispenseRecordExportConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link InpatientMedicationDispenseReportMapper} 实现。
 */
@Component
public class InpatientMedicationDispenseReportMapperImpl implements InpatientMedicationDispenseReportMapper {

    /**
     * 装配页初始化响应。
     *
     * @param pharmacies               启用药房
     * @param categoryOptions          药品类型
     * @param practitionerOptions      发药人
     * @param recordTypeOptions        记录类型
     * @param summaryDimensionOptions  汇总维度
     * @param sourceOptions            来源
     * @param feeNatureOptions         费用性质（bus_no）
     * @param defaultFrom              默认日起
     * @param defaultTo                默认日止
     * @return 初始化响应
     */
    @Override
    public LoadInpatientMedicationDispenseReportPageInitResponse toLoadPageInitResponse(
        List<Location> pharmacies,
        List<OptionDto> categoryOptions,
        List<OptionDto> practitionerOptions,
        List<OptionDto> recordTypeOptions,
        List<OptionDto> summaryDimensionOptions,
        List<OptionDto> sourceOptions,
        List<OptionDto> feeNatureOptions,
        String defaultFrom,
        String defaultTo) {
        LoadInpatientMedicationDispenseReportPageInitResponse response =
            new LoadInpatientMedicationDispenseReportPageInitResponse();
        response.setDefaultDateFrom(defaultFrom);
        response.setDefaultDateTo(defaultTo);
        response.setPharmacyOptions(this.toPharmacyOptions(pharmacies));
        response.setCategoryOptions(categoryOptions);
        response.setPractitionerOptions(practitionerOptions);
        response.setRecordTypeOptions(recordTypeOptions);
        response.setSummaryDimensionOptions(summaryDimensionOptions);
        response.setSourceOptions(sourceOptions);
        response.setFeeNatureOptions(feeNatureOptions);
        return response;
    }

    /**
     * 构建记录类型下拉。
     *
     * @return 选项
     */
    @Override
    public List<OptionDto> buildRecordTypeOptions() {
        List<OptionDto> options = new ArrayList<>();
        options.add(this.option(
            PharmacyDispenseRecordConstants.RECORD_TYPE_ALL,
            PharmacyDispenseRecordConstants.RECORD_TYPE_ALL_LABEL));
        options.add(this.option(
            PharmacyDispenseRecordConstants.RECORD_TYPE_DISPENSE,
            PharmacyDispenseRecordConstants.RECORD_TYPE_DISPENSE_LABEL));
        options.add(this.option(
            PharmacyDispenseRecordConstants.RECORD_TYPE_REFUND,
            PharmacyDispenseRecordConstants.RECORD_TYPE_REFUND_LABEL));
        return options;
    }

    /**
     * 构建汇总维度下拉。
     *
     * @return 选项
     */
    @Override
    public List<OptionDto> buildSummaryDimensionOptions() {
        List<OptionDto> options = new ArrayList<>();
        options.add(this.option(
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_PHARMACY,
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_PHARMACY_LABEL));
        options.add(this.option(
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_ITEM,
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_ITEM_LABEL));
        options.add(this.option(
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_CATEGORY,
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_CATEGORY_LABEL));
        options.add(this.option(
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_DEPARTMENT,
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_DEPARTMENT_LABEL));
        options.add(this.option(
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_PATIENT,
            MedicationDispenseReportConstants.SUMMARY_DIMENSION_PATIENT_LABEL));
        return options;
    }

    /**
     * 构建来源下拉（患者 / 领用二选一；禁止 ALL 并集）。
     *
     * @return 选项
     */
    @Override
    public List<OptionDto> buildSourceOptions() {
        List<OptionDto> options = new ArrayList<>();
        // 默认项在前：患者发药（DD：禁止来源=全部混查）
        options.add(this.option(
            MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE,
            MedicationDispenseReportConstants.SOURCE_PATIENT_DISPENSE_LABEL));
        options.add(this.option(
            MedicationDispenseReportConstants.SOURCE_DEPT_ISSUE,
            MedicationDispenseReportConstants.SOURCE_DEPT_ISSUE_LABEL));
        return options;
    }

    /**
     * 药房列表 → OptionDto。
     *
     * @param pharmacies 药房
     * @return 下拉
     */
    @Override
    public List<OptionDto> toPharmacyOptions(List<Location> pharmacies) {
        List<OptionDto> options = new ArrayList<>();
        if (pharmacies == null) {
            return options;
        }
        for (Location pharmacy : pharmacies) {
            if (pharmacy == null || pharmacy.getId() == null) {
                continue;
            }
            options.add(this.option(String.valueOf(pharmacy.getId()), pharmacy.getName()));
        }
        return options;
    }

    /**
     * 装配汇总响应。
     *
     * @param rows                 汇总行
     * @param totalQuantity        净数量合计
     * @param purchaseTotalAmount  进价净额合计
     * @param saleTotalAmount      售价净额合计
     * @return 汇总响应
     */
    @Override
    public SummarizeInpatientMedicationDispenseReportResponse toSummarizeResponse(
        List<InpatientMedicationDispenseSummaryRowDto> rows,
        BigDecimal totalQuantity,
        BigDecimal purchaseTotalAmount,
        BigDecimal saleTotalAmount) {
        SummarizeInpatientMedicationDispenseReportResponse response =
            new SummarizeInpatientMedicationDispenseReportResponse();
        response.setRows(rows);
        response.setTotalQuantity(totalQuantity);
        response.setPurchaseTotalAmount(purchaseTotalAmount);
        response.setSaleTotalAmount(saleTotalAmount);
        return response;
    }

    /**
     * 装配明细分页响应。
     *
     * @param rows      当前页行
     * @param totalCount 总条数
     * @param pageNo    页码
     * @param pageSize  页大小
     * @return 分页响应
     */
    @Override
    public PageInpatientMedicationDispenseReportDetailResponse toPageDetailResponse(
        List<InpatientMedicationDispenseDetailRowDto> rows,
        long totalCount,
        int pageNo,
        int pageSize) {
        return PagedResultBuilder.build(
            new PageInpatientMedicationDispenseReportDetailResponse(),
            rows,
            totalCount,
            pageNo,
            pageSize);
    }

    /**
     * 明细行 → 导出行（并集 DTO；列裁剪交给 AnnotatedExcelExporter + exportColumns）。
     *
     * @param row 明细；null 返回 null
     * @return 导出行
     */
    @Override
    public InpatientMedicationDispenseExportRowDto toExportRowFromDetail(
        InpatientMedicationDispenseDetailRowDto row) {
        if (row == null) {
            return null;
        }
        InpatientMedicationDispenseExportRowDto exportRow = new InpatientMedicationDispenseExportRowDto();
        exportRow.setSourceText(row.getSourceText());
        exportRow.setRecordTypeText(row.getRecordTypeText());
        exportRow.setBusinessTime(row.getBusinessTime());
        exportRow.setPharmacyLocationName(row.getPharmacyLocationName());
        exportRow.setPatientName(row.getPatientName());
        exportRow.setEncounterNo(row.getInpatientNo());
        exportRow.setFeeNatureDisplay(row.getFeeNatureDisplay());
        exportRow.setMedTypeDisplay(row.getMedTypeDisplay());
        exportRow.setWardName(row.getWardName());
        exportRow.setBedNo(row.getBedNo());
        exportRow.setMedicationCode(row.getMedicationCode());
        exportRow.setMedicationName(row.getMedicationName());
        exportRow.setMedicationSpec(row.getMedicationSpec());
        exportRow.setQuantity(row.getQuantity());
        exportRow.setUnitText(row.getUnitText());
        exportRow.setPurchaseUnitPrice(row.getPurchaseUnitPrice());
        exportRow.setPurchaseAmount(row.getPurchaseAmount());
        exportRow.setSaleUnitPrice(row.getSaleUnitPrice());
        exportRow.setSaleAmount(row.getSaleAmount());
        exportRow.setLotNumber(row.getLotNumber());
        exportRow.setTraceNo(row.getTraceNo());
        exportRow.setDepartmentName(row.getDepartmentName());
        exportRow.setDispenserName(row.getDispenserName());
        exportRow.setBusNo(row.getBusNo());
        exportRow.setPrescriptionNo(row.getPrescriptionNo());
        return exportRow;
    }

    /**
     * 汇总行 → 导出行（并集 DTO；列裁剪交给 AnnotatedExcelExporter + exportColumns）。
     *
     * @param row 汇总；null 返回 null
     * @return 导出行
     */
    @Override
    public InpatientMedicationDispenseExportRowDto toExportRowFromSummary(
        InpatientMedicationDispenseSummaryRowDto row) {
        if (row == null) {
            return null;
        }
        InpatientMedicationDispenseExportRowDto exportRow = new InpatientMedicationDispenseExportRowDto();
        exportRow.setDimensionName(row.getDimensionName());
        exportRow.setMedicationCode(row.getMedicationCode());
        exportRow.setNetQuantity(row.getNetQuantity());
        // 数量 ↔ 包装单位；最小数量 ↔ 最小单位
        exportRow.setPackageUnitName(row.getPackageUnitName());
        exportRow.setMinUnitQuantity(row.getMinUnitQuantity());
        exportRow.setMinUnitName(row.getMinUnitName());
        exportRow.setPurchaseUnitPrice(row.getPurchaseUnitPrice());
        exportRow.setSaleUnitPrice(row.getSaleUnitPrice());
        exportRow.setPurchaseNetAmount(row.getPurchaseNetAmount());
        exportRow.setSaleNetAmount(row.getSaleNetAmount());
        return exportRow;
    }

    /**
     * 装配导出响应。
     *
     * @param body      xlsx
     * @param rowCount  行数
     * @param truncated 是否截断
     * @return 导出响应
     */
    @Override
    public ExportInpatientMedicationDispenseReportResponse toExportResponse(
        byte[] body,
        int rowCount,
        boolean truncated) {
        ExportInpatientMedicationDispenseReportResponse response =
            new ExportInpatientMedicationDispenseReportResponse();
        response.setFileName(InpatientMedicationDispenseReportConstants.EXPORT_DEFAULT_FILENAME);
        response.setContentType(PharmacyDispenseRecordExportConstants.XLSX_CONTENT_TYPE);
        response.setBody(body);
        response.setExportedRowCount(Integer.valueOf(rowCount));
        response.setTruncated(Boolean.valueOf(truncated));
        return response;
    }

    /**
     * 构造下拉选项。
     *
     * @param value 值
     * @param label 文案
     * @return OptionDto
     */
    private OptionDto option(String value, String label) {
        OptionDto option = new OptionDto();
        option.setValue(value);
        option.setLabel(label);
        return option;
    }
}
