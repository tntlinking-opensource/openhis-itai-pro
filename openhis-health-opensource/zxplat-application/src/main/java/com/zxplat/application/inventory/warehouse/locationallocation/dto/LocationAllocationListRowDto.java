/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.locationallocation.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 药库货位分配单列表聚合行（IF-WHS-LA-02：每 bus_no 一行）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "药库货位分配单列表聚合行")
public class LocationAllocationListRowDto {

    /** 业务单号 busNo。 */
    @Schema(description = "业务单号 busNo")
    private String busNo;

    /** 单据状态 SupplyStatus#getCode。 */
    @Schema(description = "单据状态 SupplyStatus#getCode")
    private String statusEnum;

    /** 状态中文展示 statusEnumText。 */
    @Schema(description = "状态中文展示 statusEnumText")
    private String statusEnumText;

    /** 驳回原因 rejectReason。 */
    @Schema(description = "驳回原因")
    private String rejectReason;

    /** 分配药库 purposeLocationId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "分配药库 purposeLocationId")
    private Long purposeLocationId;

    /** 分配药库名称 purposeLocationName。 */
    @Schema(description = "分配药库名称 purposeLocationName")
    private String purposeLocationName;

    /** 明细行数 itemCount。 */
    @Schema(description = "明细行数 itemCount")
    private Integer itemCount;

    /** 分配数量合计 allocateQuantitySum。 */
    @Schema(description = "分配数量合计 allocateQuantitySum")
    private BigDecimal allocateQuantitySum;

    /** 申请人 applicantId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "申请人 applicantId")
    private Long applicantId;

    /** 申请人姓名 applicantName。 */
    @Schema(description = "申请人姓名 applicantName")
    private String applicantName;

    /** 申请时间 applyTime。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "申请时间 applyTime")
    private LocalDateTime applyTime;

    /** 审批人 approverId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "审批人 approverId")
    private Long approverId;

    /** 审批人姓名 approverName。 */
    @Schema(description = "审批人姓名 approverName")
    private String approverName;

    /** 审批时间 approvalTime。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "审批时间 approvalTime")
    private LocalDateTime approvalTime;

    /** 制单时间 occurrenceTime。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "制单时间 occurrenceTime")
    private LocalDateTime occurrenceTime;
}