/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.settle.support;

import static com.zxplat.framework.core.application.util.StringUtils.trimToEmpty;

import com.zxplat.application.inpatient.financial.settle.support.dto.InpatientSettleCategorySummaryDto;
import com.zxplat.application.inpatient.financial.settle.support.dto.InpatientSettleChargeLineDto;
import com.zxplat.application.inpatient.financial.settle.support.dto.SettledPaymentBriefDto;
import com.zxplat.application.shared.product.ProductDefinitionCatalogUnitBandsAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionCatalogUnitBandDto;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.support.ChargeItemOffsetChainSupport;
import com.zxplat.domain.administration.encounter.queries.model.EncounterDetailQueryModel;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentRecDetailQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentReconciliationQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentStaticSnapshotQueryModel;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.share.constants.InpatientSettleConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.enums.EncounterStatus;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.enums.PaymentChannel;
import com.zxplat.domain.share.enums.PaymentKind;
import com.zxplat.domain.share.enums.PaymentStatus;
import com.zxplat.domain.share.enums.PaymentType;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.share.utils.InpatientEncounterStatusDisplayUtil;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 住院结算读路径 DTO 装配（IF-IP-STL-03/04/07；AS-IP-FIN-004 IF-IP-STL-07 历史 NET 增量）。
 */
@Component
public class InpatientSettleReadAssembler {

    /**
     * 住院待结算 chargeItem 查询命令（排除挂号锚点、默认 PENDING_SETTLEMENT）。
     *
     * <p>不按 occurrence 业务日截断：次日/预约已落账的待结行仍须进结算勾选与医保上传。
     * 费用明细页的日窗过滤由护士站 {@code InpatientNurseStationCostDetailLoader} 按客户可见轴处理；
     * 完整预结算前端复用该查询，本命令仅作结算台旁路全量待结。</p>
     *
     * @param query         费用读查询
     * @param admissionDate 入院日（保留入参兼容；本方法不再写入业务日窗）
     * @return ChargeItem QS 查询命令
     */
    public ChargeItemQueryCommand toChargeItemQueryCommand(InpatientSettleChargesQuery query, LocalDate admissionDate) {
        ChargeItemQueryCommand command = new ChargeItemQueryCommand();
        if (query == null) {
            return command;
        }
        // Pre：按就诊拉全量待结状态行；不写 businessDate（admissionDate 仅兼容签名，不截断次日待结）
        command.setEncounterId(query.getEncounterId());
        List<String> statusIn = new ArrayList<>();
        statusIn.add(ChargeItemStatus.PENDING_SETTLEMENT.getCode());
        command.setStatusEnumIn(statusIn);
        command.setExcludedServiceTable(TableNameConstants.ADM_HEALTHCARE_SERVICE);
        command.setExcludeSupersededSettledLines(true);
        return command;
    }

