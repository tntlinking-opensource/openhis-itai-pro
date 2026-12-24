/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.financial.orchestration;

import com.zxplat.domain.financial.paymentreconciliation.command.PaymentYbSettlementItemCommand;
import com.zxplat.domain.financial.paymentreconciliation.command.SettleInpatientPaymentCommand;
import com.zxplat.domain.financial.paymentreconciliation.command.SettleOutpatientPaymentCommand;
import com.zxplat.domain.financial.paymentreconciliation.entity.PaymentReconciliation;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationDomainService;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionIn.InsurancePaymentSettledExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.assembler.InsurancePaymentSettledExtensionInAssembler;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.orchestration.InsurancePaymentSettlementAfterCommitOrchestration;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 支付落账编排：domain {@code settle*Payment} + 医保事后挂接（2601 路径 A）。
 *
 * <p>费用分类快照由 {@code PaymentFinTypeStaticSnapshotListener} 在结算事件同步写入，
 * 本编排不再二次调用，避免大单双写。</p>
 */
@Component
@RequiredArgsConstructor
public class PaymentReconciliationSettleOrchestration {

    private final PaymentReconciliationDomainService paymentReconciliationDomainService;
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;
    private final InsurancePaymentSettlementAfterCommitOrchestration insurancePaymentSettlementAfterCommitOrchestration;

    /**
     * 门诊支付落账并挂接医保事后扩展。
     *
     * @param command 门诊结算命令
     * @return 支付主键
     */
    public Long settleOutpatientPayment(SettleOutpatientPaymentCommand command) {
        Long paymentId = paymentReconciliationDomainService.settleOutpatientPayment(command);
        // Pre：fin_type 快照由 OutpatientPaymentSettled 同步监听写入；此处禁止再写一遍
        notifyInsuranceAfterSettle(paymentId, command.getYbSettlements(), false);
        return paymentId;
    }

    /**
     * 住院支付落账并挂接医保事后扩展。
     *
     * @param command 住院结算命令
     * @return 支付主键
     */
    public Long settleInpatientPayment(SettleInpatientPaymentCommand command) {
        Long paymentId = paymentReconciliationDomainService.settleInpatientPayment(command);
        // Pre：快照只走领域事件监听，与门诊 settle 对称，避免确认结算双写
        notifyInsuranceAfterSettle(paymentId, command.getYbSettlements(), true);
        return paymentId;
    }

    /**
     * 落账成功后 afterCommit 通知医保扩展（冲正扫描等）。
     *
     * @param paymentId 支付主键
     * @param ybItems   医保分项；可空
     * @param inpatient 是否住院
     */
    private void notifyInsuranceAfterSettle(
            Long paymentId, List<PaymentYbSettlementItemCommand> ybItems, boolean inpatient) {
        PaymentReconciliation payment = paymentReconciliationQueryService.findOptionalPaymentEntityById(paymentId)
                .orElse(null);
        // Gate：支付已删或不存在则跳过挂接
        if (payment == null) {
            return;
        }
        InsurancePaymentSettledExtensionIn settledCommand =
                InsurancePaymentSettledExtensionInAssembler.fromPaymentSettled(payment, paymentId, ybItems, inpatient);
        // Gate：扩展入参拼不出则无 afterCommit 可跑
        if (settledCommand == null) {
            return;
        }
        insurancePaymentSettlementAfterCommitOrchestration.afterPaymentSettled(settledCommand);
    }
}
