/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.financial.cashiersettlement.queries.model;

import com.zxplat.domain.financial.paymentreconciliation.queries.model.PaymentReconciliationQueryModel;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * 日结展示窗 payment 一次装载结果（含已交账预览行 + 读模型 + 未交账子集），避免展示窗双扫。
 *
 * <p>日结查询可复用 {@link #unsettledPreviewItems} 作为 {@code paymentCount/items} 口径，
 * 无需再对同窗做一次「仅未交账」实体扫描。</p>
 */
@Getter
@Setter
public class CashierSettlementSummaryPaymentBundle {

    /** 展示口径预览行（含已交账）。 */
    private List<UnsettledPaymentPreviewItemQueryModel> previewItems = new ArrayList<>();

    /**
     * 未交账候选预览行（{@code cashier_settlement_id} 为空；与 {@link #previewItems} 同源一次扫描切分）。
     */
    private List<UnsettledPaymentPreviewItemQueryModel> unsettledPreviewItems = new ArrayList<>();

    /** 展示口径读模型（含医保关联）。 */
    private List<PaymentReconciliationQueryModel> paymentModels = new ArrayList<>();
}
