/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.medicaltechworkload.request;

import com.zxplat.application.report.nurseworkload.request.ListNurseWorkloadNurseCardsRequest;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 医技工作量人员卡片墙入参（AS-RPT-019；筛选项与汇总 IF 一致）。
 */
@Schema(description = "医技工作量人员卡片墙查询")
public class ListMedicalTechWorkloadStaffCardsRequest extends ListNurseWorkloadNurseCardsRequest {
}