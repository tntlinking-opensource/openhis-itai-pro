/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.custom.chargediscountconfig.entity;

import com.zxplat.domain.share.constants.ChargeDiscountConfigConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.enums.ChargeDiscountConfigStatus;
import com.zxplat.domain.share.enums.ChargeDiscountScheme;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import com.zxplat.framework.core.domain.BaseAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 收费折扣配置聚合根（{@code cus_charge_discount_config}；DM-CUS-016）。
 *
 * <p>一行归属一个命名套餐与一种方案；命中键为大类（{@code categoryCode}）或单项（{@code productId}）互斥。
 * 固定折扣填 {@code discountRate}，固定金额填 {@code discountAmount}，自由类两值皆空。
 * 编辑语义为停用旧行后新增；仅 ACTIVE 行可被收款使用。</p>
 */
@Getter
@Setter
@Entity
@Table(name = "cus_charge_discount_config")
public class ChargeDiscountConfig extends BaseAuditedEntity {

    /**
     * 折扣套餐业务编号（同套餐多行共用；列表「编号」）。
     */
    @Column(name = "bus_no", nullable = false)
    private String busNo;

    /**
     * 折扣套餐名称（同套餐多行共用）。
     */
    @Column(name = "package_name", nullable = false)
    private String packageName;

    /**
     * 套餐方案 code（{@link ChargeDiscountScheme#getCode()}）。
     */
    @Column(name = "scheme_enum", nullable = false)
    private String schemeEnum;

    /**
     * 产品定义表名（三大目录之一）。
     */
    @Column(name = "product_table", nullable = false)
    private String productTable;

    /**
     * 大类编码；大类行非空，单项行必须空。
     */
    @Column(name = "category_code")
    private String categoryCode;

    /**
     * 产品定义主键；单项行非空，大类行必须空。
     */
    @Column(name = "product_id")
    private Long productId;

    /**
     * 折扣率（折后占原价，(0,1]）；仅固定折扣方案必填，其余必须空。
     */
    @Column(name = "discount_rate")
    private BigDecimal discountRate;

    /**
     * 优惠金额；仅固定金额方案必填且 &gt;0，其余必须空。
     */
    @Column(name = "discount_amount")
    private BigDecimal discountAmount;

    /**
     * 状态 code（{@link ChargeDiscountConfigStatus#getCode()}）。
     */
    @Column(name = "status_enum", nullable = false)
    private String statusEnum;

    /**
     * 配置说明。
     */
    @Column(name = "remark")
    private String remark;

    /**
     * 院区标识（预留；首版可空=租户全院）。
     */
    @Column(name = "org_id")
    private Long orgId;

    /**
     * 新建默认 ACTIVE（参与命中与折扣相关显隐）。
     */
    public void initActiveStatus() {
        this.statusEnum = ChargeDiscountConfigStatus.ACTIVE.getCode();
    }

