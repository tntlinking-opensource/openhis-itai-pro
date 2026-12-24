/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/** 出站审计日志摘要（不含密钥与大报文全文）。 */
@Data
@Accessors(chain = true)
public class ElepUploadLogItem {

    private Long id;
    private Long prescriptionId;
    private String opCode;
    private Boolean success;
    private String errorMessage;
    private LocalDateTime createdAt;
    private Long createdBy;
}
