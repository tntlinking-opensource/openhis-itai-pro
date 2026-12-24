/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.support;

import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportAmountBlockDto;
import com.zxplat.application.report.settlementrecord.dto.SettlementRecordReportRowDto;
import com.zxplat.application.shared.financial.DailySettlementFinTypeAmountLoader;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentRecDetailQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.SettlementRecordLedgerLineQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentReconciliationQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentStaticSnapshotQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.share.constants.DailySettlementSharedConstants;
import com.zxplat.domain.share.constants.SettlementRecordReportConstants;
import com.zxplat.domain.share.enums.PaymentChannel;
import com.zxplat.domain.share.financial.DailySettlementRefundPaymentRules;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 结算记录报表 fin_type 净额与支付渠道装配（日结 static 代数和同源；AS-RPT-018 BR-RPT-SSL-006/007）。
 *
 * <p>本期不摊行级折后到 fin_type 列；优惠见 {@code discountAmount} 单列。</p>
 */
@Component
@RequiredArgsConstructor
public class SettlementRecordReportAmountAssembler {

    /** 检查费 fin_type（ter_concept 236/2009）。 */
    private static final String FIN_TYPE_EXAMINATION = "2009";

    /** 化验费 fin_type（236/1004）。 */
    private static final String FIN_TYPE_LABORATORY = "1004";

    /** 治疗费 fin_type（236/1008）。 */
    private static final String FIN_TYPE_TREATMENT = "1008";

    /** 护理费 fin_type（236/1009）。 */
    private static final String FIN_TYPE_NURSING = "1009";

    /** 床位费 fin_type（236/1016）。 */
    private static final String FIN_TYPE_BED = "1016";

    /** 输氧费 fin_type（236/2002）。 */
    private static final String FIN_TYPE_OXYGEN = "2002";

    /** 处置费 fin_type（236/2004）。 */
    private static final String FIN_TYPE_PROCEDURE = "2004";

    /** 其他费 fin_type（236/1013）。 */
    private static final String FIN_TYPE_OTHER_BUCKET = "1013";

    /** 支付读侧：static 与明细。 */
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    /** fin_type 快照汇总（日结同源）。 */
    private final DailySettlementFinTypeAmountLoader dailySettlementFinTypeAmountLoader;

    /**
     * 批量装配 paymentId → 金额块（一次 IO static + 明细）。
     *
     * @param lines 本批结算投影
     * @return paymentId → 金额块
     * @throws BusinessException {@link SettlementRecordReportConstants#EX_RPT_SSL_104} 缺 static
     */
    public Map<Long, SettlementRecordReportAmountBlockDto> mapAmountBlocksByLines(
        List<SettlementRecordLedgerLineQueryModel> lines) {
        Map<Long, SettlementRecordReportAmountBlockDto> result = new LinkedHashMap<>();
        if (lines == null || lines.isEmpty()) {
            return result;
        }
        Set<Long> paymentIds = new LinkedHashSet<>();
        for (SettlementRecordLedgerLineQueryModel line : lines) {
            if (line != null && line.getPaymentId() != null) {
                paymentIds.add(line.getPaymentId());
            }
        }
        if (paymentIds.isEmpty()) {
            return result;
        }
        List<PaymentReconciliationQueryModel> paymentModels =
            this.paymentReconciliationQueryService.findPaymentQueryModelsByIds(paymentIds);
        Map<Long, PaymentReconciliationQueryModel> paymentById = new HashMap<>();
        if (paymentModels != null) {
            for (PaymentReconciliationQueryModel model : paymentModels) {
                if (model != null && model.getId() != null) {
                    paymentById.put(model.getId(), model);
                }
            }
        }
        Map<Long, List<PaymentStaticSnapshotQueryModel>> staticByPaymentId =
            this.paymentReconciliationQueryService.mapPaymentRecStaticsByReconciliationIds(
                new ArrayList<>(paymentIds));
        Map<Long, List<PaymentRecDetailQueryModel>> detailsByPaymentId =
            this.paymentReconciliationQueryService.mapPaymentRecDetailsByPaymentIds(
                new ArrayList<>(paymentIds));
        for (Long paymentId : paymentIds) {
            PaymentReconciliationQueryModel paymentModel = paymentById.get(paymentId);
            List<PaymentStaticSnapshotQueryModel> staticRows = null;
            if (staticByPaymentId != null) {
                staticRows = staticByPaymentId.get(paymentId);
            }
            // Gate：业务收费流水缺 static 拒绝装配（EX-RPT-SSL-104）
            if (staticRows == null || staticRows.isEmpty()) {
                throw new BusinessException(
                    SettlementRecordReportConstants.EX_RPT_SSL_104,
                    "费用分项数据不完整，请联系管理员");
            }
            Map<String, BigDecimal> finTypeMap = this.buildFinTypeMapForSinglePayment(
                paymentModel,
                staticRows);
            SettlementRecordReportAmountBlockDto block = this.toAmountBlock(finTypeMap);
            this.applyPayChannels(
                block,
                paymentModel,
                detailsByPaymentId.get(paymentId));
            // Asm：费用合计扣优惠，使合计 = 统筹+账户+现金（优惠单列展示）
            this.applyDiscountToTotalCost(block);
            result.put(paymentId, block);
        }
        return result;
    }

