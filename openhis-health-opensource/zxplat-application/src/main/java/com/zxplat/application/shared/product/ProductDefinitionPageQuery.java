/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.product;

import com.zxplat.domain.share.query.AbstractPageQuery;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 产品定义分页宽入参（应用层 / IF → Loader 桥接，兼容原 RM 分页字段形状）。
 *
 * <p>由 Mapper 从 HTTP Request 装配；{@link ProductDefinitionCatalogPageLoader} /
 * {@link ProductDefinitionPurchasePageLoader} 内转为
 * {@link com.zxplat.domain.share.query.ProductDefinitionCatalogPageQuery} 或
 * {@link com.zxplat.domain.share.query.ProductDefinitionPurchasePageQuery} 后调用领域
 * {@code *DefinitionQueryService}。领域层<strong>不</strong>直接依赖本类。</p>
 *
 * <p>{@code productTableNames} 非空时优先于单值 {@code productTableName}；
 * {@code pricingFlag = 1} 时排除药品表行（划价目录口径）；
 * {@code prepickedProductKeys} 与关键字组合为 OR。</p>
 */
@Getter
@Setter
public class ProductDefinitionPageQuery extends AbstractPageQuery {

    private static final long serialVersionUID = 1L;

    /** 产品来源表名（单表；与 {@code productTableNames} 二选一，列表优先）。 */
    private String productTableName;

    /**
     * 来源表名多选（医嘱开立「全部」等场景）；元素为表名字面量。
     * 非空且含有效元素时，生成 {@code product_table_name IN (...)}，并忽略单值 {@code productTableName}。
     */
    private List<String> productTableNames;

    /** 分类编码。 */
    private String categoryCode;

    /**
     * 诊疗业务类型（活动定义 {@code type_enum} / 术语 {@code activity_type_code}）。
     * 申请单分类 chips 下推；药/耗检索忽略。
     */
    private String typeEnum;

    /** 排除药品目录 medication_category_code（如开立西药医嘱传 {@code ["4"]} 排除中草药）；仅药品检索。 */
    private List<String> excludeMedicationCategoryCodes;

    /**
     * 排除活动定义 {@code category_code}（如门诊 IF-DOR-11 排除嘱托 {@code ["52"]}，BR-ORD-032）。
     */
    private List<String> excludeCategoryCodes;

    /**
     * 是否包含已被套餐引用的诊疗子项（下推 {@code ProductDefinitionCatalogPageQuery}）。
     *
     * <p>开立目录默认 false/空；调价选品须 true，否则子项不可检索却又禁调父项。</p>
     */
    private Boolean includeReferencedPackageChildren;

    /**
     * 按是否绑定套餐子项筛选（下推目录分页；仅诊疗表）。
     *
     * <p>{@code false}=仅叶子项（调价可选）；{@code true}=仅父项；空=不收窄。</p>
     */
    private Boolean childrenFlag;

    /** 启用标志。 */
    private Boolean activeFlag;

    /** 供应商标识。 */
    private Long supplierId;

    /**
     * 生产厂家主键筛选（cus_supplier.id）；优先于 {@link #manufacturer}。
     */
    private Long manufacturerId;

    /**
     * 生产厂家主键集合筛选（IN）。
     */
    private List<Long> manufacturerIds;

    /**
     * 厂家名称（兼容旧入参；领域层仅在可解析为 Long 时按 id 过滤，名称→id 由调用方解析）。
     */
    private String manufacturer;

    /**
     * 划价标记（Integer 与 AS 请求一致）。{@code 1}：不返回 {@code med_medication_definition} 行。
     */
    private Integer pricingFlag;

    /**
     * 执行科室组织主键（可选；仅活动定义分页下推 {@code org_id}）。
     *
     * <p>医技划价诊疗选品锁定登录 TECH。</p>
     */
    private Long orgId;

    /** 预选产品键（表名 + 定义主键），与关键字检索 OR 组合。 */
    private List<ProductDefinitionBatchLookup> prepickedProductKeys;

    /** 是否关联库存。 */
    private Boolean includeInventory;

    /**
     * 仅返回账面可用库存大于 0 的药/耗定义（分页前过滤）；诊疗表忽略本字段。
     */
    private Boolean positiveQuantityOnly;

    /**
     * 「只看库存&gt;0」时 EXISTS 限定的库位集合（医生站下推候选发药库位；采购选品可空=全院）。
     *
     * <p>{@code null}：不按库位收窄；非 null（含空列表）：仅这些库位有正库存才命中。</p>
     */
    private List<Long> positiveQuantityLocationIds;

    /** 排序字段。 */
    private String sortField;

    /** 排序方向。 */
    private String sortOrder;
}
