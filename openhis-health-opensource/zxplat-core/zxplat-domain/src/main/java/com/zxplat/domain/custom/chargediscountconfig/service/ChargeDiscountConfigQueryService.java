/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.custom.chargediscountconfig.service;

import com.zxplat.domain.custom.chargediscountconfig.entity.ChargeDiscountConfig;
import com.zxplat.domain.custom.chargediscountconfig.queries.ChargeDiscountConfigPageQuery;
import com.zxplat.domain.custom.chargediscountconfig.queries.DiscountProductResolveItem;
import com.zxplat.domain.custom.chargediscountconfig.queries.model.ChargeDiscountConfigQueryModel;
import com.zxplat.domain.custom.chargediscountconfig.repository.ChargeDiscountConfigRepository;
import com.zxplat.domain.share.constants.ChargeDiscountConfigConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.enums.ChargeDiscountConfigStatus;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 收费折扣配置读侧查询服务（DM-CUS-016 §6.2）。
 *
 * <p>职责：分页维护列表、按 id 加载、有效折扣配置探测、
 * <strong>按套餐编号限定</strong>的单项&gt;大类命中解析（含批量，BR-CDC-005）。</p>
 * <p>聚合边界：仅本聚合 {@link ChargeDiscountConfigRepository}；不注入外域 Repository。</p>
 */
@Service
@RequiredArgsConstructor
public class ChargeDiscountConfigQueryService {

    /** 本聚合仓储；禁止注入外域 Repository（B.6.4）。 */
    private final ChargeDiscountConfigRepository repository;

    /**
     * 分页查询配置（默认未删；可选表名/状态/行形态/关键字）。
     *
     * @param query 筛选条件；可空
     * @return 分页读模型
     */
    public Page<ChargeDiscountConfigQueryModel> pageChargeDiscountConfigs(ChargeDiscountConfigPageQuery query) {
        ChargeDiscountConfigPageQuery effectiveQuery;
        // 无条件时按默认分页拉全量未删列表
        if (query == null) {
            effectiveQuery = new ChargeDiscountConfigPageQuery();
        } else {
            effectiveQuery = query;
        }
        Pageable pageable = PageRequest.of(
            effectiveQuery.springPageIndex(),
            effectiveQuery.getBoundedPageSize(),
            Sort.by(Sort.Direction.DESC, FieldNameConstants.CREATED_AT)
        );
        Specification<ChargeDiscountConfig> specification = this.buildPageSpecification(effectiveQuery);
        Page<ChargeDiscountConfig> page = repository.findAll(specification, pageable);
        return page.map(this::toQueryModel);
    }

