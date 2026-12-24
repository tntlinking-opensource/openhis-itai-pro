/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.Data;
import lombok.experimental.Accessors;

import java.time.Instant;

/** 药房电子处方管理列表行。 */
@Data
@Accessors(chain = true)
public class ElepPharmacyListItem {

    private Long prescriptionId;
    private Long encounterId;
    private Long patientId;
    private String contractBusNo;
    private String hospRxno;
    private String hiRxno;
    private String localStatus;
    private String mainDiagName;
    private String drugSummary;
    private Instant prscTime;
    private String prscDrName;
    private String prscDeptName;
    /** 审方药师医保码；非空表示已审方。 */
    private String pharCode;
    private String pharName;
    private Instant reviewedAt;
    /** 平台处方状态码。 */
    private String rxStasCodg;
    /** 平台使用状态码。 */
    private String rxUsedStasCodg;
    /** 最近一次平台状态同步时间。 */
    private Instant platformSyncedAt;
    /** 最近失败步骤。 */
    private String lastFailedStep;
    /** 最近失败原文。 */
    private String lastErrorMessage;
}
