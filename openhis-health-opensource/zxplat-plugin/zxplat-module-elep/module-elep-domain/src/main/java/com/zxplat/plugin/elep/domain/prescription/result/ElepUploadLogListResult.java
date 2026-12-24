/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

/** 处方出站审计日志列表。 */
@Data
@Accessors(chain = true)
public class ElepUploadLogListResult {

    private Long prescriptionId;
    private List<ElepUploadLogItem> items = new ArrayList<>();
}
