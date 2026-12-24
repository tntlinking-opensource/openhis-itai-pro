/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.surgeryworkstation.response;

import com.zxplat.application.shared.surgeryanesthworkstation.dto.SurgeryAnesthWorkstationPatientQueueItemDto;
import com.zxplat.framework.core.application.dto.PagedResult;

/**
 * 手术工作站患者队列分页响应。
 */
public class PageSurgeryWorkstationPatientQueueResponse
    extends PagedResult<SurgeryAnesthWorkstationPatientQueueItemDto> {
}
