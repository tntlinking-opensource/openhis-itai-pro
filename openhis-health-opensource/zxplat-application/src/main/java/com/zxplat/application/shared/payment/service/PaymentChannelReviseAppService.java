/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.payment.service;

import com.zxplat.application.shared.financial.PaymentChannelDisplayAssembler;
import com.zxplat.application.shared.financial.PaymentChannelOptionProvider;
import com.zxplat.application.shared.payment.dto.RevisableSelfPayChannelRowDto;
import com.zxplat.application.shared.payment.request.ListRevisableSelfPayChannelsRequest;
import com.zxplat.application.shared.payment.request.ReviseSelfPayChannelCodesRequest;
import com.zxplat.application.shared.payment.request.ReviseSelfPayChannelItemRequest;
import com.zxplat.application.shared.payment.response.ListRevisableSelfPayChannelsResponse;
import com.zxplat.application.shared.payment.response.ReviseSelfPayChannelCodesResponse;
import com.zxplat.application.shared.validator.PaymentChannelGate;
import com.zxplat.domain.financial.paymentreconciliation.command.ReviseSelfPayChannelCodesCommand;
import com.zxplat.domain.financial.paymentreconciliation.command.ReviseSelfPayChannelItemCommand;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentRecDetailQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentReconciliationQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.RefundExistenceCheckResult;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationDomainService;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.enums.PaymentChannel;
import com.zxplat.domain.share.enums.PaymentStatus;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 落账后改自付支付渠道（共享 IF；门诊挂号/收费、住院预交金/结算四处复用）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>Gate：主单 SUCCESS、未交账、无有效逆向；目标渠道经 {@link PaymentChannelGate} 可落库校验。</li>
 *   <li>Cmd：委托 {@link PaymentReconciliationDomainService#reviseSelfPayChannelCodes}（BR-PMR-018）。</li>
 *   <li>Asm：可改行金额只读视图 + 排除 SCAN_PAY 的渠道下拉。</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar} →
 * {@code POST /api/app/paymentChannelRevise/{methodName}}；不另写 RestController。</p>
 */
@Service
@RequiredArgsConstructor
public class PaymentChannelReviseAppService {

    /** 支付流水读侧。 */
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    /** 支付流水写侧。 */
    private final PaymentReconciliationDomainService paymentReconciliationDomainService;

    /** 支付渠道入站门控（可落库用户可选）。 */
    private final PaymentChannelGate paymentChannelGate;

    /** 收银支付渠道下拉（477 ∩ userSelectable）。 */
    private final PaymentChannelOptionProvider paymentChannelOptionProvider;

    /** 渠道 code → 展示名。 */
    private final PaymentChannelDisplayAssembler paymentChannelDisplayAssembler;

