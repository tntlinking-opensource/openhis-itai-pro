/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.custom.chargediscountconfig.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.domain.custom.chargediscountconfig.command.ChangeChargeDiscountConfigStatusCommand;
import com.zxplat.domain.custom.chargediscountconfig.command.ChargeDiscountPackageScopeCommand;
import com.zxplat.domain.custom.chargediscountconfig.command.CreateChargeDiscountConfigCommand;
import com.zxplat.domain.custom.chargediscountconfig.command.DeleteChargeDiscountConfigCommand;
import com.zxplat.domain.custom.chargediscountconfig.command.ModifyChargeDiscountConfigCommand;
import com.zxplat.domain.custom.chargediscountconfig.command.SaveChargeDiscountPackageCommand;
import com.zxplat.domain.custom.chargediscountconfig.entity.ChargeDiscountConfig;
import com.zxplat.domain.custom.chargediscountconfig.repository.ChargeDiscountConfigRepository;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.enums.ChargeDiscountConfigStatus;
import com.zxplat.domain.share.events.custom.chargediscountconfig.ChargeDiscountConfigChangedEvent;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.domain.event.IDomainEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 收费折扣配置写侧领域服务（DM-CUS-016 §6.1）。
 *
 * <p>职责：套餐行创建；整包保存（多范围同名）；编辑=停用旧行后新建；启停；软删能力保留但应用层配置页不下发删除。
 * 同套餐 ACTIVE 行方案须一致；唯一键仅约束 ACTIVE。</p>
 * <p>仅注入本聚合 {@link ChargeDiscountConfigRepository}。</p>
 */
@Service
@RequiredArgsConstructor
public class ChargeDiscountConfigDomainService {

    /** 本聚合仓储（仅 {@code cus_charge_discount_config}）。 */
    private final ChargeDiscountConfigRepository repository;
    /** 领域事件发布（持久化后、beforeCommit）。 */
    private final IDomainEventPublisher domainEventPublisher;

