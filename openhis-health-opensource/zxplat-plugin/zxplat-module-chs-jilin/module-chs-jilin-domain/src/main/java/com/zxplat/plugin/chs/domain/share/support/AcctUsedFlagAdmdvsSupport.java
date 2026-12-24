/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.share.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;

/**
 * 参保地 / 就医地区划对比（判定是否省外参保来省内就医）。
 *
 * <p>与挂号 {@code RegisterBenefitAreaHintHelper} 同口径：区划码前两位省码不同即跨省。</p>
 */
public final class AcctUsedFlagAdmdvsSupport {

    private AcctUsedFlagAdmdvsSupport() {
    }

    /**
     * 是否跨省（参保地省码 ≠ 就医地省码）。
     *
     * @param insuplcAdmdvs   参保地
     * @param mdtrtareaAdmdvs 就医地
     * @return 两边均可达省码且不一致时 true；区划不完整时 false（按省内保守处理）
     */
    public static boolean isCrossProvince(String insuplcAdmdvs, String mdtrtareaAdmdvs) {
        String insu = normalizeDigits(insuplcAdmdvs);
        String mdtrt = normalizeDigits(mdtrtareaAdmdvs);
        // Gate：区划不足两位无法比省码 → 不按省外放开钱包
        if (insu.length() < 2 || mdtrt.length() < 2) {
            return false;
        }
        String insuProvince = insu.substring(0, 2);
        String mdtrtProvince = mdtrt.substring(0, 2);
        return !insuProvince.equals(mdtrtProvince);
    }

    /**
     * 区划码归一：去掉非数字字符。
     *
     * @param admdvs 原始区划
     * @return 数字串；空输入返回空串
     */
    public static String normalizeDigits(String admdvs) {
        if (isEmpty(admdvs)) {
            return "";
        }
        return admdvs.replaceAll("\\D", "");
    }
}
