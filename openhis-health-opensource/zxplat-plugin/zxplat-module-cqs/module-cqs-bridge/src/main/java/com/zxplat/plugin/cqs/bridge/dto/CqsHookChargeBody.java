/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.dto;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/**
 * Hook 请求费用行（首期可空列表）。
 */
@Getter
@Setter
public class CqsHookChargeBody {

    /** 院内项目码。 */
    private String hospitalItemCode;

    /** 国家码。 */
    private String nationalCode;

    /** 项目名。 */
    private String name;

    /** 金额。 */
    private BigDecimal amount;

    /** 计费时间。 */
    private String chargedAt;
}
