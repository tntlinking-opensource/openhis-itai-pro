/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.settle.support;

import com.zxplat.application.shared.financial.PaymentChannelDisplayAssembler;
import com.zxplat.application.shared.inpatient.InpatientAccountBalanceDisplayAssembler;
import com.zxplat.application.shared.inpatient.InpatientAccountBalanceDisplayResult;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.validator.PatientEncounterConsistencyGate;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.financial.inpatientsettle.queries.model.InpatientSettleContextQueryModel;
import com.zxplat.domain.financial.inpatientsettle.service.InpatientSettleContextQueryService;
import com.zxplat.application.inpatient.financial.settle.support.dto.InpatientDepositSettlementPlan;
import com.zxplat.application.inpatient.financial.settle.support.dto.InpatientSettleCategorySummaryDto;
import com.zxplat.application.inpatient.financial.settle.support.dto.InpatientSettleChargeLineDto;
import com.zxplat.application.inpatient.financial.settle.support.dto.SettledPaymentBriefDto;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.administration.account.entity.Account;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.encounter.queries.model.EncounterDetailQueryModel;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentRecDetailQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentReconciliationQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentStaticSnapshotQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.share.constants.InpatientSettleConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.share.enums.EncounterClass;
import com.zxplat.domain.share.enums.EncounterStatus;
import com.zxplat.domain.share.enums.PaymentChannel;
import com.zxplat.domain.share.enums.PaymentKind;
import com.zxplat.domain.share.enums.PaymentStatus;
import com.zxplat.domain.share.enums.PaymentType;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 住院结算读路径（IF-IP-STL-03/04/07），供 AppService 与 report-adapter 共用。
 */
@Component
@RequiredArgsConstructor
public class InpatientSettleReadLoader {

    private final PatientEncounterConsistencyGate patientEncounterConsistencyGate;
    private final EncounterQueryService encounterQueryService;
    private final InpatientSettleContextQueryService inpatientSettleContextQueryService;
    private final ChargeItemQueryService chargeItemQueryService;
    private final AccountQueryService accountQueryService;
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;
    private final PractitionerQueryService practitionerQueryService;
    private final PaymentChannelDisplayAssembler paymentChannelDisplayAssembler;
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    private final InpatientSettleReadAssembler inpatientSettleReadAssembler;
    /** fin_type_code → 展示名（快照 type_name 常空，已结算大类须字典回填）。 */
    private final TerminologyOptionLoader terminologyOptionLoader;

    /** 出院全结预交金轧差（摘要自费预估与写路径同公式）。 */
    private final InpatientDepositSettlementPlanner inpatientDepositSettlementPlanner;

