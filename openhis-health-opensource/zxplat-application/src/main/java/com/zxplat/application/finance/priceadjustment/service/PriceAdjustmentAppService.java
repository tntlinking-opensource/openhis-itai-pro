/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.priceadjustment.service;

import com.zxplat.application.finance.priceadjustment.dto.AdjustableItemRowDto;
import com.zxplat.application.finance.priceadjustment.dto.PriceAdjustmentDetailDto;
import com.zxplat.application.finance.priceadjustment.dto.PriceAdjustmentLineDto;
import com.zxplat.application.finance.priceadjustment.dto.FreshUnsignedDraftTipDto;
import com.zxplat.application.finance.priceadjustment.dto.InTransitCheckDto;
import com.zxplat.application.finance.priceadjustment.dto.LockPreviewRowDto;
import com.zxplat.application.finance.priceadjustment.dto.PriceAdjustmentDocumentListRowDto;
import com.zxplat.application.finance.priceadjustment.mapper.PriceAdjustmentMapper;
import com.zxplat.application.finance.priceadjustment.support.PriceAdjustmentDraftPricingAssembler;
import com.zxplat.application.finance.priceadjustment.support.PriceAdjustmentLogisticsDetailLocationExpandSupport;
import com.zxplat.application.finance.priceadjustment.support.PriceAdjustmentUnsignedDraftPolicySupport;
import com.zxplat.domain.share.constants.CustomConstants;
import com.zxplat.application.finance.priceadjustment.request.AbandonClinicalUnsignedDraftsRequest;
import com.zxplat.application.finance.priceadjustment.request.ApprovePriceAdjustmentRequest;
import com.zxplat.application.finance.priceadjustment.request.CheckInTransitForSubmitRequest;
import com.zxplat.application.finance.priceadjustment.request.ExistsPendingByItemRequest;
import com.zxplat.application.finance.priceadjustment.request.GetPriceAdjustmentDocumentRequest;
import com.zxplat.application.finance.priceadjustment.request.InitPriceAdjustmentRequest;
import com.zxplat.application.finance.priceadjustment.request.LoadClinicalOldPriceRequest;
import com.zxplat.application.finance.priceadjustment.request.LoadLogisticsAdjustmentSnapshotRequest;
import com.zxplat.application.finance.priceadjustment.request.PagePriceAdjustmentDocumentRequest;
import com.zxplat.application.finance.priceadjustment.request.PreviewSubmitLocksRequest;
import com.zxplat.application.finance.priceadjustment.request.RejectPriceAdjustmentRequest;
import com.zxplat.application.finance.priceadjustment.request.SavePriceAdjustmentDraftRequest;
import com.zxplat.application.finance.priceadjustment.request.SearchAdjustableItemRequest;
import com.zxplat.application.finance.priceadjustment.request.SubmitPriceAdjustmentRequest;
import com.zxplat.application.finance.priceadjustment.request.WithdrawPriceAdjustmentDraftRequest;
import com.zxplat.application.finance.priceadjustment.response.AbandonClinicalUnsignedDraftsResponse;
import com.zxplat.application.finance.priceadjustment.response.ApprovePriceAdjustmentResponse;
import com.zxplat.application.finance.priceadjustment.response.CheckInTransitForSubmitResponse;
import com.zxplat.application.finance.priceadjustment.response.ExistsPendingByItemResponse;
import com.zxplat.application.finance.priceadjustment.response.InitPriceAdjustmentResponse;
import com.zxplat.application.finance.priceadjustment.response.LoadClinicalOldPriceResponse;
import com.zxplat.application.finance.priceadjustment.response.LoadLogisticsAdjustmentSnapshotResponse;
import com.zxplat.application.finance.priceadjustment.response.PagePriceAdjustmentDocumentResponse;
import com.zxplat.application.finance.priceadjustment.response.PreviewSubmitLocksResponse;
import com.zxplat.application.finance.priceadjustment.response.PriceAdjustmentDocumentResponse;
import com.zxplat.application.finance.priceadjustment.response.RejectPriceAdjustmentResponse;
import com.zxplat.application.finance.priceadjustment.response.SavePriceAdjustmentDraftResponse;
import com.zxplat.application.finance.priceadjustment.response.SearchAdjustableItemsResponse;
import com.zxplat.application.finance.priceadjustment.response.SubmitPriceAdjustmentResponse;
import com.zxplat.application.finance.priceadjustment.response.WithdrawPriceAdjustmentDraftResponse;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.workflow.activitydefinition.service.ActivityDefinitionQueryService;
import com.zxplat.domain.custom.priceadjustment.command.ApprovePriceAdjustmentCommand;
import com.zxplat.domain.custom.priceadjustment.command.RejectPriceAdjustmentCommand;
import com.zxplat.domain.custom.priceadjustment.command.ResubmitPriceAdjustmentCommand;
import com.zxplat.domain.custom.priceadjustment.command.SavePriceAdjustmentDraftCommand;
import com.zxplat.domain.custom.priceadjustment.command.SubmitPriceAdjustmentCommand;
import com.zxplat.domain.custom.priceadjustment.command.WithdrawPriceAdjustmentDraftCommand;
import com.zxplat.domain.custom.priceadjustment.entity.PriceAdjustment;
import com.zxplat.domain.custom.priceadjustment.queries.PriceAdjustmentDocumentListQuery;
import com.zxplat.domain.custom.priceadjustment.queries.model.PriceAdjustmentDocumentQueryModel;
import com.zxplat.domain.custom.priceadjustment.queries.model.PriceAdjustmentImpactSummaryQueryModel;
import com.zxplat.domain.custom.priceadjustment.queries.model.PriceAdjustmentLineQueryModel;
import com.zxplat.domain.custom.priceadjustment.service.PriceAdjustmentDomainService;
import com.zxplat.domain.custom.priceadjustment.service.PriceAdjustmentQueryService;
import com.zxplat.domain.custom.priceadjustment.support.PriceAdjustmentItemTableSupport;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.PriceAdjustmentStatus;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.workflow.inventoryitem.command.LockInventoryCommand;
import com.zxplat.domain.workflow.inventoryitem.command.UnlockByBusNoCommand;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemDomainService;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemQueryService;
import com.zxplat.application.shared.validator.CurrentManagedOrganizationIdsResolver;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.domain.infrastructure.platform.authorization.FinanceApprovalRoleGate;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.application.finance.priceadjustment.support.PriceAdjustmentApprovePricingOrchestration;
import com.zxplat.application.finance.priceadjustment.support.PriceAdjustmentInTransitChecker;
import com.zxplat.application.finance.priceadjustment.support.PriceAdjustmentLockPreviewLoader;
import com.zxplat.application.finance.priceadjustment.support.PriceAdjustmentLogisticsSnapshotAssembler;
import com.zxplat.application.finance.priceadjustment.support.PriceAdjustmentPackageQuantitySupport;
import com.zxplat.application.finance.priceadjustment.support.dto.LogisticsDetailSnapshotRowDto;
import com.zxplat.application.finance.priceadjustment.support.dto.PriceAdjustmentInTransitCheckDto;
import com.zxplat.application.finance.priceadjustment.support.dto.PriceAdjustmentLockPreviewRowDto;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.application.shared.product.ProductDefinitionCatalogPageLoader;
import com.zxplat.application.shared.product.ProductDefinitionPageQuery;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 财务管理 · 价格调整应用编排（AS-FIN-PRC-001）。
 *
 * <p>职责边界：单页调价全链路 IF-PRC-01～14；写侧委托 {@link PriceAdjustmentDomainService} 与库存/定价白名单方法；
 * 跨聚合读组装委托 {@code module.querysupport.priceadjustment}。</p>
 *
 * <p>接入说明：由 AppServiceControllerRegistrar 注册为
 * {@code POST /api/app/priceAdjustment/{methodName}}；不另写 RestController。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PriceAdjustmentAppService {

    /** 会话操作人解析（写路径 operatorId/submitterId/approverId）。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;

    /** 会话操作科室解析（制单机构 org_id、列表收窄、医疗服务选品）。 */
    private final CurrentManagedOrganizationIdsResolver managedOrganizationIdsResolver;

    /** 财务审批 Gate（approve/reject 须持有用户管理分配的 ROLE_ACCOUNTANT）。 */
    private final FinanceApprovalRoleGate financeApprovalRoleGate;

    /** 分页窗口 Gate（列表/选品 IF）。 */
    private final PageWindowGate pageWindowGate;

    /** 调价写侧领域服务。 */
    private final PriceAdjustmentDomainService priceAdjustmentDomainService;

    /** 调价读侧查询服务。 */
    private final PriceAdjustmentQueryService priceAdjustmentQueryService;

    /** 库存写侧（提交加锁 / 审批解锁）。 */
    private final InventoryItemDomainService inventoryItemDomainService;

    /** 库存读侧（选品可用量汇总）。 */
    private final InventoryItemQueryService inventoryItemQueryService;

    /** 定价读侧（诊疗调前价）。 */
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;

    /** 诊疗定义读侧（禁套餐父项调价 / 子项级联父价）。 */
    private final ActivityDefinitionQueryService activityDefinitionQueryService;

    /** 医务人员读侧（列表/详情展示名 enrich）。 */
    private final PractitionerQueryService practitionerQueryService;

    /** 库位读侧（详情/快照库房展示名）。 */
    private final LocationQueryService locationQueryService;

    /** 产品目录分页加载（药/耗/诊疗选品）。 */
    private final ProductDefinitionCatalogPageLoader productDefinitionCatalogPageLoader;

    /** 产品定义批量加载（详情/列表 enrich）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;

    /** 物流批号快照组装。 */
    private final PriceAdjustmentLogisticsSnapshotAssembler logisticsSnapshotAssembler;

    /** 物流调价拆零→包装数量换算。 */
    private final PriceAdjustmentPackageQuantitySupport packageQuantitySupport;

    /** 提交前在途预检。 */
    private final PriceAdjustmentInTransitChecker inTransitChecker;

    /** 未签发草稿 48h 策略（过期静默废弃 / 新鲜提示）。 */
    private final PriceAdjustmentUnsignedDraftPolicySupport unsignedDraftPolicySupport;

    /** 提交锁预览加载。 */
    private final PriceAdjustmentLockPreviewLoader lockPreviewLoader;

    /** 审批同意定价落库编排。 */
    private final PriceAdjustmentApprovePricingOrchestration approvePricingOrchestration;

    /** Request/Response 与 Command 映射。 */
    private final PriceAdjustmentMapper priceAdjustmentMapper;

    /** 草稿落库前调前价权威回填。 */
    private final PriceAdjustmentDraftPricingAssembler draftPricingSupport;

    /** 物流草稿子表按库房+批号展开（日结按库；回显仍合并批号）。 */
    private final PriceAdjustmentLogisticsDetailLocationExpandSupport logisticsDetailLocationExpandSupport;

    /**
     * 价格调整页初始化（IF-PRC-01）。
     *
     * @param request 初始化请求
     * @return 下拉选项与租户定价策略
     */
    public InitPriceAdjustmentResponse init(InitPriceAdjustmentRequest request) {
        // Gate：只读页初始化，不写库、不依赖写侧操作人
        // Pre：加载枚举选项（操作科室由会话解析，不下发科室下拉）
        // Asm：映射页初始化响应
        return this.priceAdjustmentMapper.toInitPriceAdjustmentResponse(
            this.priceAdjustmentMapper.toAdjustmentReasonOptions(),
            this.priceAdjustmentMapper.toStatusFilterOptions(),
            this.priceAdjustmentMapper.toItemTableTabOptions()
        );
    }

    /**
     * 调价单列表分页（IF-PRC-02）。
     *
     * <p>会话须有操作科室（Gate）；列表 Query 不按科室收窄、不默认写 statusEnum，
     * 前端未传状态时全状态可见。</p>
     *
     * @param request 列表筛选与分页
     * @return 按 bus_no 聚合的分页结果
     * @throws BusinessException 操作科室或分页参数非法时
     */
    public PagePriceAdjustmentDocumentResponse pageDocuments(PagePriceAdjustmentDocumentRequest request) {
        // Gate：请求体与分页窗口
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "请求不能为空");
        }
        this.pageWindowGate.requirePositivePageWindow(
            request,
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "分页参数不能为空"
        );
        // Gate：须已登录且会话有操作科室（B.6.5）；列表本身不按科室收窄、不强制 statusEnum，便于查看各科室已通过单
        this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "操作科室不能为空"
        );
        // Pre：组装列表 Query（orgId=null → 全院；statusEnum 仅 Request 显式传入时才过滤）
        PriceAdjustmentDocumentListQuery listQuery = this.priceAdjustmentMapper.toDocumentListQuery(request, null);
        // Pre：未指定单状态时默认排除已废弃（撤销后不再占历史队列）
        if (StringUtils.isEmpty(listQuery.getStatusEnum())) {
            listQuery.setExcludeStatusEnums(List.of(PriceAdjustmentStatus.DEPRECATED.getCode()));
        }
        // Cmd：领域分页统计与拉取
        long mergedTotal = this.priceAdjustmentQueryService.countDistinctBusNo(listQuery);
        List<String> busNos = this.priceAdjustmentQueryService.listDistinctBusNoPage(listQuery);
        List<PriceAdjustment> lines = this.priceAdjustmentQueryService.listLinesByBusNosWithFilter(listQuery, busNos);
        List<PriceAdjustmentDocumentQueryModel> documents =
            this.priceAdjustmentQueryService.listDocumentsByBusNos(busNos, lines);
        Map<String, PriceAdjustmentImpactSummaryQueryModel> impactByBusNo = new HashMap<>();
        for (String busNo : busNos) {
            if (StringUtils.isEmpty(busNo)) {
                continue;
            }
            // Pre：当前页逐单汇总盈亏（列表展示列）
            PriceAdjustmentImpactSummaryQueryModel impact =
                this.priceAdjustmentQueryService.sumImpactByBusNo(busNo.trim());
            impactByBusNo.put(busNo.trim(), impact);
        }
        List<PriceAdjustmentDocumentListRowDto> records =
            this.priceAdjustmentMapper.toDocumentListRows(busNos, documents, impactByBusNo);
        this.enrichDocumentListPractitionerNames(records);
        int pageNo = request.getPageNo().intValue();
        int pageSize = listQuery.getBoundedPageSize();
        // Asm：映射分页响应
        return this.priceAdjustmentMapper.toPagePriceAdjustmentDocumentResponse(
            mergedTotal,
            pageNo,
            pageSize,
            records
        );
    }

    /**
     * 调价单详情（IF-PRC-03）。
     *
     * @param request 详情请求
     * @return 整单读模型 + enrich
     * @throws BusinessException 单号不存在时
     */
    public PriceAdjustmentDocumentResponse getDocument(GetPriceAdjustmentDocumentRequest request) {
        // Gate：单号非空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "调价单号不能为空");
        }
        String busNo = request.getBusNo().trim();
        // Pre：加载整单读模型与盈亏汇总
        PriceAdjustmentDocumentQueryModel document = this.priceAdjustmentQueryService.getDocumentByBusNo(busNo);
        PriceAdjustmentImpactSummaryQueryModel impact = this.priceAdjustmentQueryService.sumImpactByBusNo(busNo);
        Map<String, ProductDefinitionDisplayDto> productByKey = this.loadProductDisplayMap(document);
        PriceAdjustmentDocumentResponse response =
            this.priceAdjustmentMapper.toPriceAdjustmentDocumentResponse(document, impact, productByKey);
        // Asm：批量 enrich 人员展示名与库房名称（展开按药房分列）
        this.enrichDocumentDetailPractitionerNames(response);
        this.enrichDocumentDetailLocationNames(response);
        return response;
    }

    /**
     * 可选调价项目搜索（IF-PRC-04）。
     *
     * <p>诊疗 Tab 下推含套餐子项、仅叶子（禁调父项口径）；药/耗仍按启用目录检索。</p>
     *
     * @param request 项目表、关键字与分页
     * @return 选品分页结果
     * @throws BusinessException 非法项目表或会话操作科室缺失时
     */
    public SearchAdjustableItemsResponse searchAdjustableItems(SearchAdjustableItemRequest request) {
        // Gate：请求体、项目表与分页
        if (request == null || StringUtils.isEmpty(request.getItemTable())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "项目表不能为空");
        }
        this.pageWindowGate.requirePositivePageWindow(
            request,
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "分页参数不能为空"
        );
        String itemTable = request.getItemTable().trim();
        // Gate：医疗服务不在调价三档内
        if (TableNameConstants.ADM_HEALTHCARE_SERVICE.equals(itemTable)) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "不支持医疗服务调价");
        }
        if (!PriceAdjustmentItemTableSupport.isLogisticsItemTable(itemTable)
            && !PriceAdjustmentItemTableSupport.isClinicalItemTable(itemTable)) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "不支持的项目表选品");
        }
        // Pre：产品目录分页 Query
        ProductDefinitionPageQuery pageQuery = this.priceAdjustmentMapper.toProductDefinitionPageQuery(request);
        Page<ProductDefinitionDisplayDto> page =
            this.productDefinitionCatalogPageLoader.pageProductDefinition(pageQuery);
        // Asm：映射选品分页响应
        SearchAdjustableItemsResponse response = this.priceAdjustmentMapper.toSearchAdjustableItemsResponse(page);
        // Asm 续：目录当前价批量回填（新开单选品读路径，BR-PRICE-SRC-001）
        this.enrichAdjustableItemCatalogCurrentPrices(response.getContent(), itemTable);
        // Asm 续：物流 Tab 批量回填全院可用库存数量总和
        this.enrichAdjustableItemAvailableQuantities(response.getContent(), itemTable);
        return response;
    }

    /**
     * 物流批号快照加载（IF-PRC-05）。
     *
     * @param request 项目表与项目主键列表
     * @return 批号明细草稿结构
     * @throws BusinessException 非物流项目表时
     */
    public LoadLogisticsAdjustmentSnapshotResponse loadLogisticsSnapshot(
        LoadLogisticsAdjustmentSnapshotRequest request) {
        // Gate：物流表与项目列表
        if (request == null || StringUtils.isEmpty(request.getItemTable())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "项目表不能为空");
        }
        if (request.getItemIds() == null || request.getItemIds().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "项目列表不能为空");
        }
        String itemTable = request.getItemTable().trim();
        if (!PriceAdjustmentItemTableSupport.isLogisticsItemTable(itemTable)) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "仅物流项目支持批号快照");
        }
        // Cmd：support 组装全院库存批号 × 包装量 × 调前价
        List<LogisticsDetailSnapshotRowDto> rows =
            this.logisticsSnapshotAssembler.assemble(itemTable, request.getItemIds());
        // Asm：映射快照响应
        return this.priceAdjustmentMapper.toLoadLogisticsAdjustmentSnapshotResponse(rows);
    }

    /**
     * 诊疗调前售价加载（IF-PRC-06）。
     *
     * @param request 项目表与项目主键
     * @return 建议调前售价
     * @throws BusinessException 非诊疗项目表时
     */
    public LoadClinicalOldPriceResponse loadClinicalOldPrice(LoadClinicalOldPriceRequest request) {
        // Gate：诊疗表与项目主键
        if (request == null || StringUtils.isEmpty(request.getItemTable()) || request.getItemId() == null) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "项目参数不能为空");
        }
        String itemTable = request.getItemTable().trim();
        if (!PriceAdjustmentItemTableSupport.isClinicalItemTable(itemTable)) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "仅诊疗项目支持调前售价加载");
        }
        // Pre：读当前 ACTIVE SALE 定价
        BigDecimal oldSellingAmount =
            this.chargeItemDefinitionQueryService.resolveFirstSalePriceValue(itemTable, request.getItemId());
        // Asm：映射调前价响应（允许 null，前端可手填）
        return this.priceAdjustmentMapper.toLoadClinicalOldPriceResponse(oldSellingAmount);
    }

    /**
     * 提交锁预览（IF-PRC-07）。
     *
     * @param request 调价单号
     * @return 将锁库存行及冲突单号
     * @throws BusinessException 单号为空时
     */
    public PreviewSubmitLocksResponse previewSubmitLocks(PreviewSubmitLocksRequest request) {
        // Gate：单号非空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "调价单号不能为空");
        }
        // Pre：querysupport 加载锁预览行
        List<PriceAdjustmentLockPreviewRowDto> previewRows =
            this.lockPreviewLoader.loadByBusNo(request.getBusNo().trim());
        List<LockPreviewRowDto> rows = this.priceAdjustmentMapper.toLockPreviewRows(previewRows);
        // Asm：映射锁预览响应
        return this.priceAdjustmentMapper.toPreviewSubmitLocksResponse(rows);
    }

    /**
     * 提交前在途预检（IF-PRC-08）。
     *
     * @param request 调价单号
     * @return 在途阻断结果
     * @throws BusinessException 单号为空时
     */
    public CheckInTransitForSubmitResponse checkInTransitForSubmit(CheckInTransitForSubmitRequest request) {
        // Gate：单号非空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "调价单号不能为空");
        }
        String busNo = request.getBusNo().trim();
        // Pre：硬在途预检（物流已签发/发放）
        PriceAdjustmentInTransitCheckDto checkResult = this.inTransitChecker.checkByBusNo(busNo);
        InTransitCheckDto check = this.priceAdjustmentMapper.toInTransitCheckDto(checkResult);
        // 业务分支：硬在途已阻断则直接返回（不可确认绕过）
        if (checkResult.isBlocked()) {
            check.setConfirmAbandonAllowed(Boolean.FALSE);
            return this.priceAdjustmentMapper.toCheckInTransitForSubmitResponse(check);
        }
        // Pre：48h 内未签发药/耗草稿提示（须医生自删，不可确认绕过）
        List<FreshUnsignedDraftTipDto> freshTips = this.unsignedDraftPolicySupport.listFreshTipsByBusNo(busNo);
        if (!freshTips.isEmpty()) {
            check.setBlocked(Boolean.TRUE);
            check.setReasonCode(CustomConstants.PriceAdjustment.IN_TRANSIT_REASON_FRESH_UNSIGNED_DRAFT);
            check.setReasonMessage(this.unsignedDraftPolicySupport.buildFreshDraftBlockMessage(freshTips));
            check.setFreshUnsignedDraftTips(freshTips);
            check.setConfirmAbandonAllowed(Boolean.FALSE);
            return this.priceAdjustmentMapper.toCheckInTransitForSubmitResponse(check);
        }
        // Pre：诊疗待签发草稿 tip（可确认废弃后继续提交）
        List<FreshUnsignedDraftTipDto> clinicalTips = this.unsignedDraftPolicySupport.listClinicalTipsByBusNo(busNo);
        if (!clinicalTips.isEmpty()) {
            check.setBlocked(Boolean.TRUE);
            check.setReasonCode(CustomConstants.PriceAdjustment.IN_TRANSIT_REASON_ACTIVITY_DRAFT);
            check.setReasonMessage(this.unsignedDraftPolicySupport.buildClinicalDraftBlockMessage(clinicalTips));
            check.setFreshUnsignedDraftTips(clinicalTips);
            check.setConfirmAbandonAllowed(Boolean.TRUE);
            FreshUnsignedDraftTipDto firstTip = clinicalTips.get(0);
            if (firstTip != null) {
                check.setItemTable(firstTip.getItemTable());
                check.setItemId(firstTip.getItemId());
            }
        }
        // Asm：映射在途预检响应
        return this.priceAdjustmentMapper.toCheckInTransitForSubmitResponse(check);
    }

    /**
     * 确认废弃本单调价项目上的诊疗待签发草稿（IF-PRC-08 配套写口）。
     *
     * <p>仅软删本单 {@code wkf_activity_definition} 行对应的未软删 DRAFT；已签发跳过。</p>
     *
     * @param request 调价单号
     * @return 单号与废弃条数
     * @throws BusinessException 单号为空或操作人无法解析时
     */
    public AbandonClinicalUnsignedDraftsResponse abandonClinicalUnsignedDrafts(
        AbandonClinicalUnsignedDraftsRequest request
    ) {
        // Gate：单号非空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "调价单号不能为空");
        }
        String busNo = request.getBusNo().trim();
        // Pre：解析操作人（废弃写路径）
        Long operatorId = this.currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "操作人不能为空"
        );
        // Cmd：本单诊疗项目上待签发草稿作废费用并软删
        int abandoned = this.unsignedDraftPolicySupport.abandonClinicalDraftsByBusNo(busNo, operatorId);
        // Asm：返回废弃条数
        AbandonClinicalUnsignedDraftsResponse response = new AbandonClinicalUnsignedDraftsResponse();
        response.setBusNo(busNo);
        response.setAbandonedCount(abandoned);
        return response;
    }

    /**
     * 保存调价草稿（IF-PRC-09）。
     *
     * @param request 整单主从表
     * @return 调价单号与 draft 状态
     * @throws BusinessException 操作人无法解析、会话操作科室缺失、48h 内草稿或领域校验失败时
     */
    public SavePriceAdjustmentDraftResponse saveDraft(SavePriceAdjustmentDraftRequest request) {
        // Gate：请求体非空
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "请求不能为空");
        }
        // Pre：解析操作人与制单机构（均来自会话，不经 Request 代传）
        Long operatorId = this.currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "操作人不能为空"
        );
        Long orgId = this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "操作科室不能为空"
        );
        SavePriceAdjustmentDraftCommand command =
            this.priceAdjustmentMapper.toSavePriceAdjustmentDraftCommand(request, operatorId, orgId);
        // Gate：诊疗套餐父项禁止进调价单（只调子项，父 SALE 审批后级联重算）
        this.assertNoClinicalPackageParentLines(command);
        // Gate：物流单先按本单项目处理未签发草稿（>48h 静默废弃；≤48h 提示阻断）
        this.applyUnsignedDraftPolicyForSaveCommand(command, operatorId);
        // Pre：调前价由读侧定价回填，目标价仅刻度（禁止信任请求体 old*）
        this.draftPricingSupport.applyAuthoritativeDraftPricing(command);
        // Pre：物流批号按当前可用库存拆成库房+批号行（拆零→包装量；无库存则 loc 空）
        this.logisticsDetailLocationExpandSupport.expandLogisticsDetailsByLocation(command);
        // Cmd：领域保存草稿（整单覆盖主从表，不加锁）
        String busNo = this.priceAdjustmentDomainService.savePriceAdjustmentDraft(command);
        // Asm：返回单号与 draft 状态
        return this.priceAdjustmentMapper.toSavePriceAdjustmentDraftResponse(
            busNo,
            PriceAdjustmentStatus.DRAFT.getCode()
        );
    }

    /**
     * 提交调价审批（IF-PRC-10）。
     *
     * @param request 调价单号
     * @return 单号与 pending 状态
     * @throws BusinessException 状态/在途/锁冲突不允许提交时
     */
    public SubmitPriceAdjustmentResponse submitForApproval(SubmitPriceAdjustmentRequest request) {
        // Gate：单号非空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "调价单号不能为空");
        }
        String busNo = request.getBusNo().trim();
        Long submitterId = this.currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "提交人不能为空"
        );
        // Pre：加载整单读模型
        PriceAdjustmentDocumentQueryModel document = this.priceAdjustmentQueryService.getDocumentByBusNo(busNo);
        // Gate：仅 draft/rejected 可提交
        this.assertEditableForSubmit(document.getStatusEnum());
        boolean logistics = this.isLogisticsDocument(document);
        int lockedInventoryCount = 0;
        if (logistics) {
            // Gate：未签发草稿策略 + 硬在途预检（BR-PRC-SUB-003 / SUB-003a）
            this.assertLogisticsInTransitClearForSubmit(busNo, submitterId);
            // Cmd：逐库存行加锁（遇冲突整单失败回滚）
            lockedInventoryCount = this.lockInventoriesForSubmit(busNo, submitterId);
        } else {
            // Gate：诊疗单须无待签发草稿（已落账单不拦；草稿先确认废弃）
            this.assertClinicalInTransitClearForSubmit(busNo);
        }
        // Cmd：领域 submit 或 resubmit
        if (PriceAdjustmentStatus.REJECTED.getCode().equals(document.getStatusEnum())) {
            ResubmitPriceAdjustmentCommand resubmitCommand =
                this.priceAdjustmentMapper.toResubmitPriceAdjustmentCommand(busNo, submitterId, lockedInventoryCount);
            this.priceAdjustmentDomainService.resubmitPriceAdjustmentForApproval(resubmitCommand);
        } else {
            SubmitPriceAdjustmentCommand submitCommand =
                this.priceAdjustmentMapper.toSubmitPriceAdjustmentCommand(busNo, submitterId, lockedInventoryCount);
            this.priceAdjustmentDomainService.submitPriceAdjustmentForApproval(submitCommand);
        }
        // Asm：返回 pending 状态
        return this.priceAdjustmentMapper.toSubmitPriceAdjustmentResponse(
            busNo,
            PriceAdjustmentStatus.PENDING.getCode()
        );
    }

    /**
     * 撤销调价草稿（IF-PRC-11）。
     *
     * @param request 调价单号
     * @return 单号与 deprecated 状态
     * @throws BusinessException 非 draft 或操作人无法解析时
     */
    public WithdrawPriceAdjustmentDraftResponse withdrawDraft(WithdrawPriceAdjustmentDraftRequest request) {
        // Gate：单号非空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "调价单号不能为空");
        }
        String busNo = request.getBusNo().trim();
        Long operatorId = this.currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "操作人不能为空"
        );
        WithdrawPriceAdjustmentDraftCommand command =
            this.priceAdjustmentMapper.toWithdrawPriceAdjustmentDraftCommand(busNo, operatorId);
        // Cmd：领域撤销草稿 → deprecated
        this.priceAdjustmentDomainService.withdrawPriceAdjustmentDraft(command);
        // Asm：返回 deprecated 状态
        return this.priceAdjustmentMapper.toWithdrawPriceAdjustmentDraftResponse(
            busNo,
            PriceAdjustmentStatus.DEPRECATED.getCode()
        );
    }

    /**
     * 项目 pending 互斥查询（IF-PRC-12）。
     *
     * @param request 项目表与项目主键
     * @return 是否存在 pending 调价单
     */
    public ExistsPendingByItemResponse existsPendingByItem(ExistsPendingByItemRequest request) {
        // Gate：参数非法时按领域口径返回 false，供外部入口降级为不阻断
        if (request == null || StringUtils.isEmpty(request.getItemTable()) || request.getItemId() == null) {
            return this.priceAdjustmentMapper.toExistsPendingByItemResponse(Boolean.FALSE);
        }
        // Pre：调用调价读侧 pending 互斥查询
        Boolean pending = this.priceAdjustmentQueryService.existsPendingByItem(
            request.getItemTable().trim(),
            request.getItemId()
        );
        // Asm：映射阻断查询响应
        return this.priceAdjustmentMapper.toExistsPendingByItemResponse(pending);
    }

    /**
     * 审批同意（IF-PRC-13）。
     *
     * @param request 单号与可选审批意见
     * @return 单号与 approved 状态
     * @throws BusinessException 非 pending 时
     */
    public ApprovePriceAdjustmentResponse approve(ApprovePriceAdjustmentRequest request) {
        // Gate：调价审批须财务审批岗位
        this.financeApprovalRoleGate.assertFinanceApprovalRole();
        // Gate：单号非空
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "调价单号不能为空");
        }
        String busNo = request.getBusNo().trim();
        Long approverId = this.currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "审批人不能为空"
        );
        // Pre：加载整单并校验 pending
        PriceAdjustmentDocumentQueryModel document = this.priceAdjustmentQueryService.getDocumentByBusNo(busNo);
        this.assertPending(document.getStatusEnum());
        // Cmd：停用旧价并新增 ACTIVE 定价行
        this.approvePricingOrchestration.applyApprovedPricing(busNo, approverId);
        // Cmd：物流单解锁库存
        if (this.isLogisticsDocument(document)) {
            UnlockByBusNoCommand unlockCommand = this.priceAdjustmentMapper.toUnlockByBusNoCommand(busNo, approverId);
            this.inventoryItemDomainService.unlockByBusNo(unlockCommand);
        }
        ApprovePriceAdjustmentCommand approveCommand =
            this.priceAdjustmentMapper.toApprovePriceAdjustmentCommand(request, approverId, approverId);
        // Cmd：领域迁移 approved
        this.priceAdjustmentDomainService.approvePriceAdjustment(approveCommand);
        // Asm：返回 approved 状态
        return this.priceAdjustmentMapper.toApprovePriceAdjustmentResponse(
            busNo,
            PriceAdjustmentStatus.APPROVED.getCode()
        );
    }

    /**
     * 审批驳回（IF-PRC-14）。
     *
     * @param request 单号与驳回原因
     * @return 单号与 rejected 状态
     * @throws BusinessException 非 pending 或驳回原因为空时
     */
    public RejectPriceAdjustmentResponse reject(RejectPriceAdjustmentRequest request) {
        // Gate：调价驳回须财务审批岗位
        this.financeApprovalRoleGate.assertFinanceApprovalRole();
        // Gate：单号与驳回原因
        if (request == null || StringUtils.isEmpty(request.getBusNo())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "调价单号不能为空");
        }
        if (StringUtils.isEmpty(request.getApproveComment())) {
            throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT, "驳回须填写原因");
        }
        String busNo = request.getBusNo().trim();
        Long approverId = this.currentPractitionerResolver.requireOperatorId(
            ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
            "审批人不能为空"
        );
        // Pre：加载整单并校验 pending
        PriceAdjustmentDocumentQueryModel document = this.priceAdjustmentQueryService.getDocumentByBusNo(busNo);
        this.assertPending(document.getStatusEnum());
        // Cmd：物流单先解锁库存
        if (this.isLogisticsDocument(document)) {
            UnlockByBusNoCommand unlockCommand = this.priceAdjustmentMapper.toUnlockByBusNoCommand(busNo, approverId);
            this.inventoryItemDomainService.unlockByBusNo(unlockCommand);
        }
        RejectPriceAdjustmentCommand rejectCommand =
            this.priceAdjustmentMapper.toRejectPriceAdjustmentCommand(request, approverId, approverId);
        // Cmd：领域迁移 rejected
        this.priceAdjustmentDomainService.rejectPriceAdjustment(rejectCommand);
        // Asm：返回 rejected 状态
        return this.priceAdjustmentMapper.toRejectPriceAdjustmentResponse(
            busNo,
            PriceAdjustmentStatus.REJECTED.getCode()
        );
    }

    /**
     * Gate：物流提交前未签发草稿策略 + 硬在途互斥（BR-PRC-SUB-003 / SUB-003a）。
     *
     * <p>先静默废弃本单项目上超过 48h 的未签发草稿；若仍有 48h 内草稿则阻断并提示开立医生/患者/项目名；
     * 再查硬在途（已签发/发放）。</p>
     *
     * @param busNo      调价单号
     * @param operatorId 提交人
     */
    private void assertLogisticsInTransitClearForSubmit(String busNo, Long operatorId) {
        // Cmd：本单物流项目上超过 48h 的未签发草稿静默废弃
        this.unsignedDraftPolicySupport.abandonStaleByBusNo(busNo, operatorId);
        // Gate：48h 内草稿须医生自行删除，不可确认绕过
        List<FreshUnsignedDraftTipDto> freshTips = this.unsignedDraftPolicySupport.listFreshTipsByBusNo(busNo);
        if (!freshTips.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.PRICE_ADJUSTMENT_ITEM_IN_TRANSIT,
                this.unsignedDraftPolicySupport.buildFreshDraftBlockMessage(freshTips));
        }
        // Gate：硬在途不可绕过
        PriceAdjustmentInTransitCheckDto inTransit = this.inTransitChecker.checkHardByBusNo(busNo);
        if (!inTransit.isBlocked()) {
            return;
        }
        String message = inTransit.getReasonMessage();
        if (StringUtils.isEmpty(message)) {
            message = "存在在途医嘱/发药，无法提交调价";
        }
        throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_ITEM_IN_TRANSIT, message);
    }

    /**
     * Gate：诊疗提交前须无待签发草稿（已落账单不阻断；草稿须先确认废弃）。
     *
     * @param busNo 调价单号
     */
    private void assertClinicalInTransitClearForSubmit(String busNo) {
        // Gate：仍有本单诊疗待签发草稿则阻断（详细 tip；须先 abandonClinicalUnsignedDrafts）
        List<FreshUnsignedDraftTipDto> clinicalTips =
            this.unsignedDraftPolicySupport.listClinicalTipsByBusNo(busNo);
        if (clinicalTips.isEmpty()) {
            return;
        }
        throw new BusinessException(
            ErrorCodeConstants.PRICE_ADJUSTMENT_ITEM_IN_TRANSIT,
            this.unsignedDraftPolicySupport.buildClinicalDraftBlockMessage(clinicalTips));
    }

    /**
     * Gate：诊疗套餐父项（含子表）禁止进入调价单。
     *
     * @param command 保存草稿命令
     */
    private void assertNoClinicalPackageParentLines(SavePriceAdjustmentDraftCommand command) {
        if (command == null || command.getLines() == null) {
            return;
        }
        for (SavePriceAdjustmentDraftCommand.Line line : command.getLines()) {
            if (line == null || line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                continue;
            }
            if (!PriceAdjustmentItemTableSupport.isClinicalItemTable(line.getItemTable())) {
                continue;
            }
            // 业务：有套餐子表的是父项，父项价仅冗余，禁止直接调价
            if (!this.activityDefinitionQueryService.listChildrenByActivityId(line.getItemId()).isEmpty()) {
                throw new BusinessException(
                    ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_ARGUMENT,
                    "诊疗套餐父项不允许调价，请调整子项；父项售价将在子项调价审批后自动重算");
            }
        }
    }

    /**
     * Gate：保存草稿前对本单物流项目应用未签发草稿策略。
     *
     * @param command    保存命令
     * @param operatorId 操作人
     */
    private void applyUnsignedDraftPolicyForSaveCommand(
        SavePriceAdjustmentDraftCommand command,
        Long operatorId
    ) {
        if (command == null || command.getLines() == null || command.getLines().isEmpty()) {
            return;
        }
        List<PriceAdjustmentLineQueryModel> lines = new ArrayList<>();
        for (SavePriceAdjustmentDraftCommand.Line line : command.getLines()) {
            // 业务分支：空行跳过
            if (line == null || line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                continue;
            }
            // 业务分支：非物流表不参与未签发草稿策略
            if (!PriceAdjustmentItemTableSupport.isLogisticsItemTable(line.getItemTable())) {
                continue;
            }
            PriceAdjustmentLineQueryModel queryLine = new PriceAdjustmentLineQueryModel();
            queryLine.setItemTable(line.getItemTable().trim());
            queryLine.setItemId(line.getItemId());
            lines.add(queryLine);
        }
        // 业务分支：本单无物流行则跳过
        if (lines.isEmpty()) {
            return;
        }
        // Cmd：超过 48h 静默废弃
        this.unsignedDraftPolicySupport.abandonStaleForLines(lines, operatorId);
        // Gate：48h 内仍存在则阻断保存
        List<FreshUnsignedDraftTipDto> freshTips = this.unsignedDraftPolicySupport.listFreshTipsForLines(lines);
        if (freshTips.isEmpty()) {
            return;
        }
        throw new BusinessException(
            ErrorCodeConstants.PRICE_ADJUSTMENT_ITEM_IN_TRANSIT,
            this.unsignedDraftPolicySupport.buildFreshDraftBlockMessage(freshTips));
    }

    /**
     * 物流提交：按锁预览结果逐库存行加锁。
     *
     * @param busNo      调价单号
     * @param operatorId 操作人
     * @return 新加锁行数
     * @throws BusinessException 其它单已锁冲突时
     */
    private int lockInventoriesForSubmit(String busNo, Long operatorId) {
        List<PriceAdjustmentLockPreviewRowDto> previewRows = this.lockPreviewLoader.loadByBusNo(busNo);
        int lockedCount = 0;
        for (PriceAdjustmentLockPreviewRowDto previewRow : previewRows) {
            if (previewRow == null || previewRow.getInventoryId() == null) {
                continue;
            }
            if (previewRow.isLockedByOtherBusNo()) {
                throw new BusinessException(
                    ErrorCodeConstants.PRICE_ADJUSTMENT_LOCK_CONFLICT,
                    "库存已被其它单据锁定，整单提交失败"
                );
            }
            String lockedBusNo = previewRow.getLockedBusNo();
            if (StringUtils.isNotEmpty(lockedBusNo) && busNo.equals(lockedBusNo.trim())) {
                continue;
            }
            LockInventoryCommand lockCommand =
                this.priceAdjustmentMapper.toLockInventoryCommand(previewRow.getInventoryId(), busNo, operatorId);
            this.inventoryItemDomainService.lockInventory(lockCommand);
            lockedCount = lockedCount + 1;
        }
        return lockedCount;
    }

    /**
     * 判断整单是否为物流调价（取首行 item_table）。
     *
     * @param document 单据读模型
     * @return 物流调价时为 true
     */
    private boolean isLogisticsDocument(PriceAdjustmentDocumentQueryModel document) {
        if (document == null || document.getLines() == null || document.getLines().isEmpty()) {
            return false;
        }
        PriceAdjustmentLineQueryModel anchor = document.getLines().get(0);
        if (anchor == null || StringUtils.isEmpty(anchor.getItemTable())) {
            return false;
        }
        return PriceAdjustmentItemTableSupport.isLogisticsItemTable(anchor.getItemTable());
    }

    /**
     * Gate：提交前状态须为 draft 或 rejected。
     *
     * @param statusEnum 当前状态 code
     */
    private void assertEditableForSubmit(String statusEnum) {
        if (PriceAdjustmentStatus.DRAFT.getCode().equals(statusEnum)) {
            return;
        }
        if (PriceAdjustmentStatus.REJECTED.getCode().equals(statusEnum)) {
            return;
        }
        throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_STATUS, "当前状态不允许该操作");
    }

    /**
     * Gate：审批操作须为 pending。
     *
     * @param statusEnum 当前状态 code
     */
    private void assertPending(String statusEnum) {
        if (PriceAdjustmentStatus.PENDING.getCode().equals(statusEnum)) {
            return;
        }
        throw new BusinessException(ErrorCodeConstants.PRICE_ADJUSTMENT_INVALID_STATUS, "当前状态不允许该操作");
    }

    /**
     * 选品列表回填目录当前价（新开单读路径，BR-PRICE-SRC-001）。
     *
     * @param rows      当前页选品行
     * @param itemTable 项目物理表
     */
    private void enrichAdjustableItemCatalogCurrentPrices(List<AdjustableItemRowDto> rows, String itemTable) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        boolean logistics = PriceAdjustmentItemTableSupport.isLogisticsItemTable(itemTable);
        for (AdjustableItemRowDto row : rows) {
            if (row == null || row.getItemId() == null || StringUtils.isEmpty(row.getItemTable())) {
                continue;
            }
            String table = row.getItemTable().trim();
            Long itemId = row.getItemId();
            // 当前 ACTIVE SALE：物流/诊疗选品均展示，供制单对照目标价
            BigDecimal salePrice = this.chargeItemDefinitionQueryService.resolveFirstSalePriceValue(table, itemId);
            row.setCurrentSellingPrice(salePrice);
            BigDecimal purchasePrice = null;
            if (logistics) {
                // 物流口径额外读 PURCHASE 当前进价（每包装）
                purchasePrice = this.chargeItemDefinitionQueryService.resolveFirstPurchasePriceValue(table, itemId);
            }
            row.setCurrentPurchasePrice(purchasePrice);
        }
    }

    /**
     * 选品列表回填全院可用库存数量总和（仅物流 {@code itemTable}，与 IF-PRC-05 可用口径一致）。
     *
     * <p>库存汇总为拆零；回填前换算包装量，与选品行包装单位、每包装价同阶。</p>
     *
     * @param rows      当前页选品行
     * @param itemTable 请求 Tab 对应项目物理表
     */
    private void enrichAdjustableItemAvailableQuantities(List<AdjustableItemRowDto> rows, String itemTable) {
        // Pre：空页无需回填
        if (rows == null || rows.isEmpty()) {
            return;
        }
        // Gate：诊疗/服务选品不展示库存可用量
        if (!PriceAdjustmentItemTableSupport.isLogisticsItemTable(itemTable)) {
            return;
        }
        Set<Long> itemIds = new LinkedHashSet<>();
        // Pre：收集本页有效项目主键，供批量库存汇总
        for (AdjustableItemRowDto row : rows) {
            // 空行或缺主键：跳过
            if (row != null && row.getItemId() != null) {
                itemIds.add(row.getItemId());
            }
        }
        // 本页无有效项目：无需打库存读路径
        if (itemIds.isEmpty()) {
            return;
        }
        // Pre：批量汇总全院可用拆零量，并取包装→拆零倍数
        Map<Long, BigDecimal> splitQuantityByItemId =
            this.inventoryItemQueryService.sumTotalAvailableInventoryByItemIds(itemTable, itemIds);
        Map<Long, BigDecimal> packageRatioByItemId =
            this.packageQuantitySupport.loadPackageUnitRatioByItemId(itemTable, itemIds);
        // Asm：逐行写入包装量（与选品 unitName / 每包装价同阶）
        for (AdjustableItemRowDto row : rows) {
            // 空行或缺主键：跳过
            if (row == null || row.getItemId() == null) {
                continue;
            }
            BigDecimal splitQuantity = splitQuantityByItemId.get(row.getItemId());
            // 无库存命中：可用量按 0 包装展示
            if (splitQuantity == null) {
                splitQuantity = BigDecimal.ZERO;
            }
            row.setQuantity(
                PriceAdjustmentPackageQuantitySupport.toPackageQuantity(
                    splitQuantity,
                    packageRatioByItemId.get(row.getItemId())
                )
            );
        }
    }

    /**
     * 批量加载单据行产品展示映射。
     *
     * @param document 单据读模型
     * @return 复合键到展示 DTO 的映射
     */
    private Map<String, ProductDefinitionDisplayDto> loadProductDisplayMap(PriceAdjustmentDocumentQueryModel document) {
        Map<String, ProductDefinitionDisplayDto> empty = new HashMap<>();
        if (document == null || document.getLines() == null) {
            return empty;
        }
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        Set<String> dedupe = new HashSet<>();
        for (PriceAdjustmentLineQueryModel line : document.getLines()) {
            if (line == null || line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                continue;
            }
            String key = ProductDefinitionKeyUtil.buildCompositeKey(line.getItemTable(), line.getItemId());
            if (dedupe.contains(key)) {
                continue;
            }
            dedupe.add(key);
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(line.getItemTable());
            lookup.setProductDefinitionId(line.getItemId());
            lookups.add(lookup);
        }
        if (lookups.isEmpty()) {
            return empty;
        }
        try {
            return this.productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
        } catch (RuntimeException ex) {
            log.warn("loadProductDisplayMap degraded for price adjustment document", ex);
            return empty;
        }
    }

    /**
     * 列表行批量 enrich 制单/提交/审批人展示名。
     *
     * @param records 列表行
     */
    private void enrichDocumentListPractitionerNames(List<PriceAdjustmentDocumentListRowDto> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        for (PriceAdjustmentDocumentListRowDto record : records) {
            if (record == null) {
                continue;
            }
            record.setOperatorName(this.resolvePractitionerName(record.getOperatorId()));
            record.setSubmitterName(this.resolvePractitionerName(record.getSubmitterId()));
            record.setApproverName(this.resolvePractitionerName(record.getApproverId()));
        }
    }

    /**
     * 详情响应 enrich 提交/审批人展示名。
     *
     * @param response 详情响应
     */
    private void enrichDocumentDetailPractitionerNames(PriceAdjustmentDocumentResponse response) {
        if (response == null) {
            return;
        }
        response.setSubmitterName(this.resolvePractitionerName(response.getSubmitterId()));
        response.setApproverName(this.resolvePractitionerName(response.getApproverId()));
    }

    /**
     * 详情子表 enrich 库房/药房展示名（仅物流药/耗；诊疗无 {@code locationId}）。
     *
     * @param response 详情响应；可空
     */
    private void enrichDocumentDetailLocationNames(PriceAdjustmentDocumentResponse response) {
        // 空响应：无明细可 enrich
        if (response == null || response.getLines() == null || response.getLines().isEmpty()) {
            return;
        }
        Set<Long> locationIds = new LinkedHashSet<>();
        for (PriceAdjustmentLineDto line : response.getLines()) {
            // 空行、无子表、或非物流（诊疗）：不采集库位
            if (line == null || line.getDetails() == null) {
                continue;
            }
            if (!PriceAdjustmentItemTableSupport.isLogisticsItemTable(line.getItemTable())) {
                continue;
            }
            for (PriceAdjustmentDetailDto detail : line.getDetails()) {
                // 空明细或缺库位：跳过
                if (detail == null || detail.getLocationId() == null) {
                    continue;
                }
                locationIds.add(detail.getLocationId());
            }
        }
        // 全单无库位：纯诊疗单或物流未入库，无需查位置表
        if (locationIds.isEmpty()) {
            return;
        }
        Map<Long, String> nameById = this.locationQueryService.mapNamesByIds(locationIds);
        for (PriceAdjustmentLineDto line : response.getLines()) {
            // 空行、无子表、或非物流：跳过
            if (line == null || line.getDetails() == null) {
                continue;
            }
            if (!PriceAdjustmentItemTableSupport.isLogisticsItemTable(line.getItemTable())) {
                continue;
            }
            for (PriceAdjustmentDetailDto detail : line.getDetails()) {
                // 空明细或缺库位：跳过
                if (detail == null || detail.getLocationId() == null) {
                    continue;
                }
                detail.setLocationName(nameById.get(detail.getLocationId()));
            }
        }
    }

    /**
     * 按主键解析医务人员展示名。
     *
     * @param practitionerId 医务人员主键
     * @return 展示名；未命中时 null
     */
    private String resolvePractitionerName(Long practitionerId) {
        if (practitionerId == null) {
            return null;
        }
        Practitioner practitioner = this.practitionerQueryService.findById(practitionerId);
        if (practitioner == null) {
            return null;
        }
        return practitioner.getName();
    }
}
