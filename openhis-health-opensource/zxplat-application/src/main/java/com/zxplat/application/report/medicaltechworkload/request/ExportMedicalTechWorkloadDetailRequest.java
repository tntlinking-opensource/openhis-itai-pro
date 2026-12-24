/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.medicaltechworkload.request;

import com.zxplat.application.report.nurseworkload.request.ExportNurseWorkloadDetailRequest;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 医技工作量明细导出入参（AS-RPT-019 IF-RPT-MTW-06）。
 */
@Schema(description = "医技工作量明细导出 IF-RPT-MTW-06")
public class ExportMedicalTechWorkloadDetailRequest extends ExportNurseWorkloadDetailRequest {
}