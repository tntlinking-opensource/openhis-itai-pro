/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.template.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 新建病历模板命令（DM-EMR-002）。
 */
@Getter
@Setter
public class CreateTemplateCommand {

    private String name;

    private String code;

    private String documentTypeCode;

    private String scopeLevel;

    private Long organizationId;

    private Long ownerPractitionerId;

    /** 父文件夹 id；仅非文件夹且个人/科室可写 */
    private Long parentId;

    /** true=同表文件夹节点（无正文） */
    private Boolean folder;

    private String encounterClassCode;

    private Integer encounterTypeEnum;

    private String content;

    private Boolean enabled;
}
