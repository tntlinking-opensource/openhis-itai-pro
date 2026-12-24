/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.custom.chargediscountconfig.repository;

import com.zxplat.domain.custom.chargediscountconfig.entity.ChargeDiscountConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 收费折扣配置仓储（仅本聚合表 {@code cus_charge_discount_config}；禁 {@code @Query}）。
 */
public interface ChargeDiscountConfigRepository
    extends JpaRepository<ChargeDiscountConfig, Long>, JpaSpecificationExecutor<ChargeDiscountConfig> {

    /**
     * 按主键加载未删配置。
     *
     * @param id 主键
     * @return 配置
     */
    Optional<ChargeDiscountConfig> findByIdAndIsDeletedFalse(Long id);

    /**
     * 同套餐大类唯一性（仅 ACTIVE 未删、product_id 空）。
     *
     * @param packageName  套餐名
     * @param productTable 产品表
     * @param categoryCode 大类码
     * @param statusEnum   状态（通常 ACTIVE）
     * @return 已存在则 true
     */
    boolean existsByPackageNameAndProductTableAndCategoryCodeAndProductIdIsNullAndStatusEnumAndIsDeletedFalse(
        String packageName, String productTable, String categoryCode, String statusEnum);

    /**
     * 同套餐单项唯一性（仅 ACTIVE 未删、category_code 空）。
     *
     * @param packageName  套餐名
     * @param productTable 产品表
     * @param productId    产品主键
     * @param statusEnum   状态（通常 ACTIVE）
     * @return 已存在则 true
     */
    boolean existsByPackageNameAndProductTableAndProductIdAndCategoryCodeIsNullAndStatusEnumAndIsDeletedFalse(
        String packageName, String productTable, Long productId, String statusEnum);

    /**
     * 同套餐下指定状态未删行（用于校验方案一致 / 整包编辑回填）。
     *
     * @param packageName 套餐名
     * @param statusEnum  状态
     * @return 配置列表
     */
    List<ChargeDiscountConfig> findByPackageNameAndStatusEnumAndIsDeletedFalse(
        String packageName, String statusEnum);

    /**
     * 同套餐下全部未删行（含启停历史）。
     *
     * @param packageName 套餐名
     * @return 配置列表
     */
    List<ChargeDiscountConfig> findByPackageNameAndIsDeletedFalse(String packageName);

    /**
     * 按套餐业务编号加载指定状态未删行（编辑按编号停用，支持改名）。
     *
     * @param busNo      套餐 busNo
     * @param statusEnum 状态
     * @return 配置列表
     */
    List<ChargeDiscountConfig> findByBusNoAndStatusEnumAndIsDeletedFalse(String busNo, String statusEnum);

    /**
     * 按套餐业务编号加载全部未删行。
     *
     * @param busNo 套餐 busNo
     * @return 配置列表
     */
    List<ChargeDiscountConfig> findByBusNoAndIsDeletedFalse(String busNo);

    /**
     * 统计未删且指定状态行数（通常传 ACTIVE，供折扣相关显隐判定）。
     *
     * @param statusEnum 状态 code
     * @return 行数
     */
    long countByStatusEnumAndIsDeletedFalse(String statusEnum);

    /**
     * 按表名批量加载 ACTIVE 未删配置，供命中解析（单项+大类一并拉回内存择优）。
     *
     * @param productTables 产品表集合
     * @param statusEnum    状态（通常 ACTIVE）
     * @return 配置列表
     */
    List<ChargeDiscountConfig> findByProductTableInAndStatusEnumAndIsDeletedFalse(
        Collection<String> productTables, String statusEnum);

    /**
     * 按表+产品 id 查 ACTIVE 单项行（不限套餐；仅维护侧唯一性探测等场景）。
     *
     * @param productTable 产品表
     * @param productId    产品主键
     * @param statusEnum   状态
     * @return 单项配置
     */
    Optional<ChargeDiscountConfig> findFirstByProductTableAndProductIdAndCategoryCodeIsNullAndStatusEnumAndIsDeletedFalse(
        String productTable, Long productId, String statusEnum);

    /**
     * 按表+大类码查 ACTIVE 大类行（不限套餐；仅维护侧唯一性探测等场景）。
     *
     * @param productTable 产品表
     * @param categoryCode 大类码
     * @param statusEnum   状态
     * @return 大类配置
     */
    Optional<ChargeDiscountConfig> findFirstByProductTableAndCategoryCodeAndProductIdIsNullAndStatusEnumAndIsDeletedFalse(
        String productTable, String categoryCode, String statusEnum);

    /**
     * 按套餐编号+表+产品 id 查 ACTIVE 单项行（收银命中；BR-CDC-005）。
     *
     * @param busNo        套餐 {@code bus_no}
     * @param productTable 产品表
     * @param productId    产品主键
     * @param statusEnum   状态
     * @return 本套餐单项配置
     */
    Optional<ChargeDiscountConfig> findFirstByBusNoAndProductTableAndProductIdAndCategoryCodeIsNullAndStatusEnumAndIsDeletedFalse(
        String busNo, String productTable, Long productId, String statusEnum);

    /**
     * 按套餐编号+表+大类码查 ACTIVE 大类行（收银命中；BR-CDC-005）。
     *
     * @param busNo        套餐 {@code bus_no}
     * @param productTable 产品表
     * @param categoryCode 大类码
     * @param statusEnum   状态
     * @return 本套餐大类配置
     */
    Optional<ChargeDiscountConfig> findFirstByBusNoAndProductTableAndCategoryCodeAndProductIdIsNullAndStatusEnumAndIsDeletedFalse(
        String busNo, String productTable, String categoryCode, String statusEnum);
}
