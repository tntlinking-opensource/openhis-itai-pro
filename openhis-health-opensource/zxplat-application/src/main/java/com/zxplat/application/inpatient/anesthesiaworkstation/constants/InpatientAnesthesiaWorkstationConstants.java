/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.anesthesiaworkstation.constants;

/**
 * 住院麻醉工作站常量（队列错误码）。
 *
 * <p>开立/签发/发药后续挂接医生站麻醉能力；本站队列与手术站同源手麻科室轴。</p>
 */
public final class InpatientAnesthesiaWorkstationConstants {

    private InpatientAnesthesiaWorkstationConstants() {
    }

    /** 未绑定医务人员。 */
    public static final String EX_IP_ANES_WS_101 = "EX-IP-ANES-WS-101";

    /** 未配置手麻科室（写路径预留）。 */
    public static final String EX_IP_ANES_WS_102 = "EX-IP-ANES-WS-102";
}