    /**
     * 列出指定支付单的可改自付渠道行与目标下拉（金额只读）。
     *
     * @param request 支付主键
     * @return 可改行、是否允许改、目标渠道选项
     */
    public ListRevisableSelfPayChannelsResponse listRevisableSelfPayChannels(
        ListRevisableSelfPayChannelsRequest request) {
        // Gate：支付主键必填
        if (request == null || request.getPaymentId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.PAYMENT_RECONCILIATION_INVALID_ARGUMENT,
                "支付主键不能为空");
        }
        // Pre：加载主单与明细
        PaymentReconciliationQueryModel payment =
            paymentReconciliationQueryService.mustGetPayment(request.getPaymentId());
        List<PaymentRecDetailQueryModel> details =
            paymentReconciliationQueryService.listPaymentRecDetailsByPaymentId(request.getPaymentId());
        List<RevisableSelfPayChannelRowDto> rows = new ArrayList<>();
        for (PaymentRecDetailQueryModel detail : details) {
            if (detail == null || detail.getId() == null) {
                continue;
            }
            if (!this.isRevisableSelfPayDetail(detail)) {
                continue;
            }
            RevisableSelfPayChannelRowDto row = new RevisableSelfPayChannelRowDto();
            row.setDetailId(detail.getId());
            row.setPayChannelCode(detail.getPayEnum());
            row.setPayChannelDisplay(
                paymentChannelDisplayAssembler.resolvePayChannelDisplay(detail.getPayEnum(), null));
            row.setAmount(detail.getAmount());
            rows.add(row);
        }
        // Asm：装配门禁结论与排除 SCAN_PAY 的目标下拉
        String blockedReason = this.resolveReviseBlockedReason(payment, rows);
        ListRevisableSelfPayChannelsResponse response = new ListRevisableSelfPayChannelsResponse();
        response.setPaymentId(request.getPaymentId());
        response.setRows(rows);
        response.setPayChannelOptions(this.loadPersistablePayChannelOptions());
        if (StringUtils.isEmpty(blockedReason)) {
            response.setReviseEnabled(Boolean.TRUE);
            response.setReviseBlockedReason(null);
        } else {
            response.setReviseEnabled(Boolean.FALSE);
            response.setReviseBlockedReason(blockedReason);
        }
        return response;
    }

    /**
     * 落账后仅替换自付明细渠道码（金额/笔数不动）。
     *
     * @param request 支付主键 + 可改行目标渠道映射
     * @return 更新行数
     */
    public ReviseSelfPayChannelCodesResponse reviseSelfPayChannelCodes(
        ReviseSelfPayChannelCodesRequest request) {
        // Gate：支付主键与明细集合必填
        if (request == null || request.getPaymentId() == null) {
            throw new BusinessException(
                ErrorCodeConstants.PAYMENT_RECONCILIATION_INVALID_ARGUMENT,
                "支付主键不能为空");
        }
        List<ReviseSelfPayChannelItemRequest> items = request.getItems();
        if (items == null || items.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.PAYMENT_RECONCILIATION_INVALID_ARGUMENT,
                "改渠道明细不能为空");
        }
        // Pre：应用层渠道门控（477 + 禁 SCAN_PAY）；领域再校验 SUCCESS/交账/逆向/一一对应
        List<ReviseSelfPayChannelItemCommand> cmdItems = new ArrayList<>();
        for (ReviseSelfPayChannelItemRequest item : items) {
            if (item == null || item.getDetailId() == null) {
                throw new BusinessException(
                    ErrorCodeConstants.PAYMENT_RECONCILIATION_INVALID_ARGUMENT,
                    "改渠道明细主键不能为空");
            }
            String persistableCode = paymentChannelGate.requirePersistablePayChannelCode(
                item.getPayChannelCode(),
                ErrorCodeConstants.PAYMENT_RECONCILIATION_INVALID_ARGUMENT,
                "目标支付方式无效");
            ReviseSelfPayChannelItemCommand cmdItem = new ReviseSelfPayChannelItemCommand();
            cmdItem.setDetailId(item.getDetailId());
            cmdItem.setPayChannelCode(persistableCode);
            cmdItems.add(cmdItem);
        }
        // Cmd：委托领域 BR-PMR-018
        ReviseSelfPayChannelCodesCommand command = new ReviseSelfPayChannelCodesCommand();
        command.setPaymentId(request.getPaymentId());
        command.setItems(cmdItems);
        paymentReconciliationDomainService.reviseSelfPayChannelCodes(command);
        // Asm：回写更新行数
        ReviseSelfPayChannelCodesResponse response = new ReviseSelfPayChannelCodesResponse();
        response.setPaymentId(request.getPaymentId());
        response.setRevisedCount(cmdItems.size());
        return response;
    }

    /**
     * 判定读模型明细是否可改自付渠道（与领域 BR-PMR-018 同口径）。
     *
     * @param detail 支付明细读模型
     * @return 可改时 {@code true}
     */
    private boolean isRevisableSelfPayDetail(PaymentRecDetailQueryModel detail) {
        PaymentChannel channel = PaymentChannel.fromCode(detail.getPayEnum());
        // 未知渠道不作可改行
        if (channel == null) {
            return false;
        }
        // 非用户可选（医保/冲抵等）不可改
        if (!channel.isUserSelectable()) {
            return false;
        }
        // SCAN_PAY 不落库
        if (channel.isUiOnly()) {
            return false;
        }
        // 银联回执行禁止改
        if (!StringUtils.isEmpty(detail.getPayTransNo())) {
            return false;
        }
        return true;
    }

    /**
     * 解析不可改原因；可改时返回空串。
     *
     * @param payment 支付主单读模型
     * @param rows    已筛出的可改行
     * @return 阻断说明；空表示允许改
     */
    private String resolveReviseBlockedReason(
        PaymentReconciliationQueryModel payment,
        List<RevisableSelfPayChannelRowDto> rows) {
        // 非 SUCCESS 不可改
        if (!PaymentStatus.SUCCESS.equals(payment.getStatusEnum())) {
            return "仅成功支付单可改支付方式";
        }
        // 已交账不可改
        if (payment.getCashierSettlementId() != null) {
            return "已交账支付单不可改支付方式";
        }
        // 有效逆向不可改
        if (this.hasActiveReverseRefund(payment.getId())) {
            return "已存在退费/退号关联，不可改支付方式";
        }
        // 无可改自付行
        if (rows == null || rows.isEmpty()) {
            return "当前支付单无可改自付渠道行";
        }
        return "";
    }

    /**
     * 是否存在有效逆向退费/退号（REFUND_PROCESSING / REFUNDED）。
     *
     * @param paymentId 原支付主键（作 relation_id）
     * @return 存在有效逆向时 {@code true}
     */
    private boolean hasActiveReverseRefund(Long paymentId) {
        RefundExistenceCheckResult check =
            paymentReconciliationQueryService.hasRefundByRelationId(paymentId);
        // 无关联逆向单
        if (check == null || !Boolean.TRUE.equals(check.getExists())) {
            return false;
        }
        PaymentStatus refundStatus = check.getRefundStatusEnum();
        // 退款处理中占有效坑
        if (PaymentStatus.REFUND_PROCESSING.equals(refundStatus)) {
            return true;
        }
        // 已退费占有效坑
        if (PaymentStatus.REFUNDED.equals(refundStatus)) {
            return true;
        }
        return false;
    }

    /**
     * 加载可落库用户可选渠道下拉（排除 SCAN_PAY）。
     *
     * @return 目标渠道选项
     */
    private List<OptionDto> loadPersistablePayChannelOptions() {
        List<OptionDto> source = paymentChannelOptionProvider.loadUserSelectableOptions();
        List<OptionDto> result = new ArrayList<>();
        for (OptionDto option : source) {
            // 跳过空选项
            if (option == null || StringUtils.isEmpty(option.getValue())) {
                continue;
            }
            // 改渠道禁止目标为 SCAN_PAY（不落库）
            if (PaymentChannel.SCAN_PAY.getCode().equals(option.getValue().trim())) {
                continue;
            }
            result.add(option);
        }
        return result;
    }
}
