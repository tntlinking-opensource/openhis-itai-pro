/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.servicecatalog.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 产品内置诊疗角色当前绑定快照（换编码弹窗）。
 */
@Data
@Schema(description = "内置诊疗角色绑定")
public class BuiltInActivityBindingDto {

    /** 角色码：SKIN_TEST / DECOCTION / BLOOD_COLLECTION。 */
    @Schema(description = "角色码")
    private String roleCode;

    /** 角色展示名（业务意义）。 */
    @Schema(description = "角色名称")
    private String roleLabel;

    /** 业务用途说明。 */
    @Schema(description = "业务说明")
    private String rolePurpose;

    /** 写死保留业务编码。 */
    @Schema(description = "保留业务编码")
    private String reservedBusNo;

    /** 当前绑定目录项主键；未绑定时为空。 */
    @Schema(description = "当前绑定项目主键", type = "Long")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long activityDefinitionId;

    /** 当前绑定项目名称。 */
    @Schema(description = "当前绑定项目名称")
    private String activityName;

    /** 当前绑定项目业务编码（应等于 reservedBusNo；缺绑定时为空）。 */
    @Schema(description = "当前绑定项目业务编码")
    private String activityBusNo;

    /** 当前发布状态码。 */
    @Schema(description = "当前发布状态")
    private String statusEnum;
}
