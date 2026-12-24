/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.pharmacy.returntowarehouse.mapper;

import com.zxplat.application.inventory.shared.support.LinkableSupplyHeadLocationStoreSupport;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.dto.LinkablePharmacyStockInListRowDto;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.dto.ProductDefinitionItemDto;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.dto.ReturnablePharmacyStockInLineDto;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.dto.ReturnToWarehouseDetailLineDto;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.dto.ReturnToWarehouseLineDto;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.dto.ReturnToWarehouseListRowDto;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.dto.SupplierOptionDto;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.dto.WarehouseOptionDto;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.request.*;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.response.*;
import com.zxplat.application.inventory.pharmacy.returntowarehouse.support.ReturnToWarehouseStockInLineHelper;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.custom.supplier.queries.model.SupplierListItemQueryModel;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.enums.SupplierType;
import com.zxplat.domain.share.enums.SupplyCategory;
import com.zxplat.domain.share.enums.SupplyRequestType;
import com.zxplat.domain.share.enums.SupplyStatus;
import com.zxplat.domain.share.enums.SupplyType;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryItemModel;
import com.zxplat.domain.workflow.supplydelivery.command.CreateSupplyDeliveryCommand;
import com.zxplat.domain.workflow.supplyrequest.command.AgreeRequestCommand;
import com.zxplat.domain.workflow.supplyrequest.command.CreateReturnCommand;
import com.zxplat.domain.workflow.supplyrequest.command.RejectRequestCommand;
import com.zxplat.domain.workflow.supplyrequest.command.RemoveByBusNoCommand;
import com.zxplat.domain.workflow.supplyrequest.command.SubmitApprovalCommand;
import com.zxplat.domain.workflow.supplyrequest.command.WithdrawApprovalCommand;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestModel;
import com.zxplat.domain.workflow.supplyrequest.queries.model.WarehouseDocumentDetailQueryModel;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.shared.product.ProductDefinitionCatalogEditorHintsAssembler;
import com.zxplat.application.shared.product.ProductDefinitionCatalogUnitBandsAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.framework.core.application.util.StringUtils;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 药房退药库装配实现：{@link InventoryPharmacyReturnToWarehouseMapper}。仅做字段搬运与枚举 code 归一；业务流程判断在应用编排层。
 */
@Component
@RequiredArgsConstructor
public class InventoryPharmacyReturnToWarehouseMapperImpl implements InventoryPharmacyReturnToWarehouseMapper {

    private final LocationQueryService locationQueryService;

    /**
     * 将启用位置列表映射为下拉选项 DTO。
     *
     * @param locations 启用库位列表
     * @return 位置下拉选项
     */
    @Override
    public List<WarehouseOptionDto> toWarehouseOptionDtoList(List<Location> locations) {
        List<WarehouseOptionDto> list = new ArrayList<>();
        if (locations == null) {
            return list;
        }
        for (Location location : locations) {
            if (location == null) {
                continue;
            }
            WarehouseOptionDto dto = new WarehouseOptionDto();
            dto.setLocationId(location.getId());
            dto.setDisplayName(location.getName());
            dto.setActive(Boolean.TRUE);
            list.add(dto);
        }
        return list;
    }

    /**
     * 将启用供应商列表映射为下拉选项 DTO。
     *
     * @param suppliers 供应商列表项
     * @return 供应商下拉选项
     */
    @Override
    public List<SupplierOptionDto> toSupplierOptionDtoList(List<SupplierListItemQueryModel> suppliers) {
        List<SupplierOptionDto> list = new ArrayList<>();
        if (suppliers == null) {
            return list;
        }
        for (SupplierListItemQueryModel row : suppliers) {
            if (row == null) {
                continue;
            }
            SupplierOptionDto dto = new SupplierOptionDto();
            dto.setSupplierId(row.getId());
            dto.setSupplierName(row.getName());
            SupplierType st = EnumUtil.fromCode(SupplierType.class, row.getTypeEnum());
            if (st != null) {
                dto.setSupplierType(st.getDisplay());
            } else {
                dto.setSupplierType(row.getTypeEnum());
            }
            // 透出拼音/五笔，供药房退库单按拼音检索供应商
            dto.setPyStr(
                com.zxplat.application.shared.supplier.SupplierSearchOptionSupport.resolvePyStr(row));
            dto.setWbStr(
                com.zxplat.application.shared.supplier.SupplierSearchOptionSupport.resolveWbStr(row));
            list.add(dto);
        }
        return list;
    }

    /**
     * 装配药房退药库页初始化响应。
     *
     * @param pharmacyLocationOptions  源药房位置选项
     * @param warehouseLocationOptions 目的药库选项
     * @param supplierOptions          供应商选项
     * @return 页初始化响应
     */
    @Override
    public LoadReturnToWarehouseFormInitResponse toLoadReturnToWarehouseFormInitResponse(
        List<WarehouseOptionDto> pharmacyLocationOptions,
        List<WarehouseOptionDto> warehouseLocationOptions,
        List<SupplierOptionDto> supplierOptions) {
        LoadReturnToWarehouseFormInitResponse res = new LoadReturnToWarehouseFormInitResponse();
        res.setPharmacyLocationOptions(pharmacyLocationOptions);
        res.setWarehouseLocationOptions(warehouseLocationOptions);
        res.setSupplierOptions(supplierOptions);
        return res;
    }

