/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.tracenumber;

import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.custom.tracenumber.queries.model.TraceNumberIdentityQueryModel;
import com.zxplat.domain.custom.tracenumber.queries.model.TraceNumberRecordQueryModel;
import com.zxplat.domain.custom.tracenumber.service.TraceNumberQueryService;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.TraceDirection;
import com.zxplat.domain.share.enums.TraceIdentityResolveStatus;
import com.zxplat.domain.share.enums.TraceRecordCategory;
import com.zxplat.domain.share.enums.TraceNumberRecordOperationType;
import com.zxplat.domain.share.product.MedicationProductUnitConversionSource;
import com.zxplat.application.shared.tracenumber.TraceNumberRecordOrchestrator.ExplicitPerCodeSplit;
import com.zxplat.application.shared.tracenumber.TraceNumberRecordOrchestrator.RecordTraceFromDispenseLineSpec;
import com.zxplat.domain.administration.product.support.ProductDefinitionDisplaySupport;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.workflow.inventoryitem.support.MedicationProductQuantityToSplitUnitConverter;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 发药/退药追溯写编排 Support（AS-CUS-TRC-001 · IF-TRC-16/17；DD 追溯码可选扫 §3/§5）。
 *
 * <p>供门诊/住院发药与退药 AppService 在核发/确认事务内调用；不开新事务。</p>
 *
 * <p><b>按码分叉（BR-TRC-020）</b>：以「这一枚码本院是否建过主档」判定，而<strong>不是</strong>
 * 以「该药品+批号下是否存在任意主档」判定。</p>
 * <ul>
 *   <li>全部码未建档 → 等同未扫：不写主表/流水、不挡发药</li>
 *   <li>全部码已建档 → 剩余须盖住整行发药量，盖不住硬拦</li>
 *   <li>本次扫码<strong>含任一未建档码</strong> → 不做整行盖住硬拦；有主档码按剩余先出正常扣，
 *       实扣 = min(本次发药拆零需求, 已建档剩余合计)，禁止无视发药数无脑扣主档</li>
 * </ul>
 * <p>未建档码一律不参与覆盖判定、不写流水。扣数仍走剩余先出，本类不改分摊排序。</p>
 */
@Component
@RequiredArgsConstructor
public class TraceNumberDispenseTraceOrchestrator {

    /** 追溯写侧编排（含逗号串展开）。 */
    private final TraceNumberRecordOrchestrator traceNumberRecordOrchestrator;

    /** 库位类型解析；写 OUT 前据库位反查 {@code location_type_enum}，缺库位会抛业务异常。 */
    private final LocationQueryService locationQueryService;

    /** 追溯码读侧（覆盖判定、剩余先出、OUT 流水镜像）。 */
    private final TraceNumberQueryService traceNumberQueryService;

