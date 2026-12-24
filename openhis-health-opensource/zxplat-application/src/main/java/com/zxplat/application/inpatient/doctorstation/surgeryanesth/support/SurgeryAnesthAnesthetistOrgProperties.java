/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.doctorstation.surgeryanesth.support;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 手术/麻醉申请历史配置：麻醉室科室 bus_no。
 *
 * <p><b>已废弃用途</b>：麻醉医师下拉已改为按 {@code ROLE_ANESTHETIST} 全院收窄，
 * 不再读取本列表。院点配置可保留以免启动绑定报错，但不再生效。</p>
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "zxplat.inpatient.surgery-anesth")
public class SurgeryAnesthAnesthetistOrgProperties {

    /**
     * 历史：麻醉医师出诊科室 bus_no 列表（如麻醉室）。
     *
     * <p>自改按麻醉师角色取人后忽略；勿再依赖本字段驱动下拉。</p>
     */
    private List<String> anesthesiaOrgBusNos = new ArrayList<>();
}
