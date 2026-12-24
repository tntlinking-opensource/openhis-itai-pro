/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.medication.medicationrequest.command;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 半退保留链：按源药品申请事实在本聚合内正向克隆新医嘱（DM-MED-003 §6.1.16），供应用编排与 ChargeItem 新锚点对齐。
 *
 * <p>数量半退时传 {@code preservedQuantity}=保留量；空=项目半退整行复刻数量。</p>
 */
@Getter
@Setter
public class CloneMedicationRequestForPreservedChargeRegenerationCommand {

    /** 源药品申请主键。 */
    private Long sourceMedicationRequestId;

    /** 操作人主键。 */
    private Long operatorId;

    /**
     * 数量半退保留数量；空=整行复刻源 quantity。
     * 须满足 {@code 0 < preservedQuantity < 源 quantity}。
     */
    private BigDecimal preservedQuantity;
}
