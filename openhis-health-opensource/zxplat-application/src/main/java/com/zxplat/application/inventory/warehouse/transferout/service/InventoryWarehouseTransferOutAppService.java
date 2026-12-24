/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.transferout.service;

import com.zxplat.application.inventory.shared.support.InventoryWorkbenchListLocationStoreFilterSupport;
import com.zxplat.application.inventory.shared.support.InventorySupplyLineLocationStoreAssertSupport;
import com.zxplat.application.inventory.shared.support.InventorySupplyLineLocationStoreNameEnrichSupport;
import com.zxplat.application.inventory.shared.support.ProductSelectionPurposeLocationStoreEnrichSupport;

import com.zxplat.application.shared.product.ProductDefinitionCatalogEditorHintsAssembler;
import com.zxplat.application.shared.product.ProductDefinitionCatalogUnitBandsAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogEditorHintsDto;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogUnitBandDto;
import com.zxplat.application.shared.pagination.PageQueryBinder;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.application.inventory.warehouse.inboundreceipt.mapper.InventoryWarehouseInboundReceiptMapper;
import com.zxplat.application.inventory.warehouse.transferout.dto.ProductDefinitionItemDto;
import com.zxplat.application.inventory.warehouse.transferout.dto.TransferOutDetailLineDto;
import com.zxplat.application.inventory.warehouse.transferout.dto.TransferOutLineDto;
import com.zxplat.application.inventory.warehouse.transferout.dto.TransferOutListRowDto;
import com.zxplat.application.inventory.warehouse.transferout.mapper.InventoryWarehouseTransferOutMapper;
import com.zxplat.application.inventory.warehouse.transferout.request.*;
import com.zxplat.application.inventory.warehouse.transferout.response.*;
import com.zxplat.application.shared.location.LocationStoreSupport;
import com.zxplat.application.shared.validator.CurrentManagedLocationIdsResolver;
import com.zxplat.application.shared.validator.CurrentManagedOrganizationIdsResolver;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.application.shared.tracenumber.TraceNumberSupplyAgreeTraceOrchestrator;
import com.zxplat.application.shared.tracenumber.RecordTraceTransferPairSpec;
import com.zxplat.domain.administration.product.support.ProductDefinitionDisplaySupport;
import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryCatalogAvailabilityRowModel;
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
import com.zxplat.domain.share.enums.LocationForm;
import com.zxplat.domain.share.enums.LocationStatus;
import com.zxplat.domain.share.constants.PlatformRoleCodeConstants;
import com.zxplat.domain.share.enums.SupplyRequestType;
import com.zxplat.domain.share.enums.SupplyStatus;
import com.zxplat.domain.share.enums.SupplyType;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.workflow.inventoryitem.command.CreateInventoryItemCommand;
import com.zxplat.domain.workflow.inventoryitem.command.IncreaseQuantityCommand;
import com.zxplat.domain.workflow.supplyrequest.command.CreateTransferCommand;
import com.zxplat.domain.workflow.inventoryitem.queries.InventoryItemPageQuery;
import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryItemModel;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemDomainService;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemQueryService;
import com.zxplat.application.shared.inventory.InventoryItemProductSelectionPageLoader;
import com.zxplat.domain.workflow.inventoryitem.valueobject.BatchAllocationResult;
import com.zxplat.domain.workflow.inventoryitem.valueobject.InventoryMatchKey;
import com.zxplat.domain.workflow.supplydelivery.service.SupplyDeliveryDomainService;
import com.zxplat.domain.workflow.supplydelivery.service.SupplyDeliveryQueryService;
import com.zxplat.domain.workflow.supplyrequest.queries.SupplyByBusNoQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.SupplyRequestDocumentListQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.VerifyAbleEditQuery;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestModel;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestValidationModel;
import com.zxplat.domain.workflow.supplyrequest.support.SupplyPersistedSplitQuantity;
import com.zxplat.domain.workflow.supplyrequest.service.SupplyRequestDomainService;
import com.zxplat.application.shared.supplyrequest.SupplyRequestPricedWriteOrchestrator;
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
import java.util.Collections;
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
 * 药库调出单（{@link SupplyType#CABINET_TRANSFER_OUT}）应用编排（AS-INV-WHS-009 · DM §6.1.8）。
 *
 * <p>主动制单侧：维护供应请求草稿与审批链；<strong>同意</strong>后依次：领域落已同意态 → 调拨发放 → 源库扣减 / 目的库增加 → 追溯码，
 * 并生成对侧调入壳单（{@code AGREE} 只读台账，库存不再二次落账）。调拨为<strong>平级调拨</strong>：本包源/目的均须为
 * 药库（{@link LocationForm#WAREHOUSE}），禁止跨药房/科室药房形态互转（药房、科室药房各有独立调出包）。</p>
 */
@Slf4j
@Service("inventoryWarehouseTransferOut")
@RequiredArgsConstructor
public class InventoryWarehouseTransferOutAppService {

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
    private final InventoryWarehouseTransferOutMapper transferOutMapper;
    private final InventoryWarehouseInboundReceiptMapper inboundReceiptMapper;
    private final TraceNumberSupplyAgreeTraceOrchestrator traceNumberSupplyAgreeTraceOrchestrator;
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;
    /** 库房货位写前校验（DD-库存货位自适应）。 */
    private final LocationStoreSupport locationStoreSupport;
    /** 行级货位写门禁。 */
    private final InventorySupplyLineLocationStoreAssertSupport supplyLineLocationStoreAssertSupport;
    /** 选品默认目的货位回填。 */
    private final ProductSelectionPurposeLocationStoreEnrichSupport productSelectionPurposeLocationStoreEnrichSupport;
    /** 选品分页行库存货位 enrich。 */
    private final InventorySupplyLineLocationStoreNameEnrichSupport supplyLineLocationStoreNameEnrichSupport;

    /**
     * 加载库房单据页主数据（管辖药库、枚举选项、制单人员等）。
     *
     * @param request 页初始化请求；机构上下文由服务端解析
     * @return 下拉选项与字典项
     */
    public LoadTransferOutFormInitResponse loadTransferOutFormInit(LoadTransferOutFormInitRequest request) {
        Long resolvedOrg = managedOrganizationIdsResolver.requireSessionOrganizationUnitId(
            ErrorCodeConstants.WHS_TR_101, "机构上下文缺失");
        try {
            // Gate：机构会话上下文
            // Pre：装载管辖范围内启用位置与角色人员
            // Asm：Mapper 映射页初始化响应
            // —— 平级调拨：源/目的下拉均为管辖范围内启用中药库。——
            List<Location> warehouses = locationQueryService.listAllActiveWarehouses();
            List<Location> gatedWarehouses = this.managedLocationIdsResolver.narrowActiveLocationsByManaged(warehouses);
            List<Practitioner> pharmacists = this.practitionerRoleScopeLoader.listActivePractitionersForInventoryDocHandlerRole(
                PlatformRoleCodeConstants.ROLE_PHARMACIST, resolvedOrg);
            List<Practitioner> warehouseKeepers = this.practitionerRoleScopeLoader.listActivePractitionersForInventoryDocHandlerRole(
                PlatformRoleCodeConstants.ROLE_WAREHOUSE, resolvedOrg);
            return transferOutMapper.toLoadTransferOutFormInitResponse(
                transferOutMapper.toOptionDtoListFromLocations(gatedWarehouses),
                transferOutMapper.toOptionDtoListFromLocations(gatedWarehouses),
                transferOutMapper.toOptionDtoListInboundItemTableTypes(),
                transferOutMapper.toOptionDtoListSupplyStatuses(),
                transferOutMapper.toOptionDtoListFromPractitioners(pharmacists),
                transferOutMapper.toOptionDtoListFromPractitioners(warehouseKeepers));
        } catch (RuntimeException ex) {
            log.warn("loadTransferOutFormInit failed", ex);
            throw new BusinessException(ErrorCodeConstants.WHS_TR_102, "调出页主数据加载失败");
        }
    }

    /**
     * 分页查询库房单据列表（按 busNo 聚合展示）。
     *
     * @param request 含分页窗口、库房与状态筛选
     * @return 聚合后的列表行与分页元数据
     */
    public PageTransferOutsResponse pageTransferOuts(PageTransferOutsRequest request) {
        // Gate：请求体、分页窗口与机构上下文
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "请求不能为空");
        }
        // Pre：组装列表查询与库房门禁
        if (request.getSourceLocationId() == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "sourceLocationId 不能为空");
        }
        pageWindowGate.requireNonNullPageWindow(request, ErrorCodeConstants.WHS_TR_001, "分页参数不能为空");
        this.validateOptionalTransferOutTypeEnum(request.getTypeEnum());
        // —— 机构上下文 + 岗位可见药库集合（sourceLocationId=0 与单库校验共用白名单）。——
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.WHS_TR_101, "机构上下文缺失");
        Set<Long> allowedWarehouses = this.resolveGatedWarehouseLocationIdsForWarehouseGate();
        SupplyRequestDocumentListQuery listQuery = new SupplyRequestDocumentListQuery();
        listQuery.setTypeEnum(SupplyType.CABINET_TRANSFER_OUT.getCode());
        // —— sourceLocationId=0：多药库 IN 查询；无可见药库时用占位 id 收窄为空页（避免无约束列表）。——
        if (Long.valueOf(0L).equals(request.getSourceLocationId())) {
            if (allowedWarehouses.isEmpty()) {
                listQuery.setSourceLocationIds(List.of(-1L));
            } else {
                listQuery.setSourceLocationIds(new ArrayList<>(allowedWarehouses));
            }
        } else {
            this.assertWarehouseLocationAllowed(request.getSourceLocationId(), allowedWarehouses);
            listQuery.setSourceLocationId(request.getSourceLocationId());
        }
        if (request.getPurposeLocationId() != null) {
            listQuery.setPurposeLocationId(request.getPurposeLocationId());
        }
        if (StringUtils.isNotEmpty(request.getStatusEnum())) {
            SupplyStatus st = EnumUtil.fromCode(SupplyStatus.class, request.getStatusEnum().trim());
            if (st == null) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "statusEnum 非法");
            }
            listQuery.setStatusEnum(st.getCode());
        }
        PageQueryBinder.bind(request, listQuery);
        // —— 申请时刻窗：优先专用字段，否则回落 AbstractPageQuery 的 startDate/endDate（B.10.11）。——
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
                request.getSourceLocationStoreId(),
                request.getPurposeLocationStoreId()));
        try {
            // —— 聚合路径：先按 bus_no 去重计数与分页取号，再批量拉行交给 Mapper 聚合成列表头。——
            long mergedTotal = this.supplyRequestQueryService.countDistinctBusNo(listQuery);
            List<String> busNos = this.supplyRequestQueryService.listDistinctBusNoPage(listQuery);
            List<SupplyRequestModel> lines = this.supplyRequestQueryService.listByBusNosWithFilter(listQuery, busNos);
            List<TransferOutListRowDto> records = this.transferOutMapper.toTransferOutListAggregated(busNos, lines);
            // —— 补全目的位置展示名（到何处）。——
            this.enrichTransferOutListPurposeLocationNames(records);
            this.enrichTransferOutListStatusEnumText(records);
            this.enrichTransferOutListDisplayNames(records, lines);
            int pageNo = request.getPageNo().intValue();
            int pageSize = listQuery.getBoundedPageSize();
            // Asm：聚合 busNo 行并映射分页响应
            return this.transferOutMapper.toPageTransferOutsAggregatedResponse(mergedTotal, pageNo, pageSize, records);
        } catch (RuntimeException ex) {
            log.warn("pageTransferOuts failed (wkf_supply_request aggregate path)", ex);
            throw new BusinessException(ErrorCodeConstants.WHS_TR_102, "调出单列表查询失败");
        }
    }

    /**
     * 按 busNo 回读单据详情（含明细行与展示增强）。
     *
     * @param request 含业务单号 busNo
     * @return 单头与明细
     */
    public GetTransferOutDetailResponse getTransferOutDetail(GetTransferOutDetailRequest request) {
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            // Gate：busNo 非空
            // Pre：按 busNo 回读供应请求行
            // Pre：批量装载产品读模型
            // Asm：Mapper 映射详情并增强展示字段
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "busNo 不能为空");
        }
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(request.getBusNo().trim());
        List<SupplyRequestModel> lines = supplyRequestQueryService.getSupplyByBusNo(q);
        if (lines.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_103, "调出单不存在");
        }
        this.assertCabinetTransferOut(lines);
        // —— 批量加载产品读模型，装配各明细行 catalog hints（查询失败时降级为空映射，仍返回写模型字段）。——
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
            log.warn("batchGetProductByIds degraded for stock out detail", ex);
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
        GetTransferOutDetailResponse res = transferOutMapper.toGetTransferOutDetailResponse(lines, hints);
        this.enrichTransferOutDetailProductDisplay(res.getLines(), products, terminologyMaps);
        this.enrichTransferOutDetailLines(res.getLines());
        this.enrichTransferOutDetailAvailableQuantity(res.getLines(), res.getSourceLocationId());
        this.enrichTransferOutDetailPractitionerName(res);
        // Asm：货位 id→名称，供前端只读/下拉未就绪时仍显示已落库货位
        this.supplyLineLocationStoreNameEnrichSupport.enrichDualSideNames(
            res.getLines(),
            TransferOutDetailLineDto::getSourceLocationStoreId,
            TransferOutDetailLineDto::getPurposeLocationStoreId,
            TransferOutDetailLineDto::setSourceLocationStoreName,
            TransferOutDetailLineDto::setPurposeLocationStoreName);
        return res;
    }

    /**
     * 新建库房单据草稿并落库供应请求。
     *
     * @param request 单头、明细与库房门禁字段
     * @return 新建后的 busNo
     */
    public CreateTransferOutResponse createTransfer(CreateTransferOutRequest request) {
        // Gate：请求体、明细与库房/供应商门禁
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "请求不能为空");
        }
        if (request.getLines() == null || request.getLines().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "调出明细不能为空");
        }
        if (request.getSourceLocationId() == null || request.getPurposeLocationId() == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "源位置与目标位置不能为空");
        }
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.WHS_TR_101, "机构上下文缺失");
        this.assertTransferOutLocationGate(
            request.getSourceLocationId(),
            request.getPurposeLocationId(),
            request.getLines());
        this.supplyLineLocationStoreAssertSupport.assertDualSideLinesStoresForWrite(
            request.getSourceLocationId(),
            request.getPurposeLocationId(),
            request.getLines(),
            TransferOutLineDto::getSourceLocationStoreId,
            TransferOutLineDto::getPurposeLocationStoreId);
        this.assertTransferOutTraceNosWithinWideLimit(request.getLines(), ErrorCodeConstants.WHS_TR_001);
        // —— 源库可用量与草稿行拆零量汇总比较。——
        this.assertTransferOutDraftLinesWithinSourceAvailableInventory(request.getSourceLocationId(), request.getLines());
        this.assertTransferOutDoesNotReferencePharmacyRequisition(request.getOriginalBusNo());
        if (request.getPractitionerId() == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "经手人不能为空");
        }
        this.assertTransferOutLinesOccurrencePresent(request.getLines());
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.WHS_TR_101, "用户未登录");
        Long applicantId = this.requireWarehousePreparerPractitionerId(
            ErrorCodeConstants.WHS_TR_101,
            "用户未登录",
            "当前用户未绑定医务人员档案，无法制单");
        // —— 领域 createTransfer 落供应写模型（head + 明细行，类型 CABINET_TRANSFER_OUT）。——
        try {
            // Cmd：组装 Create 命令并调用领域写服务
            String busNo = supplyRequestPricedWriteOrchestrator.createTransfer(
                transferOutMapper.toCreateTransferOutCommand(request, operatorId, applicantId, null));
            return transferOutMapper.toCreateTransferOutResponse(busNo);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "调出参数不合法：" + ex.getMessage());
        }
    }

    /**
     *
     * @param request 修订请求；须含 {@code busNo}、非空明细及位置字段
     * @return 修订后单号（与请求同号）
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_001} 参数/可用量非法；{@link ErrorCodeConstants#WHS_TR_002} 不支持关联请领上游；{@link ErrorCodeConstants#WHS_TR_004} 不可编辑；
     *                            {@link ErrorCodeConstants#WHS_TR_101} 未登录
     */
    public UpdateTransferOutResponse updateTransferOut(UpdateTransferOutRequest request) {
        // Gate：busNo、明细与可编辑态校验
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "busNo 不能为空");
        }
        if (request.getLines() == null || request.getLines().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "调出明细不能为空");
        }
        if (request.getSourceLocationId() == null || request.getPurposeLocationId() == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "源位置与目标位置不能为空");
        }
        // —— 机构 + 源/目的库位形态（修订与新建门控同口径）。——
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.WHS_TR_101, "机构上下文缺失");
        this.assertTransferOutLocationGate(
            request.getSourceLocationId(),
            request.getPurposeLocationId(),
            request.getLines());
        this.supplyLineLocationStoreAssertSupport.assertDualSideLinesStoresForWrite(
            request.getSourceLocationId(),
            request.getPurposeLocationId(),
            request.getLines(),
            TransferOutLineDto::getSourceLocationStoreId,
            TransferOutLineDto::getPurposeLocationStoreId);
        // —— 同号待审核可编辑态（verifyAbleEdit 与域状态机一致）。——
        VerifyAbleEditQuery editQuery = new VerifyAbleEditQuery();
        editQuery.setBusNo(request.getBusNo().trim());
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(request.getBusNo().trim());
        List<SupplyRequestModel> existing = supplyRequestQueryService.getSupplyByBusNo(q);
        SupplyRequestModel head = existing.get(0);
        editQuery.setItemId(head.getItemId());
        Boolean editable = supplyRequestQueryService.verifyAbleEdit(editQuery);
        if (Boolean.FALSE.equals(editable)) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_004, "当前状态不允许编辑调出单");
        }
        this.assertTransferOutTraceNosWithinWideLimit(request.getLines(), ErrorCodeConstants.WHS_TR_001);
        // —— 修订草稿同样须满足源库可用量校验（与新建同构）。——
        this.assertTransferOutDraftLinesWithinSourceAvailableInventory(request.getSourceLocationId(), request.getLines());
        this.assertTransferOutDoesNotReferencePharmacyRequisition(request.getOriginalBusNo());
        if (request.getPractitionerId() == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "经手人不能为空");
        }
        this.assertTransferOutLinesOccurrencePresent(request.getLines());
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.WHS_TR_101, "用户未登录");
        Long applicantId = this.requireWarehousePreparerPractitionerId(
            ErrorCodeConstants.WHS_TR_101,
            "用户未登录",
            "当前用户未绑定医务人员档案，无法制单");
        // —— 领域 createTransfer 同号修订（子行全量对齐与软删语义由域层约束）。——
        try {
            // Cmd：组装 Create 命令并调用领域写服务
            String busNo = supplyRequestPricedWriteOrchestrator.createTransfer(
                transferOutMapper.toCreateTransferOutCommand(request, operatorId, applicantId));
            return transferOutMapper.toUpdateTransferOutResponse(busNo);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "调出参数不合法：" + ex.getMessage());
        }
    }

    /**
     * 提交单据进入待审批态。
     *
     * @param request 含业务单号 busNo
     * @return 提交后的展示状态
     */
    public SubmitTransferOutApprovalResponse submitTransferOutApproval(SubmitTransferOutApprovalRequest request) {
        // Gate：busNo 与制单人员档案
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "请求不能为空");
        }
        this.gateBusNo(request.getBusNo());
        Long applicantId = this.requireWarehousePreparerPractitionerId(
            ErrorCodeConstants.WHS_TR_101,
            "用户未登录",
            "当前用户未绑定医务人员档案，无法提交审批");
        // —— 工作流提交审批（非法参数类错误经 mapSupplyWorkflowException 回落接口码）。——
        try {
            // Cmd：领域提交审批
            supplyRequestDomainService.submitApproval(
                transferOutMapper.toSubmitApprovalCommand(request,
                    currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.WHS_TR_101, "用户未登录"),
                    applicantId));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.WHS_TR_003);
        }
        // Asm：映射提交响应
        SupplyStatus st = this.loadHeadSupplyStatus(request.getBusNo().trim());
        return transferOutMapper.toSubmitTransferOutApprovalResponse(st);
    }

    /**
     * 撤回审批（回到可编辑草稿态）。
     *
     * @param request 含业务单号 busNo
     * @return 撤回后的展示状态
     */
    public WithdrawTransferOutApprovalResponse withdrawTransferOutApproval(WithdrawTransferOutApprovalRequest request) {
        // Gate：busNo 与操作人
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "请求不能为空");
        }
        this.gateBusNo(request.getBusNo());
        try {
            // Cmd：领域撤回审批
            supplyRequestDomainService.withdrawApproval(
                transferOutMapper.toWithdrawApprovalCommand(request,
                    currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.WHS_TR_101, "用户未登录")));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.WHS_TR_003);
        }
        // Asm：映射撤回响应
        SupplyStatus st = this.loadHeadSupplyStatus(request.getBusNo().trim());
        return transferOutMapper.toWithdrawTransferOutApprovalResponse(st);
    }

    /**
     * 药库调出单同意编排：领域落已同意态 → 发放 → 源库扣减/目的库增加 → 对侧调入壳单 → 追溯 → 可选医保上报。
     *
     * <p>重复 agree、发放已完成等场景抛 {@link ErrorCodeConstants#WHS_TR_104}。</p>
     *
     * @param request 含 busNo；须未重复同意
     * @return 同意后 busNo、状态与对侧调入壳单号
     */
    public AgreeTransferOutResponse agreeTransferOut(AgreeTransferOutRequest request) {
        // Gate：busNo 与操作人
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "busNo 不能为空");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.WHS_TR_101, "用户未登录");

        // Pre：同意前读校验——单据须存在、类型须为药库调出；读侧防重复同意
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(request.getBusNo().trim());
        List<SupplyRequestModel> beforeLines = supplyRequestQueryService.getSupplyByBusNo(q);
        if (beforeLines.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_103, "调出单不存在");
        }
        this.assertCabinetTransferOut(beforeLines);
        SupplyRequestValidationModel validation = supplyRequestQueryService.supplyRequestValidation(request.getBusNo().trim());
        if (Boolean.TRUE.equals(validation.getHasAgreed())) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "调出单已同意，禁止重复同意");
        }

        // Cmd：领域状态机同意调出单
        try {
            supplyRequestDomainService.agreeRequest(transferOutMapper.toAgreeRequestCommand(request, operatorId));
        } catch (BusinessException ex) {
            throw this.mapAgreeException(ex);
        } catch (OptimisticLockingFailureException ex) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_105, "调出单已被并发修改，请刷新后重试", ex);
        }

        // —— 强制读回：与进货同意链一致，保证后续发放/库存读到已落库的 AGREE 行。——
        this.supplyRequestDomainService.flushPendingChanges();

        List<SupplyRequestModel> agreedLines = supplyRequestQueryService.getSupplyByBusNo(q);
        this.assertCabinetTransferOut(agreedLines);
        // —— 回读 AGREE 行后校验状态、持久化主键与数量，保证后续发放/库存编排输入合法。——
        for (SupplyRequestModel row : agreedLines) {
            if (row == null) {
                continue;
            }
            if (!SupplyStatus.AGREE.getCode().equals(row.getStatusEnum())) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "同意后回读状态异常，中止调出编排");
            }
            if (row.getId() == null) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "调出明细缺少持久化主键，无法完成编排");
            }
            if (row.getItemQuantity() == null || row.getItemQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "调出明细数量无效，无法完成编排");
            }
        }

        // —— 批量防重「已完成发放」行，语义等价 supplyDeliveryValidation。——
        List<Long> requestIdsForDeliveryGate = new ArrayList<>();
        for (SupplyRequestModel row : agreedLines) {
            if (row != null && row.getId() != null) {
                requestIdsForDeliveryGate.add(row.getId());
            }
        }
        Set<Long> duplicateCompletedRequestIds =
            supplyDeliveryQueryService.findRequestIdsHavingCompletedDelivery(requestIdsForDeliveryGate);
        if (!duplicateCompletedRequestIds.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "供应请求行已存在完成态发放，禁止重复同意调出");
        }

        // —— 发放主数据落库（类型固定药库调出）。——
        try {
            supplyDeliveryDomainService.createTransferDelivery(
                transferOutMapper.toCreateTransferDeliveryCommand(agreedLines, operatorId));
        } catch (BusinessException ex) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "调拨发放落库失败：" + ex.getMessage());
        }

        // —— 批量产品读模型（拆零换算、展示名；单点异常记日志，缺键在后续换算处显式失败）。——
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
                log.warn("batchGetProductByIds failed during stock out inventory assemble", ex);
            }
        }

        // —— 内存编排：解析拆零量、源库存匹配键、合并扣减表、目的侧入账计划与追溯项（空白 trace 不入列）。——
        SupplyRequestModel head = agreedLines.get(0);
        String busNoTrim = request.getBusNo().trim();
        RecordTraceTransferPairSpec transferPairCmd = new RecordTraceTransferPairSpec();
        transferPairCmd.setOperatorId(operatorId);
        transferPairCmd.setSupplyTypeCode(SupplyType.CABINET_TRANSFER_OUT.getCode());
        transferPairCmd.setBusNo(busNoTrim);
        transferPairCmd.setOutLocationId(head.getSourceLocationId());
        transferPairCmd.setOutLocationTypeEnum(this.resolveSourceLocationTypeCode(head, head));
        transferPairCmd.setInLocationId(head.getPurposeLocationId());
        transferPairCmd.setInLocationTypeEnum(this.resolvePurposeLocationTypeCode(head, head));
        List<RecordTraceTransferPairSpec.TransferLine> transferLines = new ArrayList<>();
        List<TransferOutDestIncr> destIncrs = new ArrayList<>();
        for (SupplyRequestModel line : agreedLines) {
            if (line == null || line.getId() == null) {
                continue;
            }
            Long sourceLocationId = line.getSourceLocationId();
            Long purposeLocationId = line.getPurposeLocationId();
            Long sourceLocationStoreId = line.getSourceLocationStoreId();
            Long purposeLocationStoreId = line.getPurposeLocationStoreId();
            // Gate：源/目的货位自适应校验（有启用货位则必填；无则禁止带货位）
            locationStoreSupport.assertStoreForWrite(sourceLocationId, sourceLocationStoreId, "源库房");
            locationStoreSupport.assertStoreForWrite(purposeLocationId, purposeLocationStoreId, "目的库房");
            String productName = this.resolveProductName(line, productByKey);
            String key = ProductDefinitionKeyUtil.buildCompositeKey(line.getItemTable(), line.getItemId());
            ProductDefinitionDisplayDto product = productByKey.get(key);
            BigDecimal splitQty = SupplyPersistedSplitQuantity.requireSupplyLineItemQuantityAsPersistedSplitUnit(
                line, ErrorCodeConstants.WHS_TR_104, "供应请求行 item_quantity 须为拆零正数量");
            if (product == null || StringUtils.isEmpty(product.getSplitUnitCode())) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "产品定义缺失或缺少拆零单位编码");
            }
            String splitUnitCode = product.getSplitUnitCode().trim();

            String resolvedLot = this.resolveLotNumberForTransferOutInventory(line.getLotNumber());
            // 源库与发药同一口径：同批多供应商按 FEFO 拆分扣，数量为 0 的历史行不占额度
            List<BatchAllocationResult> sourceSlices;
            try {
                // 源侧按所选货位扣减；未启用货位时 sourceLocationStoreId 为空则同库不收窄
                sourceSlices = inventoryItemDomainService.allocateWarehouseMovement(
                    operatorId,
                    line.getSupplierId(),
                    sourceLocationId,
                    sourceLocationStoreId,
                    line.getItemTable(),
                    line.getItemId(),
                    resolvedLot,
                    splitQty);
            } catch (BusinessException ex) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "源库库存扣减失败：" + ex.getMessage());
            }
            for (BatchAllocationResult slice : sourceSlices) {
                TransferOutDestIncr op = new TransferOutDestIncr();
                op.line = line;
                op.purposeLocationId = purposeLocationId;
                op.purposeLocationStoreId = purposeLocationStoreId;
                op.splitQty = slice.getAllocatedQuantity();
                op.resolvedLot = resolvedLot;
                op.productName = productName;
                op.splitUnitCode = splitUnitCode;
                op.productDefinition = product;
                InventoryItemModel srcInv = inventoryItemQueryService.getInventoryItemById(slice.getInventoryItemId());
                op.sourceInventorySupplierId = null;
                op.sourceInventoryProductionDate = null;
                op.sourceInventoryExpirationDate = null;
                if (srcInv != null) {
                    op.sourceInventorySupplierId = srcInv.getSupplierId();
                    op.sourceInventoryProductionDate = srcInv.getProductionDate();
                    op.sourceInventoryExpirationDate = srcInv.getExpirationDate();
                }
                destIncrs.add(op);
            }

            if (StringUtils.isNotEmpty(line.getTraceNo())) {
                transferLines.addAll(traceNumberSupplyAgreeTraceOrchestrator.buildTransferLinesFromTraceNoString(
                    line.getTraceNo(),
                    line.getItemTable().trim(),
                    line.getItemId(),
                    resolvedLot,
                    splitQty,
                    splitUnitCode,
                    ProductDefinitionDisplaySupport.toUnitConversionSource(product)));
            }
        }

        // —— 目的库按源库拆分结果逐段入账（源库已在分配时扣减）。——
        for (TransferOutDestIncr op : destIncrs) {
            SupplyRequestModel line = op.line;
            InventoryMatchKey dstKey = new InventoryMatchKey();
            dstKey.setSupplierId(op.sourceInventorySupplierId);
            dstKey.setLotNumber(op.resolvedLot);
            dstKey.setLocationId(op.purposeLocationId);
            // 目的货位：与供应行 purposeLocationStoreId 对齐匹配/新建
            dstKey.setLocationStoreId(op.purposeLocationStoreId);
            dstKey.setItemTable(line.getItemTable());
            dstKey.setItemId(line.getItemId());
            Long destInventoryId = inventoryItemQueryService.findFirstIdByInventoryMatchKey(dstKey).orElse(null);
            try {
                if (destInventoryId != null) {
                    IncreaseQuantityCommand incCmd =
                        inboundReceiptMapper.toIncreaseQuantityCommand(destInventoryId, op.splitQty, operatorId);
                    inventoryItemDomainService.increaseQuantity(incCmd);
                } else {
                    if (op.sourceInventorySupplierId == null) {
                        throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "源库库存行缺少供应商标识，无法在目的库新建账面");
                    }
                    CreateInventoryItemCommand createCmd = inboundReceiptMapper.toCreateInventoryItemCommand(
                        line,
                        op.purposeLocationId,
                        op.productName,
                        op.resolvedLot,
                        op.splitQty,
                        op.splitUnitCode,
                        operatorId,
                        op.productDefinition,
                        op.sourceInventorySupplierId);
                    // —— 供应行未带效期时承袭源库库存生产日期/效期（调出行常不落 start_time/end_time）。——
                    if (createCmd.getItem() != null) {
                        // 目的货位：覆盖为目的端货位（Mapper 默认取行 purpose，此处与 destIncr 对齐）
                        createCmd.getItem().setLocationStoreId(op.purposeLocationStoreId);
                        if (createCmd.getItem().getProductionDate() == null
                            && op.sourceInventoryProductionDate != null) {
                            createCmd.getItem().setProductionDate(op.sourceInventoryProductionDate);
                        }
                        if (createCmd.getItem().getExpirationDate() == null
                            && op.sourceInventoryExpirationDate != null) {
                            createCmd.getItem().setExpirationDate(op.sourceInventoryExpirationDate);
                        }
                    }
                    inventoryItemDomainService.createInventoryItem(createCmd);
                }
            } catch (BusinessException ex) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "目的库库存增加失败：" + ex.getMessage());
            }
        }

        // —— 对侧调入壳单须先于追溯落库，失败则整单回滚（库存已在上方源减/目增完成）。——
        Long shellApplicantId = head.getApplicantId();
        if (shellApplicantId == null) {
            shellApplicantId = this.requireWarehousePreparerPractitionerId(
                ErrorCodeConstants.WHS_TR_101,
                "用户未登录",
                "当前用户未绑定医务人员档案，无法生成调入壳单制单人");
        }
        String counterpartyTransferInType = this.resolveCounterpartyTransferInType(head);
        String generatedInBusNo;
        try {
            CreateTransferCommand shellCmd = transferOutMapper.toCreateTransferCommandForShellCounterpartyTransferIn(
                agreedLines, busNoTrim, counterpartyTransferInType, operatorId, shellApplicantId);
            generatedInBusNo = supplyRequestPricedWriteOrchestrator.createTransfer(shellCmd);
        } catch (BusinessException ex) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "同步生成对侧调入壳单失败：" + ex.getMessage());
        }

        transferPairCmd.setLines(transferLines);
        if (transferLines != null && !transferLines.isEmpty()) {
            try {
                traceNumberSupplyAgreeTraceOrchestrator.recordTransferPair(transferPairCmd);
            } catch (BusinessException ex) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "追溯码调出记录失败：" + ex.getMessage());
            }
        }
        // Asm：映射同意响应（含对侧调入壳单 busNo）
        return transferOutMapper.toAgreeTransferOutResponse(
            busNoTrim, SupplyStatus.AGREE.getCode(), generatedInBusNo);
    }

    /**
     * 驳回单据并记录原因。
     *
     * @param request 含 busNo 与驳回原因
     * @return 是否驳回成功
     */
    public RejectTransferOutResponse rejectTransferOut(RejectTransferOutRequest request) {
        // Gate：busNo、驳回原因与操作人
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "busNo 不能为空");
        }
        if (StringUtils.isEmpty(request.getChangeReason()) && StringUtils.isEmpty(request.getChangeReasonCode())) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "驳回原因不能为空");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.WHS_TR_101, "用户未登录");
        // —— 领域驳回请求。——
        try {
            supplyRequestDomainService.rejectRequest(transferOutMapper.toRejectRequestCommand(request, operatorId));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.WHS_TR_003);
        }
        // Asm：映射驳回响应
        return transferOutMapper.toRejectTransferOutResponse(true);
    }

    /**
     * 删除单据（仅允许草稿/可删态）。
     *
     * @param request 含业务单号 busNo
     * @return 是否删除成功
     */
    public RemoveTransferOutResponse removeTransferOut(RemoveTransferOutRequest request) {
        // Gate：busNo 与操作人
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "请求不能为空");
        }
        this.gateBusNo(request.getBusNo());
        Long operatorId = currentPractitionerResolver.requireOperatorId(ErrorCodeConstants.WHS_TR_101, "用户未登录");
        try {
            // Cmd：领域按 busNo 软删
            supplyRequestDomainService.removeByBusNo(transferOutMapper.toRemoveByBusNoCommand(request, operatorId));
        } catch (BusinessException ex) {
            throw this.mapSupplyWorkflowException(ex, ErrorCodeConstants.WHS_TR_005);
        }
        // Asm：映射删除响应
        return transferOutMapper.toRemoveTransferOutResponse(true);
    }

    /**
     * 分页查询单据选品（库存目录可用量）。
     *
     * @param request 含库房、物品表与分页参数
     * @return 选品行与分页元数据
     */
    public PageProductsForTransferOutResponse pageProductsForTransferOut(PageProductsForTransferOutRequest request) {
        pageWindowGate.requireNonNullPageWindow(request, ErrorCodeConstants.WHS_TR_001, "分页参数不能为空");
        if (request.getSourceLocationId() == null) {
            // Gate：分页窗口、机构与库房门禁
            // Pre：组装库存目录分页查询
            // Cmd：查询可用库存行
            // Asm：映射选品分页并增强价格
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "sourceLocationId 不能为空");
        }
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(ErrorCodeConstants.WHS_TR_101, "机构上下文缺失");
        Set<Long> allowed = this.resolveGatedWarehouseLocationIdsForWarehouseGate();
        this.assertWarehouseLocationAllowed(request.getSourceLocationId(), allowed);
        this.assertProductTableNameWhitelistForTransferOutSelection(request.getProductTableName());
        // —— 查询：源库库存分页（物品表白名单），再批量拼产品定义、批号维进价 LOT_NUMBER_COST 与目录槽。——
        InventoryItemPageQuery invQuery = new InventoryItemPageQuery();
        invQuery.setLocationId(request.getSourceLocationId());
        invQuery.setItemTable(request.getProductTableName().trim());
        // —— 前台可选：true 仅返回选品库位账面量>0 的批号行；false/未传不过滤数量。——
        invQuery.setPositiveQuantityOnly(request.getPositiveQuantityOnly());
        PageQueryBinder.bind(request, invQuery);
        Pageable pageable = PageRequest.of(
            request.springPageIndex(), request.getBoundedPageSize(), Sort.by(Sort.Direction.ASC, FieldNameConstants.ID));
        try {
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
                    log.warn("batchGetProductByIds failed for stock out selection", ex);
                }
            }
            String itemTable = request.getProductTableName().trim();
            List<Long> pageItemIds = new ArrayList<>();
            for (InventoryItemModel inv : page.getContent()) {
                if (inv != null && inv.getItemId() != null) {
                    pageItemIds.add(inv.getItemId());
                }
            }
            // —— 选品为批号行级展开（inventoryItemId 锚点）：库房账面量（不过期、不剔锁定）按 wkf_inventory_item.id 回填，与 assert 行级键一致。——
            Map<Long, BigDecimal> availableQtyByInventoryItemId = new HashMap<>();
            if (!pageItemIds.isEmpty()) {
                // Pre：库房账面量回填（不过期、不剔锁定；药库/药房/科室同口径）
                List<InventoryCatalogAvailabilityRowModel> availRows =
                    this.inventoryItemQueryService.findWarehouseOperableCatalogRowsForOrder(
                        itemTable, new ArrayList<>(pageItemIds), List.of(request.getSourceLocationId()));
                for (InventoryCatalogAvailabilityRowModel ar : availRows) {
                    if (ar == null || ar.getId() == null || ar.getQuantity() == null) {
                        continue;
                    }
                    if (!Objects.equals(ar.getLocationId(), request.getSourceLocationId())) {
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
                ProductDefinitionItemDto dto = transferOutMapper.toProductDefinitionItemDtoFromInventory(inv, pr);
                if (inv.getId() != null) {
                    // —— 账面量：与 assert 同一 inventoryItemId 行级键；过期/锁定均按账面回填。——
                    BigDecimal avail = availableQtyByInventoryItemId.get(inv.getId());
                    // 无账面行时展示 0，避免 null 误导前端
                    if (avail == null) {
                        avail = BigDecimal.ZERO;
                    }
                    dto.setAvailableQuantity(avail);
                } else {
                    // 缺库存行主键时不可回填可用量，统一展示 0
                    dto.setAvailableQuantity(BigDecimal.ZERO);
                }
                BigDecimal lotCostUnit = null;
                if (StringUtils.isNotEmpty(inv.getLotNumber())) {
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
                this.productSelectionPurposeLocationStoreEnrichSupport.enrichDefaultPurposeLocationStoreIdIfAbsent(
                    request.getPurposeLocationId(),
                    inv.getItemTable(),
                    inv.getItemId(),
                    inv.getLotNumber(),
                    dto.getPurposeLocationStoreId(),
                    dto::setPurposeLocationStoreId);
                records.add(dto);
            }
            // Asm：选品分页行货位 id/名称 enrich
            this.supplyLineLocationStoreNameEnrichSupport.enrichPickRows(
                records,
                InventorySupplyLineLocationStoreNameEnrichSupport.pickRowStoreIdGetter(
                    ProductDefinitionItemDto::getSourceLocationStoreId,
                    ProductDefinitionItemDto::getPurposeLocationStoreId,
                    ProductDefinitionItemDto::getLocationStoreId),
                ProductDefinitionItemDto::setLocationStoreId,
                ProductDefinitionItemDto::setLocationStoreName);
            // —— B.10.11：行已映射为 DTO，分页元数据仍取自同一 Spring Page（禁止手写 getNumber()+1）。——
            return PagedResultBuilder.build(new PageProductsForTransferOutResponse(), records, page);
        } catch (RuntimeException ex) {
            log.warn("pageProductsForTransferOut failed", ex);
            throw new BusinessException(ErrorCodeConstants.WHS_TR_102, "调出选品查询失败");
        }
    }

    /**
     * 列表行回填申请人、审批人姓名。
     *
     * @param rows        列表 DTO
     * @param detailLines 当前页全部供应请求明细
     */
    private void enrichTransferOutListDisplayNames(List<TransferOutListRowDto> rows, List<SupplyRequestModel> detailLines) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        if (detailLines == null || detailLines.isEmpty()) {
            return;
        }
        Set<Long> practitionerIds = new HashSet<>();
        for (TransferOutListRowDto row : rows) {
            if (row == null) {
                continue;
            }
            if (row.getApplicantId() != null) {
                practitionerIds.add(row.getApplicantId());
            }
            if (row.getApproverId() != null) {
                practitionerIds.add(row.getApproverId());
            }
        }
        Map<Long, String> practitionerNameById = new HashMap<>();
        for (Long pid : practitionerIds) {
            if (pid == null) {
                continue;
            }
            Practitioner pr = this.practitionerQueryService.findById(pid);
            if (pr != null && StringUtils.isNotEmpty(pr.getName())) {
                practitionerNameById.put(pid, pr.getName().trim());
            }
        }
        for (TransferOutListRowDto row : rows) {
            if (row == null) {
                continue;
            }
            if (row.getApplicantId() != null) {
                String name = practitionerNameById.get(row.getApplicantId());
                if (name != null) {
                    row.setCreatorName(name);
                }
            }
            if (row.getApproverId() != null) {
                String name = practitionerNameById.get(row.getApproverId());
                if (name != null) {
                    row.setApproverName(name);
                }
            }
        }
    }

    /**
     * 详情明细补齐产品展示名、规格与单位槽展示（B.10.8.1）。
     *
     * @param lines           详情明细行
     * @param products        批量产品读模型
     * @param terminologyMaps 单位/术语映射
     */
    private void enrichTransferOutDetailProductDisplay(
        List<TransferOutDetailLineDto> lines,
        Map<String, ProductDefinitionDisplayDto> products,
        ProductDefinitionSelectionTerminologyMaps terminologyMaps
    ) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        if (products == null || products.isEmpty()) {
            return;
        }
        Map<String, String> unitLabelByCode = null;
        if (terminologyMaps != null) {
            unitLabelByCode = terminologyMaps.getUnitLabelByCode();
        }
        for (TransferOutDetailLineDto dto : lines) {
            if (dto == null || StringUtils.isEmpty(dto.getItemTable()) || dto.getItemId() == null) {
                continue;
            }
            String key = ProductDefinitionKeyUtil.buildCompositeKey(
                dto.getItemTable().trim(), dto.getItemId());
            ProductDefinitionDisplayDto pr = products.get(key);
            if (pr == null) {
                continue;
            }
            dto.setProductName(pr.getProductName());
            dto.setSpecification(pr.getTotalVolume());
            dto.setManufacturer(pr.getManufacturer());
            dto.setUnitCodeDictText(ProductDefinitionCatalogUnitBandsAssembler.resolveUnitDisplayName(
                unitLabelByCode, dto.getUnitCode(), pr));
            ProductDefinitionCatalogEditorHintsDto catalog = dto.getProductCatalog();
            if (catalog != null && catalog.getUnitBands() != null && !catalog.getUnitBands().isEmpty()) {
                this.productDefinitionDisplayTerminologyAssembler.applyInboundUnitBandDisplayNames(
                    catalog.getUnitBands(), pr, terminologyMaps);
            }
        }
    }

    /**
     * 列表行回填目的药房展示名。
     *
     * @param rows 列表 DTO
     */
    private void enrichTransferOutListPurposeLocationNames(List<TransferOutListRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        // —— 目的药房 id 去重后批量查名，避免列表对 location 逐行点查。——
        Set<Long> purposeIds = new HashSet<>();
        for (TransferOutListRowDto row : rows) {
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
        // —— 回填列表展示列：未在 nameById 命中时保持 null。——
        for (TransferOutListRowDto row : rows) {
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
    private void enrichTransferOutListStatusEnumText(List<TransferOutListRowDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (TransferOutListRowDto row : rows) {
            if (row == null || StringUtils.isEmpty(row.getStatusEnum())) {
                continue;
            }
            // —— 列表行 statusEnum 为持久化 code：解析失败则展示文案留空。——
            SupplyStatus st = EnumUtil.fromCode(SupplyStatus.class, row.getStatusEnum().trim());
            if (st != null) {
                row.setStatusEnumText(st.getDisplay());
            }
        }
    }

    /**
     * 详情明细槽价与持久化行价对齐（BR-PRICE-SRC-001）。
     *
     * @param lines 详情明细行
     */
    private void enrichTransferOutDetailLines(List<TransferOutDetailLineDto> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        for (TransferOutDetailLineDto dto : lines) {
            if (dto == null) {
                continue;
            }
            ProductDefinitionCatalogEditorHintsDto cat = dto.getProductCatalog();
            if (cat == null) {
                continue;
            }
            // —— 历史单据：槽价仅锚 SupplyRequest 持久化行价（BR-PRICE-SRC-001）。——
            ProductDefinitionCatalogUnitBandsAssembler.enrichWarehouseDetailCatalogFromPersistedSupplyLinePrice(
                cat, dto.getPrice(), dto.getUnitCode(), null);
        }
    }

    /**
     * 详情回填源库可用量（拆零），与选品 {@code availableQuantity} 同口径。
     *
     * @param lines            详情明细行
     * @param sourceLocationId 调出源药库
     */
    private void enrichTransferOutDetailAvailableQuantity(
        List<TransferOutDetailLineDto> lines, Long sourceLocationId) {
        if (lines == null || lines.isEmpty() || sourceLocationId == null) {
            return;
        }
        // —— 按物品表分组批量取可用行，避免按明细行 N 次查库。——
        Map<String, List<Long>> itemIdsByTable = new HashMap<>();
        for (TransferOutDetailLineDto line : lines) {
            if (line == null || line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                continue;
            }
            String table = line.getItemTable().trim();
            itemIdsByTable.computeIfAbsent(table, k -> new ArrayList<>()).add(line.getItemId());
        }
        Map<String, Map<Long, Map<String, BigDecimal>>> availableByTableItemLot = new HashMap<>();
        for (Map.Entry<String, List<Long>> entry : itemIdsByTable.entrySet()) {
            String table = entry.getKey();
            List<Long> itemIds = entry.getValue();
            if (itemIds.isEmpty()) {
                continue;
            }
            // Pre：库房账面量回填（不过期、不剔锁定；药库/药房/科室同口径）
            List<InventoryCatalogAvailabilityRowModel> availRows =
                this.inventoryItemQueryService.findWarehouseOperableCatalogRowsForOrder(
                    table, itemIds, List.of(sourceLocationId));
            Map<Long, Map<String, BigDecimal>> byItem =
                availableByTableItemLot.computeIfAbsent(table, k -> new HashMap<>());
            for (InventoryCatalogAvailabilityRowModel ar : availRows) {
                if (ar == null || ar.getItemId() == null || ar.getQuantity() == null) {
                    continue;
                }
                if (!Objects.equals(ar.getLocationId(), sourceLocationId)) {
                    continue;
                }
                String normLot =
                    InventoryItemQueryService.normalizeLotNumberForAvailabilityMatch(ar.getLotNumber());
                byItem.computeIfAbsent(ar.getItemId(), k -> new HashMap<>())
                    .merge(normLot, ar.getQuantity(), BigDecimal::add);
            }
        }
        for (TransferOutDetailLineDto line : lines) {
            if (line == null) {
                continue;
            }
            if (line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                line.setAvailableQuantity(BigDecimal.ZERO);
                continue;
            }
            String table = line.getItemTable().trim();
            Map<Long, Map<String, BigDecimal>> byItem = availableByTableItemLot.get(table);
            BigDecimal avail = BigDecimal.ZERO;
            if (byItem != null) {
                Map<String, BigDecimal> byLot = byItem.get(line.getItemId());
                if (byLot != null) {
                    String normLot =
                        InventoryItemQueryService.normalizeLotNumberForAvailabilityMatch(line.getLotNumber());
                    BigDecimal v = byLot.get(normLot);
                    if (v != null) {
                        avail = v;
                    }
                }
            }
            line.setAvailableQuantity(avail);
        }
    }

    /**
     * 详情头回填经手人姓名，供前端下拉 pin 展示（避免仅有 id）。
     *
     * @param res 详情响应
     */
    private void enrichTransferOutDetailPractitionerName(GetTransferOutDetailResponse res) {
        if (res == null || res.getPractitionerId() == null) {
            return;
        }
        Practitioner pr = this.practitionerQueryService.findById(res.getPractitionerId());
        if (pr != null && StringUtils.isNotEmpty(pr.getName())) {
            res.setPractitionerName(pr.getName().trim());
        }
    }

    /**
     * 新建/编辑入口位置门控：源/目的均须为岗位可见且启用中的药库；
     * 同库不同货位允许（换货位）；库房与货位皆相同时拒绝。
     *
     * @param sourceLocationId       源药库主键
     * @param purposeLocationId      目的药库主键
     * @param sourceLocationStoreId  源货位；可空
     * @param purposeLocationStoreId 目的货位；可空
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_001} 位置越权或形态非法
     */
    private void assertTransferOutLocationGate(
        Long sourceLocationId,
        Long purposeLocationId,
        List<TransferOutLineDto> lines) {
        this.supplyLineLocationStoreAssertSupport.assertDualSideLinesNotSameStoreWhenSameLocation(
            sourceLocationId,
            purposeLocationId,
            lines,
            TransferOutLineDto::getSourceLocationStoreId,
            TransferOutLineDto::getPurposeLocationStoreId,
            ErrorCodeConstants.WHS_TR_001,
            "调出源与目的库位不能相同");
        Set<Long> warehouses = this.resolveGatedWarehouseLocationIdsForWarehouseGate();
        this.assertWarehouseLocationAllowed(sourceLocationId, warehouses);
        this.assertWarehouseLocationAllowed(purposeLocationId, warehouses);
    }

    /**
     * 当前用户可见的启用中药库位置 id 集合（源库门禁）。
     *
     * @return 药库 locationId 集合
     */
    private Set<Long> resolveGatedWarehouseLocationIdsForWarehouseGate() {
        return this.managedLocationIdsResolver.gatedLocationIdsFromActive(
            this.locationQueryService.listAllActiveWarehouses());
    }

    /**
     * 断言给定药库主键落在门控集合且为启用中药库形态。
     *
     * @param locationId 待校验库位
     * @param allowed    门控白名单
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_001} 越权或形态非法
     */
    private void assertWarehouseLocationAllowed(Long locationId, Set<Long> allowed) {
        this.managedLocationIdsResolver.assertLocationInManagedGate(
            locationId, allowed, ErrorCodeConstants.WHS_TR_001, "药库位置不在当前用户可选药库范围");
        if (locationId == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "药库位置不在当前用户可选药库范围");
        }
        Optional<Location> locOpt = locationQueryService.findOptionalById(locationId);
        if (locOpt.isEmpty()
            || !LocationForm.WAREHOUSE.getCode().equals(locOpt.get().getFormEnum())
            || !LocationStatus.ACTIVE.getCode().equals(locOpt.get().getStatusEnum())) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "源位置须为启用中的药库");
        }
    }

    /**
     * 库房调出单制单人（{@code wkf_supply_request.applicant_id}）：取当前登录用户绑定医务人员主键；
     * 与命令 {@code operatorId}（用户主键、库存与审计侧操作人）区分，不经请求体代传。
     *
     * @param notLoggedInErrorCode   未登录或缺用户主键时错误码
     * @param notLoggedInMessage     未登录提示
     * @param noPractitionerMessage  已登录但未绑定医务人员时的提示
     * @return 非空医务人员主键
     * @throws BusinessException 无登录用户或未绑定医务人员
     */
    private Long requireWarehousePreparerPractitionerId(
        String notLoggedInErrorCode,
        String notLoggedInMessage,
        String noPractitionerMessage) {
        return this.currentPractitionerResolver.requirePractitionerId(notLoggedInErrorCode, noPractitionerMessage);
    }

    /**
     * 调出明细行须携带制单时间 {@code occurrence_time}（由前端传入）；草稿阶段不写申请时间。
     */
    private void assertTransferOutLinesOccurrencePresent(List<TransferOutLineDto> lines) {
        if (lines == null) {
            return;
        }
        for (TransferOutLineDto line : lines) {
            if (line == null) {
                continue;
            }
            if (line.getOccurrenceTime() == null) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "调出明细制单时间不能为空");
            }
        }
    }

    /**
     * 业务单号非空门禁（多处写接口复用）。
     *
     * @param busNo 业务单号
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_001} 空白
     */
    private void gateBusNo(String busNo) {
        if (StringUtils.isEmpty(busNo)) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "busNo 不能为空");
        }
    }

    /**
     * 写路径前置：按单号加载供应行；无数据视为调出单不存在，再断言类型为药库调出。
     *
     * @param busNo 业务单号，须已由 {@link #gateBusNo(String)} 校验非空
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_103} 不存在或类型非调出
     */
    private void preAssertCabinetTransferOut(String busNo) {
        SupplyByBusNoQuery q = new SupplyByBusNoQuery();
        q.setBusNo(busNo.trim());
        List<SupplyRequestModel> lines = supplyRequestQueryService.getSupplyByBusNo(q);
        if (lines.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_103, "调出单不存在");
        }
        this.assertCabinetTransferOut(lines);
    }

    /**
     * 断言供应请求行集合均为药库调出类型（读模型/写模型混用路径的公共守卫）。
     *
     * @param lines 行集合，可为 null
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_103} 存在非调出类型行
     */
    private void assertCabinetTransferOut(List<SupplyRequestModel> lines) {
        for (SupplyRequestModel line : lines) {
            if (line == null) {
                continue;
            }
            if (!SupplyType.CABINET_TRANSFER_OUT.getCode().equals(line.getTypeEnum())) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_103, "单据类型非药库调出单");
            }
        }
    }

    /**
     * 列表筛选可选校验：若传入 {@code typeEnum}，则必须为 {@link SupplyType#CABINET_TRANSFER_OUT}（防前端误传其它供应类型）。
     *
     * @param typeEnumCode 请求筛选类型 code，可 null 或空白
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_001} 非法类型
     */
    private void validateOptionalTransferOutTypeEnum(String typeEnumCode) {
        if (StringUtils.isEmpty(typeEnumCode)) {
            return;
        }
        SupplyType declared = EnumUtil.fromCode(SupplyType.class, typeEnumCode.trim());
        if (declared == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "typeEnum 非法");
        }
        if (declared != SupplyType.CABINET_TRANSFER_OUT) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "typeEnum 必须为药库调出单类型");
        }
    }

    /**
     * 调出单不得关联药房请领上游；请领执行由药库出库（AS-INV-WHS-003）承接。
     *
     * @param originalBusNo 请求中的上游单号，非空白即拒绝
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_002}
     */
    private void assertTransferOutDoesNotReferencePharmacyRequisition(String originalBusNo) {
        if (StringUtils.isNotEmpty(originalBusNo)) {
            throw new BusinessException(
                ErrorCodeConstants.WHS_TR_002,
                "药库调出单不支持关联药房请领单，请使用药库出库单");
        }
    }

    /**
     *
     * <p><strong>数量口径</strong>：{@code item_quantity} 与 {@code wkf_inventory_item.quantity} 均为拆零单位；{@code unit_code} 不参与比较。</p>
     *
     * <p><strong>两阶段</strong>：</p>
     * <ul>
     *   <li><strong>阶段 A</strong>：行携带 {@code inventoryItemId} 时，按 {@code wkf_inventory_item.id} 批量取可用行，
     *   核对库位、物品表、物品 id 与（若填写）归一化批号后，再比请求量与行上可用量。</li>
     *   <li><strong>阶段 B</strong>：未携带库存主键时，在内存按「物品 + 归一化批号」聚合同品同批请求；无批号键时与该品在源库全部可用批之和比较。</li>
     * </ul>
     *
     * @param sourceLocationId 调出来源药库
     * @param lines            草稿明细
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_001} 字段缺失或可用量不足
     */
    private void assertTransferOutDraftLinesWithinSourceAvailableInventory(Long sourceLocationId, List<TransferOutLineDto> lines) {
        if (sourceLocationId == null || lines == null || lines.isEmpty()) {
            return;
        }
        List<Long> locationIds = List.of(sourceLocationId);
        // —— 阶段 A：带 inventoryItemId —— 行级门禁，避免仅靠批号字符串聚合时把可用量算成 0 或算错批。
        Map<Long, BigDecimal> requestedByInventoryItemId = new LinkedHashMap<>();
        Map<Long, TransferOutLineDto> sampleLineByInventoryItemId = new LinkedHashMap<>();
        for (TransferOutLineDto line : lines) {
            if (line == null) {
                continue;
            }
            if (line.getInventoryItemId() == null) {
                continue;
            }
            if (line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "调出明细须包含有效物品表与主键");
            }
            if (StringUtils.isEmpty(line.getUnitCode())) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "调出明细单位不能为空");
            }
            String table = line.getItemTable().trim();
            BigDecimal splitQty = SupplyPersistedSplitQuantity.requireMedicationOrDeviceTableAndPositiveSplitQuantity(
                table, line.getItemQuantity(), ErrorCodeConstants.WHS_TR_001, "调出明细数量须为正数");
            Long invId = line.getInventoryItemId();
            // —— 同一库存行多明细：调出拆零数量先累加再与该行可用量比（与调入阶段 A 对称）。——
            requestedByInventoryItemId.merge(invId, splitQty, BigDecimal::add);
            if (!sampleLineByInventoryItemId.containsKey(invId)) {
                sampleLineByInventoryItemId.put(invId, line);
            }
        }
        if (!requestedByInventoryItemId.isEmpty()) {
            List<Long> invIds = new ArrayList<>(requestedByInventoryItemId.keySet());
            // Pre：库房账面量回填（不过期、不剔锁定；药库/药房/科室同口径）
            List<InventoryCatalogAvailabilityRowModel> rowsById =
                this.inventoryItemQueryService.findWarehouseOperableCatalogRowsForInventoryItemIds(invIds, locationIds);
            Map<Long, InventoryCatalogAvailabilityRowModel> rowByInventoryItemId = new HashMap<>();
            for (InventoryCatalogAvailabilityRowModel row : rowsById) {
                if (row == null || row.getId() == null) {
                    continue;
                }
                rowByInventoryItemId.put(row.getId(), row);
            }
            for (Map.Entry<Long, BigDecimal> want : requestedByInventoryItemId.entrySet()) {
                Long invId = want.getKey();
                BigDecimal requested = want.getValue();
                // —— 可用投影必须仍包含该 id；缺失则说明草稿引用了已不可用库存行。——
                InventoryCatalogAvailabilityRowModel row = rowByInventoryItemId.get(invId);
                TransferOutLineDto sample = sampleLineByInventoryItemId.get(invId);
                if (row == null || sample == null) {
                    throw new BusinessException(
                        ErrorCodeConstants.WHS_TR_001,
                        "所选库存行不存在或已变更，请刷新选品后再试");
                }
                if (!Objects.equals(row.getLocationId(), sourceLocationId)) {
                    throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "所选库存行与当前源药库不一致");
                }
                String rowTable = "";
                if (row.getItemTable() != null) {
                    rowTable = row.getItemTable().trim();
                }
                if (!rowTable.equals(sample.getItemTable().trim())) {
                    throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "所选库存行物品表与明细不一致");
                }
                if (!Objects.equals(row.getItemId(), sample.getItemId())) {
                    throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "所选库存行物品主键与明细不一致");
                }
                String lineLotKey = InventoryItemQueryService.normalizeLotNumberForAvailabilityMatch(sample.getLotNumber());
                if (!lineLotKey.isEmpty()) {
                    // —— 明细声明批号则必须与库存行归一化批号一致，防止串批调出。——
                    String rowLotKey = InventoryItemQueryService.normalizeLotNumberForAvailabilityMatch(row.getLotNumber());
                    if (!lineLotKey.equals(rowLotKey)) {
                        throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "明细批号与所选库存行批号不一致");
                    }
                }
                BigDecimal available = row.getQuantity();
                if (available == null) {
                    available = BigDecimal.ZERO;
                }
                if (requested.compareTo(available) > 0) {
                    throw new BusinessException(
                        ErrorCodeConstants.WHS_TR_001,
                        "源库该库存行可用量不足，请减少调出数量或刷新库存后再试");
                }
            }
        }
        // —— 阶段 B：无 inventoryItemId —— 在固定来源库位 + 物品表下用「物品 id → 归一化批号」二维 Map 聚合，与 DM 四列唯一一致。
        Map<String, Map<Long, Map<String, BigDecimal>>> requestedByLotByTable = new HashMap<>();
        Map<String, Map<Long, BigDecimal>> requestedWithoutLotByTable = new HashMap<>();
        for (TransferOutLineDto line : lines) {
            if (line == null) {
                continue;
            }
            if (line.getInventoryItemId() != null) {
                continue;
            }
            if (line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "调出明细须包含有效物品表与主键");
            }
            if (StringUtils.isEmpty(line.getUnitCode())) {
                throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "调出明细单位不能为空");
            }
            String table = line.getItemTable().trim();
            Long itemId = line.getItemId();
            BigDecimal splitQty = SupplyPersistedSplitQuantity.requireMedicationOrDeviceTableAndPositiveSplitQuantity(
                table, line.getItemQuantity(), ErrorCodeConstants.WHS_TR_001, "调出明细数量须为正数");
            String lotKeyPart = InventoryItemQueryService.normalizeLotNumberForAvailabilityMatch(line.getLotNumber());
            if (lotKeyPart.isEmpty()) {
                // 调出行未约束到具体批号：用该物品在来源库全部可用批之和做上限（与调入阶段 B「无批号」语义一致）。
                Map<Long, BigDecimal> perItem =
                    requestedWithoutLotByTable.computeIfAbsent(table, t -> new HashMap<>());
                perItem.merge(itemId, splitQty, BigDecimal::add);
            } else {
                // 调出行约束到批号：在固定库位 + 表名下按物品 id 与归一化批号累加请求量。
                requestedByLotByTable
                    .computeIfAbsent(table, t -> new HashMap<>())
                    .computeIfAbsent(itemId, i -> new HashMap<>())
                    .merge(lotKeyPart, splitQty, BigDecimal::add);
            }
        }
        Set<String> itemTables = new LinkedHashSet<>();
        itemTables.addAll(requestedByLotByTable.keySet());
        itemTables.addAll(requestedWithoutLotByTable.keySet());
        for (String itemTable : itemTables) {
            // —— 每张物理表单独查可用目录：避免跨表 OR 混用谓词。——
            Map<Long, Map<String, BigDecimal>> wantedByItemLot =
                requestedByLotByTable.getOrDefault(itemTable, Collections.emptyMap());
            Map<Long, BigDecimal> wantedWithoutLot = requestedWithoutLotByTable.getOrDefault(itemTable, Collections.emptyMap());
            Set<Long> itemIds = new LinkedHashSet<>();
            itemIds.addAll(wantedByItemLot.keySet());
            itemIds.addAll(wantedWithoutLot.keySet());
            if (itemIds.isEmpty()) {
                continue;
            }
            // Pre：库房账面量回填（不过期、不剔锁定；药库/药房/科室同口径）
            List<InventoryCatalogAvailabilityRowModel> rows =
                this.inventoryItemQueryService.findWarehouseOperableCatalogRowsForOrder(
                    itemTable, new ArrayList<>(itemIds), locationIds);
            Map<Long, Map<String, BigDecimal>> availableByItemLot = new HashMap<>();
            Map<Long, BigDecimal> availableByItemId = new HashMap<>();
            for (InventoryCatalogAvailabilityRowModel row : rows) {
                if (row == null || row.getItemId() == null || row.getQuantity() == null) {
                    continue;
                }
                if (!Objects.equals(row.getLocationId(), sourceLocationId)) {
                    continue;
                }
                Long itemId = row.getItemId();
                String normLot = InventoryItemQueryService.normalizeLotNumberForAvailabilityMatch(row.getLotNumber());
                availableByItemLot
                    .computeIfAbsent(itemId, k -> new HashMap<>())
                    .merge(normLot, row.getQuantity(), BigDecimal::add);
                availableByItemId.merge(itemId, row.getQuantity(), BigDecimal::add);
            }
            // —— 有批号维请求：逐归一化批号键与聚合可用量比。——
            for (Map.Entry<Long, Map<String, BigDecimal>> wantItem : wantedByItemLot.entrySet()) {
                Long itemId = wantItem.getKey();
                Map<String, BigDecimal> wantedLots = wantItem.getValue();
                Map<String, BigDecimal> availLots = availableByItemLot.getOrDefault(itemId, Collections.emptyMap());
                for (Map.Entry<String, BigDecimal> wantLot : wantedLots.entrySet()) {
                    BigDecimal requested = wantLot.getValue();
                    BigDecimal available = availLots.getOrDefault(wantLot.getKey(), BigDecimal.ZERO);
                    if (requested.compareTo(available) > 0) {
                        throw new BusinessException(
                            ErrorCodeConstants.WHS_TR_001,
                            "源库该批号可用量不足，请减少调出数量或刷新库存后再试");
                    }
                }
            }
            // —— 无批号维请求：与按品纵向汇总的可用总量比（允许多批混扣）。——
            for (Map.Entry<Long, BigDecimal> want : wantedWithoutLot.entrySet()) {
                BigDecimal requested = want.getValue();
                BigDecimal available = availableByItemId.getOrDefault(want.getKey(), BigDecimal.ZERO);
                if (requested.compareTo(available) > 0) {
                    throw new BusinessException(
                        ErrorCodeConstants.WHS_TR_001,
                        "源库可用量不足，请减少调出数量或刷新库存后再试");
                }
            }
        }
    }

    /**
     * 读取同号调出单首行状态枚举（提交/撤回后用于响应装配；无行或状态码空白时返回 null）。
     *
     * @param busNo 业务单号
     * @return 首行状态枚举；无法解析时返回 null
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
     * 新建/编辑草稿：追溯码总串与逗号分段长度宽限校验（与进货同源常量 {@link GeneralSharedConstants#TRACE_NO_WIDE_MAX_LENGTH}）。
     *
     * @param lines     调出明细，可 null
     * @param errorCode 失败时业务错误码（新建与修订可区分）
     * @throws BusinessException 超长
     */
    private void assertTransferOutTraceNosWithinWideLimit(List<TransferOutLineDto> lines, String errorCode) {
        if (lines == null) {
            return;
        }
        int maxLen = GeneralSharedConstants.TRACE_NO_WIDE_MAX_LENGTH;
        for (TransferOutLineDto line : lines) {
            if (line == null || StringUtils.isEmpty(line.getTraceNo())) {
                continue;
            }
            String raw = line.getTraceNo();
            if (raw.length() > maxLen) {
                throw new BusinessException(errorCode, "追溯码长度超过允许上限（" + maxLen + "）");
            }
            for (String part : raw.split(GeneralSharedConstants.COMMA)) {
                String t = part.trim();
                if (t.isEmpty()) {
                    continue;
                }
                if (t.length() > maxLen) {
                    throw new BusinessException(errorCode, "追溯码片段长度超过允许上限（" + maxLen + "）");
                }
            }
        }
    }

    /**
     * 将批号规范为库存五元组匹配用字符串（空批号用空串与领域查询约定一致）。
     *
     * @param lotNumber 原始批号，可 null
     * @return trim 后字符串；空白则为空串
     */
    private String resolveLotNumberForTransferOutInventory(String lotNumber) {
        if (StringUtils.isEmpty(lotNumber)) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        return lotNumber.trim();
    }

    /**
     * 从批量产品读模型中解析展示名称（目的库新建库存项时需要非空名称）。
     *
     * @param line          供应请求行
     * @param productByKey  复合键 → 产品读模型
     * @return 非空商品名；键缺失时抛业务异常
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_104} 产品定义缺失
     */
    private String resolveProductName(SupplyRequestModel line, Map<String, ProductDefinitionDisplayDto> productByKey) {
        if (line == null || StringUtils.isEmpty(line.getItemTable()) || line.getItemId() == null) {
            return GeneralSharedConstants.EMPTY_STRING;
        }
        String key = ProductDefinitionKeyUtil.buildCompositeKey(line.getItemTable(), line.getItemId());
        ProductDefinitionDisplayDto pr = productByKey.get(key);
        if (pr == null || StringUtils.isEmpty(pr.getProductName())) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "产品定义缺失，无法解析展示名称");
        }
        return pr.getProductName().trim();
    }

    /**
     * 解析追溯记录上的源位置类型持久化 code：优先行上源类型，其次头行，最后默认药库（{@link SupplyRequestType#CABINET}）。
     *
     * @param line 当前明细行，可 null
     * @param head 同号头行，可 null
     * @return 位置类型 code，永不为 null
     */
    private String resolveSourceLocationTypeCode(SupplyRequestModel line, SupplyRequestModel head) {
        if (line != null && StringUtils.isNotEmpty(line.getSourceTypeEnum())) {
            return line.getSourceTypeEnum().trim();
        }
        if (head != null && StringUtils.isNotEmpty(head.getSourceTypeEnum())) {
            return head.getSourceTypeEnum().trim();
        }
        return SupplyRequestType.CABINET.getCode();
    }

    /**
     * 药库出库目的库位类型码：行/头 purposeTypeEnum 优先，否则按 purposeLocationId 解析。
     *
     * @param line 明细行
     * @param head 单头行
     * @return 目的类型码
     */
    private String resolvePurposeLocationTypeCode(SupplyRequestModel line, SupplyRequestModel head) {
        if (line != null && StringUtils.isNotEmpty(line.getPurposeTypeEnum())) {
            return line.getPurposeTypeEnum().trim();
        }
        if (head != null && StringUtils.isNotEmpty(head.getPurposeTypeEnum())) {
            return head.getPurposeTypeEnum().trim();
        }
        Long purposeLocationId = null;
        if (line != null && line.getPurposeLocationId() != null) {
            purposeLocationId = line.getPurposeLocationId();
        } else if (head != null && head.getPurposeLocationId() != null) {
            purposeLocationId = head.getPurposeLocationId();
        }
        if (purposeLocationId != null) {
            return this.locationQueryService.requireSupplyRequestTypeForLocationId(purposeLocationId).getCode();
        }
        return SupplyRequestType.CABINET.getCode();
    }

    /**
     * 选品物品表须为药品或器械定义表。
     *
     * @param raw 请求中的 productTableName
     */
    private void assertProductTableNameWhitelistForTransferOutSelection(String raw) {
        if (StringUtils.isEmpty(raw)) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "productTableName 不能为空");
        }
        String table = raw.trim();
        if (!TableNameConstants.MED_MEDICATION_DEFINITION.equals(table)
            && !TableNameConstants.ADM_DEVICE_DEFINITION.equals(table)) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_001, "productTableName 非法");
        }
    }

    /**
     * 供应工作流领域异常到调出接口错误码的归一映射（非法参数类错误回落到接口默认码）。
     *
     * @param ex          领域抛出的业务异常
     * @param defaultCode 当 {@code ex} 为 {@link ErrorCodeConstants#SUPPLY_REQUEST_INVALID_ARGUMENT} 时包装为该码；否则原样返回 {@code ex}
     * @return 供调用方继续抛出的异常实例
     */
    private BusinessException mapSupplyWorkflowException(BusinessException ex, String defaultCode) {
        if (ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT.equals(ex.getErrorCode())) {
            return new BusinessException(defaultCode, ex.getMessage());
        }
        return ex;
    }

    /**
     * 同意链专用：将 {@code agreeRequest} 抛出的非法参数类错误分流为「重复同意」与「其它工作流拒绝」。
     *
     * @param ex 领域业务异常
     * @return 非法参数类：按文案含「已同意」映射为 {@link ErrorCodeConstants#WHS_TR_104}，否则为 {@link ErrorCodeConstants#WHS_TR_003}；其它错误码原样返回 {@code ex}
     */
    private BusinessException mapAgreeException(BusinessException ex) {
        if (ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT.equals(ex.getErrorCode())) {
            String msg = ex.getMessage();
            if (msg != null && msg.contains("已同意")) {
                return new BusinessException(ErrorCodeConstants.WHS_TR_104, msg);
            }
            return new BusinessException(ErrorCodeConstants.WHS_TR_003, msg);
        }
        return ex;
    }

    /**
     * 按调出单目的位置类型解析对侧调入壳单的 {@code type_enum}。
     *
     * @param head 已同意调出头行
     * @return 对侧调入 type 持久化码
     * @throws BusinessException {@link ErrorCodeConstants#WHS_TR_104} 目的位置类型无法映射
     */
    private String resolveCounterpartyTransferInType(SupplyRequestModel head) {
        if (head == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "调出头行缺失，无法解析对侧调入类型");
        }
        Long purposeLocationId = head.getPurposeLocationId();
        if (purposeLocationId == null) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "调出头行缺少目的库位，无法生成调入壳单");
        }
        Optional<Location> locOpt = locationQueryService.findOptionalById(purposeLocationId);
        if (locOpt.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "目的库位不存在，无法生成调入壳单");
        }
        String formCode = locOpt.get().getFormEnum();
        // 平级调拨：药库调出目的须同为药库，对侧壳单恒为 CABINET_TRANSFER_IN
        if (!LocationForm.WAREHOUSE.getCode().equals(formCode)) {
            throw new BusinessException(ErrorCodeConstants.WHS_TR_104, "药库调出目的须为药库（平级调拨）");
        }
        return SupplyType.CABINET_TRANSFER_IN.getCode();
    }

    /**
     * 同意调出编排内部结构：承载目的侧入账所需字段（在源库合并扣减之后逐条消费）。
     */
    private static final class TransferOutDestIncr {
        private SupplyRequestModel line;
        private Long purposeLocationId;
        /** 目的货位主键（可空；与 purposeLocationId 成对用于六元组匹配）。 */
        private Long purposeLocationStoreId;
        private BigDecimal splitQty;
        private String resolvedLot;
        private String productName;
        private String splitUnitCode;
    /** 目的侧新建库存行时冗余分类/检索码；与 agree 循环内批量读模型快照一致。 */
        private ProductDefinitionDisplayDto productDefinition;
    /** 源库命中行上的供应商标识，用于目的库六元组定位与首次建账 {@code supplier_id}。 */
        private Long sourceInventorySupplierId;
    /** 源库命中行生产日期，目的库新建时供应行未带 {@code start_time} 则承袭。 */
        private LocalDateTime sourceInventoryProductionDate;
    /** 源库命中行效期，目的库新建时供应行未带 {@code end_time} 则承袭。 */
        private LocalDateTime sourceInventoryExpirationDate;
    }
}
