/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.queries.model;

import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * 住院患者入出明细报表住院天数合计源行（AS-RPT-010；仅 start/end，应用层按业务出院日重算天数后求和）。
 */
@Getter
@Setter
public class InpatientInOutDetailStayDaySourceQueryModel {

    /** 就诊主键。 */
    private Long encounterId;

    /** 入院日（主档 start_time）。 */
    private LocalDateTime startTime;

    /** 出院日（主档 end_time；未出院可空）。 */
    private LocalDateTime endTime;
}