    /**
     * 将库房单据读模型分页装配为退药库列表响应。
     *
     * @param page 库房单据读模型分页
     * @return 列表分页响应
     */
    @Override
    public PageReturnToWarehousesResponse toPageReturnToWarehousesResponse(Page<WarehouseDocumentDetailQueryModel> page) {
        List<ReturnToWarehouseListRowDto> content = new ArrayList<>();
        for (WarehouseDocumentDetailQueryModel row : page.getContent()) {
            if (row == null) {
                continue;
            }
            content.add(this.toReturnToWarehouseListRowDto(row));
        }
        return PagedResultBuilder.build(new PageReturnToWarehousesResponse(), content, page);
    }

    /**
     * 按 busNo 顺序聚合药房退库供应请求明细为列表行 DTO。
     *
     * @param busNoPageOrder 分页单号顺序
     * @param detailRows     同页全部明细
     * @return 聚合列表行
     */
    @Override
    public List<ReturnToWarehouseListRowDto> toReturnToWarehouseListAggregated(
        List<String> busNoPageOrder,
        List<SupplyRequestModel> detailRows) {
        List<ReturnToWarehouseListRowDto> out = new ArrayList<>();
        if (busNoPageOrder == null || busNoPageOrder.isEmpty()) {
            return out;
        }
        if (detailRows == null || detailRows.isEmpty()) {
            return out;
        }
        LinkedHashMap<String, List<SupplyRequestModel>> byBusNo = new LinkedHashMap<>();
        for (SupplyRequestModel row : detailRows) {
            if (row == null || StringUtils.isEmpty(row.getBusNo())) {
                continue;
            }
            String bn = row.getBusNo().trim();
            byBusNo.computeIfAbsent(bn, k -> new ArrayList<>()).add(row);
        }
        for (String busNoRaw : busNoPageOrder) {
            if (StringUtils.isEmpty(busNoRaw)) {
                continue;
            }
            String busNo = busNoRaw.trim();
            List<SupplyRequestModel> lines = byBusNo.get(busNo);
            if (lines == null || lines.isEmpty()) {
                continue;
            }
            SupplyRequestModel head = lines.get(0);
            for (SupplyRequestModel line : lines) {
                if (line == null) {
                    continue;
                }
                if (!Objects.equals(head.getStatusEnum(), line.getStatusEnum())) {
                    throw new BusinessException(
                        ErrorCodeConstants.PHA_RTW_102, "同号药房退库单状态头字段不一致: " + busNo);
                }
                if (!Objects.equals(head.getOriginalBusNo(), line.getOriginalBusNo())) {
                    throw new BusinessException(
                        ErrorCodeConstants.PHA_RTW_102, "同号药房退库单来源入库单不一致: " + busNo);
                }
                if (!Objects.equals(head.getSourceLocationId(), line.getSourceLocationId())) {
                    throw new BusinessException(
                        ErrorCodeConstants.PHA_RTW_102, "同号药房退库单源药房头字段不一致: " + busNo);
                }
                if (!Objects.equals(head.getPurposeLocationId(), line.getPurposeLocationId())) {
                    throw new BusinessException(
                        ErrorCodeConstants.PHA_RTW_102, "同号药房退库单目的药库头字段不一致: " + busNo);
                }
            }
            BigDecimal totalAmount = BigDecimal.ZERO;
            LocalDateTime maxApply = null;
            LocalDateTime maxOccurrence = null;
            for (SupplyRequestModel line : lines) {
                if (line == null) {
                    continue;
                }
                if (line.getTotalPrice() != null) {
                    totalAmount = totalAmount.add(line.getTotalPrice());
                }
                if (line.getApplyTime() != null) {
                    if (maxApply == null || line.getApplyTime().isAfter(maxApply)) {
                        maxApply = line.getApplyTime();
                    }
                }
                if (line.getOccurrenceTime() != null) {
                    if (maxOccurrence == null || line.getOccurrenceTime().isAfter(maxOccurrence)) {
                        maxOccurrence = line.getOccurrenceTime();
                    }
                }
            }
            LocalDateTime approvalTime = null;
            for (SupplyRequestModel line : lines) {
                if (line != null && line.getApprovalTime() != null) {
                    approvalTime = line.getApprovalTime();
                    break;
                }
            }
            ReturnToWarehouseListRowDto dto = new ReturnToWarehouseListRowDto();
            dto.setBusNo(busNo);
            dto.setOriginalBusNo(head.getOriginalBusNo());
            dto.setTypeEnum(this.toApiSortSupplyType(head.getTypeEnum()));
            dto.setStatusEnum(this.toApiSortSupplyStatus(head.getStatusEnum()));
            dto.setCategoryEnum(this.toApiSortSupplyCategory(head.getCategoryEnum()));
            dto.setSourceLocationId(head.getSourceLocationId());
            dto.setPurposeLocationId(head.getPurposeLocationId());
            dto.setSupplierId(head.getSupplierId());
            dto.setApplicantId(head.getApplicantId());
            dto.setApproverId(head.getApproverId());
            dto.setTotalAmount(totalAmount);
            if (maxApply != null) {
                dto.setApplyTime(maxApply);
            } else {
                dto.setApplyTime(maxOccurrence);
            }
            dto.setApprovalTime(approvalTime);
            out.add(dto);
        }
        return out;
    }

    /**
     * 用聚合列表行构建药房退库单分页响应。
     *
     * @param mergedTotal 去重后总单数
     * @param pageNo      页码
     * @param pageSize    页大小
     * @param records     列表行
     * @return 分页响应
     */
    @Override
    public PageReturnToWarehousesResponse toPageReturnToWarehousesAggregatedResponse(
        long mergedTotal,
        int pageNo,
        int pageSize,
        List<ReturnToWarehouseListRowDto> records) {
        List<ReturnToWarehouseListRowDto> content;
        if (records == null) {
            content = new ArrayList<>();
        } else {
            content = records;
        }
        return PagedResultBuilder.build(new PageReturnToWarehousesResponse(), content, mergedTotal, pageNo, pageSize);
    }

