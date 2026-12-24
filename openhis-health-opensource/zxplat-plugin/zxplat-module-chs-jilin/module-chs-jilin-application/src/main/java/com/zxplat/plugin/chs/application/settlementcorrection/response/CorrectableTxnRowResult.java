/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.settlementcorrection.response;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/** 可冲正交易清单行。 */
@Getter
@Setter
@Accessors(chain = true)
public class CorrectableTxnRowResult {

    /** 原交易调用日志 ID（冲正入参） */
    private Long invokeLogId;

    private LocalDateTime createdAt;

    /** 原交易编号 oinfno */
    private String oinfno;

    private String oinfname;

    /** 原报文 ID omsgid */
    private String omsgid;

    private String infcode;

    private Boolean success;

    private String errMsg;

    private String contractBusNo;

    private Long encounterId;

    private String encounterBusNo;

    private String patientName;

    private String psnNo;

    private String chrgBchno;

    private Long paymentDraftId;

    private Long settlementRecordId;

    /** 本地是否已有冲正审计 */
    private Boolean alreadyCorrected;

    /** 当前是否允许勾选冲正 */
    private Boolean correctable;

    /** 不可冲正原因（correctable=false 时） */
    private String uncorrectableReason;

    /** 风险提示（如成功结算冲正） */
    private String riskHint;
}
