/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.medicaltechworkload.request;

import com.zxplat.application.report.nurseworkload.request.LoadNurseWorkloadFormInitRequest;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 医技工作量统计页初始化入参（AS-RPT-019 IF-RPT-MTW-01；字段与护士 IF 一致）。
 */
@Schema(description = "医技工作量统计页初始化 IF-RPT-MTW-01")
public class LoadMedicalTechWorkloadFormInitRequest extends LoadNurseWorkloadFormInitRequest {
}