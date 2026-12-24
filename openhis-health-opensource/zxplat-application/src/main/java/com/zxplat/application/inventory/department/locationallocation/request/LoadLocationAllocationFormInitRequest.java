/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.department.locationallocation.request;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 页初始化请求（IF-DEP-LA-01）。
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "页初始化 IF-DEP-LA-01")
public class LoadLocationAllocationFormInitRequest {
}