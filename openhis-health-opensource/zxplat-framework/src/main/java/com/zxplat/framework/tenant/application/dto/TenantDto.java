/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.framework.tenant.application.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户DTO
 *
 * @author OpenHIS Contributors
 */
@Data
public class TenantDto {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;
    private String name;
    private String code;
    private String description;
    private Boolean isActive;
    /**
     * 兼容旧客户端字段；框架不再维护「租户管理员」，恒为 null。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long adminUserId;
    /** 兼容旧客户端字段；恒为 null。 */
    private String adminDisplayName;
    private String extraProperties;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Long createdBy;
    private Long updatedBy;
}
