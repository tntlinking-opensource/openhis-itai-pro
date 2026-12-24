/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.drg.command;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * DRG/DIP/结算清单质控查询公共入参（契约定位）。
 *
 * <p>{@code contractBusNo} 与 {@code contractId} 二选一；均空时 bridge 拒绝出站。</p>
 */
@Data
@Accessors(chain = true)
public class DrgQueryBaseCommand {

    /** 医保契约业务编号（与 contractId 二选一）。 */
    private String contractBusNo;

    /** 医保契约主键（与 contractBusNo 二选一）。 */
    private Long contractId;

    /**
     * 参保地医保区划（可选）。
     *
     * <p>跨省场景可透传；缺省由网关按定点就医地回落。</p>
     */
    private String insuplcAdmdvs;
}
