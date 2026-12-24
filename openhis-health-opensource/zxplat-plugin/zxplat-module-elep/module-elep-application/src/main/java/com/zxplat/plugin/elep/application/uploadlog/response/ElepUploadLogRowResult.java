/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.uploadlog.response;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/** 电子处方出站日志列表行（报文仅摘要）。 */
@Getter
@Setter
@Accessors(chain = true)
public class ElepUploadLogRowResult {

    private Long id;
    private LocalDateTime createdAt;
    private Long prescriptionId;
    private String opCode;
    private Boolean success;
    private String errorMessage;
    private String hospRxno;
    private String hiRxno;
    private String prscDrName;
    private String requestPreview;
    private String responsePreview;
}
