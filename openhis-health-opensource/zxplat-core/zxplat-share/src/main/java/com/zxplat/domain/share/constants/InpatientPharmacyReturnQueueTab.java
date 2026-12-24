/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 住院药房退药患者队列页签（AS-IP-PHA-003 IF-IPR-02 {@code queueTab}；对齐 BR-IPR-001）。
 */
public interface InpatientPharmacyReturnQueueTab {

    /** 待退 Tab：就诊下仍存在 {@code PENDING_REFUND} 发放行。 */
    String PENDING = "PENDING";

    /** 已退 Tab：存在已退 {@code REFUNDED} 或已驳回退药 {@code DECLINED}，同就诊仍有待退也保留。 */
    String COMPLETED = "COMPLETED";
}