    /**
     * 按主键加载未删配置。
     *
     * @param id 配置主键
     * @return 读模型
     * @throws BusinessException 不存在时
     */
    public ChargeDiscountConfigQueryModel getChargeDiscountConfig(Long id) {
        // 主键缺失无法定位配置行
        if (id == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "配置主键不能为空");
        }
        ChargeDiscountConfig entity = repository.findByIdAndIsDeletedFalse(id)
            .orElseThrow(() -> new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_NOT_FOUND, "收费折扣配置不存在"));
        return this.toQueryModel(entity);
    }

    /**
     * 按套餐名加载指定状态未删行（兼容旧调用）。
     *
     * @param packageName 套餐名称
     * @param statusEnum  状态 code；可空则该名下全部未删
     * @return 读模型列表；无匹配时为空列表
     */
    public List<ChargeDiscountConfigQueryModel> listByPackageName(String packageName, String statusEnum) {
        // 套餐名为空无法定位
        if (StringUtils.isEmpty(packageName)) {
            return List.of();
        }
        String name = packageName.trim();
        List<ChargeDiscountConfig> entities;
        // 指定状态时只拉该态，避免把历史停用行混进编辑回填
        if (!StringUtils.isEmpty(statusEnum)) {
            entities = repository.findByPackageNameAndStatusEnumAndIsDeletedFalse(name, statusEnum.trim());
        } else {
            entities = repository.findByPackageNameAndIsDeletedFalse(name);
        }
        return this.toQueryModels(entities);
    }

    /**
     * 按套餐编号加载未删行（列表/编辑真源：一编号一套餐）。
     *
     * @param busNo      套餐 busNo
     * @param statusEnum 状态 code；可空则该编号下全部未删
     * @return 读模型列表
     */
    public List<ChargeDiscountConfigQueryModel> listByBusNo(String busNo, String statusEnum) {
        if (StringUtils.isEmpty(busNo)) {
            return List.of();
        }
        String no = busNo.trim();
        List<ChargeDiscountConfig> entities;
        if (!StringUtils.isEmpty(statusEnum)) {
            entities = repository.findByBusNoAndStatusEnumAndIsDeletedFalse(no, statusEnum.trim());
        } else {
            entities = repository.findByBusNoAndIsDeletedFalse(no);
        }
        return this.toQueryModels(entities);
    }

    /**
     * 实体列表转读模型列表。
     *
     * @param entities 实体
     * @return 读模型
     */
    private List<ChargeDiscountConfigQueryModel> toQueryModels(List<ChargeDiscountConfig> entities) {
        List<ChargeDiscountConfigQueryModel> rows = new ArrayList<>();
        if (entities == null || entities.isEmpty()) {
            return rows;
        }
        for (ChargeDiscountConfig entity : entities) {
            rows.add(this.toQueryModel(entity));
        }
        return rows;
    }

    /**
     * 是否已配置有效折扣内容（BR-CDC-006 真源）：存在 ≥1 条未删 ACTIVE 配置。
     * 配置本身即开关。
     *
     * @return true 表示已配有效折扣，相关 UI/落账按折扣路径走
     */
    public boolean isDiscountFeatureEnabled() {
        long activeCount = repository.countByStatusEnumAndIsDeletedFalse(
            ChargeDiscountConfigStatus.ACTIVE.getCode());
        return activeCount > 0L;
    }

    /**
     * 解析单品命中配置：须限定套餐编号；先单项、再大类；均未命中返回 empty（BR-CDC-005）。
     *
     * <p>多套餐可配置同一大类/单项；命中键必须落在 {@code packageBusNo} 对应 ACTIVE 行内，
     * 禁止跨套餐抢占索引导致「已配却未命中」。</p>
     *
     * @param productTable 产品表名
     * @param productId    产品主键
     * @param categoryCode 目录大类码；可空则仅试单项
     * @param packageBusNo 款员所选套餐 {@code bus_no}；空则零命中
     * @return 命中读模型或 empty
     */
    public Optional<ChargeDiscountConfigQueryModel> resolveDiscountConfigForProduct(
        String productTable,
        Long productId,
        String categoryCode,
        String packageBusNo
    ) {
        // 缺表名或产品 id 时无法命中，视为不可打折
        if (StringUtils.isEmpty(productTable) || productId == null) {
            return Optional.empty();
        }
        // 未选套餐：与收银「未选套餐=正常结算」同口径，禁止悄悄命中任意套餐
        if (StringUtils.isEmpty(packageBusNo)) {
            return Optional.empty();
        }
        String busNo = packageBusNo.trim();
        String active = ChargeDiscountConfigStatus.ACTIVE.getCode();
        // 单项优先：同套餐 + 同表同 product_id 且 ACTIVE
        Optional<ChargeDiscountConfig> productHit =
            repository.findFirstByBusNoAndProductTableAndProductIdAndCategoryCodeIsNullAndStatusEnumAndIsDeletedFalse(
                busNo, productTable, productId, active);
        if (productHit.isPresent()) {
            return Optional.of(this.toQueryModel(productHit.get()));
        }
        // 无大类码则无法回落大类行
        if (StringUtils.isEmpty(categoryCode)) {
            return Optional.empty();
        }
        // 大类回落：同套餐 + 同表同 category_code 且 ACTIVE
        Optional<ChargeDiscountConfig> categoryHit =
            repository.findFirstByBusNoAndProductTableAndCategoryCodeAndProductIdIsNullAndStatusEnumAndIsDeletedFalse(
                busNo, productTable, categoryCode.trim(), active);
        // 本套餐大类也未配置 → 不可打折
        if (categoryHit.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(this.toQueryModel(categoryHit.get()));
    }

    /**
     * 批量解析命中（限定套餐编号），避免收银按行 N+1（算法同 BR-CDC-005）。
     *
     * <p>返回 Map 键为 {@code productTable + "#" + productId}；未命中的产品不出现在 Map 中。
     * 建索引前先按 {@code packageBusNo} 过滤 ACTIVE 行，避免多套餐同大类后写覆盖先写。</p>
     *
     * @param items        产品行（表+id+可选大类）
     * @param packageBusNo 款员所选套餐 {@code bus_no}；空则零命中
     * @return 命中配置映射（均属该套餐）
     */
    public Map<String, ChargeDiscountConfigQueryModel> mapDiscountConfigsForProducts(
        List<DiscountProductResolveItem> items,
        String packageBusNo
    ) {
        Map<String, ChargeDiscountConfigQueryModel> result = new HashMap<>();
        // 空入参直接返回，避免无意义打库
        if (items == null || items.isEmpty()) {
            return result;
        }
        // 未选套餐：零命中，保证未选套餐=正常结算
        if (StringUtils.isEmpty(packageBusNo)) {
            return result;
        }
        String busNo = packageBusNo.trim();

        Set<String> tables = new HashSet<>();
        for (DiscountProductResolveItem item : items) {
            // 跳过缺键行，不参与批量索引
            if (item == null || StringUtils.isEmpty(item.getProductTable()) || item.getProductId() == null) {
                continue;
            }
            tables.add(item.getProductTable());
        }
        // 无有效产品键则无需查库
        if (tables.isEmpty()) {
            return result;
        }

        // 一次拉回相关表下全部 ACTIVE 配置，再按本套餐过滤后建索引
        List<ChargeDiscountConfig> candidates = repository.findByProductTableInAndStatusEnumAndIsDeletedFalse(
            tables, ChargeDiscountConfigStatus.ACTIVE.getCode());

        Map<String, ChargeDiscountConfig> productRowIndex = new HashMap<>();
        Map<String, ChargeDiscountConfig> categoryRowIndex = new HashMap<>();
        for (ChargeDiscountConfig row : candidates) {
            // 非本套餐行不进索引，防止「员工六折/自由打折」盖掉「抹零」等同大类配置
            if (row == null || StringUtils.isEmpty(row.getBusNo()) || !busNo.equals(row.getBusNo().trim())) {
                continue;
            }
            // 建本套餐单项索引
            if (row.isProductRow()) {
                productRowIndex.put(this.buildProductKey(row.getProductTable(), row.getProductId()), row);
            } else if (row.isCategoryRow()) {
                // 建本套餐大类索引（与单项并存时由下方择优）
                categoryRowIndex.put(this.buildCategoryKey(row.getProductTable(), row.getCategoryCode()), row);
            }
        }

        for (DiscountProductResolveItem item : items) {
            // 跳过缺键行
            if (item == null || StringUtils.isEmpty(item.getProductTable()) || item.getProductId() == null) {
                continue;
            }
            String productKey = this.buildProductKey(item.getProductTable(), item.getProductId());
            ChargeDiscountConfig hit = productRowIndex.get(productKey);
            // 单项未命中且带大类码时回落本套餐大类
            if (hit == null && !StringUtils.isEmpty(item.getCategoryCode())) {
                hit = categoryRowIndex.get(
                    this.buildCategoryKey(item.getProductTable(), item.getCategoryCode().trim()));
            }
            // 命中则写入结果；未命中不占位，调用方按 missing key 视为原价
            if (hit != null) {
                result.put(productKey, this.toQueryModel(hit));
            }
        }
        return result;
    }

    /**
     * 组装分页 Specification（软删 + 可选筛选）。
     *
     * @param query 查询条件
     * @return Specification
     */
    private Specification<ChargeDiscountConfig> buildPageSpecification(ChargeDiscountConfigPageQuery query) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            // 按套餐名模糊过滤
            if (!StringUtils.isEmpty(query.getPackageName())) {
                String packagePattern = "%" + query.getPackageName().trim() + "%";
                predicates.add(cb.like(root.get(FieldNameConstants.PACKAGE_NAME), packagePattern));
            }
            // 按方案过滤
            if (!StringUtils.isEmpty(query.getSchemeEnum())) {
                predicates.add(cb.equal(root.get(FieldNameConstants.SCHEME_ENUM), query.getSchemeEnum()));
            }
            // 按产品表过滤（配置页目录 Tab）
            if (!StringUtils.isEmpty(query.getProductTable())) {
                predicates.add(cb.equal(root.get(FieldNameConstants.PRODUCT_TABLE), query.getProductTable()));
            }
            // 按启停状态过滤
            if (!StringUtils.isEmpty(query.getStatusEnum())) {
                predicates.add(cb.equal(root.get(FieldNameConstants.STATUS_ENUM), query.getStatusEnum()));
            }
            // 按院区过滤（首版多数为空）
            if (query.getOrgId() != null) {
                predicates.add(cb.equal(root.get(FieldNameConstants.ORG_ID), query.getOrgId()));
            }
            // 行形态：大类=product_id 空；单项=category_code 空
            if (ChargeDiscountConfigConstants.ROW_SHAPE_CATEGORY.equals(query.getRowShape())) {
                predicates.add(cb.isNull(root.get(FieldNameConstants.PRODUCT_ID)));
            } else if (ChargeDiscountConfigConstants.ROW_SHAPE_PRODUCT.equals(query.getRowShape())) {
                predicates.add(cb.isNull(root.get(FieldNameConstants.CATEGORY_CODE)));
            }
            // 关键字：匹配大类码、备注或套餐名
            if (!StringUtils.isEmpty(query.getKeyword())) {
                String pattern = "%" + query.getKeyword().trim() + "%";
                predicates.add(cb.or(
                    cb.like(root.get(FieldNameConstants.PACKAGE_NAME), pattern),
                    cb.like(root.get(FieldNameConstants.CATEGORY_CODE), pattern),
                    cb.like(root.get(FieldNameConstants.REMARK), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 实体转读模型（目录名等展示 enrich 由应用层补）。
     *
     * @param entity 实体
     * @return 读模型
     */
    private ChargeDiscountConfigQueryModel toQueryModel(ChargeDiscountConfig entity) {
        ChargeDiscountConfigQueryModel model = new ChargeDiscountConfigQueryModel();
        model.setId(entity.getId());
        model.setBusNo(entity.getBusNo());
        model.setPackageName(entity.getPackageName());
        model.setSchemeEnum(entity.getSchemeEnum());
        model.setProductTable(entity.getProductTable());
        model.setCategoryCode(entity.getCategoryCode());
        model.setProductId(entity.getProductId());
        model.setDiscountRate(entity.getDiscountRate());
        model.setDiscountAmount(entity.getDiscountAmount());
        model.setStatusEnum(entity.getStatusEnum());
        model.setRemark(entity.getRemark());
        model.setOrgId(entity.getOrgId());
        return model;
    }

    /**
     * 构造产品键（批量 Map 键）。
     *
     * @param productTable 产品表
     * @param productId    产品 id
     * @return table#id
     */
    private String buildProductKey(String productTable, Long productId) {
        return productTable + ChargeDiscountConfigConstants.PRODUCT_KEY_SEPARATOR + productId;
    }

    /**
     * 构造大类索引键。
     *
     * @param productTable 产品表
     * @param categoryCode 大类码
     * @return table#category
     */
    private String buildCategoryKey(String productTable, String categoryCode) {
        return productTable + ChargeDiscountConfigConstants.PRODUCT_KEY_SEPARATOR + categoryCode;
    }
}