    /**
     * 批量记发药 OUT 流水（IF-TRC-16 · DD §3；BR-TRC-020 按码分叉）。
     *
     * <p>逐行只取<strong>本院已建档</strong>的码参与写侧。口径：</p>
     * <ul>
     *   <li>码全未建档 → 等同未扫，不写流水、不挡发药</li>
     *   <li>码全已建档 → 剩余须盖住整行；盖不住硬拦</li>
     *   <li>含任一未建档码 → 不做整行盖住硬拦；有主档码实扣 =
     *       min(发药拆零需求, 已建档剩余合计)</li>
     * </ul>
     *
     * @param dispenses              已核发发放行
     * @param operatorId             操作人
     * @param productByMedicationId  药品投影（可为空 map，缺失时跳过 quantity 换算校验由领域 Gate）
     */
    public void recordDispenseOutLines(
        List<MedicationDispense> dispenses,
        Long operatorId,
        java.util.Map<Long, ProductDefinitionDisplayDto> productByMedicationId
    ) {
        // 无核发行：无需写发药 OUT
        if (dispenses == null || dispenses.isEmpty()) {
            return;
        }
        java.util.Map<Long, ProductDefinitionDisplayDto> safeProductMap = productByMedicationId;
        // 药品投影未传入：按空 map 处理，缺失投影时后续覆盖校验走领域默认
        if (safeProductMap == null) {
            safeProductMap = java.util.Map.of();
        }
        for (MedicationDispense dispense : dispenses) {
            // 空行或未扫码：本行不写 OUT
            if (dispense == null || StringUtils.isEmpty(dispense.getTraceNo())) {
                continue;
            }
            List<String> codes = traceNumberRecordOrchestrator.splitTraceNos(dispense.getTraceNo());
            // 本行扫的码全部未建档：等同未扫，仅业务行留码，不写主表/流水、不挡发药
            List<String> masterCodes =
                traceNumberQueryService.filterTraceCodesWithMasterRecord(codes);
            if (masterCodes.isEmpty()) {
                continue;
            }
            ProductDefinitionDisplayDto product = safeProductMap.get(dispense.getMedicationId());
            // 含未建档码：跳过整行盖住硬拦；有主档码按 min(发药需求, 剩余) 扣，不无脑扣主档
            if (masterCodes.size() < codes.size()) {
                this.recordDispenseOutMasterCodesUpToRemaining(
                    dispense, operatorId, product, masterCodes);
                continue;
            }
            // 全部已建档：剩余盖不住整行 → 硬拦
            if (!this.isDispenseOutCoverageSufficient(masterCodes, dispense, product)) {
                throw new BusinessException(
                    ErrorCodeConstants.TRACE_NUMBER_NOT_IN_HOSPITAL,
                    "追溯码剩余不足以覆盖本次发药量，请重新扫码或减少发药量"
                );
            }
            RecordTraceFromDispenseLineSpec cmd = this.buildDispenseLineCommand(
                dispense,
                operatorId,
                TraceNumberRecordOperationType.MEDICATION_DISPENSE_OUT.getCode(),
                TraceDirection.OUT.getCode(),
                product,
                masterCodes
            );
            traceNumberRecordOrchestrator.recordFromDispenseLine(cmd);
        }
    }

    /**
     * 批量记退药 IN 流水（IF-TRC-17 · DD §5）：按原发药 OUT 每码实扣镜像加回，禁止按当前剩余重算。
     *
     * <p>定位 OUT：先按退药行 {@code bus_no}；若无流水（对冲行新单号），再按行上已拷贝
     * {@code trace_no} 回落未回冲原发 OUT。原发未扫（无 OUT）→ 不写追溯。整单退全额镜像；
     * 部分退按 OUT 落库逆序耗尽。写 IN 时 {@code bus_no} 仍用退药行单号（码上放心 116）。</p>
     *
     * @param dispenses  已确认退药发放行（含原 trace_no / 退药 bus_no）
     * @param operatorId 操作人
     * @param productByMedicationId 药品投影
     */
    public void recordReturnInLines(
        List<MedicationDispense> dispenses,
        Long operatorId,
        java.util.Map<Long, ProductDefinitionDisplayDto> productByMedicationId
    ) {
        // 无退药行：无需写退药 IN
        if (dispenses == null || dispenses.isEmpty()) {
            return;
        }
        java.util.Map<Long, ProductDefinitionDisplayDto> safeProductMap = productByMedicationId;
        // 药品投影未传入：按空 map 处理，镜像换算缺失时走 OUT 合计回落
        if (safeProductMap == null) {
            safeProductMap = java.util.Map.of();
        }
        for (MedicationDispense dispense : dispenses) {
            // 空行：跳过本行退药 IN
            if (dispense == null) {
                continue;
            }
            // 行上码全未建档：与发药 OUT 对称，不写主表流水（原发本就没建过码）
            List<String> masterCodes = traceNumberQueryService.filterTraceCodesWithMasterRecord(
                traceNumberRecordOrchestrator.splitTraceNos(dispense.getTraceNo()));
            if (masterCodes.isEmpty()) {
                continue;
            }
            ProductDefinitionDisplayDto product = safeProductMap.get(dispense.getMedicationId());
            List<ExplicitPerCodeSplit> mirrored = this.buildReturnMirrorSplits(dispense, product);
            // 原发未扫或无 OUT 流水：不写 IN
            if (mirrored.isEmpty()) {
                continue;
            }
            RecordTraceFromDispenseLineSpec cmd = this.buildDispenseLineCommand(
                dispense,
                operatorId,
                TraceNumberRecordOperationType.MEDICATION_RETURN_IN.getCode(),
                TraceDirection.IN.getCode(),
                product,
                masterCodes
            );
            cmd.setExplicitPerCodeSplits(mirrored);
            // 镜像路径以显式每码为准；traceNos 仅作可读冗余
            StringBuilder joined = new StringBuilder();
            for (int i = 0; i < mirrored.size(); i++) {
                if (i > 0) {
                    joined.append(',');
                }
                joined.append(mirrored.get(i).getTraceNo());
            }
            cmd.setTraceNos(joined.toString());
            traceNumberRecordOrchestrator.recordFromDispenseLine(cmd);
        }
    }

