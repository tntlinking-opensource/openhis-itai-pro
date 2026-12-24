/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.financial.paymentreconciliation.queries.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 门住结算台账就诊组（DM-FIN-002 §6.2.21；AS-RPT-018）。
 *
 * <p>分页 total 按就诊组计数；组内多结算供应用层插小计。</p>
 */
@Getter
@Setter
public class SettlementRecordLedgerEncounterGroupQueryModel {

    /** 就诊主键。 */
    private Long encounterId;

    /** 组内最晚结算时间（组间排序键）。 */
    private LocalDateTime maxBillDate;

    /** 组内结算行（billDate / paymentId 倒序）。 */
    private List<SettlementRecordLedgerLineQueryModel> payments = new ArrayList<>();
}