    /**
     * 库房单据读模型 → 药房退药库列表行 DTO（枚举转 API sortOrder）。
     *
     * @param row 库房单据读模型
     * @return 列表行 DTO
     */
    private ReturnToWarehouseListRowDto toReturnToWarehouseListRowDto(WarehouseDocumentDetailQueryModel row) {
        ReturnToWarehouseListRowDto dto = new ReturnToWarehouseListRowDto();
        dto.setId(row.getId());
        dto.setBusNo(row.getBusNo());
        dto.setOriginalBusNo(row.getOriginalBusNo());
        dto.setTypeEnum(this.toApiSortSupplyType(row.getTypeEnum()));
        dto.setStatusEnum(this.toApiSortSupplyStatus(row.getStatusEnum()));
        dto.setCategoryEnum(this.toApiSortSupplyCategory(row.getCategoryEnum()));
        dto.setSourceLocationId(row.getSourceLocationId());
        dto.setPurposeLocationId(row.getPurposeLocationId());
        dto.setSupplierId(row.getSupplierId());
        dto.setItemId(row.getItemId());
        dto.setItemTable(row.getItemTable());
        dto.setItemQuantity(row.getItemQuantity());
        dto.setUnitCode(row.getUnitCode());
        dto.setLotNumber(row.getLotNumber());
        dto.setTraceNo(row.getTraceNo());
        dto.setPrice(row.getPrice());
        dto.setApplyTime(row.getApplyTime());
        dto.setApprovalTime(row.getApprovalTime());
        return dto;
    }

    /**
     * 将同号供应请求明细与产品读模型装配为退药库详情响应。
     *
     * @param lines        供应请求明细行
     * @param productByKey 产品定义读模型映射
     * @return 详情响应
     */
    @Override
    public GetReturnToWarehouseDetailResponse toGetReturnToWarehouseDetailResponse(
        List<SupplyRequestModel> lines,
        Map<String, ProductDefinitionDisplayDto> productByKey) {
        GetReturnToWarehouseDetailResponse res = new GetReturnToWarehouseDetailResponse();
        if (lines == null || lines.isEmpty()) {
            res.setLines(new ArrayList<>());
            return res;
        }
        SupplyRequestModel head = lines.get(0);
        res.setBusNo(head.getBusNo());
        res.setOriginalBusNo(head.getOriginalBusNo());
        res.setTypeEnum(this.toApiSortSupplyType(head.getTypeEnum()));
        res.setStatusEnum(this.toApiSortSupplyStatus(head.getStatusEnum()));
        res.setSupplierId(head.getSupplierId());
        res.setSourceLocationId(head.getSourceLocationId());
        res.setPurposeLocationId(head.getPurposeLocationId());
        res.setSourceLocationStoreId(head.getSourceLocationStoreId());
        res.setPurposeLocationStoreId(head.getPurposeLocationStoreId());
        res.setSourceTypeEnum(this.toApiSortSupplyRequestType(head.getSourceTypeEnum()));
        res.setPurposeTypeEnum(this.toApiSortSupplyRequestType(head.getPurposeTypeEnum()));
        res.setCategoryEnum(this.toApiSortSupplyCategory(head.getCategoryEnum()));
        List<ReturnToWarehouseDetailLineDto> detailLines = new ArrayList<>();
        for (SupplyRequestModel line : lines) {
            detailLines.add(this.toDetailLine(line, productByKey));
        }
        res.setLines(detailLines);
        return res;
    }

    /**
     * 供应请求明细 → 退药库详情行 DTO（品名 + 单位展示名 + 计量带目录）。
     *
     * <p>对齐药库退供应商详情富化口径：前端数量列须展示字典文案（如「支」），禁止裸 unitCode（如「9」）。</p>
     *
     * @param line         供应请求明细
     * @param productByKey 产品复合键 → 展示 DTO
     * @return 详情行 DTO
     */
    private ReturnToWarehouseDetailLineDto toDetailLine(
        SupplyRequestModel line,
        Map<String, ProductDefinitionDisplayDto> productByKey) {
        ReturnToWarehouseDetailLineDto dto = new ReturnToWarehouseDetailLineDto();
        dto.setId(line.getId());
        dto.setItemTable(line.getItemTable());
        dto.setItemId(line.getItemId());
        dto.setItemQuantity(line.getItemQuantity());
        dto.setUnitCode(line.getUnitCode());
        dto.setLotNumber(line.getLotNumber());
        dto.setStartTime(line.getStartTime());
        dto.setEndTime(line.getEndTime());
        dto.setTraceNo(line.getTraceNo());
        dto.setOccurrenceTime(line.getOccurrenceTime());
        dto.setReason(line.getReason());
        dto.setRemake(line.getRemake());
        dto.setPrice(line.getPrice());
        dto.setTotalPrice(line.getTotalPrice());
        dto.setSourceLocationStoreId(line.getSourceLocationStoreId());
        dto.setPurposeLocationStoreId(line.getPurposeLocationStoreId());
        // 按产品复合键回填品名/规格/厂家、单位展示名与计量带，供详情列回显
        if (productByKey != null && line.getItemTable() != null && line.getItemId() != null) {
            String key = ProductDefinitionKeyUtil.buildCompositeKey(line.getItemTable(), line.getItemId());
            ProductDefinitionDisplayDto pr = productByKey.get(key);
            if (pr != null) {
                dto.setProductName(pr.getProductName());
                dto.setSpecification(pr.getTotalVolume());
                dto.setManufacturer(pr.getManufacturer());
                dto.setUnitCodeDictText(
                    ProductDefinitionCatalogUnitBandsAssembler.resolveUnitDisplayName(
                        null, line.getUnitCode(), pr));
                dto.setProductCatalog(ProductDefinitionCatalogEditorHintsAssembler.fromDisplayDto(pr));
            }
        }
        return dto;
    }

