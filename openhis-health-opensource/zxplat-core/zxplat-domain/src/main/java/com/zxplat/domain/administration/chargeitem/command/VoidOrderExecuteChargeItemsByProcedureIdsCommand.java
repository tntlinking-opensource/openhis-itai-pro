/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.chargeitem.command;

import lombok.Getter;
import lombok.Setter;

import java.util.Collection;

/**
 * 按执行记录主键逻辑删除执行族待结算收费明细（AS-IP-NUR-012 BR-IP-CXL-008 未发/无核发分流）。
 *
 * <p>仅用于取消执行时<strong>尚未核发</strong>（无 COMPLETED 正向发放）或纯诊疗无发放：待结算执行族正向行逻辑删。
 * 已核发取消执行须走 {@link OffsetOrderExecuteChargeItemsByProcedureIdsCommand} 冲销留痕，禁止对本路径误删活账。</p>
 */
@Getter
@Setter
public class VoidOrderExecuteChargeItemsByProcedureIdsCommand {

    /** 操作人主键。 */
    private Long operatorId;

    /** 执行记录主键集合（Procedure.id）。 */
    private Collection<Long> procedureIds;
}
