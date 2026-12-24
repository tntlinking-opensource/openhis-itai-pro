/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.chargeitem.command;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

/**
 * 按执行记录主键对执行族待结算收费明细做冲销留痕（已核发取消执行，AS-IP-NUR-012 BR-IP-CXL-008）。
 *
 * <p>与 {@link VoidOrderExecuteChargeItemsByProcedureIdsCommand} 分流：未发/无发放走逻辑删；
 * 已核发走本命令（原行保留 + 负向冲销，禁止改成待收费）。</p>
 */
@Getter
@Setter
public class OffsetOrderExecuteChargeItemsByProcedureIdsCommand {

    /** 操作人主键。 */
    private Long operatorId;

    /** 被对冲 COMPLETED 执行记录主键集合（Procedure.id）。 */
    private Collection<Long> procedureIds;
}
