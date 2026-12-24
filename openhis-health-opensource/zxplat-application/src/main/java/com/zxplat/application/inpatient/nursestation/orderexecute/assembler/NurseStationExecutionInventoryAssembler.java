/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.orderexecute.assembler;

import java.util.Objects;
import com.zxplat.application.shared.product.ClinicalCatalogDispenseLocationResolver;
import com.zxplat.application.shared.product.DoctorStationAdviceInventoryUnitQuantityHelper.DoctorStationAdviceFifoAllocationResult;
import com.zxplat.application.shared.product.DoctorStationAdviceInventoryUnitQuantityHelper.DoctorStationAdviceFifoSegmentDraft;
import com.zxplat.application.shared.product.DoctorStationAdviceInventoryUnitQuantityHelper;
import com.zxplat.domain.medication.medicationdispense.queries.model.DispenseExeReserveRowModel;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.administration.product.support.ProductDefinitionDisplaySupport;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.MedicationCommonConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.workflow.inventoryitem.queries.model.InventoryCatalogAvailabilityRowModel;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemQueryService;
import com.zxplat.domain.workflow.inventoryitem.support.MedicationProductQuantityToSplitUnitConverter;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 住院护士站医嘱执行库存 Gate 与 FIFO 分段（IF-IP-EXE-02，BR-IP-EXE-014/016）。
 *
 * <p>长临药嘱执行均在写路径按模板库位 + 批次效期做 FIFO 分段（与门诊 BR-ORD-021 同口径）；
 * 预占口径为 {@link MedicationDispenseQueryService#listDispenseExeReserve} 全局汇总。</p>
 */
@Component
@RequiredArgsConstructor
public class NurseStationExecutionInventoryAssembler {

    /** 候选药房顺位解析（categoryCode + calcScore）。 */
    private final ClinicalCatalogDispenseLocationResolver clinicalCatalogDispenseLocationResolver;
    /** 批次级可用库存装载。 */
    private final InventoryItemQueryService inventoryItemQueryService;
    /** 全局待发预占读侧。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    /** 拆零单位换算读模型。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;

    /**
     * 单条库存 Gate 需求行（仅药嘱；绑定耗材库存由其他页面统一处理）。
     */
    @Getter
    @Setter
    public static class InventoryGateDemandLine {
        /** 开立/接诊机构，用于模板解析。 */
        private Long orgId;
        /** 药品定义主键。 */
        private Long medicationId;
        /** 目录 categoryCode；空则回落产品读模型或 DEFAULT。 */
        private String categoryCode;
        /** 给药途径编码（模板 calcScore 维度）。 */
        private String methodCode;
        /** 业务单位数量（可拆长期=单次量；临时=总量；一盒一点=1 包装）。 */
        private BigDecimal businessQuantity;
        /** 业务单位编码（一盒一点时为包装单位）。 */
        private String unitCode;
        /**
         * 本槽所属就诊患者姓名（EX-IP-EXE-302 缺货文案汇总「选中队列开立该药的患者」；可空）。
         */
        private String patientName;
    }

    /**
     * 执行写路径 FIFO 分段：库位、批号与本段业务单位数量。
     */
    @Getter
    @Setter
    public static class MedicationFifoSegment {
        /** 发药库位主键。 */
        private Long locationId;
        /**
         * 发放货位主键（执行 FIFO 命中行；可空=库房级）。
         *
         * <p>写入 {@code GenerateDispenseFromExecutionCommand.locationStoreId}。</p>
         */
        private Long locationStoreId;
        /** 批号。 */
        private String lotNumber;
        /** 本段发放数量（与医嘱 {@code unit_code} 一致的业务单位）。 */
        private BigDecimal quantity;
    }

    /**
     * 本批药嘱执行 FIFO 分段计划（与 {@link InventoryGateDemandLine} 列表下标一一对应）。
     */
    @Getter
    public static class MedicationFifoBatchPlan {
        /** 每条 Gate 需求行对应的分段列表（可为多段）。 */
        private final List<List<MedicationFifoSegment>> segmentsByDemandLineIndex;

        /**
         * @param segmentsByDemandLineIndex 分段计划
         */
        public MedicationFifoBatchPlan(List<List<MedicationFifoSegment>> segmentsByDemandLineIndex) {
            if (segmentsByDemandLineIndex == null) {
                this.segmentsByDemandLineIndex = Collections.emptyList();
            } else {
                this.segmentsByDemandLineIndex = segmentsByDemandLineIndex;
            }
        }

        /**
         * 按 Gate 需求行下标取 FIFO 分段。
         *
         * @param demandLineIndex Gate 需求行下标
         * @return 分段列表；越界时空列表
         */
        public List<MedicationFifoSegment> getSegments(int demandLineIndex) {
            if (demandLineIndex < 0 || demandLineIndex >= segmentsByDemandLineIndex.size()) {
                return Collections.emptyList();
            }
            List<MedicationFifoSegment> segments = segmentsByDemandLineIndex.get(demandLineIndex);
            if (segments == null) {
                return Collections.emptyList();
            }
            return segments;
        }
    }

    /**
     * 对批量药嘱执行需求做 FIFO 分段 dry-run；按需求行顺序扣减 working 库存，任一不足整批失败。
     *
     * <p>不足时扫完整批需求行，按药品定义主键去重汇总缺货项后再抛 {@code EX-IP-EXE-302}；
     * 每项文案含药品名、{@code bus_no} 与本批选中队列中开立该药的患者姓名，
     * 便于护士区分同名多规格并定位患者（多药缺货不截断为首条）。</p>
     *
     * @param demandLines 库存 Gate 需求行（与待执行药嘱槽位顺序一致）
     * @return 分段计划
     * @throws BusinessException EX-IP-EXE-302 库存不足或未配置药房
     */
    public MedicationFifoBatchPlan prepareMedicationFifoBatchPlan(List<InventoryGateDemandLine> demandLines) {
        if (demandLines == null || demandLines.isEmpty()) {
            return new MedicationFifoBatchPlan(Collections.emptyList());
        }
        Long orgId = this.resolveOrgId(demandLines);
        Set<Long> medicationIds = new LinkedHashSet<>();
        for (InventoryGateDemandLine line : demandLines) {
            if (line != null && line.getMedicationId() != null) {
                medicationIds.add(line.getMedicationId());
            }
        }
        if (medicationIds.isEmpty()) {
            return new MedicationFifoBatchPlan(Collections.emptyList());
        }
        // Pre：候选库位、物理批次、全局待发预占（拆零单位，表+定义+库位复合键）
        List<Long> candidateLocationIds = this.resolveCandidateLocationIds(orgId, medicationIds, demandLines);
        if (candidateLocationIds.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_302,
                "未配置候选药房，库存 Gate 失败");
        }
        List<InventoryCatalogAvailabilityRowModel> physical = inventoryItemQueryService.findAvailableCatalogRowsForOrder(
            TableNameConstants.MED_MEDICATION_DEFINITION, new ArrayList<>(medicationIds), candidateLocationIds);
        this.sortInventoryRowsForTemplateFifo(physical, candidateLocationIds);
        inventoryItemQueryService.lockInventoryRowsForCatalogAvailability(physical);
        List<InventoryCatalogAvailabilityRowModel> workingPhysical = this.clonePhysicalRows(physical);
        Map<String, BigDecimal> occupancyByItemLocationKey =
            this.buildGlobalOccupancyByItemLocationKey(candidateLocationIds, medicationIds);
        Map<Long, ProductDefinitionDisplayDto> productByMedicationId = this.batchLoadMedicationProducts(demandLines);
        List<List<MedicationFifoSegment>> plan = new ArrayList<>();
        // 按出现顺序去重收集缺货药品定义主键，整批扫完后拼编号+患者文案
        LinkedHashSet<Long> insufficientMedicationIds = new LinkedHashSet<>();
        // Cmd：逐需求行 FIFO 分段并在 working 库存上扣减，供同批后续槽位继续分配
        for (InventoryGateDemandLine line : demandLines) {
            if (line == null || line.getMedicationId() == null) {
                plan.add(Collections.emptyList());
                continue;
            }
            // 无有效业务数量时不占库存，也不记为缺货
            if (line.getBusinessQuantity() == null || line.getBusinessQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                plan.add(Collections.emptyList());
                continue;
            }
            ProductDefinitionDisplayDto product = productByMedicationId.get(line.getMedicationId());
            List<MedicationFifoSegment> segments = this.allocateSegmentsForDemandLine(
                line, workingPhysical, occupancyByItemLocationKey, product);
            // 本行无法覆盖：记入缺货药品 id，不扣减 working，继续扫后续行以汇总全部缺货药
            if (segments.isEmpty()) {
                insufficientMedicationIds.add(line.getMedicationId());
                plan.add(Collections.emptyList());
                continue;
            }
            this.applySegmentDepletion(workingPhysical, product, line.getUnitCode(), segments);
            plan.add(segments);
        }
        // Gate：任一行缺货则整批拒绝，文案带 bus_no 与选中队列患者名
        if (!insufficientMedicationIds.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_302,
                InpatientNurseStationConstants.MSG_EXE_STOCK_INSUFFICIENT_PREFIX
                    + this.formatInsufficientMedicationHints(
                        insufficientMedicationIds, demandLines, productByMedicationId));
        }
        return new MedicationFifoBatchPlan(plan);
    }

    /**
     * 拼装缺货提示清单：药品名（编号：busNo；患者：甲、乙），多项顿号分隔。
     *
     * <p>患者取自本批 {@code demandLines} 中同 {@code medicationId} 的姓名去重（选中队列口径），
     * 不限于「本行分配失败」的槽，便于护士看到本批所有涉及该缺货药的患者。</p>
     *
     * @param insufficientMedicationIds 缺货药品定义主键（出现顺序）
     * @param demandLines               本批 Gate 需求行
     * @param productByMedicationId     药品读模型
     * @return 非空拼接串；无缺货 id 时为空串
     */
    private String formatInsufficientMedicationHints(
        LinkedHashSet<Long> insufficientMedicationIds,
        List<InventoryGateDemandLine> demandLines,
        Map<Long, ProductDefinitionDisplayDto> productByMedicationId) {
        if (insufficientMedicationIds == null || insufficientMedicationIds.isEmpty()) {
            return "";
        }
        List<String> hints = new ArrayList<>();
        for (Long medicationId : insufficientMedicationIds) {
            if (medicationId == null) {
                continue;
            }
            ProductDefinitionDisplayDto product = null;
            if (productByMedicationId != null) {
                product = productByMedicationId.get(medicationId);
            }
            hints.add(this.formatSingleInsufficientMedicationHint(medicationId, product, demandLines));
        }
        return String.join("、", hints);
    }

    /**
     * 单条缺货药提示：展示名 + 可选编号 + 可选患者清单。
     *
     * @param medicationId 药品定义主键
     * @param product      产品读模型；可为 null
     * @param demandLines  本批需求行（汇总同药患者名）
     * @return 非空单药文案
     */
    private String formatSingleInsufficientMedicationHint(
        Long medicationId,
        ProductDefinitionDisplayDto product,
        List<InventoryGateDemandLine> demandLines) {
        String displayName = this.resolveMedicationDisplayName(medicationId, product);
        String busNo = this.resolveMedicationBusNo(product);
        String patientNames = this.resolveSelectedQueuePatientNamesForMedication(medicationId, demandLines);
        StringBuilder hint = new StringBuilder();
        hint.append(displayName);
        // 有编号或患者时才拼括号段，避免「药名（）」空括号
        if (StringUtils.isEmpty(busNo) && StringUtils.isEmpty(patientNames)) {
            return hint.toString();
        }
        hint.append("（");
        boolean appendedPart = false;
        if (StringUtils.isNotEmpty(busNo)) {
            hint.append("编号：").append(busNo);
            appendedPart = true;
        }
        if (StringUtils.isNotEmpty(patientNames)) {
            if (appendedPart) {
                hint.append("；");
            }
            hint.append("患者：").append(patientNames);
        }
        hint.append("）");
        return hint.toString();
    }

    /**
     * 解析缺货提示用的药品展示名（通用名优先，其次商品名；均无则回退定义主键）。
     *
     * @param medicationId 药品定义主键
     * @param product      产品读模型；可为 null
     * @return 非空展示文案
     */
    private String resolveMedicationDisplayName(Long medicationId, ProductDefinitionDisplayDto product) {
        if (product != null) {
            String displayName = StringUtils.firstNonBlank(product.getProductName(), product.getMerchandiseName());
            if (StringUtils.isNotEmpty(displayName)) {
                return displayName.trim();
            }
        }
        if (medicationId == null) {
            return "未知药品";
        }
        return "药品#" + medicationId;
    }

    /**
     * 解析药品业务编号（目录 {@code productBusNo}/{@code bus_no}）。
     *
     * @param product 产品读模型；可为 null
     * @return trim 后编号；无则空串
     */
    private String resolveMedicationBusNo(ProductDefinitionDisplayDto product) {
        if (product == null) {
            return "";
        }
        if (StringUtils.isEmpty(product.getProductBusNo())) {
            return "";
        }
        return product.getProductBusNo().trim();
    }

    /**
     * 汇总本批选中队列中开立指定药品的患者姓名（按出现顺序去重）。
     *
     * @param medicationId 药品定义主键
     * @param demandLines  本批 Gate 需求行
     * @return 顿号分隔姓名；无有效姓名时为空串
     */
    private String resolveSelectedQueuePatientNamesForMedication(
        Long medicationId,
        List<InventoryGateDemandLine> demandLines) {
        if (medicationId == null || demandLines == null || demandLines.isEmpty()) {
            return "";
        }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (InventoryGateDemandLine line : demandLines) {
            if (line == null) {
                continue;
            }
            // 仅汇总同药品定义主键的槽位患者
            if (!medicationId.equals(line.getMedicationId())) {
                continue;
            }
            if (StringUtils.isEmpty(line.getPatientName())) {
                continue;
            }
            String trimmed = line.getPatientName().trim();
            if (StringUtils.isEmpty(trimmed)) {
                continue;
            }
            names.add(trimmed);
        }
        if (names.isEmpty()) {
            return "";
        }
        return String.join("、", names);
    }

    /**
     * 单条需求行 FIFO 分段（BR-ORD-021：整包装整数段、拆零可跨批部分切分）。
     */
    private List<MedicationFifoSegment> allocateSegmentsForDemandLine(
        InventoryGateDemandLine line,
        List<InventoryCatalogAvailabilityRowModel> workingPhysical,
        Map<String, BigDecimal> occupancyByItemLocationKey,
        ProductDefinitionDisplayDto product) {
        if (line.getBusinessQuantity() == null || line.getBusinessQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            return Collections.emptyList();
        }
        List<InventoryCatalogAvailabilityRowModel> medRows = new ArrayList<>();
        for (InventoryCatalogAvailabilityRowModel row : workingPhysical) {
            if (row == null || !line.getMedicationId().equals(row.getItemId())) {
                continue;
            }
            medRows.add(row);
        }
        DoctorStationAdviceFifoAllocationResult fifoResult =
            DoctorStationAdviceInventoryUnitQuantityHelper.allocateFifoSegmentsInDoctorBusinessUnit(
                medRows,
                occupancyByItemLocationKey,
                TableNameConstants.MED_MEDICATION_DEFINITION,
                product,
                line.getUnitCode(),
                line.getBusinessQuantity());
        if (fifoResult.getRemainingSplitQuantity().compareTo(BigDecimal.ZERO) > 0) {
            return Collections.emptyList();
        }
        return this.toMedicationFifoSegments(fifoResult.getSegments());
    }

    /**
     * 将 FIFO 分段结果映射为执行写路径分段 DTO。
     */
    private List<MedicationFifoSegment> toMedicationFifoSegments(List<DoctorStationAdviceFifoSegmentDraft> drafts) {
        List<MedicationFifoSegment> segments = new ArrayList<>();
        if (drafts == null) {
            return segments;
        }
        for (DoctorStationAdviceFifoSegmentDraft draft : drafts) {
            if (draft == null) {
                continue;
            }
            MedicationFifoSegment segment = new MedicationFifoSegment();
            segment.setLocationId(draft.getLocationId());
            segment.setLocationStoreId(draft.getLocationStoreId());
            segment.setLotNumber(draft.getLotNumber());
            segment.setQuantity(draft.getQuantity());
            segments.add(segment);
        }
        return segments;
    }

    /**
     * 在 working 物理库存上扣减已分配分段（同批后续槽位共享）。
     */
    private void applySegmentDepletion(
        List<InventoryCatalogAvailabilityRowModel> workingPhysical,
        ProductDefinitionDisplayDto product,
        String unitCode,
        List<MedicationFifoSegment> segments) {
        if (segments == null || segments.isEmpty()) {
            return;
        }
        for (MedicationFifoSegment segment : segments) {
            if (segment == null || segment.getQuantity() == null) {
                continue;
            }
            BigDecimal takeSplit = MedicationProductQuantityToSplitUnitConverter.medicationQuantityToSplitUnit(
                ProductDefinitionDisplaySupport.toUnitConversionSource(product), unitCode, segment.getQuantity());
            for (InventoryCatalogAvailabilityRowModel row : workingPhysical) {
                if (row == null) {
                    continue;
                }
                if (!this.matchesInventoryRow(row, segment)) {
                    continue;
                }
                BigDecimal net = row.getQuantity();
                if (net == null) {
                    net = BigDecimal.ZERO;
                }
                row.setQuantity(net.subtract(takeSplit));
                break;
            }
        }
    }

    /**
     * 判断库存行与 FIFO 分段是否同一批次。
     */
    private boolean matchesInventoryRow(InventoryCatalogAvailabilityRowModel row, MedicationFifoSegment segment) {
        if (segment.getLocationId() == null) {
            return false;
        }
        if (!segment.getLocationId().equals(row.getLocationId())) {
            return false;
        }
        // 货位：双方都空视为库房级同行；有值须精确匹配，避免同批跨货位误扣 working
        if (!Objects.equals(segment.getLocationStoreId(), row.getLocationStoreId())) {
            return false;
        }
        return Objects.equals(StringUtils.defaultString(row.getLotNumber()), StringUtils.defaultString(segment.getLotNumber()));
    }

    /**
     * 克隆物理库存行供本批 FIFO working copy 使用。
     */
    private List<InventoryCatalogAvailabilityRowModel> clonePhysicalRows(
        List<InventoryCatalogAvailabilityRowModel> source) {
        List<InventoryCatalogAvailabilityRowModel> copy = new ArrayList<>();
        if (source == null) {
            return copy;
        }
        for (InventoryCatalogAvailabilityRowModel row : source) {
            if (row == null) {
                continue;
            }
            InventoryCatalogAvailabilityRowModel cloned = new InventoryCatalogAvailabilityRowModel();
            cloned.setId(row.getId());
            cloned.setItemTable(row.getItemTable());
            cloned.setItemId(row.getItemId());
            cloned.setLocationId(row.getLocationId());
            cloned.setLocationStoreId(row.getLocationStoreId());
            cloned.setLotNumber(row.getLotNumber());
            cloned.setExpirationDate(row.getExpirationDate());
            cloned.setQuantity(row.getQuantity());
            copy.add(cloned);
        }
        return copy;
    }

    /**
     * 全局待发预占：表+定义+库位 → 拆零占用量（与 {@link DoctorStationAdviceInventoryUnitQuantityHelper} 键一致）。
     */
    private Map<String, BigDecimal> buildGlobalOccupancyByItemLocationKey(
        List<Long> locationIds,
        Set<Long> medicationIds) {
        Map<String, BigDecimal> occ = new HashMap<>();
        List<DispenseExeReserveRowModel> rows = medicationDispenseQueryService.listDispenseExeReserve(
            locationIds, medicationIds);
        char sep = GeneralSharedConstants.PRODUCT_DEFINITION_COMPOSITE_KEY_SEPARATOR;
        String table = TableNameConstants.MED_MEDICATION_DEFINITION;
        for (DispenseExeReserveRowModel row : rows) {
            if (row == null || row.getLocationId() == null || row.getMedicationId() == null) {
                continue;
            }
            String key = table + sep + row.getMedicationId() + sep + row.getLocationId();
            BigDecimal qty = row.getReserveQuantity();
            if (qty == null) {
                qty = BigDecimal.ZERO;
            }
            BigDecimal prev = occ.getOrDefault(key, BigDecimal.ZERO);
            occ.put(key, prev.add(qty));
        }
        return occ;
    }

    /**
     * 批量加载药品产品读模型。
     */
    private Map<Long, ProductDefinitionDisplayDto> batchLoadMedicationProducts(List<InventoryGateDemandLine> demandLines) {
        Set<Long> medIds = new LinkedHashSet<>();
        for (InventoryGateDemandLine line : demandLines) {
            if (line != null && line.getMedicationId() != null) {
                medIds.add(line.getMedicationId());
            }
        }
        Map<Long, ProductDefinitionDisplayDto> byMedicationId = new HashMap<>();
        if (medIds.isEmpty()) {
            return byMedicationId;
        }
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        for (Long medId : medIds) {
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
            lookup.setProductDefinitionId(medId);
            lookups.add(lookup);
        }
        Map<String, ProductDefinitionDisplayDto> byKey = productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
        for (Long medId : medIds) {
            String key = ProductDefinitionKeyUtil.buildCompositeKey(
                TableNameConstants.MED_MEDICATION_DEFINITION, medId);
            ProductDefinitionDisplayDto product = byKey.get(key);
            if (product != null) {
                byMedicationId.put(medId, product);
            }
        }
        return byMedicationId;
    }

    /**
     * 解析机构主键（同一批次应一致，取首条非空）。
     */
    private Long resolveOrgId(List<InventoryGateDemandLine> demandLines) {
        for (InventoryGateDemandLine line : demandLines) {
            if (line != null && line.getOrgId() != null) {
                return line.getOrgId();
            }
        }
        return null;
    }

    /**
     * 解析候选药房库位（同一 org 下合并去重，保持模板顺序）。
     */
    private List<Long> resolveCandidateLocationIds(
        Long orgId,
        Set<Long> medicationIds,
        List<InventoryGateDemandLine> demandLines) {
        LinkedHashSet<Long> merged = new LinkedHashSet<>();
        if (orgId == null) {
            return new ArrayList<>(merged);
        }
        Map<Long, ProductDefinitionDisplayDto> productByMedicationId = this.batchLoadMedicationProducts(demandLines);
        for (InventoryGateDemandLine line : demandLines) {
            if (line == null || line.getMedicationId() == null) {
                continue;
            }
            ProductDefinitionDisplayDto product = productByMedicationId.get(line.getMedicationId());
            String productCategoryCode = null;
            if (product != null) {
                productCategoryCode = product.getCategoryCode();
            }
            String category = StringUtils.firstNonBlank(
                line.getCategoryCode(),
                productCategoryCode,
                MedicationCommonConstants.DEFAULT_SERVICE_LOCATION_DISTRIBUTION_CATEGORY_CODE);
            List<Long> locs = clinicalCatalogDispenseLocationResolver.listApplicableCandidateLocationIds(
                orgId,
                TableNameConstants.MED_MEDICATION_DEFINITION,
                category,
                line.getMedicationId(),
                line.getMethodCode(),
                null,
                null);
            for (Long locId : locs) {
                merged.add(locId);
            }
        }
        return new ArrayList<>(merged);
    }

    /**
     * 库存行排序：模板库位序 → 效期 → 主键。
     */
    private static void sortInventoryRowsForTemplateFifo(
        List<InventoryCatalogAvailabilityRowModel> rows,
        List<Long> candidateOrder) {
        Map<Long, Integer> locOrder = new HashMap<>();
        int idx = 0;
        for (Long locId : candidateOrder) {
            locOrder.put(locId, idx);
            idx = idx + 1;
        }
        rows.sort((left, right) -> {
            int la = locOrder.getOrDefault(left.getLocationId(), Integer.MAX_VALUE);
            int lb = locOrder.getOrDefault(right.getLocationId(), Integer.MAX_VALUE);
            if (la != lb) {
                if (la < lb) {
                    return -1;
                }
                return 1;
            }
            LocalDateTime ea = left.getExpirationDate();
            LocalDateTime eb = right.getExpirationDate();
            if (ea == null && eb == null) {
                return compareLong(left.getId(), right.getId());
            }
            if (ea == null) {
                return 1;
            }
            if (eb == null) {
                return -1;
            }
            int c = ea.compareTo(eb);
            if (c != 0) {
                return c;
            }
            return compareLong(left.getId(), right.getId());
        });
    }

    /**
     * 安全比较 Long 型主键。
     */
    private static int compareLong(Long a, Long b) {
        long va = 0L;
        if (a != null) {
            va = a.longValue();
        }
        long vb = 0L;
        if (b != null) {
            vb = b.longValue();
        }
        if (va < vb) {
            return -1;
        }
        if (va > vb) {
            return 1;
        }
        return 0;
    }
}