    /**
     * 加载住院结算摘要（IF-IP-STL-03）：待结算合计、勾选合计、账户余额展示。
     *
     * @param query 须含 encounterId、patientId；可选 selectedChargeItemIds
     * @return 摘要读结果
     */
    public InpatientSettleSummaryResult loadInpatientSettleSummary(InpatientSettleSummaryQuery query) {
        // Gate：就诊与患者主键必填
        if (query == null || query.getEncounterId() == null || query.getPatientId() == null) {
            throw new BusinessException(
                InpatientSettleConstants.EX_IP_STL_102,
                "刷新并重新选择患者");
        }
        // Gate：须为在院 IMP 且非 COMPLETED（已结算须切已结算页签）
        EncounterDetailQueryModel encounter = encounterQueryService.mustGetEncounterOfClass(
            query.getEncounterId(),
            EncounterClass.IMP.getCode(),
            InpatientSettleConstants.EX_IP_STL_102,
            "刷新并重新选择患者");
        if (EncounterStatus.COMPLETED.getCode().equals(encounter.getStatusEnum())) {
            throw new BusinessException(
                InpatientSettleConstants.EX_IP_STL_102,
                "该患者已结算，请切换至已结算页签查阅");
        }
        patientEncounterConsistencyGate.requireRequestPatientMatchesEncounter(
            query.getPatientId(),
            encounter.getPatientId(),
            InpatientSettleConstants.EX_IP_STL_102,
            "患者标识与就诊不一致，请刷新并重新选择");
        // Pre：L1 住院结算上下文（就诊展示 + 登记账户 + charge/payment 汇总）
        InpatientSettleContextQueryModel settleContext = inpatientSettleContextQueryService.mustLoadSettleContext(
            query.getEncounterId(),
            query.getPatientId());
        InpatientEncounterContextQueryModel inpatientContext = settleContext.getInpatientContext();
        Account account = settleContext.getRegistrationAccount();
        BigDecimal pendingTotal = settleContext.getPendingSettlementTotal();
        // Pre：待结算总额；有勾选 id 时按勾选子集重算
        BigDecimal selectedTotal = pendingTotal;
        if (query.getSelectedChargeItemIds() != null && !query.getSelectedChargeItemIds().isEmpty()) {
            ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
            loadCmd.setIds(query.getSelectedChargeItemIds());
            List<ChargeItem> selectedItems = chargeItemQueryService.loadChargeItemsByIds(loadCmd);
            selectedTotal = sumChargeItemAmount(selectedItems);
        }
        BigDecimal settledTotal = settleContext.getSettledTotal();
        BigDecimal accountBalance = InpatientAccountBalanceDisplayAssembler.resolveAccountBalance(account);
        BigDecimal balanceHint = MonetaryAmountSupport.scaleDisplay(accountBalance.subtract(selectedTotal));
        InpatientAccountBalanceDisplayResult accountBalanceDisplay =
            InpatientAccountBalanceDisplayAssembler.assemble(
                account,
                pendingTotal,
                settledTotal,
                settleContext.isReversedPendingResettle());
        BigDecimal displayBalance = accountBalanceDisplay.getAvailableBalance();
        // Asm：摘要 DTO + 账户余额展示字段
        InpatientSettleSummaryResult summaryResult = inpatientSettleReadAssembler.toInpatientSettleSummaryResult(
            inpatientContext,
            pendingTotal,
            selectedTotal,
            accountBalance,
            balanceHint,
            displayBalance);
        summaryResult.setAccountBalanceDisplayMode(accountBalanceDisplay.getAccountBalanceDisplayMode());
        summaryResult.setAvailableBalance(accountBalanceDisplay.getAvailableBalance());
        summaryResult.setAccountBalanceSummaryText(accountBalanceDisplay.getAccountBalanceSummaryText());
        summaryResult.setAccountBalanceSubText(accountBalanceDisplay.getAccountBalanceSubText());
        summaryResult.setLowBalanceWarning(accountBalanceDisplay.isLowBalanceWarning());
        // Asm：自费口径预估 P/O/C（医保个人现金以 IF-05 预结算为准，摘要仅给自费预览）
        this.applySelfPayDepositPlanPreviewOnSummary(summaryResult, accountBalance, selectedTotal, query.getEncounterId());
        return summaryResult;
    }

    /**
     * 摘要卡自费轧差预估：P=选中合计，与写路径同一 Planner（含银联粗判）。
     *
     * <p>存在医保挂账账户时不臆造 psnCashPay，P/O/C 留给 IF-05 预结算回填。</p>
     *
     * @param summaryResult   摘要结果
     * @param accountBalance  库内预交金 D
     * @param selectedTotal   选中费用合计（自费 P）
     * @param encounterId     就诊 ID（含银联判定 / 医保户）
     */
    private void applySelfPayDepositPlanPreviewOnSummary(
        InpatientSettleSummaryResult summaryResult,
        BigDecimal accountBalance,
        BigDecimal selectedTotal,
        Long encounterId) {
        if (summaryResult == null) {
            return;
        }
        // Gate：医保挂账户存在则摘要不预估个人现金轧差，避免把费用合计误当 psnCashPay
        Long medicalInsuranceAccountId = accountQueryService.getMedicalInsuranceAccount(encounterId);
        if (medicalInsuranceAccountId != null) {
            return;
        }
        InpatientDepositSettlementPlan plan = inpatientDepositSettlementPlanner.resolve(
            selectedTotal,
            accountBalance);
        summaryResult.setPersonalCashPayable(plan.personalCashPayable());
        summaryResult.setDepositOffsetAmount(plan.depositOffsetAmount());
        summaryResult.setChannelPayable(plan.channelPayable());
        summaryResult.setPrepayRefundAmount(plan.prepayRefundAmount());
        summaryResult.setPrepayFullRefund(plan.prepayFullRefund());
        summaryResult.setDepositSettleRuleCode(plan.ruleCode());
    }