    /**
     * 金额块代数求和（小计/页脚/表尾）。
     *
     * @param blocks 金额块集合
     * @return 合计块
     */
    public SettlementRecordReportAmountBlockDto sumAmountBlocks(
        Collection<SettlementRecordReportAmountBlockDto> blocks) {
        SettlementRecordReportAmountBlockDto sum = this.zeroBlock();
        if (blocks == null || blocks.isEmpty()) {
            return sum;
        }
        for (SettlementRecordReportAmountBlockDto block : blocks) {
            if (block == null) {
                continue;
            }
            this.addBlockInto(sum, block);
        }
        return sum;
    }

    /**
     * 是否纯诊查费结算：扣优惠前费用合计非 0 且全部落在诊查费列（1011→1012）。
     *
     * <p>用于同就诊「挂号诊查费单」并入后续实质结算；全 0 行不当作诊查费单。</p>
     *
     * @param block 金额块
     * @return true=纯诊查费结算
     */
    public boolean isConsultationFeeOnly(SettlementRecordReportAmountBlockDto block) {
        if (block == null) {
            return false;
        }
        // 合计已扣优惠：加回优惠得 fin_type 毛合计再与诊查费比
        BigDecimal grossTotal = this.nullToZero(block.getTotalCostAmount())
            .add(this.nullToZero(block.getDiscountAmount()));
        // 全 0：不参与诊查费合并
        if (grossTotal.compareTo(BigDecimal.ZERO) == 0) {
            return false;
        }
        BigDecimal diagnosisFee = this.nullToZero(block.getDiagnosisFeeAmount());
        return diagnosisFee.compareTo(grossTotal) == 0;
    }

    /**
     * 是否费用/支付全空行（应剔除展示，避免同就诊多出全 0 行与伪小计）。
     *
     * @param block 金额块
     * @return true=空白结算行
     */
    public boolean isBlankSettlementAmount(SettlementRecordReportAmountBlockDto block) {
        if (block == null) {
            return true;
        }
        BigDecimal probe = this.nullToZero(block.getTotalCostAmount()).abs()
            .add(this.nullToZero(block.getDiscountAmount()).abs())
            .add(this.nullToZero(block.getInsuranceFundAmount()).abs())
            .add(this.nullToZero(block.getInsuranceAccountAmount()).abs())
            .add(this.nullToZero(block.getCashPayAmount()).abs())
            .add(this.nullToZero(block.getDepositAmount()).abs())
            .add(this.nullToZero(block.getWesternMedicineAmount()).abs())
            .add(this.nullToZero(block.getChinesePatentMedicineAmount()).abs())
            .add(this.nullToZero(block.getChineseHerbalMedicineAmount()).abs())
            .add(this.nullToZero(block.getExaminationAmount()).abs())
            .add(this.nullToZero(block.getLaboratoryAmount()).abs())
            .add(this.nullToZero(block.getTreatmentAmount()).abs())
            .add(this.nullToZero(block.getDiagnosisFeeAmount()).abs())
            .add(this.nullToZero(block.getOtherAmount()).abs());
        return probe.compareTo(BigDecimal.ZERO) == 0;
    }

