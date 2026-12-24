/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.catalog.nationalcatalog.response;

import com.zxplat.plugin.chs.domain.catalog.result.NationalCatalogItemResult;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.Collections;
import java.util.List;

/**
 * 1312 实时刷新国家目录结果（UI 出参）。
 * <p>含 upsert 行数与本页平台行，供选码弹窗直接确认（不必再查本地镜像）。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "1312 实时刷新国家目录结果")
public class Refresh1312Response {

    /** 本次 upsert 行数 */
    @Schema(description = "本次 upsert 行数")
    private int upsertCount;

    /** 平台本页目录行（直出确认） */
    @Schema(description = "平台本页目录行")
    private List<NationalCatalogItemResult> items = Collections.emptyList();

    /** 平台页码 */
    @Schema(description = "平台 page_num")
    private int platformPageNum;

    /** 平台页大小 */
    @Schema(description = "平台 page_size")
    private int platformPageSize;

    /**
     * 是否可能还有下一页：本页行数达到 pageSize 时视为可能有下一页
     * （平台 1312 常不回总条数）。
     */
    @Schema(description = "是否可能还有下一页")
    private boolean hasMore;
}