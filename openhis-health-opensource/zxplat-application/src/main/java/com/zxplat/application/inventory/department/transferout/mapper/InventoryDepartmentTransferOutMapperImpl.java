/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.transferout.mapper;

import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogEditorHintsDto;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.inventory.department.transferout.dto.ProductDefinitionItemDto;
import com.zxplat.application.inventory.department.transferout.dto.TransferOutDetailLineDto;
import com.zxplat.application.inventory.department.transferout.dto.TransferOutLineDto;
import com.zxplat.application.inventory.department.transferout.dto.TransferOutListRowDto;
import com.zxplat.application.inventory.department.transferout.request.AgreeTransferOutRequest;
import com.zxplat.application.inventory.department.transferout.request.CreateTransferOutRequest;
import com.zxplat.application.inventory.department.transferout.request.UpdateTransferOutRequest;
import com.zxplat.application.inventory.department.transferout.request.RejectTransferOutRequest;
import com.zxplat.application.inventory.department.transferout.request.RemoveTransferOutRequest;
import com.zxplat.application.inventory.department.transferout.request.SubmitTransferOutApprovalRequest;
import com.zxplat.application.inventory.department.transferout.request.WithdrawTransferOutApprovalRequest;
import com.zxplat.application.inventory.department.transferout.response.AgreeTransferOutResponse;
import com.zxplat.application.inventory.department.transferout.response.CreateTransferOutResponse;
import com.zxplat.application.inventory.department.transferout.response.GetTransferOutDetailResponse;
import com.zxplat.application.inventory.department.transferout.response.LoadTransferOutFormInitResponse;
import com.zxplat.application.inventory.department.transferout.response.PageProductsForTransferOutResponse;
import com.zxplat.application.inventory.department.transferout.response.PageTransferOutsResponse;
import com.zxplat.application.inventory.department.transferout.response.RejectTransferOutResponse;
import com.zxplat.application.inventory.department.transferout.response.RemoveTransferOutResponse;
import com.zxplat.application.inventory.department.transferout.response.SubmitTransferOutApprovalResponse;
import com.zxplat.application.inventory.department.transferout.response.UpdateTransferOutResponse;
import com.zxplat.application.inventory.department.transferout.response.WithdrawTransferOutApprovalResponse;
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
import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryItemModel;
import com.zxplat.domain.workflow.supplydelivery.command.CreateTransferDeliveryCommand;
import com.zxplat.domain.workflow.supplyrequest.command.AgreeRequestCommand;
import com.zxplat.domain.workflow.supplyrequest.command.CreateTransferCommand;
import com.zxplat.domain.workflow.supplyrequest.command.RejectRequestCommand;
import com.zxplat.domain.workflow.supplyrequest.command.RemoveByBusNoCommand;
import com.zxplat.domain.workflow.supplyrequest.command.SubmitApprovalCommand;
import com.zxplat.domain.workflow.supplyrequest.command.WithdrawApprovalCommand;
import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestModel;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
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
 * 科室调出单装配实现：{@link InventoryDepartmentTransferOutMapper}。
 *
 * <p>覆盖 IF-DEPT-TR-01 页初始化、02 列表、03 详情、04/05 写命令、08 同意后的发放与壳单命令、11 选品。
 * 枚举持久化口径遵循 B.10.8.1；各 {@code @Override} 方法 JavaDoc 与接口保持同义完整说明（B.1），
 * 禁止仅以单独一行 {@code @inheritDoc} 作为方法说明占位。</p>
 */
@Component
@RequiredArgsConstructor
public class InventoryDepartmentTransferOutMapperImpl implements InventoryDepartmentTransferOutMapper {

    private final LocationQueryService locationQueryService;

