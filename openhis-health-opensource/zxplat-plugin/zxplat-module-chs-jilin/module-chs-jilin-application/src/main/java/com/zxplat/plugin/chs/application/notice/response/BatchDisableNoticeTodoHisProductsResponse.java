/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.notice.response;

import lombok.Data;

/**
 * 批量停用院内目录项结果。
 */
@Data
public class BatchDisableNoticeTodoHisProductsResponse {
  private int disabledCount;
  private int notFoundCount;
  private int alreadyInactiveCount;
}