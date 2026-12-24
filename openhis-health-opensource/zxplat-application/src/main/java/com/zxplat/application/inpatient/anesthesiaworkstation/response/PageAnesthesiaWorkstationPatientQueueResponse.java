/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.anesthesiaworkstation.response;

import com.zxplat.application.shared.surgeryanesthworkstation.dto.SurgeryAnesthWorkstationPatientQueueItemDto;
import com.zxplat.framework.core.application.dto.PagedResult;

/**
 * 麻醉工作站患者队列分页响应。
 */
public class PageAnesthesiaWorkstationPatientQueueResponse
    extends PagedResult<SurgeryAnesthWorkstationPatientQueueItemDto> {
}