    /**
     * 将新建退药库请求装配为领域 CreateReturnCommand。
     *
     * @param request               新建请求
     * @param operatorId            操作人
     * @param applicantId           制单人员
     * @param originalBusNoSnapshot 关联药房入库单号快照
     * @return 领域写命令
     */
    @Override
    public CreateReturnCommand toCreateReturnToWarehouseCommand(
        CreateReturnToWarehouseRequest request,
        Long operatorId,
        Long applicantId,
        String originalBusNoSnapshot) {
        return this.buildCreateReturnCommand(
            request.getOriginalBusNo(),
            request.getSourceLocationId(),
            request.getSourceLocationStoreId(),
            request.getPurposeLocationId(),
            request.getPurposeLocationStoreId(),
            request.getCategoryEnum(),
            request.getSupplierId(),
            request.getLines(),
            null,
            operatorId,
            applicantId,
            originalBusNoSnapshot);
    }

    /**
     * 将修订退药库请求装配为领域 CreateReturnCommand（同号全量对齐）。
     *
     * @param request               修订请求
     * @param operatorId            操作人
     * @param applicantId           制单人员
     * @param originalBusNoSnapshot 关联药房入库单号快照
     * @return 领域写命令
     */
    @Override
    public CreateReturnCommand toCreateReturnToWarehouseCommandForUpdate(
        UpdateReturnToWarehouseRequest request,
        Long operatorId,
        Long applicantId,
        String originalBusNoSnapshot) {
        return this.buildCreateReturnCommand(
            originalBusNoSnapshot,
            request.getSourceLocationId(),
            request.getSourceLocationStoreId(),
            request.getPurposeLocationId(),
            request.getPurposeLocationStoreId(),
            request.getCategoryEnum(),
            request.getSupplierId(),
            request.getLines(),
            request.getBusNo(),
            operatorId,
            applicantId,
            originalBusNoSnapshot);
    }

    /**
     * 新建/修订退药库请求公共写命令装配（解析库位类型与供应类别）。
     *
     * @param originalBusNo           请求体关联入库单号
     * @param sourceLocationId        源药房库位
     * @param sourceLocationStoreId   源货位；可空
     * @param purposeLocationId       目的药库库位
     * @param purposeLocationStoreId  目的货位；可空
     * @param categoryEnumSort        前端供应类别 sort
     * @param supplierId              供应商
     * @param lines                   明细行
     * @param busNo                   修订时业务单号；新建为 null
     * @param operatorId              操作人
     * @param applicantId             制单人
     * @param originalBusNoSnapshot   关联单号快照（优先于 originalBusNo）
     * @return 领域 CreateReturnCommand
     */
    private CreateReturnCommand buildCreateReturnCommand(
        String originalBusNo,
        Long sourceLocationId,
        Long sourceLocationStoreId,
        Long purposeLocationId,
        Long purposeLocationStoreId,
        Integer categoryEnumSort,
        Long supplierId,
        List<ReturnToWarehouseLineDto> lines,
        String busNo,
        Long operatorId,
        Long applicantId,
        String originalBusNoSnapshot) {
        CreateReturnCommand command = new CreateReturnCommand();
        command.setOperatorId(operatorId);
        List<CreateReturnCommand.CreateReturnItemCommand> items = new ArrayList<>();
        if (lines == null) {
            command.setItems(items);
            return command;
        }
        String sourceTypeCode = this.locationQueryService.requireSupplyRequestTypeForLocationId(sourceLocationId).getCode();
        String purposeTypeCode = this.locationQueryService.requireSupplyRequestTypeForLocationId(purposeLocationId).getCode();
        String categoryCode = this.resolveSupplyCategoryCode(categoryEnumSort);
        String typeCode = SupplyType.PHARMACY_RETURN_TO_WAREHOUSE.getCode();
        String resolvedOriginal = originalBusNoSnapshot;
        if (StringUtils.isEmpty(resolvedOriginal)) {
            resolvedOriginal = originalBusNo;
        }
        for (ReturnToWarehouseLineDto line : lines) {
            if (line == null) {
                continue;
            }
            CreateReturnCommand.CreateReturnItemCommand item =
                new CreateReturnCommand.CreateReturnItemCommand();
            item.setBusNo(busNo);
            // —— 空串与 null 一律落 null，表示自由选品退库（未关联入库单）。——
            if (!StringUtils.isEmpty(resolvedOriginal)) {
                item.setOriginalBusNo(resolvedOriginal.trim());
            } else {
                item.setOriginalBusNo(null);
            }
            item.setTypeEnum(typeCode);
            item.setItemTable(line.getItemTable());
            item.setItemId(line.getItemId());
            item.setItemQuantity(line.getItemQuantity());
            item.setUnitCode(line.getUnitCode());
            item.setCategoryEnum(categoryCode);
            item.setSourceTypeEnum(sourceTypeCode);
            item.setSourceLocationId(sourceLocationId);
            // 行级货位优先：FE pack 打在行上；单头字段仅兼容旧客户端
            Long resolvedSourceStoreId = line.getSourceLocationStoreId();
            if (resolvedSourceStoreId == null) {
                resolvedSourceStoreId = sourceLocationStoreId;
            }
            item.setSourceLocationStoreId(resolvedSourceStoreId);
            item.setPurposeTypeEnum(purposeTypeCode);
            item.setPurposeLocationId(purposeLocationId);
            Long resolvedPurposeStoreId = line.getPurposeLocationStoreId();
            if (resolvedPurposeStoreId == null) {
                resolvedPurposeStoreId = purposeLocationStoreId;
            }
            item.setPurposeLocationStoreId(resolvedPurposeStoreId);
            item.setSupplierId(supplierId);
            item.setOccurrenceTime(line.getOccurrenceTime());
            item.setApplicantId(applicantId);
            item.setApplyTime(null);
            item.setReason(line.getReason());
            item.setLotNumber(line.getLotNumber());
            item.setTraceNo(line.getTraceNo());
            items.add(item);
        }
        command.setItems(items);
        return command;
    }

