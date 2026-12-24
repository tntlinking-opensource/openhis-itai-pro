/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.result;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

/** 药房电子处方管理分页结果。 */
@Data
@Accessors(chain = true)
public class ElepPharmacyListResult {

    private List<ElepPharmacyListItem> items = new ArrayList<>();
    private long total;
    private int page;
    private int pageSize;
    /** 待审方（无药师码）。 */
    private long pendingReviewCount;
    /** 失败。 */
    private long failedCount;
    /** 处理中（预核验/已签名）。 */
    private long processingCount;
    /** 已上传。 */
    private long uploadedCount;
}
