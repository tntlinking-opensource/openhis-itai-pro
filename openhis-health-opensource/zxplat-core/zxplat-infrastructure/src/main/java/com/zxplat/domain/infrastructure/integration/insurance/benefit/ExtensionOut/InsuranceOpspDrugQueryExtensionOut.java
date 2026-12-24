/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.insurance.benefit.ExtensionOut;

import lombok.Data;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.List;

/**
 * 人员慢特病用药记录查询结果。
 *
 * <p>职责：封装 5205 等用药查询返回的明细行列表。</p>
 */
@Data
@Accessors(chain = true)
public class InsuranceOpspDrugQueryExtensionOut {

    /** 慢特病用药明细行。 */
    private List<InsuranceOpspDrugLineSnapshot> drugLines = new ArrayList<>();
}
