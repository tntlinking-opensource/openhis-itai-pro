/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.surgeryworkstation.constants;

/**
 * 住院手术工作站常量（队列 / 校对执行委派错误码）。
 *
 * <p>巡回护士在本站校对并执行手术本体；划价与手术费用亦挂本站。
 * 普通护士站不再提供手麻专用入口，手术仅作项目类型筛选。</p>
 */
public final class InpatientSurgeryWorkstationConstants {

    private InpatientSurgeryWorkstationConstants() {
    }

    /** 未绑定医务人员。 */
    public static final String EX_IP_SUR_WS_101 = "EX-IP-SUR-WS-101";

    /** 未配置手麻科室。 */
    public static final String EX_IP_SUR_WS_102 = "EX-IP-SUR-WS-102";

    /** 就诊不在手麻管辖或不存在。 */
    public static final String EX_IP_SUR_WS_103 = "EX-IP-SUR-WS-103";

    /** 就诊尚无护士已校对的手术，工作站不可操作。 */
    public static final String EX_IP_SUR_WS_104 = "EX-IP-SUR-WS-104";
}
