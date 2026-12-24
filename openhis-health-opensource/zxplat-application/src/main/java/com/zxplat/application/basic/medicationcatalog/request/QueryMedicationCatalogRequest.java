/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.medicationcatalog.request;

import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.ArrayList;
import java.util.List;

/**
 * 药品目录分页查询请求（读模型 {@code product_definition}）。
 *
 * <p>实例初始化块：为兼容旧前端构造默认 {@code where} 检索列清单与默认排序字段；分页继承 {@link AbstractHealthPageRequest}（B.10.11）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class QueryMedicationCatalogRequest extends AbstractHealthPageRequest {

    /** 药品分类编码筛选（可空表示不限）。 */
    private String categoryCode;

    /**
     * 重点药类型筛选（{@link com.zxplat.domain.share.enums.KeyDrugType#getCode()}）；
     * 仅认基药/监控/集采/抗生素/一退两抗；空/{@code null} 表示不限。麻/精见 {@link #medicinePropertyCode}。
     */
    private String keyDrugType;

    /**
     * 药品性质筛选（KeyDrugType：NARCOTIC/PSYCH_ONE/PSYCH_TWO）；空/{@code null} 表示不限。
     * 与 {@link #keyDrugType} 同时非空时按 AND 收窄。
     */
    private String medicinePropertyCode;

    /**
     * 发布状态筛选（{@code ACTIVE} 已启用 / {@code INACTIVE} 已停用）；空/{@code null} 表示不限。
     */
    private String statusEnum;

    /**
     * 医保对码筛选；{@code null} 表示不限；{@code true}=已对码；{@code false}=未对码（含 flag 为空）。
     */
    private Boolean ybMatchFlag;

    /**
     * 医保编码模糊筛选；空/{@code null} 表示不限。
     */
    private String ybNo;

    /**
     * 民族药类型筛选（ZI01/ZI02/ZI03）；空/{@code null} 表示不限。
     *
     * <p>主档字段；产品药典 UI 可不展示，由院点页控制筛选入口。</p>
     */
    private String ethnicMedicineTypeCode;

    /**
     * 操作人筛选（{@code adm_practitioner.id}）；空/{@code null} 表示不限。
     * 命中创建人/更新人（经医务人员绑定用户）或停用人。
     */
    private Long operatorId;

    {
        List<String> where = new ArrayList<>();
        this.setWhere(where);
        this.getWhere().add("productName");
        this.getWhere().add("pyStr");
        this.getWhere().add("wbStr");
        this.getWhere().add("productBusNo");
        this.setSortBy(FieldNameConstants.BUS_NO);
    }
}