    /**
     * 装配新建退药库成功响应。
     *
     * @param busNo 新建业务单号
     * @return 新建响应
     */
    @Override
    public CreateReturnToWarehouseResponse toCreateReturnToWarehouseResponse(String busNo) {
        CreateReturnToWarehouseResponse res = new CreateReturnToWarehouseResponse();
        res.setBusNo(busNo);
        res.setStatusEnum(SupplyStatus.PENDING_APPROVAL.getSortOrder().intValue());
        return res;
    }

    /**
     * 装配修订退药库成功响应。
     *
     * @param busNo 业务单号
     * @return 修订响应
     */
    @Override
    public UpdateReturnToWarehouseResponse toUpdateReturnToWarehouseResponse(String busNo) {
        UpdateReturnToWarehouseResponse res = new UpdateReturnToWarehouseResponse();
        res.setBusNo(busNo);
        res.setStatusEnum(SupplyStatus.PENDING_APPROVAL.getSortOrder().intValue());
        return res;
    }

    /**
     * 将提交审批请求装配为领域 SubmitApprovalCommand。
     *
     * @param request     提交请求
     * @param operatorId  操作人
     * @param applicantId 制单人员
     * @return 领域写命令
     */
    @Override
    public SubmitApprovalCommand toSubmitApprovalCommand(
        SubmitReturnToWarehouseApprovalRequest request,
        Long operatorId,
        Long applicantId) {
        SubmitApprovalCommand command = new SubmitApprovalCommand();
        command.setOperatorId(operatorId);
        SubmitApprovalCommand.SubmitApprovalItemCommand item = new SubmitApprovalCommand.SubmitApprovalItemCommand();
        item.setBusNo(request.getBusNo());
        item.setApplicantId(applicantId);
        command.setItem(item);
        return command;
    }

    /**
     * 装配提交审批成功响应。
     *
     * @return 提交响应
     */
    @Override
    public SubmitReturnToWarehouseApprovalResponse toSubmitReturnToWarehouseApprovalResponse() {
        SubmitReturnToWarehouseApprovalResponse res = new SubmitReturnToWarehouseApprovalResponse();
        res.setSuccess(Boolean.TRUE);
        res.setStatusEnum(SupplyStatus.APPROVAL.getSortOrder().intValue());
        return res;
    }

    /**
     * 将撤回审批请求装配为领域 WithdrawApprovalCommand。
     *
     * @param request    撤回请求
     * @param operatorId 操作人
     * @return 领域写命令
     */
    @Override
    public WithdrawApprovalCommand toWithdrawApprovalCommand(
        WithdrawReturnToWarehouseApprovalRequest request,
        Long operatorId) {
        WithdrawApprovalCommand command = new WithdrawApprovalCommand();
        command.setOperatorId(operatorId);
        WithdrawApprovalCommand.WithdrawApprovalItemCommand item = new WithdrawApprovalCommand.WithdrawApprovalItemCommand();
        item.setBusNo(request.getBusNo());
        command.setItem(item);
        return command;
    }

    /**
     * 装配撤回审批成功响应。
     *
     * @return 撤回响应
     */
    @Override
    public WithdrawReturnToWarehouseApprovalResponse toWithdrawReturnToWarehouseApprovalResponse() {
        WithdrawReturnToWarehouseApprovalResponse res = new WithdrawReturnToWarehouseApprovalResponse();
        res.setSuccess(Boolean.TRUE);
        res.setStatusEnum(SupplyStatus.WITHDRAW.getSortOrder().intValue());
        return res;
    }

    /**
     * 将同意请求装配为领域 AgreeRequestCommand。
     *
     * @param request    同意请求
     * @param operatorId 操作人
     * @return 领域写命令
     */
    @Override
    public AgreeRequestCommand toAgreeRequestCommand(AgreeReturnToWarehouseRequest request, Long operatorId) {
        AgreeRequestCommand command = new AgreeRequestCommand();
        command.setOperatorId(operatorId);
        AgreeRequestCommand.AgreeRequestItemCommand item = new AgreeRequestCommand.AgreeRequestItemCommand();
        item.setBusNo(request.getBusNo());
        // 审批人取当前操作人；审批时刻由领域 agree/reject 写 approval_time
        item.setApproverId(operatorId);
        command.setItem(item);
        return command;
    }

