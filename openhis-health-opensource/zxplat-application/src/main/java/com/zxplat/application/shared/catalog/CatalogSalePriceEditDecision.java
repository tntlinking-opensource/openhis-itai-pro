/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.catalog;

/**
 * 目录售价策略下维护态 {@code SALE} 是否可改的判定结果。
 *
 * <p>供详情下发 {@code salePriceEditable} / 阻断文案，与写侧
 * {@link CatalogSalePriceEditSupport} 门禁同口径。</p>
 */
public final class CatalogSalePriceEditDecision {

    /** 是否允许改维护态 SALE。 */
    private final boolean editable;

    /** 不可改时的用户可见原因；可改时为空。 */
    private final String blockMessage;

    private CatalogSalePriceEditDecision(boolean editable, String blockMessage) {
        this.editable = editable;
        this.blockMessage = blockMessage;
    }

    /**
     * 可改（策略=1 且无待签发、无 pending 调价）。
     *
     * @return 可改判定
     */
    public static CatalogSalePriceEditDecision allow() {
        return new CatalogSalePriceEditDecision(true, null);
    }

    /**
     * 不可改（含策略非 1，或存在待签发/pending 调价）。
     *
     * @param blockMessage 用户可见阻断文案；可空
     * @return 不可改判定
     */
    public static CatalogSalePriceEditDecision deny(String blockMessage) {
        return new CatalogSalePriceEditDecision(false, blockMessage);
    }

    /**
     * @return 是否允许改 SALE
     */
    public boolean isEditable() {
        return this.editable;
    }

    /**
     * @return 阻断文案；可改时为 null
     */
    public String getBlockMessage() {
        return this.blockMessage;
    }
}
