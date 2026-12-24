/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.chargediscountconfig.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.application.basic.chargediscountconfig.dto.ChargeDiscountConfigDto;
import com.zxplat.application.basic.chargediscountconfig.dto.ChargeDiscountConfigPageInitDto;
import com.zxplat.application.basic.chargediscountconfig.dto.ChargeDiscountPackageDetailDto;
import com.zxplat.application.basic.chargediscountconfig.dto.DiscountCatalogOptionDto;
import com.zxplat.application.basic.chargediscountconfig.mapper.ChargeDiscountConfigMapper;
import com.zxplat.application.basic.chargediscountconfig.request.ChangeChargeDiscountConfigStatusRequest;
import com.zxplat.application.basic.chargediscountconfig.request.ChargeDiscountPackageScopeRequest;
import com.zxplat.application.basic.chargediscountconfig.request.CreateChargeDiscountConfigRequest;
import com.zxplat.application.basic.chargediscountconfig.request.DeactivateChargeDiscountPackageRequest;
import com.zxplat.application.basic.chargediscountconfig.request.DeleteChargeDiscountConfigRequest;
import com.zxplat.application.basic.chargediscountconfig.request.GetChargeDiscountPackageRequest;
import com.zxplat.application.basic.chargediscountconfig.request.ModifyChargeDiscountConfigRequest;
import com.zxplat.application.basic.chargediscountconfig.request.PageChargeDiscountConfigsRequest;
import com.zxplat.application.basic.chargediscountconfig.request.SaveChargeDiscountPackageRequest;
import com.zxplat.application.basic.chargediscountconfig.request.SearchDiscountCatalogOptionsRequest;
import com.zxplat.application.basic.chargediscountconfig.response.CreateChargeDiscountConfigResponse;
import com.zxplat.application.basic.chargediscountconfig.response.SaveChargeDiscountPackageResponse;
import com.zxplat.domain.custom.chargediscountconfig.command.ChargeDiscountPackageScopeCommand;
import com.zxplat.domain.custom.chargediscountconfig.command.SaveChargeDiscountPackageCommand;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.domain.administration.devicedefinition.entity.DeviceDefinition;
import com.zxplat.domain.administration.devicedefinition.service.DeviceDefinitionQueryService;
import com.zxplat.domain.custom.chargediscountconfig.command.ChangeChargeDiscountConfigStatusCommand;
import com.zxplat.domain.custom.chargediscountconfig.queries.ChargeDiscountConfigPageQuery;
import com.zxplat.domain.custom.chargediscountconfig.queries.model.ChargeDiscountConfigQueryModel;
import com.zxplat.domain.custom.chargediscountconfig.service.ChargeDiscountConfigDomainService;
import com.zxplat.domain.custom.chargediscountconfig.service.ChargeDiscountConfigQueryService;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.queries.MedicationDefinitionCatalogPageQuery;
import com.zxplat.domain.medication.medicationdefinition.queries.model.MedicationDefinitionPageQueryModel;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.domain.share.constants.AggregateTypeConstants;
import com.zxplat.domain.share.constants.ChargeDiscountConfigConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.enums.ChargeDiscountConfigStatus;
import com.zxplat.domain.share.enums.ChargeDiscountScheme;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.framework.core.infrastructure.sequence.BusinessSequenceService;
import org.springframework.jdbc.core.JdbcTemplate;
import com.zxplat.domain.workflow.activitydefinition.entity.ActivityDefinition;
import com.zxplat.domain.workflow.activitydefinition.queries.ActivityDefinitionPageQuery;
import com.zxplat.domain.workflow.activitydefinition.queries.model.ActivityDefinitionPageQueryModel;
import com.zxplat.domain.workflow.activitydefinition.service.ActivityDefinitionQueryService;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 基础配置「收费折扣配置」应用服务（AS-BAS-CFG-002）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>{@link ChargeDiscountConfigQueryService}：分页/详情读侧（仅本聚合）</li>
 *   <li>{@link ChargeDiscountConfigDomainService}：创建/修改/启停/软删写侧</li>
 *   <li>三大目录 QueryService + {@link TerminologyOptionLoader}：目录存在性 Gate 与选品/大类检索</li>
 *   <li>{@link PageWindowGate} / {@link CurrentPractitionerResolver}：分页与写路径操作人门控</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar → POST /api/app/chargeDiscountConfig/{methodName}}；不另写 RestController。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChargeDiscountConfigAppService {

    /** 收费折扣配置读侧。 */
    private final ChargeDiscountConfigQueryService chargeDiscountConfigQueryService;
    /** 收费折扣配置写侧。 */
    private final ChargeDiscountConfigDomainService chargeDiscountConfigDomainService;
    /** 请求/读模型与 DTO、命令映射。 */
    private final ChargeDiscountConfigMapper chargeDiscountConfigMapper;
    /** 药品目录读侧（单项存在性与选品）。 */
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;
    /** 诊疗目录读侧（单项存在性与选品）。 */
    private final ActivityDefinitionQueryService activityDefinitionQueryService;
    /** 耗材目录读侧（单项存在性与选品）。 */
    private final DeviceDefinitionQueryService deviceDefinitionQueryService;
    /** 术语大类下拉与码→名映射。 */
    private final TerminologyOptionLoader terminologyOptionLoader;
    /** 分页窗口门控（B.10.11）。 */
    private final PageWindowGate pageWindowGate;
    /** 写路径操作人门控（B.6.5）。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;
    /** 套餐 busNo 序号（前缀 {@link AggregateTypeConstants#CHARGE_DISCOUNT_CONFIG}）。 */
    private final BusinessSequenceService businessSequenceService;
    /** 目录包装单价（SALE）批量解析。 */
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;
    /** 发号前对齐库内已有 CDC 最大后缀。 */
    private final JdbcTemplate jdbcTemplate;

    /**
     * 加载配置页初始化数据（IF-CDC-01）：三大目录表、状态、套餐方案下拉。
     *
     * @return 初始化 DTO
     */
    public ChargeDiscountConfigPageInitDto loadChargeDiscountConfigPageInit() {
        // Gate：只读初始化，不写库
        // Asm：组装三大目录 / 状态 / 方案 Option
        ChargeDiscountConfigPageInitDto dto = new ChargeDiscountConfigPageInitDto();
        dto.setProductTableOptions(this.buildProductTableOptions());
        dto.setStatusOptions(EnumUtil.toOptions(ChargeDiscountConfigStatus.class));
        dto.setSchemeOptions(EnumUtil.toOptions(ChargeDiscountScheme.class));
        return dto;
    }

    /**
     * 分页查询收费折扣配置（IF-CDC-02），并 enrich 目录名与状态文案。
     *
     * @param request 筛选与分页；pageNo/pageSize 必填
     * @return 分页 DTO
     */
    public PagedResult<ChargeDiscountConfigDto> pageChargeDiscountConfigs(PageChargeDiscountConfigsRequest request) {
        // Gate：分页窗口必填且 ≥1，避免非法页参打库
        pageWindowGate.requirePositivePageWindow(
            request,
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "分页查询失败：pageNo/pageSize 须为正整数");
        // Pre：装配领域分页条件并读侧查询
        ChargeDiscountConfigPageQuery pageQuery = new ChargeDiscountConfigPageQuery();
        pageQuery.setPageNo(request.getPageNo());
        pageQuery.setPageSize(request.getPageSize());
        pageQuery.setPackageName(trimToNull(request.getPackageName()));
        pageQuery.setSchemeEnum(trimToNull(request.getSchemeEnum()));
        pageQuery.setProductTable(trimToNull(request.getProductTable()));
        pageQuery.setStatusEnum(trimToNull(request.getStatusEnum()));
        pageQuery.setKeyword(trimToNull(request.getKeyword()));
        Page<ChargeDiscountConfigQueryModel> page =
            chargeDiscountConfigQueryService.pageChargeDiscountConfigs(pageQuery);
        // Asm：投影 DTO 并补目录/状态展示名
        List<ChargeDiscountConfigDto> rows = new ArrayList<>();
        for (ChargeDiscountConfigQueryModel model : page.getContent()) {
            ChargeDiscountConfigDto dto = chargeDiscountConfigMapper.toDto(model);
            if (dto != null) {
                rows.add(dto);
            }
        }
        this.enrichConfigRows(rows);
        return PagedResultBuilder.build(new PagedResult<>(), rows, page);
    }

    /**
     * 新增收费折扣配置（IF-CDC-03）：套餐 + 方案 + 大类/单项命中键。
     *
     * @param request 创建请求
     * @return 新行主键
     */
    public CreateChargeDiscountConfigResponse createChargeDiscountConfig(CreateChargeDiscountConfigRequest request) {
        // Gate：请求体非空
        if (request == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "新增失败：请求体不能为空");
        }
        // Gate：套餐/方案/命中键/值域
        this.assertCreateOrModifyShape(
            request.getPackageName(),
            request.getSchemeEnum(),
            request.getProductTable(),
            request.getCategoryCode(),
            request.getProductId(),
            request.getDiscountRate(),
            request.getDiscountAmount(),
            "新增");
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "请先登录后再新增收费折扣配置");
        // Pre：目录大类或产品定义须存在，防止悬空引用；无编号则生成 CDC 序号
        this.assertCatalogExists(request.getProductTable(), request.getCategoryCode(), request.getProductId());
        if (StringUtils.isEmpty(request.getBusNo())) {
            request.setBusNo(this.nextChargeDiscountBusNo());
        }
        // Cmd：领域创建（唯一键与不变式二次校验）
        Long id = chargeDiscountConfigDomainService.createChargeDiscountConfig(
            chargeDiscountConfigMapper.toCreateCommand(request, operatorId));
        log.info("Created charge discount config: {}", id);
        // Asm：仅回传主键
        CreateChargeDiscountConfigResponse response = new CreateChargeDiscountConfigResponse();
        response.setId(id);
        return response;
    }

    /**
     * 修改收费折扣配置（IF-CDC-04）：停用旧行后新建，返回新主键。
     *
     * @param request 修改请求（含旧 id）
     * @return 新行主键
     */
    public CreateChargeDiscountConfigResponse modifyChargeDiscountConfig(ModifyChargeDiscountConfigRequest request) {
        // Gate：主键、套餐/方案/命中键与值域
        if (request == null || request.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "修改失败：配置主键不能为空");
        }
        this.assertCreateOrModifyShape(
            request.getPackageName(),
            request.getSchemeEnum(),
            request.getProductTable(),
            request.getCategoryCode(),
            request.getProductId(),
            request.getDiscountRate(),
            request.getDiscountAmount(),
            "修改");
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "请先登录后再修改收费折扣配置");
        // Pre：旧行须存在；目录键须可解析；编号默认沿用旧行
        ChargeDiscountConfigQueryModel oldRow =
            chargeDiscountConfigQueryService.getChargeDiscountConfig(request.getId());
        this.assertCatalogExists(request.getProductTable(), request.getCategoryCode(), request.getProductId());
        if (StringUtils.isEmpty(request.getBusNo())) {
            request.setBusNo(oldRow.getBusNo());
        }
        // Cmd：领域停用旧行并新建
        Long newId = chargeDiscountConfigDomainService.modifyChargeDiscountConfig(
            chargeDiscountConfigMapper.toModifyCommand(request, operatorId));
        log.info("Modified charge discount config: oldId={}, newId={}", request.getId(), newId);
        // Asm：回传新主键，前端刷新列表
        CreateChargeDiscountConfigResponse response = new CreateChargeDiscountConfigResponse();
        response.setId(newId);
        return response;
    }

    /**
     * 整包保存折扣套餐（IF-CDC-08）：一套餐名/方案 + 多选大类/单项；编辑时停用同名 ACTIVE 后重建。
     *
     * @param request 整包请求
     * @return 新建行主键列表
     */
    public SaveChargeDiscountPackageResponse saveChargeDiscountPackage(SaveChargeDiscountPackageRequest request) {
        // Gate：请求与范围
        if (request == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "整包保存失败：请求体不能为空");
        }
        if (request.getScopes() == null || request.getScopes().isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "整包保存失败：请至少勾选一个大类或单项");
        }
        // Gate：套餐头与方案值域（命中键在循环内逐条校验）
        this.assertPackageHeader(
            request.getPackageName(),
            request.getSchemeEnum(),
            request.getDiscountRate(),
            request.getDiscountAmount(),
            "整包保存");
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "请先登录后再保存折扣套餐");

        // Pre：逐条校验目录存在性
        List<ChargeDiscountPackageScopeCommand> scopeCommands = new ArrayList<>();
        for (ChargeDiscountPackageScopeRequest scope : request.getScopes()) {
            if (scope == null) {
                continue;
            }
            this.assertCreateOrModifyShape(
                request.getPackageName(),
                request.getSchemeEnum(),
                scope.getProductTable(),
                scope.getCategoryCode(),
                scope.getProductId(),
                request.getDiscountRate(),
                request.getDiscountAmount(),
                "整包保存");
            this.assertCatalogExists(scope.getProductTable(), scope.getCategoryCode(), scope.getProductId());
            ChargeDiscountPackageScopeCommand scopeCmd = new ChargeDiscountPackageScopeCommand();
            scopeCmd.setProductTable(scope.getProductTable());
            scopeCmd.setCategoryCode(scope.getCategoryCode());
            scopeCmd.setProductId(scope.getProductId());
            scopeCommands.add(scopeCmd);
        }
        if (scopeCommands.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "整包保存失败：请至少勾选一个大类或单项");
        }

        // Pre：编辑带旧号仅用于停用；新建行一律发新号（禁止沿用）
        boolean replace = Boolean.TRUE.equals(request.getReplaceExisting());
        String previousBusNo = trimToNull(request.getBusNo());
        if (replace && previousBusNo == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "编辑套餐失败：缺少原套餐编号");
        }
        String newBusNo = this.nextChargeDiscountBusNo();
        // Cmd：领域按旧号停用（可选）+ 以新号批量新建
        SaveChargeDiscountPackageCommand command = new SaveChargeDiscountPackageCommand();
        command.setBusNo(newBusNo);
        command.setPreviousBusNo(previousBusNo);
        command.setPackageName(request.getPackageName());
        command.setSchemeEnum(request.getSchemeEnum());
        command.setDiscountRate(request.getDiscountRate());
        command.setDiscountAmount(request.getDiscountAmount());
        command.setRemark(request.getRemark());
        command.setOrgId(request.getOrgId());
        command.setOperatorId(operatorId);
        command.setReplaceExisting(request.getReplaceExisting());
        command.setScopes(scopeCommands);
        List<Long> ids = chargeDiscountConfigDomainService.saveChargeDiscountPackage(command);
        log.info(
            "Saved charge discount package: name={}, newBusNo={}, previousBusNo={}, lines={}",
            request.getPackageName(),
            newBusNo,
            previousBusNo,
            ids.size());

        // Asm：回传主键列表、套餐名与新编号
        SaveChargeDiscountPackageResponse response = new SaveChargeDiscountPackageResponse();
        response.setIds(ids);
        response.setPackageName(trimToNull(request.getPackageName()));
        response.setBusNo(newBusNo);
        return response;
    }

    /**
     * 按套餐编号加载整包详情（IF-CDC-09），供编辑回填多选勾选。
     *
     * @param request 套餐 busNo 与可选状态
     * @return 整包详情（含明细行）
     */
    public ChargeDiscountPackageDetailDto getChargeDiscountPackage(GetChargeDiscountPackageRequest request) {
        // Gate：编号必填
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "查询套餐失败：套餐编号不能为空");
        }
        String statusEnum = trimToNull(request.getStatusEnum());
        // Pre：默认只拉 ACTIVE，避免历史停用行干扰勾选回填
        if (statusEnum == null) {
            statusEnum = ChargeDiscountConfigStatus.ACTIVE.getCode();
        }
        List<ChargeDiscountConfigQueryModel> models =
            chargeDiscountConfigQueryService.listByBusNo(request.getBusNo().trim(), statusEnum);
        if (models.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_NOT_FOUND, "套餐不存在或没有对应状态的配置行");
        }
        // Asm：投影明细并聚合头信息
        List<ChargeDiscountConfigDto> lines = new ArrayList<>();
        for (ChargeDiscountConfigQueryModel model : models) {
            ChargeDiscountConfigDto dto = chargeDiscountConfigMapper.toDto(model);
            if (dto != null) {
                lines.add(dto);
            }
        }
        this.enrichConfigRows(lines);
        return this.buildPackageDetail(lines);
    }

    /**
     * 分页查询折扣套餐（IF-CDC-10）：按 busNo 聚合多行范围为一条列表记录。
     *
     * @param request 筛选与分页
     * @return 套餐分页
     */
    public PagedResult<ChargeDiscountPackageDetailDto> pageChargeDiscountPackages(
        PageChargeDiscountConfigsRequest request
    ) {
        // Gate：分页窗口
        pageWindowGate.requirePositivePageWindow(
            request,
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "分页查询套餐失败：pageNo/pageSize 须为正整数");
        // Pre：先拉足够多行再内存按编号聚合（配置量可控）
        ChargeDiscountConfigPageQuery pageQuery = new ChargeDiscountConfigPageQuery();
        pageQuery.setPageNo(1);
        pageQuery.setPageSize(500);
        pageQuery.setPackageName(trimToNull(request.getPackageName()));
        pageQuery.setSchemeEnum(trimToNull(request.getSchemeEnum()));
        pageQuery.setProductTable(trimToNull(request.getProductTable()));
        pageQuery.setStatusEnum(trimToNull(request.getStatusEnum()));
        pageQuery.setKeyword(trimToNull(request.getKeyword()));
        Page<ChargeDiscountConfigQueryModel> page =
            chargeDiscountConfigQueryService.pageChargeDiscountConfigs(pageQuery);
        List<ChargeDiscountConfigDto> allLines = new ArrayList<>();
        for (ChargeDiscountConfigQueryModel model : page.getContent()) {
            ChargeDiscountConfigDto dto = chargeDiscountConfigMapper.toDto(model);
            if (dto != null) {
                allLines.add(dto);
            }
        }
        this.enrichConfigRows(allLines);

        // Asm：按 busNo 分组（改名后旧名 INACTIVE 与新名 ACTIVE 共号，只出一行）
        Map<String, List<ChargeDiscountConfigDto>> grouped = new HashMap<>();
        for (ChargeDiscountConfigDto line : allLines) {
            String busNo = line.getBusNo();
            if (StringUtils.isEmpty(busNo)) {
                continue;
            }
            List<ChargeDiscountConfigDto> bucket = grouped.get(busNo);
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(busNo, bucket);
            }
            bucket.add(line);
        }
        List<ChargeDiscountPackageDetailDto> packages = new ArrayList<>();
        for (List<ChargeDiscountConfigDto> bucket : grouped.values()) {
            packages.add(this.buildPackageDetail(bucket));
        }
        return PagedResultBuilder.buildFromFullList(
            new PagedResult<>(), packages, request.getPageNo(), request.getPageSize());
    }

    /**
     * 停用整包（IF-CDC-11）：按编号将该包全部 ACTIVE 行置为 INACTIVE。
     *
     * @param request 套餐 busNo
     */
    public void deactivateChargeDiscountPackage(DeactivateChargeDiscountPackageRequest request) {
        // Gate：编号与登录
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "停用套餐失败：套餐编号不能为空");
        }
        currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "请先登录后再停用折扣套餐");
        // Cmd：领域按编号停用整包 ACTIVE 行
        String busNo = request.getBusNo().trim();
        chargeDiscountConfigDomainService.deactivateChargeDiscountPackage(busNo);
        log.info("Deactivated charge discount package busNo={}", busNo);
    }

    /**
     * 启停收费折扣配置（IF-CDC-05），影响 ACTIVE 配置计数（从而决定折扣相关显隐）。
     *
     * @param request 含 id 与目标 statusEnum
     */
    public void changeChargeDiscountConfigStatus(ChangeChargeDiscountConfigStatusRequest request) {
        // Gate：主键与目标状态非空
        if (request == null || request.getId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "启停失败：配置主键不能为空");
        }
        if (StringUtils.isEmpty(request.getStatusEnum())) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_STATUS,
                "启停失败：目标状态不能为空");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "请先登录后再启停收费折扣配置");
        // Cmd：领域启停（校验 ACTIVE/INACTIVE）
        ChangeChargeDiscountConfigStatusCommand command = new ChangeChargeDiscountConfigStatusCommand();
        command.setId(request.getId());
        command.setStatusEnum(request.getStatusEnum().trim());
        command.setOperatorId(operatorId);
        chargeDiscountConfigDomainService.changeChargeDiscountConfigStatus(command);
        log.info("Changed charge discount config status: id={}, status={}",
            request.getId(), request.getStatusEnum());
    }

    /**
     * 软删收费折扣配置（IF-CDC-06）：配置页不提供删除，统一拒绝。
     *
     * @param request 含 id（仅用于审计日志）
     */
    public void deleteChargeDiscountConfig(DeleteChargeDiscountConfigRequest request) {
        // Gate：业务不允许删除，请停用后保留历史；编辑走停用+新增
        if (request != null && request.getId() != null) {
            log.warn("Rejected delete charge discount config id={}", request.getId());
        }
        throw new BusinessException(
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "不支持删除折扣配置，请停用后保留；编辑请使用停用后新增");
    }

    /**
     * 检索可选大类或目录项目（IF-CDC-07），供配置页选键。
     *
     * @param request 含 productTable、searchMode、keyword、分页
     * @return 选项分页
     */
    public PagedResult<DiscountCatalogOptionDto> searchDiscountCatalogOptions(
        SearchDiscountCatalogOptionsRequest request
    ) {
        // Gate：分页、表名、检索模式
        pageWindowGate.requirePositivePageWindow(
            request,
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "选品检索失败：pageNo/pageSize 须为正整数");
        if (request == null || StringUtils.isEmpty(request.getProductTable())) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "选品检索失败：产品表名不能为空");
        }
        String productTable = request.getProductTable().trim();
        this.assertAllowedProductTable(productTable);
        String searchMode = trimToNull(request.getSearchMode());
        if (searchMode == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "选品检索失败：searchMode 不能为空");
        }
        // Pre：按模式委托术语大类或三大目录分页
        if (ChargeDiscountConfigConstants.SEARCH_MODE_CATEGORY.equals(searchMode)) {
            return this.searchCategoryOptions(productTable, trimToNull(request.getKeyword()),
                request.getPageNo(), request.getPageSize());
        }
        if (ChargeDiscountConfigConstants.SEARCH_MODE_ITEM.equals(searchMode)) {
            return this.searchItemOptions(productTable, trimToNull(request.getKeyword()),
                request.getPageNo(), request.getPageSize());
        }
        // Gate：未知模式拒绝，避免误查全库
        throw new BusinessException(
            ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
            "选品检索失败：searchMode 仅允许 CATEGORY 或 ITEM");
    }

    /**
     * 生成折扣套餐业务编号：{@code CDC} + 8 位序号（与药品 MD/诊疗等目录 busNo 同口径，不用年月日）。
     *
     * @return 新 busNo，如 {@code CDC00000001}
     */
    private String nextChargeDiscountBusNo() {
        this.syncChargeDiscountBusNoSequence();
        return businessSequenceService.getSeq(AggregateTypeConstants.CHARGE_DISCOUNT_CONFIG);
    }

    /**
     * 将 CDC 序号抬到库内已有最大后缀，避免与存量编号撞号。
     */
    private void syncChargeDiscountBusNoSequence() {
        Long maxSuffix = jdbcTemplate.query(
            "SELECT MAX(CAST(substring(bus_no FROM '[0-9]+$') AS BIGINT)) "
                + "FROM cus_charge_discount_config "
                + "WHERE NOT is_deleted AND bus_no ~ '^CDC[0-9]+$'",
            rs -> {
                if (rs.next()) {
                    return rs.getObject(1, Long.class);
                }
                return null;
            });
        // 库内无合法 CDC 编号则从 1 起发号，无需抬升
        if (maxSuffix == null || maxSuffix.longValue() <= 0L) {
            return;
        }
        businessSequenceService.ensureAtLeast(
            AggregateTypeConstants.CHARGE_DISCOUNT_CONFIG, maxSuffix.longValue());
    }

    /**
     * 整包头校验：套餐名、方案与固定类值域（不含命中键）。
     *
     * @param packageName    套餐名
     * @param schemeEnum     方案
     * @param discountRate   折扣率
     * @param discountAmount 优惠金额
     * @param actionLabel    动作文案
     */
    private void assertPackageHeader(
        String packageName,
        String schemeEnum,
        BigDecimal discountRate,
        BigDecimal discountAmount,
        String actionLabel
    ) {
        if (StringUtils.isEmpty(packageName)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                actionLabel + "失败：套餐名称不能为空");
        }
        if (StringUtils.isEmpty(schemeEnum)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                actionLabel + "失败：套餐方案不能为空");
        }
        ChargeDiscountScheme scheme = ChargeDiscountScheme.fromCode(schemeEnum.trim());
        if (scheme == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                actionLabel + "失败：套餐方案仅允许固定折扣/自由折扣/固定金额/自由金额");
        }
        this.assertSchemeValues(scheme, discountRate, discountAmount, actionLabel);
    }

    /**
     * 将同编号明细行聚合成列表/详情 DTO；展示优先 ACTIVE（改名后旧名停用行不抢头）。
     *
     * @param lines 已 enrich 的同 busNo 明细；不可空
     * @return 聚合 DTO
     */
    private ChargeDiscountPackageDetailDto buildPackageDetail(List<ChargeDiscountConfigDto> lines) {
        // Pre：有有效行则只展示有效版本，避免改名历史导致一名一号多行错觉
        List<ChargeDiscountConfigDto> displayLines = new ArrayList<>();
        for (ChargeDiscountConfigDto line : lines) {
            if (ChargeDiscountConfigStatus.ACTIVE.getCode().equals(line.getStatusEnum())) {
                displayLines.add(line);
            }
        }
        if (displayLines.isEmpty()) {
            displayLines = lines;
        }

        ChargeDiscountPackageDetailDto detail = new ChargeDiscountPackageDetailDto();
        ChargeDiscountConfigDto first = displayLines.get(0);
        detail.setPackageName(first.getPackageName());
        detail.setBusNo(first.getBusNo());
        detail.setPackageId(first.getId());
        detail.setSchemeEnum(first.getSchemeEnum());
        detail.setSchemeEnumText(first.getSchemeEnumText());
        detail.setDiscountRate(first.getDiscountRate());
        detail.setDiscountAmount(first.getDiscountAmount());
        detail.setStatusEnum(first.getStatusEnum());
        detail.setStatusEnumText(first.getStatusEnumText());
        detail.setRemark(first.getRemark());
        detail.setLineCount(Integer.valueOf(displayLines.size()));
        detail.setLines(displayLines);

        // 范围摘要：仅用展示行（有效优先）拼目录名/大类或项目名
        List<String> parts = new ArrayList<>();
        for (ChargeDiscountConfigDto line : displayLines) {
            String tableName = line.getProductTableName();
            if (StringUtils.isEmpty(tableName)) {
                tableName = line.getProductTable();
            }
            String scopeName = line.getCategoryName();
            if (StringUtils.isEmpty(scopeName)) {
                scopeName = line.getCategoryCode();
            }
            if (StringUtils.isEmpty(scopeName)) {
                scopeName = line.getProductName();
            }
            if (StringUtils.isEmpty(scopeName) && line.getProductId() != null) {
                scopeName = String.valueOf(line.getProductId());
            }
            if (StringUtils.isEmpty(scopeName)) {
                continue;
            }
            parts.add(tableName + "/" + scopeName);
        }
        detail.setScopeSummary(String.join("、", parts));
        return detail;
    }

    /**
     * 创建/修改共用：套餐名、方案、行形态互斥、表名白名单、折率/金额与方案匹配。
     *
     * @param packageName    套餐名
     * @param schemeEnum     方案 code
     * @param productTable   产品表
     * @param categoryCode   大类码
     * @param productId      产品 id
     * @param discountRate   折扣率
     * @param discountAmount 优惠金额
     * @param actionLabel    动作文案（新增/修改）
     */
    private void assertCreateOrModifyShape(
        String packageName,
        String schemeEnum,
        String productTable,
        String categoryCode,
        Long productId,
        BigDecimal discountRate,
        BigDecimal discountAmount,
        String actionLabel
    ) {
        // 套餐名必填，否则收款无法选方案
        if (StringUtils.isEmpty(packageName)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                actionLabel + "失败：套餐名称不能为空");
        }
        // 方案必填且可解析
        if (StringUtils.isEmpty(schemeEnum)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                actionLabel + "失败：套餐方案不能为空");
        }
        ChargeDiscountScheme scheme = ChargeDiscountScheme.fromCode(schemeEnum.trim());
        if (scheme == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                actionLabel + "失败：套餐方案仅允许固定折扣/自由折扣/固定金额/自由金额");
        }
        this.assertAllowedProductTable(productTable);
        boolean hasCategory = !StringUtils.isEmpty(categoryCode);
        boolean hasProduct = productId != null;
        // 同填或同空均非法（BR-CDC-001）
        if (hasCategory == hasProduct) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                actionLabel + "失败：大类编码与产品主键须恰好其一非空");
        }
        // 按方案校验折率/金额：固定类必填，自由类必须空
        this.assertSchemeValues(scheme, discountRate, discountAmount, actionLabel);
    }

    /**
     * 按套餐方案校验折扣率与优惠金额是否匹配。
     *
     * @param scheme         方案枚举
     * @param discountRate   折扣率
     * @param discountAmount 优惠金额
     * @param actionLabel    动作文案
     */
    private void assertSchemeValues(
        ChargeDiscountScheme scheme,
        BigDecimal discountRate,
        BigDecimal discountAmount,
        String actionLabel
    ) {
        // 固定折扣：折率必填 (0,1]，金额必须空
        if (scheme.requiresDiscountRate()) {
            if (discountRate == null
                || discountRate.compareTo(BigDecimal.ZERO) <= 0
                || discountRate.compareTo(BigDecimal.ONE) > 0) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                    actionLabel + "失败：固定折扣须填写属于 (0,1] 的折扣率");
            }
            if (discountAmount != null) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                    actionLabel + "失败：固定折扣不得填写优惠金额");
            }
            return;
        }
        // 固定金额：金额必填 &gt;0，折率必须空
        if (scheme.requiresDiscountAmount()) {
            if (discountAmount == null || discountAmount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                    actionLabel + "失败：固定金额须填写大于 0 的优惠金额");
            }
            if (discountRate != null) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                    actionLabel + "失败：固定金额不得填写折扣率");
            }
            return;
        }
        // 自由折扣/自由金额：两值都必须空，留给款员
        if (discountRate != null || discountAmount != null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                actionLabel + "失败：自由方案不得预填折扣率或优惠金额");
        }
    }

    /**
     * 断言产品表属于三大目录白名单（BR-CDC-002）。
     *
     * @param productTable 产品表名
     */
    private void assertAllowedProductTable(String productTable) {
        if (StringUtils.isEmpty(productTable)) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "产品表名不能为空");
        }
        if (!ChargeDiscountConfigConstants.ALLOWED_PRODUCT_TABLES.contains(productTable.trim())) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "产品表名必须是药品/诊疗/耗材三大目录之一");
        }
    }

    /**
     * 目录存在性：大类码须在对应术语体系；单项须能加载产品定义（EX-CDC-005）。
     *
     * @param productTable 产品表
     * @param categoryCode 大类码（大类行）
     * @param productId    产品 id（单项行）
     */
    private void assertCatalogExists(String productTable, String categoryCode, Long productId) {
        String table = productTable.trim();
        // 大类行：术语码须存在
        if (!StringUtils.isEmpty(categoryCode)) {
            Map<String, String> labelMap = this.categoryLabelMapForTable(table);
            if (!labelMap.containsKey(categoryCode.trim())) {
                throw new BusinessException(
                    ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_CATALOG_NOT_FOUND,
                    "大类编码不存在或不属于当前目录");
            }
            return;
        }
        // 单项行：产品定义须存在
        if (productId == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_INVALID_ARGUMENT,
                "产品主键不能为空");
        }
        boolean found = this.productExists(table, productId);
        if (!found) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_DISCOUNT_CONFIG_CATALOG_NOT_FOUND,
                "目录项目不存在或已删除");
        }
    }

    /**
     * 按表判断产品定义是否存在。
     *
     * @param productTable 产品表
     * @param productId    产品主键
     * @return true 表示存在
     */
    private boolean productExists(String productTable, Long productId) {
        if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(productTable)) {
            Optional<MedicationDefinition> med =
                medicationDefinitionQueryService.findOptionalMedicationDefinitionEntityById(productId);
            return med.isPresent();
        }
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(productTable)) {
            Optional<ActivityDefinition> act =
                activityDefinitionQueryService.findOptionalActivityDefinitionEntityById(productId);
            return act.isPresent();
        }
        if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(productTable)) {
            DeviceDefinition device = deviceDefinitionQueryService.getDeviceDefinition(productId);
            return device != null;
        }
        return false;
    }

    /**
     * 为列表行补产品表名、大类名、产品名与状态文案。
     *
     * @param rows 已投影的 DTO 列表
     */
    private void enrichConfigRows(List<ChargeDiscountConfigDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Map<String, String> medCategoryLabels =
            terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.MEDICATION_CATEGORY_CODE);
        Map<String, String> actCategoryLabels =
            terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.ACTIVITY_CATEGORY_CODE);
        Map<String, String> deviceCategoryLabels =
            terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.DEVICE_CATEGORY_CODE);

        Set<Long> medIds = new HashSet<>();
        Set<Long> actIds = new HashSet<>();
        Set<Long> deviceIds = new HashSet<>();
        for (ChargeDiscountConfigDto row : rows) {
            if (row.getProductId() == null || StringUtils.isEmpty(row.getProductTable())) {
                continue;
            }
            if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(row.getProductTable())) {
                medIds.add(row.getProductId());
            } else if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(row.getProductTable())) {
                actIds.add(row.getProductId());
            } else if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(row.getProductTable())) {
                deviceIds.add(row.getProductId());
            }
        }
        Map<Long, String> medNames = this.loadMedicationNames(medIds);
        Map<Long, String> actNames = this.loadActivityNames(actIds);
        Map<Long, String> deviceNames = this.loadDeviceNames(deviceIds);

        for (ChargeDiscountConfigDto row : rows) {
            row.setProductTableName(this.resolveProductTableName(row.getProductTable()));
            // 大类名：按表取对应术语映射
            if (!StringUtils.isEmpty(row.getCategoryCode())) {
                Map<String, String> labels = this.pickCategoryLabels(
                    row.getProductTable(), medCategoryLabels, actCategoryLabels, deviceCategoryLabels);
                row.setCategoryName(labels.get(row.getCategoryCode()));
            }
            // 产品名：按表从批量 Map 取
            if (row.getProductId() != null) {
                if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(row.getProductTable())) {
                    row.setProductName(medNames.get(row.getProductId()));
                } else if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(row.getProductTable())) {
                    row.setProductName(actNames.get(row.getProductId()));
                } else if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(row.getProductTable())) {
                    row.setProductName(deviceNames.get(row.getProductId()));
                }
            }
            // 状态展示：枚举 display
            ChargeDiscountConfigStatus status =
                EnumUtil.fromCode(ChargeDiscountConfigStatus.class, row.getStatusEnum());
            if (status != null) {
                row.setStatusEnumText(status.getDisplay());
            }
            // 方案展示：枚举 display
            ChargeDiscountScheme scheme =
                EnumUtil.fromCode(ChargeDiscountScheme.class, row.getSchemeEnum());
            if (scheme != null) {
                row.setSchemeEnumText(scheme.getDisplay());
            }
        }
    }

    /**
     * 按产品表挑选大类术语映射。
     *
     * @param productTable         产品表
     * @param medCategoryLabels    药品分类
     * @param actCategoryLabels    诊疗分类
     * @param deviceCategoryLabels 耗材分类
     * @return 对应映射；未知表返回空 Map
     */
    private Map<String, String> pickCategoryLabels(
        String productTable,
        Map<String, String> medCategoryLabels,
        Map<String, String> actCategoryLabels,
        Map<String, String> deviceCategoryLabels
    ) {
        if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(productTable)) {
            return medCategoryLabels;
        }
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(productTable)) {
            return actCategoryLabels;
        }
        if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(productTable)) {
            return deviceCategoryLabels;
        }
        return Map.of();
    }

    /**
     * 按产品表加载大类术语码→名映射（Gate 与检索共用）。
     *
     * @param productTable 产品表
     * @return 映射
     */
    private Map<String, String> categoryLabelMapForTable(String productTable) {
        if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(productTable)) {
            return terminologyOptionLoader.buildLabelMap(
                TerminologyCodeSystemNameConstants.MEDICATION_CATEGORY_CODE);
        }
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(productTable)) {
            return terminologyOptionLoader.buildLabelMap(
                TerminologyCodeSystemNameConstants.ACTIVITY_CATEGORY_CODE);
        }
        if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(productTable)) {
            return terminologyOptionLoader.buildLabelMap(
                TerminologyCodeSystemNameConstants.DEVICE_CATEGORY_CODE);
        }
        return Map.of();
    }

    /**
     * 批量加载药品名称。
     *
     * @param ids 药品主键集合
     * @return id→name
     */
    private Map<Long, String> loadMedicationNames(Set<Long> ids) {
        Map<Long, String> result = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        List<MedicationDefinition> list = medicationDefinitionQueryService.findAllByIds(ids);
        for (MedicationDefinition item : list) {
            if (item != null && item.getId() != null) {
                result.put(item.getId(), item.getName());
            }
        }
        return result;
    }

    /**
     * 批量加载诊疗项目名称。
     *
     * @param ids 诊疗主键集合
     * @return id→name
     */
    private Map<Long, String> loadActivityNames(Set<Long> ids) {
        Map<Long, String> result = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        List<ActivityDefinition> list = activityDefinitionQueryService.findAllByIds(ids);
        for (ActivityDefinition item : list) {
            if (item != null && item.getId() != null) {
                result.put(item.getId(), item.getName());
            }
        }
        return result;
    }

    /**
     * 批量加载耗材名称。
     *
     * @param ids 耗材主键集合
     * @return id→name
     */
    private Map<Long, String> loadDeviceNames(Set<Long> ids) {
        Map<Long, String> result = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        List<DeviceDefinition> list = deviceDefinitionQueryService.getAllDeviceDefinitions(ids);
        for (DeviceDefinition item : list) {
            if (item != null && item.getId() != null) {
                result.put(item.getId(), item.getName());
            }
        }
        return result;
    }

    /**
     * 三大目录表名下拉。
     *
     * @return OptionDto 列表
     */
    private List<OptionDto> buildProductTableOptions() {
        List<OptionDto> options = new ArrayList<>();
        options.add(new OptionDto(1L, TableNameConstants.MED_MEDICATION_DEFINITION, "药品"));
        options.add(new OptionDto(2L, TableNameConstants.WKF_ACTIVITY_DEFINITION, "诊疗"));
        options.add(new OptionDto(3L, TableNameConstants.ADM_DEVICE_DEFINITION, "耗材"));
        return options;
    }

    /**
     * 产品表 → 中文名。
     *
     * @param productTable 表名
     * @return 展示名；未知时回落表名本身
     */
    private String resolveProductTableName(String productTable) {
        if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(productTable)) {
            return "药品";
        }
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(productTable)) {
            return "诊疗";
        }
        if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(productTable)) {
            return "耗材";
        }
        return productTable;
    }

    /**
     * 大类模式检索：仅返回本院基础目录中确有挂项的大类（术语 ∩ 目录统计）。
     *
     * @param productTable 产品表
     * @param keyword      关键字
     * @param pageNo       1-based 页码
     * @param pageSize     页大小
     * @return 选项分页（含 itemCount）
     */
    private PagedResult<DiscountCatalogOptionDto> searchCategoryOptions(
        String productTable,
        String keyword,
        Integer pageNo,
        Integer pageSize
    ) {
        // Pre：本院目录统计各 category_code 挂项数（空大类不参与）
        Map<String, Integer> usedCategoryCounts = this.loadUsedCategoryItemCounts(productTable);
        List<OptionDto> all = this.loadCategoryOptions(productTable);
        List<DiscountCatalogOptionDto> filtered = new ArrayList<>();
        for (OptionDto option : all) {
            if (option == null || StringUtils.isEmpty(option.getValue())) {
                continue;
            }
            String code = option.getValue().trim();
            Integer itemCount = usedCategoryCounts.get(code);
            // 本院目录无挂项的术语大类直接丢弃
            if (itemCount == null || itemCount.intValue() <= 0) {
                continue;
            }
            // 关键字同时匹配码与展示名
            if (keyword != null) {
                boolean codeHit = code.contains(keyword);
                boolean labelHit = option.getLabel() != null && option.getLabel().contains(keyword);
                if (!codeHit && !labelHit) {
                    continue;
                }
            }
            DiscountCatalogOptionDto row = new DiscountCatalogOptionDto();
            row.setValue(code);
            row.setLabel(option.getLabel());
            row.setItemCount(itemCount);
            filtered.add(row);
        }
        // Asm：全量过滤后按页切片（本院在用大类量可控）
        return PagedResultBuilder.buildFromFullList(new PagedResult<>(), filtered, pageNo, pageSize);
    }

    /**
     * 扫描三大目录分页，统计本院已挂项的 {@code category_code → 项目数}。
     *
     * @param productTable 产品表名
     * @return 大类码 → 挂项数；无挂项时为空 Map
     */
    private Map<String, Integer> loadUsedCategoryItemCounts(String productTable) {
        Map<String, Integer> counts = new HashMap<>();
        if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(productTable)) {
            this.accumulateMedicationCategoryCounts(counts);
            return counts;
        }
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(productTable)) {
            this.accumulateActivityCategoryCounts(counts);
            return counts;
        }
        if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(productTable)) {
            this.accumulateDeviceCategoryCounts(counts);
            return counts;
        }
        return counts;
    }

    /**
     * 药品目录分页累计大类挂项数。
     *
     * @param counts 累计容器
     */
    private void accumulateMedicationCategoryCounts(Map<String, Integer> counts) {
        int pageNo = 1;
        int pageSize = 200;
        int maxPages = 50;
        long total = Long.MAX_VALUE;
        while (pageNo <= maxPages && (long) (pageNo - 1) * pageSize < total) {
            MedicationDefinitionCatalogPageQuery query = new MedicationDefinitionCatalogPageQuery();
            query.setPageNo(pageNo);
            query.setPageSize(pageSize);
            Page<MedicationDefinitionPageQueryModel> page = medicationDefinitionQueryService.pageMedicationCatalog(
                query, PageRequest.of(query.springPageIndex(), query.getBoundedPageSize()));
            total = page.getTotalElements();
            for (MedicationDefinitionPageQueryModel item : page.getContent()) {
                if (item == null || StringUtils.isEmpty(item.getCategoryCode())) {
                    continue;
                }
                this.bumpCategoryCount(counts, item.getCategoryCode().trim());
            }
            if (page.getContent().isEmpty()) {
                break;
            }
            pageNo++;
        }
    }

    /**
     * 诊疗目录分页累计大类挂项数（与目录维护同口径，含套餐子项）。
     *
     * @param counts 累计容器
     */
    private void accumulateActivityCategoryCounts(Map<String, Integer> counts) {
        int pageNo = 1;
        int pageSize = 200;
        int maxPages = 50;
        long total = Long.MAX_VALUE;
        while (pageNo <= maxPages && (long) (pageNo - 1) * pageSize < total) {
            ActivityDefinitionPageQuery query = new ActivityDefinitionPageQuery();
            query.setPageNo(pageNo);
            query.setPageSize(pageSize);
            query.setIncludeReferencedPackageChildren(Boolean.TRUE);
            Page<ActivityDefinitionPageQueryModel> page = activityDefinitionQueryService.pageServiceCatalog(
                query, PageRequest.of(query.springPageIndex(), query.getBoundedPageSize()));
            total = page.getTotalElements();
            for (ActivityDefinitionPageQueryModel item : page.getContent()) {
                if (item == null || StringUtils.isEmpty(item.getCategoryCode())) {
                    continue;
                }
                this.bumpCategoryCount(counts, item.getCategoryCode().trim());
            }
            if (page.getContent().isEmpty()) {
                break;
            }
            pageNo++;
        }
    }

    /**
     * 耗材目录分页累计大类挂项数。
     *
     * @param counts 累计容器
     */
    private void accumulateDeviceCategoryCounts(Map<String, Integer> counts) {
        int pageNo = 1;
        int pageSize = 200;
        int maxPages = 50;
        long total = Long.MAX_VALUE;
        while (pageNo <= maxPages && (long) (pageNo - 1) * pageSize < total) {
            int springIndex = pageNo - 1;
            Page<DeviceDefinition> page = deviceDefinitionQueryService.pageDeviceDefinition(
                springIndex, pageSize, null, null, null, null);
            total = page.getTotalElements();
            for (DeviceDefinition item : page.getContent()) {
                if (item == null || StringUtils.isEmpty(item.getCategoryCode())) {
                    continue;
                }
                this.bumpCategoryCount(counts, item.getCategoryCode().trim());
            }
            if (page.getContent().isEmpty()) {
                break;
            }
            pageNo++;
        }
    }

    /**
     * 大类挂项计数 +1。
     *
     * @param counts 累计容器
     * @param categoryCode 大类码
     */
    private void bumpCategoryCount(Map<String, Integer> counts, String categoryCode) {
        Integer prev = counts.get(categoryCode);
        if (prev == null) {
            counts.put(categoryCode, Integer.valueOf(1));
            return;
        }
        counts.put(categoryCode, Integer.valueOf(prev.intValue() + 1));
    }

    /**
     * 按产品表加载完整大类术语 Option 列表。
     *
     * @param productTable 产品表
     * @return 术语选项
     */
    private List<OptionDto> loadCategoryOptions(String productTable) {
        if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(productTable)) {
            return terminologyOptionLoader.loadOptions(
                TerminologyCodeSystemNameConstants.MEDICATION_CATEGORY_CODE);
        }
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(productTable)) {
            return terminologyOptionLoader.loadOptions(
                TerminologyCodeSystemNameConstants.ACTIVITY_CATEGORY_CODE);
        }
        if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(productTable)) {
            return terminologyOptionLoader.loadOptions(
                TerminologyCodeSystemNameConstants.DEVICE_CATEGORY_CODE);
        }
        return List.of();
    }

    /**
     * 单项模式检索：委托对应目录分页 Query。
     *
     * @param productTable 产品表
     * @param keyword      关键字
     * @param pageNo       1-based 页码
     * @param pageSize     页大小
     * @return 选项分页
     */
    private PagedResult<DiscountCatalogOptionDto> searchItemOptions(
        String productTable,
        String keyword,
        Integer pageNo,
        Integer pageSize
    ) {
        if (TableNameConstants.MED_MEDICATION_DEFINITION.equals(productTable)) {
            return this.searchMedicationItems(keyword, pageNo, pageSize);
        }
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(productTable)) {
            return this.searchActivityItems(keyword, pageNo, pageSize);
        }
        if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(productTable)) {
            return this.searchDeviceItems(keyword, pageNo, pageSize);
        }
        return PagedResultBuilder.buildEmpty(new PagedResult<>());
    }

    /**
     * 药品目录分页投影为选品 Option（含规格、包装单位、包装单价）。
     *
     * @param keyword  关键字
     * @param pageNo   页码
     * @param pageSize 页大小
     * @return 选项分页
     */
    private PagedResult<DiscountCatalogOptionDto> searchMedicationItems(
        String keyword,
        Integer pageNo,
        Integer pageSize
    ) {
        MedicationDefinitionCatalogPageQuery query = new MedicationDefinitionCatalogPageQuery();
        query.setKeyword(keyword);
        query.setPageNo(pageNo);
        query.setPageSize(pageSize);
        Page<MedicationDefinitionPageQueryModel> page = medicationDefinitionQueryService.pageMedicationCatalog(
            query, PageRequest.of(query.springPageIndex(), query.getBoundedPageSize()));
        List<Long> ids = new ArrayList<>();
        for (MedicationDefinitionPageQueryModel item : page.getContent()) {
            if (item != null && item.getId() != null) {
                ids.add(item.getId());
            }
        }
        Map<Long, BigDecimal> priceMap = chargeItemDefinitionQueryService.mapFirstSalePriceValueByInstanceIds(
            TableNameConstants.MED_MEDICATION_DEFINITION, ids);
        Map<String, String> unitLabels =
            terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.UNIT_CODE);
        List<DiscountCatalogOptionDto> rows = new ArrayList<>();
        for (MedicationDefinitionPageQueryModel item : page.getContent()) {
            if (item == null || item.getId() == null) {
                continue;
            }
            DiscountCatalogOptionDto row = this.buildItemOption(
                item.getId(),
                item.getBusNo(),
                item.getName(),
                item.getTotalVolume(),
                item.getPackageUnitCode(),
                unitLabels.get(item.getPackageUnitCode()),
                priceMap.get(item.getId()));
            rows.add(row);
        }
        return PagedResultBuilder.build(new PagedResult<>(), rows, page);
    }

    /**
     * 诊疗目录分页投影为选品 Option（含销售单位与包装单价）。
     *
     * @param keyword  关键字
     * @param pageNo   页码
     * @param pageSize 页大小
     * @return 选项分页
     */
    private PagedResult<DiscountCatalogOptionDto> searchActivityItems(
        String keyword,
        Integer pageNo,
        Integer pageSize
    ) {
        ActivityDefinitionPageQuery query = new ActivityDefinitionPageQuery();
        query.setKeyword(keyword);
        query.setPageNo(pageNo);
        query.setPageSize(pageSize);
        Page<ActivityDefinitionPageQueryModel> page = activityDefinitionQueryService.pageServiceCatalog(
            query, PageRequest.of(query.springPageIndex(), query.getBoundedPageSize()));
        List<Long> ids = new ArrayList<>();
        for (ActivityDefinitionPageQueryModel item : page.getContent()) {
            if (item != null && item.getId() != null) {
                ids.add(item.getId());
            }
        }
        Map<Long, BigDecimal> priceMap = chargeItemDefinitionQueryService.mapFirstSalePriceValueByInstanceIds(
            TableNameConstants.WKF_ACTIVITY_DEFINITION, ids);
        Map<String, String> unitLabels =
            terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.UNIT_CODE);
        List<DiscountCatalogOptionDto> rows = new ArrayList<>();
        for (ActivityDefinitionPageQueryModel item : page.getContent()) {
            if (item == null || item.getId() == null) {
                continue;
            }
            // 诊疗无药品规格字段，规格位留空，仍展示单位与包装单价
            DiscountCatalogOptionDto row = this.buildItemOption(
                item.getId(),
                item.getBusNo(),
                item.getName(),
                null,
                item.getPackageUnitCode(),
                unitLabels.get(item.getPackageUnitCode()),
                priceMap.get(item.getId()));
            rows.add(row);
        }
        return PagedResultBuilder.build(new PagedResult<>(), rows, page);
    }

    /**
     * 耗材目录分页投影为选品 Option（含规格/型号、包装单位、包装单价）。
     *
     * @param keyword  关键字
     * @param pageNo   页码
     * @param pageSize 页大小
     * @return 选项分页
     */
    private PagedResult<DiscountCatalogOptionDto> searchDeviceItems(
        String keyword,
        Integer pageNo,
        Integer pageSize
    ) {
        int springIndex = 0;
        if (pageNo != null && pageNo > 0) {
            springIndex = pageNo - 1;
        }
        int size = 10;
        if (pageSize != null && pageSize > 0) {
            size = pageSize;
        }
        Page<DeviceDefinition> page = deviceDefinitionQueryService.pageDeviceDefinition(
            springIndex, size, keyword, null, null, null);
        List<Long> ids = new ArrayList<>();
        for (DeviceDefinition item : page.getContent()) {
            if (item != null && item.getId() != null) {
                ids.add(item.getId());
            }
        }
        Map<Long, BigDecimal> priceMap = chargeItemDefinitionQueryService.mapFirstSalePriceValueByInstanceIds(
            TableNameConstants.ADM_DEVICE_DEFINITION, ids);
        Map<String, String> unitLabels =
            terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.UNIT_CODE);
        List<DiscountCatalogOptionDto> rows = new ArrayList<>();
        for (DeviceDefinition item : page.getContent()) {
            if (item == null || item.getId() == null) {
                continue;
            }
            String specText = item.getTotalVolume();
            // 规格空时回落型号，便于辨认
            if (StringUtils.isEmpty(specText)) {
                specText = item.getModelNumber();
            }
            DiscountCatalogOptionDto row = this.buildItemOption(
                item.getId(),
                item.getBusNo(),
                item.getName(),
                specText,
                item.getPackageUnitCode(),
                unitLabels.get(item.getPackageUnitCode()),
                priceMap.get(item.getId()));
            rows.add(row);
        }
        return PagedResultBuilder.build(new PagedResult<>(), rows, page);
    }

    /**
     * 组装单项下拉 Option：编码、名称、规格、包装单位与包装单价写入字段并拼 label。
     *
     * @param id               产品主键
     * @param busNo            目录业务编码
     * @param name             名称
     * @param specText         规格/型号
     * @param packageUnitCode  包装单位 code
     * @param packageUnitText  包装单位展示名
     * @param packageUnitPrice 包装单价（SALE）
     * @return Option DTO
     */
    private DiscountCatalogOptionDto buildItemOption(
        Long id,
        String busNo,
        String name,
        String specText,
        String packageUnitCode,
        String packageUnitText,
        BigDecimal packageUnitPrice
    ) {
        DiscountCatalogOptionDto row = new DiscountCatalogOptionDto();
        row.setId(id);
        row.setValue(String.valueOf(id));
        row.setBusNo(busNo);
        row.setName(name);
        row.setSpecText(specText);
        row.setPackageUnitCode(packageUnitCode);
        row.setPackageUnitText(packageUnitText);
        row.setPackageUnitPrice(packageUnitPrice);
        row.setLabel(this.buildRichItemLabel(busNo, name, specText, packageUnitText, packageUnitPrice));
        return row;
    }

    /**
     * 拼单项下拉展示：编码 名称 | 规格 | 包装价/单位。
     *
     * @param busNo            编码
     * @param name             名称
     * @param specText         规格
     * @param packageUnitText  包装单位名
     * @param packageUnitPrice 包装单价
     * @return 展示文案
     */
    private String buildRichItemLabel(
        String busNo,
        String name,
        String specText,
        String packageUnitText,
        BigDecimal packageUnitPrice
    ) {
        StringBuilder sb = new StringBuilder();
        if (!StringUtils.isEmpty(busNo)) {
            sb.append(busNo).append(' ');
        }
        if (!StringUtils.isEmpty(name)) {
            sb.append(name);
        }
        if (!StringUtils.isEmpty(specText)) {
            sb.append(" | 规格:").append(specText);
        }
        if (packageUnitPrice != null) {
            sb.append(" | 包装价:¥").append(packageUnitPrice.toPlainString());
            if (!StringUtils.isEmpty(packageUnitText)) {
                sb.append('/').append(packageUnitText);
            }
        } else if (!StringUtils.isEmpty(packageUnitText)) {
            sb.append(" | 单位:").append(packageUnitText);
        }
        return sb.toString();
    }
}
