/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.medication.medicationrequest.command;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 创建负向退药请求命令（DM-MED-003）。
 *
 * <p>数量半退时传入 {@code refundQuantity}=拟退数量；空则按源申请全量取反（整行退）。</p>
 */
@Getter
@Setter
public class CreateRefundMedicationOrderCommand {

    /** 操作人标识。 */
    private Long operatorId;

    /** 原始药品申请标识。 */
    private Long originRequestId;

    /**
     * 拟退数量（正数）；空=按源申请 quantity 全量取反。
     * 数量半退须传拟退量且 {@code 0 < refundQuantity ≤ 源 quantity}。
     */
    private BigDecimal refundQuantity;
}