    /**
     * 查询住院待结算费用明细或大类汇总（IF-IP-STL-04）。
     *
     * @param query 须含 encounterId、patientId、presentationMode
     * @return 费用读结果
     */
    public InpatientSettleChargesResult queryInpatientSettleCharges(InpatientSettleChargesQuery query) {
        // Gate：入参完整性 + presentationMode 合法值
        if (query == null
            || query.getEncounterId() == null
            || query.getPatientId() == null
            || StringUtils.isEmpty(query.getPresentationMode())) {
            throw new BusinessException(
                InpatientSettleConstants.EX_IP_STL_102,
                "重新选择患者");
        }
        String mode = query.getPresentationMode().trim();
        if (!InpatientSettleConstants.PRESENTATION_MODE_DETAIL.equals(mode)
            && !InpatientSettleConstants.PRESENTATION_MODE_SUMMARY.equals(mode)) {
            throw new BusinessException(
                InpatientSettleConstants.EX_IP_STL_102,
                "费用呈现模式不合法");
        }
        EncounterDetailQueryModel encounterForGate = encounterQueryService.mustGetEncounterOfClass(
            query.getEncounterId(),
            EncounterClass.IMP.getCode(),
            InpatientSettleConstants.EX_IP_STL_102,
            "重新选择患者");
        patientEncounterConsistencyGate.requireRequestPatientMatchesEncounter(
            query.getPatientId(),
            encounterForGate.getPatientId(),
            InpatientSettleConstants.EX_IP_STL_102,
            "患者标识与就诊不一致");
        LocalDate admissionDate = null;
        if (encounterForGate.getStartTime() != null) {
            admissionDate = encounterForGate.getStartTime().toLocalDate();
        }
        ChargeItemQueryCommand queryCommand =
            inpatientSettleReadAssembler.toChargeItemQueryCommand(query, admissionDate);
        List<ChargeItem> chargeItems =
            chargeItemQueryService.listChargeItemsByEncounterId(queryCommand);
        Map<String, ProductDefinitionDisplayDto> productByKey = buildProductMapByChargeItems(chargeItems);
        // summary 模式：每条 charge 须能解析产品类目，否则拒绝（EX-IP-STL-104）
        if (InpatientSettleConstants.PRESENTATION_MODE_SUMMARY.equals(mode)) {
            for (ChargeItem chargeItem : chargeItems) {
                if (chargeItem == null || chargeItem.getProductTable() == null || chargeItem.getProductId() == null) {
                    continue;
                }
                String key = ProductDefinitionKeyUtil.buildCompositeKey(
                    chargeItem.getProductTable(), chargeItem.getProductId());
                ProductDefinitionDisplayDto product = productByKey.get(key);
                if (product == null || StringUtils.isEmpty(product.getCategoryCode())) {
                    throw new BusinessException(
                        InpatientSettleConstants.EX_IP_STL_104,
                        "联系管理员维护产品类目");
                }
            }
        }
        List<InpatientSettleChargeLineDto> lines = inpatientSettleReadAssembler.toInpatientSettleChargeLineDtoList(
            chargeItems, productByKey, true);
        BigDecimal pendingTotal = sumChargeItemAmount(chargeItems);
        List<InpatientSettleCategorySummaryDto> categories = null;
        List<InpatientSettleChargeLineDto> responseLines = lines;
        // Asm：summary 模式只返回 categories，明细行置 null
        if (InpatientSettleConstants.PRESENTATION_MODE_SUMMARY.equals(mode)) {
            categories = inpatientSettleReadAssembler.toInpatientSettleCategorySummaryDtoList(lines);
            responseLines = null;
        }
        return inpatientSettleReadAssembler.toInpatientSettleChargesResult(
            query.getEncounterId(),
            mode,
            responseLines,
            categories,
            pendingTotal,
            true);
    }