    /**
     * 汇总核发记 OUT（IF-TRC-15）：锚定汇总单号，一行一条供应明细。
     *
     * <p>按码分叉（BR-TRC-020）：码全未建档等同未扫；码全已建档须盖住整行否则硬拦；
     * 含未建档码则跳过整行盖住硬拦，有主档码实扣 = min(发药需求, 已建档剩余)。</p>
     *
     * @param itemTable        品项表
     * @param itemId           药品 id
     * @param locationId       核发药房
     * @param lotNumber        批号（可空）
     * @param traceNos         逗号串
     * @param unitCode         业务单位
     * @param quantity         业务数量
     * @param unitConversionSource 换算源
     * @param summaryNo        汇总单号
     * @param operatorId       操作人
     */
    public void recordSummaryDispenseOutLine(
        String itemTable,
        Long itemId,
        Long locationId,
        String lotNumber,
        String traceNos,
        String unitCode,
        BigDecimal quantity,
        MedicationProductUnitConversionSource unitConversionSource,
        String summaryNo,
        Long operatorId
    ) {
        if (StringUtils.isEmpty(traceNos) || locationId == null) {
            return;
        }
        List<String> codes = traceNumberRecordOrchestrator.splitTraceNos(traceNos);
        // 本行码全未建档：仅 SupplyDelivery 业务码，不写主表流水、不拦核发
        List<String> masterCodes = traceNumberQueryService.filterTraceCodesWithMasterRecord(codes);
        if (masterCodes.isEmpty()) {
            return;
        }
        // 含未建档码：不做整行盖住硬拦；实扣 = min(发药需求, 剩余)，无发药数则不扣主档
        if (masterCodes.size() < codes.size()) {
            // 汇总核发量非法：禁止无脑扣主档
            if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
                return;
            }
            Optional<List<TraceNumberQueryService.DispenseOutPerCodeSplit>> allocated =
                traceNumberQueryService.allocateRemainingFirstSplitUpToRemainingForDispenseOut(
                    masterCodes, quantity, unitCode, unitConversionSource);
            // 发药数无法换算或主档无可扣剩余：不写流水、不拦核发
            if (allocated.isEmpty()) {
                return;
            }
            RecordTraceFromDispenseLineSpec partialCmd = new RecordTraceFromDispenseLineSpec();
            partialCmd.setOperatorId(operatorId);
            partialCmd.setOperationType(TraceNumberRecordOperationType.MEDICATION_DISPENSE_OUT.getCode());
            partialCmd.setRecordCategoryEnum(TraceRecordCategory.HOSPITAL_IO.getCode());
            partialCmd.setRecordDirectionEnum(TraceDirection.OUT.getCode());
            partialCmd.setBusNo(summaryNo);
            partialCmd.setItemTable(itemTable);
            partialCmd.setItemId(itemId);
            partialCmd.setLotNumber(lotNumber);
            partialCmd.setUnitCode(unitCode);
            partialCmd.setQuantity(quantity);
            partialCmd.setUnitConversionSource(unitConversionSource);
            partialCmd.setLocationId(locationId);
            partialCmd.setLocationTypeEnum(
                locationQueryService.requireSupplyRequestTypeForLocationId(locationId).getCode());
            this.applyPartialDispenseOutSplits(partialCmd, allocated.get());
            traceNumberRecordOrchestrator.recordFromDispenseLine(partialCmd);
            return;
        }
        // 全部已建档：盖不住硬拦汇总核发
        if (!traceNumberQueryService.isRemainingSplitSufficientForDispenseOut(
            masterCodes, quantity, unitCode, unitConversionSource)) {
            throw new BusinessException(
                ErrorCodeConstants.TRACE_NUMBER_NOT_IN_HOSPITAL,
                "追溯码剩余不足以覆盖本次汇总核发量，请重新扫码或减少发药量"
            );
        }
        RecordTraceFromDispenseLineSpec cmd = new RecordTraceFromDispenseLineSpec();
        cmd.setOperatorId(operatorId);
        cmd.setOperationType(TraceNumberRecordOperationType.MEDICATION_DISPENSE_OUT.getCode());
        cmd.setRecordCategoryEnum(TraceRecordCategory.HOSPITAL_IO.getCode());
        cmd.setRecordDirectionEnum(TraceDirection.OUT.getCode());
        cmd.setBusNo(summaryNo);
        cmd.setItemTable(itemTable);
        cmd.setItemId(itemId);
        cmd.setLotNumber(lotNumber);
        // 写侧只落已建档码，未建档码不进主表流水
        cmd.setTraceNos(String.join(",", masterCodes));
        cmd.setUnitCode(unitCode);
        cmd.setQuantity(quantity);
        cmd.setUnitConversionSource(unitConversionSource);
        cmd.setLocationId(locationId);
        cmd.setLocationTypeEnum(
            locationQueryService.requireSupplyRequestTypeForLocationId(locationId).getCode());
        traceNumberRecordOrchestrator.recordFromDispenseLine(cmd);
    }

    /**
     * 混合行写 OUT：有主档码按剩余先出分摊，实扣 = min(发药拆零需求, 已建档剩余合计)。
     *
     * <p>调用前提：本次扫码已含未建档码，且 {@code masterCodes} 非空。
     * 无发药数 / 发药数非正 → 不扣主档；有主档但剩余均为 0 → 不写流水、不抛错。</p>
     *
     * @param dispense     发放行
     * @param operatorId   操作人
     * @param product      药品投影（可空）
     * @param masterCodes  已建档码（非空）
     */
    private void recordDispenseOutMasterCodesUpToRemaining(
        MedicationDispense dispense,
        Long operatorId,
        ProductDefinitionDisplayDto product,
        List<String> masterCodes
    ) {
        BigDecimal businessQty = dispense.getQuantity();
        // 行数量优先 quantity，空则回退 dispenseQuantity
        if (businessQty == null) {
            businessQty = dispense.getDispenseQuantity();
        }
        // 无发药数：禁止无脑扣主档
        if (businessQty == null || businessQty.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        MedicationProductUnitConversionSource conversionSource = null;
        // 有药品投影时装配换算源
        if (product != null) {
            conversionSource = ProductDefinitionDisplaySupport.toUnitConversionSource(product);
        }
        // 分摊内核已按 min(发药拆零需求, 各码剩余) 封顶，不会超过本次发药量
        Optional<List<TraceNumberQueryService.DispenseOutPerCodeSplit>> allocated =
            traceNumberQueryService.allocateRemainingFirstSplitUpToRemainingForDispenseOut(
                masterCodes, businessQty, dispense.getUnitCode(), conversionSource);
        // 发药数无法换算或主档无可扣剩余：不写流水、不挡发药
        if (allocated.isEmpty()) {
            return;
        }
        RecordTraceFromDispenseLineSpec cmd = this.buildDispenseLineCommand(
            dispense,
            operatorId,
            TraceNumberRecordOperationType.MEDICATION_DISPENSE_OUT.getCode(),
            TraceDirection.OUT.getCode(),
            product,
            masterCodes
        );
        this.applyPartialDispenseOutSplits(cmd, allocated.get());
        traceNumberRecordOrchestrator.recordFromDispenseLine(cmd);
    }

    /**
     * 把剩余先出分摊结果落到发药写命令（显式每码拆零，禁止再按整行量重摊）。
     *
     * @param cmd       发药写命令
     * @param allocated 每码实扣拆零（须非空）
     */
    private void applyPartialDispenseOutSplits(
        RecordTraceFromDispenseLineSpec cmd,
        List<TraceNumberQueryService.DispenseOutPerCodeSplit> allocated
    ) {
        List<ExplicitPerCodeSplit> explicit = new ArrayList<>();
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < allocated.size(); i++) {
            TraceNumberQueryService.DispenseOutPerCodeSplit row = allocated.get(i);
            // 空分摊行：跳过
            if (row == null || StringUtils.isEmpty(row.getTraceNo())) {
                continue;
            }
            ExplicitPerCodeSplit split = new ExplicitPerCodeSplit();
            split.setTraceNo(row.getTraceNo());
            split.setSplitQuantity(row.getSplitQuantity());
            explicit.add(split);
            // 拼写侧码串（与显式每码一致）
            if (joined.length() > 0) {
                joined.append(',');
            }
            joined.append(row.getTraceNo());
        }
        cmd.setTraceNos(joined.toString());
        cmd.setExplicitPerCodeSplits(explicit);
    }

    /**
     * 发药 OUT 覆盖是否充足（已建档码剩余合计盖住本次拆零）。
     *
     * <p>只按传入的<strong>已建档码</strong>算覆盖；仅用于「码全部已建档」路径的硬拦判定。
     * 混合行不走本方法。</p>
     *
     * @param masterCodes 本行已建档追溯码（非空）
     * @param dispense    发放行
     * @param product     药品投影
     * @return 可写 OUT 为 true
     */
    private boolean isDispenseOutCoverageSufficient(
        List<String> masterCodes,
        MedicationDispense dispense,
        ProductDefinitionDisplayDto product
    ) {
        // 无已建档码：按未扫处理，不写 OUT
        if (masterCodes == null || masterCodes.isEmpty()) {
            return false;
        }
        // 空行：不写 OUT
        if (dispense == null) {
            return false;
        }
        BigDecimal businessQty = dispense.getQuantity();
        // 行数量优先 quantity，空则回退 dispenseQuantity
        if (businessQty == null) {
            businessQty = dispense.getDispenseQuantity();
        }
        MedicationProductUnitConversionSource conversionSource = null;
        // 有药品投影时装配换算源
        if (product != null) {
            conversionSource = ProductDefinitionDisplaySupport.toUnitConversionSource(product);
        }
        return traceNumberQueryService.isRemainingSplitSufficientForDispenseOut(
            masterCodes,
            businessQty,
            dispense.getUnitCode(),
            conversionSource
        );
    }

    /**
     * 按原发药 OUT 流水构建退药 IN 每码加回量（DD §5.3）。
     *
     * <p>优先按退药行 {@code bus_no} 取 OUT；若为空（对冲行新单号与原发 MDP 不一致），
     * 再按行上已拷贝的 {@code trace_no} 定位尚未回冲的原发 OUT（只读追溯子表）。</p>
     *
     * @param dispense 退药确认后的发放行
     * @param product  药品投影
     * @return 镜像每码拆零；无 OUT 或退量为 0 时为空列表
     */
    private List<ExplicitPerCodeSplit> buildReturnMirrorSplits(
        MedicationDispense dispense,
        ProductDefinitionDisplayDto product
    ) {
        List<TraceNumberRecordQueryModel> outRecords =
            this.resolveDispenseOutRecordsForReturnMirror(dispense);
        // 原发未扫或无法按码回落：无 OUT 流水
        if (outRecords.isEmpty()) {
            return new ArrayList<>();
        }
        BigDecimal returnBusinessQty = dispense.getDispenseQuantity();
        // 退量优先 dispenseQuantity（退药域已写入），空则回退 quantity
        if (returnBusinessQty == null) {
            returnBusinessQty = dispense.getQuantity();
        }
        // 退量为空或非正：无可加回量
        if (returnBusinessQty == null || returnBusinessQty.compareTo(BigDecimal.ZERO) <= 0) {
            return new ArrayList<>();
        }
        MedicationProductUnitConversionSource conversionSource = null;
        // 有药品投影时装配换算源，供退量落到拆零
        if (product != null) {
            conversionSource = ProductDefinitionDisplaySupport.toUnitConversionSource(product);
        }
        BigDecimal returnSplit;
        // 有换算源：把退药业务量落到拆零；无则尝试直接用 OUT 总量（整单退场景）
        if (conversionSource != null && StringUtils.isNotEmpty(dispense.getUnitCode())) {
            returnSplit = MedicationProductQuantityToSplitUnitConverter.medicationQuantityToSplitUnit(
                conversionSource,
                dispense.getUnitCode(),
                returnBusinessQty
            );
        } else {
            returnSplit = this.sumOutSplitQuantities(outRecords);
        }
        BigDecimal outTotal = this.sumOutSplitQuantities(outRecords);
        // 整单退（退量 ≥ OUT 合计）：每码全额镜像
        if (returnSplit.compareTo(outTotal) >= 0) {
            List<ExplicitPerCodeSplit> full = new ArrayList<>();
            for (TraceNumberRecordQueryModel out : outRecords) {
                ExplicitPerCodeSplit row = new ExplicitPerCodeSplit();
                row.setTraceNo(out.getTraceNo());
                row.setSplitQuantity(out.getSplitQuantity());
                full.add(row);
            }
            return full;
        }
        // 部分退：按 OUT 落库逆序耗尽（后扣的先退回）
        List<TraceNumberRecordQueryModel> reverse = new ArrayList<>(outRecords);
        Collections.reverse(reverse);
        BigDecimal remain = returnSplit;
        List<ExplicitPerCodeSplit> partial = new ArrayList<>();
        for (TraceNumberRecordQueryModel out : reverse) {
            // 退量已耗尽：停止逆序加回
            if (remain.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal outSplit = out.getSplitQuantity();
            // OUT 行拆零为空或非正：不参与镜像
            if (outSplit == null || outSplit.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal take = outSplit;
            // 本码 OUT 超过剩余退量：只加回剩余部分
            if (take.compareTo(remain) > 0) {
                take = remain;
            }
            ExplicitPerCodeSplit row = new ExplicitPerCodeSplit();
            row.setTraceNo(out.getTraceNo());
            row.setSplitQuantity(take);
            partial.add(row);
            remain = remain.subtract(take);
        }
        return partial;
    }

    /**
     * 解析退药镜像所需的原发药 HOSPITAL_IO OUT 流水。
     *
     * <p>先按退药行 {@code bus_no} 查；为空时按已拷贝 {@code trace_no} 回落未回冲原发 OUT
     *（对冲行新单号场景，BR-PHA-038 / BR-IPR-007）。</p>
     *
     * @param dispense 退药发放行
     * @return OUT 读模型；无则空列表
     */
    private List<TraceNumberRecordQueryModel> resolveDispenseOutRecordsForReturnMirror(
        MedicationDispense dispense
    ) {
        // 空行：无镜像源
        if (dispense == null) {
            return new ArrayList<>();
        }
        List<TraceNumberRecordQueryModel> byBusNo =
            traceNumberQueryService.listDispenseHospitalIoOutRecordsByBusNo(dispense.getBusNo());
        // 退药行 bus_no 即原发单号（极少见同号）或历史双写：直接用
        if (!byBusNo.isEmpty()) {
            return byBusNo;
        }
        // 对冲行新 bus_no：按拷贝码定位尚未回冲的原发 OUT
        List<String> codes = traceNumberRecordOrchestrator.splitTraceNos(dispense.getTraceNo());
        // 发药或分配时已经带了码：按这些码找还没退回的 OUT
        if (!codes.isEmpty()) {
            return traceNumberQueryService.listUnreturnedDispenseHospitalIoOutRecordsByTraceNos(codes);
        }
        // 行上没有码：按来源汇总单里同药同批的 OUT，按退药数量回冲
        return this.listUnreturnedSummaryOutForQuantityReturn(dispense);
    }

    /**
     * 待退行没有追溯码时，用来源汇总单上同药同批、尚未退回的 OUT 按数量回冲。
     *
     * @param dispense 退药发放行（须带 summaryNo、药品）
     * @return 可回冲的 OUT；对不上则空列表
     */
    private List<TraceNumberRecordQueryModel> listUnreturnedSummaryOutForQuantityReturn(
        MedicationDispense dispense
    ) {
        // 没有来源汇总单或药品：无法按数量定位原发 OUT
        if (dispense == null || StringUtils.isEmpty(dispense.getSummaryNo()) || dispense.getMedicationId() == null) {
            return new ArrayList<>();
        }
        List<TraceNumberRecordQueryModel> outs =
            traceNumberQueryService.listDispenseHospitalIoOutRecordsByBusNo(dispense.getSummaryNo().trim());
        // 这张汇总单没有出库流水
        if (outs == null || outs.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> candidateCodes = new ArrayList<>();
        for (TraceNumberRecordQueryModel out : outs) {
            // 空流水不参与回冲
            if (out == null || StringUtils.isEmpty(out.getTraceNo())) {
                continue;
            }
            candidateCodes.add(out.getTraceNo().trim());
        }
        // 汇总单流水上没有码
        if (candidateCodes.isEmpty()) {
            return new ArrayList<>();
        }
        List<TraceNumberIdentityQueryModel> identities =
            traceNumberQueryService.batchResolveTraceIdentityByTraceNos(candidateCodes);
        Map<String, TraceNumberIdentityQueryModel> identityByCode = new HashMap<>();
        // 身份反查失败：不能按数量乱扣别的药
        if (identities != null) {
            for (TraceNumberIdentityQueryModel identity : identities) {
                // 缺码的身份行不能用来对药
                if (identity == null || StringUtils.isEmpty(identity.getTraceNo())) {
                    continue;
                }
                identityByCode.put(identity.getTraceNo().trim(), identity);
            }
        }
        String wantLot = null;
        if (!StringUtils.isEmpty(dispense.getLotNumber())) {
            wantLot = dispense.getLotNumber().trim();
        }
        List<String> matchedCodes = new ArrayList<>();
        for (TraceNumberRecordQueryModel out : outs) {
            // 空流水不参与按数量回冲
            if (out == null || StringUtils.isEmpty(out.getTraceNo())) {
                continue;
            }
            String code = out.getTraceNo().trim();
            TraceNumberIdentityQueryModel identity = identityByCode.get(code);
            // 主档身份不可用：禁止拿这个码按数量回冲
            if (identity == null
                || !TraceIdentityResolveStatus.OK.getCode().equals(identity.getResolveStatusEnum())) {
                continue;
            }
            // 不是药品主档：跳过
            if (!TableNameConstants.MED_MEDICATION_DEFINITION.equals(identity.getItemTable())) {
                continue;
            }
            // 不是这味药的出库：跳过
            if (identity.getItemId() == null || !dispense.getMedicationId().equals(identity.getItemId())) {
                continue;
            }
            // 批号对不上：不拿别的批回冲
            if (wantLot != null && !StringUtils.isEmpty(out.getLotNumber()) && !wantLot.equals(out.getLotNumber().trim())) {
                continue;
            }
            matchedCodes.add(code);
        }
        // 同药同批没有可回冲的码
        if (matchedCodes.isEmpty()) {
            return new ArrayList<>();
        }
        return traceNumberQueryService.listUnreturnedDispenseHospitalIoOutRecordsByTraceNos(matchedCodes);
    }

    /**
     * 汇总 OUT 流水拆零量。
     *
     * @param outRecords OUT 读模型
     * @return 合计；空为 0
     */
    private BigDecimal sumOutSplitQuantities(List<TraceNumberRecordQueryModel> outRecords) {
        BigDecimal sum = BigDecimal.ZERO;
        for (TraceNumberRecordQueryModel out : outRecords) {
            // 空行或拆零缺失：不计入 OUT 合计
            if (out == null || out.getSplitQuantity() == null) {
                continue;
            }
            sum = sum.add(out.getSplitQuantity());
        }
        return sum;
    }

    /**
     * 构建发药/退药写命令。
     *
     * <p>追溯单位优先取<strong>本次实际写入的首码</strong>主档 {@code traceUnitCode}，
     * 避免一律用目录包装单位覆盖已贴箱/盒码；未建档码已被调用方剔除，不会在此取错锚点。</p>
     *
     * @param dispense      发放行
     * @param operatorId    操作人
     * @param operationType 操作类型
     * @param flowDirection 方向
     * @param product       药品投影
     * @param writeCodes    本次真正写主表的追溯码（已剔除未建档码）
     * @return 写编排命令
     */
    private RecordTraceFromDispenseLineSpec buildDispenseLineCommand(
        MedicationDispense dispense,
        Long operatorId,
        String operationType,
        String flowDirection,
        ProductDefinitionDisplayDto product,
        List<String> writeCodes
    ) {
        RecordTraceFromDispenseLineSpec cmd = new RecordTraceFromDispenseLineSpec();
        cmd.setOperatorId(operatorId);
        cmd.setOperationType(operationType);
        cmd.setRecordCategoryEnum(TraceRecordCategory.HOSPITAL_IO.getCode());
        cmd.setRecordDirectionEnum(flowDirection);
        cmd.setBusNo(dispense.getBusNo());
        cmd.setItemTable(TableNameConstants.MED_MEDICATION_DEFINITION);
        cmd.setItemId(dispense.getMedicationId());
        cmd.setLotNumber(dispense.getLotNumber());
        // 写侧只落本次实际写主表的码（未建档码已在调用方剔除）
        cmd.setTraceNos(String.join(",", writeCodes));
        cmd.setUnitCode(dispense.getUnitCode());
        BigDecimal businessQty = dispense.getQuantity();
        // 行数量优先 quantity，空则回退 dispenseQuantity
        if (businessQty == null) {
            businessQty = dispense.getDispenseQuantity();
        }
        cmd.setQuantity(businessQty);
        // 追溯单位+比例：首写码主档优先（比例快照保证药典变更不漂移）
        String resolvedTraceUnit = null;
        BigDecimal resolvedTraceRatio = null;
        // 有写侧码时查首码主档单位与快照比
        if (writeCodes != null && !writeCodes.isEmpty()) {
            Optional<String> fromMaster = traceNumberQueryService.findTraceUnitCodeByTraceNo(writeCodes.get(0));
            if (fromMaster.isPresent()) {
                resolvedTraceUnit = fromMaster.get();
            }
            Optional<BigDecimal> ratioFromMaster =
                traceNumberQueryService.findTraceUnitRatioByTraceNo(writeCodes.get(0));
            if (ratioFromMaster.isPresent()) {
                resolvedTraceRatio = ratioFromMaster.get();
            }
        }
        // 主档命中则写入；否则回退药典追溯贴码单位（禁止再用销售包装顶替）
        if (resolvedTraceUnit != null) {
            cmd.setTraceUnitCode(resolvedTraceUnit);
        } else if (product != null && StringUtils.isNotEmpty(product.getTraceUnitCode())) {
            cmd.setTraceUnitCode(product.getTraceUnitCode().trim());
        }
        // 换算源：有药品投影时装配，并用主档快照覆盖追溯槽
        if (product != null) {
            MedicationProductUnitConversionSource conversionSource =
                ProductDefinitionDisplaySupport.toUnitConversionSource(product);
            if (resolvedTraceUnit != null && resolvedTraceRatio != null) {
                conversionSource.setTraceUnitCode(resolvedTraceUnit);
                conversionSource.setTraceUnitRatio(resolvedTraceRatio);
            }
            cmd.setUnitConversionSource(conversionSource);
        }
        cmd.setLocationId(dispense.getLocationId());
        cmd.setLocationTypeEnum(
            locationQueryService.requireSupplyRequestTypeForLocationId(dispense.getLocationId()).getCode());
        return cmd;
    }
}
