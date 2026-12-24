/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.medicaltechworkload.request;

import com.zxplat.application.report.nurseworkload.request.NurseWorkloadQueryRequest;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 医技工作量汇总查询入参（AS-RPT-019 IF-RPT-MTW-02/04）。
 */
@Schema(description = "医技工作量汇总查询 IF-RPT-MTW-02/04")
public class MedicalTechWorkloadQueryRequest extends NurseWorkloadQueryRequest {
}