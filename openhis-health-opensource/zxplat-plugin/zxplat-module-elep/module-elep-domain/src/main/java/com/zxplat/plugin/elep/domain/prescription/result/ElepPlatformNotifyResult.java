/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.Data;
import lombok.experimental.Accessors;

/** 平台回调通知处理结果。 */
@Data
@Accessors(chain = true)
public class ElepPlatformNotifyResult {

    private boolean success;
    private String message;
    private Long prescriptionId;
    private String hiRxno;
}