    /**
     * chargeItem 实体列表 → 结算明细 DTO（挂接产品读模型与默认勾选态）。
     *
     * @param chargeItems      待结算收费明细
     * @param productByKey     复合键 → 产品读模型
     * @param defaultSelected  是否默认勾选
     * @return 明细 DTO 列表
     */
    public List<InpatientSettleChargeLineDto> toInpatientSettleChargeLineDtoList(
        List<ChargeItem> chargeItems,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        boolean defaultSelected) {
        List<InpatientSettleChargeLineDto> lines = new ArrayList<>();
        if (chargeItems == null) {
            return lines;
        }
        for (ChargeItem chargeItem : chargeItems) {
            if (chargeItem == null) {
                continue;
            }
            // 子项账单不入院内待结勾选清单（父行展示；子行随父结算/医保展开）
            if (chargeItem.getParentId() != null) {
                continue;
            }
            InpatientSettleChargeLineDto dto = new InpatientSettleChargeLineDto();
            dto.setChargeItemId(chargeItem.getId());
            dto.setUnitPrice(chargeItem.getUnitPrice());
            dto.setQuantityValue(chargeItem.getQuantityValue());
            dto.setLineAmount(chargeItem.getTotalPrice());
            dto.setStatusEnum(chargeItem.getStatusEnum());
            ChargeItemStatus status = EnumUtil.fromCode(ChargeItemStatus.class, chargeItem.getStatusEnum());
            if (status != null) {
                dto.setStatusEnumText(status.getDisplay());
            }
            dto.setOccurrenceTime(chargeItem.getOccurrenceTime());
            // Asm：冲销留痕负向行标记 + 来源口语「冲销」（取消执行已核发正负成对，BR-IP-STL-024）
            boolean offsetLine = ChargeItemOffsetChainSupport.isOffsetChargeLine(chargeItem);
            dto.setOffsetChargeLine(offsetLine);
            if (offsetLine) {
                dto.setSourceText(InpatientSettleConstants.CHARGE_LINE_OFFSET_SOURCE_DISPLAY);
            } else {
                GenerateSource source = EnumUtil.fromCode(GenerateSource.class, chargeItem.getGenerateSourceEnum());
                if (source != null) {
                    dto.setSourceText(source.getDisplay());
                }
            }
            ProductDefinitionDisplayDto product = null;
            if (productByKey != null && chargeItem.getProductTable() != null && chargeItem.getProductId() != null) {
                String key = ProductDefinitionKeyUtil.buildCompositeKey(
                    chargeItem.getProductTable(), chargeItem.getProductId());
                product = productByKey.get(key);
            }
            if (product != null) {
                dto.setItemName(product.getProductName());
                dto.setSpecText(product.getTotalVolume());
                dto.setCategoryCode(product.getCategoryCode());
                dto.setCategoryDisplay(product.getCategoryCodeDictText());
                // Asm：医保属性（甲/乙/丙）取产品目录 chrgitmLv，供费用明细清单展示
                dto.setChrgitmLv(product.getChrgitmLv());
                dto.setChrgitmLvText(product.getChrgitmLvText());
            }
            // Asm：数量单位输出中文展示名（对齐门诊收银 / 护士费用明细，避免 bottle/branch）
            dto.setQuantityUnit(this.resolveQuantityUnitDisplay(chargeItem.getQuantityUnit(), product));
            dto.setSelected(defaultSelected);
            lines.add(dto);
        }
        return lines;
    }

