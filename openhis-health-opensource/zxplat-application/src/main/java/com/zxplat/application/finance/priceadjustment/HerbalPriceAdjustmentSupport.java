/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.finance.priceadjustment;

import com.zxplat.application.inventory.warehouse.inboundreceipt.HerbalInboundReceiptConstants;
import com.zxplat.domain.custom.priceadjustment.queries.PriceAdjustmentApprovedLineListQuery;
import com.zxplat.domain.custom.priceadjustment.queries.PriceAdjustmentDocumentListQuery;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 产品调价列表可见性：读侧 Query 注入排除自动加价审计。
 *
 * <p>排除「中药自动调价」与「药品自动加价」（须与
 * {@link HerbalInboundReceiptConstants} 全文精确相等）。
 * 在 {@link com.zxplat.domain.custom.priceadjustment.service.PriceAdjustmentQueryService}
 * 列表读方法 before 写入 {@code excludeAdjustmentReasons}。</p>
 */
@Component
public class HerbalPriceAdjustmentSupport {

    /**
     * 向单据列表 Query 注入排除原因（幂等；已含则不重复追加）。
     *
     * @param query 调价单据列表 Query；null 时忽略
     */
    public void applyAutoMarkupExclude(PriceAdjustmentDocumentListQuery query) {
        // Gate：无 Query 时无法注入
        if (query == null) {
            return;
        }
        query.setExcludeAdjustmentReasons(
            this.mergeExcludeReasons(query.getExcludeAdjustmentReasons()));
    }

    /**
     * 向已生效明细列表 Query 注入排除原因（幂等；已含则不重复追加）。
     *
     * @param query 调价明细列表 Query；null 时忽略
     */
    public void applyAutoMarkupExclude(PriceAdjustmentApprovedLineListQuery query) {
        // Gate：无 Query 时无法注入
        if (query == null) {
            return;
        }
        query.setExcludeAdjustmentReasons(
            this.mergeExcludeReasons(query.getExcludeAdjustmentReasons()));
    }

    /**
     * 合并产品自动调价排除原因到已有列表（精确全文，避免重复）。
     *
     * @param existing 调用方已设排除列表；可为 null
     * @return 含「中药自动调价」「药品自动加价」的新列表
     */
    private List<String> mergeExcludeReasons(List<String> existing) {
        List<String> merged = new ArrayList<>();
        if (existing != null) {
            for (String reason : existing) {
                if (StringUtils.isEmpty(reason)) {
                    continue;
                }
                merged.add(reason.trim());
            }
        }
        this.appendExcludeReason(merged, HerbalInboundReceiptConstants.AUTO_MARKUP_ADJUSTMENT_REASON);
        this.appendExcludeReason(
            merged, HerbalInboundReceiptConstants.MEDICATION_AUTO_MARKUP_ADJUSTMENT_REASON);
        return merged;
    }

    private void appendExcludeReason(List<String> merged, String reason) {
        if (StringUtils.isEmpty(reason) || merged.contains(reason)) {
            return;
        }
        merged.add(reason);
    }
}
