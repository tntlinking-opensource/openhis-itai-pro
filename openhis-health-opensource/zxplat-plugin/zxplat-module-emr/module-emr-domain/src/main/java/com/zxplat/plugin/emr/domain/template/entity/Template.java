/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.template.entity;

import com.zxplat.framework.core.domain.BaseAuditedEntity;
import com.zxplat.framework.core.domain.IMultiTenant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 电子病历模板实体。表 emr_template。
 */
@Getter
@Setter
@Entity
@Table(name = "emr_template")
public class Template extends BaseAuditedEntity implements IMultiTenant {

    /**
     * 模板名称
     */
    @Size(max = 128)
    @Column(name = "name", length = 128)
    private String name;

    /**
     * 模板编码，唯一
     */
    @Size(max = 64)
    @Column(name = "code", length = 64, unique = true)
    private String code;

    /**
     * 关联文书类型编码
     */
    @Size(max = 32)
    @Column(name = "document_type_code", length = 32)
    private String documentTypeCode;

    /**
     * 使用范围：PERSONAL / DEPARTMENT / HOSPITAL
     */
    @Size(max = 16)
    @Column(name = "scope_level", length = 16, nullable = false)
    private String scopeLevel = "HOSPITAL";

    /**
     * 个人模板所有者（医务人员 ID）；scope_level=PERSONAL 时必填。
     */
    @Column(name = "owner_practitioner_id")
    private Long ownerPractitionerId;

    /**
     * 适用科室 ID（organizationId）；scope_level=DEPARTMENT 时必填。
     */
    @Column(name = "organization_id")
    private Long organizationId;

    /**
     * 父节点 id（同表自引用）；仅个人/科室一层文件夹。
     * 模板指向 is_folder=true 的行；文件夹自身 parent_id 为空。
     */
    @Column(name = "parent_id")
    private Long parentId;

    /**
     * 是否为文件夹节点（同表）；true 时无正文，仅作一层分组容器。
     */
    @Column(name = "is_folder", nullable = false)
    private Boolean folder = Boolean.FALSE;

    /**
     * 适用就诊类别（与 health EncounterClass.code 一致）：AMB / IMP / OBSENC 等。
     */
    @Size(max = 16)
    @Column(name = "encounter_class_code", length = 16)
    private String encounterClassCode;

    /**
     * 适用就诊类型（遗留整型字段，新数据请用 encounter_class_code）。
     */
    @Column(name = "encounter_class_enum")
    private Integer encounterClassEnum;

    /**
     * 适用就诊子类型（Encounter.typeEnum 等），如普通门诊/专家门诊等。
     * 为空表示所有就诊子类型可见。
     */
    @Column(name = "encounter_type_enum")
    private Integer encounterTypeEnum;

    /**
     * 模板内容 JSON（现行 Canvas 信封；含控件 conceptId 等结构）
     */
    @Column(name = "content", columnDefinition = "TEXT")
    private String content;

    /**
     * 是否启用
     */
    @Column(name = "is_enabled", nullable = false)
    private Boolean enabled = Boolean.TRUE;
}
