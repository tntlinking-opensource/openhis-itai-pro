/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.medication.medicationdispense.query;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 门诊/住院药房退药明细查询（AS-OP-PHA-002 IF-PHA-02-03 / AS-IP-PHA-003 IF-IPR-03）。
 *
 * <p>住院侧可选 {@code startDate}/{@code endDate}：按退药发放行 {@code created_at}
 *（申请退药/退药单生成时刻）收窄，与队列 IF-IPR-02 时段口径一致。</p>
 */
@Getter
@Setter
public class ReturnMedicineDetailQuery {

    /**
     * 就诊主键。
     */
    private Long encounterId;

    /**
     * 退药状态过滤（{@code PENDING_REFUND}/{@code REFUNDED} 之 {@code DispenseStatus#getCode()}）；空表示不过滤。
     */
    private String refundStatus;

    /**
     * 退药发放库房库位主键集合（与退药患者队列 IF-PHA-02-02 / IF-IPR-02 {@code location_id IN} 同源）；
     * 非空时仅返回 {@code MedicationDispense.location_id} 落在集合内的行。
     */
    private List<Long> locationIds;

    /**
     * 申请退药时间下限（含）；对应发放行 {@code created_at}；空表示不下推下限。
     */
    private LocalDateTime startDate;

    /**
     * 申请退药时间上限（含）；对应发放行 {@code created_at}；空表示不下推上限。
     */
    private LocalDateTime endDate;

}
