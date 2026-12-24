/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.servicecatalog.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 诊疗目录换编码请求：将内置角色（皮试/代煎/采血费）绑定到指定目录项。
 */
@Data
@Schema(description = "内置诊疗换编码请求", requiredProperties = {"roleCode", "targetActivityDefinitionId"})
public class RebindBuiltInActivityBusNoRequest {

    /**
     * 内置角色码：SKIN_TEST / DECOCTION / BLOOD_COLLECTION。
     */
    @Schema(description = "内置角色码：SKIN_TEST/DECOCTION/BLOOD_COLLECTION", example = "SKIN_TEST")
    private String roleCode;

    /**
     * 目标诊疗项目主键（将持有该角色保留 bus_no）。
     */
    @Schema(description = "目标诊疗项目主键", example = "323002894106234880", type = "Long")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long targetActivityDefinitionId;
}
