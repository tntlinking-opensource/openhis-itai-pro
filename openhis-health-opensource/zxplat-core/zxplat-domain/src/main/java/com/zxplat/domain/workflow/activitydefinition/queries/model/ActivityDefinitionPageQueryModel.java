/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.activitydefinition.queries.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 诊疗项目目录分页列表行查询模型。
 */
@Getter
@Setter
public class ActivityDefinitionPageQueryModel {
    /** 主键。 */
    private Long id;
    /** 业务号。 */
    private String busNo;
    /** 名称。 */
    private String name;
    /** 类别编码。 */
    private String categoryCode;
    /** 销售/计价单位编码。 */
    private String packageUnitCode;
    /** 默认就诊单位编码。 */
    private String defEncounterUnitCode;
    /** 类型枚举编码。 */
    private String typeEnum;
    /** 状态枚举编码。 */
    private String statusEnum;
    /** 医保标志。 */
    private Boolean ybFlag;
    /** 医保编码。 */
    private String ybNo;
    /** 医保是否已对码。 */
    private Boolean ybMatchFlag;
    /** 创建人（{@code zxplat_users.id}）。 */
    private Long createdBy;
    /** 创建时间。 */
    private LocalDateTime createdAt;
    /** 更新人（{@code zxplat_users.id}）。 */
    private Long updatedBy;
    /** 更新时间。 */
    private LocalDateTime updatedAt;
    /** 停用人（{@code adm_practitioner.id}）。 */
    private Long stoppedBy;
    /** 停用时间。 */
    private LocalDateTime stoppedAt;
    /**
     * 是否已绑定套餐子项（{@code wkf_activity_definition.children_flag}）。
     * <p>与子表有效行一致（BR-ACTDEF-006）；列表无需再拉子表即可识别组套。</p>
     */
    private Boolean childrenFlag;
    /** 适用性别枚举编码。 */
    private String permittedGenderEnum;
    /** 目录展示顺序。 */
    private Integer sortOrder;
    /** 执行科室机构主键（{@code adm_organization.id}）。 */
    private Long orgId;
    /** 是否收费/计价。 */
    private Boolean pricingFlag;
    /** 拼音检索码。 */
    private String pyStr;
}