    /**
     * 费用合计扣减优惠（优惠仍单列；退费优惠为负时代数相减）。
     *
     * @param block 金额块
     */
    private void applyDiscountToTotalCost(SettlementRecordReportAmountBlockDto block) {
        if (block == null) {
            return;
        }
        BigDecimal gross = this.nullToZero(block.getTotalCostAmount());
        BigDecimal discount = this.nullToZero(block.getDiscountAmount());
        block.setTotalCostAmount(gross.subtract(discount));
    }

    /**
     * 将源金额块代数并入目标（诊查费归并 / 小计复用）。
     *
     * @param target 累加目标；null 忽略
     * @param source 加数；null 忽略
     */
    public void mergeAmountBlockInto(
        SettlementRecordReportAmountBlockDto target,
        SettlementRecordReportAmountBlockDto source) {
        if (target == null || source == null) {
            return;
        }
        this.addBlockInto(target, source);
    }

    /**
     * 构造表尾合计行。
     *
     * @param summed 合计金额块
     * @return TOTAL 伪行
     */
    public SettlementRecordReportRowDto buildTotalRow(SettlementRecordReportAmountBlockDto summed) {
        SettlementRecordReportRowDto row = new SettlementRecordReportRowDto();
        row.setRowKind(SettlementRecordReportConstants.ROW_KIND_TOTAL);
        row.setPatientName("合计");
        SettlementRecordReportAmountBlockDto block = summed;
        if (block == null) {
            block = this.zeroBlock();
        }
        row.setAmounts(block);
        this.copyFlatAmountFields(row, block);
        return row;
    }

    /**
     * 将金额块写入展示行（含 Excel 扁平字段）。
     *
     * @param row 展示行
     * @param block 金额块
     */
    public void copyFlatAmountFields(
        SettlementRecordReportRowDto row,
        SettlementRecordReportAmountBlockDto block) {
        if (row == null || block == null) {
            return;
        }
        row.setAmounts(block);
        row.setWesternMedicineAmount(block.getWesternMedicineAmount());
        row.setChinesePatentMedicineAmount(block.getChinesePatentMedicineAmount());
        row.setChineseHerbalMedicineAmount(block.getChineseHerbalMedicineAmount());
        row.setExaminationAmount(block.getExaminationAmount());
        row.setLaboratoryAmount(block.getLaboratoryAmount());
        row.setTreatmentAmount(block.getTreatmentAmount());
        row.setDiagnosisFeeAmount(block.getDiagnosisFeeAmount());
        row.setNursingAmount(block.getNursingAmount());
        row.setBedAmount(block.getBedAmount());
        row.setMaterialAmount(block.getMaterialAmount());
        row.setOxygenAmount(block.getOxygenAmount());
        row.setProcedureAmount(block.getProcedureAmount());
        row.setAnesthesiaAmount(block.getAnesthesiaAmount());
        row.setSurgeryAmount(block.getSurgeryAmount());
        row.setBloodTransfusionAmount(block.getBloodTransfusionAmount());
        row.setTotalCostAmount(block.getTotalCostAmount());
        row.setInsuranceFundAmount(block.getInsuranceFundAmount());
        row.setInsuranceAccountAmount(block.getInsuranceAccountAmount());
        row.setCashPayAmount(block.getCashPayAmount());
        row.setCriticalIllnessAmount(block.getCriticalIllnessAmount());
        row.setDepositAmount(block.getDepositAmount());
        row.setDiscountAmount(block.getDiscountAmount());
    }