    /**
     * 创建配置行，默认 ACTIVE，并发布变更事件。
     *
     * @param command 创建命令（套餐/方案/命中键）
     * @return 新配置主键
     * @throws BusinessException 不变式失败或唯一键冲突时
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createChargeDiscountConfig(CreateChargeDiscountConfigCommand command) {
        // 前置校验：命令非空
        if (command == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "创建命令不能为空");
        }

        // 组装聚合：空白字段归一，避免空串绕过互斥与方案校验
        ChargeDiscountConfig entity = this.buildEntityFromCreate(command);
        entity.initActiveStatus();

        // 前置校验：套餐/方案/命中键不变式
        entity.assertCreateInvariants();
        // 前置校验：同套餐方案一致 + ACTIVE 唯一键
        this.assertPackageSchemeConsistent(entity.getPackageName(), entity.getSchemeEnum(), null);
        this.assertUniqueActiveOnCreate(entity);

        // 持久化
        ChargeDiscountConfig saved = repository.save(entity);

        // 发布事件：配置变更（ACTIVE 计数可能变化）
        domainEventPublisher.publish(new ChargeDiscountConfigChangedEvent(saved.getId(), saved.getOrgId()));
        return saved.getId();
    }

    /**
     * 编辑配置：先停用旧 ACTIVE 行，再按命令新建 ACTIVE 行（无原地改字段）。
     *
     * @param command 修改命令（含旧 id 与新行字段）
     * @return 新配置主键
     * @throws BusinessException 旧行不存在、非 ACTIVE、不变式失败或唯一键冲突时
     */
    @Transactional(rollbackFor = Exception.class)
    public Long modifyChargeDiscountConfig(ModifyChargeDiscountConfigCommand command) {
        // 前置校验：命令与主键
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "修改命令或主键不能为空");
        }

        // 加载旧行：仅 ACTIVE 允许「编辑=停用后新增」
        ChargeDiscountConfig oldEntity = this.requireConfig(command.getId());
        if (!ChargeDiscountConfigStatus.ACTIVE.getCode().equals(oldEntity.getStatusEnum())) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_STATUS,
                "仅有效配置可编辑；停用配置请重新新增");
        }

        // 持久化：先停用旧行，释放 ACTIVE 唯一键
        oldEntity.changeStatus(ChargeDiscountConfigStatus.INACTIVE.getCode());
        repository.save(oldEntity);
        domainEventPublisher.publish(
            new ChargeDiscountConfigChangedEvent(oldEntity.getId(), oldEntity.getOrgId()));

        // 组装新行并落库（与创建同口径）
        CreateChargeDiscountConfigCommand createCommand = this.toCreateCommand(command);
        return this.createChargeDiscountConfig(createCommand);
    }

    /**
     * 整包保存：同一套餐名/方案下批量写入多条大类或单项；编辑先停用旧编号包，再以新编号重建。
     *
     * @param command 整包命令（含 scopes）；busNo 为新号，previousBusNo 为编辑待停用旧号
     * @return 新建行主键列表（顺序与有效 scope 一致）
     * @throws BusinessException 参数非法、同名冲突或范围为空时
     */
    @Transactional(rollbackFor = Exception.class)
    public List<Long> saveChargeDiscountPackage(SaveChargeDiscountPackageCommand command) {
        // 前置校验：命令与范围非空
        if (command == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "整包保存命令不能为空");
        }
        String packageName = trimToNull(command.getPackageName());
        String schemeEnum = trimToNull(command.getSchemeEnum());
        String busNo = trimToNull(command.getBusNo());
        String previousBusNo = trimToNull(command.getPreviousBusNo());
        if (packageName == null || schemeEnum == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "套餐名称与方案不能为空");
        }
        if (busNo == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "套餐编号不能为空");
        }
        if (command.getScopes() == null || command.getScopes().isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "请至少勾选一个大类或单项");
        }

        String active = ChargeDiscountConfigStatus.ACTIVE.getCode();
        boolean replace = Boolean.TRUE.equals(command.getReplaceExisting());
        // 编辑：按旧编号停用 ACTIVE；新建行必须用新编号，禁止沿用旧号
        if (replace) {
            if (previousBusNo == null) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "编辑套餐缺少原编号");
            }
            if (previousBusNo.equals(busNo)) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                    "编辑重建必须使用新编号，不能沿用原编号");
            }
            List<ChargeDiscountConfig> byPrevious =
                repository.findByBusNoAndStatusEnumAndIsDeletedFalse(previousBusNo, active);
            this.deactivateActiveLines(byPrevious);
            // 停用后再校验：套餐名不得被其他仍有效套餐占用
            this.assertPackageNameAvailable(packageName);
        } else {
            List<ChargeDiscountConfig> existingActive =
                repository.findByPackageNameAndStatusEnumAndIsDeletedFalse(packageName, active);
            // 新建且同名已有有效配置：拒绝覆盖，避免误伤
            if (!existingActive.isEmpty()) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_IDENTITY_CONFLICT,
                    "套餐名称已存在有效配置，请编辑该套餐或更换名称");
            }
        }

        // 组装本包全部新行：同编号同名同方案同优惠值，范围可多选
        List<ChargeDiscountConfig> toSave = new ArrayList<>();
        Set<String> scopeKeys = new HashSet<>();
        for (ChargeDiscountPackageScopeCommand scope : command.getScopes()) {
            // 跳过空 scope
            if (scope == null) {
                continue;
            }
            CreateChargeDiscountConfigCommand lineCmd = new CreateChargeDiscountConfigCommand();
            lineCmd.setBusNo(busNo);
            lineCmd.setPackageName(packageName);
            lineCmd.setSchemeEnum(schemeEnum);
            lineCmd.setProductTable(scope.getProductTable());
            lineCmd.setCategoryCode(scope.getCategoryCode());
            lineCmd.setProductId(scope.getProductId());
            lineCmd.setDiscountRate(command.getDiscountRate());
            lineCmd.setDiscountAmount(command.getDiscountAmount());
            lineCmd.setRemark(command.getRemark());
            lineCmd.setOrgId(command.getOrgId());
            lineCmd.setOperatorId(command.getOperatorId());

            ChargeDiscountConfig entity = this.buildEntityFromCreate(lineCmd);
            entity.initActiveStatus();
            entity.assertCreateInvariants();

            String scopeKey = this.buildScopeDedupKey(entity);
            // 同一请求内重复勾选同一命中键直接拒绝
            if (scopeKeys.contains(scopeKey)) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                    "同一套餐内存在重复的大类或单项范围");
            }
            scopeKeys.add(scopeKey);
            toSave.add(entity);
        }
        // 过滤空 scope 后仍须至少一行
        if (toSave.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "请至少勾选一个大类或单项");
        }

        // 持久化整包
        List<ChargeDiscountConfig> saved = repository.saveAll(toSave);
        List<Long> ids = new ArrayList<>();
        for (ChargeDiscountConfig row : saved) {
            ids.add(row.getId());
            domainEventPublisher.publish(new ChargeDiscountConfigChangedEvent(row.getId(), row.getOrgId()));
        }
        return ids;
    }

    /**
     * 停用指定编号套餐下全部 ACTIVE 行（列表「停用套餐」；按 busNo 定位）。
     *
     * @param busNo 套餐业务编号
     * @throws BusinessException 编号为空或无有效行时
     */
    @Transactional(rollbackFor = Exception.class)
    public void deactivateChargeDiscountPackage(String busNo) {
        String no = trimToNull(busNo);
        // 编号缺失无法定位整包
        if (no == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "套餐编号不能为空");
        }
        List<ChargeDiscountConfig> activeLines =
            repository.findByBusNoAndStatusEnumAndIsDeletedFalse(
                no, ChargeDiscountConfigStatus.ACTIVE.getCode());
        // 无有效行则视为已停用或编号错误
        if (activeLines.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_NOT_FOUND, "该套餐下没有有效配置");
        }
        this.deactivateActiveLines(activeLines);
    }

    /**
     * 启停配置（ACTIVE↔INACTIVE），并发布变更事件。
     *
     * @param command 启停命令
     * @throws BusinessException 行不存在、目标状态非法或启用时唯一键/方案冲突时
     */
    @Transactional(rollbackFor = Exception.class)
    public void changeChargeDiscountConfigStatus(ChangeChargeDiscountConfigStatusCommand command) {
        // 前置校验：命令与主键
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "启停命令或主键不能为空");
        }

        // 加载聚合
        ChargeDiscountConfig entity = this.requireConfig(command.getId());
        // 前置校验：目标状态仅 ACTIVE/INACTIVE
        entity.assertStatusTransition(command.getStatusEnum());

        String target = command.getStatusEnum().trim();
        // 启用前校验：同套餐方案一致与 ACTIVE 唯一键，避免与已有效行冲突
        if (ChargeDiscountConfigStatus.ACTIVE.getCode().equals(target)) {
            this.assertPackageSchemeConsistent(entity.getPackageName(), entity.getSchemeEnum(), entity.getId());
            this.assertUniqueActiveOnEnable(entity);
        }
        entity.changeStatus(target);

        // 持久化
        repository.save(entity);

        // 发布事件：启停影响 ACTIVE 计数
        domainEventPublisher.publish(new ChargeDiscountConfigChangedEvent(entity.getId(), entity.getOrgId()));
    }

    /**
     * 软删配置，并发布变更事件。配置页不暴露删除；保留领域能力供运维。
     *
     * @param command 删除命令
     * @throws BusinessException 行不存在或已删时
     */
    public void deleteChargeDiscountConfig(DeleteChargeDiscountConfigCommand command) {
        // 前置校验：命令与主键
        if (command == null || command.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT, "删除命令或主键不能为空");
        }

        // 加载聚合
        ChargeDiscountConfig entity = this.requireConfig(command.getId());
        // 前置校验：未删才可软删
        entity.assertDeletable();
        entity.markDeleted(command.getOperatorId());

        // 持久化
        repository.save(entity);

        // 发布事件：软删后 ACTIVE 计数可能变为 0
        domainEventPublisher.publish(new ChargeDiscountConfigChangedEvent(entity.getId(), entity.getOrgId()));
    }

    /**
     * 断言套餐名当前无 ACTIVE 行（编辑停用旧包后、新建前调用）。
     *
     * @param packageName 目标套餐名
     */
    private void assertPackageNameAvailable(String packageName) {
        String active = ChargeDiscountConfigStatus.ACTIVE.getCode();
        List<ChargeDiscountConfig> sameName =
            repository.findByPackageNameAndStatusEnumAndIsDeletedFalse(packageName, active);
        if (!sameName.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_IDENTITY_CONFLICT,
                "套餐名称已被其他有效套餐使用");
        }
    }

    /**
     * 批量停用 ACTIVE 行并发布变更事件。
     *
     * @param activeLines 待停用列表；空则无操作
     */
    private void deactivateActiveLines(List<ChargeDiscountConfig> activeLines) {
        if (activeLines == null || activeLines.isEmpty()) {
            return;
        }
        String inactive = ChargeDiscountConfigStatus.INACTIVE.getCode();
        for (ChargeDiscountConfig old : activeLines) {
            old.changeStatus(inactive);
        }
        repository.saveAll(activeLines);
        for (ChargeDiscountConfig old : activeLines) {
            domainEventPublisher.publish(new ChargeDiscountConfigChangedEvent(old.getId(), old.getOrgId()));
        }
    }

    /**
     * 构造本请求内去重键（套餐内表+大类或表+单项）。
     *
     * @param entity 待写入实体
     * @return 去重键
     */
    private String buildScopeDedupKey(ChargeDiscountConfig entity) {
        // 大类行用 category；单项行用 productId
        if (entity.isCategoryRow()) {
            return entity.getProductTable() + "#C#" + entity.getCategoryCode();
        }
        return entity.getProductTable() + "#P#" + entity.getProductId();
    }

    /**
     * 由创建命令组装实体字段（不含状态）。
     *
     * @param command 创建命令
     * @return 未持久化实体
     */
    private ChargeDiscountConfig buildEntityFromCreate(CreateChargeDiscountConfigCommand command) {
        ChargeDiscountConfig entity = new ChargeDiscountConfig();
        entity.setBusNo(trimToNull(command.getBusNo()));
        entity.setPackageName(trimToNull(command.getPackageName()));
        entity.setSchemeEnum(trimToNull(command.getSchemeEnum()));
        entity.setProductTable(trimToNull(command.getProductTable()));
        entity.setCategoryCode(trimToNull(command.getCategoryCode()));
        entity.setProductId(command.getProductId());
        entity.setDiscountRate(command.getDiscountRate());
        entity.setDiscountAmount(command.getDiscountAmount());
        entity.setRemark(command.getRemark());
        entity.setOrgId(command.getOrgId());
        return entity;
    }

    /**
     * 修改命令投影为创建命令（编辑=新建）。
     *
     * @param command 修改命令
     * @return 创建命令
     */
    private CreateChargeDiscountConfigCommand toCreateCommand(ModifyChargeDiscountConfigCommand command) {
        CreateChargeDiscountConfigCommand createCommand = new CreateChargeDiscountConfigCommand();
        createCommand.setBusNo(command.getBusNo());
        createCommand.setPackageName(command.getPackageName());
        createCommand.setSchemeEnum(command.getSchemeEnum());
        createCommand.setProductTable(command.getProductTable());
        createCommand.setCategoryCode(command.getCategoryCode());
        createCommand.setProductId(command.getProductId());
        createCommand.setDiscountRate(command.getDiscountRate());
        createCommand.setDiscountAmount(command.getDiscountAmount());
        createCommand.setRemark(command.getRemark());
        createCommand.setOrgId(command.getOrgId());
        createCommand.setOperatorId(command.getOperatorId());
        return createCommand;
    }

    /**
     * 加载未删配置，不存在则抛业务异常。
     *
     * @param id 主键
     * @return 配置实体
     */
    private ChargeDiscountConfig requireConfig(Long id) {
        return repository.findByIdAndIsDeletedFalse(id)
            .orElseThrow(() -> new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_NOT_FOUND, "收费折扣配置不存在"));
    }

    /**
     * 同套餐下已有 ACTIVE 行时，方案必须一致（excludeId 用于启用自身时排除）。
     *
     * @param packageName 套餐名
     * @param schemeEnum  本行方案
     * @param excludeId   排除主键；可空
     */
    private void assertPackageSchemeConsistent(String packageName, String schemeEnum, Long excludeId) {
        String active = ChargeDiscountConfigStatus.ACTIVE.getCode();
        List<ChargeDiscountConfig> siblings =
            repository.findByPackageNameAndStatusEnumAndIsDeletedFalse(packageName, active);
        for (ChargeDiscountConfig sibling : siblings) {
            // 启用自身时跳过本行
            if (excludeId != null && excludeId.equals(sibling.getId())) {
                continue;
            }
            // 同名套餐不允许混用多种方案
            if (!schemeEnum.equals(sibling.getSchemeEnum())) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                    "同套餐下有效配置的方案必须一致");
            }
        }
    }

    /**
     * 创建时 ACTIVE 唯一键校验。
     *
     * @param entity 待插入实体
     */
    private void assertUniqueActiveOnCreate(ChargeDiscountConfig entity) {
        String active = ChargeDiscountConfigStatus.ACTIVE.getCode();
        // 大类行：唯一键 (package_name, product_table, category_code)
        if (entity.isCategoryRow()) {
            if (repository.existsByPackageNameAndProductTableAndCategoryCodeAndProductIdIsNullAndStatusEnumAndIsDeletedFalse(
                entity.getPackageName(), entity.getProductTable(), entity.getCategoryCode(), active)) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_IDENTITY_CONFLICT,
                    "该套餐下此大类折扣配置已存在");
            }
            return;
        }
        // 单项行：唯一键 (package_name, product_table, product_id)
        if (repository.existsByPackageNameAndProductTableAndProductIdAndCategoryCodeIsNullAndStatusEnumAndIsDeletedFalse(
            entity.getPackageName(), entity.getProductTable(), entity.getProductId(), active)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_IDENTITY_CONFLICT,
                "该套餐下此单项折扣配置已存在");
        }
    }

    /**
     * 启用时 ACTIVE 唯一键校验（排除自身尚未切 ACTIVE 前的探测：自身当前为 INACTIVE，exists 不含自身）。
     *
     * @param entity 待启用实体
     */
    private void assertUniqueActiveOnEnable(ChargeDiscountConfig entity) {
        this.assertUniqueActiveOnCreate(entity);
    }
}
