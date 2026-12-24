/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.tracenumber;

import com.zxplat.domain.administration.product.support.ProductDefinitionDisplaySupport;
import com.zxplat.domain.custom.tracenumber.queries.model.TraceNumberIdentityQueryModel;
import com.zxplat.domain.custom.tracenumber.queries.model.TraceNumberRecordQueryModel;
import com.zxplat.domain.custom.tracenumber.service.TraceNumberQueryService;
import com.zxplat.domain.medication.medicationdispense.command.AssignTraceNoToCompletedDispenseCommand;
import com.zxplat.domain.medication.medicationdispense.entity.MedicationDispense;
import com.zxplat.domain.medication.medicationdispense.queries.model.MedicationDispenseSummaryItemQueryModel;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseDomainService;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.MedicationDispenseType;
import com.zxplat.domain.share.enums.TraceIdentityResolveStatus;
import com.zxplat.domain.share.product.MedicationProductUnitConversionSource;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.workflow.inventoryitem.support.MedicationProductQuantityToSplitUnitConverter;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 住院汇总发药后：按门诊同族规则把汇总 OUT 码池归因到患者发放行。
 *
 * <p>分配时点是核发或补扫写完 OUT 的当时。出院办理不再作为分配时点；
 * 清床/结算若仍调用，只补历史上还没写上码的空行。</p>
 *
 * <p>原则与门诊一致：一药一码互斥按量拆；用药单位≠追溯单位时按<strong>汇总核发 OUT 每码实扣余量</strong>
 * 剩余先出盖住（对齐 {@code allocateRemainingFirstSplitForDispenseOut}）。
 * 盖不住则该行留空、不超发码预算（防回流）；不拦清床/结算主流程。
 * 只写 {@code MedicationDispense.trace_no}，不再扣主档（主档已在汇总核发 OUT 扣过）。
 * 同一汇总单里已经写上码的患者行先占住对应拆零预算，避免后一个患者再分到同一段码。
 * 护士站「追溯码分配」页暂时弃用，本 Support 为产品默认归因路径。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InpatientSummaryTraceAutoAssignSupport {

    /** 写路径操作人。 */
    private final CurrentOperatorResolver currentOperatorResolver;

    /** 发放行读侧。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;

    /** 发放行写侧（仅 UPDATE trace_no）。 */
    private final MedicationDispenseDomainService medicationDispenseDomainService;

    /** 汇总 OUT 流水与码身份。 */
    private final TraceNumberQueryService traceNumberQueryService;

    /** 药品目录投影（换算源）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;

    /**
     * 按就诊从汇总码池尽力归因到还没有码的患者发放行。
     *
     * <p>核发、补扫写完 OUT 后立即调用。清床/结算只补历史空行。</p>
     *
     * @param encounterId 就诊主键；空则 no-op
     */
    public void autoAssignFromSummaryPoolBestEffort(Long encounterId) {
        // Gate：无就诊锚点无法定位发放行
        if (encounterId == null) {
            return;
        }
        try {
            // Pre：分配命令须带操作人；未登录则跳过归因，不挡清床
            Long operatorId = currentOperatorResolver.requireOperatorId(
                InpatientNurseStationConstants.EX_IP_TRC_101,
                "请先登录");
            List<MedicationDispense> pendingLines = this.listPendingSummaryDispenseLines(encounterId);
            // 无待归因行：无需写库
            if (pendingLines.isEmpty()) {
                return;
            }
            Map<Long, ProductDefinitionDisplayDto> productByMedId =
                this.loadProductsForLines(pendingLines);
            Map<String, Map<String, BigDecimal>> budgetBySummaryAndCode =
                this.buildOutBudgetsBySummaryNo(pendingLines);
            int assigned = 0;
            // 按发放行主键稳定顺序逐行归因，避免同码预算竞争不可复现
            pendingLines.sort(Comparator.comparing(MedicationDispense::getId, Comparator.nullsLast(Long::compareTo)));
            for (MedicationDispense line : pendingLines) {
                // 空行跳过
                if (line == null || line.getId() == null) {
                    continue;
                }
                String summaryNo = trimToNull(line.getSummaryNo());
                // 非汇总径：不归因
                if (summaryNo == null) {
                    continue;
                }
                Map<String, BigDecimal> budgetByCode = budgetBySummaryAndCode.get(summaryNo);
                // 该汇总单无 OUT 预算：留空，禁止拿发放行瞎挂码（防回流）
                if (budgetByCode == null || budgetByCode.isEmpty()) {
                    continue;
                }
                ProductDefinitionDisplayDto product = productByMedId.get(line.getMedicationId());
                BigDecimal requiredSplit = this.resolveRequiredSplit(line, product);
                // 无法换算需求量：留空，不消耗预算
                if (requiredSplit == null || requiredSplit.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                List<String> codesForLine = this.allocateExclusiveRemainingFirst(
                    budgetByCode,
                    line.getMedicationId(),
                    line.getLotNumber(),
                    requiredSplit);
                // 盖不住：整行留空且不扣预算，宁可不报也不超用码
                if (codesForLine.isEmpty()) {
                    log.warn(
                        "住院汇总码池归因盖不住 encounterId={} dispenseId={} summaryNo={} requiredSplit={}",
                        encounterId,
                        line.getId(),
                        summaryNo,
                        requiredSplit);
                    continue;
                }
                AssignTraceNoToCompletedDispenseCommand command = new AssignTraceNoToCompletedDispenseCommand();
                command.setOperatorId(operatorId);
                command.setEncounterId(encounterId);
                AssignTraceNoToCompletedDispenseCommand.Item item =
                    new AssignTraceNoToCompletedDispenseCommand.Item();
                item.setId(line.getId());
                item.setTraceNo(String.join(GeneralSharedConstants.COMMA, codesForLine));
                List<AssignTraceNoToCompletedDispenseCommand.Item> items = new ArrayList<>();
                items.add(item);
                command.setItems(items);
                // Cmd：仅写患者行 trace_no，供清床合并 3505 读取
                medicationDispenseDomainService.assignTraceNoToCompletedDispense(command);
                assigned = assigned + 1;
            }
            // Asm：有写入时打运维可检索日志
            if (assigned > 0) {
                log.info(
                    "住院汇总码池自动归因 trace encounterId={} assignedLines={}",
                    encounterId,
                    assigned);
            }
        } catch (RuntimeException ex) {
            // Asm：尽力而为——归因失败不阻断清床/结算；禁止为过关而超用码
            log.warn("住院汇总码池自动归因失败 encounterId={}", encounterId, ex);
        }
    }

    /**
     * 列出本就诊待归因的汇总已核发正向行（空 trace、有 summaryNo）。
     *
     * @param encounterId 就诊主键
     * @return 待归因发放行；永不为 null
     */
    private List<MedicationDispense> listPendingSummaryDispenseLines(Long encounterId) {
        List<MedicationDispense> result = new ArrayList<>();
        List<MedicationDispense> all =
            medicationDispenseQueryService.listUndeletedMedicationDispensesByEncounterId(encounterId);
        // 无发放行
        if (all == null || all.isEmpty()) {
            return result;
        }
        for (MedicationDispense row : all) {
            // 空行跳过
            if (row == null) {
                continue;
            }
            // 仅已核发正向行；退药行不归因
            if (!DispenseStatus.COMPLETED.equals(row.getStatusEnum())) {
                continue;
            }
            if (MedicationDispenseType.REFUND.equals(row.getDispenseEnum())) {
                continue;
            }
            // 非汇总径：门诊式住院发药已自带码，不经本路径
            if (trimToNull(row.getSummaryNo()) == null) {
                continue;
            }
            // 已有码：尊重历史/手工，不覆盖（防回流重挂）
            if (StringUtils.isNotEmpty(row.getTraceNo())) {
                continue;
            }
            result.add(row);
        }
        return result;
    }

    /**
     * 批量装载药品目录投影，供操作单位→拆零换算。
     *
     * @param lines 待归因行
     * @return medicationId → 投影；永不为 null
     */
    private Map<Long, ProductDefinitionDisplayDto> loadProductsForLines(List<MedicationDispense> lines) {
        Map<Long, ProductDefinitionDisplayDto> byMedId = new HashMap<>();
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        for (MedicationDispense line : lines) {
            // 无药或已收集：跳过
            if (line == null || line.getMedicationId() == null || !seen.add(line.getMedicationId())) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
            lookup.setProductDefinitionId(line.getMedicationId());
            lookups.add(lookup);
        }
        // 无 lookup：返回空 map
        if (lookups.isEmpty()) {
            return byMedId;
        }
        return this.loadProductsByLookups(lookups);
    }

    /**
     * 按批量 lookup 装载药品投影。
     *
     * @param lookups 药品主键 lookup；空则返回空 map
     * @return medicationId → 投影；永不为 null
     */
    private Map<Long, ProductDefinitionDisplayDto> loadProductsByLookups(
        List<ProductDefinitionBatchLookup> lookups
    ) {
        Map<Long, ProductDefinitionDisplayDto> byMedId = new HashMap<>();
        // 无 lookup：返回空 map
        if (lookups == null || lookups.isEmpty()) {
            return byMedId;
        }
        Map<String, ProductDefinitionDisplayDto> byKey =
            productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
        // 按药品 id 回填
        if (byKey != null) {
            for (ProductDefinitionDisplayDto dto : byKey.values()) {
                // 投影缺主键：跳过
                if (dto == null || dto.getProductDefinitionId() == null) {
                    continue;
                }
                byMedId.put(dto.getProductDefinitionId(), dto);
            }
        }
        return byMedId;
    }

    /**
     * 按汇总单号汇总 HOSPITAL_IO OUT 每码实扣，再扣掉患者行已经写上的量。
     *
     * <p>预算按汇总单共享。不扣已写行时，下一个就诊会把同一段 OUT 再分一遍。</p>
     *
     * @param lines 待归因行（用于收集 summaryNo）
     * @return summaryNo → (traceNo → 剩余可归因拆零预算)
     */
    private Map<String, Map<String, BigDecimal>> buildOutBudgetsBySummaryNo(List<MedicationDispense> lines) {
        Map<String, Map<String, BigDecimal>> bySummary = new LinkedHashMap<>();
        Set<String> summaryNos = new LinkedHashSet<>();
        for (MedicationDispense line : lines) {
            // 收集汇总单号
            if (line != null && trimToNull(line.getSummaryNo()) != null) {
                summaryNos.add(line.getSummaryNo().trim());
            }
        }
        for (String summaryNo : summaryNos) {
            List<TraceNumberRecordQueryModel> outs =
                traceNumberQueryService.listDispenseHospitalIoOutRecordsByBusNo(summaryNo);
            Map<String, BigDecimal> budgetByCode = new LinkedHashMap<>();
            // 无 OUT：该汇总单预算空
            if (outs == null || outs.isEmpty()) {
                bySummary.put(summaryNo, budgetByCode);
                continue;
            }
            for (TraceNumberRecordQueryModel out : outs) {
                // 空流水或无码：跳过
                if (out == null || trimToNull(out.getTraceNo()) == null) {
                    continue;
                }
                String code = out.getTraceNo().trim();
                BigDecimal split = out.getSplitQuantity();
                // 无正拆零实扣：不进预算
                if (split == null || split.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                BigDecimal old = budgetByCode.get(code);
                // 同码多笔 OUT：累加预算
                if (old == null) {
                    budgetByCode.put(code, split);
                } else {
                    budgetByCode.put(code, old.add(split));
                }
            }
            // 已写上码的患者行先占预算，本就诊只分剩余量
            this.reserveSplitsAlreadyWrittenOnPatientLines(summaryNo, budgetByCode);
            bySummary.put(summaryNo, budgetByCode);
        }
        return bySummary;
    }

    /**
     * 把本汇总单已核发、且已经写上追溯码的患者行，按行数量从 OUT 预算里扣掉。
     *
     * <p>摆药按患者单号出库的码不在本汇总 OUT 里，扣不到就跳过，不会动供应行码池。
     * 还没写码的行留给本次归因。</p>
     *
     * @param summaryNo    汇总单号
     * @param budgetByCode 本汇总单可变码预算
     */
    private void reserveSplitsAlreadyWrittenOnPatientLines(
        String summaryNo,
        Map<String, BigDecimal> budgetByCode
    ) {
        // 没有可再分的量：无需占预算
        if (budgetByCode == null || budgetByCode.isEmpty()) {
            return;
        }
        List<MedicationDispenseSummaryItemQueryModel> rows =
            medicationDispenseQueryService.listMedicationDispensesBySummaryNo(summaryNo);
        // 汇总单没有正向发放行
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Map<Long, ProductDefinitionDisplayDto> productByMedId = this.loadProductsForSummaryRows(rows);
        for (MedicationDispenseSummaryItemQueryModel row : rows) {
            // 空行不占预算
            if (row == null) {
                continue;
            }
            // 未核发行还没有发药码
            if (!DispenseStatus.COMPLETED.equals(row.getStatusEnum())) {
                continue;
            }
            // 空码行是本次要归因的对象，不能提前占掉
            if (StringUtils.isEmpty(row.getTraceNo())) {
                continue;
            }
            BigDecimal required = this.resolveRequiredSplit(
                row.getQuantity(),
                row.getUnitCode(),
                productByMedId.get(row.getMedicationId()));
            // 换不出需求量：不占，避免把整码预算误清零
            if (required == null || required.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            List<String> codes = this.splitTraceCodes(row.getTraceNo());
            BigDecimal remain = required;
            for (String code : codes) {
                // 本行需求已占满
                if (remain.compareTo(BigDecimal.ZERO) <= 0) {
                    break;
                }
                BigDecimal budget = budgetByCode.get(code);
                // 码不在本汇总 OUT（摆药按患者单号出库）：不从供应行码池扣
                if (budget == null || budget.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                BigDecimal take = budget;
                // 本码预算大于行上还没占的量：只占剩余需求
                if (take.compareTo(remain) > 0) {
                    take = remain;
                }
                budgetByCode.put(code, budget.subtract(take));
                remain = remain.subtract(take);
            }
        }
    }

    /**
     * 按汇总发放行上的药品主键装载目录投影，供已写行占预算时换算拆零。
     *
     * @param rows 汇总正向发放行
     * @return medicationId → 投影；永不为 null
     */
    private Map<Long, ProductDefinitionDisplayDto> loadProductsForSummaryRows(
        List<MedicationDispenseSummaryItemQueryModel> rows
    ) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        for (MedicationDispenseSummaryItemQueryModel row : rows) {
            // 无药或已收集：跳过
            if (row == null || row.getMedicationId() == null || !seen.add(row.getMedicationId())) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
            lookup.setProductDefinitionId(row.getMedicationId());
            lookups.add(lookup);
        }
        return this.loadProductsByLookups(lookups);
    }

    /**
     * 把追溯码逗号串拆成单码。空槽不参与占预算。
     *
     * @param traceNo 患者行追溯码串
     * @return 非空码；永不为 null
     */
    private List<String> splitTraceCodes(String traceNo) {
        List<String> codes = new ArrayList<>();
        // 空串没有可占的码
        if (StringUtils.isEmpty(traceNo)) {
            return codes;
        }
        String[] parts = traceNo.split(GeneralSharedConstants.COMMA);
        for (String part : parts) {
            String code = trimToNull(part);
            // 空白槽跳过
            if (code != null) {
                codes.add(code);
            }
        }
        return codes;
    }

    /**
     * 计算本发放行所需拆零量（与门诊核发盖住同口径）。
     *
     * @param line    发放行
     * @param product 药品投影；可空
     * @return 拆零需求；无法换算时 null
     */
    private BigDecimal resolveRequiredSplit(
        MedicationDispense line,
        ProductDefinitionDisplayDto product
    ) {
        BigDecimal qty = line.getQuantity();
        // 数量空则回落 dispenseQuantity
        if (qty == null) {
            qty = line.getDispenseQuantity();
        }
        return this.resolveRequiredSplit(qty, line.getUnitCode(), product);
    }

    /**
     * 按数量、单位和药品投影换算本行所需拆零量。
     *
     * @param qty      业务数量
     * @param unitCode 业务单位
     * @param product  药品投影；可空
     * @return 拆零需求；无法换算时 null
     */
    private BigDecimal resolveRequiredSplit(
        BigDecimal qty,
        String unitCode,
        ProductDefinitionDisplayDto product
    ) {
        // 无数量：无法归因
        if (qty == null || qty.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        String normalizedUnit = trimToNull(unitCode);
        // 无单位：无法换算
        if (normalizedUnit == null) {
            return null;
        }
        // 无投影：无法可靠换算
        if (product == null) {
            return null;
        }
        MedicationProductUnitConversionSource source =
            ProductDefinitionDisplaySupport.toUnitConversionSource(product);
        return MedicationProductQuantityToSplitUnitConverter.medicationQuantityToSplitUnit(
            source,
            normalizedUnit,
            qty);
    }

    /**
     * 在汇总 OUT 预算上按门诊剩余先出归因：盖不住返回空且<strong>不改</strong>预算。
     *
     * <p>仅使用主档身份匹配本行药+批的码；超预算不取（防回流）。</p>
     *
     * @param budgetByCode  可变：summary 内码预算（归因成功后扣减）
     * @param medicationId  药品 id
     * @param lotNumber     批号
     * @param requiredSplit 本行拆零需求
     * @return 本行应挂码列表（保序）；盖不住为空列表
     */
    private List<String> allocateExclusiveRemainingFirst(
        Map<String, BigDecimal> budgetByCode,
        Long medicationId,
        String lotNumber,
        BigDecimal requiredSplit
    ) {
        List<String> empty = new ArrayList<>();
        // 无预算或无药：无法归因
        if (budgetByCode == null || budgetByCode.isEmpty() || medicationId == null) {
            return empty;
        }
        String normalizedLot;
        if (lotNumber == null) {
            normalizedLot = "";
        } else {
            normalizedLot = lotNumber.trim();
        }
        List<String> candidateCodes = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : budgetByCode.entrySet()) {
            // 预算非正：不可再分
            if (entry.getValue() == null || entry.getValue().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            candidateCodes.add(entry.getKey());
        }
        // 无正预算码
        if (candidateCodes.isEmpty()) {
            return empty;
        }
        List<TraceNumberIdentityQueryModel> identities =
            traceNumberQueryService.batchResolveTraceIdentityByTraceNos(new ArrayList<>(candidateCodes));
        Map<String, TraceNumberIdentityQueryModel> identityByCode = new HashMap<>();
        if (identities != null) {
            for (TraceNumberIdentityQueryModel identity : identities) {
                // 缺码身份丢弃
                if (identity == null || trimToNull(identity.getTraceNo()) == null) {
                    continue;
                }
                identityByCode.put(identity.getTraceNo().trim(), identity);
            }
        }
        List<CodeBudget> sortable = new ArrayList<>();
        for (String code : candidateCodes) {
            TraceNumberIdentityQueryModel identity = identityByCode.get(code);
            // 主档身份不可用：禁止用该码（防串药回流）
            if (identity == null
                || !TraceIdentityResolveStatus.OK.getCode().equals(identity.getResolveStatusEnum())) {
                continue;
            }
            // 品项须为本期药品表
            if (!TableNameConstants.MED_MEDICATION_DEFINITION.equals(identity.getItemTable())) {
                continue;
            }
            // 药不一致：跳过
            if (!medicationId.equals(identity.getItemId())) {
                continue;
            }
            String identityLot;
            if (identity.getLotNumber() == null) {
                identityLot = "";
            } else {
                identityLot = identity.getLotNumber().trim();
            }
            // 批号不一致：跳过
            if (!normalizedLot.equals(identityLot)) {
                continue;
            }
            BigDecimal budget = budgetByCode.get(code);
            CodeBudget row = new CodeBudget();
            row.traceNo = code;
            row.budget = budget;
            sortable.add(row);
        }
        // 无匹配本药批的码
        if (sortable.isEmpty()) {
            return empty;
        }
        // 剩余少的先分；同分比码串，保证可复现（对齐门诊剩余先出）
        sortable.sort((left, right) -> {
            int byBudget = left.budget.compareTo(right.budget);
            if (byBudget != 0) {
                return byBudget;
            }
            return left.traceNo.compareTo(right.traceNo);
        });
        BigDecimal remain = requiredSplit;
        Map<String, BigDecimal> tentativeTake = new LinkedHashMap<>();
        for (CodeBudget row : sortable) {
            // 已凑满
            if (remain.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal take = row.budget;
            // 本码预算大于待摊：只取待摊
            if (take.compareTo(remain) > 0) {
                take = remain;
            }
            // 无实取：跳过
            if (take.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            tentativeTake.put(row.traceNo, take);
            remain = remain.subtract(take);
        }
        // 盖不住：整行失败，预算不动
        if (remain.compareTo(BigDecimal.ZERO) > 0) {
            return empty;
        }
        // 提交预算扣减
        List<String> assignedCodes = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> takeEntry : tentativeTake.entrySet()) {
            String code = takeEntry.getKey();
            BigDecimal take = takeEntry.getValue();
            BigDecimal left = budgetByCode.get(code).subtract(take);
            // 扣完归零，避免负预算
            if (left.compareTo(BigDecimal.ZERO) < 0) {
                left = BigDecimal.ZERO;
            }
            budgetByCode.put(code, left);
            assignedCodes.add(code);
        }
        return assignedCodes;
    }

    /**
     * 码预算排序用内部结构。
     */
    private static final class CodeBudget {
        /** 追溯码。 */
        private String traceNo;
        /** 可归因拆零预算。 */
        private BigDecimal budget;
    }
}
