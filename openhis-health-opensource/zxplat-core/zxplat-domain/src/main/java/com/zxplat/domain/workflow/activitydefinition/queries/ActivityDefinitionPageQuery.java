/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.activitydefinition.queries;

import com.zxplat.domain.share.query.AbstractPageQuery;
import lombok.Getter;
import lombok.Setter;

/**
 * 诊疗项目目录分页查询入参。
 *
 * <p>分页与关键字见 {@link AbstractPageQuery}；Spring Data 仍可另行传入 {@code Pageable}，二者并存时以实现类约定为准。</p>
 */
@Getter
@Setter
public class ActivityDefinitionPageQuery extends AbstractPageQuery {

    private static final long serialVersionUID = 1L;

    /** 目录类别编码（可选）。 */
    private String categoryCode;

    /** 发布状态（可选）。 */
    private String statusEnum;

    /** 诊疗业务类型码（可选；术语 {@code activity_type_code}，精确等于 {@code type_enum}）。 */
    private String typeEnum;

    /**
     * 是否套餐/含子项（可选）。
     * <p>体检目录：单项传 {@code false}、套餐传 {@code true}；
     * 诊疗目录维护列表亦可按「是否绑定子项」筛选。</p>
     */
    private Boolean childrenFlag;

    /**
     * 是否包含「已被套餐引用为子项」的目录行。
     *
     * <p>默认 {@code null}/{@code false}：临床/组套/报表等不暴露明细子项，仅展示可单独开立的父项。
     * 仅<strong>诊疗目录维护</strong>、<strong>体检目录配置</strong>、<strong>目录导出</strong>等应传 {@code true}；
     * 医保对码走独立查询，不经本字段。</p>
     */
    private Boolean includeReferencedPackageChildren;

    /**
     * 医保对码筛选。
     * <p>{@code null} 不限；{@code true} 已对码；{@code false} 未对码（含尚未维护）。</p>
     */
    private Boolean ybMatchFlag;

    /** 医保编码模糊；空表示不限。 */
    private String ybNo;

    /**
     * 操作人医务人员主键筛选（可空表示不限）；命中创建人/更新人绑定用户或停用人。
     */
    private Long operatorId;

    /**
     * 操作人绑定的系统用户主键（由应用层按 {@link #operatorId} 解析）；用于匹配 {@code created_by}/{@code updated_by}。
     */
    private Long operatorUserId;
}
