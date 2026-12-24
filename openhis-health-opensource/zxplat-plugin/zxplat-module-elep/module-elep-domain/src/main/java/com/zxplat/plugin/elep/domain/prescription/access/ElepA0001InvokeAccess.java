/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.access;

import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformInvokeResult;

/** 【A0001】上传预核验出站端口（bridge {@code ElepA0001Invoker} 实现）。 */
public interface ElepA0001InvokeAccess {

    /**
     * @param contractBusNo 契约 bus_no
     * @param body          A0001 明文业务体
     * @param insuplcAdmdvs 参保地医保区划（FSI 头）；可空
     */
    ElepPlatformInvokeResult invoke(String contractBusNo, JSONObject body, String insuplcAdmdvs);
}
