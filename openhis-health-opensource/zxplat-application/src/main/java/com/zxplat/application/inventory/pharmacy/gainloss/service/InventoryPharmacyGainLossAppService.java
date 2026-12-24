/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.pharmacy.gainloss.service;

import com.zxplat.application.inventory.shared.support.InventorySupplyLineLocationStoreNameEnrichSupport;
import com.zxplat.application.inventory.shared.support.InventorySupplyLineLocationStoreAssertSupport;
import com.zxplat.application.inventory.shared.support.InventoryWorkbenchListLocationStoreFilterSupport;

import com.zxplat.application.shared.product.ProductDefinitionCatalogEditorHintsAssembler;
import com.zxplat.application.shared.product.ProductDefinitionCatalogUnitBandsAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogEditorHintsDto;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogUnitBandDto;
import com.zxplat.application.shared.location.LocationStoreSupport;
import com.zxplat.application.shared.pagination.PageQueryBinder;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.shared.validator.CurrentManagedLocationIdsResolver;
import com.zxplat.application.shared.validator.CurrentManagedOrganizationIdsResolver;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.application.shared.tracenumber.TraceNumberStocktakeGainLossTraceOrchestrator;
import com.zxplat.application.inventory.warehouse.inboundreceipt.mapper.InventoryWarehouseInboundReceiptMapper;
import com.zxplat.application.inventory.pharmacy.gainloss.dto.ProductDefinitionItemDto;
import com.zxplat.application.inventory.pharmacy.gainloss.dto.PharmacyGainLossDetailLineDto;
import com.zxplat.application.inventory.pharmacy.gainloss.dto.PharmacyGainLossLineDto;
import com.zxplat.application.inventory.pharmacy.gainloss.dto.PharmacyGainLossListRowDto;
import com.zxplat.application.inventory.pharmacy.gainloss.mapper.InventoryPharmacyGainLossMapper;
import com.zxplat.application.inventory.pharmacy.gainloss.request.*;
import com.zxplat.application.inventory.pharmacy.gainloss.response.*;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.application.shared.practitioner.PractitionerRoleScopeLoader;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionSelectionTerminologyMaps;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InventoryPharmacyConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.LocationForm;
import com.zxplat.domain.share.enums.LocationStatus;
import com.zxplat.domain.share.constants.PlatformRoleCodeConstants;
import com.zxplat.domain.share.enums.SupplyStatus;
import com.zxplat.domain.share.enums.SupplyType;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.workflow.inventoryitem.command.CreateInventoryItemCommand;
import com.zxplat.domain.workflow.inventoryitem.command.DecreaseQuantityCommand;
import com.zxplat.domain.workflow.inventoryitem.command.IncreaseQuantityCommand;
import com.zxplat.domain.workflow.inventoryitem.queries.InventoryItemPageQuery;
import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryCatalogAvailabilityRowModel;
import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryItemModel;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemDomainService;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemQueryService;
import com.zxplat.application.shared.inventory.InventoryItemProductSelectionPageLoader;
import com.zxplat.domain.workflow.inventoryitem.valueobject.InventoryMatchKey;
import com.zxplat.domain.workflow.supplydelivery.service.SupplyDeliveryDomainService;
import com.zxplat.domain.workflow.supplydelivery.service.SupplyDeliveryQueryService;
import com.zxplat.domain.workflow.supplyrequest.queries.SupplyByBusNoQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.SupplyRequestDocumentListQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.VerifyAbleEditQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestModel;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestValidationModel;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestDomainService;
import com.zxplat.application.shared.supplyrequest.SupplyRequestPricedWriteOrchestrator;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.domain.infrastructure.integration.insurance.inventory.InventoryThirdPartyUploadExtension;
import com.zxplat.domain.infrastructure.integration.insurance.inventory.ExtensionIn.InventoryUploadAfterGainLossExtensionIn;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 药房损益单（{@link SupplyType#PHARMACY_GAIN_LOSS}，DM-WKF-006 type=7）应用编排。
 *
 * <p>编排口径与 {@link com.zxplat.application.inventory.pharmacy.stocktake.service.InventoryPharmacyStocktakeAppService}
 * 同构：建单/改单 → 提交 → 财务岗位 agree → {@code createSupplyDelivery} + 库存报溢/报损。
 * 与盘点的差异：损益须 {@link SupplyType#requiresFinanceApproval(String)} 岗位同意；发放走通用供应发放。</p>
 *
 * <p>母版对照：药房盘点 PHA-006；HTTP 前缀 {@code inventoryPharmacyGainLoss}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryPharmacyGainLossAppService {

    private final InventoryThirdPartyUploadExtension inventoryUploadExtension;

    private final CurrentManagedOrganizationIdsResolver managedOrganizationIdsResolver;
    private final CurrentPractitionerResolver currentPractitionerResolver;
    private final PageWindowGate pageWindowGate;
    private final SupplyRequestDomainService supplyRequestDomainService;
    private final SupplyRequestPricedWriteOrchestrator supplyRequestPricedWriteOrchestrator;
    private final SupplyRequestQueryService supplyRequestQueryService;
    private final SupplyDeliveryDomainService supplyDeliveryDomainService;
    private final SupplyDeliveryQueryService supplyDeliveryQueryService;
    private final InventoryItemDomainService inventoryItemDomainService;
    private final InventoryItemQueryService inventoryItemQueryService;
    private final InventoryItemProductSelectionPageLoader inventoryItemProductSelectionPageLoader;
    private final LocationQueryService locationQueryService;
    private final PractitionerQueryService practitionerQueryService;
    private final PractitionerRoleScopeLoader practitionerRoleScopeLoader;
    private final CurrentManagedLocationIdsResolver managedLocationIdsResolver;
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    private final InventoryPharmacyGainLossMapper gainLossMapper;
    private final InventoryWarehouseInboundReceiptMapper inboundReceiptMapper;
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;
    /** IF-TRC-14 损益：盈亏码与正负同向直接 IN/OUT。 */
    private final TraceNumberStocktakeGainLossTraceOrchestrator traceNumberStocktakeGainLossTraceOrchestrator;

    private final LocationStoreSupport locationStoreSupport;
    /** 供应明细行货位写门禁。 */
    private final InventorySupplyLineLocationStoreAssertSupport supplyLineLocationStoreAssertSupport;
    /** 选品分页行库存货位 enrich。 */
    private final InventorySupplyLineLocationStoreNameEnrichSupport supplyLineLocationStoreNameEnrichSupport;

    /**
     * 加载页主数据（库位、人员、状态等下拉）。
     *
     * @param request 可为空；当前无额外筛选字段
     * @return 表单初始化选项集合
     */
    public LoadPharmacyGainLossFormInitResponse loadPharmacyGainLossFormInit(LoadPharmacyGainLossFormInitRequest request) {
        // Gate：会话机构上下文须存在，否则无法按管辖收窄库位与人员
        // Pre：拉取启用库位/人员并经管辖 Gate 收窄
        Long resolvedOrg = managedOrganizationIdsResolver.requireSessionOrganizationUnitId(
            ErrorCodeConstants.PHA_GL_101, "机构上下文缺失");
        try {
            List<Location> pharmacies = locationQueryService.listAllActivePharmacies();
            List<Location> gatedPharmacies = this.managedLocationIdsResolver.narrowActiveLocationsByManaged(pharmacies);
            List<Practitioner> pharmacists = this.practitionerRoleScopeLoader.listActivePractitionersForInventoryDocHandlerRole(
                PlatformRoleCodeConstants.ROLE_PHARMACIST, resolvedOrg);
            List<Practitioner> warehouseKeepers = this.practitionerRoleScopeLoader.listActivePractitionersForInventoryDocHandlerRole(
                PlatformRoleCodeConstants.ROLE_WAREHOUSE, resolvedOrg);
            // Asm：下拉选项写入初始化响应
            return gainLossMapper.toLoadPharmacyGainLossFormInitResponse(
                gainLossMapper.toOptionDtoListFromLocations(gatedPharmacies),
                gainLossMapper.toOptionDtoListInboundItemTableTypes(),
                gainLossMapper.toOptionDtoListSupplyStatuses(),
                gainLossMapper.toOptionDtoListFromPractitioners(pharmacists),
                gainLossMapper.toOptionDtoListFromPractitioners(warehouseKeepers));
        } catch (RuntimeException ex) {
            log.warn("loadPharmacyGainLossFormInit failed", ex);
            throw new BusinessException(ErrorCodeConstants.PHA_GL_101, "损益页主数据加载失败");
        }
    }

    /**
     * 分页查询单据列表。
     *
     * @param request 含库位筛选、状态与分页窗口
     * @return 分页列表结果
     */
    public PagePharmacyGainLosssResponse pagePharmacyGainLosss(PagePharmacyGainLosssRequest request) {
        // Gate：请求体、分页窗口与机构上下文
        // Pre：组装供应单据列表查询条件
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "请求不能为空");
        }
        pageWindowGate.requireNonNullPageWindow(request, ErrorCodeConstants.PHA_GL_001, "分页参数不能为空");
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.PHA_GL_101, "机构上下文缺失");
        Set<Long> allowedPharmacies = this.resolveGatedPharmacyLocationIdsForPharmacyGate();
        SupplyRequestDocumentListQuery listQuery = new SupplyRequestDocumentListQuery();
        listQuery.setTypeEnum(SupplyType.PHARMACY_GAIN_LOSS.getCode());
        if (request.getPurposeLocationId() != null) {
            if (Long.valueOf(InventoryPharmacyConstants.ALL_PHARMACIES_LIST_FILTER_LOCATION_ID)
                .equals(request.getPurposeLocationId())) {
                if (allowedPharmacies.isEmpty()) {
                    // 无可见药房时用占位 id，避免误查全表
                    listQuery.setPurposeLocationIds(
                        List.of(InventoryPharmacyConstants.LIST_FILTER_NO_VISIBLE_PHARMACY_PLACEHOLDER_ID));
                } else {
                    listQuery.setPurposeLocationIds(new ArrayList<>(allowedPharmacies));
                }
            } else {
                // 指定单一药房时须通过管辖 Gate，防止越权查单
                this.assertPharmacyLocationAllowed(request.getPurposeLocationId(), allowedPharmacies);
                listQuery.setPurposeLocationId(request.getPurposeLocationId());
            }
        }
        if (StringUtils.isNotEmpty(request.getStatusEnum())) {
            SupplyStatus st = EnumUtil.fromCode(SupplyStatus.class, request.getStatusEnum().trim());
            if (st == null) {
                // 非法状态 code 拒绝查询，与 AS 参数校验一致
                throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "statusEnum 非法");
            }
            listQuery.setStatusEnum(st.getCode());
        }
        PageQueryBinder.bind(request, listQuery);
        LocalDateTime rangeStart = request.getApplyTimeFrom();
        if (rangeStart == null) {
            rangeStart = request.getStartDate();
        }
        listQuery.setStartDate(rangeStart);
        LocalDateTime rangeEnd = request.getApplyTimeTo();
        if (rangeEnd == null) {
            rangeEnd = request.getEndDate();
        }
        listQuery.setEndDate(rangeEnd);
        // 侧栏货位筛：空则不限
        InventoryWorkbenchListLocationStoreFilterSupport.applyEitherSideLocationStoreFilter(
            listQuery,
            InventoryWorkbenchListLocationStoreFilterSupport.resolveSidebarLocationStoreId(
                request.getLocationStoreId(),
                request.getPurposeLocationStoreId()));
        try {
            // Cmd：按 busNo 去重分页查询供应请求行
            long mergedTotal = this.supplyRequestQueryService.countDistinctBusNo(listQuery);
            List<String> busNos = this.supplyRequestQueryService.listDistinctBusNoPage(listQuery);
            List<SupplyRequestModel> lines = this.supplyRequestQueryService.listByBusNosWithFilter(listQuery, busNos);
            List<PharmacyGainLossListRowDto> records = this.gainLossMapper.toPharmacyGainLossListAggregated(busNos, lines);
            this.enrichPharmacyGainLossListDisplayNames(records, lines);
            this.enrichPharmacyGainLossListPurposeLocationNames(records);
            this.enrichPharmacyGainLossListStatusEnumText(records);
            int pageNo = request.getPageNo().intValue();
            int pageSize = listQuery.getBoundedPageSize();
            // Asm：聚合行映射为分页响应
            return this.gainLossMapper.toPagePharmacyGainLosssAggregatedResponse(mergedTotal, pageNo, pageSize, records);
        } catch (RuntimeException ex) {
            log.warn("pagePharmacyGainLosss failed", ex);
            throw new BusinessException(ErrorCodeConstants.PHA_GL_102, "损益单列表查询失败");
        }
    }

    /**
     * 按业务单号查询单据详情。
     *
     * @param request 须含非空 busNo
     * @return 头信息与明细行
     */
    public GetPharmacyGainLossDetailResponse getPharmacyGainLossDetail(GetPharmacyGainLossDetailRequest request) {
        // Gate：busNo 不可为空
        // Pre：按单号回读供应请求行并批量预取产品展示信息
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "busNo 不能为空");
        }
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(request.getBusNo().trim());
        List<SupplyRequestModel> lines = supplyRequestQueryService.getSupplyByBusNo(q);
        if (lines.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_103, "损益单不存在");
        }
        // Gate：类型须为药房损益，防止按 busNo 误读其他供应单
        this.assertPharmacyGainLoss(lines);
        // Pre：批量收集产品定义主键，避免详情 enrich N+1
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        for (SupplyRequestModel line : lines) {
            if (line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductDefinitionId(line.getItemId());
            lookup.setProductTableName(line.getItemTable());
            lookups.add(lookup);
        }
        Map<String, ProductDefinitionDisplayDto> products;
        try {
            products = productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
        } catch (RuntimeException ex) {
            log.warn("batchGetProductByIds degraded for gainloss detail", ex);
            products = new HashMap<>();
        }
        ProductDefinitionSelectionTerminologyMaps terminologyMaps =
            this.productDefinitionDisplayTerminologyAssembler.loadSelectionTerminologyMaps();
        Map<Long, ProductDefinitionCatalogEditorHintsDto> hints = new HashMap<>();
        for (SupplyRequestModel line : lines) {
            if (line == null || line.getId() == null) {
                continue;
            }
            String key = ProductDefinitionKeyUtil.buildCompositeKey(line.getItemTable(), line.getItemId());
            ProductDefinitionDisplayDto pr = products.get(key);
            ProductDefinitionCatalogEditorHintsDto hint =
                ProductDefinitionCatalogEditorHintsAssembler.fromDisplayDto(pr, terminologyMaps);
            if (hint != null) {
                hints.put(line.getId(), hint);
            }
        }
        GetPharmacyGainLossDetailResponse res = gainLossMapper.toGetPharmacyGainLossDetailResponse(lines, hints);
        SupplyRequestModel head = lines.get(0);
        if (head.getPurposeLocationId() != null) {
            Optional<Location> locOpt = locationQueryService.findOptionalById(head.getPurposeLocationId());
            if (locOpt.isPresent() && StringUtils.isNotEmpty(locOpt.get().getName())) {
                res.setPurposeLocationName(locOpt.get().getName().trim());
            }
        }
        this.enrichPharmacyGainLossDetailLines(res.getLines(), lines, products);
        // Asm：槽价按落库行价 enrich（BR-PRICE-SRC-001 历史业务，禁止覆盖为当前目录价）
        this.enrichPharmacyGainLossDetailLinesCatalogPricing(res.getLines());
        // Asm：货位 id→名称，供前端 source-readonly 列回显已落库货位
        this.supplyLineLocationStoreNameEnrichSupport.enrichSourceSideNames(
            res.getLines(),
            PharmacyGainLossDetailLineDto::getSourceLocationStoreId,
            PharmacyGainLossDetailLineDto::setSourceLocationStoreName);
        return res;
    }

    /**
     * 新建单据（草稿/待提交）。
     *
     * @param request 含库位、明细行等业务字段
     * @return 新建业务单号
     */
    public CreatePharmacyGainLossResponse createPharmacyGainLoss(CreatePharmacyGainLossRequest request) {
        // Gate：请求体、库位与明细不可为空
        // Pre：解析操作人与制单人（医务人员档案）
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "请求不能为空");
        }
        if (request.getLines() == null || request.getLines().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "损益明细不能为空");
        }
        if (request.getPurposeLocationId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "purposeLocationId 不能为空");
        }
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.PHA_GL_101, "机构上下文缺失");
        this.assertPharmacyGainLossPurposeLocationGate(request.getPurposeLocationId());
        // Gate：有效货位=purpose，空则镜像 source（与 Mapper 落库一致）
        this.supplyLineLocationStoreAssertSupport.assertPurposeSideLinesStoresForWriteWhenPresentOrMirroredFromSource(
            request.getPurposeLocationId(),
            request.getLines(),
            PharmacyGainLossLineDto::getPurposeLocationStoreId,
            PharmacyGainLossLineDto::getSourceLocationStoreId);
        if (request.getPractitionerId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "经手人不能为空");
        }
        this.assertPharmacyGainLossLinesFields(request.getLines());
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_GL_101, "用户未登录");
        Long applicantId = this.currentPractitionerResolver.requirePractitionerId(
            ErrorCodeConstants.PHA_GL_101, "当前用户未绑定医务人员档案，无法制单");
        try {
            // Cmd：领域建单并分配 busNo
            String busNo = supplyRequestPricedWriteOrchestrator.createGainLoss(
                gainLossMapper.toCreateGainLossCommand(request, operatorId, applicantId, null));
            // Asm：返回新建 busNo
            return gainLossMapper.toCreatePharmacyGainLossResponse(busNo);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "损益参数不合法：" + ex.getMessage());
        } catch (BusinessException ex) {
            throw this.mapPharmacyGainLossLocationException(ex);
        }
    }

    /**
     * 更新可编辑态药房损益单（全量明细覆盖，同号软删重插）。
     *
     * <p>仅 {@link SupplyStatus#PENDING_APPROVAL} 待审核态允许；领域修订见
     * {@link SupplyRequestDomainService#createGainLoss} 首行带 busNo 分支。</p>
     *
     * @param request 含 busNo、明细与库位
     * @return 更新后的 busNo（与请求相同）
     */
    public UpdatePharmacyGainLossResponse updatePharmacyGainLoss(UpdatePharmacyGainLossRequest request) {
        // Gate：busNo、明细与库位不可为空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "busNo 不能为空");
        }
        if (request.getLines() == null || request.getLines().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "损益明细不能为空");
        }
        if (request.getPurposeLocationId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "purposeLocationId 不能为空");
        }
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.PHA_GL_101, "机构上下文缺失");
        this.assertPharmacyGainLossPurposeLocationGate(request.getPurposeLocationId());
        // Gate：有效货位=purpose，空则镜像 source（与 Mapper 落库一致）
        this.supplyLineLocationStoreAssertSupport.assertPurposeSideLinesStoresForWriteWhenPresentOrMirroredFromSource(
            request.getPurposeLocationId(),
            request.getLines(),
            PharmacyGainLossLineDto::getPurposeLocationStoreId,
            PharmacyGainLossLineDto::getSourceLocationStoreId);
        // Pre：回读存量并校验工作流可编辑态
        VerifyAbleEditQuery editQuery = new VerifyAbleEditQuery();
        editQuery.setBusNo(request.getBusNo().trim());
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(request.getBusNo().trim());
        List<SupplyRequestModel> existing = supplyRequestQueryService.getSupplyByBusNo(q);
        if (existing.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_103, "损益单不存在");
        }
        // Gate：类型须为药房损益，防止误改其他供应单
        this.assertPharmacyGainLoss(existing);
        SupplyRequestModel head = existing.get(0);
        editQuery.setItemId(head.getItemId());
        Boolean editable = supplyRequestQueryService.verifyAbleEdit(editQuery);
        if (Boolean.FALSE.equals(editable)) {
            // 非可编辑态禁止改单，与 AS PHA_GL_004 一致
            throw new BusinessException(ErrorCodeConstants.PHA_GL_004, "当前状态不允许编辑损益单");
        }
        if (request.getPractitionerId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "经手人不能为空");
        }
        this.assertPharmacyGainLossLinesFields(request.getLines());
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_GL_101, "用户未登录");
        Long applicantId = this.currentPractitionerResolver.requirePractitionerId(
            ErrorCodeConstants.PHA_GL_101, "当前用户未绑定医务人员档案，无法制单");
        try {
            // Cmd：同号全量对齐改单（领域软删重插）
            String busNo = supplyRequestPricedWriteOrchestrator.createGainLoss(
                gainLossMapper.toCreateGainLossCommand(request, operatorId, applicantId));
            // Asm：返回 busNo
            return gainLossMapper.toUpdatePharmacyGainLossResponse(busNo);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "损益参数不合法：" + ex.getMessage());
        } catch (OptimisticLockingFailureException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_105, "损益单已被并发修改，请刷新后重试", ex);
        } catch (BusinessException ex) {
            throw this.mapPharmacyGainLossLocationException(ex);
        }
    }

    /**
     * 提交单据审批。
     *
     * @param request 须含 busNo
     * @return 空成功体
     */
    public SubmitPharmacyGainLossApprovalResponse submitPharmacyGainLossApproval(SubmitPharmacyGainLossApprovalRequest request) {
        // Gate：请求与 busNo 不可为空
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "请求不能为空");
        }
        this.gateBusNo(request.getBusNo());
        Long applicantId = this.currentPractitionerResolver.requirePractitionerId(
            ErrorCodeConstants.PHA_GL_101, "当前用户未绑定医务人员档案，无法提交审批");
        try {
            // Cmd：领域提交审批，状态迁移至待审核
            supplyRequestDomainService.submitApproval(
                gainLossMapper.toSubmitApprovalCommand(request,
                    currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_GL_101, "用户未登录"),
                    applicantId));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.PHA_GL_003);
        }
        // Asm：回读提交后状态写入响应
        SupplyStatus st = this.loadHeadSupplyStatus(request.getBusNo().trim());
        return gainLossMapper.toSubmitPharmacyGainLossApprovalResponse(st);
    }

    /**
     * 撤回单据审批（回到可编辑态）。
     *
     * @param request 须含 busNo
     * @return 空成功体
     */
    public WithdrawPharmacyGainLossApprovalResponse withdrawPharmacyGainLossApproval(WithdrawPharmacyGainLossApprovalRequest request) {
        // Gate：请求与 busNo 不可为空
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "请求不能为空");
        }
        this.gateBusNo(request.getBusNo());
        try {
            // Cmd：领域撤回审批，单据回到可编辑态
            supplyRequestDomainService.withdrawApproval(
                gainLossMapper.toWithdrawApprovalCommand(request,
                    currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_GL_101, "用户未登录")));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.PHA_GL_003);
        }
        // Asm：回读撤回后状态写入响应
        SupplyStatus st = this.loadHeadSupplyStatus(request.getBusNo().trim());
        return gainLossMapper.toWithdrawPharmacyGainLossApprovalResponse(st);
    }

    /**
     * 药房损益单同意编排：领域落已同意态 → 损益发放 → 按盈亏行增/减库存 → 可选医保进销存上报。
     *
     * <p>须财务审批岗位；发放命令为 {@code createSupplyDelivery}（非盘点 {@code createStocktakingDelivery}）。
     * 重复 agree、发放已完成、库存不足等场景抛 {@link ErrorCodeConstants#PHA_GL_104}。</p>
     *
     * @param request 含 busNo；须未重复同意
     * @return 同意后 busNo 与状态 code
     */
    public AgreePharmacyGainLossResponse agreePharmacyGainLoss(AgreePharmacyGainLossRequest request) {
        // Gate：busNo 与操作人
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "busNo 不能为空");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_GL_101, "用户未登录");

        // Pre：回读损益单并校验未重复同意
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(request.getBusNo().trim());
        List<SupplyRequestModel> beforeLines = supplyRequestQueryService.getSupplyByBusNo(q);
        if (beforeLines.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_103, "损益单不存在");
        }
        this.assertPharmacyGainLoss(beforeLines);
        SupplyRequestValidationModel validation = supplyRequestQueryService.supplyRequestValidation(request.getBusNo().trim());
        if (Boolean.TRUE.equals(validation.getHasAgreed())) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "损益单已同意，禁止重复同意");
        }

        // Cmd：领域状态机同意损益单
        try {
            supplyRequestDomainService.agreeRequest(gainLossMapper.toAgreeRequestCommand(request, operatorId));
        } catch (BusinessException ex) {
            throw this.mapAgreeException(ex);
        } catch (OptimisticLockingFailureException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_105, "损益单已被并发修改，请刷新后重试", ex);
        }

        // Pre：强制读回 AGREE 行，保证发放/库存编排输入合法
        this.supplyRequestDomainService.flushPendingChanges();
        List<SupplyRequestModel> agreedLines = supplyRequestQueryService.getSupplyByBusNo(q);
        this.assertPharmacyGainLoss(agreedLines);
        for (SupplyRequestModel row : agreedLines) {
            if (row == null) {
                continue;
            }
            // 同意后每行须为 AGREE 且已持久化，否则中止动账编排
            if (!SupplyStatus.AGREE.getCode().equals(row.getStatusEnum())) {
                throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "同意后回读状态异常，中止损益编排");
            }
            if (row.getId() == null) {
                throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "损益明细缺少持久化主键，无法完成编排");
            }
        }
        List<Long> requestIdsForDeliveryGate = new ArrayList<>();
        for (SupplyRequestModel row : agreedLines) {
            if (row != null && row.getId() != null) {
                requestIdsForDeliveryGate.add(row.getId());
            }
        }
        Set<Long> duplicateCompletedRequestIds =
            supplyDeliveryQueryService.findRequestIdsHavingCompletedDelivery(requestIdsForDeliveryGate);
        if (!duplicateCompletedRequestIds.isEmpty()) {
            // 幂等：已有完成态发放则禁止二次同意动账
            throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "供应请求行已存在完成态发放，禁止重复同意损益");
        }
        // Cmd：损益发放落库
        try {
            supplyDeliveryDomainService.createSupplyDelivery(
                gainLossMapper.toCreateSupplyDeliveryCommand(agreedLines, operatorId));
        } catch (BusinessException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "损益发放落库失败：" + ex.getMessage());
        }

        // Pre：批量产品读模型，供拆零量与报溢建库存行使用
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        for (SupplyRequestModel line : agreedLines) {
            if (line == null || line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductDefinitionId(line.getItemId());
            lookup.setProductTableName(line.getItemTable());
            lookups.add(lookup);
        }
        Map<String, ProductDefinitionDisplayDto> productByKey = new HashMap<>();
        if (!lookups.isEmpty()) {
            try {
                productByKey = productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
            } catch (RuntimeException ex) {
                log.warn("batchGetProductByIds failed during gainloss inventory assemble", ex);
            }
        }
        for (SupplyRequestModel line : agreedLines) {
            if (line == null || line.getId() == null) {
                continue;
            }
            BigDecimal profitLossQty = line.getItemQuantity();
            // 仅非零盈亏行调整库存；零盈亏行在发放命令中已跳过。
            if (profitLossQty == null || profitLossQty.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            Long purposeLocationId = line.getPurposeLocationId();
            locationStoreSupport.assertStoreForWrite(
                purposeLocationId, line.getPurposeLocationStoreId(), "损益药房");
            String resolvedLot = this.resolveLotNumberForPharmacyGainLossInventory(line.getLotNumber());
            InventoryMatchKey matchKey = new InventoryMatchKey();
            matchKey.setSupplierId(line.getSupplierId());
            matchKey.setLotNumber(resolvedLot);
            matchKey.setLocationId(purposeLocationId);
            matchKey.setLocationStoreId(line.getPurposeLocationStoreId());
            matchKey.setItemTable(line.getItemTable());
            matchKey.setItemId(line.getItemId());
            Long inventoryId = inventoryItemQueryService.findFirstIdByInventoryMatchKey(matchKey).orElse(null);
            int sign = profitLossQty.compareTo(BigDecimal.ZERO);
            // 报溢：命中既有库存行则加量，否则新建库存项
            if (sign > 0) {
                try {
                    if (inventoryId != null) {
                        // 已有库存行：直接加量
                        IncreaseQuantityCommand incCmd =
                            gainLossMapper.toIncreaseQuantityCommand(inventoryId, profitLossQty, operatorId);
                        inventoryItemDomainService.increaseQuantity(incCmd);
                    } else {
                        // 无库存行：报溢首次入库，复用进货侧建项命令
                        String productName = this.resolveProductName(line, productByKey);
                        String key = ProductDefinitionKeyUtil.buildCompositeKey(
                            line.getItemTable(), line.getItemId());
                        ProductDefinitionDisplayDto product = productByKey.get(key);
                        String splitUnitCode = this.resolveSplitUnitCode(line, product);
                        CreateInventoryItemCommand createCmd = inboundReceiptMapper.toCreateInventoryItemCommand(
                            line,
                            purposeLocationId,
                            productName,
                            resolvedLot,
                            profitLossQty,
                            splitUnitCode,
                            operatorId,
                            product,
                            line.getSupplierId());
                        if (createCmd.getItem() != null) {
                            createCmd.getItem().setLocationStoreId(line.getPurposeLocationStoreId());
                        }
                        inventoryItemDomainService.createInventoryItem(createCmd);
                    }
                } catch (BusinessException ex) {
                    throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "报溢库存增加失败：" + ex.getMessage());
                }
            } else {
                BigDecimal absQty = profitLossQty.abs();
                if (inventoryId == null) {
                    throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "损益药房未找到匹配库存行，无法报损扣减");
                }
                try {
                    DecreaseQuantityCommand decCmd =
                        gainLossMapper.toDecreaseQuantityCommand(inventoryId, absQty, true, operatorId);
                    inventoryItemDomainService.decreaseQuantity(decCmd);
                } catch (BusinessException ex) {
                    throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "报损库存扣减失败：" + ex.getMessage());
                }
            }
        }
        // Cmd：IF-TRC-14 损益扫码与正负同向直接 HOSPITAL_IO IN/OUT（库存入账成功后、同事务）
        traceNumberStocktakeGainLossTraceOrchestrator.recordDirectFromAgreedGainLossLines(
            agreedLines, operatorId, productByKey, ErrorCodeConstants.PHA_GL_104);
        // Asm：可选医保进销存上报
        tryUploadMedicareInventoryAfterGainLossAgree(request, agreedLines);
        return gainLossMapper.toAgreePharmacyGainLossResponse(
            request.getBusNo().trim(), SupplyStatus.AGREE.getCode());
    }

    /**
     * CHS 进销存模块启用时，同意后异步上报损益动账明细。
     *
     * @param request      同意请求（含 busNo、合同号等）
     * @param agreedLines  已同意供应请求行
     */
    private void tryUploadMedicareInventoryAfterGainLossAgree(
        AgreePharmacyGainLossRequest request,
        List<SupplyRequestModel> agreedLines
    ) {
        List<Long> lineIds = new ArrayList<>();
        for (SupplyRequestModel line : agreedLines) {
            if (line != null && line.getId() != null) {
                lineIds.add(line.getId());
            }
        }
        if (lineIds.isEmpty()) {
            return;
        }
        inventoryUploadExtension.runUploadIfEnabled(() -> {
            InventoryUploadAfterGainLossExtensionIn command = new InventoryUploadAfterGainLossExtensionIn()
                .setGainLossBusNo(request.getBusNo())
                .setSupplyRequestLineIds(lineIds)
                .setSupplyTypeCode(SupplyType.PHARMACY_GAIN_LOSS.getCode())
                .setContractBusNo(request.getContractBusNo());
            inventoryUploadExtension.uploadAfterGainLossAgree(command);
        });
    }

    /**
     * 驳回单据。
     *
     * @param request 须含 busNo 与驳回原因
     * @return 驳回成功标志
     */
    public RejectPharmacyGainLossResponse rejectPharmacyGainLoss(RejectPharmacyGainLossRequest request) {
        // Gate：busNo 与驳回原因不可为空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "busNo 不能为空");
        }
        if (StringUtils.isEmpty(request.getRejectReason())) {
            // 驳回须留痕
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "驳回原因不能为空");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_GL_101, "用户未登录");
        try {
            // Cmd：领域驳回，须携带驳回原因
            supplyRequestDomainService.rejectRequest(gainLossMapper.toRejectRequestCommand(request, operatorId));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.PHA_GL_003);
        }
        // Asm：返回驳回成功标志
        return gainLossMapper.toRejectPharmacyGainLossResponse(true);
    }

    /**
     * 删除单据（仅草稿/可删态）。
     *
     * @param request 须含 busNo
     * @return 删除成功标志
     */
    public RemovePharmacyGainLossResponse removePharmacyGainLoss(RemovePharmacyGainLossRequest request) {
        // Gate：请求与 busNo 不可为空
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "请求不能为空");
        }
        this.gateBusNo(request.getBusNo());
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_GL_101, "用户未登录");
        try {
            // Cmd：领域按 busNo 软删（仅可删态）
            supplyRequestDomainService.removeByBusNo(gainLossMapper.toRemoveByBusNoCommand(request, operatorId));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.PHA_GL_005);
        }
        // Asm：返回删除成功标志
        return gainLossMapper.toRemovePharmacyGainLossResponse(true);
    }

    /**
     * 分页查询选品（采购目录 + 可选库存）。
     *
     * @param request 分页窗口与选品筛选条件
     * @return 产品定义展示行分页
     */
    public PageProductsForPharmacyGainLossResponse pageProductsForPharmacyGainLoss(PageProductsForPharmacyGainLossRequest request) {
        // Gate：分页窗口、机构与药房门禁
        pageWindowGate.requireNonNullPageWindow(request, ErrorCodeConstants.PHA_GL_001, "分页参数不能为空");
        if (request.getPurposeLocationId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "purposeLocationId 不能为空");
        }
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.PHA_GL_101, "机构上下文缺失");
        Set<Long> allowed = this.resolveGatedPharmacyLocationIdsForPharmacyGate();
        this.assertPharmacyLocationAllowed(request.getPurposeLocationId(), allowed);
        this.assertProductTableNameWhitelistForPharmacyGainLossSelection(request.getProductTableName());
        // Pre：组装库存目录分页查询
        InventoryItemPageQuery invQuery = new InventoryItemPageQuery();
        invQuery.setLocationId(request.getPurposeLocationId());
        invQuery.setItemTable(request.getProductTableName().trim());
        // —— 前台可选：true 仅返回选品库位账面量>0 的批号行；false/未传不过滤数量。——
        invQuery.setPositiveQuantityOnly(request.getPositiveQuantityOnly());
        PageQueryBinder.bind(request, invQuery);
        Pageable pageable = PageRequest.of(
            request.springPageIndex(), request.getBoundedPageSize(), Sort.by(Sort.Direction.ASC, FieldNameConstants.ID));
        try {
            // Cmd：分页查询现库库存行
            Page<InventoryItemModel> page = inventoryItemProductSelectionPageLoader.page(invQuery, pageable);
            List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
            for (InventoryItemModel inv : page.getContent()) {
                if (inv == null || inv.getItemId() == null || StringUtils.isEmpty(inv.getItemTable())) {
                    continue;
                }
                ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
                lookup.setProductDefinitionId(inv.getItemId());
                lookup.setProductTableName(inv.getItemTable().trim());
                lookups.add(lookup);
            }
            Map<String, ProductDefinitionDisplayDto> products = new HashMap<>();
            if (!lookups.isEmpty()) {
                try {
                    products = productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
                } catch (RuntimeException ex) {
                    log.warn("batchGetProductByIds failed for gainloss selection", ex);
                }
            }
            String itemTable = request.getProductTableName().trim();
            LinkedHashSet<Long> pageItemIds = new LinkedHashSet<>();
            for (InventoryItemModel inv : page.getContent()) {
                if (inv != null && inv.getItemId() != null) {
                    pageItemIds.add(inv.getItemId());
                }
            }
            Map<Long, BigDecimal> availableQtyByInventoryItemId = new HashMap<>();
            if (!pageItemIds.isEmpty()) {
                // Pre：inventoryItemId 行级回填账面量，禁止跨货位按批号汇总
                List<InventoryCatalogAvailabilityRowModel> availRows =
                    this.inventoryItemQueryService.findWarehouseOperableCatalogRowsForOrder(
                        itemTable, new ArrayList<>(pageItemIds), List.of(request.getPurposeLocationId()));
                for (InventoryCatalogAvailabilityRowModel ar : availRows) {
                    if (ar == null || ar.getId() == null || ar.getQuantity() == null) {
                        continue;
                    }
                    if (!Objects.equals(ar.getLocationId(), request.getPurposeLocationId())) {
                        continue;
                    }
                    availableQtyByInventoryItemId.put(ar.getId(), ar.getQuantity());
                }
            }
            ProductDefinitionSelectionTerminologyMaps terminologyMaps =
                this.productDefinitionDisplayTerminologyAssembler.loadSelectionTerminologyMaps();
            List<ProductDefinitionItemDto> records = new ArrayList<>();
            for (InventoryItemModel inv : page.getContent()) {
                if (inv == null) {
                    continue;
                }
                String key = ProductDefinitionKeyUtil.buildCompositeKey(inv.getItemTable(), inv.getItemId());
                ProductDefinitionDisplayDto pr = products.get(key);
                ProductDefinitionItemDto dto = gainLossMapper.toProductDefinitionItemDtoFromInventory(inv, pr);
                if (inv.getId() != null) {
                    BigDecimal avail = availableQtyByInventoryItemId.get(inv.getId());
                    if (avail == null) {
                        avail = BigDecimal.ZERO;
                    }
                    dto.setAvailableQuantity(avail);
                } else {
                    dto.setAvailableQuantity(BigDecimal.ZERO);
                }
                BigDecimal lotCostUnit = null;
                if (StringUtils.isNotEmpty(inv.getLotNumber())) {
                    // 选品场景读批号维当前进价，仅作新建行计价辅助（非历史单据槽价）
                    lotCostUnit = this.chargeItemDefinitionQueryService.resolveFirstLotNumberCostPriceValue(
                        inv.getItemTable(), inv.getItemId(), inv.getLotNumber().trim());
                }
                dto.setPurchaseUnitPrice(lotCostUnit);
                BigDecimal retailUnit = null;
                if (StringUtils.isNotEmpty(inv.getLotNumber())) {
                    retailUnit = this.chargeItemDefinitionQueryService.resolveFirstLotNumberPriceValue(
                        inv.getItemTable(), inv.getItemId(), inv.getLotNumber().trim());
                }
                dto.setRetailPrice(retailUnit);
                ProductDefinitionCatalogEditorHintsDto hints =
                    ProductDefinitionCatalogEditorHintsAssembler.fromDisplayDto(pr, terminologyMaps);
                if (hints != null) {
                    List<ProductDefinitionCatalogUnitBandDto> bands = hints.getUnitBands();
                    dto.setUnitBands(bands);
                    // —— 库存流转选品槽锚仅 LOT_NUMBER_COST；无批号价不灌目录 PURCHASE。——
                    ProductDefinitionCatalogUnitBandsAssembler.applyInboundWarehouseBandPrices(
                        bands, pr, lotCostUnit);
                }
                records.add(dto);
            }
            // Asm：选品分页行货位 id/名称 enrich
            this.supplyLineLocationStoreNameEnrichSupport.enrichPickRows(
                records,
                InventorySupplyLineLocationStoreNameEnrichSupport.pickRowStoreIdGetter(
                    null,
                    ProductDefinitionItemDto::getPurposeLocationStoreId,
                    ProductDefinitionItemDto::getLocationStoreId),
                ProductDefinitionItemDto::setLocationStoreId,
                ProductDefinitionItemDto::setLocationStoreName);
            // Asm：映射选品分页并增强可用量与价带
            return PagedResultBuilder.build(new PageProductsForPharmacyGainLossResponse(), records, page);
        } catch (RuntimeException ex) {
            log.warn("pageProductsForPharmacyGainLoss failed", ex);
            throw new BusinessException(ErrorCodeConstants.PHA_GL_102, "损益选品查询失败");
        }
    }

    /** 列表行回填损益药房展示名。 */
    private void enrichPharmacyGainLossListPurposeLocationNames(List<PharmacyGainLossListRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> purposeIds = new HashSet<>();
        for (PharmacyGainLossListRowDto row : rows) {
            if (row != null && row.getPurposeLocationId() != null) {
                purposeIds.add(row.getPurposeLocationId());
            }
        }
        Map<Long, String> nameById = new HashMap<>();
        // 批量解析药房名称，避免列表行 N+1
        for (Long pid : purposeIds) {
            Optional<Location> locOpt = this.locationQueryService.findOptionalById(pid);
            if (locOpt.isEmpty()) {
                continue;
            }
            Location loc = locOpt.get();
            if (StringUtils.isNotEmpty(loc.getName())) {
                nameById.put(pid, loc.getName().trim());
            }
        }
        for (PharmacyGainLossListRowDto row : rows) {
            if (row == null || row.getPurposeLocationId() == null) {
                continue;
            }
            row.setPurposeLocationName(nameById.get(row.getPurposeLocationId()));
        }
    }

    /** 列表行回填供应状态中文展示。 */
    private void enrichPharmacyGainLossListStatusEnumText(List<PharmacyGainLossListRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (PharmacyGainLossListRowDto row : rows) {
            if (row == null || StringUtils.isEmpty(row.getStatusEnum())) {
                continue;
            }
            SupplyStatus st = EnumUtil.fromCode(SupplyStatus.class, row.getStatusEnum().trim());
            if (st != null) {
                // 枚举展示名供前端直接渲染
                row.setStatusEnumText(st.getDisplay());
            }
        }
    }

    /** 列表行回填申请人、审批人姓名（按 busNo 取最新申请行作表头）。 */
    private void enrichPharmacyGainLossListDisplayNames(List<PharmacyGainLossListRowDto> rows, List<SupplyRequestModel> detailLines) {
        if (rows == null || rows.isEmpty() || detailLines == null || detailLines.isEmpty()) {
            return;
        }
        Map<String, Long> busNoToApplicantId = new HashMap<>();
        Map<String, Long> busNoToApproverId = new HashMap<>();
        Map<String, SupplyRequestModel> headByBusNo = new LinkedHashMap<>();
        // 同 busNo 取 applyTime 最新行作表头，对齐列表聚合口径
        for (SupplyRequestModel line : detailLines) {
            if (line == null || StringUtils.isEmpty(line.getBusNo())) {
                continue;
            }
            String bn = line.getBusNo().trim();
            SupplyRequestModel existing = headByBusNo.get(bn);
            if (existing == null) {
                headByBusNo.put(bn, line);
            } else {
                LocalDateTime existingApply = existing.getApplyTime();
                LocalDateTime lineApply = line.getApplyTime();
                if (lineApply != null) {
                    if (existingApply == null || lineApply.isAfter(existingApply)) {
                        headByBusNo.put(bn, line);
                    }
                }
            }
        }
        for (Map.Entry<String, SupplyRequestModel> e : headByBusNo.entrySet()) {
            SupplyRequestModel head = e.getValue();
            if (head == null) {
                continue;
            }
            String bn = e.getKey();
            if (head.getApplicantId() != null) {
                busNoToApplicantId.put(bn, head.getApplicantId());
            }
            if (head.getApproverId() != null) {
                busNoToApproverId.put(bn, head.getApproverId());
            }
        }
        Set<Long> practitionerIds = new HashSet<>();
        practitionerIds.addAll(busNoToApplicantId.values());
        practitionerIds.addAll(busNoToApproverId.values());
        Map<Long, String> practitionerNameById = new HashMap<>();
        for (Long pid : practitionerIds) {
            if (pid == null) {
                continue;
            }
            Practitioner pr = this.practitionerQueryService.findById(pid);
            if (pr != null && StringUtils.isNotEmpty(pr.getName())) {
                practitionerNameById.put(pid, pr.getName());
            }
        }
        for (PharmacyGainLossListRowDto row : rows) {
            if (row == null || StringUtils.isEmpty(row.getBusNo())) {
                continue;
            }
            String bn = row.getBusNo().trim();
            Long aid = busNoToApplicantId.get(bn);
            if (aid != null) {
                String name = practitionerNameById.get(aid);
                if (name != null) {
                    row.setApplicantName(name);
                }
            }
            Long approverId = busNoToApproverId.get(bn);
            if (approverId != null) {
                String name = practitionerNameById.get(approverId);
                if (name != null) {
                    row.setApproverName(name);
                }
            }
        }
    }

    /** 详情明细回填产品名、规格、账面量（同批号同库位汇总）。 */
    private void enrichPharmacyGainLossDetailLines(
        List<PharmacyGainLossDetailLineDto> detailLines,
        List<SupplyRequestModel> supplyLines,
        Map<String, ProductDefinitionDisplayDto> products) {
        if (detailLines == null || detailLines.isEmpty() || supplyLines == null) {
            return;
        }
        Map<Long, SupplyRequestModel> lineById = new HashMap<>();
        for (SupplyRequestModel line : supplyLines) {
            if (line != null && line.getId() != null) {
                lineById.put(line.getId(), line);
            }
        }
        Long purposeLocationId = null;
        if (!supplyLines.isEmpty() && supplyLines.get(0) != null) {
            purposeLocationId = supplyLines.get(0).getPurposeLocationId();
        }
        List<Long> locationIds = new ArrayList<>();
        if (purposeLocationId != null) {
            locationIds.add(purposeLocationId);
        }
        for (PharmacyGainLossDetailLineDto dto : detailLines) {
            if (dto == null || dto.getLineId() == null) {
                continue;
            }
            SupplyRequestModel src = lineById.get(dto.getLineId());
            if (src == null) {
                continue;
            }
            String key = ProductDefinitionKeyUtil.buildCompositeKey(src.getItemTable(), src.getItemId());
            ProductDefinitionDisplayDto pr = products.get(key);
            if (pr != null) {
                dto.setProductName(pr.getProductName());
                dto.setSpecification(pr.getTotalVolume());
                dto.setManufacturer(pr.getManufacturer());
            }
            if (purposeLocationId == null || StringUtils.isEmpty(src.getItemTable()) || src.getItemId() == null) {
                // 缺库位或物品键时账面量无法计算，展示零
                dto.setBookQuantity(BigDecimal.ZERO);
                continue;
            }
            String itemTable = src.getItemTable().trim();
            List<Long> itemIds = List.of(src.getItemId());
            // Pre：库房账面量回填（不过期、不剔锁定；药库/药房/科室同口径）
            List<InventoryCatalogAvailabilityRowModel> availRows =
                this.inventoryItemQueryService.findWarehouseBookCatalogRowsForOrder(itemTable, itemIds, locationIds);
            String normLot = InventoryItemQueryService.normalizeLotNumberForAvailabilityMatch(src.getLotNumber());
            BigDecimal bookQty = BigDecimal.ZERO;
            for (InventoryCatalogAvailabilityRowModel ar : availRows) {
                if (ar == null || ar.getQuantity() == null) {
                    continue;
                }
                if (!Objects.equals(ar.getLocationId(), purposeLocationId)) {
                    continue;
                }
                if (!Objects.equals(ar.getItemId(), src.getItemId())) {
                    continue;
                }
                String arLot = InventoryItemQueryService.normalizeLotNumberForAvailabilityMatch(ar.getLotNumber());
                if (!normLot.equals(arLot)) {
                    continue;
                }
                bookQty = bookQty.add(ar.getQuantity());
            }
            dto.setBookQuantity(bookQty);
        }
    }

    /** 详情明细目录价带与持久化行价对齐（BR-PRICE-SRC-001：仅用 supplyLine.price）。 */
    private void enrichPharmacyGainLossDetailLinesCatalogPricing(List<PharmacyGainLossDetailLineDto> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        for (PharmacyGainLossDetailLineDto dto : lines) {
            if (dto == null) {
                continue;
            }
            ProductDefinitionCatalogEditorHintsDto cat = dto.getProductCatalog();
            if (cat == null) {
                continue;
            }
            ProductDefinitionCatalogUnitBandsAssembler.enrichWarehouseDetailCatalogFromPersistedSupplyLinePrice(
                cat, dto.getPrice(), dto.getUnitCode(), null);
        }
    }

    /** 校验损益药房在管辖 Gate 内且为启用中药房形态。 */
    private void assertPharmacyGainLossPurposeLocationGate(Long purposeLocationId) {
        Set<Long> allowedPharmacies = this.resolveGatedPharmacyLocationIdsForPharmacyGate();
        this.assertPharmacyLocationAllowed(purposeLocationId, allowedPharmacies);
    }

    /** 当前用户可见的启用中药房位置 id 集合。 */
    private Set<Long> resolveGatedPharmacyLocationIdsForPharmacyGate() {
        return this.managedLocationIdsResolver.gatedLocationIdsFromActive(
            this.locationQueryService.listAllActivePharmacies());
    }

    /** 断言库位在允许集合内且形态/状态为启用中药房。 */
    private void assertPharmacyLocationAllowed(Long locationId, Set<Long> allowed) {
        this.managedLocationIdsResolver.assertLocationInManagedGate(
            locationId, allowed, ErrorCodeConstants.PHA_GL_002, "药房位置不在当前用户可选药房范围");
        if (locationId == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_002, "药房位置不在当前用户可选药房范围");
        }
        Optional<Location> locOpt = locationQueryService.findOptionalById(locationId);
        if (locOpt.isEmpty()
            || !LocationForm.PHARMACY.getCode().equals(locOpt.get().getFormEnum())
            || !LocationStatus.ACTIVE.getCode().equals(locOpt.get().getStatusEnum())) {
            // 非启用中药房禁止作为损益位置
            throw new BusinessException(ErrorCodeConstants.PHA_GL_002, "损益位置须为启用中的药房");
        }
    }

    /** 校验损益明细必填字段与物品表白名单。 */
    private void assertPharmacyGainLossLinesFields(List<PharmacyGainLossLineDto> lines) {
        if (lines == null) {
            return;
        }
        for (PharmacyGainLossLineDto line : lines) {
            if (line == null) {
                continue;
            }
            if (line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "损益明细须包含有效物品表与主键");
            }
            if (StringUtils.isEmpty(line.getUnitCode())) {
                throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "损益明细单位不能为空");
            }
            if (line.getGainLossQuantity() == null
                || line.getGainLossQuantity().compareTo(BigDecimal.ZERO) == 0) {
                throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "盈亏数量不能为空或为 0（正报溢、负报损）");
            }
            if (line.getActualQuantity() != null && line.getActualQuantity().compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "实盘数量不能为负");
            }
            if (line.getOccurrenceTime() == null) {
                throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "损益明细制单时间不能为空");
            }
            String table = line.getItemTable().trim();
            if (!TableNameConstants.MED_MEDICATION_DEFINITION.equals(table)
                && !TableNameConstants.ADM_DEVICE_DEFINITION.equals(table)) {
                throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "物品表非法");
            }
        }
    }

    /** busNo 非空门禁。 */
    private void gateBusNo(String busNo) {
        if (StringUtils.isEmpty(busNo)) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "busNo 不能为空");
        }
    }

    /** 断言供应请求行均为药房损益类型。 */
    private void assertPharmacyGainLoss(List<SupplyRequestModel> lines) {
        for (SupplyRequestModel line : lines) {
            if (line == null) {
                continue;
            }
            if (!SupplyType.PHARMACY_GAIN_LOSS.getCode().equals(line.getTypeEnum())) {
                // 类型不匹配时拒绝继续编排，防止串单
                throw new BusinessException(ErrorCodeConstants.PHA_GL_103, "单据类型非药房损益单");
            }
        }
    }

    /** 读取表头供应状态枚举；单号不存在时返回 null。 */
    private SupplyStatus loadHeadSupplyStatus(String busNo) {
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(busNo);
        List<SupplyRequestModel> lines = supplyRequestQueryService.getSupplyByBusNo(q);
        if (lines.isEmpty()) {
            return null;
        }
        String statusCode = lines.get(0).getStatusEnum();
        if (StringUtils.isEmpty(statusCode)) {
            return null;
        }
        return EnumUtil.fromCode(SupplyStatus.class, statusCode.trim());
    }

    /** 选品物品表须为药品或器械定义表。 */
    private void assertProductTableNameWhitelistForPharmacyGainLossSelection(String raw) {
        if (StringUtils.isEmpty(raw)) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "productTableName 不能为空");
        }
        String table = raw.trim();
        if (!TableNameConstants.MED_MEDICATION_DEFINITION.equals(table)
            && !TableNameConstants.ADM_DEVICE_DEFINITION.equals(table)) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_001, "productTableName 非法");
        }
    }

    /** 库存匹配用批号规范化（空批号统一为空串）。 */
    private String resolveLotNumberForPharmacyGainLossInventory(String lotNumber) {
        if (StringUtils.isEmpty(lotNumber)) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        return lotNumber.trim();
    }

    /** 从批量产品读模型解析行展示名称。 */
    private String resolveProductName(SupplyRequestModel line, Map<String, ProductDefinitionDisplayDto> productByKey) {
        if (line == null || StringUtils.isEmpty(line.getItemTable()) || line.getItemId() == null) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        String key = ProductDefinitionKeyUtil.buildCompositeKey(line.getItemTable(), line.getItemId());
        ProductDefinitionDisplayDto pr = productByKey.get(key);
        if (pr == null || StringUtils.isEmpty(pr.getProductName())) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "产品定义缺失，无法解析展示名称");
        }
        return pr.getProductName().trim();
    }

    /** 库存动账拆零单位：优先行单位，否则取产品定义拆零单位。 */
    private String resolveSplitUnitCode(SupplyRequestModel line, ProductDefinitionDisplayDto product) {
        if (product == null || StringUtils.isEmpty(product.getSplitUnitCode())) {
            throw new BusinessException(ErrorCodeConstants.PHA_GL_104, "产品定义缺失或缺少拆零单位编码");
        }
        if (line != null && StringUtils.isNotEmpty(line.getUnitCode())) {
            return line.getUnitCode().trim();
        }
        return product.getSplitUnitCode().trim();
    }

    /** 将领域 SUPPLY_REQUEST_INVALID_ARGUMENT 映射为药房损益业务错误码。 */
    private BusinessException mapSupplyWorkflowException(BusinessException ex, String defaultCode) {
        if (ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT.equals(ex.getErrorCode())) {
            return new BusinessException(defaultCode, ex.getMessage());
        }
        return ex;
    }

    /** 同意编排异常映射：重复同意 → PHA_GL_104，其余参数类 → PHA_GL_003。 */
    private BusinessException mapAgreeException(BusinessException ex) {
        if (ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT.equals(ex.getErrorCode())) {
            String msg = ex.getMessage();
            if (msg != null && msg.contains("已同意")) {
                return new BusinessException(ErrorCodeConstants.PHA_GL_104, msg);
            }
            return new BusinessException(ErrorCodeConstants.PHA_GL_003, msg);
        }
        return ex;
    }

    /** 建单/改单库位类领域异常映射为 PHA_GL_002 或 PHA_GL_001。 */
    private BusinessException mapPharmacyGainLossLocationException(BusinessException ex) {
        if (ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT.equals(ex.getErrorCode())) {
            String msg = ex.getMessage();
            if (msg != null && (msg.contains("库房") || msg.contains("位置") || msg.contains("药房"))) {
                return new BusinessException(ErrorCodeConstants.PHA_GL_002, msg);
            }
            return new BusinessException(ErrorCodeConstants.PHA_GL_001, msg);
        }
        return ex;
    }
}