    /**
     * 加载已结算单查阅读视图（IF-IP-STL-07）：历史 payment 列表 + 指定单明细快照。
     *
     * <p>待结算页与已结算页共用本读口。尚无 SUCCESS/REFUNDED 住院临床结算流水时
     * 返回空视图（HTTP 200），禁止再抛 EX-IP-STL-110，避免待结患者打开页面被当成结算失败。</p>
     *
     * @param query 须含 encounterId、patientId；paymentId 可空（默认最近一笔）
     * @return 已结算查阅读结果；无历史时 payments/lines 为空、activePaymentId 为空
     */
    public SettledInpatientPaymentViewResult loadSettledInpatientPaymentView(SettledInpatientPaymentViewQuery query) {
        if (query == null || query.getEncounterId() == null || query.getPatientId() == null) {
            throw new BusinessException(
                InpatientSettleConstants.EX_IP_STL_102,
                "重新选择");
        }
        EncounterDetailQueryModel encounter = encounterQueryService.mustGetEncounterOfClass(
            query.getEncounterId(),
            EncounterClass.IMP.getCode(),
            InpatientSettleConstants.EX_IP_STL_102,
            "重新选择");
        // Pre：反结后就诊回 PENDING 仍须只读展示一正一负历史；仅作废/预约态拒绝。
        this.assertEncounterEligibleForSettlementHistoryRead(encounter);
        patientEncounterConsistencyGate.requireRequestPatientMatchesEncounter(
            query.getPatientId(),
            encounter.getPatientId(),
            InpatientSettleConstants.EX_IP_STL_102,
            "患者标识与就诊不一致");
        List<PaymentReconciliationQueryModel> allPayments =
            paymentReconciliationQueryService.findPaymentsByEncounter(query.getEncounterId());
        // Pre：纳入 INPATIENT_CLINIC 且 SUCCESS/REFUNDED，展示一正一负历史（AS-IP-FIN-004 §3.2）。
        List<PaymentReconciliationQueryModel> historyPayments = new ArrayList<>();
        for (PaymentReconciliationQueryModel payment : allPayments) {
            if (payment == null) {
                continue;
            }
            if (payment.getKindEnum() != PaymentKind.INPATIENT_CLINIC) {
                continue;
            }
            if (payment.getStatusEnum() != PaymentStatus.SUCCESS
                && payment.getStatusEnum() != PaymentStatus.REFUNDED) {
                continue;
            }
            historyPayments.add(payment);
        }
        // Gate：尚无历史结单 → 空视图 200（待结算 Tab 正常态；禁止 EX-IP-STL-110）
        if (historyPayments.isEmpty()) {
            return inpatientSettleReadAssembler.toSettledInpatientPaymentViewResult(
                query.getEncounterId(),
                Collections.emptyList(),
                null,
                null,
                null,
                BigDecimal.ZERO,
                null,
                Collections.emptyList(),
                Collections.emptyList());
        }
        // Pre：按 bill_date、id 倒序；未传 paymentId 时默认最近正向结单
        historyPayments.sort(
            Comparator.comparing(
                PaymentReconciliationQueryModel::getBillDate,
                Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(
                    PaymentReconciliationQueryModel::getId,
                    Comparator.nullsLast(Comparator.reverseOrder())));
        LinkedHashSet<Long> paymentIds = new LinkedHashSet<>();
        for (PaymentReconciliationQueryModel payment : historyPayments) {
            if (payment.getId() != null) {
                paymentIds.add(payment.getId());
            }
        }
        Map<Long, List<PaymentRecDetailQueryModel>> detailsByPaymentId =
            paymentReconciliationQueryService.mapPaymentRecDetailsByPaymentIds(paymentIds);
        Map<Long, String> payMethodDisplayByPaymentId =
            this.resolveSettledPayMethodDisplayByPaymentId(detailsByPaymentId);
        List<SettledPaymentBriefDto> paymentBriefs =
            inpatientSettleReadAssembler.toSettledPaymentBriefDtoList(
                historyPayments,
                payMethodDisplayByPaymentId,
                detailsByPaymentId,
                encounter,
                paymentReconciliationQueryService);
        // Asm：同就诊 HOSPITAL_DEPOSIT/UN_PAY 按 bill_date 回填应退，供已结页展示「退现金」
        inpatientSettleReadAssembler.fillPrepayRefundAmounts(paymentBriefs, allPayments);
        Long activePaymentId = query.getPaymentId();
        if (activePaymentId == null) {
            // Pre：未指定 paymentId 时默认最近正向结单（AS-IP-FIN-003 IF-IP-STL-07；反结后避免默认落到逆向条）
            activePaymentId = this.resolveDefaultActivePaymentId(historyPayments);
        }
        // Pre：加载 active 单绑定 chargeItem 与产品读模型（B.6.4 ProductDefinitionDisplayTerminologyAssembler）
        PaymentReconciliationQueryModel activePayment =
            paymentReconciliationQueryService.mustGetPayment(activePaymentId);
        List<Long> chargeItemIdList = parseIds(activePayment.getChargeItemIds());
        ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
        loadCmd.setIds(chargeItemIdList);
        List<ChargeItem> chargeItems = chargeItemQueryService.loadChargeItemsByIds(loadCmd);
        Map<String, ProductDefinitionDisplayDto> productByKey = buildProductMapByChargeItems(chargeItems);
        String mode = query.getPresentationMode();
        if (StringUtils.isEmpty(mode)) {
            mode = InpatientSettleConstants.PRESENTATION_MODE_DETAIL;
        }
        List<InpatientSettleChargeLineDto> lines = inpatientSettleReadAssembler.toInpatientSettleChargeLineDtoList(
            chargeItems, productByKey, false);
        // Pre：费用票面合计认收费项（含自费户行）。tendered/display=个人现金 P，仅表示患者自付，
        // 不得冒充总费用，否则自费切割行从明细/大类统计被压掉（看起来「缺钱」）。
        BigDecimal feeFaceTotal = sumChargeItemAmount(chargeItems);
        if (feeFaceTotal == null || feeFaceTotal.compareTo(BigDecimal.ZERO) <= 0) {
            // 无绑项时回落个人现金 P（历史脏数据兜底）
            feeFaceTotal = inpatientSettleReadAssembler.resolvePaymentBatchTotal(activePayment);
        }
        inpatientSettleReadAssembler.alignChargeLineAmountsToPaymentMaster(lines, feeFaceTotal);
        Map<Long, List<PaymentStaticSnapshotQueryModel>> staticRowsByPaymentId =
            paymentReconciliationQueryService.mapPaymentRecStaticsByReconciliationIds(
                Collections.singleton(activePaymentId));
        List<PaymentStaticSnapshotQueryModel> paymentStaticRows = null;
        if (staticRowsByPaymentId != null) {
            paymentStaticRows = staticRowsByPaymentId.get(activePaymentId);
        }
        List<InpatientSettleCategorySummaryDto> categories = null;
        List<InpatientSettleChargeLineDto> responseLines = lines;
        if (InpatientSettleConstants.PRESENTATION_MODE_SUMMARY.equals(mode.trim())) {
            categories = this.resolveSettledCategorySummary(lines, paymentStaticRows, feeFaceTotal);
            responseLines = null;
        }
        Map<Long, String> operatorNameById = practitionerQueryService.mapDisplayNameByEntererIds(
            Collections.singleton(activePayment.getEntererId()));
        String operatorName = null;
        if (activePayment.getEntererId() != null && operatorNameById != null) {
            operatorName = operatorNameById.get(activePayment.getEntererId());
        }
        String payMethodText = payMethodDisplayByPaymentId.get(activePaymentId);
        return inpatientSettleReadAssembler.toSettledInpatientPaymentViewResult(
            query.getEncounterId(),
            paymentBriefs,
            activePaymentId,
            activePayment.getBillDate(),
            operatorName,
            feeFaceTotal,
            payMethodText,
            responseLines,
            categories);
    }

    /**
     * 已结算大类汇总：优先 payment 统计快照，否则回落对齐后的 charge 行聚合。
     *
     * @param alignedLines       已按 payment 对齐金额的明细行
     * @param paymentStaticRows  fin_payment_rec_static 快照
     * @param feeFaceTotal       费用票面合计（收费项，含自费户行）
     * @return 大类汇总
     */
    private List<InpatientSettleCategorySummaryDto> resolveSettledCategorySummary(
        List<InpatientSettleChargeLineDto> alignedLines,
        List<PaymentStaticSnapshotQueryModel> paymentStaticRows,
        BigDecimal feeFaceTotal) {
        if (paymentStaticRows != null && !paymentStaticRows.isEmpty()) {
            List<BigDecimal> staticAmounts = new ArrayList<>();
            for (PaymentStaticSnapshotQueryModel staticRow : paymentStaticRows) {
                if (staticRow == null) {
                    continue;
                }
                staticAmounts.add(staticRow.getAmount());
            }
            BigDecimal staticTotal = MonetaryAmountSupport.sumThenSettle(staticAmounts);
            // Gate：快照合计须对齐费用票面（含自费），禁止拿个人现金 P 去卡快照
            if (MonetaryAmountSupport.equalsAtSettleScale(staticTotal, feeFaceTotal)) {
                List<InpatientSettleCategorySummaryDto> fromStatic =
                    inpatientSettleReadAssembler.toInpatientSettleCategorySummaryFromPaymentStatic(
                        paymentStaticRows);
                // Asm：快照 type_name 常为空，按 fin_type_code 字典补大类中文名
                this.fillCategoryDisplayFromFinTypeDictionary(fromStatic);
                return fromStatic;
            }
        }
        return inpatientSettleReadAssembler.toInpatientSettleCategorySummaryDtoList(alignedLines);
    }

    /**
     * 用 fin_type_code 术语补齐大类展示名（仅覆盖空/空白 display）。
     *
     * @param categories 大类汇总（就地修改）
     */
    private void fillCategoryDisplayFromFinTypeDictionary(List<InpatientSettleCategorySummaryDto> categories) {
        if (categories == null || categories.isEmpty()) {
            return;
        }
        boolean needLabel = false;
        for (InpatientSettleCategorySummaryDto category : categories) {
            if (category == null) {
                continue;
            }
            if (StringUtils.isEmpty(category.getCategoryDisplay())) {
                needLabel = true;
                break;
            }
        }
        if (!needLabel) {
            return;
        }
        Map<String, String> labelByCode =
            this.terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.FIN_TYPE_CODE);
        if (labelByCode == null || labelByCode.isEmpty()) {
            return;
        }
        for (InpatientSettleCategorySummaryDto category : categories) {
            if (category == null || !StringUtils.isEmpty(category.getCategoryDisplay())) {
                continue;
            }
            String code = category.getCategoryCode();
            if (StringUtils.isEmpty(code)) {
                continue;
            }
            String label = labelByCode.get(code.trim());
            if (!StringUtils.isEmpty(label)) {
                category.setCategoryDisplay(label);
            }
        }
    }

