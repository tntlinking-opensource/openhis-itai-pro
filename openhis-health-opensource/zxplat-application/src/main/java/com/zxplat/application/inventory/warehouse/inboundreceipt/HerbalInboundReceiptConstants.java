/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.inboundreceipt;

/**
 * 产品药库进货/期初自动加价字面量（审计原因）。
 *
 * <p>加价倍率<strong>仅</strong>认品规 {@code default_markup_rate}；本类不提供固定倍率。
 * 中草药分类码真源复用
 * {@link com.zxplat.domain.share.constants.DailySettlementSharedConstants#MEDICATION_CATEGORY_HERBAL_CODE}
 * （与 {@code DoctorStationTcmConstants.HERBAL_CATEGORY_CODE} 同为 {@code "4"}）。</p>
 */
public final class HerbalInboundReceiptConstants {

    /**
     * 中草药自动加价审计原因：须与调价列表排除条件精确相等。
     */
    public static final String AUTO_MARKUP_ADJUSTMENT_REASON = "中药自动调价";

    /**
     * 按品规 {@code default_markup_rate} 自动加价审计原因（非中草药药品）。
     */
    public static final String MEDICATION_AUTO_MARKUP_ADJUSTMENT_REASON = "药品自动加价";

    /**
     * 禁止实例化：仅提供产品字面量。
     */
    private HerbalInboundReceiptConstants() {
    }
}
