/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.gateway;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 电子处方中台 OpCode（REST path；FSI 运输下另解析地方 Ld/infno）。 */
@Getter
@RequiredArgsConstructor
public enum ElepOpCode {

    A0001("A0001", "/fixmedins/uploadChk", "Ld7801"),
    A0002("A0002", "/fixmedins/rxFixmedinsSign", "Ld7802"),
    A0003("A0003", "/fixmedins/rxFileUpld", "Ld7101"),
    A0004("A0004", "/fixmedins/rxUndo", "Ld7104"),
    /**
     * 内蒙古联德枚举未收录查询类 Ld；FSI 需在契约配置 {@code fsi_infno_a0005}，否则明确报错。
     */
    A0005("A0005", "/fixmedins/hospRxDetlQuery", null),
    /**
     * 取药结果查询；契约键 {@code fsi_infno_a0006}。
     * 内蒙古 FAQ V4.1 写明医院端交易号为 {@code Ld7804}（未写入默认，避免他省误用）。
     */
    A0006("A0006", "/fixmedins/rxSetlInfoQuery", null),
    /**
     * 地方药品目录；契约键 {@code fsi_infno_circ_drug}。
     * 内蒙古 FAQ：LD7806 已废弃，改走核心 1301–1304，通常无需配置本交易。
     */
    CIRC_DRUG("CIRC_DRUG", "/fixmedins/circDrugQuery", null);

    private final String code;
    private final String defaultPath;
    /** 内蒙古 uif-hsaf FSI 交易号；REST 模式忽略。 */
    private final String fsiInfno;
}