    /**
     * 将账单单位码解析为中文展示名。
     *
     * <p>优先目录入站单位槽 unitName，其次产品各槽字典文案；诊疗无匹配时回落主单位名。</p>
     *
     * @param quantityUnit 持久化单位码
     * @param product      产品展示 DTO
     * @return 展示单位；无匹配时回落原码
     */
    private String resolveQuantityUnitDisplay(String quantityUnit, ProductDefinitionDisplayDto product) {
        if (product == null) {
            return quantityUnit;
        }
        if (StringUtils.isNotEmpty(quantityUnit)) {
            List<ProductDefinitionCatalogUnitBandDto> bands =
                ProductDefinitionCatalogUnitBandsAssembler.buildInboundSelectionBands(product);
            String normalized = quantityUnit.trim();
            for (ProductDefinitionCatalogUnitBandDto band : bands) {
                if (band == null || StringUtils.isEmpty(band.getUnitCode())) {
                    continue;
                }
                if (normalized.equalsIgnoreCase(band.getUnitCode().trim())) {
                    if (StringUtils.isNotEmpty(band.getUnitName())) {
                        return band.getUnitName();
                    }
                }
            }
            String fromProductSlots =
                ProductDefinitionCatalogUnitBandsAssembler.resolveUnitDisplayNameFromProduct(product, normalized);
            if (StringUtils.isNotEmpty(fromProductSlots)) {
                return fromProductSlots;
            }
        }
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(product.getProductTableName())) {
            String primaryName =
                ProductDefinitionCatalogUnitBandsAssembler.resolveCatalogPrimaryUnitName(product);
            if (StringUtils.isNotEmpty(primaryName)) {
                return primaryName;
            }
        }
        return quantityUnit;
    }

    /**
     * 明细行按 categoryCode 聚合为大类汇总（无法解析类目时归入 {@code _UNKNOWN}）。
     *
     * @param lines 明细 DTO 列表
     * @return 大类汇总列表（LinkedHashMap 保序）
     */
    public List<InpatientSettleCategorySummaryDto> toInpatientSettleCategorySummaryDtoList(
        List<InpatientSettleChargeLineDto> lines) {
        Map<String, InpatientSettleCategorySummaryDto> accumulator = new LinkedHashMap<>();
        if (lines == null) {
            return new ArrayList<>();
        }
        for (InpatientSettleChargeLineDto line : lines) {
            if (line == null) {
                continue;
            }
            String categoryCode = line.getCategoryCode();
            // 产品类目缺失时单独成组，避免 null key
            if (StringUtils.isEmpty(categoryCode)) {
                categoryCode = "_UNKNOWN";
            }
            InpatientSettleCategorySummaryDto summary = accumulator.get(categoryCode);
            if (summary == null) {
                summary = new InpatientSettleCategorySummaryDto();
                summary.setCategoryCode(categoryCode);
                summary.setCategoryDisplay(line.getCategoryDisplay());
                summary.setAmount(BigDecimal.ZERO);
                summary.setLineCount(0);
                accumulator.put(categoryCode, summary);
            }
            BigDecimal lineAmount = line.getLineAmount();
            if (lineAmount == null) {
                lineAmount = BigDecimal.ZERO;
            }
            summary.setAmount(summary.getAmount().add(lineAmount));
            summary.setLineCount(summary.getLineCount() + 1);
        }
        return new ArrayList<>(accumulator.values());
    }

    /**
     * IF-IP-STL-07：支付主单 {@code tendered}/{@code display} 口径为个人现金应付 P（含自费户行并入后的患者自付）。
     *
     * <p>费用票面合计（明细/大类）须另取收费项合计，禁止把本方法返回值当住院总费用去对齐明细。</p>
     *
     * @param payment 当前展示支付读模型
     * @return 结算刻度个人现金应付；payment 为空时 0
     */
    public BigDecimal resolvePaymentBatchTotal(PaymentReconciliationQueryModel payment) {
        if (payment == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal tendered = payment.getTenderedAmount();
        if (tendered != null && tendered.compareTo(BigDecimal.ZERO) > 0) {
            return MonetaryAmountSupport.scaleSettle(tendered);
        }
        return MonetaryAmountSupport.scaleSettle(payment.getDisplayAmount());
    }

    /**
     * IF-IP-STL-07：反结后 charge_item 现价可能漂移，将明细行金额按费用票面合计对齐（只读展示）。
     *
     * <p>{@code feeFaceTotal} 须为收费项合计（含自费户行），禁止传入个人现金 P。</p>
     *
     * @param lines         payment.charge_item_ids 挂载的明细行
     * @param feeFaceTotal  费用票面合计
     */
    public void alignChargeLineAmountsToPaymentMaster(
        List<InpatientSettleChargeLineDto> lines,
        BigDecimal feeFaceTotal) {
        if (lines == null || lines.isEmpty() || feeFaceTotal == null) {
            return;
        }
        BigDecimal master = MonetaryAmountSupport.scaleSettle(feeFaceTotal);
        if (master.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        List<BigDecimal> weights = new ArrayList<>();
        for (InpatientSettleChargeLineDto line : lines) {
            if (line == null) {
                weights.add(BigDecimal.ZERO);
                continue;
            }
            weights.add(MonetaryAmountSupport.nullToZero(line.getLineAmount()));
        }
        BigDecimal weightSum = MonetaryAmountSupport.sumThenSettle(weights);
        if (MonetaryAmountSupport.equalsAtSettleScale(weightSum, master)) {
            return;
        }
        if (weightSum.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        BigDecimal allocatedSettle = BigDecimal.ZERO;
        int lastIndex = lines.size() - 1;
        for (int index = 0; index < lines.size(); index++) {
            InpatientSettleChargeLineDto line = lines.get(index);
            if (line == null) {
                continue;
            }
            BigDecimal aligned;
            if (index == lastIndex) {
                aligned = master.subtract(allocatedSettle);
            } else {
                aligned = MonetaryAmountSupport.proportionAtCalcScale(
                    line.getLineAmount(),
                    master,
                    weightSum);
                aligned = MonetaryAmountSupport.scaleSettle(aligned);
                allocatedSettle = allocatedSettle.add(aligned);
            }
            line.setLineAmount(aligned);
        }
    }

    /**
     * IF-IP-STL-07：优先用 payment {@code fin_payment_rec_static} 快照组装大类汇总。
     *
     * @param staticRows payment 统计快照行
     * @return 大类汇总；staticRows 为空时返回空列表
     */
    public List<InpatientSettleCategorySummaryDto> toInpatientSettleCategorySummaryFromPaymentStatic(
        List<PaymentStaticSnapshotQueryModel> staticRows) {
        List<InpatientSettleCategorySummaryDto> categories = new ArrayList<>();
        if (staticRows == null) {
            return categories;
        }
        for (PaymentStaticSnapshotQueryModel staticRow : staticRows) {
            if (staticRow == null) {
                continue;
            }
            InpatientSettleCategorySummaryDto summary = new InpatientSettleCategorySummaryDto();
            summary.setCategoryCode(staticRow.getTypeCode());
            summary.setCategoryDisplay(staticRow.getTypeName());
            summary.setAmount(MonetaryAmountSupport.scaleSettle(staticRow.getAmount()));
            summary.setLineCount(this.countChargeItemIds(staticRow.getChargeItemIds()));
            categories.add(summary);
        }
        return categories;
    }

    /**
     * 统计逗号分隔 chargeItemIds 中非空片段个数。
     *
     * @param chargeItemIds 逗号分隔串
     * @return 有效 id 个数
     */
    private int countChargeItemIds(String chargeItemIds) {
        if (StringUtils.isEmpty(chargeItemIds)) {
            return 0;
        }
        int count = 0;
        String[] parts = chargeItemIds.split(",");
        for (String part : parts) {
            if (!StringUtils.isEmpty(part)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 住院结算摘要读结果装配（患者/床位/账户余额提示字段）。
     *
     * @param contextRow      住院就诊上下文
     * @param pendingTotal    待结算总额
     * @param selectedTotal   勾选合计
     * @param prepayNet       预交金净余额
     * @param balanceHint     余额提示
     * @param displayBalance  展示可用余额
     * @return 摘要读结果
     */
    public InpatientSettleSummaryResult toInpatientSettleSummaryResult(
        InpatientEncounterContextQueryModel contextRow,
        BigDecimal pendingTotal,
        BigDecimal selectedTotal,
        BigDecimal prepayNet,
        BigDecimal balanceHint,
        BigDecimal displayBalance) {
        InpatientSettleSummaryResult result = new InpatientSettleSummaryResult();
        if (contextRow != null) {
            result.setEncounterId(contextRow.getEncounterId());
            result.setPatientId(contextRow.getPatientId());
            result.setEncounterBusNo(contextRow.getEncounterBusNo());
            result.setPatientName(contextRow.getPatientName());
            result.setOrganizationName(contextRow.getOrganizationName());
            result.setWardName(contextRow.getWardName());
            result.setBedName(contextRow.getBedName());
            result.setStatusEnum(contextRow.getStatusEnum());
            String statusText = contextRow.getStatusEnumText();
            if (StringUtils.isEmpty(statusText)) {
                statusText = InpatientEncounterStatusDisplayUtil.resolveDisplayTextForReadModel(
                    contextRow.getStatusEnum(),
                    contextRow.getTransferOrgId(),
                    contextRow.getDischargeTypeEnum());
            }
            result.setStatusEnumText(statusText);
        }
        result.setPendingSettlementTotal(pendingTotal);
        result.setPrepayNetBalance(prepayNet);
        result.setSelectedTotal(selectedTotal);
        result.setBalanceHint(balanceHint);
        result.setDisplayAccountBalance(displayBalance);
        return result;
    }

    /**
     * 住院待结算费用读结果装配（detail/summary 双模式）。
     *
     * @param encounterId       就诊主键
     * @param mode              presentationMode
     * @param lines             明细行（summary 模式可为 null）
     * @param categories        大类汇总（detail 模式可为 null）
     * @param total             待结算总额
     * @param defaultSelectAll  是否默认全选
     * @return 费用读结果
     */
    public InpatientSettleChargesResult toInpatientSettleChargesResult(
        Long encounterId,
        String mode,
        List<InpatientSettleChargeLineDto> lines,
        List<InpatientSettleCategorySummaryDto> categories,
        BigDecimal total,
        boolean defaultSelectAll) {
        InpatientSettleChargesResult result = new InpatientSettleChargesResult();
        result.setEncounterId(encounterId);
        result.setPresentationMode(mode);
        result.setLines(lines);
        result.setCategories(categories);
        result.setPendingSettlementTotal(total);
        result.setDefaultSelectAll(defaultSelectAll);
        return result;
    }

    /**
     * 住院结算/反结历史 + 渠道展示 → 摘要 DTO（含 signedAmount、reverseEnabled、冲抵 O / 渠道 C）。
     *
     * @param payments                          同就诊 INPATIENT_CLINIC 流水（SUCCESS/REFUNDED）
     * @param payMethodTexts                    paymentId → 渠道展示
     * @param detailsByPaymentId                paymentId → 明细（回填 O/C；可空）
     * @param encounter                         就诊快照（DISCHARGED 门禁）
     * @param paymentReconciliationQueryService 支付读侧（逆向关联判定）
     * @return 历史摘要行；payments 为 null 时返回空列表
     */
    public List<SettledPaymentBriefDto> toSettledPaymentBriefDtoList(
        List<PaymentReconciliationQueryModel> payments,
        Map<Long, String> payMethodTexts,
        Map<Long, List<PaymentRecDetailQueryModel>> detailsByPaymentId,
        EncounterDetailQueryModel encounter,
        PaymentReconciliationQueryService paymentReconciliationQueryService) {
        List<SettledPaymentBriefDto> rows = new ArrayList<>();
        if (payments == null) {
            return rows;
        }
        // Pre：就诊态用于已清床患者禁止收银台反结（BR-IP-RVS-008）。
        String encounterStatusCode = null;
        if (encounter != null) {
            encounterStatusCode = encounter.getStatusEnum();
        }
        // Asm：逐条投影 FORWARD/REVERSE、带符号金额与可反结门禁。
        for (PaymentReconciliationQueryModel payment : payments) {
            if (payment == null) {
                continue;
            }
            SettledPaymentBriefDto dto = new SettledPaymentBriefDto();
            dto.setPaymentId(payment.getId());
            dto.setPaymentNo(payment.getPaymentNo());
            dto.setSettleTime(payment.getBillDate());
            // Pre：本批合计优先 tendered/display（新口径=个人现金 P）
            dto.setReceivableTotal(this.resolvePaymentBatchTotal(payment));
            if (payment.getId() != null && payMethodTexts != null) {
                dto.setPayMethodText(payMethodTexts.get(payment.getId()));
            }
            boolean reverseRecord = payment.getRelationId() != null;
            if (reverseRecord) {
                // 逆向反结单：历史条类型 REVERSE，signedAmount 取负
                dto.setRecordType(InpatientSettleConstants.SETTLED_PAYMENT_RECORD_TYPE_REVERSE);
            } else {
                dto.setRecordType(InpatientSettleConstants.SETTLED_PAYMENT_RECORD_TYPE_FORWARD);
            }
            String statusCode = null;
            if (payment.getStatusEnum() != null) {
                statusCode = payment.getStatusEnum().getCode();
            }
            dto.setStatusEnum(statusCode);
            dto.setRelationId(payment.getRelationId());
            BigDecimal displayAmount = payment.getDisplayAmount();
            if (displayAmount == null) {
                displayAmount = BigDecimal.ZERO;
            }
            // Asm：结算金额认 P；有冲抵时渠道实收 C 单独字段，禁止用 C 冒充整单 P
            dto.setPersonalCashPayable(MonetaryAmountSupport.scaleSettle(displayAmount));
            if (reverseRecord) {
                dto.setSignedAmount(displayAmount.abs().negate());
            } else {
                dto.setSignedAmount(displayAmount);
            }
            this.fillDepositOffsetAndChannelPayable(dto, payment.getId(), detailsByPaymentId);
            boolean reverseEnabled = false;
            boolean recallEnabled = false;
            String reverseDisabledReason = null;
            if (reverseRecord) {
                reverseDisabledReason = InpatientSettleConstants.REVERSE_DISABLED_REASON_REVERSE_RECORD;
            } else if (!PaymentStatus.SUCCESS.equals(payment.getStatusEnum())) {
                reverseDisabledReason = InpatientSettleConstants.REVERSE_DISABLED_REASON_NOT_SUCCESS;
            } else if (!PaymentKind.INPATIENT_CLINIC.equals(payment.getKindEnum())) {
                reverseDisabledReason = InpatientSettleConstants.REVERSE_DISABLED_REASON_NOT_SUCCESS;
            } else if (payment.getId() != null
                && paymentReconciliationQueryService != null
                && Boolean.TRUE.equals(
                    paymentReconciliationQueryService.hasRefundByRelationId(payment.getId()).getExists())) {
                // 已有 relation 逆向单：禁止重复反结/召回
                reverseDisabledReason = InpatientSettleConstants.REVERSE_DISABLED_REASON_ALREADY_REVERSED;
            } else if (EncounterStatus.DISCHARGED.getCode().equals(encounterStatusCode)) {
                // 已离院：禁止反结，展示召回（BR-IP-RVS-008 / 召回入口）
                reverseDisabledReason = InpatientSettleConstants.REVERSE_DISABLED_REASON_DISCHARGED;
                recallEnabled = true;
            } else {
                reverseEnabled = true;
            }
            dto.setReverseEnabled(reverseEnabled);
            dto.setReverseDisabledReason(reverseDisabledReason);
            dto.setRecallEnabled(recallEnabled);
            rows.add(dto);
        }
        return rows;
    }

    /**
     * 兼容旧调用：无明细映射时 O/C 置 0。
     *
     * @param payments                          流水
     * @param payMethodTexts                    渠道展示
     * @param encounter                         就诊
     * @param paymentReconciliationQueryService 读侧
     * @return 摘要行
     */
    public List<SettledPaymentBriefDto> toSettledPaymentBriefDtoList(
        List<PaymentReconciliationQueryModel> payments,
        Map<Long, String> payMethodTexts,
        EncounterDetailQueryModel encounter,
        PaymentReconciliationQueryService paymentReconciliationQueryService) {
        return this.toSettledPaymentBriefDtoList(
            payments, payMethodTexts, null, encounter, paymentReconciliationQueryService);
    }

    /**
     * 从支付明细回填冲抵 O 与用户渠道实收 C。
     *
     * @param dto                摘要行
     * @param paymentId          支付主键
     * @param detailsByPaymentId 明细映射；可空
     */
    private void fillDepositOffsetAndChannelPayable(
        SettledPaymentBriefDto dto,
        Long paymentId,
        Map<Long, List<PaymentRecDetailQueryModel>> detailsByPaymentId) {
        BigDecimal offset = BigDecimal.ZERO;
        BigDecimal channel = BigDecimal.ZERO;
        if (paymentId != null && detailsByPaymentId != null) {
            List<PaymentRecDetailQueryModel> details = detailsByPaymentId.get(paymentId);
            if (details != null) {
                for (PaymentRecDetailQueryModel detail : details) {
                    if (detail == null || detail.getAmount() == null) {
                        continue;
                    }
                    String payEnum = detail.getPayEnum();
                    if (PaymentChannel.DEPOSIT_OFFSET.getCode().equals(payEnum)) {
                        offset = offset.add(detail.getAmount());
                        continue;
                    }
                    if (PaymentChannel.INSURANCE_FUND.getCode().equals(payEnum)
                        || PaymentChannel.INSURANCE_ACCT.getCode().equals(payEnum)
                        || PaymentChannel.CASHIER.getCode().equals(payEnum)) {
                        // 基金/个账/内部占位不计入患者渠道实收 C
                        continue;
                    }
                    channel = channel.add(detail.getAmount());
                }
            }
        }
        dto.setDepositOffsetAmount(MonetaryAmountSupport.scaleSettle(offset));
        dto.setChannelPayable(MonetaryAmountSupport.scaleSettle(channel));
    }

    /**
     * 按同 {@code bill_date} 的出院退预交金主单回填各结单摘要的应退额与全额退标记。
     *
     * <p>出院全结多退落 {@code HOSPITAL_DEPOSIT}/{@code UN_PAY}/{@code SUCCESS}，与临床结单共用
     * {@code settleCommand.billDate}；历史列表只纳入 {@code INPATIENT_CLINIC}，须从同就诊全量流水回填，
     * 否则已结页会在冲抵后渠道实收为 0 时误显「无需收退」。</p>
     *
     * @param briefs             IF-IP-STL-07 历史摘要行（已填 O/C/P）
     * @param encounterPayments  同就诊全部支付流水（含预交金收退）
     */
    public void fillPrepayRefundAmounts(
        List<SettledPaymentBriefDto> briefs,
        List<PaymentReconciliationQueryModel> encounterPayments) {
        if (briefs == null || briefs.isEmpty()) {
            return;
        }
        // Pre：同 bill_date 聚合出院退预交金金额（仅成功 UN_PAY）
        Map<LocalDateTime, BigDecimal> refundByBillDate = new HashMap<>();
        if (encounterPayments != null) {
            for (PaymentReconciliationQueryModel payment : encounterPayments) {
                if (payment == null) {
                    continue;
                }
                // 仅成功退预交金主单参与回填；收款/草稿/取消不计入应退
                if (payment.getKindEnum() != PaymentKind.HOSPITAL_DEPOSIT) {
                    continue;
                }
                if (!PaymentType.UN_PAY.getCode().equals(payment.getPaymentEnum())) {
                    continue;
                }
                if (payment.getStatusEnum() != PaymentStatus.SUCCESS) {
                    continue;
                }
                LocalDateTime billDate = payment.getBillDate();
                if (billDate == null) {
                    continue;
                }
                BigDecimal amount = payment.getDisplayAmount();
                if (amount == null) {
                    amount = payment.getTenderedAmount();
                }
                if (amount == null) {
                    continue;
                }
                BigDecimal scaled = MonetaryAmountSupport.scaleSettle(amount.abs());
                BigDecimal previous = refundByBillDate.get(billDate);
                if (previous == null) {
                    refundByBillDate.put(billDate, scaled);
                } else {
                    refundByBillDate.put(billDate, previous.add(scaled));
                }
            }
        }
        // Asm：正向 SUCCESS 结单按 settleTime 对齐应退；逆向/已反结置 0
        for (SettledPaymentBriefDto brief : briefs) {
            if (brief == null) {
                continue;
            }
            if (!InpatientSettleConstants.SETTLED_PAYMENT_RECORD_TYPE_FORWARD.equals(brief.getRecordType())) {
                // 逆向条不展示应退，避免与一正一负符号口径混淆
                brief.setPrepayRefundAmount(MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO));
                brief.setPrepayFullRefund(Boolean.FALSE);
                continue;
            }
            if (!PaymentStatus.SUCCESS.getCode().equals(brief.getStatusEnum())) {
                // 已反结原单不再展示当时多退文案
                brief.setPrepayRefundAmount(MonetaryAmountSupport.scaleSettle(BigDecimal.ZERO));
                brief.setPrepayFullRefund(Boolean.FALSE);
                continue;
            }
            LocalDateTime settleTime = brief.getSettleTime();
            BigDecimal refund = BigDecimal.ZERO;
            if (settleTime != null) {
                BigDecimal matched = refundByBillDate.get(settleTime);
                if (matched != null) {
                    refund = matched;
                }
            }
            brief.setPrepayRefundAmount(MonetaryAmountSupport.scaleSettle(refund));
            // R6：个人应付为 0 且有退现 → 全额退文案
            boolean fullRefund = false;
            BigDecimal personal = brief.getPersonalCashPayable();
            if (personal != null
                && personal.compareTo(BigDecimal.ZERO) == 0
                && refund.compareTo(BigDecimal.ZERO) > 0) {
                fullRefund = true;
            }
            brief.setPrepayFullRefund(fullRefund);
        }
    }

    /**
     * 计算结算历史 signedAmount 代数和。
     *
     * @param payments 已装配摘要行
     * @return 净额；无行时为 0
     */
    public BigDecimal sumNetSettleTotal(List<SettledPaymentBriefDto> payments) {
        BigDecimal net = BigDecimal.ZERO;
        if (payments == null) {
            return net;
        }
        for (SettledPaymentBriefDto row : payments) {
            if (row == null || row.getSignedAmount() == null) {
                continue;
            }
            net = net.add(row.getSignedAmount());
        }
        return net;
    }

    /**
     * 已结算单查阅读结果装配（含 netSettleTotal 代数和）。
     *
     * @param encounterId     就诊 ID
     * @param payments        历史摘要行
     * @param activePaymentId 当前展示支付 ID
     * @param settleTime      当前单结算时间
     * @param operatorName    操作员展示名
     * @param receivableTotal 当前单应收合计
     * @param payMethodText   当前单支付方式展示
     * @param lines           费用明细快照
     * @param categories      大类汇总快照
     * @return 查阅读结果
     */
    public SettledInpatientPaymentViewResult toSettledInpatientPaymentViewResult(
        Long encounterId,
        List<SettledPaymentBriefDto> payments,
        Long activePaymentId,
        LocalDateTime settleTime,
        String operatorName,
        BigDecimal receivableTotal,
        String payMethodText,
        List<InpatientSettleChargeLineDto> lines,
        List<InpatientSettleCategorySummaryDto> categories) {
        SettledInpatientPaymentViewResult result = new SettledInpatientPaymentViewResult();
        result.setEncounterId(encounterId);
        result.setPayments(payments);
        result.setActivePaymentId(activePaymentId);
        result.setSettleTime(settleTime);
        result.setOperatorName(operatorName);
        result.setReceivableTotal(receivableTotal);
        result.setPayMethodText(payMethodText);
        result.setLines(lines);
        result.setCategories(categories);
        result.setNetSettleTotal(this.sumNetSettleTotal(payments));
        return result;
    }

    /**
     * 是否 summary 呈现模式。
     *
     * @param mode presentationMode 原文
     * @return true 表示大类汇总模式
     */
    public boolean isSummaryPresentationMode(String mode) {
        return InpatientSettleConstants.PRESENTATION_MODE_SUMMARY.equals(trimToEmpty(mode));
    }
}