    /**
     * 单 payment fin_type 净额 Map（1011→1012；退费取负；不摊行优惠）。
     *
     * @param paymentModel payment 读模型
     * @param staticRows 快照行
     * @return fin_type → 金额
     */
    private Map<String, BigDecimal> buildFinTypeMapForSinglePayment(
        PaymentReconciliationQueryModel paymentModel,
        List<PaymentStaticSnapshotQueryModel> staticRows) {
        // Gate：无 payment 读模型则无法判定收退符号，拒绝冒充 0 分项
        if (paymentModel == null || paymentModel.getId() == null) {
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_104,
                "费用分项数据不完整，请联系管理员");
        }
        List<PaymentReconciliationQueryModel> singleton = new ArrayList<>();
        singleton.add(paymentModel);
        Map<Long, List<PaymentStaticSnapshotQueryModel>> staticMap = new HashMap<>();
        staticMap.put(paymentModel.getId(), staticRows);
        Map<String, BigDecimal> finTypeMap;
        try {
            // Pre：日结同源 static 代数和（退费带符号）；行级折后摊销见日结 applyDiscountedFinTypeAmounts，
            // 本期报表 fin_type 列取快照净额，优惠单列 discountAmount（与 AS v1.3 口径一致）
            finTypeMap =
                this.dailySettlementFinTypeAmountLoader.aggregateFinTypeAmounts(singleton, staticMap);
        } catch (BusinessException businessException) {
            // Gate：日结 loader 缺快照统一映射 EX-RPT-SSL-104
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_104,
                "费用分项数据不完整，请联系管理员",
                businessException);
        }
        this.mergeDeprecatedRegistrationIntoConsultation(finTypeMap);
        return finTypeMap;
    }

    /**
     * fin_type Map → 定列金额块。
     *
     * @param finTypeMap fin_type 代数和
     * @return 金额块
     */
    private SettlementRecordReportAmountBlockDto toAmountBlock(Map<String, BigDecimal> finTypeMap) {
        SettlementRecordReportAmountBlockDto block = this.zeroBlock();
        if (finTypeMap == null || finTypeMap.isEmpty()) {
            return block;
        }
        block.setFinTypeAmountMap(new LinkedHashMap<>(finTypeMap));
        BigDecimal totalCost = BigDecimal.ZERO;
        BigDecimal other = BigDecimal.ZERO;
        for (Map.Entry<String, BigDecimal> entry : finTypeMap.entrySet()) {
            if (entry == null || StringUtils.isEmpty(entry.getKey())) {
                continue;
            }
            String code = entry.getKey().trim();
            BigDecimal amount = entry.getValue();
            if (amount == null) {
                amount = BigDecimal.ZERO;
            }
            // 体检码不计入合计
            if (DailySettlementSharedConstants.PHYSICAL_EXAM_FIN_TYPE_CODE.equals(code)) {
                continue;
            }
            totalCost = totalCost.add(amount);
            if (DailySettlementSharedConstants.WESTERN_MEDICINE_FIN_TYPE_CODE.equals(code)
                || DailySettlementSharedConstants.PURCHASED_MEDICINE_FIN_TYPE_CODE.equals(code)) {
                block.setWesternMedicineAmount(block.getWesternMedicineAmount().add(amount));
                continue;
            }
            if (DailySettlementSharedConstants.CHINESE_PATENT_MEDICINE_FIN_TYPE_CODE.equals(code)) {
                block.setChinesePatentMedicineAmount(block.getChinesePatentMedicineAmount().add(amount));
                continue;
            }
            if (DailySettlementSharedConstants.CHINESE_HERBAL_MEDICINE_FIN_TYPE_CODE.equals(code)) {
                block.setChineseHerbalMedicineAmount(block.getChineseHerbalMedicineAmount().add(amount));
                continue;
            }
            if (FIN_TYPE_EXAMINATION.equals(code)) {
                block.setExaminationAmount(block.getExaminationAmount().add(amount));
                continue;
            }
            if (FIN_TYPE_LABORATORY.equals(code)) {
                block.setLaboratoryAmount(block.getLaboratoryAmount().add(amount));
                continue;
            }
            if (FIN_TYPE_TREATMENT.equals(code)) {
                block.setTreatmentAmount(block.getTreatmentAmount().add(amount));
                continue;
            }
            if (DailySettlementSharedConstants.CONSULTATION_FEE_FIN_TYPE_CODE.equals(code)) {
                block.setDiagnosisFeeAmount(block.getDiagnosisFeeAmount().add(amount));
                continue;
            }
            if (FIN_TYPE_NURSING.equals(code)) {
                block.setNursingAmount(block.getNursingAmount().add(amount));
                continue;
            }
            if (FIN_TYPE_BED.equals(code)) {
                block.setBedAmount(block.getBedAmount().add(amount));
                continue;
            }
            if (DailySettlementSharedConstants.MEDICAL_CONSUMABLE_FIN_TYPE_CODE.equals(code)) {
                block.setMaterialAmount(block.getMaterialAmount().add(amount));
                continue;
            }
            if (FIN_TYPE_OXYGEN.equals(code)) {
                block.setOxygenAmount(block.getOxygenAmount().add(amount));
                continue;
            }
            if (FIN_TYPE_PROCEDURE.equals(code)) {
                block.setProcedureAmount(block.getProcedureAmount().add(amount));
                continue;
            }
            if (DailySettlementSharedConstants.ANESTHESIA_FIN_TYPE_CODE.equals(code)) {
                block.setAnesthesiaAmount(block.getAnesthesiaAmount().add(amount));
                continue;
            }
            if (DailySettlementSharedConstants.SURGERY_FIN_TYPE_CODE.equals(code)) {
                block.setSurgeryAmount(block.getSurgeryAmount().add(amount));
                continue;
            }
            if (DailySettlementSharedConstants.BLOOD_TRANSFUSION_FIN_TYPE_CODE.equals(code)) {
                block.setBloodTransfusionAmount(block.getBloodTransfusionAmount().add(amount));
                continue;
            }
            if (FIN_TYPE_OTHER_BUCKET.equals(code)) {
                block.setOtherAmount(block.getOtherAmount().add(amount));
                continue;
            }
            // 未单列 fin_type 归入其他
            other = other.add(amount);
        }
        block.setOtherAmount(block.getOtherAmount().add(other));
        block.setTotalCostAmount(totalCost);
        return block;
    }

    /**
     * 支付渠道/折扣写入金额块。
     *
     * <p>预交金列 = {@link PaymentChannel#DEPOSIT_OFFSET} 代数和，与现金分列；
     * 勾稽：费用合计 ≈ 统筹 + 账户 + 现金 + 预交金（优惠单列）。未单列渠道仍并入现金。</p>
     *
     * @param block 目标块
     * @param paymentModel payment 读模型
     * @param details 自付明细
     */
    private void applyPayChannels(
        SettlementRecordReportAmountBlockDto block,
        PaymentReconciliationQueryModel paymentModel,
        List<PaymentRecDetailQueryModel> details) {
        boolean reverse = this.isReversePayment(paymentModel);
        BigDecimal discount = BigDecimal.ZERO;
        if (paymentModel != null && paymentModel.getCashierDiscountAmount() != null) {
            discount = paymentModel.getCashierDiscountAmount();
        }
        if (reverse && discount.compareTo(BigDecimal.ZERO) != 0) {
            discount = discount.negate();
        }
        block.setDiscountAmount(discount);
        // 预交金由 DEPOSIT_OFFSET 累加；无冲抵明细则保持 0
        block.setDepositAmount(BigDecimal.ZERO);
        if (details == null || details.isEmpty()) {
            return;
        }
        for (PaymentRecDetailQueryModel detail : details) {
            if (detail == null) {
                continue;
            }
            BigDecimal lineAmount = this.resolveSignedDetailNetAmount(detail, reverse);
            PaymentChannel channel = PaymentChannel.fromCode(detail.getPayEnum());
            if (channel == null) {
                // 未识别渠道先入其他，循环后再并入现金勾稽
                block.setOtherPayAmount(block.getOtherPayAmount().add(lineAmount));
                continue;
            }
            // DISCOUNT 旁证不进支付列；优惠取支付头 cashier_discount_amount
            if (PaymentChannel.DISCOUNT.equals(channel)) {
                continue;
            }
            if (PaymentChannel.INSURANCE_FUND.equals(channel)) {
                block.setInsuranceFundAmount(block.getInsuranceFundAmount().add(lineAmount));
                continue;
            }
            if (PaymentChannel.INSURANCE_ACCT.equals(channel)) {
                block.setInsuranceAccountAmount(block.getInsuranceAccountAmount().add(lineAmount));
                continue;
            }
            // 预交冲抵单列预交金，禁止并入现金
            if (PaymentChannel.DEPOSIT_OFFSET.equals(channel)) {
                block.setDepositAmount(block.getDepositAmount().add(lineAmount));
                continue;
            }
            if (PaymentChannel.CASH.equals(channel)
                || PaymentChannel.CASHIER.equals(channel)
                || PaymentChannel.ALIPAY.equals(channel)
                || PaymentChannel.WECHAT.equals(channel)
                || PaymentChannel.BANK_CARD.equals(channel)) {
                block.setCashPayAmount(block.getCashPayAmount().add(lineAmount));
                continue;
            }
            block.setOtherPayAmount(block.getOtherPayAmount().add(lineAmount));
        }
        // Asm：无「其他支付」展示列时并入现金，避免隐形缺口破坏合计勾稽
        BigDecimal otherPay = this.nullToZero(block.getOtherPayAmount());
        if (otherPay.compareTo(BigDecimal.ZERO) != 0) {
            block.setCashPayAmount(this.nullToZero(block.getCashPayAmount()).add(otherPay));
            block.setOtherPayAmount(BigDecimal.ZERO);
        }
    }

    /**
     * 1011 归并 1012。
     *
     * @param finTypeMap fin_type Map（就地修改）
     */
    private void mergeDeprecatedRegistrationIntoConsultation(Map<String, BigDecimal> finTypeMap) {
        if (finTypeMap == null || finTypeMap.isEmpty()) {
            return;
        }
        BigDecimal deprecated = finTypeMap.remove(
            DailySettlementSharedConstants.DEPRECATED_REGISTRATION_FEE_FIN_TYPE_CODE);
        if (deprecated == null) {
            return;
        }
        String target = DailySettlementSharedConstants.CONSULTATION_FEE_FIN_TYPE_CODE;
        BigDecimal existing = finTypeMap.get(target);
        if (existing == null) {
            existing = BigDecimal.ZERO;
        }
        finTypeMap.put(target, existing.add(deprecated));
    }

    /**
     * 是否逆向退费 payment。
     *
     * @param paymentModel payment 读模型
     * @return 是否退费/反结
     */
    private boolean isReversePayment(PaymentReconciliationQueryModel paymentModel) {
        if (paymentModel == null) {
            return false;
        }
        return DailySettlementRefundPaymentRules.isRefundPaymentForSettlement(
            paymentModel.getPaymentEnum(),
            paymentModel.getRelationId(),
            paymentModel.getStatusEnum());
    }

    /**
     * 子明细带符号净额。
     *
     * @param detail 明细
     * @param reverse 是否逆向单
     * @return 带符号金额
     */
    private BigDecimal resolveSignedDetailNetAmount(
        PaymentRecDetailQueryModel detail,
        boolean reverse) {
        BigDecimal amount = detail.getAmount();
        if (amount == null) {
            amount = BigDecimal.ZERO;
        }
        BigDecimal returnAmount = detail.getReturnAmount();
        if (returnAmount == null) {
            returnAmount = BigDecimal.ZERO;
        }
        BigDecimal net = amount.subtract(returnAmount);
        if (reverse) {
            return net.abs().negate();
        }
        return net;
    }

    /**
     * 零初始化金额块。
     *
     * @return 全 0 块
     */
    private SettlementRecordReportAmountBlockDto zeroBlock() {
        SettlementRecordReportAmountBlockDto block = new SettlementRecordReportAmountBlockDto();
        block.setWesternMedicineAmount(BigDecimal.ZERO);
        block.setChinesePatentMedicineAmount(BigDecimal.ZERO);
        block.setChineseHerbalMedicineAmount(BigDecimal.ZERO);
        block.setExaminationAmount(BigDecimal.ZERO);
        block.setLaboratoryAmount(BigDecimal.ZERO);
        block.setTreatmentAmount(BigDecimal.ZERO);
        block.setDiagnosisFeeAmount(BigDecimal.ZERO);
        block.setNursingAmount(BigDecimal.ZERO);
        block.setBedAmount(BigDecimal.ZERO);
        block.setMaterialAmount(BigDecimal.ZERO);
        block.setOxygenAmount(BigDecimal.ZERO);
        block.setProcedureAmount(BigDecimal.ZERO);
        block.setAnesthesiaAmount(BigDecimal.ZERO);
        block.setSurgeryAmount(BigDecimal.ZERO);
        block.setBloodTransfusionAmount(BigDecimal.ZERO);
        block.setTransportAmount(BigDecimal.ZERO);
        block.setConnectionAmount(BigDecimal.ZERO);
        block.setOtherAmount(BigDecimal.ZERO);
        block.setTotalCostAmount(BigDecimal.ZERO);
        block.setInsuranceFundAmount(BigDecimal.ZERO);
        block.setInsuranceAccountAmount(BigDecimal.ZERO);
        block.setCashPayAmount(BigDecimal.ZERO);
        block.setCriticalIllnessAmount(BigDecimal.ZERO);
        block.setCivilServantSubsidyAmount(BigDecimal.ZERO);
        block.setMedicalAssistanceAmount(BigDecimal.ZERO);
        block.setPersonalOutOfPocketAmount(BigDecimal.ZERO);
        block.setOtherPayAmount(BigDecimal.ZERO);
        block.setDepositAmount(BigDecimal.ZERO);
        block.setDiscountAmount(BigDecimal.ZERO);
        return block;
    }

    /**
     * 块级代数累加。
     *
     * @param target 累加目标
     * @param source 加数
     */
    private void addBlockInto(
        SettlementRecordReportAmountBlockDto target,
        SettlementRecordReportAmountBlockDto source) {
        target.setWesternMedicineAmount(
            this.nullToZero(target.getWesternMedicineAmount())
                .add(this.nullToZero(source.getWesternMedicineAmount())));
        target.setChinesePatentMedicineAmount(
            this.nullToZero(target.getChinesePatentMedicineAmount())
                .add(this.nullToZero(source.getChinesePatentMedicineAmount())));
        target.setChineseHerbalMedicineAmount(
            this.nullToZero(target.getChineseHerbalMedicineAmount())
                .add(this.nullToZero(source.getChineseHerbalMedicineAmount())));
        target.setExaminationAmount(
            this.nullToZero(target.getExaminationAmount())
                .add(this.nullToZero(source.getExaminationAmount())));
        target.setLaboratoryAmount(
            this.nullToZero(target.getLaboratoryAmount())
                .add(this.nullToZero(source.getLaboratoryAmount())));
        target.setTreatmentAmount(
            this.nullToZero(target.getTreatmentAmount())
                .add(this.nullToZero(source.getTreatmentAmount())));
        target.setDiagnosisFeeAmount(
            this.nullToZero(target.getDiagnosisFeeAmount())
                .add(this.nullToZero(source.getDiagnosisFeeAmount())));
        target.setNursingAmount(
            this.nullToZero(target.getNursingAmount()).add(this.nullToZero(source.getNursingAmount())));
        target.setBedAmount(
            this.nullToZero(target.getBedAmount()).add(this.nullToZero(source.getBedAmount())));
        target.setMaterialAmount(
            this.nullToZero(target.getMaterialAmount())
                .add(this.nullToZero(source.getMaterialAmount())));
        target.setOxygenAmount(
            this.nullToZero(target.getOxygenAmount()).add(this.nullToZero(source.getOxygenAmount())));
        target.setProcedureAmount(
            this.nullToZero(target.getProcedureAmount())
                .add(this.nullToZero(source.getProcedureAmount())));
        target.setAnesthesiaAmount(
            this.nullToZero(target.getAnesthesiaAmount())
                .add(this.nullToZero(source.getAnesthesiaAmount())));
        target.setSurgeryAmount(
            this.nullToZero(target.getSurgeryAmount()).add(this.nullToZero(source.getSurgeryAmount())));
        target.setBloodTransfusionAmount(
            this.nullToZero(target.getBloodTransfusionAmount())
                .add(this.nullToZero(source.getBloodTransfusionAmount())));
        target.setOtherAmount(
            this.nullToZero(target.getOtherAmount()).add(this.nullToZero(source.getOtherAmount())));
        target.setTotalCostAmount(
            this.nullToZero(target.getTotalCostAmount())
                .add(this.nullToZero(source.getTotalCostAmount())));
        target.setInsuranceFundAmount(
            this.nullToZero(target.getInsuranceFundAmount())
                .add(this.nullToZero(source.getInsuranceFundAmount())));
        target.setInsuranceAccountAmount(
            this.nullToZero(target.getInsuranceAccountAmount())
                .add(this.nullToZero(source.getInsuranceAccountAmount())));
        target.setCashPayAmount(
            this.nullToZero(target.getCashPayAmount()).add(this.nullToZero(source.getCashPayAmount())));
        target.setCriticalIllnessAmount(
            this.nullToZero(target.getCriticalIllnessAmount())
                .add(this.nullToZero(source.getCriticalIllnessAmount())));
        target.setCivilServantSubsidyAmount(
            this.nullToZero(target.getCivilServantSubsidyAmount())
                .add(this.nullToZero(source.getCivilServantSubsidyAmount())));
        target.setMedicalAssistanceAmount(
            this.nullToZero(target.getMedicalAssistanceAmount())
                .add(this.nullToZero(source.getMedicalAssistanceAmount())));
        target.setPersonalOutOfPocketAmount(
            this.nullToZero(target.getPersonalOutOfPocketAmount())
                .add(this.nullToZero(source.getPersonalOutOfPocketAmount())));
        target.setTransportAmount(
            this.nullToZero(target.getTransportAmount())
                .add(this.nullToZero(source.getTransportAmount())));
        target.setConnectionAmount(
            this.nullToZero(target.getConnectionAmount())
                .add(this.nullToZero(source.getConnectionAmount())));
        target.setDepositAmount(
            this.nullToZero(target.getDepositAmount()).add(this.nullToZero(source.getDepositAmount())));
        target.setDiscountAmount(
            this.nullToZero(target.getDiscountAmount())
                .add(this.nullToZero(source.getDiscountAmount())));
        target.setOtherPayAmount(
            this.nullToZero(target.getOtherPayAmount())
                .add(this.nullToZero(source.getOtherPayAmount())));
    }

    /**
     * BigDecimal 空值按 0（小计/页脚累加防 NPE）。
     *
     * @param value 可空金额
     * @return 非 null 金额
     */
    private BigDecimal nullToZero(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value;
    }
}
