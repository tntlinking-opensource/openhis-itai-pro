/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 三大目录（药品/诊疗/耗材）医保等级 {@code chrgitm_lv} 院内码值常量。
 *
 * <p>院内口径（术语 {@code chrgitm_lv}）：1 自费 / 2 甲类 / 3 乙类 / 4 丙类。
 * 院内「自费」= 该项目<b>不上传医保</b>、开立默认走自费合同；医保国标「自费」对应院内<b>丙类</b>（医保不报销但仍可上传），
 * 二者含义不同，禁止混用。</p>
 */
public interface CatalogChrgitmLvConstants {

    /** 院内医保等级「自费」：不上传医保，开立默认走自费合同且不得改选医保。 */
    int SELF_PAY = 1;

    /** 院内医保等级「甲类」。 */
    int CLASS_A = 2;

    /** 院内医保等级「乙类」。 */
    int CLASS_B = 3;

    /** 院内医保等级「丙类」（含医保国标口径的「自费」：不报销但仍可上传）。 */
    int CLASS_C = 4;
}
