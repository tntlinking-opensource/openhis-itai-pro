/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.locationallocation.mapper;

import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogEditorHintsDto;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.inventory.department.locationallocation.dto.LocationAllocationProductRowDto;
import com.zxplat.application.inventory.department.locationallocation.dto.LocationAllocationDetailLineDto;
import com.zxplat.application.inventory.department.locationallocation.dto.LocationAllocationLineDto;
import com.zxplat.application.inventory.department.locationallocation.dto.LocationAllocationListRowDto;
import com.zxplat.application.inventory.department.locationallocation.request.AgreeLocationAllocationRequest;
import com.zxplat.application.inventory.department.locationallocation.request.CreateLocationAllocationRequest;
import com.zxplat.application.inventory.department.locationallocation.request.RejectLocationAllocationRequest;
import com.zxplat.application.inventory.department.locationallocation.request.RemoveLocationAllocationRequest;
import com.zxplat.application.inventory.department.locationallocation.request.SubmitLocationAllocationApprovalRequest;
import com.zxplat.application.inventory.department.locationallocation.request.UpdateLocationAllocationRequest;
import com.zxplat.application.inventory.department.locationallocation.request.WithdrawLocationAllocationApprovalRequest;
import com.zxplat.application.inventory.department.locationallocation.response.AgreeLocationAllocationResponse;
import com.zxplat.application.inventory.department.locationallocation.response.CreateLocationAllocationResponse;
import com.zxplat.application.inventory.department.locationallocation.response.GetLocationAllocationDetailResponse;
import com.zxplat.application.inventory.department.locationallocation.response.LoadLocationAllocationFormInitResponse;
import com.zxplat.application.inventory.department.locationallocation.response.PageProductsForLocationAllocationResponse;
import com.zxplat.application.inventory.department.locationallocation.response.PageLocationAllocationsResponse;
import com.zxplat.application.inventory.department.locationallocation.response.RejectLocationAllocationResponse;
import com.zxplat.application.inventory.department.locationallocation.response.RemoveLocationAllocationResponse;
import com.zxplat.application.inventory.department.locationallocation.response.SubmitLocationAllocationApprovalResponse;
import com.zxplat.application.inventory.department.locationallocation.response.UpdateLocationAllocationResponse;
import com.zxplat.application.inventory.department.locationallocation.response.WithdrawLocationAllocationApprovalResponse;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.SupplyCategory;
import com.zxplat.domain.share.enums.SupplyStatus;
import com.zxplat.domain.share.enums.SupplyType;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.workflow.inventoryitem.command.DecreaseQuantityCommand;
import com.zxplat.domain.workflow.inventoryitem.command.IncreaseQuantityCommand;
import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryItemModel;
import com.zxplat.domain.workflow.supplydelivery.command.CreateTransferDeliveryCommand;
import com.zxplat.domain.workflow.supplyrequest.command.AgreeRequestCommand;
import com.zxplat.domain.workflow.supplyrequest.command.CreateLocationAllocationCommand;
import com.zxplat.domain.workflow.supplyrequest.command.RejectRequestCommand;
import com.zxplat.domain.workflow.supplyrequest.command.RemoveByBusNoCommand;
import com.zxplat.domain.workflow.supplyrequest.command.SubmitApprovalCommand;
import com.zxplat.domain.workflow.supplyrequest.command.WithdrawApprovalCommand;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestModel;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 单装配实现：{@link InventoryDepartmentLocationAllocationMapper}。
 *
 * <p>仅做字段搬运与枚举 code 归一；业务流程判断在 {@link InventoryDepartmentLocationAllocationAppService}。
 * 各 {@code @Override} 方法 JavaDoc 与接口契约一致（B.1，禁止单独 {@code @inheritDoc} 占位）。</p>
 */
@Component
@RequiredArgsConstructor
public class InventoryDepartmentLocationAllocationMapperImpl implements InventoryDepartmentLocationAllocationMapper {