    /**
     * 将位置实体列表装配为下拉（IF-DEPT-TR-01）。
     *
     * @param locations 位置实体列表，可为 null
     * @return 下拉项列表，永不为 null
     */
    @Override
    public List<OptionDto> toOptionDtoListFromLocations(List<Location> locations) {
        List<OptionDto> list = new ArrayList<>();
        if (locations == null) {
            return list;
        }
        // —— 下拉 value/label：缺名称时退化为 id 字符串，避免前端渲染空选项。——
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
     * 将医务人员实体列表装配为下拉（IF-DEPT-TR-01）。
     *
     * @param practitioners 医务人员列表，可为 null
     * @return 下拉项列表，永不为 null
     */
    @Override
    public List<OptionDto> toOptionDtoListFromPractitioners(List<Practitioner> practitioners) {
        List<OptionDto> list = new ArrayList<>();
        if (practitioners == null) {
            return list;
        }
        // —— 人员下拉与位置下拉同构：保证 OptionDto 三元组在列表/表单侧可复用同一渲染逻辑。——
        for (Practitioner p : practitioners) {
            if (p == null || p.getId() == null) {
                continue;
            }
            Long id = p.getId();
            String label = p.getName();
            if (StringUtils.isEmpty(label)) {
                label = String.valueOf(id);
            }
            OptionDto opt = new OptionDto(id, String.valueOf(id), label);
            if (StringUtils.isNotEmpty(p.getPyStr())) {
                opt.setPyStr(p.getPyStr().trim());
            }
            if (StringUtils.isNotEmpty(p.getWbStr())) {
                opt.setWbStr(p.getWbStr().trim());
            }
            list.add(opt);
        }
        return list;
    }

    /**
     * 装配供应状态筛选项（IF-DEPT-TR-01）。
     *
     * @return 按 {@link SupplyStatus#getSortOrder()} 升序的选项列表
     */
    @Override
    public List<OptionDto> toOptionDtoListSupplyStatuses() {
        List<SupplyStatus> ordered = new ArrayList<>();
        // —— 下拉顺序与枚举 sortOrder 一致：避免前端硬编码状态排列。——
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
     * 装配明细物品表类型两档（IF-DEPT-TR-01）。
     *
     * @return 固定两项（药品/耗材物理表名）
     */
    @Override
    public List<OptionDto> toOptionDtoListInboundItemTableTypes() {
        List<OptionDto> list = new ArrayList<>();
        // —— 与库存入账白名单严格一致：仅允许两物理表名作为持久化身份（B.10.8.1）。——
        list.add(new OptionDto(1L, TableNameConstants.MED_MEDICATION_DEFINITION, "药品"));
        list.add(new OptionDto(2L, TableNameConstants.ADM_DEVICE_DEFINITION, "耗材"));
        return list;
    }

    /**
     * 装配调出页初始化响应（IF-DEPT-TR-01）。
     *
     * @param warehouseOpts 目的药库下拉
     * @param pharmacyOpts  源科室药房下拉
     * @param inboundTypes  物品表类型下拉
     * @param statusOpts    供应状态下拉
     * @param pharmacistOpts 药师下拉
     * @param keeperOpts    库管下拉
     * @return 页初始化响应
     */
    @Override
    public LoadTransferOutFormInitResponse toLoadTransferOutFormInitResponse(
        List<OptionDto> warehouseOpts,
        List<OptionDto> pharmacyOpts,
        List<OptionDto> inboundTypes,
        List<OptionDto> statusOpts,
        List<OptionDto> pharmacistOpts,
        List<OptionDto> keeperOpts) {
        // —— 纯 DTO 聚合：各下拉已在 AppService 门控后装配，此处不做任何业务裁剪。——
        LoadTransferOutFormInitResponse res = new LoadTransferOutFormInitResponse();
        res.setWarehouseLocationOptions(warehouseOpts);
        res.setPharmacyLocationOptions(pharmacyOpts);
        res.setInboundItemTableTypeOptions(inboundTypes);
        res.setStatusOptions(statusOpts);
        res.setPharmacistOptions(pharmacistOpts);
        res.setWarehouseKeeperOptions(keeperOpts);
        return res;
    }

    /**
     * 按 busNo 顺序聚合供应请求明细为列表行 DTO（IF-DEPT-TR-02）。
     *
     * @param busNoPageOrder 当前页 busNo 顺序
     * @param detailRows     本页 busNo 对应的全部明细行
     * @return 聚合后的列表头行
     */
    @Override
    public List<TransferOutListRowDto> toTransferOutListAggregated(List<String> busNoPageOrder, List<SupplyRequestModel> detailRows) {
        List<TransferOutListRowDto> out = new ArrayList<>();
        if (busNoPageOrder == null || busNoPageOrder.isEmpty()) {
            return out;
        }
        if (detailRows == null || detailRows.isEmpty()) {
            return out;
        }
        // —— 先按 bus_no 分组：一页内可能含多单多行，后续按单号顺序输出聚合头。——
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
            // —— 头行口径：同号多行取「申请时刻最新」的一条作为展示头，但头字段须与全行一致（否则列表不可信）。——
            List<SupplyRequestModel> sortedByApply = new ArrayList<>(lines);
            sortedByApply.sort(this::compareSupplyModelApplyTimeDescNullsLast);
            SupplyRequestModel head = sortedByApply.get(0);
            for (SupplyRequestModel line : lines) {
                if (line == null) {
                    continue;
                }
                if (!Objects.equals(head.getStatusEnum(), line.getStatusEnum())) {
                    throw new BusinessException(
                        ErrorCodeConstants.DEPT_TR_102, "同号调出单状态头字段不一致: " + busNo);
                }
                if (!Objects.equals(head.getSourceLocationId(), line.getSourceLocationId())) {
                    throw new BusinessException(
                        ErrorCodeConstants.DEPT_TR_102, "同号调出单源科室药房头字段不一致: " + busNo);
                }
                if (!Objects.equals(head.getPurposeLocationId(), line.getPurposeLocationId())) {
                    throw new BusinessException(
                        ErrorCodeConstants.DEPT_TR_102, "同号调出单目的药库头字段不一致: " + busNo);
                }
            }
            // —— 列表「申请时间」展示为同号各行申请时刻的最大值；金额与进货列表同构为各行 total_price 之和。——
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
            // —— 审批时间：取 id 最小且带审批时刻的首行，保证同号多行下展示口径稳定、可复现。——
            LocalDateTime approvalTime = null;
            List<SupplyRequestModel> sortedById = new ArrayList<>(lines);
            sortedById.sort(this::compareSupplyModelIdAscNullsLast);
            for (SupplyRequestModel line : sortedById) {
                if (line != null && line.getApprovalTime() != null) {
                    approvalTime = line.getApprovalTime();
                    break;
                }
            }
            TransferOutListRowDto dto = new TransferOutListRowDto();
            dto.setBusNo(busNo);
            dto.setTypeEnum(SupplyType.DEPT_TRANSFER_OUT.getCode());
            dto.setStatusEnum(head.getStatusEnum());
            // 驳回态：把供应行 reason 带到列表 rejectReason，供侧栏卡片展示
            if (SupplyStatus.REJECT.getCode().equals(head.getStatusEnum())) {
                dto.setRejectReason(head.getReason());
            }
            dto.setSourceLocationId(head.getSourceLocationId());
            dto.setPurposeLocationId(head.getPurposeLocationId());
            dto.setApproverId(head.getApproverId());
            dto.setApplicantId(head.getApplicantId());
            dto.setOriginalBusNo(head.getOriginalBusNo());
            dto.setApprovalTime(approvalTime);
            dto.setApplyTime(maxApply);
            dto.setOccurrenceTime(maxOccurrence);
            dto.setTotalAmount(totalAmount);
            out.add(dto);
        }
        return out;
    }

    /**
     * 用聚合列表行构建分页响应（IF-DEPT-TR-02）。
     *
     * @param mergedTotal 去重 busNo 总数
     * @param pageNo      1-based 页码
     * @param pageSize    页大小
     * @param records     当前页聚合行
     * @return 分页响应
     */
    @Override
    public PageTransferOutsResponse toPageTransferOutsAggregatedResponse(long mergedTotal, int pageNo, int pageSize, List<TransferOutListRowDto> records) {
        // —— records 永不为 null：避免前端列表组件对 null 与空数组分支分叉。——
        List<TransferOutListRowDto> content;
        if (records == null) {
            content = new ArrayList<>();
        } else {
            content = records;
        }
        return PagedResultBuilder.build(new PageTransferOutsResponse(), content, mergedTotal, pageNo, pageSize);
    }

    /**
     * 将供应请求行列表映射为详情响应（IF-DEPT-TR-03）。
     *
     * @param lines         同号全部明细行
     * @param productHints  行 id → 产品 catalog hints
     * @return 详情响应（含明细）
     */
    @Override
    public GetTransferOutDetailResponse toGetTransferOutDetailResponse(
        List<SupplyRequestModel> lines,
        Map<Long, ProductDefinitionCatalogEditorHintsDto> productHints) {
        GetTransferOutDetailResponse res = new GetTransferOutDetailResponse();
        if (lines == null || lines.isEmpty()) {
            return res;
        }
        // —— 详情头：与列表聚合一致，按申请时刻降序取首行作为头字段来源。——
        List<SupplyRequestModel> sortedByApply = new ArrayList<>(lines);
        sortedByApply.sort(this::compareSupplyModelApplyTimeDescNullsLast);
        SupplyRequestModel head = sortedByApply.get(0);
        res.setBusNo(head.getBusNo());
        res.setOriginalBusNo(head.getOriginalBusNo());
        res.setTypeEnum(head.getTypeEnum());
        res.setStatusEnum(head.getStatusEnum());
        res.setSourceLocationId(head.getSourceLocationId());
        res.setPurposeLocationId(head.getPurposeLocationId());
        res.setSourceLocationStoreId(head.getSourceLocationStoreId());
        res.setPurposeLocationStoreId(head.getPurposeLocationStoreId());
        res.setSourceTypeEnum(head.getSourceTypeEnum());
        res.setPurposeTypeEnum(head.getPurposeTypeEnum());
        res.setCategoryEnum(head.getCategoryEnum());
        res.setPractitionerId(head.getPractitionerId());
        List<TransferOutDetailLineDto> detailLines = new ArrayList<>();
        // —— 明细行顺序与查询返回一致（不在此重排）；头字段单独按申请时刻降序稳定选取，与列表聚合口径一致。——
        for (SupplyRequestModel line : lines) {
            TransferOutDetailLineDto dto = this.toTransferOutDetailLineDto(line);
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
     * 单条供应请求行映射为详情明细 DTO（IF-DEPT-TR-03）。
     *
     * @param line 供应请求读模型行
     * @return 详情明细 DTO；{@code line} 为 null 时返回 null
     */
    @Override
    public TransferOutDetailLineDto toTransferOutDetailLineDto(SupplyRequestModel line) {
        if (line == null) {
            // —— 上游若混入 null 行则跳过装配；不抛异常以免掩盖批量查询根因（由 AppService 保证主路径无 null）。——
            return null;
        }
        TransferOutDetailLineDto dto = new TransferOutDetailLineDto();
        dto.setId(line.getId());
        dto.setItemTable(line.getItemTable());
        dto.setItemId(line.getItemId());
        dto.setItemQuantity(line.getItemQuantity());
        dto.setUnitCode(line.getUnitCode());
        dto.setLotNumber(line.getLotNumber());
        dto.setStartTime(line.getStartTime());
        dto.setEndTime(line.getEndTime());
        dto.setTraceNo(line.getTraceNo());
        dto.setRemake(line.getRemake());
        dto.setPrice(line.getPrice());
        dto.setTotalPrice(line.getTotalPrice());
        dto.setOccurrenceTime(line.getOccurrenceTime());
        dto.setSourceLocationStoreId(line.getSourceLocationStoreId());
        dto.setPurposeLocationStoreId(line.getPurposeLocationStoreId());
        dto.setProductName(null);
        dto.setSpecification(null);
        dto.setManufacturer(null);
        dto.setUnitCodeDictText(null);
        dto.setProductCatalog(null);
        return dto;
    }

    /**
     * 将新建请求映射为领域 {@link CreateTransferCommand}（IF-DEPT-TR-04）。
     *
     * @param request     新建请求
     * @param operatorId  操作人用户主键
     * @param applicantId 制单人医务人员主键
     * @param busNo       预分配单号，可 null
     * @return 领域创建命令
     */
    @Override
    public CreateTransferCommand toCreateTransferOutCommand(
        CreateTransferOutRequest request,
        Long operatorId,
        Long applicantId,
        String busNo) {
        CreateTransferCommand command = new CreateTransferCommand();
        command.setOperatorId(operatorId);
        List<CreateTransferCommand.CreateTransferItemCommand> items = new ArrayList<>();
        if (request.getLines() != null) {
            // —— 头级枚举：源/目的位置类型由库位 id 推导（B.10.8.1），请求体不传类型枚举。——
            String sourceTypeCode = this.resolveSourceTypeEnumForStockOutHeader(request.getSourceLocationId());
            String purposeTypeCode = this.resolvePurposeTypeEnumForStockOutHeader(request.getPurposeLocationId());
            String categoryCode = this.resolveSupplyCategoryCode(request.getCategoryEnum());
            String typeCode = SupplyType.DEPT_TRANSFER_OUT.getCode();
            String original = request.getOriginalBusNo();
            if (original != null) {
                original = original.trim();
                if (original.isEmpty()) {
                    original = null;
                }
            }
            for (TransferOutLineDto line : request.getLines()) {
                if (line == null) {
                    continue;
                }
                // —— 每行一条 CreateTransferItem：修订时 busNo 非空，新建时由领域取号后再回填行级单号语义由领域统一处理。——
                CreateTransferCommand.CreateTransferItemCommand item = new CreateTransferCommand.CreateTransferItemCommand();
                item.setBusNo(busNo);
                item.setOriginalBusNo(original);
                item.setTypeEnum(typeCode);
                item.setItemTable(line.getItemTable());
                item.setItemId(line.getItemId());
                item.setItemQuantity(line.getItemQuantity());
                item.setUnitCode(line.getUnitCode());
                item.setCategoryEnum(categoryCode);
                item.setSourceTypeEnum(sourceTypeCode);
                item.setSourceLocationId(request.getSourceLocationId());
                item.setSourceLocationStoreId(line.getSourceLocationStoreId());
                item.setPurposeTypeEnum(purposeTypeCode);
                item.setPurposeLocationId(request.getPurposeLocationId());
                item.setPurposeLocationStoreId(line.getPurposeLocationStoreId());
                item.setOccurrenceTime(line.getOccurrenceTime());
                item.setReason(line.getRemake());
                item.setLotNumber(line.getLotNumber());
                item.setTraceNo(line.getTraceNo());
                item.setPrice(line.getPrice());
                item.setTotalPrice(line.getTotalPrice());
                item.setPractitionerId(request.getPractitionerId());
                item.setApplicantId(applicantId);
                item.setApplyTime(null);
                items.add(item);
            }
        }
        // —— 无明细时 items 为空列表：是否允许空单由领域门禁；此处仅忠实搬运请求。——
        command.setItems(items);
        return command;
    }

    /**
     * 修订调出单：将 {@link UpdateTransferOutRequest} 塌缩为 {@link CreateTransferOutRequest} 形态后委托
     *
     * @param request     修订请求，不得为 null
     * @param operatorId  操作人主键
     * @param applicantId 申请人主键
     * @return 领域创建命令（携带既有 {@code busNo}）
     * @throws IllegalArgumentException {@code request} 为 null，或嵌套装配抛出非法参数
     */
    @Override
    public CreateTransferCommand toCreateTransferOutCommand(
        UpdateTransferOutRequest request,
        Long operatorId,
        Long applicantId) {
        if (request == null) {
            throw new IllegalArgumentException("request 不能为空");
        }
        // —— 修订与新建共用装配器：避免两套字段拷贝分叉，降低与 SDD 不一致风险。——
        CreateTransferOutRequest synthetic = new CreateTransferOutRequest();
        synthetic.setSourceLocationId(request.getSourceLocationId());
        synthetic.setSourceLocationStoreId(request.getSourceLocationStoreId());
        synthetic.setPurposeLocationId(request.getPurposeLocationId());
        synthetic.setPurposeLocationStoreId(request.getPurposeLocationStoreId());
        synthetic.setCategoryEnum(request.getCategoryEnum());
        synthetic.setOriginalBusNo(request.getOriginalBusNo());
        synthetic.setPractitionerId(request.getPractitionerId());
        synthetic.setLines(request.getLines());
        String busNo = null;
        if (request.getBusNo() != null) {
            busNo = request.getBusNo().trim();
        }
        if (busNo != null && busNo.isEmpty()) {
            busNo = null;
        }
        return this.toCreateTransferOutCommand(synthetic, operatorId, applicantId, busNo);
    }

    /**
     * 装配创建成功响应（IF-DEPT-TR-04）。
     *
     * @param busNo 领域生成或沿用的业务单号
     * @return 创建响应
     */
    @Override
    public CreateTransferOutResponse toCreateTransferOutResponse(String busNo) {
        CreateTransferOutResponse res = new CreateTransferOutResponse();
        res.setBusNo(busNo);
        return res;
    }

    /**
     * 装配修订成功响应（IF-DEPT-TR-05）。
     *
     * @param busNo 修订后的业务单号（与请求同号）
     * @return 修订响应
     */
    @Override
    public UpdateTransferOutResponse toUpdateTransferOutResponse(String busNo) {
        UpdateTransferOutResponse res = new UpdateTransferOutResponse();
        res.setBusNo(busNo);
        return res;
    }

    /**
     * 将提交审批请求映射为 {@link SubmitApprovalCommand}（IF-DEPT-TR-06）。
     *
     * @param request     提交请求
     * @param operatorId  操作人用户主键
     * @param applicantId 制单人医务人员主键
     * @return 领域提交命令
     */
    @Override
    public SubmitApprovalCommand toSubmitApprovalCommand(SubmitTransferOutApprovalRequest request, Long operatorId, Long applicantId) {
        SubmitApprovalCommand command = new SubmitApprovalCommand();
        command.setOperatorId(operatorId);
        SubmitApprovalCommand.SubmitApprovalItemCommand item = new SubmitApprovalCommand.SubmitApprovalItemCommand();
        item.setBusNo(request.getBusNo());
        item.setApplicantId(applicantId);
        command.setItem(item);
        return command;
    }

    /**
     * 装配提交审批响应（IF-DEPT-TR-06）。
     *
     * @param statusAfter 提交后首行供应状态
     * @return 提交响应
     */
    @Override
    public SubmitTransferOutApprovalResponse toSubmitTransferOutApprovalResponse(SupplyStatus statusAfter) {
        SubmitTransferOutApprovalResponse res = new SubmitTransferOutApprovalResponse();
        res.setSuccess(Boolean.TRUE);
        if (statusAfter != null) {
            // —— 对外状态一律持久化 getCode() 字符串（B.10.8.1）。——
            res.setStatusEnum(statusAfter.getCode());
        }
        return res;
    }

    /**
     * 将撤回审批请求映射为 {@link WithdrawApprovalCommand}（IF-DEPT-TR-06）。
     *
     * @param request    撤回请求
     * @param operatorId 操作人用户主键
     * @return 领域撤回命令
     */
    @Override
    public WithdrawApprovalCommand toWithdrawApprovalCommand(WithdrawTransferOutApprovalRequest request, Long operatorId) {
        WithdrawApprovalCommand command = new WithdrawApprovalCommand();
        command.setOperatorId(operatorId);
        WithdrawApprovalCommand.WithdrawApprovalItemCommand item = new WithdrawApprovalCommand.WithdrawApprovalItemCommand();
        // —— 撤回仅依赖单号 + 操作人；无额外时钟字段，避免与提交路径语义分叉。——
        item.setBusNo(request.getBusNo());
        command.setItem(item);
        return command;
    }

    /**
     * 装配撤回审批响应（IF-DEPT-TR-06）。
     *
     * @param statusAfter 撤回后首行供应状态
     * @return 撤回响应
     */
    @Override
    public WithdrawTransferOutApprovalResponse toWithdrawTransferOutApprovalResponse(SupplyStatus statusAfter) {
        WithdrawTransferOutApprovalResponse res = new WithdrawTransferOutApprovalResponse();
        res.setSuccess(Boolean.TRUE);
        if (statusAfter != null) {
            // —— 对外状态一律持久化 getCode() 字符串（B.10.8.1）。——
            res.setStatusEnum(statusAfter.getCode());
        }
        return res;
    }

    /**
     * 将同意请求映射为领域 {@link AgreeRequestCommand}（IF-DEPT-TR-08）。
     *
     * @param request    同意请求
     * @param operatorId 审批人/操作人用户主键
     * @return 领域同意命令
     */
    @Override
    public AgreeRequestCommand toAgreeRequestCommand(AgreeTransferOutRequest request, Long operatorId) {
        AgreeRequestCommand command = new AgreeRequestCommand();
        command.setOperatorId(operatorId);
        AgreeRequestCommand.AgreeRequestItemCommand item = new AgreeRequestCommand.AgreeRequestItemCommand();
        // —— 同意项携带审批时刻与审批人主键，供领域 agreeRequest 落状态与审计列。——
        item.setBusNo(request.getBusNo());
        item.setApproverId(operatorId);
        command.setItem(item);
        return command;
    }

    /**
     * 将已同意调拨行装配为调拨发放命令（IF-DEPT-TR-08）。
     *
     * @param lines      已同意的供应请求明细行
     * @param operatorId 操作人用户主键
     * @return 发放创建命令
     */
    @Override
    public CreateTransferDeliveryCommand toCreateTransferDeliveryCommand(List<SupplyRequestModel> lines, Long operatorId) {
        CreateTransferDeliveryCommand cmd = new CreateTransferDeliveryCommand();
        cmd.setOperatorId(operatorId);
        List<CreateTransferDeliveryCommand.CreateTransferDeliveryItemCommand> items = new ArrayList<>();
        if (lines != null) {
            // —— 发放明细一行对应一条已持久化的供应请求：requestId 为后续库存与追溯编排的外键锚点。——
            for (SupplyRequestModel line : lines) {
                if (line == null || line.getId() == null) {
                    continue;
                }
                CreateTransferDeliveryCommand.CreateTransferDeliveryItemCommand item =
                    new CreateTransferDeliveryCommand.CreateTransferDeliveryItemCommand();
                item.setRequestId(line.getId());
                item.setTypeEnum(SupplyType.DEPT_TRANSFER_OUT.getCode());
                item.setSourceLocationId(line.getSourceLocationId());
                item.setTargetLocationId(line.getPurposeLocationId());
                item.setItemId(line.getItemId());
                item.setQuantity(line.getItemQuantity());
                items.add(item);
            }
        }
        cmd.setItems(items);
        return cmd;
    }

    /**
     * 将已同意调出明细装配为对侧调入壳单的 {@link CreateTransferCommand}（IF-DEPT-TR-08）。
     *
     * @param agreedOutLines   已同意调出明细行
     * @param outboundBusNo    调出单 busNo（写入壳单 {@code originalBusNo}）
     * @param counterpartyType 对侧调入 type 持久化码
     * @param operatorId       操作人用户主键
     * @param applicantId      壳单制单人医务人员主键（调出行 applicant 缺省时回落）
     * @return 领域创建命令（初态 AGREE；含 approverId/approvalTime）
     */
    @Override
    public CreateTransferCommand toCreateTransferCommandForShellCounterpartyTransferIn(
        List<SupplyRequestModel> agreedOutLines,
        String outboundBusNo,
        String counterpartyType,
        Long operatorId,
        Long applicantId) {
        CreateTransferCommand command = new CreateTransferCommand();
        command.setOperatorId(operatorId);
        command.setBootstrapFinalStatusCode(SupplyStatus.AGREE.getCode());
        List<CreateTransferCommand.CreateTransferItemCommand> items = new ArrayList<>();
        String obn = "";
        if (outboundBusNo != null) {
            obn = outboundBusNo.trim();
        }
        String shellType = counterpartyType;
        if (shellType != null) {
            shellType = shellType.trim();
        }
        // 壳单头沿用调出：申请时刻/审批人/审批时刻；缺省时 apply_time 回落 now（列表时刻窗谓词）。
        LocalDateTime shellApplyTime = LocalDateTime.now();
        Long shellApproverId = null;
        LocalDateTime shellApprovalTime = null;
        if (agreedOutLines != null) {
            for (SupplyRequestModel headLine : agreedOutLines) {
                if (headLine == null) {
                    continue;
                }
                if (headLine.getApplyTime() != null) {
                    shellApplyTime = headLine.getApplyTime();
                }
                if (headLine.getApproverId() != null) {
                    shellApproverId = headLine.getApproverId();
                }
                if (headLine.getApprovalTime() != null) {
                    shellApprovalTime = headLine.getApprovalTime();
                }
                break;
            }
        }
        // 调出行尚未落审批时刻时，回落壳单申请时刻，避免 AGREE 行审批时间为空
        if (shellApprovalTime == null) {
            shellApprovalTime = shellApplyTime;
        }
        if (agreedOutLines != null) {
            // —— 壳单：original_bus_no 绑定调出单号；制单/审批人与调出头一致。——
            for (SupplyRequestModel line : agreedOutLines) {
                if (line == null) {
                    continue;
                }
                CreateTransferCommand.CreateTransferItemCommand item = new CreateTransferCommand.CreateTransferItemCommand();
                item.setBusNo(null);
                item.setOriginalBusNo(obn);
                item.setTypeEnum(shellType);
                item.setItemTable(line.getItemTable());
                item.setItemId(line.getItemId());
                item.setItemQuantity(line.getItemQuantity());
                item.setUnitCode(line.getUnitCode());
                item.setCategoryEnum(line.getCategoryEnum());
                item.setSourceTypeEnum(line.getSourceTypeEnum());
                item.setSourceLocationId(line.getSourceLocationId());
                // 壳单货位：沿用调出行源/目的货位，便于对侧台账回显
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
                // 制单人：优先调出行申请人，缺省用调用方回落的医务人员主键
                Long lineApplicantId = line.getApplicantId();
                if (lineApplicantId != null) {
                    item.setApplicantId(lineApplicantId);
                } else {
                    item.setApplicantId(applicantId);
                }
                item.setApplyTime(shellApplyTime);
                item.setApproverId(shellApproverId);
                item.setApprovalTime(shellApprovalTime);
                item.setReason(null);
                items.add(item);
            }
        }
        command.setItems(items);
        return command;
    }

    /**
     * 装配同意科室调出成功响应（IF-DEPT-TR-08）。
     *
     * @param outboundBusNo            调出单 busNo
     * @param statusEnum               终态持久化码
     * @param generatedTransferInBusNo 生成的对侧调入壳单 busNo
     * @return 同意响应
     */
    @Override
    public AgreeTransferOutResponse toAgreeTransferOutResponse(String outboundBusNo, String statusEnum, String generatedTransferInBusNo) {
        AgreeTransferOutResponse res = new AgreeTransferOutResponse();
        res.setBusNo(outboundBusNo);
        res.setStatusEnum(statusEnum);
        res.setGeneratedTransferInBusNo(generatedTransferInBusNo);
        return res;
    }

    /**
     * 将驳回请求映射为 {@link RejectRequestCommand}（IF-DEPT-TR-07）。
     *
     * <p>合并原因写入领域项：{@code changeReason} 非空白时取其展示文案，否则回落 {@code changeReasonCode}。</p>
     *
     * @param request    驳回请求
     * @param operatorId 操作人用户主键
     * @return 领域驳回命令
     */
    @Override
    public RejectRequestCommand toRejectRequestCommand(RejectTransferOutRequest request, Long operatorId) {
        RejectRequestCommand command = new RejectRequestCommand();
        command.setOperatorId(operatorId);
        RejectRequestCommand.RejectRequestItemCommand item = new RejectRequestCommand.RejectRequestItemCommand();
        item.setBusNo(request.getBusNo());
        item.setApproverId(operatorId);
        item.setApprovalClock(null);
        // —— 驳回原因：优先落展示文案，缺省时再回落到原因码，便于审计与通知模板统一取「人读串」。——
        String mergedReason;
        if (StringUtils.isEmpty(request.getChangeReason())) {
            mergedReason = request.getChangeReasonCode();
        } else {
            mergedReason = request.getChangeReason();
        }
        item.setChangeReasonCode(mergedReason);
        command.setItem(item);
        return command;
    }

    /**
     * 装配驳回响应（IF-DEPT-TR-07）。
     *
     * @param ok 是否驳回成功
     * @return 驳回响应
     */
    @Override
    public RejectTransferOutResponse toRejectTransferOutResponse(boolean ok) {
        RejectTransferOutResponse res = new RejectTransferOutResponse();
        res.setSuccess(Boolean.valueOf(ok));
        return res;
    }

    /**
     * 将删除请求映射为 {@link RemoveByBusNoCommand}（IF-DEPT-TR-09）。
     *
     * @param request    删除请求
     * @param operatorId 操作人用户主键
     * @return 领域删除命令
     */
    @Override
    public RemoveByBusNoCommand toRemoveByBusNoCommand(RemoveTransferOutRequest request, Long operatorId) {
        RemoveByBusNoCommand command = new RemoveByBusNoCommand();
        command.setOperatorId(operatorId);
        RemoveByBusNoCommand.RemoveByBusNoItemCommand item = new RemoveByBusNoCommand.RemoveByBusNoItemCommand();
        item.setBusNo(request.getBusNo());
        command.setItem(item);
        return command;
    }

    /**
     * 装配删除响应（IF-DEPT-TR-09）。
     *
     * @param ok 是否删除成功
     * @return 删除响应
     */
    @Override
    public RemoveTransferOutResponse toRemoveTransferOutResponse(boolean ok) {
        RemoveTransferOutResponse res = new RemoveTransferOutResponse();
        res.setSuccess(Boolean.valueOf(ok));
        return res;
    }

    /**
     * 将库存分页映射为选品分页响应（IF-DEPT-TR-11）。
     *
     * <p>使用 {@link PagedResultBuilder} 统一构建分页元数据。</p>
     *
     * @param page 库存项读模型分页
     * @return 选品分页响应
     */
    @Override
    public PageProductsForTransferOutResponse toPageProductsForTransferOutResponse(Page<InventoryItemModel> page) {
        List<ProductDefinitionItemDto> content = new ArrayList<>();
        for (InventoryItemModel inv : page.getContent()) {
            if (inv == null) {
                // —— 分页 content 偶发 null 占位时跳过，避免 NPE 污染整页响应。——
                continue;
            }
            content.add(this.toProductDefinitionItemDtoFromInventory(inv, null));
        }
        return PagedResultBuilder.build(new PageProductsForTransferOutResponse(), content, page);
    }

    /**
     * 库存读模型与产品读模型映射为选品行 DTO（IF-DEPT-TR-11）。
     *
     * @param inv 库存项读模型
     * @param pr  产品读模型，可 null
     * @return 选品行 DTO
     */
    @Override
    public ProductDefinitionItemDto toProductDefinitionItemDtoFromInventory(InventoryItemModel inv, ProductDefinitionDisplayDto pr) {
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
     * 比较两条供应申请读模型上的申请时刻：空值排后，非空按时间降序，用于同号多行下选取「最新申请」头行。
     *
     * @param left  左操作数，不应为 {@code null}
     * @param right 右操作数，不应为 {@code null}
     * @return 与 {@link Comparator#compare} 约定的比较结果符号
     */
    private int compareSupplyModelApplyTimeDescNullsLast(SupplyRequestModel left, SupplyRequestModel right) {
        LocalDateTime ta = left.getApplyTime();
        LocalDateTime tb = right.getApplyTime();
        if (ta == null && tb == null) {
            return 0;
        }
        // —— 申请时间为空的行视为更旧，排序沉底，避免抢占「最近申请」头行。——
        if (ta == null) {
            return 1;
        }
        if (tb == null) {
            return -1;
        }
        return tb.compareTo(ta);
    }

    /**
     * 按行主键升序比较两条读模型；空主键排后，用于「首条非空审批时间」等稳定口径。
     *
     * @param left  左操作数，不应为 {@code null}
     * @param right 右操作数，不应为 {@code null}
     * @return 与 {@link Comparator#compare} 约定的比较结果符号
     */
    private int compareSupplyModelIdAscNullsLast(SupplyRequestModel left, SupplyRequestModel right) {
        Long ida = left.getId();
        Long idb = right.getId();
        if (ida == null && idb == null) {
            return 0;
        }
        // —— 无主键行沉底，保证「首条带审批时刻」选取稳定、可复现。——
        if (ida == null) {
            return 1;
        }
        if (idb == null) {
            return -1;
        }
        return ida.compareTo(idb);
    }

    /**
     * 调出单头「源位置类型」：由 {@code sourceLocationId} 推导。
     *
     * @param sourceLocationId 请求 {@code sourceLocationId}，必填
     * @return 持久化 code
     */
    private String resolveSourceTypeEnumForStockOutHeader(Long sourceLocationId) {
        if (sourceLocationId == null) {
            throw new IllegalArgumentException("sourceLocationId 不能为空");
        }
        return this.locationQueryService.requireSupplyRequestTypeForLocationId(sourceLocationId).getCode();
    }

    /**
     * 调出单头「目的位置类型」：由 {@code purposeLocationId} 推导。
     *
     * @param purposeLocationId 请求 {@code purposeLocationId}，必填
     * @return 持久化 code
     */
    private String resolvePurposeTypeEnumForStockOutHeader(Long purposeLocationId) {
        if (purposeLocationId == null) {
            throw new IllegalArgumentException("purposeLocationId 不能为空");
        }
        return this.locationQueryService.requireSupplyRequestTypeForLocationId(purposeLocationId).getCode();
    }

    /**
     * 供应类别：空或空白时默认库存供应；否则按 {@link SupplyCategory#getCode()} 解析（B.10.8）。
     *
     * @param categoryCodeRaw 请求传入的类别码，可为 null
     * @return 持久化 code
     */
    private String resolveSupplyCategoryCode(String categoryCodeRaw) {
        if (StringUtils.isEmpty(categoryCodeRaw)) {
            return SupplyCategory.STOCK_SUPPLY.getCode();
        }
        SupplyCategory category = EnumUtil.fromCode(SupplyCategory.class, categoryCodeRaw.trim());
        if (category == null) {
            throw new IllegalArgumentException("categoryEnum 非法");
        }
        return category.getCode();
    }
}