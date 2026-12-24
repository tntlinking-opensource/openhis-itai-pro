/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.command;

import lombok.Data;
import lombok.experimental.Accessors;

/** 电子处方撤销命令。 */
@Data
@Accessors(chain = true)
public class ElepRevokeCommand {

    private Long prescriptionId;
    private Long contractId;
    private String contractBusNo;
    private String hiRxno;
    private String revokeReason;
    /** 可选：覆盖自动组装的平台 ElepRevokeInput。 */
    private java.util.Map<String, Object> platformBody;
    /** 撤销医师医保代码（空则编排层按当前操作人补齐）。 */
    private String drCode;
    /** 撤销医师姓名。 */
    private String undoDrName;
    /** 撤销医师证件类型（psn_cert_type；空则默认身份证 01）。 */
    private String undoDrCertType;
    /** 撤销医师证件号码。 */
    private String undoDrCertno;
}
