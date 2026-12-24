/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.deptissue.response;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.inventory.department.deptissue.dto.DeptIssueDetailLineDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 科室领用单详情响应（IF-DEP-IS-03）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "科室领用单详情 IF-DEP-IS-03")
public class GetDeptIssueDetailResponse {

    /** 业务单号 busNo。 */
    @Schema(description = "业务单号 busNo")
    private String busNo;

    /** 状态 statusEnum。 */
    @Schema(description = "状态 statusEnum")
    private String statusEnum;

    /** 科室药房 purposeLocationId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "科室药房 purposeLocationId")
    private Long purposeLocationId;

    /**
     * 科室药房货位主键；未启用货位时为空。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "目的货位主键 purposeLocationStoreId")
    private Long purposeLocationStoreId;

    /** 科室药房名称 purposeLocationName。 */
    @Schema(description = "科室药房名称 purposeLocationName")
    private String purposeLocationName;

    /**
     * 领用科室行政 Organization 主键（库列 {@code consuming_organization_id}；与科室药房解耦）。
     */
    @Schema(description = "领用科室 consumingOrganizationId")
    private String consumingOrganizationId;

    /** 领用科室展示名（由 organization 主数据解析）。 */
    @Schema(description = "领用科室名称 consumingOrganizationName")
    private String consumingOrganizationName;

    /** 经办人 practitionerId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "经办人 practitionerId")
    private Long practitionerId;

    /** 领用原因 reason。 */
    @Schema(description = "领用原因 reason")
    private String reason;

    /** 备注 remake。 */
    @Schema(description = "备注 remake")
    private String remake;

    /** 申请人 applicantId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "申请人 applicantId")
    private Long applicantId;

    /** 申请时间 applyTime。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "申请时间 applyTime")
    private LocalDateTime applyTime;

    /** 审批人 approverId。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "审批人 approverId")
    private Long approverId;

    /** 审批时间 approvalTime。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    @Schema(description = "审批时间 approvalTime")
    private LocalDateTime approvalTime;

    /** 明细行 lines。 */
    @Schema(description = "明细行 lines")
    private List<DeptIssueDetailLineDto> lines;
}
