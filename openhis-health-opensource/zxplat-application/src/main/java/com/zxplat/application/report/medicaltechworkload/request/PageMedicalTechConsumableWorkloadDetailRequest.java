/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.medicaltechworkload.request;

import com.zxplat.application.report.nurseworkload.request.PageNurseConsumableWorkloadDetailRequest;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 医技耗材使用明细分页入参（AS-RPT-019 IF-RPT-MTW-05）。
 */
@Schema(description = "医技耗材使用明细分页 IF-RPT-MTW-05")
public class PageMedicalTechConsumableWorkloadDetailRequest extends PageNurseConsumableWorkloadDetailRequest {
}