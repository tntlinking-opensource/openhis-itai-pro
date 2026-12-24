/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.consumableusage.outpatient.request;

import java.util.List;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 门诊耗材使用报表汇总查询请求（IF-RPT-OCU-02）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "门诊耗材使用报表汇总查询请求")
public class SummarizeOutpatientConsumableUsageReportRequest {

    /** 业务日起（yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss；仅日期时起 00:00:00、止 23:59:59）；必填。 */
    @Schema(description = "业务日起（yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss；仅日期时起 00:00:00、止 23:59:59）", requiredMode = Schema.RequiredMode.REQUIRED)
    private String dateFrom;

    /** 业务日止（yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss；仅日期时起 00:00:00、止 23:59:59）；必填。 */
    @Schema(description = "业务日止（yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss；仅日期时起 00:00:00、止 23:59:59）", requiredMode = Schema.RequiredMode.REQUIRED)
    private String dateTo;

    /**
     * 汇总维度：LOCATION / ITEM / CATEGORY / DEPARTMENT / PATIENT；默认 LOCATION。
     */
    @Schema(description = "汇总维度 LOCATION/ITEM/CATEGORY/DEPARTMENT/PATIENT")
    private String summaryDimension;

    /**
     * 来源筛：PATIENT_DISPENSE / DEPT_ISSUE；空默认患者；ALL 拒绝。
     */
    @Schema(description = "来源筛 PATIENT_DISPENSE/DEPT_ISSUE")
    private String sourceCode;

    /** 可选库位筛选（患者侧 locationId / 科室侧 purposeLocationId）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "库位主键")
    private Long locationId;

    /** 货位主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "货位主键 locationStoreId")
    private Long locationStoreId;

    /** 费用性质合同业务号（{@code fin_contract.bus_no}）；空则不筛选。 */
    @Schema(description = "费用性质合同业务号")
    private String feeNatureContractNo;

    /** 记录类型：ALL / DISPENSE / REFUND；仅患者侧生效。 */
    @Schema(description = "记录类型 ALL/DISPENSE/REFUND")
    private String recordTypeCode;

    /** 耗材类型多选（device_category_code）。 */
    @Schema(description = "耗材类型多选")
    private List<String> deviceCategoryCodes;

    /** 执行人（发耗材人）主键；仅患者侧生效。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "执行人主键")
    private Long performerPractitionerId;

    /** 耗材名称/拼音/编码关键字。 */
    @Schema(description = "耗材关键字")
    private String deviceKeyword;

    /** 患者关键字；仅患者侧生效。 */
    @Schema(description = "患者关键字")
    private String patientKeyword;

    /**
     * 科室组织主键：患者侧=开立/就诊科室；领用侧=领用科室。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "科室组织主键")
    private Long organizationId;
}
