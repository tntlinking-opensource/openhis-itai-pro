/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.Data;
import lombok.experimental.Accessors;

/** 套用/续方/保存草稿摘要。 */
@Data
@Accessors(chain = true)
public class ElepPrescriptionDraft {

    private Long prescriptionId;
    private String hospRxno;
    private String initRxno;
    private String localStatus;
    /** 医生保存后即生成的处方单路径；审方后会重绘更新药师。 */
    private String pdfFilePath;
}
