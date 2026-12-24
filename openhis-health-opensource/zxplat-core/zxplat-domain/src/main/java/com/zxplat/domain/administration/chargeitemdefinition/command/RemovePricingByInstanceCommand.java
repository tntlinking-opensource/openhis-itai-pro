/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.chargeitemdefinition.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 按业务实例停用当前 ACTIVE 定价命令（目录重建清旧价）。
 *
 * <p>领域执行 {@code ACTIVE→INACTIVE}，禁止软删，以保留账单 {@code definition_id} 历史锚点（BR-CHGDEF-WR-003）。</p>
 */
@Getter
@Setter
public class RemovePricingByInstanceCommand {
    /** 实例所在逻辑表名或类型标识（与持久化分层约定一致）。 */
    private String instanceTable;
    /** 业务实例主键。 */
    private Long instanceId;
    /** 操作人主键。 */
    private Long operatorId;
}