    /**
     * 创建/修改字段不变式（套餐、方案、命中键、值域）。
     *
     * @throws BusinessException 行形态互斥、方案值非法或表名非法时
     */
    public void assertCreateInvariants() {
        this.assertBusNoPresent();
        this.assertPackageNamePresent();
        this.assertSchemeAndValues();
        this.assertProductTableAllowed();
        this.assertCategoryProductXor();
        // 状态必填：新建由 initActiveStatus 写入，修改路径须保留或显式传入
        if (StringUtils.isEmpty(this.statusEnum)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "状态不能为空");
        }
    }

    /**
     * 套餐业务编号必填。
     *
     * @throws BusinessException 编号为空时
     */
    private void assertBusNoPresent() {
        // 无 busNo 无法在列表展示套餐编号
        if (StringUtils.isEmpty(this.busNo)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "套餐编号不能为空");
        }
    }

    /**
     * 修改字段不变式，与创建同口径。
     *
     * @throws BusinessException 校验失败时
     */
    public void assertModifyInvariants() {
        this.assertCreateInvariants();
    }

    /**
     * 启停目标仅允许 ACTIVE↔INACTIVE。
     *
     * @param targetStatusEnum 目标状态 code
     * @throws BusinessException 目标非法时
     */
    public void assertStatusTransition(String targetStatusEnum) {
        // 目标状态码为空无法启停
        if (StringUtils.isEmpty(targetStatusEnum)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_STATUS, "目标状态不能为空");
        }
        boolean active = ChargeDiscountConfigStatus.ACTIVE.getCode().equals(targetStatusEnum);
        boolean inactive = ChargeDiscountConfigStatus.INACTIVE.getCode().equals(targetStatusEnum);
        // 仅允许 ACTIVE↔INACTIVE；同态重复提交由调用方幂等接受
        if (!active && !inactive) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_STATUS, "目标状态仅允许 ACTIVE 或 INACTIVE");
        }
    }

    /**
     * 断言当前行允许软删（已删则拒绝）。本聚合配置页不提供删除，仅领域保留能力。
     *
     * @throws BusinessException 已软删时
     */
    public void assertDeletable() {
        // 已软删行不可再次删除
        if (Boolean.TRUE.equals(this.getIsDeleted())) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_NOT_FOUND, "配置已删除");
        }
    }

    /**
     * 标记逻辑删除（写 isDeleted / deletedAt / deletedBy）。
     *
     * @param operatorId 操作人；可空
     */
    public void markDeleted(Long operatorId) {
        this.setIsDeleted(Boolean.TRUE);
        this.setDeletedBy(operatorId);
        this.setDeletedAt(LocalDateTime.now());
    }

    /**
     * 切换启停状态（调用前须 {@link #assertStatusTransition}）。
     *
     * @param targetStatusEnum 目标状态 code
     */
    public void changeStatus(String targetStatusEnum) {
        this.statusEnum = targetStatusEnum;
    }

    /**
     * 是否大类行（有 category、无 product）。
     *
     * @return true 表示大类行
     */
    public boolean isCategoryRow() {
        return !StringUtils.isEmpty(this.categoryCode) && this.productId == null;
    }

    /**
     * 是否单项行（有 product、无 category）。
     *
     * @return true 表示单项行
     */
    public boolean isProductRow() {
        return this.productId != null && StringUtils.isEmpty(this.categoryCode);
    }

    /**
     * 套餐名称必填。
     *
     * @throws BusinessException 名称为空时
     */
    private void assertPackageNamePresent() {
        // 无套餐名无法在收款侧选择方案
        if (StringUtils.isEmpty(this.packageName)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "套餐名称不能为空");
        }
    }

    /**
     * 方案 code 合法，且折扣率/金额与方案匹配。
     *
     * @throws BusinessException 方案未知或值域不匹配时
     */
    private void assertSchemeAndValues() {
        // 方案必填
        if (StringUtils.isEmpty(this.schemeEnum)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "套餐方案不能为空");
        }
        ChargeDiscountScheme scheme = ChargeDiscountScheme.fromCode(this.schemeEnum);
        // 未知 code 拒绝落库，避免自由类误写死值
        if (scheme == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "套餐方案仅允许固定折扣/自由折扣/固定金额/自由金额");
        }
        // 固定折扣：必须有合法折率，金额必须空
        if (scheme.requiresDiscountRate()) {
            this.assertDiscountRateRequired();
            this.assertDiscountAmountAbsent("固定折扣方案不得填写优惠金额");
            return;
        }
        // 固定金额：必须有正金额，折率必须空
        if (scheme.requiresDiscountAmount()) {
            this.assertDiscountAmountRequired();
            this.assertDiscountRateAbsent("固定金额方案不得填写折扣率");
            return;
        }
        // 自由折扣/自由金额：折率与金额都必须空，留给款员
        this.assertDiscountRateAbsent("自由方案不得预填折扣率");
        this.assertDiscountAmountAbsent("自由方案不得预填优惠金额");
    }

    /**
     * 固定折扣：折扣率必填且 ∈ (0,1]。
     *
     * @throws BusinessException 空或越界时
     */
    private void assertDiscountRateRequired() {
        // 固定折扣缺率无法在收款带出折后价
        if (this.discountRate == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "固定折扣方案必须填写折扣率");
        }
        // 0 与负数、大于 1 均拒绝
        if (this.discountRate.compareTo(BigDecimal.ZERO) <= 0
            || this.discountRate.compareTo(BigDecimal.ONE) > 0) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "折扣率须属于 (0,1]");
        }
    }

    /**
     * 断言折扣率为空。
     *
     * @param message 业务拒绝文案
     * @throws BusinessException 有值时
     */
    private void assertDiscountRateAbsent(String message) {
        // 非固定折扣方案预填折率会与款员现场定率冲突
        if (this.discountRate != null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, message);
        }
    }

    /**
     * 固定金额：优惠金额必填且 &gt;0。
     *
     * @throws BusinessException 空或非正时
     */
    private void assertDiscountAmountRequired() {
        // 固定金额缺值无法在收款带出抹零/定额优惠
        if (this.discountAmount == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "固定金额方案必须填写优惠金额");
        }
        // 零与负数无业务意义
        if (this.discountAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "优惠金额必须大于 0");
        }
    }

    /**
     * 断言优惠金额为空。
     *
     * @param message 业务拒绝文案
     * @throws BusinessException 有值时
     */
    private void assertDiscountAmountAbsent(String message) {
        // 非固定金额方案预填金额会与方案语义冲突
        if (this.discountAmount != null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, message);
        }
    }

    /**
     * BR-CDC-002：{@code product_table} 必须在三大目录白名单内。
     *
     * @throws BusinessException 表名为空或不在白名单时
     */
    private void assertProductTableAllowed() {
        // 表名必填
        if (StringUtils.isEmpty(this.productTable)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "产品表名不能为空");
        }
        // 拒绝挂号服务等非三大目录表（BR-CDC-002）
        if (!ChargeDiscountConfigConstants.ALLOWED_PRODUCT_TABLES.contains(this.productTable)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "产品表名必须是药品/诊疗/耗材三大目录之一");
        }
    }

    /**
     * BR-CDC-001：{@code category_code} 与 {@code product_id} 恰好其一非空。
     *
     * @throws BusinessException 同填或同空时
     */
    private void assertCategoryProductXor() {
        boolean hasCategory = !StringUtils.isEmpty(this.categoryCode);
        boolean hasProduct = this.productId != null;
        // 同填或同空均非法：禁止混成「既大类又单项」或「空行」
        if (hasCategory == hasProduct) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "大类编码与产品主键须恰好其一非空");
        }
    }
}
