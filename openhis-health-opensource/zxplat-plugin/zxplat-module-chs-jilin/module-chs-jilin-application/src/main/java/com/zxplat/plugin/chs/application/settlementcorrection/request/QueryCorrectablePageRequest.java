/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.settlementcorrection.request;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/** 可冲正交易清单分页查询。 */
@Getter
@Setter
@Accessors(chain = true)
public class QueryCorrectablePageRequest {

    /** 调用时间起（含） */
    private LocalDateTime createdFrom;

    /** 调用时间止（含） */
    private LocalDateTime createdTo;

    /**
     * 原交易编号；空则默认可冲正全集（2102/2207/2208/2304/2305/2401）。
     */
    private String oinfno;

    /** true=成功；false=失败；null=不限 */
    private Boolean success;

    private String msgid;

    private String contractBusNo;

    private String encounterBusNo;

    private String patientName;

    private Long encounterId;

    private String chrgBchno;

    private Long paymentDraftId;

    private Long settlementRecordId;

    /** 默认 true：列表排除本地已有 2601 冲正审计的原 msgid */
    private Boolean excludeCorrected;

    private Integer pageNo;

    private Integer pageSize;
}
