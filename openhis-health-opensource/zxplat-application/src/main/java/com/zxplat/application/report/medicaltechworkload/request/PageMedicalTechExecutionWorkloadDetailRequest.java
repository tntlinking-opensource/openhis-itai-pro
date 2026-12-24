/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.medicaltechworkload.request;

import com.zxplat.application.report.nurseworkload.request.PageNurseExecutionWorkloadDetailRequest;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 医技诊疗执行明细分页入参（AS-RPT-019 IF-RPT-MTW-03）。
 */
@Schema(description = "医技诊疗执行明细分页 IF-RPT-MTW-03")
public class PageMedicalTechExecutionWorkloadDetailRequest extends PageNurseExecutionWorkloadDetailRequest {
}