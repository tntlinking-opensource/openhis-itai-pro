/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.Data;
import lombok.experimental.Accessors;

/** 地方电子处方药品目录查询结果。 */
@Data
@Accessors(chain = true)
public class ElepCircDrugQueryResult {

    private boolean success;
    private String message;
    private String catalogJson;
}
