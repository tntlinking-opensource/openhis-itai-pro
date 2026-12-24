/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.utils;

import com.zxplat.domain.share.constants.CatalogChrgitmLvConstants;

import java.math.BigDecimal;

/**
 * 「院内自费且行金额为 0」收费行的患者可见面隐藏判定（纯函数，无 Spring、无 I/O）。
 *
 * <p>业务口径：目录医保等级为院内自费（{@link CatalogChrgitmLvConstants#SELF_PAY}）的项目全程不上传医保，
 * 若其售价为 0（收费行 {@code total_price} 等于 0），对患者没有任何应收金额，
 * 在<b>打印（收费小票、费用清单、费用明细单）与发票（电子发票明细）</b>上均不展示。
 * 只做展示面剔除：收费行本身仍保留在账务中，合计金额不受影响（隐藏的行金额为 0）。</p>
 *
 * <p>医保国标口径的「自费」对应院内丙类，不在本类范围（见 {@link CatalogChrgitmLvConstants#CLASS_C}）。</p>
 */
public final class SelfPayZeroPriceLineSupport {

    private SelfPayZeroPriceLineSupport() {
    }

    /**
     * 判断一行收费是否应在打印与发票上隐藏：目录医保等级为院内自费，且行金额为 0。
     *
     * @param chrgitmLv    目录医保等级码（术语 {@code chrgitm_lv}）；可空，空视为非自费
     * @param lineTotalPrice 收费行金额 {@code total_price}；可空，空视为金额未知，不隐藏
     * @return 自费且金额恰为 0 时 {@code true}；其余情形 {@code false}
     */
    public static boolean isHiddenOnPrintAndInvoice(Integer chrgitmLv, BigDecimal lineTotalPrice) {
        // 未维护等级：无法证明是院内自费，按正常行展示
        if (chrgitmLv == null) {
            return false;
        }
        // 非院内自费（甲/乙/丙类）：即便 0 元也沿用原展示口径
        if (chrgitmLv.intValue() != CatalogChrgitmLvConstants.SELF_PAY) {
            return false;
        }
        // 金额未知不隐藏，避免把待核价行误藏
        if (lineTotalPrice == null) {
            return false;
        }
        return lineTotalPrice.signum() == 0;
    }
}
