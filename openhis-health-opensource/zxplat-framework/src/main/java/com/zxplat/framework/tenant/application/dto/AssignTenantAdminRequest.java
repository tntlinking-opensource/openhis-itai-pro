/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.tenant.application.dto;

import lombok.Data;

/**
 * 指定租户管理员请求：每租户一人；会自动确保用户-租户成员关系。
 */
@Data
public class AssignTenantAdminRequest {

    /** 租户主键。 */
    private Long tenantId;

    /** 平台用户主键；null 表示清空管理员。 */
    private Long adminUserId;
}
