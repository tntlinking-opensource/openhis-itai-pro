/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.pharmacy.locationallocation.service;

import com.zxplat.application.inventory.shared.support.InventorySupplyLineLocationStoreAssertSupport;
import com.zxplat.application.inventory.shared.support.InventorySupplyLineLocationStoreNameEnrichSupport;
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
import com.zxplat.application.inventory.warehouse.inboundreceipt.mapper.InventoryWarehouseInboundReceiptMapper;
import com.zxplat.application.inventory.pharmacy.locationallocation.dto.LocationAllocationProductRowDto;
import com.zxplat.application.inventory.pharmacy.locationallocation.dto.LocationAllocationDetailLineDto;
import com.zxplat.application.inventory.pharmacy.locationallocation.dto.LocationAllocationLineDto;
import com.zxplat.application.inventory.pharmacy.locationallocation.dto.LocationAllocationListRowDto;
import com.zxplat.application.inventory.pharmacy.locationallocation.mapper.InventoryPharmacyLocationAllocationMapper;
import com.zxplat.application.inventory.pharmacy.locationallocation.request.*;
import com.zxplat.application.inventory.pharmacy.locationallocation.response.*;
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
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.InventoryPharmacyConstants;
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
import com.zxplat.domain.workflow.supplyrequest.entity.SupplyRequest;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestModel;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestValidationModel;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestDomainService;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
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
 * 药房货位分配单（{@link SupplyType#PHARMACY_LOCATION_ALLOCATION}，AS-INV-PHA-012）应用编排。
 *
 * <p>建单/改单 → 提交 → agree → {@code createTransferDelivery} + 同库源减目增；不进财务审批白名单。</p>
 *
 * <p>HTTP 前缀 {@code inventoryPharmacyLocationAllocation}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryPharmacyLocationAllocationAppService {

    private final CurrentManagedOrganizationIdsResolver managedOrganizationIdsResolver;
    private final CurrentPractitionerResolver currentPractitionerResolver;
    private final PageWindowGate pageWindowGate;
    private final SupplyRequestDomainService supplyRequestDomainService;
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
    private final InventoryPharmacyLocationAllocationMapper locationAllocationMapper;
    /** 目的货位首次建库存项时复用进货侧命令装配。 */
    private final InventoryWarehouseInboundReceiptMapper inboundReceiptMapper;
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;
    private final LocationStoreSupport locationStoreSupport;
    /** 供应明细行货位写门禁。 */
    private final InventorySupplyLineLocationStoreAssertSupport supplyLineLocationStoreAssertSupport;
    /** 详情行货位 id→名称（含源侧空=库房级）。 */
    private final InventorySupplyLineLocationStoreNameEnrichSupport supplyLineLocationStoreNameEnrichSupport;

    /**
     * 加载库房单据页主数据（管辖药房、枚举选项、制单人员等）。
     *
     * @param request 页初始化请求；机构上下文由服务端解析
     * @return 下拉选项与字典项
     */
    public LoadLocationAllocationFormInitResponse loadLocationAllocationFormInit(LoadLocationAllocationFormInitRequest request) {
        Long resolvedOrg = managedOrganizationIdsResolver.requireSessionOrganizationUnitId(
            ErrorCodeConstants.PHA_LA_101, "机构上下文缺失");
        try {
            // Gate：机构会话上下文
            // Pre：装载管辖范围内启用位置与角色人员
            // Asm：Mapper 映射页初始化响应
            List<Location> pharmacies = locationQueryService.listAllActivePharmacies();
            List<Location> pharmaciesWithActiveStore = new ArrayList<>();
            for (Location loc : pharmacies) {
                if (loc == null || loc.getId() == null) {
                    continue;
                }
                // 未启用货位的药房不出现在 init 下拉
                if (locationQueryService.hasActiveStoreUnder(loc.getId())) {
                    pharmaciesWithActiveStore.add(loc);
                }
            }
            List<Location> gatedLocations =
                this.managedLocationIdsResolver.narrowActiveLocationsByManaged(pharmaciesWithActiveStore);
            List<Practitioner> pharmacists = this.practitionerRoleScopeLoader.listActivePractitionersForInventoryDocHandlerRole(
                PlatformRoleCodeConstants.ROLE_PHARMACIST, resolvedOrg);
            List<Practitioner> warehouseKeepers = this.practitionerRoleScopeLoader.listActivePractitionersForInventoryDocHandlerRole(
                PlatformRoleCodeConstants.ROLE_WAREHOUSE, resolvedOrg);
            return locationAllocationMapper.toLoadLocationAllocationFormInitResponse(
                locationAllocationMapper.toOptionDtoListFromLocations(gatedLocations),
                locationAllocationMapper.toOptionDtoListInboundItemTableTypes(),
                locationAllocationMapper.toOptionDtoListSupplyStatuses(),
                locationAllocationMapper.toOptionDtoListFromPractitioners(pharmacists),
                locationAllocationMapper.toOptionDtoListFromPractitioners(warehouseKeepers));
        } catch (RuntimeException ex) {
            log.warn("loadLocationAllocationFormInit failed", ex);
            throw new BusinessException(ErrorCodeConstants.PHA_LA_101, "货位分配页主数据加载失败");
        }
    }

    /**
     * 分页查询库房单据列表（按 busNo 聚合展示）。
     *
     * @param request 含分页窗口、库房与状态筛选
     * @return 聚合后的列表行与分页元数据
     */
    public PageLocationAllocationsResponse pageLocationAllocations(PageLocationAllocationsRequest request) {
        // Gate：请求体、分页窗口与机构上下文
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "请求不能为空");
        }
        // Pre：组装列表查询与库房门禁
        pageWindowGate.requireNonNullPageWindow(request, ErrorCodeConstants.PHA_LA_001, "分页参数不能为空");
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.PHA_LA_101, "机构上下文缺失");
        Set<Long> allowedPharmacies = this.resolveGatedPharmacyLocationIdsForPharmacyGate();
        SupplyRequestDocumentListQuery listQuery = new SupplyRequestDocumentListQuery();
        listQuery.setTypeEnum(SupplyType.PHARMACY_LOCATION_ALLOCATION.getCode());
        if (request.getPurposeLocationId() != null) {
            if (Long.valueOf(InventoryPharmacyConstants.ALL_PHARMACIES_LIST_FILTER_LOCATION_ID).equals(request.getPurposeLocationId())) {
                // 列表筛「全部药房」：无可见库位时用占位 id，避免误查全机构
                if (allowedPharmacies.isEmpty()) {
                    listQuery.setPurposeLocationIds(List.of(InventoryPharmacyConstants.LIST_FILTER_NO_VISIBLE_PHARMACY_PLACEHOLDER_ID));
                } else {
                    listQuery.setPurposeLocationIds(new ArrayList<>(allowedPharmacies));
                }
            } else {
                this.assertPharmacyLocationAllowed(request.getPurposeLocationId(), allowedPharmacies);
                listQuery.setPurposeLocationId(request.getPurposeLocationId());
            }
        }
        if (StringUtils.isNotEmpty(request.getStatusEnum())) {
            SupplyStatus st = EnumUtil.fromCode(SupplyStatus.class, request.getStatusEnum().trim());
            if (st == null) {
                // 状态筛选须为持久化 SupplyStatus code
                throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "statusEnum 非法");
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
            // Cmd：领域分页查询供应请求并按 busNo 聚合
            long mergedTotal = this.supplyRequestQueryService.countDistinctBusNo(listQuery);
            List<String> busNos = this.supplyRequestQueryService.listDistinctBusNoPage(listQuery);
            List<SupplyRequestModel> lines = this.supplyRequestQueryService.listByBusNosWithFilter(listQuery, busNos);
            List<LocationAllocationListRowDto> records = this.locationAllocationMapper.toLocationAllocationListAggregated(busNos, lines);
            this.enrichLocationAllocationListDisplayNames(records, lines);
            this.enrichLocationAllocationListPurposeLocationNames(records);
            this.enrichLocationAllocationListStatusEnumText(records);
            int pageNo = request.getPageNo().intValue();
            int pageSize = listQuery.getBoundedPageSize();
            // Asm：聚合 busNo 行并映射分页响应
            return this.locationAllocationMapper.toPageLocationAllocationsAggregatedResponse(mergedTotal, pageNo, pageSize, records);
        } catch (RuntimeException ex) {
            log.warn("pageLocationAllocations failed", ex);
            throw new BusinessException(ErrorCodeConstants.PHA_LA_102, "货位分配单列表查询失败");
        }
    }

    /**
     * 按 busNo 回读单据详情（含明细行与展示增强）。
     *
     * @param request 含业务单号 busNo
     * @return 单头与明细
     */
    public GetLocationAllocationDetailResponse getLocationAllocationDetail(GetLocationAllocationDetailRequest request) {
        // Gate：busNo 非空方可回读货位分配单
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "busNo 不能为空");
        }
        // Pre：按 busNo 回读供应请求行
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(request.getBusNo().trim());
        List<SupplyRequestModel> lines = supplyRequestQueryService.getSupplyByBusNo(q);
        if (lines.isEmpty()) {
            // 单号不存在或已软删，拒绝伪造详情
            throw new BusinessException(ErrorCodeConstants.PHA_LA_103, "货位分配单不存在");
        }
        this.assertPharmacyLocationAllocation(lines);
        // Pre：批量预取产品读模型，供明细展示与目录提示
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
            log.warn("batchGetProductByIds degraded for locationAllocation detail", ex);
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
        GetLocationAllocationDetailResponse res = locationAllocationMapper.toGetLocationAllocationDetailResponse(lines, hints);
        SupplyRequestModel head = lines.get(0);
        if (head.getPurposeLocationId() != null) {
            Optional<Location> locOpt = locationQueryService.findOptionalById(head.getPurposeLocationId());
            if (locOpt.isPresent() && StringUtils.isNotEmpty(locOpt.get().getName())) {
                res.setPurposeLocationName(locOpt.get().getName().trim());
            }
        }
        // Asm：回填账面量、目录价带等展示增强
        this.enrichLocationAllocationDetailLines(res.getLines(), lines, products);
        this.enrichLocationAllocationDetailLinesCatalogPricing(res.getLines());
        // Asm：货位 id→名称；源空写「库房级」，避免只读列空白/露主键
        this.supplyLineLocationStoreNameEnrichSupport.enrichDualSideNames(
            res.getLines(),
            LocationAllocationDetailLineDto::getSourceLocationStoreId,
            LocationAllocationDetailLineDto::getPurposeLocationStoreId,
            LocationAllocationDetailLineDto::setSourceLocationStoreName,
            LocationAllocationDetailLineDto::setPurposeLocationStoreName);
        return res;
    }

    /**
     * 新建库房单据草稿并落库供应请求。
     *
     * @param request 单头、明细与库房门禁字段
     * @return 新建后的 busNo
     */
    public CreateLocationAllocationResponse createLocationAllocation(CreateLocationAllocationRequest request) {
        // Gate：请求体、明细与库房/供应商门禁
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "请求不能为空");
        }
        if (request.getLines() == null || request.getLines().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "货位分配明细不能为空");
        }
        if (request.getPurposeLocationId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "purposeLocationId 不能为空");
        }
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.PHA_LA_101, "机构上下文缺失");
        this.assertLocationAllocationPurposeLocationGate(request.getPurposeLocationId());
        this.supplyLineLocationStoreAssertSupport.assertDualSideLinesStoresForWrite(
            request.getPurposeLocationId(),
            request.getPurposeLocationId(),
            request.getLines(),
            LocationAllocationLineDto::getSourceLocationStoreId,
            LocationAllocationLineDto::getPurposeLocationStoreId);
        if (request.getPractitionerId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "经手人不能为空");
        }
        this.assertLocationAllocationLinesFields(request.getLines());
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_LA_101, "用户未登录");
        Long applicantId = this.requirePharmacyPreparerPractitionerId(
            ErrorCodeConstants.PHA_LA_101,
            "用户未登录",
            "当前用户未绑定医务人员档案，无法制单");
        try {
            // Cmd：组装 Create 命令并调用领域写服务
            String busNo = supplyRequestDomainService.createLocationAllocation(
                locationAllocationMapper.toCreateLocationAllocationCommand(request, operatorId, applicantId, null));
            // Asm：返回 busNo
            return locationAllocationMapper.toCreateLocationAllocationResponse(busNo);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "货位分配参数不合法：" + ex.getMessage());
        } catch (BusinessException ex) {
            throw this.mapLocationAllocationLocationException(ex);
        }
    }


    /**
     * 更新可编辑态单（全量明细覆盖，同号软删重插）。
     *
     * <p>待审核、驳回、已撤回可修订（与 {@link SupplyRequest#assertLocationAllocationLinesRevisable} 一致）；领域修订见
     * {@link SupplyRequestDomainService#createLocationAllocation} 首行带 busNo 分支。</p>
     *
     * @param request 含 busNo、明细与库位
     * @return 更新后的 busNo（与请求相同）
     */
    public UpdateLocationAllocationResponse updateLocationAllocation(UpdateLocationAllocationRequest request) {
        // Gate：busNo、明细与库位不可为空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "busNo 不能为空");
        }
        if (request.getLines() == null || request.getLines().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "货位分配明细不能为空");
        }
        if (request.getPurposeLocationId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "purposeLocationId 不能为空");
        }
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.PHA_LA_101, "机构上下文缺失");
        this.assertLocationAllocationPurposeLocationGate(request.getPurposeLocationId());
        this.supplyLineLocationStoreAssertSupport.assertDualSideLinesStoresForWrite(
            request.getPurposeLocationId(),
            request.getPurposeLocationId(),
            request.getLines(),
            LocationAllocationLineDto::getSourceLocationStoreId,
            LocationAllocationLineDto::getPurposeLocationStoreId);
        // Pre：回读存量并校验单据类型与可修订态
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(request.getBusNo().trim());
        List<SupplyRequestModel> existing = supplyRequestQueryService.getSupplyByBusNo(q);
        if (existing == null || existing.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_103, "货位分配单不存在");
        }
        this.assertPharmacyLocationAllocation(existing);
        // 同单任一行非可修订态则整单禁止编辑（与领域 assertLocationAllocationLinesRevisable 对齐）
        for (SupplyRequestModel row : existing) {
            if (row == null) {
                continue;
            }
            if (!SupplyRequest.isRevisableSupplyStatusCode(row.getStatusEnum())) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_004, "当前状态不允许编辑货位分配单");
            }
        }
        if (request.getPractitionerId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "经手人不能为空");
        }
        this.assertLocationAllocationLinesFields(request.getLines());
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_LA_101, "用户未登录");
        Long applicantId = this.requirePharmacyPreparerPractitionerId(
            ErrorCodeConstants.PHA_LA_101,
            "用户未登录",
            "当前用户未绑定医务人员档案，无法制单");
        try {
            // Cmd：组装修订命令并调用领域写服务
            String busNo = supplyRequestDomainService.createLocationAllocation(
                locationAllocationMapper.toCreateLocationAllocationCommand(request, operatorId, applicantId));
            return locationAllocationMapper.toUpdateLocationAllocationResponse(busNo);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "货位分配参数不合法：" + ex.getMessage());
        } catch (OptimisticLockingFailureException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_105, "货位分配单已被并发修改，请刷新后重试", ex);
        } catch (BusinessException ex) {
            throw this.mapLocationAllocationLocationException(ex);
        }
    }

    /**
     * 提交单据进入待审批态。
     *
     * @param request 含业务单号 busNo
     * @return 提交后的展示状态
     */
    public SubmitLocationAllocationApprovalResponse submitLocationAllocationApproval(SubmitLocationAllocationApprovalRequest request) {
        // Gate：busNo 与制单人员档案
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "请求不能为空");
        }
        this.gateBusNo(request.getBusNo());
        Long applicantId = this.requirePharmacyPreparerPractitionerId(
            ErrorCodeConstants.PHA_LA_101,
            "用户未登录",
            "当前用户未绑定医务人员档案，无法提交审批");
        try {
            // Cmd：领域提交审批
            supplyRequestDomainService.submitApproval(
                locationAllocationMapper.toSubmitApprovalCommand(request,
                    currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_LA_101, "用户未登录"),
                    applicantId));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.PHA_LA_003);
        }
        // Asm：映射提交响应
        SupplyStatus st = this.loadHeadSupplyStatus(request.getBusNo().trim());
        return locationAllocationMapper.toSubmitLocationAllocationApprovalResponse(st);
    }

    /**
     * 撤回审批（回到可编辑草稿态）。
     *
     * @param request 含业务单号 busNo
     * @return 撤回后的展示状态
     */
    public WithdrawLocationAllocationApprovalResponse withdrawLocationAllocationApproval(WithdrawLocationAllocationApprovalRequest request) {
        // Gate：busNo 与操作人
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "请求不能为空");
        }
        this.gateBusNo(request.getBusNo());
        try {
            // Cmd：领域撤回审批
            supplyRequestDomainService.withdrawApproval(
                locationAllocationMapper.toWithdrawApprovalCommand(request,
                    currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_LA_101, "用户未登录")));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.PHA_LA_003);
        }
        // Asm：映射撤回响应
        SupplyStatus st = this.loadHeadSupplyStatus(request.getBusNo().trim());
        return locationAllocationMapper.toWithdrawLocationAllocationApprovalResponse(st);
    }

    /**
     * 货位分配单同意编排：领域落已同意态 → 双侧发放 → 源减目增（同库总量不变）。
     *
     * <p>不进财务审批；禁止调入壳单。重复 agree、发放已完成、源量不足等场景抛 {@link ErrorCodeConstants#PHA_LA_104}。</p>
     *
     * @param request 含 busNo；须未重复同意
     * @return 同意后 busNo 与状态 code
     */
    public AgreeLocationAllocationResponse agreeLocationAllocation(AgreeLocationAllocationRequest request) {
        // Gate：busNo 与操作人
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "busNo 不能为空");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_LA_101, "用户未登录");

        // Pre：回读单据并校验类型、审批态与未重复同意
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(request.getBusNo().trim());
        List<SupplyRequestModel> beforeLines = supplyRequestQueryService.getSupplyByBusNo(q);
        if (beforeLines.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_103, "货位分配单不存在");
        }
        this.assertPharmacyLocationAllocation(beforeLines);
        SupplyRequestModel headBefore = beforeLines.get(0);
        if (headBefore == null || !SupplyStatus.APPROVAL.getCode().equals(headBefore.getStatusEnum())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_003, "当前状态不允许审批同意货位分配单");
        }
        SupplyRequestValidationModel validation = supplyRequestQueryService.supplyRequestValidation(request.getBusNo().trim());
        if (Boolean.TRUE.equals(validation.getHasAgreed())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "货位分配单已同意，禁止重复同意");
        }
        List<Long> requestIdsForDeliveryGatePre = new ArrayList<>();
        for (SupplyRequestModel row : beforeLines) {
            if (row != null && row.getId() != null) {
                requestIdsForDeliveryGatePre.add(row.getId());
            }
        }
        Set<Long> duplicateBeforeAgree =
            supplyDeliveryQueryService.findRequestIdsHavingCompletedDelivery(requestIdsForDeliveryGatePre);
        if (!duplicateBeforeAgree.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "供应请求行已存在完成态发放，禁止重复同意货位分配");
        }
        // Pre：同单按源库存键聚合分配量，断言不超过账面可用
        this.assertAgreeSourceAllocationWithinAvailable(beforeLines);

        // Cmd：领域状态机同意货位分配单
        try {
            supplyRequestDomainService.agreeRequest(locationAllocationMapper.toAgreeRequestCommand(request, operatorId));
        } catch (BusinessException ex) {
            throw this.mapAgreeException(ex);
        } catch (OptimisticLockingFailureException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_105, "货位分配单已被并发修改，请刷新后重试", ex);
        }

        // Pre：强制读回 AGREE 行，保证发放/库存编排输入合法
        this.supplyRequestDomainService.flushPendingChanges();
        List<SupplyRequestModel> agreedLines = supplyRequestQueryService.getSupplyByBusNo(q);
        this.assertPharmacyLocationAllocation(agreedLines);
        for (SupplyRequestModel row : agreedLines) {
            if (row == null) {
                continue;
            }
            if (!SupplyStatus.AGREE.getCode().equals(row.getStatusEnum())) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "同意后回读状态异常，中止货位分配编排");
            }
            if (row.getId() == null) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "货位分配明细缺少持久化主键，无法完成编排");
            }
            if (row.getItemQuantity() == null || row.getItemQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "货位分配明细数量无效，无法完成编排");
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
            throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "供应请求行已存在完成态发放，禁止重复同意货位分配");
        }

        // Cmd：双侧调拨发放落库
        try {
            supplyDeliveryDomainService.createTransferDelivery(
                locationAllocationMapper.toCreateTransferDeliveryCommand(agreedLines, operatorId));
        } catch (BusinessException ex) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "货位分配发放落库失败：" + ex.getMessage());
        }

        // Pre：批量产品读模型，供目的侧新建库存行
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
                log.warn("batchGetProductByIds failed during location allocation inventory assemble", ex);
            }
        }

        // Cmd：逐行源减目增（同 location_id）
        for (SupplyRequestModel line : agreedLines) {
            if (line == null || line.getId() == null) {
                continue;
            }
            Long locationId = line.getPurposeLocationId();
            locationStoreSupport.assertStoreForWrite(locationId, line.getSourceLocationStoreId(), "源货位");
            locationStoreSupport.assertStoreForWrite(locationId, line.getPurposeLocationStoreId(), "目的货位");
            String resolvedLot = this.resolveLotNumberForLocationAllocationInventory(line.getLotNumber());
            BigDecimal splitQty = line.getItemQuantity();
            InventoryMatchKey srcKey = new InventoryMatchKey();
            srcKey.setSupplierId(line.getSupplierId());
            srcKey.setLotNumber(resolvedLot);
            srcKey.setLocationId(locationId);
            srcKey.setLocationStoreId(line.getSourceLocationStoreId());
            srcKey.setItemTable(line.getItemTable());
            srcKey.setItemId(line.getItemId());
            Long sourceInventoryId = inventoryItemQueryService.findFirstIdByInventoryMatchKey(srcKey).orElse(null);
            if (sourceInventoryId == null) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "源货位未找到匹配库存行，无法扣减");
            }
            try {
                DecreaseQuantityCommand decCmd =
                    locationAllocationMapper.toDecreaseQuantityCommand(sourceInventoryId, splitQty, false, operatorId);
                inventoryItemDomainService.decreaseQuantity(decCmd);
            } catch (BusinessException ex) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "源货位库存扣减失败：" + ex.getMessage());
            }
            InventoryItemModel srcInv = inventoryItemQueryService.getInventoryItemById(sourceInventoryId);
            Long sourceSupplierId = line.getSupplierId();
            if (srcInv != null && srcInv.getSupplierId() != null) {
                sourceSupplierId = srcInv.getSupplierId();
            }
            InventoryMatchKey dstKey = new InventoryMatchKey();
            dstKey.setSupplierId(sourceSupplierId);
            dstKey.setLotNumber(resolvedLot);
            dstKey.setLocationId(locationId);
            dstKey.setLocationStoreId(line.getPurposeLocationStoreId());
            dstKey.setItemTable(line.getItemTable());
            dstKey.setItemId(line.getItemId());
            Long destInventoryId = inventoryItemQueryService.findFirstIdByInventoryMatchKey(dstKey).orElse(null);
            try {
                if (destInventoryId != null) {
                    IncreaseQuantityCommand incCmd =
                        locationAllocationMapper.toIncreaseQuantityCommand(destInventoryId, splitQty, operatorId);
                    inventoryItemDomainService.increaseQuantity(incCmd);
                } else {
                    String productName = this.resolveProductName(line, productByKey);
                    String key = ProductDefinitionKeyUtil.buildCompositeKey(line.getItemTable(), line.getItemId());
                    ProductDefinitionDisplayDto product = productByKey.get(key);
                    String splitUnitCode = this.resolveSplitUnitCode(line, product);
                    if (sourceSupplierId == null) {
                        throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "源库存行缺少供应商标识，无法在目的货位新建账面");
                    }
                    CreateInventoryItemCommand createCmd = inboundReceiptMapper.toCreateInventoryItemCommand(
                        line,
                        locationId,
                        productName,
                        resolvedLot,
                        splitQty,
                        splitUnitCode,
                        operatorId,
                        product,
                        sourceSupplierId);
                    if (createCmd.getItem() != null) {
                        createCmd.getItem().setLocationStoreId(line.getPurposeLocationStoreId());
                        if (createCmd.getItem().getProductionDate() == null && srcInv != null) {
                            createCmd.getItem().setProductionDate(srcInv.getProductionDate());
                        }
                        if (createCmd.getItem().getExpirationDate() == null && srcInv != null) {
                            createCmd.getItem().setExpirationDate(srcInv.getExpirationDate());
                        }
                    }
                    inventoryItemDomainService.createInventoryItem(createCmd);
                }
            } catch (BusinessException ex) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "目的货位库存增加失败：" + ex.getMessage());
            }
        }
        // Asm：映射同意响应
        return locationAllocationMapper.toAgreeLocationAllocationResponse(
            request.getBusNo().trim(), SupplyStatus.AGREE.getCode());
    }

    /**
     * 同意前：按源库存匹配键聚合分配量并断言不超过账面可用量。
     *
     * @param lines 审批态供应请求行
     */
    private void assertAgreeSourceAllocationWithinAvailable(List<SupplyRequestModel> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        Map<String, BigDecimal> sumBySourceKey = new LinkedHashMap<>();
        for (SupplyRequestModel line : lines) {
            if (line == null || line.getItemQuantity() == null) {
                continue;
            }
            if (line.getItemQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "货位分配明细数量无效");
            }
            String resolvedLot = this.resolveLotNumberForLocationAllocationInventory(line.getLotNumber());
            String key = this.buildSourceAllocationAggregateKey(
                line.getPurposeLocationId(),
                line.getSourceLocationStoreId(),
                line.getItemTable(),
                line.getItemId(),
                resolvedLot,
                line.getSupplierId());
            BigDecimal existing = sumBySourceKey.get(key);
            if (existing == null) {
                existing = BigDecimal.ZERO;
            }
            sumBySourceKey.put(key, existing.add(line.getItemQuantity()));
        }
        for (Map.Entry<String, BigDecimal> entry : sumBySourceKey.entrySet()) {
            BigDecimal needed = entry.getValue();
            SupplyRequestModel sample = this.findFirstLineMatchingSourceKey(lines, entry.getKey());
            if (sample == null) {
                continue;
            }
            String resolvedLot = this.resolveLotNumberForLocationAllocationInventory(sample.getLotNumber());
            InventoryMatchKey matchKey = new InventoryMatchKey();
            matchKey.setSupplierId(sample.getSupplierId());
            matchKey.setLotNumber(resolvedLot);
            matchKey.setLocationId(sample.getPurposeLocationId());
            matchKey.setLocationStoreId(sample.getSourceLocationStoreId());
            matchKey.setItemTable(sample.getItemTable());
            matchKey.setItemId(sample.getItemId());
            BigDecimal available = BigDecimal.ZERO;
            Optional<Long> invIdOpt = inventoryItemQueryService.findFirstIdByInventoryMatchKey(matchKey);
            if (invIdOpt.isPresent()) {
                InventoryItemModel inv = inventoryItemQueryService.getInventoryItemById(invIdOpt.get());
                if (inv != null && inv.getQuantity() != null) {
                    available = inv.getQuantity();
                }
            }
            if (needed.compareTo(available) > 0) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_007, "源货位可用量不足，无法同意货位分配");
            }
        }
    }

    /**
     * 构建源侧库存聚合键（内存分隔串）。
     *
     * @param locationId          库房
     * @param sourceStoreId       源货位
     * @param itemTable           物品表
     * @param itemId              物品 id
     * @param lot                 批号
     * @param supplierId          供应商
     * @return 聚合键
     */
    private String buildSourceAllocationAggregateKey(
        Long locationId,
        Long sourceStoreId,
        String itemTable,
        Long itemId,
        String lot,
        Long supplierId) {
        StringBuilder sb = new StringBuilder();
        sb.append(locationId);
        sb.append('|');
        sb.append(sourceStoreId);
        sb.append('|');
        sb.append(itemTable);
        sb.append('|');
        sb.append(itemId);
        sb.append('|');
        sb.append(lot);
        sb.append('|');
        sb.append(supplierId);
        return sb.toString();
    }

    /**
     * 在明细行中查找与聚合键匹配的首行。
     *
     * @param lines 供应请求行
     * @param aggregateKey 聚合键
     * @return 首行或 null
     */
    private SupplyRequestModel findFirstLineMatchingSourceKey(List<SupplyRequestModel> lines, String aggregateKey) {
        if (lines == null) {
            return null;
        }
        for (SupplyRequestModel line : lines) {
            if (line == null) {
                continue;
            }
            String resolvedLot = this.resolveLotNumberForLocationAllocationInventory(line.getLotNumber());
            String key = this.buildSourceAllocationAggregateKey(
                line.getPurposeLocationId(),
                line.getSourceLocationStoreId(),
                line.getItemTable(),
                line.getItemId(),
                resolvedLot,
                line.getSupplierId());
            if (aggregateKey.equals(key)) {
                return line;
            }
        }
        return null;
    }

    /**
     * 驳回单据并记录原因。
     *
     * @param request 含 busNo 与驳回原因
     * @return 是否驳回成功
     */
    public RejectLocationAllocationResponse rejectLocationAllocation(RejectLocationAllocationRequest request) {
        // Gate：busNo、驳回原因与操作人
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "busNo 不能为空");
        }
        if (StringUtils.isEmpty(request.getRejectReason())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "驳回原因不能为空");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_LA_101, "用户未登录");
        try {
            // Cmd：领域驳回请求
            supplyRequestDomainService.rejectRequest(locationAllocationMapper.toRejectRequestCommand(request, operatorId));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.PHA_LA_003);
        }
        // Asm：映射驳回响应
        return locationAllocationMapper.toRejectLocationAllocationResponse(true);
    }

    /**
     * 删除单据（仅允许草稿/可删态）。
     *
     * @param request 含业务单号 busNo
     * @return 是否删除成功
     */
    public RemoveLocationAllocationResponse removeLocationAllocation(RemoveLocationAllocationRequest request) {
        // Gate：busNo 与操作人
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "请求不能为空");
        }
        this.gateBusNo(request.getBusNo());
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.PHA_LA_101, "用户未登录");
        try {
            // Cmd：领域按 busNo 软删
            supplyRequestDomainService.removeByBusNo(locationAllocationMapper.toRemoveByBusNoCommand(request, operatorId));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.PHA_LA_005);
        }
        // Asm：映射删除响应
        return locationAllocationMapper.toRemoveLocationAllocationResponse(true);
    }

    /**
     * 分页查询单据选品（库存目录可用量）。
     *
     * @param request 含库房、物品表与分页参数
     * @return 选品行与分页元数据
     */
    public PageProductsForLocationAllocationResponse pageProductsForLocationAllocation(PageProductsForLocationAllocationRequest request) {
        // Gate：分页窗口、机构与库房门禁
        pageWindowGate.requireNonNullPageWindow(request, ErrorCodeConstants.PHA_LA_001, "分页参数不能为空");
        if (request.getPurposeLocationId() == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "purposeLocationId 不能为空");
        }
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.PHA_LA_101, "机构上下文缺失");
        Set<Long> allowed = this.resolveGatedPharmacyLocationIdsForPharmacyGate();
        this.assertPharmacyLocationAllowed(request.getPurposeLocationId(), allowed);
        this.assertProductTableNameWhitelistForLocationAllocationSelection(request.getProductTableName());
        // Pre：组装库存目录分页查询（货位分配选品必须按库存行/货位展开，与库存明细同构）
        InventoryItemPageQuery invQuery = new InventoryItemPageQuery();
        invQuery.setLocationId(request.getPurposeLocationId());
        invQuery.setItemTable(request.getProductTableName().trim());
        // —— 前台可选：true 仅返回选品库位账面量>0 的批号行；false/未传不过滤数量。——
        invQuery.setPositiveQuantityOnly(request.getPositiveQuantityOnly());
        PageQueryBinder.bind(request, invQuery);
        Pageable pageable = PageRequest.of(
            request.springPageIndex(), request.getBoundedPageSize(), Sort.by(Sort.Direction.ASC, FieldNameConstants.ID));
        try {
            // Cmd：有关键字时先定品种，再按品种展开本库全部货位行（避免货位行缺助记码被关键字挤掉）
            Page<InventoryItemModel> page = this.pageLocationAllocationInventoryRowsExpandedByStore(invQuery, pageable);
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
                    log.warn("batchGetProductByIds failed for locationAllocation selection", ex);
                }
            }
            String itemTable = request.getProductTableName().trim();
            LinkedHashSet<Long> pageItemIds = new LinkedHashSet<>();
            for (InventoryItemModel inv : page.getContent()) {
                if (inv != null && inv.getItemId() != null) {
                    pageItemIds.add(inv.getItemId());
                }
            }
            // Pre：按库存行主键回填账面量（货位维已在 inventoryItemId 上展开，禁止再按品+批汇总）
            Map<Long, BigDecimal> availableQtyByInventoryItemId = new HashMap<>();
            if (!pageItemIds.isEmpty()) {
                List<InventoryCatalogAvailabilityRowModel> availRows =
                    this.inventoryItemQueryService.findWarehouseBookCatalogRowsForOrder(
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
            List<LocationAllocationProductRowDto> records = new ArrayList<>();
            for (InventoryItemModel inv : page.getContent()) {
                if (inv == null) {
                    continue;
                }
                String key = ProductDefinitionKeyUtil.buildCompositeKey(inv.getItemTable(), inv.getItemId());
                ProductDefinitionDisplayDto pr = products.get(key);
                LocationAllocationProductRowDto dto = locationAllocationMapper.toLocationAllocationProductRowDtoFromInventory(inv, pr);
                // 选品一行=一条库存事实（品+批+货位）；可用量锚 inventoryItemId，与库存明细分行同构
                if (inv.getId() != null) {
                    BigDecimal avail = availableQtyByInventoryItemId.get(inv.getId());
                    if (avail == null) {
                        avail = BigDecimal.ZERO;
                    }
                    dto.setAvailableQuantity(avail);
                } else {
                    dto.setAvailableQuantity(BigDecimal.ZERO);
                }
                // 进货价：仅批号维 LOT_NUMBER_COST，禁止回落目录 PURCHASE
                BigDecimal purchaseUnit = null;
                if (StringUtils.isNotEmpty(inv.getLotNumber())) {
                    purchaseUnit = this.chargeItemDefinitionQueryService.resolveFirstLotNumberCostPriceValue(
                        inv.getItemTable(), inv.getItemId(), inv.getLotNumber().trim());
                }
                dto.setPurchaseUnitPrice(purchaseUnit);
                // Gate：货位分配只看批号进价；缺进价拒绝，不强制 LOT_NUMBER_PRICE（与售价策略无关）
                if (purchaseUnit == null) {
                    String productLabel = "";
                    if (pr != null && StringUtils.isNotEmpty(pr.getProductName())) {
                        productLabel = pr.getProductName().trim();
                    }
                    String lotText = "";
                    if (StringUtils.isNotEmpty(inv.getLotNumber())) {
                        lotText = inv.getLotNumber().trim();
                    }
                    throw new BusinessException(ErrorCodeConstants.PHA_LA_102,
                        "货位分配选品缺少批号进价：" + productLabel + " / 批号 " + lotText);
                }
                dto.setRetailPrice(null);
                ProductDefinitionCatalogEditorHintsDto hints =
                    ProductDefinitionCatalogEditorHintsAssembler.fromDisplayDto(pr, terminologyMaps);
                if (hints != null) {
                    List<ProductDefinitionCatalogUnitBandDto> bands = hints.getUnitBands();
                    dto.setUnitBands(bands);
                    // —— 库存流转选品槽锚仅 LOT_NUMBER_COST；无批号价不灌目录 PURCHASE。——
                    ProductDefinitionCatalogUnitBandsAssembler.applyInboundWarehouseBandPrices(
                        bands, pr, purchaseUnit);
                }
                records.add(dto);
            }
            // 选品：批量回填账面货位展示名（库房级行 locationStoreId 为空由前端展示文案）
            this.enrichLocationAllocationProductRowLocationStoreNames(records);
            // Asm：映射选品分页并增强可用量与价带
            return PagedResultBuilder.build(new PageProductsForLocationAllocationResponse(), records, page);
        } catch (BusinessException ex) {
            // 缺批号售价等业务拒绝原样抛出，禁止吞成笼统查询失败
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("pageProductsForLocationAllocation failed", ex);
            throw new BusinessException(ErrorCodeConstants.PHA_LA_102, "货位分配选品查询失败");
        }
    }

    /**
     * 货位分配选品分页：按货位展开库存行。
     *
     * <p>无关键字：直接分页本库库存行（已含各货位）。有关键字：先探针命中品种
     * （定义预解析 + 库存冗余列），再以 {@code itemIds} 重查本库全部货位行，
     * 禁止带关键字重查，否则缺 name/py 的货位行会被挤掉（与库存明细「分行」不一致）。</p>
     *
     * @param seedQuery 已绑定库房/物品表/关键字/正数量开关的种子查询
     * @param pageable  对外分页窗
     * @return 按货位展开后的库存行页
     */
    private Page<InventoryItemModel> pageLocationAllocationInventoryRowsExpandedByStore(
        InventoryItemPageQuery seedQuery, Pageable pageable) {
        if (seedQuery == null) {
            return Page.empty(pageable);
        }
        if (StringUtils.isEmpty(seedQuery.getKeyword())) {
            return this.inventoryItemProductSelectionPageLoader.page(seedQuery, pageable);
        }
        // Pre：关键字探针——解析定义 id + 命中库存行，收集品种主键
        int probeSize = 200;
        if (pageable != null && pageable.getPageSize() > 0) {
            probeSize = Math.max(pageable.getPageSize() * 5, 200);
        }
        Pageable probePageable = PageRequest.of(0, probeSize, Sort.by(Sort.Direction.ASC, FieldNameConstants.ID));
        Page<InventoryItemModel> probePage = this.inventoryItemProductSelectionPageLoader.page(seedQuery, probePageable);
        LinkedHashSet<Long> matchedItemIds = new LinkedHashSet<>();
        if (seedQuery.getResolvedMedicationDefinitionIdsForKeyword() != null) {
            matchedItemIds.addAll(seedQuery.getResolvedMedicationDefinitionIdsForKeyword());
        }
        if (seedQuery.getResolvedDeviceDefinitionIdsForKeyword() != null) {
            matchedItemIds.addAll(seedQuery.getResolvedDeviceDefinitionIdsForKeyword());
        }
        for (InventoryItemModel inv : probePage.getContent()) {
            if (inv != null && inv.getItemId() != null) {
                matchedItemIds.add(inv.getItemId());
            }
        }
        if (matchedItemIds.isEmpty()) {
            return Page.empty(pageable);
        }
        // Cmd：按品种展开本库全部货位库存行（不再带 keyword）
        InventoryItemPageQuery expandQuery = new InventoryItemPageQuery();
        expandQuery.setLocationId(seedQuery.getLocationId());
        expandQuery.setItemTable(seedQuery.getItemTable());
        expandQuery.setPositiveQuantityOnly(seedQuery.getPositiveQuantityOnly());
        expandQuery.setIncludeZeroQuantity(seedQuery.getIncludeZeroQuantity());
        expandQuery.setItemIds(new ArrayList<>(matchedItemIds));
        return this.inventoryItemQueryService.queryInventoryItemsByPage(expandQuery, pageable);
    }

    /**
     * 货位分配选品行批量回填账面货位名称。
     *
     * @param rows 选品分页行
     */
    private void enrichLocationAllocationProductRowLocationStoreNames(List<LocationAllocationProductRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> locationStoreIds = new HashSet<>();
        for (LocationAllocationProductRowDto row : rows) {
            if (row != null && row.getLocationStoreId() != null) {
                locationStoreIds.add(row.getLocationStoreId());
            }
        }
        Map<Long, String> nameById = new HashMap<>();
        for (Long storeId : locationStoreIds) {
            Optional<Location> locOpt = this.locationQueryService.findOptionalById(storeId);
            if (locOpt.isEmpty()) {
                continue;
            }
            Location loc = locOpt.get();
            if (StringUtils.isNotEmpty(loc.getName())) {
                nameById.put(storeId, loc.getName().trim());
            }
        }
        for (LocationAllocationProductRowDto row : rows) {
            if (row == null) {
                continue;
            }
            Long storeId = row.getLocationStoreId();
            if (storeId == null) {
                // 无货位行：与库存明细「—」同义，选品列展示「库房级」
                row.setLocationStoreName("");
                continue;
            }
            String storeName = nameById.get(storeId);
            if (StringUtils.isNotEmpty(storeName)) {
                row.setLocationStoreName(storeName);
            } else {
                row.setLocationStoreName(null);
            }
        }
    }

    /**
     * 列表行回填货位分配库房展示名。
     *
     * @param rows 列表 DTO
     */
    private void enrichLocationAllocationListPurposeLocationNames(List<LocationAllocationListRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> purposeIds = new HashSet<>();
        for (LocationAllocationListRowDto row : rows) {
            if (row != null && row.getPurposeLocationId() != null) {
                purposeIds.add(row.getPurposeLocationId());
            }
        }
        Map<Long, String> nameById = new HashMap<>();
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
        for (LocationAllocationListRowDto row : rows) {
            if (row == null || row.getPurposeLocationId() == null) {
                continue;
            }
            row.setPurposeLocationName(nameById.get(row.getPurposeLocationId()));
        }
    }

    /**
     * 列表行回填供应状态中文展示。
     *
     * @param rows 列表 DTO
     */
    private void enrichLocationAllocationListStatusEnumText(List<LocationAllocationListRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (LocationAllocationListRowDto row : rows) {
            if (row == null || StringUtils.isEmpty(row.getStatusEnum())) {
                continue;
            }
            SupplyStatus st = EnumUtil.fromCode(SupplyStatus.class, row.getStatusEnum().trim());
            if (st != null) {
                row.setStatusEnumText(st.getDisplay());
            }
        }
    }

    /**
     * 列表行回填申请人、审批人姓名（按 busNo 取最新申请行作表头）。
     *
     * @param rows        列表 DTO
     * @param detailLines 当前页全部供应请求明细
     */
    private void enrichLocationAllocationListDisplayNames(List<LocationAllocationListRowDto> rows, List<SupplyRequestModel> detailLines) {
        if (rows == null || rows.isEmpty() || detailLines == null || detailLines.isEmpty()) {
            return;
        }
        Map<String, Long> busNoToApplicantId = new HashMap<>();
        Map<String, Long> busNoToApproverId = new HashMap<>();
        Map<String, SupplyRequestModel> headByBusNo = new LinkedHashMap<>();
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
        for (LocationAllocationListRowDto row : rows) {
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

    /**
     * 详情明细回填产品名、规格、账面量（同批号同库位汇总）。
     *
     * @param detailLines 详情 DTO
     * @param supplyLines 同 busNo 供应请求行
     * @param products    批量产品读模型
     */
    private void enrichLocationAllocationDetailLines(
        List<LocationAllocationDetailLineDto> detailLines,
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
        for (LocationAllocationDetailLineDto dto : detailLines) {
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
                dto.setBookQuantity(BigDecimal.ZERO);
                continue;
            }
            String itemTable = src.getItemTable().trim();
            List<Long> itemIds = List.of(src.getItemId());
            // Pre：库房账面量回填（不过期、不剔锁定；药房/药房/科室同口径）
            List<InventoryCatalogAvailabilityRowModel> availRows =
                this.inventoryItemQueryService.findWarehouseBookCatalogRowsForOrder(itemTable, itemIds, locationIds);
            String normLot = InventoryItemQueryService.normalizeLotNumberForAvailabilityMatch(src.getLotNumber());
            Long sourceStoreId = src.getSourceLocationStoreId();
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
                // 详情账面量按源货位收窄（null=库房级行），禁止把各货位数量加总
                if (sourceStoreId == null) {
                    if (ar.getLocationStoreId() != null) {
                        continue;
                    }
                } else if (!Objects.equals(ar.getLocationStoreId(), sourceStoreId)) {
                    continue;
                }
                bookQty = bookQty.add(ar.getQuantity());
            }
            dto.setBookQuantity(bookQty);
        }
    }

    /**
     * 详情明细目录价带与持久化行价对齐（BR-PRICE-SRC-001）。
     *
     * @param lines 详情明细行
     */
    private void enrichLocationAllocationDetailLinesCatalogPricing(List<LocationAllocationDetailLineDto> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        for (LocationAllocationDetailLineDto dto : lines) {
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

    /**
     * 校验货位分配药房在管辖 Gate 内且为启用中药房形态。
     *
     * @param purposeLocationId 货位分配库房位置
     */
    private void assertLocationAllocationPurposeLocationGate(Long purposeLocationId) {
        Set<Long> warehouses = this.resolveGatedPharmacyLocationIdsForPharmacyGate();
        this.assertPharmacyLocationAllowed(purposeLocationId, warehouses);
    }

    /**
     * 当前用户可见的启用中药房位置 id 集合。
     *
     * @return 药房 locationId 集合
     */
    private Set<Long> resolveGatedPharmacyLocationIdsForPharmacyGate() {
        List<Location> locations = this.locationQueryService.listAllActivePharmacies();
        List<Location> withStore = new ArrayList<>();
        for (Location location : locations) {
            if (location == null || location.getId() == null) {
                continue;
            }
            if (this.locationQueryService.hasActiveStoreUnder(location.getId())) {
                withStore.add(location);
            }
        }
        return this.managedLocationIdsResolver.gatedLocationIdsFromActive(withStore);
    }

    /**
     * 断言库位在允许集合内且形态/状态为启用中药房。
     *
     * @param locationId 待校验库位
     * @param allowed    可见药房 id 集合
     */
    private void assertPharmacyLocationAllowed(Long locationId, Set<Long> allowed) {
        this.managedLocationIdsResolver.assertLocationInManagedGate(
            locationId, allowed, ErrorCodeConstants.PHA_LA_002, "药房位置不在当前用户可选药房范围");
        if (locationId == null) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_002, "药房位置不在当前用户可选药房范围");
        }
        Optional<Location> locOpt = locationQueryService.findOptionalById(locationId);
        if (locOpt.isEmpty()
            || !LocationForm.PHARMACY.getCode().equals(locOpt.get().getFormEnum())
            || !LocationStatus.ACTIVE.getCode().equals(locOpt.get().getStatusEnum())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_002, "货位分配位置须为启用中的药房");
        }
    }

    /**
     * 解析当前制单经手人医务人员 id。
     *
     * @param notLoggedInErrorCode  未登录错误码
     * @param notLoggedInMessage    未登录提示
     * @param noPractitionerMessage 未绑定医务人员提示
     * @return 医务人员主键
     */
    private Long requirePharmacyPreparerPractitionerId(
        String notLoggedInErrorCode,
        String notLoggedInMessage,
        String noPractitionerMessage) {
        return this.currentPractitionerResolver.requirePractitionerId(notLoggedInErrorCode, noPractitionerMessage);
    }

    /**
     * 校验货位分配明细必填字段与物品表白名单。
     *
     * @param lines 货位分配明细 DTO
     */
    private void assertLocationAllocationLinesFields(List<LocationAllocationLineDto> lines) {
        if (lines == null) {
            return;
        }
        for (LocationAllocationLineDto line : lines) {
            if (line == null) {
                continue;
            }
            if (line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "货位分配明细须包含有效物品表与主键");
            }
            if (StringUtils.isEmpty(line.getUnitCode())) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "货位分配明细单位不能为空");
            }
            if (line.getAllocateQuantity() == null
                || line.getAllocateQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "分配数量须为拆零正数");
            }
            if (StringUtils.isEmpty(line.getLotNumber())) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "批号不能为空");
            }
            if (line.getOccurrenceTime() == null) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "货位分配明细制单时间不能为空");
            }
            if (Objects.equals(line.getSourceLocationStoreId(), line.getPurposeLocationStoreId())) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_006, "源货位与目的货位不能相同");
            }
            String table = line.getItemTable().trim();
            if (!TableNameConstants.MED_MEDICATION_DEFINITION.equals(table)
                && !TableNameConstants.ADM_DEVICE_DEFINITION.equals(table)) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "物品表非法");
            }
        }
    }

    /**
     * busNo 非空门禁。
     *
     * @param busNo 业务单号
     */
    private void gateBusNo(String busNo) {
        if (StringUtils.isEmpty(busNo)) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "busNo 不能为空");
        }
    }

    /**
     * 断言供应请求行均为药房货位分配类型。
     *
     * @param lines 同 busNo 供应请求明细
     */
    private void assertPharmacyLocationAllocation(List<SupplyRequestModel> lines) {
        for (SupplyRequestModel line : lines) {
            if (line == null) {
                continue;
            }
            if (!SupplyType.PHARMACY_LOCATION_ALLOCATION.getCode().equals(line.getTypeEnum())) {
                throw new BusinessException(ErrorCodeConstants.PHA_LA_103, "单据类型非药房货位分配单");
            }
        }
    }

    /**
     * 读取表头供应状态枚举；单号不存在时返回 null。
     *
     * @param busNo 业务单号
     * @return 表头状态；不存在时 null
     */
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

    /**
     * 选品物品表须为药品或器械定义表。
     *
     * @param raw 请求中的 productTableName
     */
    private void assertProductTableNameWhitelistForLocationAllocationSelection(String raw) {
        if (StringUtils.isEmpty(raw)) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "productTableName 不能为空");
        }
        String table = raw.trim();
        if (!TableNameConstants.MED_MEDICATION_DEFINITION.equals(table)
            && !TableNameConstants.ADM_DEVICE_DEFINITION.equals(table)) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_001, "productTableName 非法");
        }
    }

    /**
     * 库存匹配用批号规范化（空批号统一为空串）。
     *
     * @param lotNumber 原始批号
     * @return 归一化批号
     */
    private String resolveLotNumberForLocationAllocationInventory(String lotNumber) {
        if (StringUtils.isEmpty(lotNumber)) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        return lotNumber.trim();
    }

    /**
     * 从批量产品读模型解析行展示名称。
     *
     * @param line         供应请求行
     * @param productByKey 批量产品读模型映射
     * @return 产品名称
     */
    private String resolveProductName(SupplyRequestModel line, Map<String, ProductDefinitionDisplayDto> productByKey) {
        if (line == null || StringUtils.isEmpty(line.getItemTable()) || line.getItemId() == null) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        String key = ProductDefinitionKeyUtil.buildCompositeKey(line.getItemTable(), line.getItemId());
        ProductDefinitionDisplayDto pr = productByKey.get(key);
        if (pr == null || StringUtils.isEmpty(pr.getProductName())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "产品定义缺失，无法解析展示名称");
        }
        return pr.getProductName().trim();
    }

    /**
     * 库存动账拆零单位：优先行单位，否则取产品定义拆零单位。
     *
     * @param line    供应请求行
     * @param product 产品读模型
     * @return 拆零单位 code
     */
    private String resolveSplitUnitCode(SupplyRequestModel line, ProductDefinitionDisplayDto product) {
        if (product == null || StringUtils.isEmpty(product.getSplitUnitCode())) {
            throw new BusinessException(ErrorCodeConstants.PHA_LA_104, "产品定义缺失或缺少拆零单位编码");
        }
        if (line != null && StringUtils.isNotEmpty(line.getUnitCode())) {
            return line.getUnitCode().trim();
        }
        return product.getSplitUnitCode().trim();
    }

    /**
     * 将领域 SUPPLY_REQUEST_INVALID_ARGUMENT 映射为业务错误码。
     *
     * @param ex          领域异常
     * @param defaultCode 默认错误码
     * @return 映射后的异常
     */
    private BusinessException mapSupplyWorkflowException(BusinessException ex, String defaultCode) {
        if (ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT.equals(ex.getErrorCode())) {
            return new BusinessException(defaultCode, ex.getMessage());
        }
        return ex;
    }

    /**
     * 同意编排异常映射：重复同意 → PHA_LA_104，其余参数类 → PHA_LA_003。
     *
     * @param ex 领域 agree 异常
     * @return 映射后的异常
     */
    private BusinessException mapAgreeException(BusinessException ex) {
        if (ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT.equals(ex.getErrorCode())) {
            String msg = ex.getMessage();
            if (msg != null && msg.contains("已同意")) {
                return new BusinessException(ErrorCodeConstants.PHA_LA_104, msg);
            }
            return new BusinessException(ErrorCodeConstants.PHA_LA_003, msg);
        }
        return ex;
    }

    /**
     * 建单/改单库位类领域异常映射为 PHA_LA_002 或 PHA_LA_001。
     *
     * @param ex 领域库位类异常
     * @return 映射后的异常
     */
    private BusinessException mapLocationAllocationLocationException(BusinessException ex) {
        if (ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT.equals(ex.getErrorCode())) {
            String msg = ex.getMessage();
            if (msg != null && msg.contains("货位") && (msg.contains("相同") || msg.contains("不得相同"))) {
                return new BusinessException(ErrorCodeConstants.PHA_LA_006, msg);
            }
            if (msg != null && (msg.contains("库房") || msg.contains("位置") || msg.contains("药房"))) {
                return new BusinessException(ErrorCodeConstants.PHA_LA_002, msg);
            }
            return new BusinessException(ErrorCodeConstants.PHA_LA_001, msg);
        }
        return ex;
    }
}