    /**
     * 将已同意明细行装配为退药库发放命令。
     *
     * @param lines      已同意的供应请求明细行
     * @param operatorId 操作人
     * @return 发放命令
     */
    @Override
    public CreateSupplyDeliveryCommand toCreateSupplyDeliveryCommandForReturnToWarehouse(
        List<SupplyRequestModel> lines,
        Long operatorId) {
        CreateSupplyDeliveryCommand cmd = new CreateSupplyDeliveryCommand();
        cmd.setOperatorId(operatorId);
        List<CreateSupplyDeliveryCommand.CreateSupplyDeliveryItemCommand> items = new ArrayList<>();
        if (lines != null) {
            for (SupplyRequestModel line : lines) {
                if (line == null || line.getId() == null) {
                    continue;
                }
                CreateSupplyDeliveryCommand.CreateSupplyDeliveryItemCommand item =
                    new CreateSupplyDeliveryCommand.CreateSupplyDeliveryItemCommand();
                item.setRequestId(line.getId());
                item.setTypeEnum(SupplyType.PHARMACY_RETURN_TO_WAREHOUSE.getCode());
                item.setItemTable(line.getItemTable());
                item.setItemId(line.getItemId());
                item.setQuantity(line.getItemQuantity());
                item.setUnitCode(line.getUnitCode());
                item.setLotNumber(line.getLotNumber());
                item.setOccurrenceTime(line.getOccurrenceTime());
                items.add(item);
            }
        }
        cmd.setItems(items);
        return cmd;
    }

    /**
     * 装配同意药房退库成功响应（含系统生成的退库入库壳单号）。
     *
     * @param pharmacyReturnBusNo         药房退库单号
     * @param statusEnum                  同意后的状态码
     * @param generatedReturnInboundBusNo 退库入库壳单号
     * @return 同意响应
     */
    @Override
    public AgreeReturnToWarehouseResponse toAgreeReturnToWarehouseResponse(
        String pharmacyReturnBusNo,
        String statusEnum,
        String generatedReturnInboundBusNo) {
        AgreeReturnToWarehouseResponse res = new AgreeReturnToWarehouseResponse();
        res.setBusNo(pharmacyReturnBusNo);
        res.setStatusEnum(statusEnum);
        res.setGeneratedReturnInboundBusNo(generatedReturnInboundBusNo);
        res.setSuccess(Boolean.TRUE);
        return res;
    }

    /**
     * 将已同意药房退库明细装配为退库入库壳单写命令。
     *
     * @param agreedReturnLines   已同意药房退库明细
     * @param pharmacyReturnBusNo 药房退库单号
     * @param operatorId          操作人
     * @param applicantId         制单人
     * @return 领域写命令
     */
    @Override
    public CreateReturnCommand toCreateReturnCommandForShellCounterpartyReturnInbound(
        List<SupplyRequestModel> agreedReturnLines,
        String pharmacyReturnBusNo,
        Long operatorId,
        Long applicantId) {
        CreateReturnCommand command = new CreateReturnCommand();
        command.setOperatorId(operatorId);
        command.setBootstrapFinalStatusCode(SupplyStatus.AGREE.getCode());
        List<CreateReturnCommand.CreateReturnItemCommand> items = new ArrayList<>();
        String prBusNo = "";
        if (pharmacyReturnBusNo != null) {
            prBusNo = pharmacyReturnBusNo.trim();
        }
        LocalDateTime shellApplyTime = LocalDateTime.now();
        if (agreedReturnLines != null) {
            for (SupplyRequestModel line : agreedReturnLines) {
                if (line == null) {
                    continue;
                }
                CreateReturnCommand.CreateReturnItemCommand item = new CreateReturnCommand.CreateReturnItemCommand();
                item.setBusNo(null);
                item.setOriginalBusNo(prBusNo);
                item.setTypeEnum(SupplyType.CABINET_RETURN_STOCK_IN.getCode());
                item.setItemTable(line.getItemTable());
                item.setItemId(line.getItemId());
                item.setItemQuantity(line.getItemQuantity());
                item.setUnitCode(line.getUnitCode());
                item.setCategoryEnum(line.getCategoryEnum());
                item.setSourceTypeEnum(line.getSourceTypeEnum());
                item.setSourceLocationId(line.getSourceLocationId());
                item.setSourceLocationStoreId(line.getSourceLocationStoreId());
                item.setPurposeTypeEnum(line.getPurposeTypeEnum());
                item.setPurposeLocationId(line.getPurposeLocationId());
                item.setPurposeLocationStoreId(line.getPurposeLocationStoreId());
                item.setSupplierId(line.getSupplierId());
                item.setLotNumber(line.getLotNumber());
                item.setTraceNo(line.getTraceNo());
                item.setPrice(line.getPrice());
                item.setTotalPrice(line.getTotalPrice());
                item.setOccurrenceTime(line.getOccurrenceTime());
                item.setApplicantId(applicantId);
                item.setApplyTime(shellApplyTime);
                // 壳单回显：退货原因/审批人与下游退库同意人对齐（禁止再置空 reason）
                item.setReason(line.getReason());
                item.setApproverId(operatorId);
                LocalDateTime shellApprovalTime = line.getApprovalTime();
                if (shellApprovalTime == null) {
                    // 退库行尚未落审批时刻时，回落壳单制单时刻，避免 AGREE 行审批时间为空
                    shellApprovalTime = shellApplyTime;
                }
                item.setApprovalTime(shellApprovalTime);
                items.add(item);
            }
        }
        command.setItems(items);
        return command;
    }

    /**
     * 用可关联入库单聚合行构建分页响应。
     *
     * @param mergedTotal 去重后总单数
     * @param pageNo      页码
     * @param pageSize    页大小
     * @param records     列表行
     * @return 分页响应
     */
    @Override
    public PageLinkableReturnSourceDocumentsResponse toPageLinkablePharmacyStockInsAggregatedResponse(
        long mergedTotal,
        int pageNo,
        int pageSize,
        List<LinkablePharmacyStockInListRowDto> records) {
        List<LinkablePharmacyStockInListRowDto> content;
        if (records == null) {
            content = new ArrayList<>();
        } else {
            content = records;
        }
        return PagedResultBuilder.build(new PageLinkableReturnSourceDocumentsResponse(), content, mergedTotal, pageNo, pageSize);
    }

