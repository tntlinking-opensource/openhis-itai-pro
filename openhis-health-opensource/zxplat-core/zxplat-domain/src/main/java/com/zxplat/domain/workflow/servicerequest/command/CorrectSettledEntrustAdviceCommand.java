/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.servicerequest.command;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 结算后嘱托医嘱改错命令（废旧开新；旧嘱写 {@code correction_of_id} 指向新嘱）。
 *
 * <p>对齐 AS-IP-DOR-003 IF-IP-DOR-29 / BR-IP-ORD-039 / BR-SRQ-016e：
 * 新嘱落开立/校对/停嘱/停嘱校对时间轴；旧执行由应用层软删后挂新执行。</p>
 */
@Getter
@Setter
public class CorrectSettledEntrustAdviceCommand {

    /** 操作人主键（须等于开立人 {@code requester_id}）。 */
    private Long operatorId;

    /** 被改错的旧服务申请主键。 */
    private Long id;

    /** 改错后的嘱托正文（trim 后非空）。 */
    private String entrustContent;

    /** 改错后的开立时间（新嘱 {@code req_opened_time}/{@code check_time}）。 */
    private LocalDateTime newOpenedTime;

    /**
     * 改错后的停嘱时间（可空；传入时新嘱落 STOPPED 并写停嘱校对）。
     */
    private LocalDateTime newStopTime;

    /**
     * 改错后的频次码（可空；空则沿用旧嘱 {@code rate_code}）。
     */
    private String rateCode;
}
