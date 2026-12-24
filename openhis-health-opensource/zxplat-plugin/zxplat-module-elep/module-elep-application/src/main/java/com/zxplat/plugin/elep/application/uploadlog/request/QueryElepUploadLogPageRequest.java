/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.uploadlog.request;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/** 电子处方出站日志分页（POST /api/app/elepUploadLog/queryUploadLogPage）。 */
@Getter
@Setter
@Accessors(chain = true)
public class QueryElepUploadLogPageRequest {

    /** 创建时间起（含）；必填 */
    private LocalDateTime createdFrom;

    /** 创建时间止（含）；必填 */
    private LocalDateTime createdTo;

    /** 交易码 A0001～A0006 等 */
    private String opCode;

    /** true=成功；false=失败；null=不限 */
    private Boolean success;

    /** 电子处方主键 */
    private Long prescriptionId;

    /** 医保处方号（hiRxno）精确 */
    private String hiRxno;

    /** 院内处方号模糊 */
    private String hospRxno;

    /** 错误信息关键字 */
    private String errMsgKeyword;

    private Integer pageNo;

    private Integer pageSize;
}
