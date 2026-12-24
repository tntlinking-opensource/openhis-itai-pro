/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.activitydefinition.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 产品内置诊疗业务编码换绑命令（换编码，类比换床）。
 *
 * <p>将写死角色（皮试/代煎/采血费）的保留 {@code bus_no} 换到目标目录项；
 * 原持有者与目标对调编号（DM-WKF-001 §6.1 / BR-ACTDEF-013）。</p>
 */
@Getter
@Setter
public class RebindBuiltInActivityBusNoCommand {

    /** 操作人标识。 */
    private Long operatorId;

    /**
     * 内置角色码：{@code SKIN_TEST} / {@code DECOCTION} / {@code BLOOD_COLLECTION}。
     */
    private String roleCode;

    /** 目标诊疗项目主键（将持有该角色保留 bus_no）。 */
    private Long targetActivityDefinitionId;
}