    /**
     * 将已同意入库单与可退余量映射为退库预填响应。
     *
     * @param stockInLines    入库明细
     * @param returnableByKey 行键 → 可退余量
     * @param returnedByKey   行键 → 已退占用量
     * @param availableByKey  行键 → 源药房可用量
     * @param productByKey    产品读模型
     * @return 预填响应
     */
    @Override
    public GetLinkablePharmacyStockInDetailResponse toGetLinkablePharmacyStockInDetailResponse(
        List<SupplyRequestModel> stockInLines,
        Map<String, BigDecimal> returnableByKey,
        Map<String, BigDecimal> returnedByKey,
        Map<String, BigDecimal> availableByKey,
        Map<String, ProductDefinitionDisplayDto> productByKey) {
        GetLinkablePharmacyStockInDetailResponse res = new GetLinkablePharmacyStockInDetailResponse();
        if (stockInLines == null || stockInLines.isEmpty()) {
            res.setLines(new ArrayList<>());
            return res;
        }
        SupplyRequestModel head = stockInLines.get(0);
        String busNo = head.getBusNo();
        res.setOriginalBusNo(busNo);
        res.setStockInBusNo(busNo);
        // —— 退库预填库位：源=入库目的药房；目的=入库来源药库（禁止把药房 id 写入「退入药库」）。——
        res.setSourceLocationId(head.getPurposeLocationId());
        res.setPurposeLocationId(head.getSourceLocationId());
        LinkableSupplyHeadLocationStoreSupport.applyCrossedFromStockIn(
            head, res::setSourceLocationStoreId, res::setPurposeLocationStoreId);
        res.setSupplierId(head.getSupplierId());
        res.setCategoryEnum(head.getCategoryEnum());
        res.setPractitionerId(head.getPractitionerId());
        Map<String, BigDecimal> safeReturnable = returnableByKey;
        if (safeReturnable == null) {
            safeReturnable = new LinkedHashMap<>();
        }
        Map<String, BigDecimal> safeReturned = returnedByKey;
        if (safeReturned == null) {
            safeReturned = new LinkedHashMap<>();
        }
        Map<String, BigDecimal> safeAvailable = availableByKey;
        if (safeAvailable == null) {
            safeAvailable = new LinkedHashMap<>();
        }
        Map<String, ProductDefinitionDisplayDto> safeProducts = productByKey;
        if (safeProducts == null) {
            safeProducts = new LinkedHashMap<>();
        }
        Map<String, BigDecimal> stockInByKey = ReturnToWarehouseStockInLineHelper.sumSplitQuantitiesByLineKey(stockInLines);
        List<ReturnablePharmacyStockInLineDto> lines = new ArrayList<>();
        for (SupplyRequestModel line : stockInLines) {
            if (line == null || line.getItemId() == null || StringUtils.isEmpty(line.getItemTable())) {
                continue;
            }
            String key = ReturnToWarehouseStockInLineHelper.buildStockInLineKey(
                line.getItemTable(), line.getItemId(), line.getLotNumber());
            if (key.isEmpty()) {
                continue;
            }
            ReturnablePharmacyStockInLineDto dto = new ReturnablePharmacyStockInLineDto();
            dto.setItemTable(line.getItemTable());
            dto.setItemId(line.getItemId());
            dto.setStockInQuantity(stockInByKey.getOrDefault(key, line.getItemQuantity()));
            dto.setReturnedQuantity(safeReturned.getOrDefault(key, BigDecimal.ZERO));
            dto.setReturnableQuantity(safeReturnable.getOrDefault(key, BigDecimal.ZERO));
            dto.setSourceAvailableQuantity(safeAvailable.getOrDefault(key, BigDecimal.ZERO));
            dto.setUnitCode(line.getUnitCode());
            dto.setLotNumber(line.getLotNumber());
            dto.setTraceNo(line.getTraceNo());
            dto.setPrice(line.getPrice());
            dto.setTotalPrice(line.getTotalPrice());
            dto.setOccurrenceTime(line.getOccurrenceTime());
            dto.setRemake(line.getRemake());
            dto.setSourceLocationStoreId(line.getSourceLocationStoreId());
            dto.setPurposeLocationStoreId(line.getPurposeLocationStoreId());
            String productKey = ProductDefinitionKeyUtil.buildCompositeKey(line.getItemTable(), line.getItemId());
            ProductDefinitionDisplayDto product = safeProducts.get(productKey);
            if (product != null) {
                // —— 产品展示富化：行价仍取源入库落库价；单位展示名 + 计量带供前端数量列回显。——
                dto.setProductName(product.getProductName());
                dto.setSpecification(product.getTotalVolume());
                dto.setManufacturer(product.getManufacturer());
                dto.setUnitCodeDictText(
                    ProductDefinitionCatalogUnitBandsAssembler.resolveUnitDisplayName(
                        null, line.getUnitCode(), product));
                dto.setProductCatalog(ProductDefinitionCatalogEditorHintsAssembler.fromDisplayDto(product));
            }
            lines.add(dto);
        }
        res.setLines(lines);
        return res;
    }

