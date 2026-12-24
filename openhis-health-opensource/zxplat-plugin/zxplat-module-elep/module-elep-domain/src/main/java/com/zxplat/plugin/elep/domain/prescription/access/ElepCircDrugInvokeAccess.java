/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.access;

import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformInvokeResult;

/** 地方电子处方药品目录查询出站。 */
public interface ElepCircDrugInvokeAccess {

    ElepPlatformInvokeResult invoke(String contractBusNo, JSONObject body);
}
