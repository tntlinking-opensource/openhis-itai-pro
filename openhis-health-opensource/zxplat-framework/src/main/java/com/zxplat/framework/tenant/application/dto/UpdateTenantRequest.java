/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.tenant.application.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 更新租户请求
 *
 * @author OpenHIS Contributors
 */
@Data
public class UpdateTenantRequest {

    @Size(max = 128, message = "租户名称长度不能超过128个字符")
    private String name;

    @Size(max = 512, message = "描述长度不能超过512个字符")
    private String description;

    private Boolean isActive;

    /** 非空时更新租户管理员；传 0 或负值表示清空（由服务解析）。 */
    private Long adminUserId;

    private String extraProperties;
}