    /** 位置读服务：按库位推导 {@code purposeTypeEnum}（请求不传类型枚举）。 */
    private final LocationQueryService locationQueryService;

    /**
     * 将启用科室药房位置列表映射为下拉选项。
     *
     * @param locations 启用库位列表
     * @return 科室药房下拉选项
     */
    @Override
    public List<OptionDto> toOptionDtoListFromLocations(List<Location> locations) {
        List<OptionDto> list = new ArrayList<>();
        if (locations == null) {
            return list;
        }
        for (Location location : locations) {
            if (location == null || location.getId() == null) {
                continue;
            }
            Long id = location.getId();
            String label = location.getName();
            if (StringUtils.isEmpty(label)) {
                label = String.valueOf(id);
            }
            list.add(new OptionDto(id, String.valueOf(id), label));
        }
        return list;
    }

    /**
     * 将启用人员列表映射为下拉选项。
     *
     * @param practitioners 人员列表
     * @return 人员下拉选项
     */
    @Override
    public List<OptionDto> toOptionDtoListFromPractitioners(List<Practitioner> practitioners) {
        List<OptionDto> list = new ArrayList<>();
        if (practitioners == null) {
            return list;
        }
        for (Practitioner p : practitioners) {
            if (p == null || p.getId() == null) {
                continue;
            }
            Long id = p.getId();
            String label = p.getName();
            if (StringUtils.isEmpty(label)) {
                label = String.valueOf(id);
            }
            list.add(new OptionDto(id, String.valueOf(id), label));
        }
        return list;
    }

    /**
     * 装配供应单据状态下拉选项。
     *
     * @return 单据状态选项
     */
    @Override
    public List<OptionDto> toOptionDtoListSupplyStatuses() {
        List<SupplyStatus> ordered = new ArrayList<>();
        for (SupplyStatus st : SupplyStatus.values()) {
            ordered.add(st);
        }
        ordered.sort(Comparator.comparing(SupplyStatus::getSortOrder));
        List<OptionDto> list = new ArrayList<>();
        for (SupplyStatus st : ordered) {
            list.add(new OptionDto(st.getSortOrder(), st.getCode(), st.getDisplay()));
        }
        return list;
    }

    /**
     * 装配入库项目类型两档固定下拉选项。
     *
     * @return 药品/耗材类型选项
     */
    @Override
    public List<OptionDto> toOptionDtoListInboundItemTableTypes() {
        List<OptionDto> list = new ArrayList<>();
        list.add(new OptionDto(1L, TableNameConstants.MED_MEDICATION_DEFINITION, "药品"));
        list.add(new OptionDto(2L, TableNameConstants.ADM_DEVICE_DEFINITION, "耗材"));
        return list;
    }

    /**
     * 装配货位分配页初始化响应。
     *
     * @param departmentPharmacyOpts  科室药房选项
     * @param inboundTypes   入库项目类型选项
     * @param statusOpts     状态选项
     * @param pharmacistOpts 药师选项
     * @param keeperOpts     库管选项
     * @return 页初始化响应
     */
    @Override
    public LoadLocationAllocationFormInitResponse toLoadLocationAllocationFormInitResponse(
        List<OptionDto> departmentPharmacyOpts,
        List<OptionDto> inboundTypes,
        List<OptionDto> statusOpts,
        List<OptionDto> pharmacistOpts,
        List<OptionDto> keeperOpts) {
        LoadLocationAllocationFormInitResponse res = new LoadLocationAllocationFormInitResponse();
        res.setPharmacyLocationOptions(departmentPharmacyOpts);
        res.setInboundItemTableTypeOptions(inboundTypes);
        res.setStatusOptions(statusOpts);
        res.setPharmacistOptions(pharmacistOpts);
        res.setWarehouseKeeperOptions(keeperOpts);
        return res;
    }

