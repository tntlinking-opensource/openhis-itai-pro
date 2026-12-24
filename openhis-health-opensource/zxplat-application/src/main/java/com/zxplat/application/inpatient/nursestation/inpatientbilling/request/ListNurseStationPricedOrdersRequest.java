/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.inpatientbilling.request;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * IF-IP-PRC-05：已划价列表请求（BR-IP-PRC-015）。
 *
 * <p>Request 骨架仍为护士划价族写表；列表按 Charge {@code generate_source} 三方分轨：
 * 护士站默认仅 {@code nurse-pricing}；手术/麻醉工作站分别传 {@code surgery-pricing}/
 * {@code anesthesia-pricing}。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "已划价列表请求")
public class ListNurseStationPricedOrdersRequest {

    /** 多选就诊主键。 */
    @NotEmpty(message = "就诊列表不能为空")
    @Schema(description = "多选就诊主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Long> encounterIds;

    /** 划价时间下限（含，对应 OrderInfo.createdAt）。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    /** 划价时间起。 */
    @Schema(description = "划价时间起")
    private LocalDateTime pricedTimeFrom;

    /** 划价时间上限（含）。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    /** 划价时间止。 */
    @Schema(description = "划价时间止")
    private LocalDateTime pricedTimeTo;

    /** 父医嘱 requestId；仅返回 based_on 指向该父的补费划价行。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 父医嘱 id 过滤（补费子行）。 */
    @Schema(description = "父医嘱 id 过滤（补费子行）")
    private Long parentRequestId;

    /**
     * 已划价 Charge 来源分轨（**BR-IP-PRC-015** / **037**）。
     *
     * <p>允许：{@code nurse-pricing}（默认）、{@code surgery-pricing}、{@code anesthesia-pricing}。
     * 空则按护士站默认 {@code nurse-pricing}，禁止三方串页。</p>
     */
    @Schema(description = "Charge generate_source 分轨：nurse-pricing/surgery-pricing/anesthesia-pricing；空=护士站默认")
    private String pricingChargeSourceEnum;
}
