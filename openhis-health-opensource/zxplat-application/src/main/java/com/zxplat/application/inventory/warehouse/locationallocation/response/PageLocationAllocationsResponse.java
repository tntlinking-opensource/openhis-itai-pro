/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.warehouse.locationallocation.response;

import com.zxplat.application.inventory.warehouse.locationallocation.dto.LocationAllocationListRowDto;
import com.zxplat.framework.core.application.dto.PagedResult;

/**
 * 药库货位分配单分页列表响应（IF-WHS-LA-02）。
 *
 * <p>继承 {@link PagedResult}，统一分页契约（B.10.11）。</p>
 */
public class PageLocationAllocationsResponse extends PagedResult<LocationAllocationListRowDto> {
}