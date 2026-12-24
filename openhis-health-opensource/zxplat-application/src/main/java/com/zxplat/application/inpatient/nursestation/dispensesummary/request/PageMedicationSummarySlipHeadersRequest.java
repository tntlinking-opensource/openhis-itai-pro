/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.dispensesummary.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 分页查询汇总单头请求（IF-IP-SUM-02）。
 *
 * <p>分页与时段字段继承 {@link AbstractHealthPageRequest}
 *（{@code pageNo}/{@code pageSize}/{@code keyword}/{@code startDate}/{@code endDate}）。</p>
 *
 * <p>{@code startDate}/{@code endDate} 在本 IF 表示<strong>制单日</strong>（SupplyRequest {@code occurrence_time}），
 * 含未发送单；两端皆空时应用层默认当天 00:00:00～23:59:59。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "分页查询汇总单头 IF-IP-SUM-02", requiredProperties = {"pageNo", "pageSize"})
public class PageMedicationSummarySlipHeadersRequest extends AbstractHealthPageRequest {

    /**
     * 发放药房主键；0 或空表示不按药房收窄（仍受管辖病区门控）。
     */
    @Schema(description = "发放药房主键，0 或空表示可见全部药房")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long purposeLocationId;

    /**
     * 可选：按就诊收窄汇总单（麻醉工作站选中患者）。
     */
    @Schema(description = "就诊主键列表；空=不按就诊收窄")
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private java.util.List<Long> encounterIds;

    /**
     * 麻醉申请范围：true=仅含麻醉申请药品的汇总单。
     */
    @Schema(description = "麻醉申请范围：true=仅麻醉申请汇总单")
    private Boolean anesthesiaApplyOnly;

    /**
     * 麻醉工作站手麻科室可见性旁路。
     */
    @Schema(description = "手麻工作站范围：true=按手麻科室可见")
    private Boolean surgeryAnesthWorkstationScope;
}
