/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.chargediscountconfig.response;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 整包保存响应：新建行主键列表。
 */
@Getter
@Setter
public class SaveChargeDiscountPackageResponse {

    /**
     * 新建配置行主键列表（JSON 元素为字符串）。
     */
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> ids;

    /**
     * 套餐名称。
     */
    private String packageName;

    /**
     * 新建包业务编号（编辑重建也为新号）。
     */
    private String busNo;
}