    /**
     * 未指定 paymentId 时解析默认展示单：取 bill_date 降序下首条正向结单（relation_id 为空）。
     *
     * @param historyPayments 同就诊 INPATIENT_CLINIC 流水（已按 bill_date、id 倒序）
     * @return 默认 activePaymentId；无正向条时回退列表首条
     */
    private Long resolveDefaultActivePaymentId(List<PaymentReconciliationQueryModel> historyPayments) {
        if (historyPayments == null || historyPayments.isEmpty()) {
            return null;
        }
        for (PaymentReconciliationQueryModel payment : historyPayments) {
            if (payment == null || payment.getId() == null) {
                continue;
            }
            // 正向结单：relation_id 为空；反结后默认仍展示正向费用快照
            if (payment.getRelationId() == null) {
                return payment.getId();
            }
        }
        PaymentReconciliationQueryModel fallback = historyPayments.get(0);
        if (fallback == null) {
            return null;
        }
        return fallback.getId();
    }

    /**
     * 由收费明细批量加载产品展示 Map（productTable + productId 复合键）。
     *
     * @param chargeItems 收费行列表
     * @return 复合键 → 产品展示 DTO
     */
    private Map<String, ProductDefinitionDisplayDto> buildProductMapByChargeItems(List<ChargeItem> chargeItems) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        if (chargeItems != null) {
            for (ChargeItem chargeItem : chargeItems) {
                if (chargeItem == null
                    || chargeItem.getProductTable() == null
                    || chargeItem.getProductId() == null) {
                    continue;
                }
                ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
                lookup.setProductTableName(chargeItem.getProductTable());
                lookup.setProductDefinitionId(chargeItem.getProductId());
                lookups.add(lookup);
            }
        }
        if (lookups.isEmpty()) {
            return new HashMap<>();
        }
        return productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
    }

    /**
     * 汇总收费行 totalPrice（跳过 null 行/金额）。
     *
     * @param chargeItems 收费行列表
     * @return 合计金额
     */
    private static BigDecimal sumChargeItemAmount(List<ChargeItem> chargeItems) {
        BigDecimal sum = BigDecimal.ZERO;
        if (chargeItems == null) {
            return sum;
        }
        for (ChargeItem chargeItem : chargeItems) {
            // 子项账单不计入院内合计（父行展示价；子行仅结算/医保）
            if (chargeItem == null || chargeItem.getParentId() != null) {
                continue;
            }
            if (chargeItem.getTotalPrice() == null) {
                continue;
            }
            sum = sum.add(chargeItem.getTotalPrice());
        }
        return sum;
    }

    /**
     * 结算历史只读门禁：允许在院 IMP（含反结后 {@code PENDING}、已结算 {@code COMPLETED}）。
     *
     * @param encounter 住院就诊快照
     * @throws BusinessException {@code CANCELLED}/{@code PLANNED} 时拒绝
     */
    private void assertEncounterEligibleForSettlementHistoryRead(EncounterDetailQueryModel encounter) {
        if (encounter == null) {
            throw new BusinessException(
                InpatientSettleConstants.EX_IP_STL_102,
                "重新选择");
        }
        String statusEnum = encounter.getStatusEnum();
        // Pre：作废/未入院预约态无有效结算上下文，禁止加载历史。
        if (EncounterStatus.CANCELLED.getCode().equals(statusEnum)) {
            throw new BusinessException(
                InpatientSettleConstants.EX_IP_STL_102,
                "重新选择");
        }
        if (EncounterStatus.PLANNED.getCode().equals(statusEnum)) {
            throw new BusinessException(
                InpatientSettleConstants.EX_IP_STL_102,
                "重新选择");
        }
    }

    /**
     * 已结算历史支付方式展示：优先用户渠道（现金/微信等），跳过冲抵与医保基金占位。
     *
     * @param detailsByPaymentId payment → 明细
     * @return paymentId → 展示名
     */
    private Map<Long, String> resolveSettledPayMethodDisplayByPaymentId(
        Map<Long, List<PaymentRecDetailQueryModel>> detailsByPaymentId) {
        Map<Long, String> displayByPaymentId = new HashMap<>();
        if (detailsByPaymentId == null || detailsByPaymentId.isEmpty()) {
            return displayByPaymentId;
        }
        for (Map.Entry<Long, List<PaymentRecDetailQueryModel>> entry : detailsByPaymentId.entrySet()) {
            Long paymentId = entry.getKey();
            if (paymentId == null) {
                continue;
            }
            String preferredCode = null;
            String fallbackCode = null;
            List<PaymentRecDetailQueryModel> details = entry.getValue();
            if (details != null) {
                for (PaymentRecDetailQueryModel detail : details) {
                    if (detail == null || StringUtils.isEmpty(detail.getPayEnum())) {
                        continue;
                    }
                    String payEnum = detail.getPayEnum().trim();
                    if (fallbackCode == null) {
                        fallbackCode = payEnum;
                    }
                    if (PaymentChannel.DEPOSIT_OFFSET.getCode().equals(payEnum)
                        || PaymentChannel.INSURANCE_FUND.getCode().equals(payEnum)
                        || PaymentChannel.INSURANCE_ACCT.getCode().equals(payEnum)
                        || PaymentChannel.CASHIER.getCode().equals(payEnum)) {
                        continue;
                    }
                    preferredCode = payEnum;
                    break;
                }
            }
            String code = preferredCode;
            if (code == null) {
                code = fallbackCode;
            }
            String display = paymentChannelDisplayAssembler.resolvePayChannelDisplay(code, null);
            displayByPaymentId.put(paymentId, display);
        }
        return displayByPaymentId;
    }

    /**
     * 解析逗号分隔 id 串为 Long 列表（跳过空白与非数字片段）。
     *
     * @param raw 逗号分隔串
     * @return id 列表；空串返回空列表
     */
    private static List<Long> parseIds(String raw) {
        List<Long> ids = new ArrayList<>();
        if (StringUtils.isEmpty(raw)) {
            return ids;
        }
        String[] parts = raw.split(",");
        for (String part : parts) {
            if (StringUtils.isEmpty(part)) {
                continue;
            }
            ids.add(Long.valueOf(part.trim()));
        }
        return ids;
    }
}
