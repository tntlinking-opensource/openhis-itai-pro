/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.command;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.Map;

/** 【A0006】取药结果查询命令（Bridge）。 */
@Data
@Accessors(chain = true)
public class ElepPlatformMedResultQueryCommand {

    private String contractBusNo;
    private Long contractId;
    private Long prescriptionId;
    private String hiRxno;
    private Map<String, Object> platformBody;
}