    /**
     * 将驳回请求装配为领域 RejectRequestCommand。
     *
     * @param request    驳回请求
     * @param operatorId 操作人
     * @return 领域写命令
     */
    @Override
    public RejectRequestCommand toRejectRequestCommand(RejectReturnToWarehouseRequest request, Long operatorId) {
        RejectRequestCommand command = new RejectRequestCommand();
        command.setOperatorId(operatorId);
        RejectRequestCommand.RejectRequestItemCommand item = new RejectRequestCommand.RejectRequestItemCommand();
        item.setBusNo(request.getBusNo());
        // 审批人取当前操作人；审批时刻由领域 agree/reject 写 approval_time
        item.setApproverId(operatorId);
        item.setChangeReasonCode(request.getRejectReason());
        command.setItem(item);
        return command;
    }

    /**
     * 装配驳回退药库成功响应。
     *
     * @param ok 是否驳回成功
     * @return 驳回响应
     */
    @Override
    public RejectReturnToWarehouseResponse toRejectReturnToWarehouseResponse(boolean ok) {
        RejectReturnToWarehouseResponse res = new RejectReturnToWarehouseResponse();
        res.setSuccess(Boolean.valueOf(ok));
        return res;
    }

    /**
     * 将删除请求装配为领域 RemoveByBusNoCommand。
     *
     * @param request    删除请求
     * @param operatorId 操作人
     * @return 领域写命令
     */
    @Override
    public RemoveByBusNoCommand toRemoveByBusNoCommand(RemoveReturnToWarehouseRequest request, Long operatorId) {
        RemoveByBusNoCommand command = new RemoveByBusNoCommand();
        command.setOperatorId(operatorId);
        RemoveByBusNoCommand.RemoveByBusNoItemCommand item = new RemoveByBusNoCommand.RemoveByBusNoItemCommand();
        item.setBusNo(request.getBusNo());
        command.setItem(item);
        return command;
    }

    /**
     * 装配删除退药库成功响应。
     *
     * @param ok 是否删除成功
     * @return 删除响应
     */
    @Override
    public RemoveReturnToWarehouseResponse toRemoveReturnToWarehouseResponse(boolean ok) {
        RemoveReturnToWarehouseResponse res = new RemoveReturnToWarehouseResponse();
        res.setSuccess(Boolean.valueOf(ok));
        return res;
    }

    /**
     * 库存读模型与产品读模型映射为退库选品行 DTO（IF-PHA-RTW-11）。
     *
     * @param inv 库存项读模型
     * @param pr  产品读模型，可 null
     * @return 选品行 DTO
     */
    @Override
    public ProductDefinitionItemDto toProductDefinitionItemDtoFromInventory(
        InventoryItemModel inv, ProductDefinitionDisplayDto pr) {
        ProductDefinitionItemDto dto = new ProductDefinitionItemDto();
        dto.setInventoryItemId(inv.getId());
        dto.setSourceLocationStoreId(inv.getLocationStoreId());
        dto.setProductTableName(inv.getItemTable());
        dto.setProductDefinitionId(inv.getItemId());
        dto.setAvailableQuantity(inv.getQuantity());
        dto.setLotNumber(inv.getLotNumber());
        dto.setExpirationDate(inv.getExpirationDate());
        if (pr != null) {
            // —— 读模型在场时补齐编号/名称/规格/厂家，便于选品弹窗一眼识别。——
            dto.setProductBusNo(pr.getProductBusNo());
            dto.setProductName(pr.getProductName());
            dto.setSpecification(pr.getTotalVolume());
            dto.setManufacturer(pr.getManufacturer());
            dto.setApprovalNumber(pr.getApprovalNumber());
        } else {
            dto.setProductName(null);
            dto.setSpecification(null);
            dto.setManufacturer(null);
        }
        dto.setUnitBands(null);
        dto.setPurchaseUnitPrice(null);
        return dto;
    }

    /**
     * 供应类型持久化 code → API sortOrder。
     *
     * @param code 持久化 code
     * @return sortOrder；无法解析则 null
     */
    private Integer toApiSortSupplyType(String code) {
        SupplyType t = EnumUtil.fromCode(SupplyType.class, code);
        if (t == null) {
            return null;
        }
        return t.getSortOrder().intValue();
    }

    /**
     * 供应状态持久化 code → API sortOrder。
     *
     * @param code 持久化 code
     * @return sortOrder；无法解析则 null
     */
    private Integer toApiSortSupplyStatus(String code) {
        SupplyStatus s = EnumUtil.fromCode(SupplyStatus.class, code);
        if (s == null) {
            return null;
        }
        return s.getSortOrder().intValue();
    }

    /**
     * 供应类别持久化 code → API sortOrder。
     *
     * @param code 持久化 code
     * @return sortOrder；无法解析则 null
     */
    private Integer toApiSortSupplyCategory(String code) {
        SupplyCategory c = EnumUtil.fromCode(SupplyCategory.class, code);
        if (c == null) {
            return null;
        }
        return c.getSortOrder().intValue();
    }

    /**
     * 供应请求位置类型持久化 code → API sortOrder。
     *
     * @param code 持久化 code
     * @return sortOrder；无法解析则 null
     */
    private Integer toApiSortSupplyRequestType(String code) {
        SupplyRequestType t = EnumUtil.fromCode(SupplyRequestType.class, code);
        if (t == null) {
            return null;
        }
        return t.getSortOrder().intValue();
    }

    /**
     * 前端供应类别 sort → 持久化 category code；缺省为常备供应。
     *
     * @param categoryEnumSort 前端 sort；可空
     * @return 持久化 category code
     */
    private String resolveSupplyCategoryCode(Integer categoryEnumSort) {
        if (categoryEnumSort == null) {
            return SupplyCategory.STOCK_SUPPLY.getCode();
        }
        SupplyCategory category = EnumUtil.requireFromSortOrder(SupplyCategory.class, categoryEnumSort.longValue());
        return category.getCode();
    }
}
