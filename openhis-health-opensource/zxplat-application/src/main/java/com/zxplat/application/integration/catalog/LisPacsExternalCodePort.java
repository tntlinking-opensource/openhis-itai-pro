/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.integration.catalog;

import java.util.Collection;
import java.util.Map;

/**
 * 院点 LIS/PACS 外发对码只读端口（表级隔离：各院点 Adapter 读本院 {@code *_lis_pacs_item_map}）。
 * <p>未部署对码模块的院点可不提供 Bean，目录导出则不含 externalCode。</p>
 */
public interface LisPacsExternalCodePort {

    /**
     * 按诊疗项目 id 批量查启用且未删的外发对照。
     *
     * @param activityIds {@code wkf_activity_definition.id}
     * @return activityId → 对照；无对照的 id 不出现在 map 中
     */
    Map<Long, ExternalCodeView> findActiveByActivityIds(Collection<Long> activityIds);

    /**
     * 外发对照视图。
     */
    record ExternalCodeView(
        String externalCode,
        String externalName,
        boolean activeFlag
    ) {
    }
}
