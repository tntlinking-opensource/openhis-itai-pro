/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.priceadjustment.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 物流调价在途预检结果 DTO（IF-PRC-08）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "在途预检结果")
public class InTransitCheckDto {

    /** 是否阻断提交。 */
    @Schema(description = "是否阻断提交")
    private Boolean blocked;

    /** 原因码。 */
    @Schema(description = "原因码")
    private String reasonCode;

    /** 阻断说明。 */
    @Schema(description = "阻断说明")
    private String reasonMessage;

    /** 阻断项目表名。 */
    @Schema(description = "阻断项目表名")
    private String itemTable;

    /** 阻断项目主键。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "阻断项目主键")
    private Long itemId;

    /**
     * 未签发草稿提示（药/耗 48h 内须医生自删；诊疗为待签发 tip，可确认废弃）；无则空。
     */
    @Schema(description = "未签发草稿提示列表")
    private List<FreshUnsignedDraftTipDto> freshUnsignedDraftTips;

    /**
     * 为 true 时前端可弹确认：废弃本单 tip 对应草稿后继续提交（诊疗待签发）。
     */
    @Schema(description = "是否允许确认废弃未签发草稿后继续提交")
    private Boolean confirmAbandonAllowed;
}
