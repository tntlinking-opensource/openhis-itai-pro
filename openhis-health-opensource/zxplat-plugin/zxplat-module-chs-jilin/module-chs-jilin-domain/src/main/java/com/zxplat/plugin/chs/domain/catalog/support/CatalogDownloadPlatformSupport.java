/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.catalog.support;

import com.zxplat.plugin.chs.domain.share.support.ChsTextSupport;

/** 13xx 目录下载平台应答语义（与规范「已经是最新数据」停链一致）。 */
public final class CatalogDownloadPlatformSupport {

    private CatalogDownloadPlatformSupport() {
    }

    /**
     * 平台无增量包：err_msg 含「已经是最新数据」等（内蒙古 FSI / 国家基线常见文案）。
     *
     * @param platformBody {@link com.zxplat.plugin.chs.gateway.client.ResultBody} 等带 err_msg 的对象
     */
    public static boolean isAlreadyLatestCatalog(Object platformBody) {
        String msg = ChsTextSupport.platformErrMsg(platformBody, "");
        if (msg.isEmpty()) {
            return false;
        }
        return msg.contains("已经是最新数据") || msg.contains("已是最新数据");
    }
}
