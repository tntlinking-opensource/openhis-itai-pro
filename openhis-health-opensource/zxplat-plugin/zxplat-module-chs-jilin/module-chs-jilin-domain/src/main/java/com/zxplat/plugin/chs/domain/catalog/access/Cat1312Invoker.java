/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.catalog.access;

import com.zxplat.plugin.chs.domain.catalog.command.Refresh1312Command;
import com.zxplat.plugin.chs.domain.catalog.result.Refresh1312Result;

/**
 * 【1312】国家目录分页拉取出站端口。
 *
 * <p><b>职责：</b>分页拉取国家目录并 upsert 至本地镜像；同时返回本页平台行供 UI 直出确认。</p>
 * <p><b>实现位置：</b>{@code com.zxplat.plugin.chs.bridge.catalog.invoker.Cat1312Invoker}</p>
 * <p><b>调用方：</b>{@code InsuranceNationalCatalogAppService}、对码推荐工作流</p>
 * <p><b>架构边界：</b>application 只依赖本包接口，禁止直接引用 {@code com.zxplat.plugin.chs.gateway.*}</p>
 */
public interface Cat1312Invoker {

    /**
     * 调用 1312 分页拉取国家目录并 upsert 至本地镜像。
     *
     * @param command 刷新命令
     * @return 本页平台行与 upsert 行数
     */
    Refresh1312Result invoke(Refresh1312Command command);
}