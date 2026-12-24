/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.request;

import lombok.Getter;
import lombok.Setter;

/**
 * 一键上报单步入参（前端逐步调用以展示进度条）。
 */
@Getter
@Setter
public class OneClickStepRequest {

    /** 病案主档主键。 */
    private Long caseRecordId;

    /** 费用性质合同业务号（可空，后端从医保账户解析）。 */
    private String contractBusNo;

    /** 步骤码：4401 / 4402 / 4701 / 4101A / 4102。 */
    private String step;
}
