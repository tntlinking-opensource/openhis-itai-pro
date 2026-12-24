/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.catalog.result;

import com.zxplat.plugin.chs.domain.catalog.command.UpsertNationalCatalogRowCommand;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.Collections;
import java.util.List;

/**
 * 【1312】出站拉取结果：平台本页行 + 本地 upsert 行数。
 */
@Data
@Accessors(chain = true)
public class Refresh1312Result {

    /** 本次 upsert 行数 */
    private int upsertCount;

    /** 平台本页解析后的目录行（与 upsert 同源；可空列表） */
    private List<UpsertNationalCatalogRowCommand> rows = Collections.emptyList();

    /** 本次请求的平台页码（缺省按 1） */
    private int platformPageNum = 1;

    /** 本次请求的平台页大小 */
    private int platformPageSize;

    public static Refresh1312Result empty(int platformPageNum, int platformPageSize) {
        return new Refresh1312Result()
            .setUpsertCount(0)
            .setRows(Collections.emptyList())
            .setPlatformPageNum(platformPageNum)
            .setPlatformPageSize(platformPageSize);
    }
}