    /**
     * 将分页单号顺序与同页明细行聚合为货位分配列表行。
     *
     * @param busNoPageOrder 当前页单号顺序
     * @param detailRows     当前页涉及的全部明细行
     * @return 聚合后的列表行
     */
    @Override
    public List<LocationAllocationListRowDto> toLocationAllocationListAggregated(List<String> busNoPageOrder, List<SupplyRequestModel> detailRows) {
        List<LocationAllocationListRowDto> out = new ArrayList<>();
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
            List<SupplyRequestModel> sortedByApply = new ArrayList<>(lines);
            sortedByApply.sort(this::compareSupplyModelApplyTimeDescNullsLast);
            SupplyRequestModel head = sortedByApply.get(0);
            for (SupplyRequestModel line : lines) {
                if (line == null) {
                    continue;
                }
                if (!Objects.equals(head.getStatusEnum(), line.getStatusEnum())) {
                    throw new BusinessException(
                        ErrorCodeConstants.DEP_LA_102, "同号货位分配单状态头字段不一致: " + busNo);
                }
                if (!Objects.equals(head.getPurposeLocationId(), line.getPurposeLocationId())) {
                    throw new BusinessException(
                        ErrorCodeConstants.DEP_LA_102, "同号货位分配单库房头字段不一致: " + busNo);
                }
            }
            LocalDateTime maxApply = null;
            LocalDateTime maxOccurrence = null;
            BigDecimal allocateQtySum = BigDecimal.ZERO;
            int itemCount = 0;
            for (SupplyRequestModel line : lines) {
                if (line == null) {
                    continue;
                }
                itemCount++;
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
                if (line.getItemQuantity() != null) {
                    allocateQtySum = allocateQtySum.add(line.getItemQuantity());
                }
            }
            LocalDateTime approvalTime = null;
            List<SupplyRequestModel> sortedById = new ArrayList<>(lines);
            sortedById.sort(this::compareSupplyModelIdAscNullsLast);
            for (SupplyRequestModel line : sortedById) {
                if (line != null && line.getApprovalTime() != null) {
                    approvalTime = line.getApprovalTime();
                    break;
                }
            }
            LocationAllocationListRowDto dto = new LocationAllocationListRowDto();
            dto.setBusNo(busNo);
            dto.setStatusEnum(head.getStatusEnum());
            // 驳回态：把供应行 reason 带到列表 rejectReason，供侧栏卡片展示
            if (SupplyStatus.REJECT.getCode().equals(head.getStatusEnum())) {
                dto.setRejectReason(head.getReason());
            }
            dto.setPurposeLocationId(head.getPurposeLocationId());
            dto.setApplicantId(head.getApplicantId());
            dto.setApproverId(head.getApproverId());
            dto.setApplyTime(maxApply);
            dto.setApprovalTime(approvalTime);
            dto.setOccurrenceTime(maxOccurrence);
            dto.setItemCount(Integer.valueOf(itemCount));
            dto.setAllocateQuantitySum(allocateQtySum);
            out.add(dto);
        }
        return out;
    }

    /**
     * 装配货位分配列表分页响应（pageNo 为 1-based）。
     *
     * @param mergedTotal 去重后的总单数
     * @param pageNo      页码（1-based）
     * @param pageSize    页大小
     * @param records     当前页聚合行
     * @return 分页响应
     */
    @Override
    public PageLocationAllocationsResponse toPageLocationAllocationsAggregatedResponse(
        long mergedTotal, int pageNo, int pageSize, List<LocationAllocationListRowDto> records) {
        List<LocationAllocationListRowDto> content = new ArrayList<>();
        if (records != null) {
            content = records;
        }
        return PagedResultBuilder.build(new PageLocationAllocationsResponse(), content, mergedTotal, pageNo, pageSize);
    }

    /**
     * 将同号供应请求明细与产品目录提示装配为货位分配详情响应。
     *
     * @param lines        供应请求明细行
     * @param productHints 行 id 到目录编辑提示的映射
     * @return 详情响应
     */
    @Override
    public GetLocationAllocationDetailResponse toGetLocationAllocationDetailResponse(
        List<SupplyRequestModel> lines,
        Map<Long, ProductDefinitionCatalogEditorHintsDto> productHints) {
        GetLocationAllocationDetailResponse res = new GetLocationAllocationDetailResponse();
        if (lines == null || lines.isEmpty()) {
            return res;
        }
        List<SupplyRequestModel> sortedByApply = new ArrayList<>(lines);
        sortedByApply.sort(this::compareSupplyModelApplyTimeDescNullsLast);
        SupplyRequestModel head = sortedByApply.get(0);
        res.setBusNo(head.getBusNo());
        res.setStatusEnum(head.getStatusEnum());
        res.setPurposeLocationId(head.getPurposeLocationId());
        res.setPractitionerId(head.getPractitionerId());
        res.setApplicantId(head.getApplicantId());
        res.setApplyTime(head.getApplyTime());
        res.setApproverId(head.getApproverId());
        LocalDateTime approvalTime = null;
        for (SupplyRequestModel line : lines) {
            if (line != null && line.getApprovalTime() != null) {
                approvalTime = line.getApprovalTime();
                break;
            }
        }
        res.setApprovalTime(approvalTime);
        List<LocationAllocationDetailLineDto> detailLines = new ArrayList<>();
        for (SupplyRequestModel line : lines) {
            LocationAllocationDetailLineDto dto = this.toLocationAllocationDetailLineDto(line);
            if (dto != null && productHints != null && line.getId() != null) {
                ProductDefinitionCatalogEditorHintsDto hint = productHints.get(line.getId());
                if (hint != null) {
                    dto.setProductCatalog(hint);
                }
            }
            if (dto != null) {
                detailLines.add(dto);
            }
        }
        res.setLines(detailLines);
        return res;
    }

    /**
     * 将单行供应请求明细装配为货位分配详情行 DTO。
     *
     * @param line 供应请求明细行
     * @return 详情行 DTO
     */
    @Override
    public LocationAllocationDetailLineDto toLocationAllocationDetailLineDto(SupplyRequestModel line) {
        if (line == null) {
            return null;
        }
        LocationAllocationDetailLineDto dto = new LocationAllocationDetailLineDto();
        dto.setLineId(line.getId());
        dto.setItemTable(line.getItemTable());
        dto.setItemId(line.getItemId());
        dto.setLotNumber(line.getLotNumber());
        dto.setExpirationDate(line.getEndTime());
        dto.setUnitCode(line.getUnitCode());
        dto.setAllocateQuantity(line.getItemQuantity());
        dto.setSupplierId(line.getSupplierId());
        dto.setPrice(line.getPrice());
        dto.setReason(line.getReason());
        dto.setRemake(line.getRemake());
        dto.setOccurrenceTime(line.getOccurrenceTime());
        dto.setSourceLocationStoreId(line.getSourceLocationStoreId());
        dto.setPurposeLocationStoreId(line.getPurposeLocationStoreId());
        dto.setProductName(null);
        dto.setSpecification(null);
        dto.setManufacturer(null);
        dto.setBookQuantity(null);
        dto.setProductCatalog(null);
        return dto;
    }

    /**
     * 将新建货位分配请求装配为领域 CreateLocationAllocationCommand。
     *
     * @param request     新建请求
     * @param operatorId  操作人
     * @param applicantId 制单人员
     * @param busNo       预分配业务单号
     * @return 领域写命令
     */
    @Override
    public CreateLocationAllocationCommand toCreateLocationAllocationCommand(
        CreateLocationAllocationRequest request,
        Long operatorId,
        Long applicantId,
        String busNo) {
        CreateLocationAllocationCommand command = new CreateLocationAllocationCommand();
        command.setOperatorId(operatorId);
        List<CreateLocationAllocationCommand.CreateLocationAllocationItemCommand> items = new ArrayList<>();
        if (request.getLines() != null) {
            String purposeTypeCode =
                this.locationQueryService.requireSupplyRequestTypeForLocationId(request.getPurposeLocationId()).getCode();
            String categoryCode = this.resolveSupplyCategoryCode(request.getCategoryEnum());
            String typeCode = SupplyType.DEPT_LOCATION_ALLOCATION.getCode();
            for (LocationAllocationLineDto line : request.getLines()) {
                if (line == null) {
                    continue;
                }
                CreateLocationAllocationCommand.CreateLocationAllocationItemCommand item = new CreateLocationAllocationCommand.CreateLocationAllocationItemCommand();
                item.setBusNo(busNo);
                item.setTypeEnum(typeCode);
                item.setItemTable(line.getItemTable());
                item.setItemId(line.getItemId());
                item.setItemQuantity(line.getAllocateQuantity());
                item.setUnitCode(line.getUnitCode());
                item.setCategoryEnum(categoryCode);
                item.setSourceTypeEnum(purposeTypeCode);
                item.setPurposeTypeEnum(purposeTypeCode);
                item.setSourceLocationId(request.getPurposeLocationId());
                item.setPurposeLocationId(request.getPurposeLocationId());
                item.setSourceLocationStoreId(line.getSourceLocationStoreId());
                item.setPurposeLocationStoreId(line.getPurposeLocationStoreId());
                item.setSupplierId(line.getSupplierId());
                item.setOccurrenceTime(line.getOccurrenceTime());
                item.setPractitionerId(request.getPractitionerId());
                item.setReason(line.getReason());
                item.setRemake(line.getRemake());
                item.setLotNumber(line.getLotNumber());
                item.setPrice(line.getPrice());
                item.setApplicantId(applicantId);
                item.setApplyTime(null);
                items.add(item);
            }
        }
        command.setItems(items);
        return command;
    }

    /**
     * 装配新建货位分配成功响应。
     *
     * @param busNo 新建业务单号
     * @return 新建响应
     */
    @Override
    public CreateLocationAllocationResponse toCreateLocationAllocationResponse(String busNo) {
        CreateLocationAllocationResponse res = new CreateLocationAllocationResponse();
        res.setBusNo(busNo);
        return res;
    }

    /**
     * 将修订货位分配请求装配为领域 CreateLocationAllocationCommand（同号全量对齐）。
     *
     * @param request     修订请求
     * @param operatorId  操作人
     * @param applicantId 制单人员
     * @return 领域写命令
     */
    @Override
    public CreateLocationAllocationCommand toCreateLocationAllocationCommand(
        UpdateLocationAllocationRequest request,
        Long operatorId,
        Long applicantId) {
        if (request == null) {
            throw new IllegalArgumentException("request 不能为空");
        }
        CreateLocationAllocationRequest synthetic = new CreateLocationAllocationRequest();
        synthetic.setPurposeLocationId(request.getPurposeLocationId());
        synthetic.setPractitionerId(request.getPractitionerId());
        synthetic.setCategoryEnum(request.getCategoryEnum());
        synthetic.setLines(request.getLines());
        String busNo = null;
        if (request.getBusNo() != null) {
            busNo = request.getBusNo().trim();
        }
        if (busNo != null && busNo.isEmpty()) {
            busNo = null;
        }
        return this.toCreateLocationAllocationCommand(synthetic, operatorId, applicantId, busNo);
    }

    /**
     * 装配修订货位分配成功响应。
     *
     * @param busNo 业务单号
     * @return 修订响应
     */
    @Override
    public UpdateLocationAllocationResponse toUpdateLocationAllocationResponse(String busNo) {
        UpdateLocationAllocationResponse res = new UpdateLocationAllocationResponse();
        res.setBusNo(busNo);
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
        SubmitLocationAllocationApprovalRequest request, Long operatorId, Long applicantId) {
        SubmitApprovalCommand command = new SubmitApprovalCommand();
        command.setOperatorId(operatorId);
        SubmitApprovalCommand.SubmitApprovalItemCommand item = new SubmitApprovalCommand.SubmitApprovalItemCommand();
        item.setBusNo(request.getBusNo());
        item.setApplicantId(applicantId);
        command.setItem(item);
        return command;
    }

    /**
     * 装配提交审批成功响应（含提交后展示状态）。
     *
     * @param statusAfter 提交后供应状态
     * @return 提交响应
     */
    @Override
    public SubmitLocationAllocationApprovalResponse toSubmitLocationAllocationApprovalResponse(SupplyStatus statusAfter) {
        SubmitLocationAllocationApprovalResponse res = new SubmitLocationAllocationApprovalResponse();
        res.setSuccess(Boolean.TRUE);
        if (statusAfter != null) {
            res.setStatusEnum(statusAfter.getCode());
        }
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
    public WithdrawApprovalCommand toWithdrawApprovalCommand(WithdrawLocationAllocationApprovalRequest request, Long operatorId) {
        WithdrawApprovalCommand command = new WithdrawApprovalCommand();
        command.setOperatorId(operatorId);
        WithdrawApprovalCommand.WithdrawApprovalItemCommand item = new WithdrawApprovalCommand.WithdrawApprovalItemCommand();
        item.setBusNo(request.getBusNo());
        command.setItem(item);
        return command;
    }

    /**
     * 装配撤回审批成功响应（含撤回后展示状态）。
     *
     * @param statusAfter 撤回后供应状态
     * @return 撤回响应
     */
    @Override
    public WithdrawLocationAllocationApprovalResponse toWithdrawLocationAllocationApprovalResponse(SupplyStatus statusAfter) {
        WithdrawLocationAllocationApprovalResponse res = new WithdrawLocationAllocationApprovalResponse();
        res.setSuccess(Boolean.TRUE);
        if (statusAfter != null) {
            res.setStatusEnum(statusAfter.getCode());
        }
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
    public AgreeRequestCommand toAgreeRequestCommand(AgreeLocationAllocationRequest request, Long operatorId) {
        AgreeRequestCommand command = new AgreeRequestCommand();
        command.setOperatorId(operatorId);
        AgreeRequestCommand.AgreeRequestItemCommand item = new AgreeRequestCommand.AgreeRequestItemCommand();
        item.setBusNo(request.getBusNo());
        item.setApproverId(operatorId);
        command.setItem(item);
        return command;
    }

    /**
     * 将已同意明细行装配为货位分配双侧发放命令。
     *
     * @param lines      已同意的供应请求明细行
     * @param operatorId 操作人
     * @return 发放命令
     */
    @Override
    public CreateTransferDeliveryCommand toCreateTransferDeliveryCommand(
        List<SupplyRequestModel> lines, Long operatorId) {
        CreateTransferDeliveryCommand cmd = new CreateTransferDeliveryCommand();
        cmd.setOperatorId(operatorId);
        List<CreateTransferDeliveryCommand.CreateTransferDeliveryItemCommand> items = new ArrayList<>();
        if (lines != null) {
            for (SupplyRequestModel line : lines) {
                if (line == null || line.getId() == null) {
                    throw new IllegalArgumentException("货位分配发放行无效");
                }
                BigDecimal qty = line.getItemQuantity();
                if (qty == null || qty.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new IllegalArgumentException("货位分配发放行数量无效");
                }
                CreateTransferDeliveryCommand.CreateTransferDeliveryItemCommand item =
                    new CreateTransferDeliveryCommand.CreateTransferDeliveryItemCommand();
                item.setRequestId(line.getId());
                item.setTypeEnum(SupplyType.DEPT_LOCATION_ALLOCATION.getCode());
                item.setSourceLocationId(line.getSourceLocationId());
                item.setTargetLocationId(line.getPurposeLocationId());
                item.setItemId(line.getItemId());
                item.setQuantity(qty);
                items.add(item);
            }
        }
        cmd.setItems(items);
        return cmd;
    }

    /**
     * 装配目的侧增库存命令。
     *
     * @param inventoryItemId 库存项主键
     * @param increaseQty     增加数量
     * @param operatorId      操作人
     * @return 增库存命令
     */
    @Override
    public IncreaseQuantityCommand toIncreaseQuantityCommand(Long inventoryItemId, BigDecimal increaseQty, Long operatorId) {
        IncreaseQuantityCommand command = new IncreaseQuantityCommand();
        command.setOperatorId(operatorId);
        IncreaseQuantityCommand.IncreaseQuantityItemCommand item = new IncreaseQuantityCommand.IncreaseQuantityItemCommand();
        item.setId(inventoryItemId);
        item.setIncreaseQty(increaseQty);
        command.setItem(item);
        return command;
    }

    /**
     * 装配源侧减库存命令。
     *
     * @param inventoryItemId 库存项主键
     * @param decreaseQty     减少数量
     * @param allowNegative   是否允许负库存
     * @param operatorId      操作人
     * @return 减库存命令
     */
    @Override
    public DecreaseQuantityCommand toDecreaseQuantityCommand(
        Long inventoryItemId, BigDecimal decreaseQty, boolean allowNegative, Long operatorId) {
        DecreaseQuantityCommand command = new DecreaseQuantityCommand();
        command.setOperatorId(operatorId);
        DecreaseQuantityCommand.DecreaseQuantityItemCommand item = new DecreaseQuantityCommand.DecreaseQuantityItemCommand();
        item.setId(inventoryItemId);
        item.setDecreaseQty(decreaseQty);
        item.setAllowNegative(Boolean.valueOf(allowNegative));
        command.setItem(item);
        return command;
    }

    /**
     * 装配同意货位分配成功响应。
     *
     * @param busNo      业务单号
     * @param statusEnum 同意后状态 code
     * @return 同意响应
     */
    @Override
    public AgreeLocationAllocationResponse toAgreeLocationAllocationResponse(String busNo, String statusEnum) {
        AgreeLocationAllocationResponse res = new AgreeLocationAllocationResponse();
        res.setBusNo(busNo);
        res.setStatusEnum(statusEnum);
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
    public RejectRequestCommand toRejectRequestCommand(RejectLocationAllocationRequest request, Long operatorId) {
        RejectRequestCommand command = new RejectRequestCommand();
        command.setOperatorId(operatorId);
        RejectRequestCommand.RejectRequestItemCommand item = new RejectRequestCommand.RejectRequestItemCommand();
        item.setBusNo(request.getBusNo());
        item.setApproverId(operatorId);
        item.setApprovalClock(null);
        // 应用层 rejectReason → 领域项 changeReasonCode（落供应行 reason）
        item.setChangeReasonCode(request.getRejectReason());
        command.setItem(item);
        return command;
    }

    /**
     * 装配驳回货位分配成功响应。
     *
     * @param ok 是否驳回成功
     * @return 驳回响应
     */
    @Override
    public RejectLocationAllocationResponse toRejectLocationAllocationResponse(boolean ok) {
        RejectLocationAllocationResponse res = new RejectLocationAllocationResponse();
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
    public RemoveByBusNoCommand toRemoveByBusNoCommand(RemoveLocationAllocationRequest request, Long operatorId) {
        RemoveByBusNoCommand command = new RemoveByBusNoCommand();
        command.setOperatorId(operatorId);
        RemoveByBusNoCommand.RemoveByBusNoItemCommand item = new RemoveByBusNoCommand.RemoveByBusNoItemCommand();
        item.setBusNo(request.getBusNo());
        command.setItem(item);
        return command;
    }

    /**
     * 装配删除货位分配成功响应。
     *
     * @param ok 是否删除成功
     * @return 删除响应
     */
    @Override
    public RemoveLocationAllocationResponse toRemoveLocationAllocationResponse(boolean ok) {
        RemoveLocationAllocationResponse res = new RemoveLocationAllocationResponse();
        res.setSuccess(Boolean.valueOf(ok));
        return res;
    }

    /**
     * 将库存行与产品读模型装配为选品行 DTO。
     *
     * @param inv 库存行
     * @param pr  产品读模型，可为 null
     * @return 选品行 DTO
     */
    @Override
    public LocationAllocationProductRowDto toLocationAllocationProductRowDtoFromInventory(
        InventoryItemModel inv, ProductDefinitionDisplayDto pr) {
        LocationAllocationProductRowDto dto = new LocationAllocationProductRowDto();
        dto.setInventoryItemId(inv.getId());
        dto.setLocationStoreId(inv.getLocationStoreId());
        dto.setSupplierId(inv.getSupplierId());
        dto.setProductTableName(inv.getItemTable());
        dto.setProductDefinitionId(inv.getItemId());
        dto.setAvailableQuantity(inv.getQuantity());
        dto.setLotNumber(inv.getLotNumber());
        dto.setExpirationDate(inv.getExpirationDate());
        if (pr != null) {
            dto.setProductBusNo(pr.getProductBusNo());
            dto.setProductName(pr.getProductName());
            dto.setSpecification(pr.getTotalVolume());
            dto.setManufacturer(pr.getManufacturer());
            dto.setApprovalNumber(pr.getApprovalNumber());
        } else {
            dto.setProductBusNo(null);
            dto.setProductName(null);
            dto.setSpecification(null);
            dto.setManufacturer(null);
            dto.setApprovalNumber(null);
        }
        dto.setUnitBands(null);
        dto.setPurchaseUnitPrice(null);
        dto.setRetailPrice(null);
        return dto;
    }

    /**
     * 供应类目 code 规范化：空则回落库存供应；非法枚举抛 {@link IllegalArgumentException}。
     *
     * @param categoryEnumCode 持久化 category_enum 或请求入参
     * @return {@link SupplyCategory#getCode()} 字符串
     */
    private String resolveSupplyCategoryCode(String categoryEnumCode) {
        if (StringUtils.isEmpty(categoryEnumCode)) {
            return SupplyCategory.STOCK_SUPPLY.getCode();
        }
        SupplyCategory cat = EnumUtil.fromCode(SupplyCategory.class, categoryEnumCode.trim());
        if (cat == null) {
            throw new IllegalArgumentException("categoryEnum 非法");
        }
        return cat.getCode();
    }

    /**
     * 供应请求排序：申请时间降序，null 排后；同刻按 id 升序 tie-break。
     *
     * @param a 左比较行
     * @param b 右比较行
     * @return Comparator 约定负/零/正
     */
    private int compareSupplyModelApplyTimeDescNullsLast(SupplyRequestModel a, SupplyRequestModel b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return 1;
        }
        if (b == null) {
            return -1;
        }
        LocalDateTime ta = a.getApplyTime();
        LocalDateTime tb = b.getApplyTime();
        if (ta == null && tb == null) {
            return this.compareSupplyModelIdAscNullsLast(a, b);
        }
        if (ta == null) {
            return 1;
        }
        if (tb == null) {
            return -1;
        }
        int cmp = tb.compareTo(ta);
        if (cmp != 0) {
            return cmp;
        }
        return this.compareSupplyModelIdAscNullsLast(a, b);
    }

    /**
     * 供应请求 id 升序比较器；null 行或 null 主键排后（侧栏队列稳定次序）。
     *
     * @param a 左比较行
     * @param b 右比较行
     * @return Comparator 约定负/零/正
     */
    private int compareSupplyModelIdAscNullsLast(SupplyRequestModel a, SupplyRequestModel b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return 1;
        }
        if (b == null) {
            return -1;
        }
        Long ida = a.getId();
        Long idb = b.getId();
        if (ida == null && idb == null) {
            return 0;
        }
        if (ida == null) {
            return 1;
        }
        if (idb == null) {
            return -1;
        }
        return ida.compareTo(idb);
    }
}