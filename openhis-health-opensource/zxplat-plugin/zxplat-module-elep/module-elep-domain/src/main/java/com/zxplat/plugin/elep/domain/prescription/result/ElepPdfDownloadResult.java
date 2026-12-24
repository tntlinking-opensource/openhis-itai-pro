/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.Data;
import lombok.experimental.Accessors;

/** 处方 PDF 下载（Base64，供医生站预览）。 */
@Data
@Accessors(chain = true)
public class ElepPdfDownloadResult {

    private boolean success;
    private String message;
    private Long prescriptionId;
    private String fileName;
    private String pdfBase64;
}
