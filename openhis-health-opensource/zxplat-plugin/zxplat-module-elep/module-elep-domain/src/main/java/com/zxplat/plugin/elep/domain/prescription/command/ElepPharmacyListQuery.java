/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.command;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 药房电子处方管理列表查询。
 * <p>{@code reviewScope}：{@code PENDING} 待审方 / {@code REVIEWED} 已审方 / {@code ALL} 全部。</p>
 */
@Data
@Accessors(chain = true)
public class ElepPharmacyListQuery {

    /** 院内处方号 / 医保处方号 / 开方医师 模糊。 */
    private String keyword;

    /** 本地状态；空=不限。 */
    private String localStatus;

    /** 审方范围：PENDING / REVIEWED / ALL；默认 PENDING。 */
    private String reviewScope;

    /** 页码，从 0 起。 */
    private int page;

    /** 页大小。 */
    private int pageSize;
}
